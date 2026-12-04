package com.fracturesmp.world;

import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;

/** Every doorway the generator makes, so tests can walk up to each one and check it is really usable. */
public final class Entrances {
    private Entrances() {}

    public record Entry(BlockPos door, Direction out) {}

    public static final List<Entry> ALL = new ArrayList<>();

    public static synchronized void add(int x, int y, int z, Direction out) {
        ALL.add(new Entry(new BlockPos(x, y, z), out));
    }

    /** Last step of every region: reopen any doorway that something built later stepped on. */
    public static void reopenAll(Plan p) {
        ServerWorld w = p.w;
        List<Entry> copy;
        synchronized (Entrances.class) {
            copy = new ArrayList<>(ALL);
        }
        for (Entry e : copy) {
            BlockPos d = e.door(), out = d.offset(e.out()), in = d.offset(e.out().getOpposite());
            if (usable(w, e)) continue;
            for (BlockPos c : new BlockPos[]{d, out, in}) {
                for (int k = 0; k <= 1; k++) {
                    BlockPos q = c.up(k);
                    if (c == d && w.getBlockState(q).getBlock() instanceof net.minecraft.block.DoorBlock) continue;
                    if (!open(w, q)) p.set(q, net.minecraft.block.Blocks.AIR.getDefaultState());
                }
            }
            if (w.getBlockState(out.down()).getCollisionShape(w, out.down()).isEmpty()) p.set(out.down(), net.minecraft.block.Blocks.STONE_BRICKS.getDefaultState());
        }
    }

    private static boolean open(ServerWorld w, BlockPos p) {
        BlockState s = w.getBlockState(p);
        return s.getCollisionShape(w, p).isEmpty() || s.getBlock() instanceof net.minecraft.block.DoorBlock;
    }

    /** Standing outside, can you step through the door into the room? */
    public static boolean usable(ServerWorld w, Entry e) {
        BlockPos d = e.door(), out = d.offset(e.out()), in = d.offset(e.out().getOpposite());
        boolean doorway = open(w, d) && open(w, d.up());
        boolean outside = open(w, out) && open(w, out.up()) && !w.getBlockState(out.down()).getCollisionShape(w, out.down()).isEmpty();
        boolean inside = open(w, in) && open(w, in.up());
        return doorway && outside && inside;
    }

    /** "ok/total" plus the first few failures, for logs and test messages. */
    public static String report(ServerWorld w) {
        int ok = 0;
        StringBuilder bad = new StringBuilder();
        int shown = 0;
        for (Entry e : ALL) {
            if (usable(w, e)) ok++;
            else if (shown++ < 5) bad.append(' ').append(e.door().toShortString()).append(e.out().asString().charAt(0));
        }
        return ok + "/" + ALL.size() + (bad.length() > 0 ? " blocked:" + bad : "");
    }

    public static int blocked(ServerWorld w) {
        int n = 0;
        for (Entry e : ALL) if (!usable(w, e)) n++;
        return n;
    }
}
