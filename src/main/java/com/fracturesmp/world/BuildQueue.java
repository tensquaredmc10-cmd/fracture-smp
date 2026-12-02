package com.fracturesmp.world;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * Places the map a few thousand blocks per tick so the server never freezes.
 * Work is a queue of tasks; each task plans one building (reading terrain then) and adds block ops.
 * Tasks only run once all earlier ops are placed, so callbacks see finished buildings.
 */
public final class BuildQueue {
    private BuildQueue() {}

    public static int budgetPerTick = 3500;
    public static int errors = 0;

    private static final Deque<Consumer<Plan>> TASKS = new ArrayDeque<>();
    private static final LongArrayList POS = new LongArrayList();
    private static final List<BlockState> STATES = new ArrayList<>();
    private static int cursor = 0;
    private static ServerWorld world;

    public static void add(ServerWorld w, Consumer<Plan> task) {
        world = w;
        TASKS.add(task);
    }

    public static boolean idle() {
        return TASKS.isEmpty() && cursor >= POS.size();
    }

    public static int pending() {
        return TASKS.size() + (POS.size() - cursor) / 1000;
    }

    static void push(long pos, BlockState state) {
        POS.add(pos);
        STATES.add(state);
    }

    public static void tick(MinecraftServer server) {
        if (world == null) return;
        int budget = budgetPerTick;
        int tasksRun = 0;
        while (budget > 0) {
            if (cursor < POS.size()) {
                BlockPos p = BlockPos.fromLong(POS.getLong(cursor));
                BlockState s = STATES.get(cursor);
                cursor++;
                if (world.getBlockState(p) != s) {
                    world.setBlockState(p, s, Block.NOTIFY_LISTENERS | Block.FORCE_STATE);
                    budget--;
                } else {
                    budget -= 0; // already correct: free
                }
                if (cursor >= POS.size()) {
                    POS.clear();
                    STATES.clear();
                    cursor = 0;
                }
            } else if (!TASKS.isEmpty() && tasksRun < 4) {
                Consumer<Plan> t = TASKS.poll();
                tasksRun++;
                try {
                    t.accept(new Plan(world));
                } catch (Exception e) {
                    errors++;
                    com.fracturesmp.FractureMod.LOG.error("A map building task failed", e);
                }
            } else {
                break;
            }
        }
    }

    /** Test helper: run everything right now. */
    public static void flush(MinecraftServer server) {
        int old = budgetPerTick;
        budgetPerTick = Integer.MAX_VALUE / 2;
        for (int i = 0; i < 100000 && !idle(); i++) tick(server);
        budgetPerTick = old;
    }
}
