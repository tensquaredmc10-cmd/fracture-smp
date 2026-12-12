package com.fracturesmp.story;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * Big live moments in the world: quakes, meteor showers, burning cities, lightning storms, eclipses.
 * Triggered by story ops: quake:ticks, meteors:place:count, burn:place:radius, lightning:place:count, eclipse:ticks, storm.
 */
public final class WorldEvents {
    private WorldEvents() {}

    private record Meteor(ServerWorld w, Vec3d target, int delay) {}

    private static int quake = 0, quakeLength = 0;
    private static final List<Meteor> meteors = new ArrayList<>();

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(WorldEvents::tick);
    }

    private static void tick(MinecraftServer server) {
        if (quake > 0) {
            quake--;
            int elapsed = quakeLength - quake;
            Random r = server.getOverworld().random;
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (quake % 3 == 0 && p.isOnGround()) {
                    p.addVelocity((r.nextDouble() - 0.5) * 0.12, 0.04, (r.nextDouble() - 0.5) * 0.12);
                    p.knockedBack = true; // only sync on an actual shove, so movement doesn't rubber-band
                }
                // one deep rumble every 4 seconds (it is a long sound: playing it every second stacked into a hiss)
                if (elapsed % 80 == 1) p.getEntityWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_WARDEN_EMERGE, SoundCategory.AMBIENT, 0.45f, 0.55f);
                // and short low thuds from the ground around you in between
                if (elapsed % 17 == 9 && r.nextBoolean())
                    p.getEntityWorld().playSound(null, p.getX() + r.nextInt(13) - 6, p.getY() - 2, p.getZ() + r.nextInt(13) - 6, SoundEvents.BLOCK_DEEPSLATE_BREAK, SoundCategory.AMBIENT, 0.6f, 0.5f);
                if (quake % 6 == 0 && p.getEntityWorld() instanceof ServerWorld sw)
                    sw.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX() + r.nextInt(17) - 8, p.getY(), p.getZ() + r.nextInt(17) - 8, 2, 0.5, 0.1, 0.5, 0.01);
            }
        }
        if (meteors.isEmpty()) return;
        List<Meteor> next = new ArrayList<>();
        for (Meteor m : meteors) {
            if (m.delay() > 0) {
                next.add(new Meteor(m.w(), m.target(), m.delay() - 1));
                if (m.delay() < 30) {
                    double h = m.delay() * 3.0;
                    m.w().spawnParticles(ParticleTypes.FLAME, m.target().x + h * 0.4, m.target().y + h, m.target().z, 8, 0.4, 0.4, 0.4, 0.02);
                    m.w().spawnParticles(ParticleTypes.LARGE_SMOKE, m.target().x + h * 0.4, m.target().y + h, m.target().z, 3, 0.3, 0.3, 0.3, 0.01);
                }
                continue;
            }
            Vec3d at = m.target();
            m.w().createExplosion(null, at.x, at.y, at.z, 2.5F, true, net.minecraft.world.World.ExplosionSourceType.NONE);
            m.w().playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.AMBIENT, 4f, 0.6f);
        }
        meteors.clear();
        meteors.addAll(next);
    }

    public static void quake(int ticks) {
        if (ticks > quake) quakeLength = ticks;
        quake = Math.max(quake, ticks);
    }

    public static void meteors(ServerWorld w, BlockPos c, int count, int radius) {
        Random r = w.random;
        for (int i = 0; i < count; i++) {
            int x = c.getX() + r.nextInt(radius * 2 + 1) - radius, z = c.getZ() + r.nextInt(radius * 2 + 1) - radius;
            int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            meteors.add(new Meteor(w, new Vec3d(x + 0.5, y, z + 0.5), 20 + i * 12 + r.nextInt(20)));
        }
    }

    /** Set a district on fire: fire on top of random flammable blocks around the place. */
    public static void burn(ServerWorld w, BlockPos c, int radius, int fires) {
        Random r = w.random;
        int lit = 0;
        for (int i = 0; i < fires * 8 && lit < fires; i++) {
            int x = c.getX() + r.nextInt(radius * 2 + 1) - radius, z = c.getZ() + r.nextInt(radius * 2 + 1) - radius;
            int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos top = new BlockPos(x, y, z);
            BlockState under = w.getBlockState(top.down());
            if (w.getBlockState(top).isAir() && (under.isBurnable() || under.isSolidBlock(w, top.down()))) {
                w.setBlockState(top, Blocks.FIRE.getDefaultState());
                lit++;
            }
        }
    }

    public static void lightning(ServerWorld w, BlockPos c, int count, int radius) {
        Random r = w.random;
        for (int i = 0; i < count; i++) {
            int x = c.getX() + r.nextInt(radius * 2 + 1) - radius, z = c.getZ() + r.nextInt(radius * 2 + 1) - radius;
            LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
            if (bolt == null) continue;
            bolt.refreshPositionAfterTeleport(x + 0.5, w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5);
            bolt.setCosmetic(true);
            w.spawnEntity(bolt);
        }
    }

    /** The sky goes dark: night, darkness pulses on every player for a while. */
    public static void eclipse(MinecraftServer server, int ticks) {
        server.getOverworld().setTimeOfDay(18000);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, ticks, 0, false, false));
            p.getEntityWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMBIENT_CAVE.value(), SoundCategory.AMBIENT, 1f, 0.5f);
        }
    }
}
