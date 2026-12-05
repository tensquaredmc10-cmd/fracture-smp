package com.fracturesmp.world;

import com.fracturesmp.quest.SideQuests;
import com.fracturesmp.story.StoryState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Every region of the map, where it sits relative to spawn, and when it gets built:
 * when the story reaches its arc, or as soon as a player travels within 400 blocks.
 */
public final class Regions {
    private Regions() {}

    public record Region(String id, String name, int x, int z, int arc) {}

    public static final List<Region> ALL = List.of(
            new Region("crossroads", "The Crossroads", 0, 0, 1),
            new Region("hamlets", "The Hamlets", 0, 0, 1),
            new Region("ironvale", "Ironvale", 320, -260, 3),
            new Region("sunreach", "Sunreach", -220, 300, 3),
            new Region("ashlands", "The Ashlands", 300, 0, 3),
            new Region("undervault", "The Undervault", 0, -300, 4),
            new Region("fleet_haven", "Fleet Haven", -380, -70, 7),
            new Region("forge", "The Forge", 0, 360, 8),
            new Region("edge", "The Edge", 900, 0, 9),
            new Region("mandate", "The Mandate", -260, -260, 11),
            new Region("engine_waste", "The Hollow Waste", 300, 300, 12));

    private static boolean restarted = true;

    public static Region get(String id) {
        for (Region r : ALL) if (r.id.equals(id)) return r;
        return null;
    }

    public static BlockPos center(StoryState s, Region r) {
        return new BlockPos(s.anchor.getX() + r.x, 0, s.anchor.getZ() + r.z);
    }

    public static void tick(MinecraftServer server, int ticks) {
        if (ticks % 40 != 0) return;
        StoryState s = StoryState.get(server);
        if (!s.started) return;
        if (restarted) {
            s.regionsQueued.removeIf(id -> !s.regionsBuilt.contains(id)); // work in memory was lost on restart
            restarted = false;
        }
        ServerWorld w = server.getOverworld();
        if (BuildQueue.pending() > 400) return;
        for (Region r : ALL) {
            if (s.regionsQueued.contains(r.id)) continue;
            if (!r.id.equals("crossroads") && !s.regionsBuilt.contains("crossroads")) return; // spawn city first
            boolean due = r.arc <= s.arc;
            BlockPos c = center(s, r);
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                double dx = p.getX() - c.getX(), dz = p.getZ() - c.getZ();
                if (dx * dx + dz * dz < 400 * 400) due = true;
            }
            if (!due) continue;
            s.regionsQueued.add(r.id);
            s.markDirty();
            if (!r.id.equals("crossroads") && !r.id.equals("hamlets"))
                server.getPlayerManager().broadcast(Text.literal("The world stirs: " + r.name + " is rising...").formatted(Formatting.DARK_GRAY, Formatting.ITALIC), false);
            Cities.queue(w, r.id, c, () -> {
                s.regionsBuilt.add(r.id);
                s.markDirty();
                SideQuests.onRegionBuilt(server, r.id);
                com.fracturesmp.shop.Shops.onRegionBuilt(server, r.id);
                if (r.id.equals("crossroads")) queueRoads(w, s);
            });
            return; // one region at a time
        }
    }

    /** Roads from the Crossroads' gates out to every region. */
    static void queueRoads(ServerWorld w, StoryState s) {
        BlockPos o = s.anchor;
        BlockPos north = o.add(0, 0, -106), south = o.add(0, 0, 106), east = o.add(106, 0, 0), west = o.add(-106, 0, 0);
        Roads.road(w, east, o.add(300 - 50, 0, 0));
        Roads.road(w, o.add(300 + 50, 0, 0), o.add(900 - 20, 0, 0));
        Roads.road(w, north, o.add(0, 0, -280));
        Roads.road(w, north.add(10, 0, 0), o.add(320 - 70, 0, -260 + 70));
        Roads.road(w, north.add(-10, 0, 0), o.add(-260 + 66, 0, -260 + 66));
        Roads.road(w, west, o.add(-380 + 50, 0, -70));
        Roads.road(w, south, o.add(0, 0, 360 - 40));
        Roads.road(w, south.add(-10, 0, 0), o.add(-220 + 50, 0, 300 - 50));
        Roads.road(w, south.add(10, 0, 0), o.add(300 - 30, 0, 300 - 30));
    }

    public static boolean busy() {
        return !BuildQueue.idle();
    }
}
