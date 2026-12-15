/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.listener;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.milkbowl.vault.permission.Permission;
import org.apache.commons.lang.StringUtils;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.originmc.fbasics.FBasics;
import org.originmc.fbasics.Perm;
import org.originmc.fbasics.command.CmdWilderness;
import org.originmc.fbasics.command.CommandType;
import org.originmc.fbasics.entity.CommandModifier;
import org.originmc.fbasics.entity.User;
import org.originmc.fbasics.event.CommandModifierEvent;
import org.originmc.fbasics.settings.CommandModifierGroupSettings;
import org.originmc.fbasics.settings.CommandModifierSettings;
import org.originmc.fbasics.settings.CommandSettings;
import org.originmc.fbasics.task.CommandWarmupTask;
import org.originmc.fbasics.task.WildernessSearchQueue.TeleportOutcome;
import org.originmc.fbasics.util.DurationUtils;
import org.originmc.fbasics.util.MessageUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CommandListener implements Listener {

    private static final Pattern ALIAS_ARGUMENT = Pattern.compile("%([0-9]+)(\\+)?");
    private static final Pattern WILDERNESS_COMMAND =
            Pattern.compile("^/(?:mineagebasics:)?mineagebasics\\s+(?:wilderness|wild|rtp)(?:\\s.*)?$",
                    Pattern.CASE_INSENSITIVE);

    private final FBasics plugin;
    private final Map<PlayerCommandPreprocessEvent, PreparedCommand> pending = new WeakHashMap<>();

    public CommandListener(FBasics plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOWEST)
    public void lowest(PlayerCommandPreprocessEvent event) {
        prepare(event, EventPriority.LOWEST);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.LOW)
    public void low(PlayerCommandPreprocessEvent event) {
        prepare(event, EventPriority.LOW);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.NORMAL)
    public void normal(PlayerCommandPreprocessEvent event) {
        prepare(event, EventPriority.NORMAL);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGH)
    public void high(PlayerCommandPreprocessEvent event) {
        prepare(event, EventPriority.HIGH);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void highest(PlayerCommandPreprocessEvent event) {
        prepare(event, EventPriority.HIGHEST);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void complete(PlayerCommandPreprocessEvent event) {
        if (!event.isCancelled()) {
            prepare(event, EventPriority.MONITOR);
        }
        final PreparedCommand prepared = pending.remove(event);
        if (event.isCancelled() || prepared == null) return;
        if (prepared.settings != plugin.getSettings().getCommandSettings()) {
            event.setCancelled(true);
            return;
        }

        final Player player = event.getPlayer();
        final String command = event.getMessage();
        final CommandSettings settings = prepared.settings;
        final List<AppliedRule> rules = prepared.rules;
        boolean wilderness = WILDERNESS_COMMAND.matcher(command).matches();
        if (wilderness && plugin.getOrCreateUser(player.getUniqueId()).getWildernessTask() != null) {
            MessageUtils.sendMessage(player, settings.getWarmupDuplicateMessage());
            event.setCancelled(true);
            return;
        }

        AppliedRule warmup = null;
        boolean needsDispatch = false;
        for (AppliedRule rule : rules) {
            CommandModifierGroupSettings modifier = rule.settings;
            CommandWarmupTask task = modifierFor(player, rule).getTask();
            if (task != null && task.isRunning()) {
                if (task.belongsTo(player)) {
                    MessageUtils.sendMessage(player, settings.getWarmupDuplicateMessage());
                    event.setCancelled(true);
                    return;
                }
                task.cancel(false);
            }
            if (modifier.getWarmup() > 0 && (warmup == null || modifier.getWarmup() > warmup.settings.getWarmup())
                    && !player.hasPermission(Perm.Commands.WARMUPS)) {
                warmup = rule;
            }
            if ((modifier.getPrice() > 0 && !player.hasPermission(Perm.Commands.PRICES))
                    || (modifier.getCooldown() > 0 && !player.hasPermission(Perm.Commands.COOLDOWNS))
                    || !modifier.getMessage().isEmpty()) {
                needsDispatch = true;
            }
        }
        if (warmup == null && !needsDispatch) return;

        // Take ownership only for commands whose effects must be committed after dispatch.
        event.setCancelled(true);
        boolean warmedUp = warmup != null;
        Runnable dispatch = new Runnable() {
            @Override
            public void run() {
                dispatch(player, command, settings, rules, warmedUp);
            }
        };
        if (warmup == null) {
            Bukkit.getScheduler().runTask(plugin, dispatch);
            return;
        }

        long duration = warmup.settings.getWarmup();
        CommandModifier modifier = modifierFor(player, warmup);
        // A command can match a rule at each priority. Use one timer and a shared deadline
        // so a shorter alias cannot finish before its target is ready.
        long deadline = System.currentTimeMillis() + duration;
        CommandWarmupTask task = new CommandWarmupTask(plugin, player, warmup.settings, modifier, dispatch);
        for (AppliedRule rule : rules) {
            if (rule.settings.getWarmup() > 0) task.attach(modifierFor(player, rule), rule.settings, deadline);
        }
        MessageUtils.sendMessage(player, settings.getWarmupStartMessage()
                .replace("{time}", DurationUtils.format(duration))
                .replace("{command}", command));
        if (wilderness) {
            MessageUtils.sendMessage(player, plugin.getSettings().getWildernessSettings().getSearchMessage());
        }
    }

    private void prepare(PlayerCommandPreprocessEvent event, EventPriority priority) {
        CommandSettings settings = plugin.getSettings().getCommandSettings();
        PreparedCommand prepared = pending.get(event);
        if (prepared != null && prepared.settings != settings) {
            event.setCancelled(true);
            return;
        }
        if (!settings.isEnabled()) return;

        CommandModifierSettings matched = findModifier(event.getMessage(), settings.getModifiers().get(priority));
        if (matched == null) return;

        Player player = event.getPlayer();
        String group;
        try {
            group = matched.getGroups().isEmpty() ? null : primaryGroup(player);
        } catch (RuntimeException | LinkageError failure) {
            plugin.getLogger().log(Level.WARNING, "Vault could not resolve the command group for " + player.getName(), failure);
            event.setCancelled(true);
            return;
        }
        AppliedRule applied = new AppliedRule(matched, selectGroup(matched, group));
        CommandModifierEvent rule = new CommandModifierEvent(player, applied.settings, modifierFor(player, applied),
                event.getMessage(), true);
        Bukkit.getPluginManager().callEvent(rule);
        if (rule.isCancelled() || !isValidCommand(rule.getCommand())
                || settings != plugin.getSettings().getCommandSettings()) {
            event.setCancelled(true);
            return;
        }
        event.setMessage(rule.getCommand());
        if (prepared == null) {
            prepared = new PreparedCommand(settings);
            pending.put(event, prepared);
        }
        prepared.rules.add(applied);
    }

    private String primaryGroup(Player player) {
        Permission permissions = plugin.getPermissions();
        if (permissions == null || !permissions.hasGroupSupport()) return null;
        String group = permissions.getPrimaryGroup(player);
        return group == null ? null : group.toLowerCase(Locale.ROOT);
    }

    private CommandModifierGroupSettings selectGroup(CommandModifierSettings definition, String group) {
        return group == null ? definition : definition.getGroups().getOrDefault(group, definition);
    }

    private CommandModifier modifierFor(Player player, AppliedRule rule) {
        return plugin.getOrCreateUser(player.getUniqueId()).getModifiers()
                .computeIfAbsent(rule.definition.getName(), CommandModifier::new);
    }

    private CommandModifierSettings findModifier(String command, Set<CommandModifierSettings> modifiers) {
        if (modifiers.isEmpty()) return null;
        String normalized = command.toLowerCase(Locale.ROOT);
        for (CommandModifierSettings modifier : modifiers) {
            if (modifier.getRegex().matcher(normalized).matches()) return modifier;
        }
        return null;
    }

    private boolean isValidCommand(String command) {
        return command != null && command.length() > 1 && command.charAt(0) == '/'
                && !Character.isWhitespace(command.charAt(1));
    }

    private void dispatch(Player player, String command, CommandSettings settings, List<AppliedRule> rules,
                          boolean warmedUp) {
        if (!isCurrent(player, settings)) return;
        if (WILDERNESS_COMMAND.matcher(command).matches()
                && plugin.getOrCreateUser(player.getUniqueId()).getWildernessTask() != null) {
            MessageUtils.sendMessage(player, settings.getWarmupDuplicateMessage());
            return;
        }

        CheckedCommand checked = checkRules(player, command, settings, rules);
        if (checked == null) return;
        if (stillRequiresWarmup(player, checked.rules, warmedUp)) {
            MessageUtils.sendMessage(player, settings.getWarmupFailedMessage());
            return;
        }

        String commandLine = checked.command.substring(1);
        String[] arguments = commandLine.split(" ");
        String label = arguments[0];
        PluginCommand target = Bukkit.getPluginCommand(label);
        if (target != null && !target.testPermission(player)) return;

        if (target != null && target.getPlugin() == plugin && WILDERNESS_COMMAND.matcher(checked.command).matches()) {
            CmdWilderness wilderness = new CmdWilderness(plugin, player, Arrays.copyOfRange(arguments, 1, arguments.length),
                    CommandType.WILDERNESS.getPermission(), (active, attempt) -> teleportWilderness(
                            player, active, attempt, target, checked.command, settings, rules, warmedUp));
            if (!wilderness.execute()) {
                for (String line : target.getUsage().replace("<command>", label).split("\n")) {
                    if (!line.isEmpty()) player.sendMessage(line);
                }
            }
            return;
        }

        completeWithEffects(player, settings, checked.rules, warmedUp, () -> {
            if (Bukkit.getPluginCommand(label) != target || (target != null && !target.testPermission(player))) {
                return TeleportOutcome.REJECTED;
            }
            return Bukkit.dispatchCommand(player, commandLine) ? TeleportOutcome.SUCCESS : TeleportOutcome.VETOED;
        });
    }

    private boolean isCurrent(Player player, CommandSettings settings) {
        return plugin.isEnabled() && player.isOnline() && Bukkit.getPlayer(player.getUniqueId()) == player
                && plugin.getSettings().getCommandSettings() == settings;
    }

    private TeleportOutcome teleportWilderness(Player player, BooleanSupplier active, Supplier<TeleportOutcome> attempt,
                                                PluginCommand target, String command, CommandSettings settings,
                                                List<AppliedRule> rules, boolean warmedUp) {
        if (!active.getAsBoolean() || !isCurrent(player, settings) || !target.testPermission(player)) {
            return TeleportOutcome.REJECTED;
        }
        if (!player.hasPermission(CommandType.WILDERNESS.getPermission())) {
            player.sendMessage(ChatColor.RED + "Insufficient Permission");
            return TeleportOutcome.REJECTED;
        }
        CheckedCommand checked = checkRules(player, command, settings, rules);
        if (checked == null || !WILDERNESS_COMMAND.matcher(checked.command).matches() || !active.getAsBoolean()) {
            return TeleportOutcome.REJECTED;
        }

        return completeWithEffects(player, settings, checked.rules, warmedUp, () -> {
            if (!active.getAsBoolean() || !target.testPermission(player)
                    || !player.hasPermission(CommandType.WILDERNESS.getPermission())) {
                return TeleportOutcome.REJECTED;
            }
            return attempt.get();
        });
    }

    private CheckedCommand checkRules(Player player, String command, CommandSettings settings, List<AppliedRule> rules) {
        String group = effectiveGroup(player, rules);
        List<AppliedRule> current = new ArrayList<>(rules.size());
        for (AppliedRule rule : rules) {
            CommandModifierGroupSettings selected = selectGroup(rule.definition, group);
            // A changed alias or warmup would make this a different request. A new invocation can apply it.
            if (!compatibleWithPreparedRule(rule.settings, selected)) {
                MessageUtils.sendMessage(player, settings.getWarmupFailedMessage());
                return null;
            }
            AppliedRule applied = new AppliedRule(rule.definition, selected);
            CommandModifierEvent check = new CommandModifierEvent(player, selected, modifierFor(player, applied), command, false);
            Bukkit.getPluginManager().callEvent(check);
            if (check.isCancelled() || !isValidCommand(check.getCommand())) return null;
            command = check.getCommand();
            current.add(applied);
        }
        return isCurrent(player, settings) ? new CheckedCommand(command, current) : null;
    }

    private boolean compatibleWithPreparedRule(CommandModifierGroupSettings original, CommandModifierGroupSettings selected) {
        return original.getAlias().equals(selected.getAlias())
                && original.getWarmup() == selected.getWarmup()
                && original.isWarmupCancelOnDamage() == selected.isWarmupCancelOnDamage()
                && original.isWarmupCancelOnMove() == selected.isWarmupCancelOnMove();
    }

    private String effectiveGroup(Player player, List<AppliedRule> rules) {
        for (AppliedRule rule : rules) {
            if (!rule.definition.getGroups().isEmpty()) return primaryGroup(player);
        }
        return null;
    }

    private boolean stillRequiresWarmup(Player player, List<AppliedRule> rules, boolean warmedUp) {
        if (warmedUp || player.hasPermission(Perm.Commands.WARMUPS)) return false;
        for (AppliedRule rule : rules) {
            if (rule.settings.getWarmup() > 0) return true;
        }
        return false;
    }

    private boolean canCommit(Player player, CommandSettings settings, List<AppliedRule> rules, boolean priceBypass,
                              boolean warmedUp) {
        if (!isCurrent(player, settings) || player.hasPermission(Perm.Commands.PRICES) != priceBypass
                || stillRequiresWarmup(player, rules, warmedUp)) {
            return false;
        }
        String group = effectiveGroup(player, rules);
        for (AppliedRule rule : rules) {
            CommandModifierGroupSettings selected = selectGroup(rule.definition, group);
            if (selected != rule.settings || (!selected.getPermission().isEmpty()
                    && !player.hasPermission(selected.getPermission()))) return false;
            if (!player.hasPermission(Perm.Commands.FACTIONS)
                    && !plugin.getFactions().hasAccess(player, selected.getFactions(), selected.getFactionsMode())) return false;
            if (!player.hasPermission(Perm.Commands.COOLDOWNS) && selected.getCooldown() > 0
                    && DurationUtils.calculateRemaining(modifierFor(player, rule).getCooldown()) > 0) return false;
        }
        return isCurrent(player, settings);
    }

    private TeleportOutcome completeWithEffects(Player player, CommandSettings settings,
                                                List<AppliedRule> rules, boolean warmedUp, Supplier<TeleportOutcome> action) {
        boolean priceBypass = player.hasPermission(Perm.Commands.PRICES);
        BigDecimal total = BigDecimal.ZERO;
        if (!priceBypass) {
            for (AppliedRule rule : rules) {
                total = total.add(BigDecimal.valueOf(rule.settings.getPrice()));
            }
        }
        if (!canCommit(player, settings, rules, priceBypass, warmedUp)) return TeleportOutcome.REJECTED;
        double price = total.doubleValue();
        Economy economy = price > 0 ? plugin.getEconomy() : null;
        if (price > 0 && (economy == null || Double.isInfinite(price)
                || !VaultPayment.debit(plugin, player, economy, price))) {
            cannotPay(player, settings, price);
            return TeleportOutcome.REJECTED;
        }

        TeleportOutcome result = TeleportOutcome.REJECTED;
        try {
            if (price == 0 || canCommit(player, settings, rules, priceBypass, warmedUp)) {
                result = action.get();
            }
        } finally {
            if (result != TeleportOutcome.SUCCESS && price > 0) {
                VaultPayment.refund(plugin, player, economy, price);
            }
        }
        if (result != TeleportOutcome.SUCCESS) return result;

        if (price > 0) {
            MessageUtils.sendMessage(player, settings.getPaidMessage().replace("{amount}", String.valueOf(price)));
        }
        for (AppliedRule rule : rules) {
            long cooldown = rule.settings.getCooldown();
            if (cooldown > 0 && !player.hasPermission(Perm.Commands.COOLDOWNS)) {
                CommandModifier modifier = modifierFor(player, rule);
                modifier.setCooldown(Math.max(modifier.getCooldown(), System.currentTimeMillis() + cooldown));
            }
            MessageUtils.sendMessage(player, rule.settings.getMessage());
        }
        return result;
    }

    private static final class AppliedRule {
        private final CommandModifierSettings definition;
        private final CommandModifierGroupSettings settings;

        private AppliedRule(CommandModifierSettings definition, CommandModifierGroupSettings settings) {
            this.definition = definition;
            this.settings = settings;
        }
    }

    private static final class PreparedCommand {
        private final CommandSettings settings;
        private final List<AppliedRule> rules = new ArrayList<>();

        private PreparedCommand(CommandSettings settings) {
            this.settings = settings;
        }
    }

    private static final class CheckedCommand {
        private final String command;
        private final List<AppliedRule> rules;

        private CheckedCommand(String command, List<AppliedRule> rules) {
            this.command = command;
            this.rules = rules;
        }
    }

    // Keep Vault types out of listener method signatures so the listener can load without Vault.
    private static final class VaultPayment {
        private static boolean debit(FBasics plugin, Player player, Economy economy, double price) {
            try {
                EconomyResponse response = economy.withdrawPlayer(player, price);
                return response != null && response.transactionSuccess();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Vault could not charge " + player.getName(), e);
                return false;
            }
        }

        private static void refund(FBasics plugin, Player player, Economy economy, double price) {
            try {
                EconomyResponse response = economy.depositPlayer(player, price);
                if (response != null && response.transactionSuccess()) return;
                plugin.getLogger().warning("Vault refused to refund " + price + " to " + player.getName());
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Vault could not refund " + player.getName(), e);
            }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void checkPermissions(CommandModifierEvent event) {
        Player player = event.getPlayer();
        CommandModifierGroupSettings settings = event.getSettings();
        if (settings.getPermission().isEmpty() || player.hasPermission(settings.getPermission())) return;

        MessageUtils.sendMessage(player, settings.getPermissionMessage());
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void checkFactions(CommandModifierEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.Commands.FACTIONS)) return;

        CommandModifierGroupSettings settings = event.getSettings();
        if (plugin.getFactions().hasAccess(player, settings.getFactions(), settings.getFactionsMode())) return;

        MessageUtils.sendMessage(player, plugin.getSettings().getCommandSettings().getFactionMessage()
                .replace("{command}", event.getCommand()));
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void checkBalance(CommandModifierEvent event) {
        Player player = event.getPlayer();
        double price = event.getSettings().getPrice();
        if (price <= 0 || player.hasPermission(Perm.Commands.PRICES)) return;

        Economy economy = plugin.getEconomy();
        try {
            if (economy != null && economy.has(player, price)) return;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Vault could not check the balance of " + player.getName(), e);
        }
        cannotPay(player, plugin.getSettings().getCommandSettings(), price);
        event.setCancelled(true);
    }

    private void cannotPay(Player player, CommandSettings settings, double price) {
        MessageUtils.sendMessage(player, settings.getCannotAffordMessage()
                .replace("{amount}", String.valueOf(price)));
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void checkCooldown(CommandModifierEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(Perm.Commands.COOLDOWNS) || event.getSettings().getCooldown() <= 0) return;
        long remaining = DurationUtils.calculateRemaining(event.getModifier().getCooldown());
        if (remaining <= 0) return;

        MessageUtils.sendMessage(player, plugin.getSettings().getCommandSettings().getCooldownMessage()
                .replace("{time}", DurationUtils.format(remaining))
                .replace("{command}", event.getCommand()));
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void setCommand(CommandModifierEvent event) {
        String alias = event.getSettings().getAlias();
        if (!event.isCreatedInListener() || alias.isEmpty() || !isValidCommand(event.getCommand())) return;

        String[] args = event.getCommand().substring(1).split(" ");
        Matcher matcher = ALIAS_ARGUMENT.matcher(alias);
        StringBuffer rewritten = new StringBuffer();
        while (matcher.find()) {
            String replacement = matcher.group();
            try {
                int index = Integer.parseInt(matcher.group(1));
                if (index < args.length) {
                    replacement = matcher.group(2) == null ? args[index]
                            : StringUtils.join(Arrays.copyOfRange(args, index, args.length), " ");
                }
            } catch (NumberFormatException ignored) {
                // Unknown argument references retain their literal text.
            }
            matcher.appendReplacement(rewritten, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(rewritten);
        event.setCommand(rewritten.toString());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void cancelWarmups(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player) || event.getFinalDamage() <= 0) return;
        Player player = (Player) event.getEntity();
        if (!player.hasPermission(Perm.Commands.WARMUPS_DAMAGE)) {
            cancelWarmups(player, CancelReason.DAMAGE);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void cancelWarmups(PlayerMoveEvent event) {
        if (event.getPlayer().hasPermission(Perm.Commands.WARMUPS_MOVE)) return;

        Location from = event.getFrom();
        Location to = event.getTo();
        if (to != null && (from.getWorld() != to.getWorld() || from.getBlockX() != to.getBlockX()
                || from.getBlockY() != to.getBlockY() || from.getBlockZ() != to.getBlockZ())) {
            cancelWarmups(event.getPlayer(), CancelReason.MOVE);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void cancelWarmups(PlayerTeleportEvent event) {
        cancelWarmups((PlayerMoveEvent) event);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void cancelWarmups(PlayerQuitEvent event) {
        cancelWarmups(event.getPlayer(), CancelReason.DISCONNECT);
    }

    private void cancelWarmups(Player player, CancelReason reason) {
        User user = plugin.getUsers().get(player.getUniqueId());
        if (user == null) return;

        for (CommandModifier modifier : user.getModifiers().values()) {
            CommandWarmupTask task = modifier.getTask();
            if (task == null || !task.isRunning() || !task.belongsTo(player)) continue;

            if (reason == CancelReason.DISCONNECT) {
                task.cancel(false);
            } else if (reason == CancelReason.DAMAGE ? task.isCancelOnDamage()
                    : task.isCancelOnMove()) {
                task.cancel(true);
            }
        }
    }

    public enum CancelReason {
        DAMAGE, MOVE, DISCONNECT
    }
}
