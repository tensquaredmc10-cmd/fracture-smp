package com.fracturesmp.item.strike;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Runs the orbital strikes in flight (the strike rods Rook sells from Arc 12). */
public final class Strikes {
    private Strikes() {}

    static final List<OrbitalStrike> ACTIVE = new ArrayList<>();

    /** Start a strike at a spot (also used by the tests). */
    public static void launch(net.minecraft.server.world.ServerWorld w, net.minecraft.util.math.Vec3d at, java.util.UUID owner, ShotType type) {
        ACTIVE.add(new OrbitalStrike(w, at, owner, type));
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Strikes::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            ACTIVE.forEach(OrbitalStrike::cleanup);
            ACTIVE.clear();
        });
    }

    private static void tick(MinecraftServer server) {
        Iterator<OrbitalStrike> it = ACTIVE.iterator();
        while (it.hasNext()) {
            OrbitalStrike s = it.next();
            boolean done;
            try {
                done = s.tick(server);
            } catch (Exception e) {
                s.cleanup();
                done = true;
            }
            if (done) it.remove();
        }
    }
}
