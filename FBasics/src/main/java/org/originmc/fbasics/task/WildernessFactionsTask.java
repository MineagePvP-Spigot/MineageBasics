/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-13. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.task;

import org.bukkit.Location;
import org.originmc.fbasics.factions.api.IFactionsHook;

final class WildernessFactionsTask {

    private static final int CLAIM_CHECKS_PER_STEP = 16;
    private static final int MIN_CHUNK = -WildernessTask.WORLD_LIMIT >> 4;
    private static final int MAX_CHUNK = (WildernessTask.WORLD_LIMIT - 1) >> 4;

    private final IFactionsHook factions;
    private final Location location;
    private final int firstX;
    private final int lastX;
    private final int firstZ;
    private final int lastZ;
    private int chunkX;
    private int chunkZ;

    WildernessFactionsTask(Location candidate, int radius, IFactionsHook factions) {
        this.location = candidate.clone();
        this.factions = factions;
        int centerX = candidate.getBlockX() >> 4;
        int centerZ = candidate.getBlockZ() >> 4;
        firstX = (int) Math.max(MIN_CHUNK, (long) centerX - radius);
        chunkX = firstX;
        lastX = (int) Math.min(MAX_CHUNK, (long) centerX + radius);
        firstZ = (int) Math.max(MIN_CHUNK, (long) centerZ - radius);
        lastZ = (int) Math.min(MAX_CHUNK, (long) centerZ + radius);
        chunkZ = firstZ;
    }

    State checkNext() {
        for (int checked = 0; checked < CLAIM_CHECKS_PER_STEP && chunkX <= lastX; checked++) {
            if (!isWilderness(chunkX, chunkZ)) return State.DENIED;
            if (chunkZ == lastZ) {
                chunkX++;
                chunkZ = firstZ;
            } else {
                chunkZ++;
            }
        }
        return chunkX > lastX ? State.ALLOWED : State.SEARCHING;
    }

    long areaSize() {
        return ((long) lastX - firstX + 1) * ((long) lastZ - firstZ + 1);
    }

    boolean recheckArea(long deadline) {
        int checked = 0;
        for (int x = firstX; x <= lastX; x++) {
            for (int z = firstZ; z <= lastZ; z++) {
                if ((checked++ & 15) == 0 && System.nanoTime() - deadline >= 0) return false;
                if (!isWilderness(x, z)) return false;
            }
        }
        return true;
    }

    private boolean isWilderness(int x, int z) {
        // The adapters resolve a claim by world and chunk. No terrain access is needed here.
        location.setX((x << 4) + 8.0);
        location.setZ((z << 4) + 8.0);
        return factions.isWilderness(location);
    }

    enum State {
        SEARCHING, ALLOWED, DENIED
    }
}
