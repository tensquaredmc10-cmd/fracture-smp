package com.fracturesmp.world;

import com.fracturesmp.FractureConfig;
import com.fracturesmp.entity.FighterEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.mob.ElderGuardianEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.entity.raid.RaiderEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps naturally spawned vanilla hostile mobs rare: only a few (config mobCap, default 4) around each player at a time
 * (trial chambers, dungeon spawners, spawn eggs and commands are never affected),
 * so the world stays quiet and the story's fighters are the real threat.
 * Bosses, raids, named or persistent mobs and the mod's own fighters are never touched.
 */
public final class MobLimiter {
    private MobLimiter() {}

    private static final List<MobEntity> PENDING = new ArrayList<>();
    private static final List<Entity> DOOMED = new ArrayList<>();

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            // No villagers or wandering traders on this server: the story's own traders do the trading.
            if (entity instanceof net.minecraft.entity.passive.VillagerEntity || entity instanceof net.minecraft.entity.passive.WanderingTraderEntity) {
                DOOMED.add(entity); // removed next tick: never inside the chunk-load callback
                return;
            }
            if (FractureConfig.mobCap >= 0 && counts(entity)) PENDING.add((MobEntity) entity);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!DOOMED.isEmpty()) {
                for (Entity e : new ArrayList<>(DOOMED)) if (!e.isRemoved()) e.discard();
                DOOMED.clear();
            }
            if (PENDING.isEmpty()) return;
            List<MobEntity> batch = new ArrayList<>(PENDING);
            PENDING.clear();
            for (MobEntity m : batch) {
                if (m.isRemoved() || !(m.getEntityWorld() instanceof ServerWorld w)) continue;
                ServerPlayerEntity p = (ServerPlayerEntity) w.getClosestPlayer(m, 128);
                if (p == null) continue; // far from everyone: vanilla despawning handles it
                int near = w.getEntitiesByClass(MobEntity.class, p.getBoundingBox().expand(96), e -> e != m && e.isAlive() && counts(e)).size();
                if (near >= FractureConfig.mobCap) m.discard();
            }
        });
    }

    public static boolean isLimited(Entity e) {
        return counts(e);
    }

    /** A plain vanilla hostile mob that natural spawning produced. */
    static boolean counts(Entity e) {
        if (!(e instanceof MobEntity m) || !(e instanceof Monster) || e instanceof FighterEntity) return false;
        if (m.isPersistent() || m.hasCustomName()) return false;
        if (!m.getCommandTags().contains("fracture_natural")) return false; // spawners, trial chambers, eggs, commands: leave alone
        if (e instanceof WitherEntity || e instanceof EnderDragonEntity || e instanceof WardenEntity || e instanceof ElderGuardianEntity) return false;
        if (e instanceof RaiderEntity r && r.getRaid() != null) return false;
        return true;
    }
}
