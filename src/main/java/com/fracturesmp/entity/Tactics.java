package com.fracturesmp.entity;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Team play for fighters that share a target, like a squad of real players instead of a swarm:
 *  - Take turns: only a few fight you up close at once (more when you're weak or busy eating); the rest hold a ring
 *    around you, spread out so you can't just run one way, and step in when an attacker drops out.
 *  - Flank: attackers come at you from different sides, and walk round a raised shield instead of hitting it.
 *  - Read the fight: when you eat, drink or get low, more of them commit at once; with a mace in hand they keep wider.
 *  - Terrain: ring spots are picked on solid, dry ground, never over a drop, and good fighters prefer the high ground.
 *  - Smart retreats: a hurt fighter runs to its friends (a medic first), not just straight away from you.
 * The cap on attackers is what keeps a 1v30 winnable: smarter, not more at once.
 */
public final class Tactics {
    private Tactics() {}

    /** The finale war: more of them at once, and anyone may mace-dive. Pure chaos. */
    public static boolean warMode = false;

    private record Slot(boolean attack, double angle) {}

    private static final class Plan {
        long time;
        final Map<UUID, Slot> slots = new HashMap<>();
    }

    private static final Map<UUID, Plan> PLANS = new HashMap<>();
    private static final Map<UUID, Vec3d> SPOTS = new HashMap<>();
    private static final Map<UUID, Long> SPOT_TIME = new HashMap<>();

    private static Vec3d pos(LivingEntity e) {
        return new Vec3d(e.getX(), e.getY(), e.getZ());
    }

    /** You're open: eating, drinking, or low. */
    static boolean vulnerable(LivingEntity t) {
        if (t.getHealth() <= 7F) return true;
        if (!t.isUsingItem()) return false;
        var item = t.getActiveItem();
        return item.contains(DataComponentTypes.FOOD) || item.isOf(Items.POTION);
    }

    private static double bearing(LivingEntity from, LivingEntity t) {
        return Math.atan2(from.getZ() - t.getZ(), from.getX() - t.getX());
    }

    private static Plan plan(ServerWorld sw, LivingEntity t) {
        long now = sw.getTime();
        Plan p = PLANS.get(t.getUuid());
        if (p != null && now - p.time < 10) return p;
        Plan prev = p;
        if (PLANS.size() > 64) PLANS.values().removeIf(old -> now - old.time > 200);
        p = new Plan();
        p.time = now;
        List<FighterEntity> squad = new ArrayList<>(sw.getEntitiesByClass(FighterEntity.class, t.getBoundingBox().expand(28),
                f -> f.isAlive() && !f.passive && !f.surrendered && f.getTarget() == t && f.life.retreat <= 0));
        squad.sort(Comparator.comparingDouble(f -> f.squaredDistanceTo(t)));
        int cap = warMode ? (vulnerable(t) ? 12 : 8) : vulnerable(t) ? 5 : 3;
        // whoever already has a turn keeps it (no swapping places every half second), then the closest fill the gaps
        List<FighterEntity> attackers = new ArrayList<>();
        if (prev != null) for (FighterEntity f : squad) {
            Slot was = prev.slots.get(f.getUuid());
            if (was != null && was.attack() && attackers.size() < cap) attackers.add(f);
        }
        for (FighterEntity f : squad) if (attackers.size() < cap && !attackers.contains(f)) attackers.add(f);
        List<FighterEntity> waiters = new ArrayList<>();
        for (FighterEntity f : squad) if (!attackers.contains(f)) waiters.add(f);
        spread(p, t, attackers, true);
        spread(p, t, waiters, false);
        PLANS.put(t.getUuid(), p);
        return p;
    }

    /** Evenly spaced angles around the target, handed out in the order the fighters already stand so nobody crosses paths. */
    private static void spread(Plan p, LivingEntity t, List<FighterEntity> group, boolean attack) {
        if (group.isEmpty()) return;
        group.sort(Comparator.comparingDouble(f -> bearing(f, t)));
        double start = bearing(group.get(0), t);
        double step = Math.PI * 2 / group.size();
        for (int i = 0; i < group.size(); i++) p.slots.put(group.get(i).getUuid(), new Slot(attack, start + step * i));
    }

    /** Big committing moves (mace dive, spear charge, pearl in) are for whoever's turn it is, not the ones waiting. */
    static boolean mayCommit(FighterEntity f, ServerWorld sw, LivingEntity t) {
        if (warMode) return true;
        Slot s = plan(sw, t).slots.get(f.getUuid());
        return s == null || s.attack();
    }

    /**
     * Where this fighter should go instead of straight at you, or null to fight normally (it's an attacker in position,
     * or you came to it).
     */
    static Vec3d moveTo(FighterEntity f, ServerWorld sw, LivingEntity t, double dist) {
        Slot s = plan(sw, t).slots.get(f.getUuid());
        if (s == null) return null;
        Vec3d tp = pos(t);
        if (s.attack()) {
            // a raised shield they can't break: walk round to your side instead of hitting it
            if (f.rank >= 3 && t.isBlocking() && !(f.axeBreaker && !f.axe.isEmpty()) && dist < 6 && dist > 1.6) {
                Vec3d look = t.getRotationVector().multiply(1, 0, 1);
                if (look.lengthSquared() > 1.0E-4) {
                    Vec3d side = new Vec3d(-look.z, 0, look.x).normalize().multiply(s.angle() > 0 ? 2.2 : -2.2);
                    return tp.add(side).subtract(look.normalize().multiply(1.2));
                }
            }
            // come at you from its own side, not in a line with the others
            if (f.rank >= 3 && dist > 4.5 && dist < 18) return tp.add(Math.cos(s.angle()) * 2.0, 0, Math.sin(s.angle()) * 2.0);
            return null;
        }
        // waiting its turn: it keeps to the ring (it still swings back if you come into its reach)
        long now = sw.getTime();
        Long at = SPOT_TIME.get(f.getUuid());
        Vec3d spot = SPOTS.get(f.getUuid());
        if (spot == null || at == null || now - at >= 10 || spot.squaredDistanceTo(tp) > 14 * 14 || spot.squaredDistanceTo(tp) < 4 * 4) {
            double r = 7 + (t.getMainHandStack().isOf(Items.MACE) ? 2.5 : 0) + (vulnerable(t) ? -2.5 : 0);
            spot = ringSpot(f, sw, t, s.angle(), r);
            SPOTS.put(f.getUuid(), spot);
            SPOT_TIME.put(f.getUuid(), now);
            if (SPOTS.size() > 256) { SPOTS.clear(); SPOT_TIME.clear(); }
        }
        return spot;
    }

    /** A ring spot on solid, dry ground with room to stand, never off an edge; good fighters take the high ground. */
    private static Vec3d ringSpot(FighterEntity f, ServerWorld sw, LivingEntity t, double angle, double r) {
        Vec3d best = null;
        double bestScore = -1e9;
        int ty = MathHelper.floor(t.getY());
        for (double da : new double[]{0, 0.35, -0.35, 0.7, -0.7}) {
            double a = angle + da;
            int x = MathHelper.floor(t.getX() + Math.cos(a) * r), z = MathHelper.floor(t.getZ() + Math.sin(a) * r);
            for (int y = ty + 4; y >= ty - 4; y--) {
                BlockPos ground = new BlockPos(x, y, z);
                if (sw.getBlockState(ground).getCollisionShape(sw, ground).isEmpty()) continue;
                BlockPos feet = ground.up(), head = feet.up();
                if (!sw.getBlockState(feet).getCollisionShape(sw, feet).isEmpty()) break; // inside a wall here
                if (!sw.getBlockState(head).getCollisionShape(sw, head).isEmpty()) break;
                if (!sw.getFluidState(feet).isEmpty() || !sw.getFluidState(ground).isEmpty()) break; // no water or lava
                double score = -Math.abs(da) * 2;
                if (f.rank >= 4) score += Math.min(3, feet.getY() - t.getY()) * 0.6; // high ground
                if (score > bestScore) {
                    bestScore = score;
                    best = new Vec3d(x + 0.5, feet.getY(), z + 0.5);
                }
                break;
            }
        }
        return best;
    }

    /** A hurt fighter runs to its friends (a medic first), keeping them between itself and you. Null = nobody to run to. */
    static Vec3d retreatPoint(FighterEntity f, ServerWorld sw, LivingEntity t) {
        FighterEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (FighterEntity a : sw.getEntitiesByClass(FighterEntity.class, f.getBoundingBox().expand(32),
                a -> a != f && a.isAlive() && a.hostile == f.hostile && !a.passive && !a.surrendered && a.life.retreat <= 0)) {
            if (a.squaredDistanceTo(t) < 5 * 5) continue; // that friend is in the middle of the fight
            double score = Math.sqrt(a.squaredDistanceTo(f)) - (a.canMedic ? 100 : 0);
            if (score < bestScore) { bestScore = score; best = a; }
        }
        if (best == null) return null;
        Vec3d away = pos(best).subtract(pos(t)).multiply(1, 0, 1);
        if (away.lengthSquared() < 1.0E-4) return pos(best);
        return pos(best).add(away.normalize().multiply(3));
    }
}
