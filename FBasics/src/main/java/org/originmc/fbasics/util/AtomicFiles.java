/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.util;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;

public final class AtomicFiles {

    private AtomicFiles() {
    }

    public static void replace(Path target, byte[] contents) throws IOException {
        Path destination = Files.isSymbolicLink(target) ? target.toRealPath() : target.toAbsolutePath();
        Files.createDirectories(destination.getParent());
        Path staged = Files.createTempFile(destination.getParent(), destination.getFileName().toString(), ".tmp");
        try {
            Files.write(staged, contents);
            retainPermissions(destination, staged);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("File replacement was interrupted");
            try {
                Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(staged, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private static void retainPermissions(Path destination, Path staged) throws IOException {
        PosixFileAttributeView view = Files.getFileAttributeView(staged, PosixFileAttributeView.class);
        if (view == null || !Files.exists(destination)) return;
        PosixFileAttributes original = Files.readAttributes(destination, PosixFileAttributes.class);
        PosixFileAttributes temporary = view.readAttributes();
        if (!temporary.owner().equals(original.owner())) view.setOwner(original.owner());
        if (!temporary.group().equals(original.group())) view.setGroup(original.group());
        view.setPermissions(original.permissions());
    }
}
