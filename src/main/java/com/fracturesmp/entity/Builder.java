package com.fracturesmp.entity;

import net.minecraft.block.Blocks;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.pathing.Path;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Building like a PvP player, always with temporary blocks that crumble after a few seconds:
 *  - Mace roof: a block slapped over their head (or a cobweb) when you dive at them.
 *  - Cover walls: a quick wall between you and them while they eat, drink or run.
 *  - Bridge & pillar: bridge a gap to reach you, pillar up when you're above them.
 * Only fighters who carry blocks (rank 3+) build, and each move has a human cooldown and a chance to be too slow.
 */
final class Builder {
    private Builder() {}

    private static final class Cds { int roof, wall, bridge, active; boolean crouching; BlockPos goal; }

    private static final Map<FighterEntity, Cds> CDS = new WeakHashMap<>();

    private static Cds cds(FighterEntity f) {
        return CDS.computeIfAbsent(f, k -> new Cds());
    }

    static void tick(FighterEntity f) {
        Cds c = cds(f);
        if (c.roof > 0) c.roof--;
        if (c.wall > 0) c.wall--;
        if (c.bridge > 0) c.bridge--;
    }

    private static boolean free(ServerWorld sw, BlockPos p) {
        return sw.getBlockState(p).isAir() && sw.getFluidState(p).isEmpty();
    }

    private static void place(FighterEntity f, ServerWorld sw, BlockPos p, int ttl) {
        BotLife.placeTemp(f, sw, p, Blocks.COBBLESTONE, ttl);
        f.blocks--;
        f.swingHand(Hand.MAIN_HAND);
        sw.playSound(null, p, SoundEvents.BLOCK_STONE_PLACE, SoundCategory.HOSTILE, 1f, 0.9f + f.getRandom().nextFloat() * 0.2f);
    }

    /** You're diving at them with a mace: a roof over their head so you land on stone, or a web if they're out of blocks. */
    static void maceRoof(FighterEntity f, ServerWorld sw, LivingEntity t) {
        Cds c = cds(f);
        if (c.roof > 0 || f.rank < 3 || (f.blocks <= 0 && f.webs <= 0)) return;
        if (!t.getMainHandStack().isOf(Items.MACE)) return;
        double above = t.getY() - f.getY();
        double dx = t.getX() - f.getX(), dz = t.getZ() - f.getZ();
        if (above < 3.5 || above > 14 || dx * dx + dz * dz > 3.0 * 3.0 || t.getVelocity().y > 0.1) return;
        c.roof = 20; // one look per second: did they see it coming?
        double read = !Humanity.ENABLED ? 1.0 : f.rank >= 8 ? 0.6 : f.rank >= 5 ? 0.45 : 0.3;
        if (f.getRandom().nextDouble() >= read) return;
        c.roof = 140;
        BlockPos head = f.getBlockPos().up(2);
        if (f.blocks > 0) {
            if (free(sw, head)) place(f, sw, head, 100);
            // you're coming in at an angle: cover that side too
            int sx = (int) Math.signum(Math.round(dx)), sz = (int) Math.signum(Math.round(dz));
            BlockPos side = head.add(sx, 0, sz);
            if ((sx != 0 || sz != 0) && f.blocks > 0 && free(sw, side)) place(f, sw, side, 100);
        } else if (free(sw, head)) {
            f.webs--;
            f.swingHand(Hand.MAIN_HAND);
            BotLife.placeTemp(f, sw, head, Blocks.COBWEB, 100);
            sw.playSound(null, head, SoundEvents.BLOCK_WOOL_PLACE, SoundCategory.HOSTILE, 1f, 0.8f);
        }
    }

    /** Eating, drinking or running: a 3-wide, 2-high wall between you and them to block hits and arrows for a few seconds. */
    static void coverWall(FighterEntity f, ServerWorld sw, LivingEntity t) {
        Cds c = cds(f);
        if (c.wall > 0 || f.rank < 4 || f.blocks < 6 || !f.isOnGround()) return;
        double dx = t.getX() - f.getX(), dz = t.getZ() - f.getZ(), d = Math.sqrt(dx * dx + dz * dz);
        if (d < 2.5 || d > 14 || Math.abs(t.getY() - f.getY()) > 3) return;
        if (Humanity.ENABLED && f.getRandom().nextDouble() < 0.35) { c.wall = 60; return; } // didn't think of it this time
        c.wall = 300;
        double ux = dx / d, uz = dz / d;
        BlockPos base = BlockPos.ofFloored(f.getX() + ux * 1.6, f.getY(), f.getZ() + uz * 1.6);
        // the wall runs across the line to you
        int px = (int) Math.round(-uz), pz = (int) Math.round(ux);
        if (px == 0 && pz == 0) px = 1;
        for (int i = -1; i <= 1; i++) {
            for (int y = 0; y <= 1; y++) {
                BlockPos p = base.add(px * i, y, pz * i);
                if (f.blocks <= 0) return;
                if (free(sw, p) && !f.getBoundingBox().intersects(new net.minecraft.util.math.Box(p))) place(f, sw, p, 120);
            }
        }
    }

    /**
     * Can't walk to you: bridge across the gap toward you, or pillar up when you're above. Returns true while building
     * (the fighter does nothing else that tick).
     */
    static boolean bridgeOrPillar(FighterEntity f, ServerWorld sw, LivingEntity t, double dist) {
        Cds c = cds(f);
        if (f.rank < 3 || f.blocks <= 0 || dist > 24) { c.active = 0; return false; }
        boolean continuing = c.active > 0;
        if (continuing) {
            c.active--;
            if (c.bridge > 0) { // between blocks: keep edging out onto the last one, don't walk back
                f.getNavigation().stop();
                if (c.goal != null) f.getMoveControl().moveTo(c.goal.getX() + 0.5, c.goal.getY(), c.goal.getZ() + 0.5, 0.5);
                f.getLookControl().lookAt(t, 30f, 30f);
                return true;
            }
        } else {
            if (c.bridge > 0) return false;
            Path path = f.getNavigation().getCurrentPath();
            if (path == null || path.reachesTarget()) return false; // it can walk there (or isn't trying to)
            if (!Tactics.mayCommit(f, sw, t)) return false; // not its turn: it waits in the ring
        }
        double dx = t.getX() - f.getX(), dz = t.getZ() - f.getZ(), h = Math.sqrt(dx * dx + dz * dz);
        double above = t.getY() - f.getY();
        // you're up on something they can't climb: pillar up beside you
        if (above >= 2.5 && h < 4.5 && f.isOnGround() && t.isOnGround()) { // standing up there, not mid-jump
            BlockPos feet = f.getBlockPos();
            if (!free(sw, feet) || !free(sw, feet.up(2))) return false;
            c.bridge = 7; // a block every few ticks, like jump-placing
            f.getNavigation().stop();
            f.getJumpControl().setActive();
            f.setPosition(f.getX(), feet.getY() + 1.0, f.getZ());
            place(f, sw, feet, 400);
            c.goal = null;
            c.active = 10;
            return true;
        }
        // a gap between you: bridge toward you
        if (h < 2 || Math.abs(above) > 3 || !f.isOnGround()) return continuing; // mid-step on the bridge: hold on
        int sx = (int) Math.round(dx / h), sz = (int) Math.round(dz / h);
        if (sx == 0 && sz == 0) return false;
        BlockPos at = f.getBlockPos();
        BlockPos front = at.add(sx, 0, sz), under = front.down();
        if (!free(sw, front) || !free(sw, front.up())) return false;
        if (!free(sw, under)) {
            // solid ground ahead (or the block it just placed): walk on
            if (continuing) {
                f.getNavigation().stop();
                f.getMoveControl().moveTo(front.getX() + 0.5, front.getY(), front.getZ() + 0.5, 0.6);
                c.goal = front;
                return true;
            }
            return false;
        }
        boolean gap = free(sw, under.down()) && free(sw, under.down(2));
        if (!gap) { c.active = 0; return false; }
        c.bridge = 5;
        f.getNavigation().stop();
        f.setSprinting(false);
        f.setSneaking(true); // crouch-bridging like a careful player
        c.crouching = true;
        f.getLookControl().lookAt(under.getX() + 0.5, under.getY() + 0.5, under.getZ() + 0.5);
        place(f, sw, under, 600);
        f.getMoveControl().moveTo(front.getX() + 0.5, front.getY(), front.getZ() + 0.5, 0.5);
        c.goal = front;
        c.active = 12;
        return true;
    }

    /** Its path to you stops short (a gap, a wall): no point charging, build or go round instead. */
    static boolean blocked(FighterEntity f) {
        if (cds(f).active > 0) return true; // busy bridging or pillaring
        Path path = f.getNavigation().getCurrentPath();
        return path != null && !path.reachesTarget();
    }

    /** Stand up again once there's nothing to bridge. */
    static void stopCrouching(FighterEntity f) {
        Cds c = cds(f);
        if (c.crouching && c.bridge <= 0) { c.crouching = false; f.setSneaking(false); }
    }
}
