/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics;

import com.eclipsesource.json.Json;
import com.eclipsesource.json.JsonObject;
import com.eclipsesource.json.JsonValue;
import com.eclipsesource.json.WriterConfig;
import org.originmc.fbasics.entity.CommandModifier;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.util.AtomicFiles;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

final class UserDatabase {

    private final Path file;
    private final Logger logger;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable task) {
            Thread thread = new Thread(task, "MineageBasics user database");
            thread.setDaemon(true);
            return thread;
        }
    });
    private Future<?> pendingSave;
    private boolean loaded;

    UserDatabase(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    HashMap<UUID, User> load() {
        loaded = false;
        try {
            String contents = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(Files.readAllBytes(file))).toString();
            // Older builds could create an empty file before their first database save.
            HashMap<UUID, User> users = contents.trim().isEmpty() ? new HashMap<>() : readUsers(contents);
            loaded = true;
            return users;
        } catch (NoSuchFileException ignored) {
            loaded = true;
        } catch (IOException | RuntimeException failure) {
            logger.log(Level.SEVERE, "Could not read userdata.json. The original file is preserved and cooldown saves are paused until it is repaired and MineageBasics restarts.", failure);
        }
        return new HashMap<>();
    }

    private HashMap<UUID, User> readUsers(String contents) throws IOException {
        // The previous reader accepted a UTF-8 byte order mark at the start of the file.
        String json = contents.startsWith("\ufeff") ? contents.substring(1) : contents;
        HashMap<UUID, User> users = new HashMap<>();
        for (JsonObject.Member member : requireObject(Json.parse(json), "player records")) {
            String key = member.getName();
            UUID id;
            try {
                id = UUID.fromString(key);
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Expected a UUID for player " + key, invalid);
            }
            if (!id.toString().equalsIgnoreCase(key)) throw new IOException("Expected a UUID for player " + key);
            if (users.containsKey(id)) throw new IOException("Duplicate player " + key);
            users.put(id, readUser(member.getValue(), key));
        }
        return users;
    }

    private User readUser(JsonValue value, String player) throws IOException {
        User user = new User();
        boolean foundModifiers = false;
        for (JsonObject.Member field : requireObject(value, "player " + player)) {
            if (!"modifiers".equals(field.getName())) continue;
            if (foundModifiers) throw new IOException("Duplicate modifiers section for player " + player);
            foundModifiers = true;
            for (JsonObject.Member entry : requireObject(field.getValue(), "modifiers for player " + player)) {
                String name = entry.getName();
                if (name.isEmpty()) throw new IOException("Empty modifier name for player " + player);
                if (user.getModifiers().containsKey(name)) throw new IOException("Duplicate modifier " + name + " for player " + player);
                CommandModifier modifier = new CommandModifier(name);
                modifier.setCooldown(readCooldown(entry.getValue(), "modifier " + name + " for player " + player));
                user.getModifiers().put(name, modifier);
            }
        }
        if (!foundModifiers) throw new IOException("Missing modifiers section for player " + player);
        return user;
    }

    private long readCooldown(JsonValue value, String location) throws IOException {
        Long cooldown = null;
        String invalidCooldown = "Expected a non-negative integer cooldown for " + location;
        for (JsonObject.Member field : requireObject(value, location)) {
            if (!"cooldown".equals(field.getName())) continue;
            if (cooldown != null) throw new IOException("Duplicate cooldown for " + location);
            if (!field.getValue().isNumber()) throw new IOException(invalidCooldown);
            try {
                cooldown = field.getValue().asLong();
            } catch (NumberFormatException failure) {
                throw new IOException(invalidCooldown, failure);
            }
            if (cooldown < 0) throw new IOException(invalidCooldown);
        }
        if (cooldown == null) throw new IOException("Missing cooldown for " + location);
        return cooldown;
    }

    private JsonObject requireObject(JsonValue value, String location) throws IOException {
        if (!value.isObject()) throw new IOException("Expected an object for " + location);
        return value.asObject();
    }

    private String writeUsers(Map<UUID, User> users) {
        if (users.isEmpty()) return "{}";
        JsonObject players = Json.object();
        for (Map.Entry<UUID, User> player : users.entrySet()) {
            JsonObject modifiers = Json.object();
            for (Map.Entry<String, CommandModifier> modifier : player.getValue().getModifiers().entrySet()) {
                modifiers.add(modifier.getKey(), Json.object().add("cooldown", modifier.getValue().getCooldown()));
            }
            players.add(player.getKey().toString(), Json.object().add("modifiers", modifiers));
        }
        return players.toString(WriterConfig.PRETTY_PRINT);
    }

    void save(Map<UUID, User> users) {
        if (!loaded || (pendingSave != null && !pendingSave.isDone())) return;
        pendingSave = enqueue(users, false);
    }

    void close(Map<UUID, User> users) {
        Future<?> finalSave = loaded ? enqueue(users, true) : null;
        writer.shutdown();
        if (finalSave == null) return;
        try {
            finalSave.get(10, TimeUnit.SECONDS);
        } catch (InterruptedException failure) {
            cancelSaves(finalSave);
            Thread.currentThread().interrupt();
            logger.warning("Interrupted while waiting for the final cooldown save.");
        } catch (TimeoutException failure) {
            cancelSaves(finalSave);
            logger.log(Level.WARNING, "The final cooldown save did not complete during shutdown.", failure);
        } catch (ExecutionException failure) {
            logger.log(Level.WARNING, "Could not save userdata.json during shutdown.", failure.getCause());
        }
    }

    private void cancelSaves(Future<?> finalSave) {
        if (pendingSave != null) pendingSave.cancel(true);
        finalSave.cancel(true);
        writer.shutdownNow();
    }

    private Future<?> enqueue(Map<UUID, User> users, boolean finalSave) {
        // Only persisted fields are copied on the server thread. The writer never reads live user state.
        final Map<UUID, User> snapshot = new HashMap<>();
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, User> entry : users.entrySet()) {
            User detached = new User();
            for (Map.Entry<String, CommandModifier> modifier : entry.getValue().getModifiers().entrySet()) {
                long expiresAt = modifier.getValue().getCooldown();
                if (expiresAt <= now) continue;
                CommandModifier cooldown = new CommandModifier(modifier.getKey());
                cooldown.setCooldown(expiresAt);
                detached.getModifiers().put(modifier.getKey(), cooldown);
            }
            if (!detached.getModifiers().isEmpty()) {
                snapshot.put(entry.getKey(), detached);
            }
        }
        return writer.submit(() -> {
            try {
                AtomicFiles.replace(file, writeUsers(snapshot).getBytes(StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException failure) {
                if (finalSave) throw failure;
                logger.log(Level.SEVERE, "Could not save userdata.json.", failure);
            }
            return null;
        });
    }
}
