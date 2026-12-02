package com.fracturesmp.world;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Heightmap;

import java.util.Random;

/** A drawing surface for one building: reads terrain, writes block ops into the BuildQueue. */
public final class Plan {
    public final ServerWorld w;
    public final Random rnd;

    public Plan(ServerWorld w) {
        this.w = w;
        this.rnd = new Random();
    }

    public Plan seed(long s) {
        rnd.setSeed(s);
        return this;
    }

    public void set(int x, int y, int z, BlockState s) {
        BuildQueue.push(BlockPos.asLong(x, y, z), s);
    }

    public void set(BlockPos p, BlockState s) {
        BuildQueue.push(p.asLong(), s);
    }

    public void fill(int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) set(x, y, z, s);
    }

    public void air(int x1, int y1, int z1, int x2, int y2, int z2) {
        fill(x1, y1, z1, x2, y2, z2, Blocks.AIR.getDefaultState());
    }

    /** Solid ground at x,z (ignores trees, leaves, plants and snow). Loads the chunk if needed. */
    public int ground(int x, int z) {
        w.getChunk(x >> 4, z >> 4);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos.Mutable m = new BlockPos.Mutable(x, y, z);
        for (int i = 0; i < 40 && y > w.getBottomY() + 1; i++) {
            m.setY(y);
            BlockState s = w.getBlockState(m);
            if (s.isIn(BlockTags.LOGS) || s.isIn(BlockTags.LEAVES) || s.isAir() || s.isReplaceable() || s.isOf(Blocks.SNOW) || s.isIn(BlockTags.FLOWERS)) y--;
            else break;
        }
        return y + 1;
    }

    /** Top of water or ground (used for harbours). */
    public int surface(int x, int z) {
        w.getChunk(x >> 4, z >> 4);
        return w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z);
    }

    public boolean water(int x, int z) {
        int y = surface(x, z) - 1;
        return !w.getBlockState(new BlockPos(x, y, z)).getFluidState().isEmpty();
    }

    /** Average ground over a rectangle (for building foundations). */
    public int avgGround(int x1, int z1, int x2, int z2) {
        int sum = 0, n = 0;
        for (int x = x1; x <= x2; x += Math.max(1, (x2 - x1) / 3))
            for (int z = z1; z <= z2; z += Math.max(1, (z2 - z1) / 3)) {
                sum += ground(x, z);
                n++;
            }
        return n == 0 ? ground(x1, z1) : Math.round((float) sum / n);
    }

    /** Fills from y-1 down to the ground so nothing floats, and clears the volume above. */
    public void foundation(int x1, int z1, int x2, int z2, int y, BlockState fill, int clearHeight) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
                int g = ground(x, z);
                for (int yy = Math.min(g, y - 1); yy < y; yy++) set(x, yy, z, fill);
                for (int yy = y; yy < y + clearHeight; yy++) set(x, yy, z, Blocks.AIR.getDefaultState());
                if (g > y + clearHeight) for (int yy = y + clearHeight; yy < g; yy++) set(x, yy, z, Blocks.AIR.getDefaultState());
            }
    }
}
