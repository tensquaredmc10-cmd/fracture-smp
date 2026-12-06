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
            new Region("ironvale", "Ironvale", 600, -450, 3),
            new Region("sunreach", "Sunreach", -450, 600, 3),
            new Region("ashlands", "The Ashlands", 650, 150, 3),
            new Region("undervault", "The Undervault", 0, -650, 4),
            new Region("fleet_haven", "Fleet Haven", -700, -150, 7),
            new Region("forge", "The Forge", 150, 750, 8),
            new Region("edge", "The Edge", 1500, 0, 9),
            new Region("mandate", "The Mandate", -550, -650, 11),
            new Region("engine_waste", "The Hollow Waste", 650, 750, 12),
            // Season 2: the Outlands, far east of the old world
            new Region("outlands", "The Outlands", 3200, 0, 14),
            new Region("ledger", "The Ledger", 3750, -450, 15),
            new Region("tide_courts", "The Tide Courts", 3150, 650, 16),
            new Region("ashborn", "The Ashborn Hills", 3800, 520, 17),
            new Region("choir", "The Hollow Choir", 2650, -560, 18),
            new Region("seam", "The Seam", 4500, 0, 19));

    /** Season 2 regions get their roads from the Outlands, not from the old Crossroads. */
    public static boolean seasonTwo(Region r) {
        return r.arc >= 14;
    }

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
            // a place only appears when the story reaches it (walking near it early spoils nothing)
            boolean due = r.arc <= s.arc;
            BlockPos c = center(s, r);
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
                if (r.id.equals("outlands")) queueOutlandRoads(w, s);
            });
            return; // one region at a time
        }
    }

    /** Roads from the Crossroads' gates out to every region. */
    static void queueRoads(ServerWorld w, StoryState s) {
        BlockPos o = s.anchor;
        for (Region r : ALL) {
            if (r.id.equals("crossroads") || r.id.equals("hamlets") || seasonTwo(r)) continue;
            double len = Math.sqrt((double) r.x * r.x + (double) r.z * r.z);
            double ux = r.x / len, uz = r.z / len;
            // leave the city through the gate closest to the road's direction
            BlockPos gate = Math.abs(ux) > Math.abs(uz) ? o.add(ux > 0 ? 106 : -106, 0, 0) : o.add(0, 0, uz > 0 ? 106 : -106);
            BlockPos end = o.add((int) Math.round(r.x - ux * 90), 0, (int) Math.round(r.z - uz * 90));
            Roads.road(w, gate, end);
        }
    }

    /** Roads from the Outlands' gates to the other Season 2 regions. */
    static void queueOutlandRoads(ServerWorld w, StoryState s) {
        Region hub = get("outlands");
        BlockPos o = center(s, hub);
        for (Region r : ALL) {
            if (!seasonTwo(r) || r == hub) continue;
            double dx = r.x - hub.x, dz = r.z - hub.z, len = Math.sqrt(dx * dx + dz * dz);
            double ux = dx / len, uz = dz / len;
            BlockPos gate = Math.abs(ux) > Math.abs(uz) ? o.add(ux > 0 ? 106 : -106, 0, 0) : o.add(0, 0, uz > 0 ? 106 : -106);
            BlockPos end = o.add((int) Math.round(dx - ux * 90), 0, (int) Math.round(dz - uz * 90));
            Roads.road(w, gate, end);
        }
    }

    public static boolean busy() {
        return !BuildQueue.idle();
    }
}
