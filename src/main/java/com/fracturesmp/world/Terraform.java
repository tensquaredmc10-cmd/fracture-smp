package com.fracturesmp.world;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Prepares a city site on real terrain: picks one level for the whole city, fills water and valleys up to it,
 * cuts hills down to it and clears every tree, so the city stands on a clean plateau (or becomes an island city at sea).
 */
public final class Terraform {
    private Terraform() {}

    public static final int MAX_FILL = 40, MAX_CUT = 32;

    /** Queues the levelling of a round (or square) site. The chosen level is shared with later tasks through 'level'. */
    public static void site(ServerWorld w, int cx, int cz, int r, boolean square, int[] level) {
        site(w, cx, cz, r, square, level, Blocks.GRASS_BLOCK.getDefaultState());
    }

    public static void site(ServerWorld w, int cx, int cz, int r, boolean square, int[] level, BlockState surface) {
        BuildQueue.add(w, p -> level[0] = chooseLevel(p, cx, cz, r));
        for (int x0 = -r - 4; x0 <= r + 4; x0 += 8) {
            final int a = x0;
            BuildQueue.add(w, p -> strip(p, cx, cz, r, square, level[0], a, Math.min(a + 7, r + 4), surface));
        }
    }

    static int chooseLevel(Plan p, int cx, int cz, int r) {
        int sea = p.w.getSeaLevel();
        List<Integer> hs = new ArrayList<>();
        for (int x = -r; x <= r; x += 8)
            for (int z = -r; z <= r; z += 8) {
                if (x * x + z * z > r * r) continue;
                hs.add(Math.max(p.ground(cx + x, cz + z), sea + 1));
            }
        Collections.sort(hs);
        int median = hs.isEmpty() ? sea + 2 : hs.get(hs.size() / 2);
        return Math.max(sea + 2, median);
    }

    static void strip(Plan p, int cx, int cz, int r, boolean square, int level, int x1, int x2, BlockState grass) {
        BlockState air = Blocks.AIR.getDefaultState(),
                dirt = Blocks.DIRT.getDefaultState(), stone = Blocks.STONE.getDefaultState();
        for (int x = x1; x <= x2; x++)
            for (int z = -r - 4; z <= r + 4; z++) {
                double d = square ? Math.max(Math.abs(x), Math.abs(z)) : Math.sqrt(x * x + z * z);
                if (d > r + 4) continue;
                int wx = cx + x, wz = cz + z;
                p.w.getChunk(wx >> 4, wz >> 4);
                int g = p.ground(wx, wz);                 // solid ground (sea floor under water)
                int top = p.w.getTopY(Heightmap.Type.WORLD_SURFACE, wx, wz); // includes trees and water
                // blend the last 4 blocks of the rim halfway back toward the natural ground
                int target = level;
                if (d > r) target = level + (int) Math.round((g - level) * (d - r) / 5.0);
                if (g < target) {
                    int from = Math.max(g - 1, target - MAX_FILL);
                    for (int y = from; y < target; y++) p.set(wx, y, wz, y == target - 1 ? grass : y >= target - 4 ? dirt : stone);
                } else if (g - target <= MAX_CUT) {
                    for (int y = target; y < g; y++) p.set(wx, y, wz, air);
                    p.set(wx, target - 1, wz, grass);
                    p.set(wx, target - 2, wz, dirt);
                }
                int sea = p.w.getSeaLevel();
                if (g - target <= MAX_CUT || g < target)
                    for (int y = Math.max(target, g < target ? target : target); y <= top + 1; y++)
                        p.set(wx, y, wz, d > r && y < sea ? Blocks.WATER.getDefaultState() : air); // trees, plants, water above
            }
    }

    /** Clears a small patch (hamlets, landmarks) to a level near its own ground. */
    public static void patch(ServerWorld w, int cx, int cz, int r) {
        int[] level = new int[1];
        site(w, cx, cz, r, false, level);
    }
}
