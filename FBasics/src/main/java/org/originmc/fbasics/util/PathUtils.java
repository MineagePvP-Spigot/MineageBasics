/* MineageBasics, a modified distribution of FBasics by Sudzzy. Release changes dated 2026-12-15. See LICENSE and NOTICE.md. */
package org.originmc.fbasics.util;

import lombok.Data;
import org.originmc.fbasics.entity.Tile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Data
public final class PathUtils {

    private static final int[][] ADJACENT = {
            {-1, 0, 0},
            {0, -1, 0},
            {0, 0, -1},
            {1, 0, 0},
            {0, 1, 0},
            {0, 0, 1}
    };

    private final Tile[][][] area;

    private final Tile start;

    private final Tile end;

    private final List<Tile> open = new ArrayList<>();

    private final List<Tile> closed = new ArrayList<>();

    /**
     * Checks to see if there is a path available to be taken from start to end within the specified area.
     *
     * @param area  all the possible tiles to move through, must contain start and end.
     * @param start the tile to start from.
     * @param end   the tile to end at.
     * @return true if a path can be made.
     */
    public static boolean hasPath(Tile[][][] area, Tile start, Tile end) {
        return new PathUtils(area, start, end).process();
    }

    /**
     * Finds the quickest path to take to a specific location forgetting corners, depending on which tiles are passable
     * in the area.
     *
     * @param area  all the possible tiles to move through, must contain start and end.
     * @param start the tile to start from.
     * @param end   the tile to end at.
     * @return the most optimal path, a sorted list of tiles from start to end.
     */
    public static List<Tile> getPath(Tile[][][] area, Tile start, Tile end) {
        // Return nothing if there is no path available.
        PathUtils pathFinder = new PathUtils(area, start, end);
        if (!pathFinder.process()) return null;

        List<Tile> route = new ArrayList<>();
        for (Tile tile = end; tile != null; tile = tile.getParent()) route.add(tile);
        Collections.reverse(route);
        return route;
    }

    // Each of the six possible moves costs one step. Breadth-first traversal yields
    // a shortest path and queues each reachable tile at most once.
    private boolean process() {
        for (Tile[][] column : area) {
            for (Tile[] row : column) {
                for (Tile tile : row) {
                    tile.setG(Double.MAX_VALUE);
                    tile.setParent(null);
                }
            }
        }
        start.setG(0);
        open.add(start);
        for (int index = 0; index < open.size(); index++) {
            Tile base = open.get(index);
            if (base == end) return true;
            for (int[] offset : ADJACENT) {
                int x = base.getX() + offset[0];
                int y = base.getY() + offset[1];
                int z = base.getZ() + offset[2];
                if (x < 0 || x >= area.length || y < 0 || y + 1 >= area[x].length
                        || z < 0 || z >= area[x][y].length || z >= area[x][y + 1].length) continue;
                Tile tile = area[x][y][z];
                if (tile.getG() != Double.MAX_VALUE || !tile.isPassable() || !area[x][y + 1][z].isPassable()) continue;
                tile.setG(base.getG() + 1);
                tile.setParent(base);
                open.add(tile);
            }
        }
        return false;
    }
}
