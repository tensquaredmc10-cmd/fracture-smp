package com.fracturesmp.item;

import net.minecraft.entity.TntEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Scheduled sky strikes: the orbital cannon (real falling TNT), the nuke, and story bombings. */
public final class Strikes {
    private Strikes() {}

    private record Pending(ServerWorld world, Vec3d pos, int at, int kind, LivingEntity owner) {}

    private static final List<Pending> QUEUE = new ArrayList<>();
    private static int now = 0;

    public static void tick(MinecraftServer server) {
        now++;
        Iterator<Pending> it = QUEUE.iterator();
        List<Pending> fire = new ArrayList<>();
        while (it.hasNext()) {
            Pending p = it.next();
            if (p.at <= now) {
                fire.add(p);
                it.remove();
            }
        }
        for (Pending p : fire) run(p);
    }

    private static void run(Pending p) {
        ServerWorld w = p.world;
        Vec3d c = p.pos;
        switch (p.kind) {
            case 0 -> { // orbital strike: rings of TNT dropped from the sky, like a real cannon
                double sky = c.y + 55;
                spawnTnt(w, c.x, sky, c.z, p.owner);
                for (int r = 2; r <= 10; r += 2) {
                    int n = (int) Math.round(2 * Math.PI * r / 1.6);
                    for (int i = 0; i < n; i++) {
                        double a = 2 * Math.PI * i / n;
                        spawnTnt(w, c.x + Math.cos(a) * r, sky + r * 0.5, c.z + Math.sin(a) * r, p.owner);
                    }
                }
                w.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 6f, 0.6f);
            }
            case 1 -> { // a single heavy blast (nuke rings and bombing runs)
                w.createExplosion(p.owner, c.x, c.y, c.z, 6.5F, true, World.ExplosionSourceType.TNT);
            }
            case 2 -> { // light bombing used by story set pieces
                w.createExplosion(null, c.x, c.y, c.z, 2.5F, true, World.ExplosionSourceType.TNT);
            }
            default -> {
            }
        }
    }

    private static void spawnTnt(ServerWorld w, double x, double y, double z, LivingEntity owner) {
        TntEntity tnt = new TntEntity(w, x, y, z, owner);
        tnt.setVelocity(0, -1.2, 0);
        tnt.setFuse(80);
        w.spawnEntity(tnt);
    }

    /** Orbital Strike Cannon: arrives after a 3 second countdown. */
    public static void orbital(ServerWorld w, Vec3d target, LivingEntity owner) {
        w.spawnParticles(ParticleTypes.END_ROD, target.x, target.y + 1, target.z, 60, 0.3, 8, 0.3, 0.02);
        QUEUE.add(new Pending(w, target, now + 60, 0, owner));
    }

    /** Nuke Strike: expanding rings of heavy explosions. One use in the whole game. */
    public static void nuke(ServerWorld w, Vec3d target, LivingEntity owner) {
        w.spawnParticles(ParticleTypes.END_ROD, target.x, target.y + 1, target.z, 200, 0.5, 20, 0.5, 0.02);
        int delay = 80;
        QUEUE.add(new Pending(w, target, now + delay, 1, owner));
        for (int r = 6; r <= 30; r += 6) {
            int n = Math.max(6, (int) Math.round(2 * Math.PI * r / 7));
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n;
                QUEUE.add(new Pending(w, target.add(Math.cos(a) * r, 0, Math.sin(a) * r), now + delay + r, 1, owner));
            }
        }
    }

    /** Story bombing run over an area (the Burning of Spawn). */
    public static void bombard(ServerWorld w, BlockPos center, int radius, int seconds) {
        java.util.Random rnd = new java.util.Random(center.asLong());
        int count = radius * 3;
        for (int i = 0; i < count; i++) {
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = Math.sqrt(rnd.nextDouble()) * radius;
            Vec3d p = new Vec3d(center.getX() + Math.cos(a) * r, center.getY(), center.getZ() + Math.sin(a) * r);
            QUEUE.add(new Pending(w, p, now + 20 + rnd.nextInt(Math.max(1, seconds * 20)), 2, null));
        }
    }
}
