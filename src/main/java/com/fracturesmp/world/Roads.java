package com.fracturesmp.world;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Streets inside cities and long roads between them: they follow the terrain, bridge water and carry lanterns. */
public final class Roads {
    private Roads() {}

    /** Paves one spot of road (width w) at the terrain height. */
    public static void pave(Plan p, int x, int z, int w, Block surface) {
        for (int a = -w / 2; a <= w / 2; a++)
            for (int b = -w / 2; b <= w / 2; b++) {
                int xx = x + a, zz = z + b;
                if (p.water(xx, zz)) {
                    int y = p.surface(xx, zz);
                    p.set(xx, y, zz, Pieces.st(Blocks.SPRUCE_PLANKS));
                    for (int k = 1; k < 4; k++) p.set(xx, y + k, zz, Pieces.AIR);
                } else {
                    int g = p.ground(xx, zz);
                    p.set(xx, g - 1, zz, Pieces.st(surface));
                    for (int k = 0; k < 4; k++) p.set(xx, g + k, zz, Pieces.AIR);
                }
            }
    }

    public static void street(Plan p, int x1, int z1, int x2, int z2, int w, Block surface) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + Math.round((float) (x2 - x1) * i / Math.max(1, steps));
            int z = z1 + Math.round((float) (z2 - z1) * i / Math.max(1, steps));
            pave(p, x, z, w, surface);
        }
    }

    /** A long country road, queued in 32-block pieces so it never stalls the server. */
    public static void road(ServerWorld w, BlockPos from, BlockPos to) {
        int x1 = from.getX(), z1 = from.getZ(), x2 = to.getX(), z2 = to.getZ();
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int start = 0; start <= steps; start += 32) {
            final int s0 = start, s1 = Math.min(steps, start + 31);
            BuildQueue.add(w, p -> {
                for (int i = s0; i <= s1; i++) {
                    int x = x1 + Math.round((float) (x2 - x1) * i / Math.max(1, steps));
                    int z = z1 + Math.round((float) (z2 - z1) * i / Math.max(1, steps));
                    pave(p, x, z, 3, i % 7 == 0 ? Blocks.COARSE_DIRT : Blocks.DIRT_PATH);
                    if (i % 28 == 14) {
                        int lx = x + (Math.abs(x2 - x1) > Math.abs(z2 - z1) ? 0 : 3), lz = z + (Math.abs(x2 - x1) > Math.abs(z2 - z1) ? 3 : 0);
                        if (!p.water(lx, lz)) Pieces.lamp(p, lx, lz, Blocks.SPRUCE_FENCE);
                    }
                }
            });
        }
    }
}
