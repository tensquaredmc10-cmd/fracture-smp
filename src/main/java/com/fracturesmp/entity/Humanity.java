package com.fracturesmp.entity;

import com.fracturesmp.story.Characters;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * What makes a fighter feel like a person instead of a mob: a personality, hesitation when a fight starts,
 * missed swings, looking around, crouch-spamming, jump-strafing, mercy when begged, and getting tilted.
 * Switched off in the automated tests so the combat tests stay exact.
 */
public final class Humanity {
    private Humanity() {}

    public static final boolean ENABLED = System.getProperty("fabric-api.gametest") == null;

    public enum Mood { NICE, RUDE, SHY }

    public enum Personality {
        COCKY(Mood.RUDE), TRYHARD(Mood.RUDE), FRIENDLY(Mood.NICE), CHILL(Mood.NICE), CAUTIOUS(Mood.SHY);
        public final Mood mood;

        Personality(Mood m) {
            this.mood = m;
        }
    }

    /** Per-fighter runtime state (not saved: a fighter that reloads is a little calmer, like a rejoining player). */
    public static final class H {
        int lookTicks;
        double lookX, lookY, lookZ;
        public int crouch;
        int hesitate;
        LivingEntity lastTarget;
        public int mercy;
        public int tilt;
        public long lastChat;
        boolean lowSaid;
        public int dash;
        public int distracted, flinch, overrun;
    }

    public static Personality of(FighterEntity f) {
        if (!f.hostile || f.passive || !f.shop.isEmpty()) {
            return Math.floorMod(f.charId.hashCode(), 2) == 0 ? Personality.FRIENDLY : Personality.CHILL;
        }
        int h = Characters.generic(f.charId) ? f.getUuid().hashCode() : f.charId.hashCode() * 31 + 7;
        return Personality.values()[Math.floorMod(h, Personality.values().length)];
    }

    /** Called every tick from the fighter's brain. Returns true when it should stand still this tick (hesitating). */
    public static boolean tick(FighterEntity f, ServerWorld w, LivingEntity target) {
        H h = f.human;
        if (h.mercy > 0) h.mercy--;
        if (h.tilt > 0 && w.getTime() % 600 == 0) h.tilt--;
        if (!ENABLED) return false;
        if (target == null) {
            h.lastTarget = null;
            h.lowSaid = false;
            if (--h.lookTicks <= 0) { // glance around like a player standing still
                double a = f.getRandom().nextDouble() * Math.PI * 2;
                h.lookX = f.getX() + Math.cos(a) * 8;
                h.lookY = f.getEyeY() + (f.getRandom().nextDouble() - 0.6) * 4;
                h.lookZ = f.getZ() + Math.sin(a) * 8;
                h.lookTicks = 30 + f.getRandom().nextInt(70);
                if (f.getRandom().nextInt(25) == 0) h.crouch = 12; // the idle crouch-spam
            }
            if (f.getNavigation().isIdle()) f.getLookControl().lookAt(h.lookX, h.lookY, h.lookZ, 10f, 10f);
            return false;
        }
        if (target != h.lastTarget) {
            h.lastTarget = target;
            h.hesitate = Math.max(2, 14 - f.rank) + f.getRandom().nextInt(6);
            if (target instanceof PlayerEntity p) BotChat.event(f, p, "spot", 0.35);
        }
        if (h.hesitate > 0) {
            h.hesitate--;
            f.getNavigation().stop();
            f.getLookControl().lookAt(target, 30f, 30f);
            return true;
        }
        double d = f.distanceTo(target);
        Personality pe = of(f);
        // Flinch: a big hit makes them stop for a moment, like a player whose screen just shook.
        if (h.flinch > 0) { h.flinch--; f.getNavigation().stop(); return true; }
        // Distracted: looking at the wrong thing (another fight, the chat, their hotbar) for a second.
        if (h.distracted > 0) {
            h.distracted--;
            f.getNavigation().stop();
            if (h.distracted % 8 == 0) {
                double a = f.getRandom().nextDouble() * Math.PI * 2;
                h.lookX = f.getX() + Math.cos(a) * 6; h.lookY = f.getEyeY() - 1; h.lookZ = f.getZ() + Math.sin(a) * 6;
            }
            f.getLookControl().lookAt(h.lookX, h.lookY, h.lookZ, 20f, 20f);
            return true;
        }
        if (d > 5 && d < 14 && f.getRandom().nextDouble() < (pe == Personality.TRYHARD ? 0.0008 : pe == Personality.CHILL ? 0.003 : 0.0018) * (1 + h.tilt * 0.3)) {
            h.distracted = 10 + f.getRandom().nextInt(16);
            return true;
        }
        // Overrun: sprinting in too hot and running past you instead of stopping to swing.
        if (h.overrun > 0) {
            h.overrun--;
            net.minecraft.util.math.Vec3d v = f.getVelocity();
            if (f.isOnGround() && v.horizontalLengthSquared() > 0.01 && v.horizontalLengthSquared() < 0.12) f.setVelocity(v.x * 1.15, v.y, v.z * 1.15);
        } else if (d < 2.5 && f.isSprinting() && f.getRandom().nextDouble() < (pe.mood == Mood.RUDE ? 0.02 : 0.008)) {
            h.overrun = 6 + f.getRandom().nextInt(5);
        }
        double jump = pe.mood == Mood.RUDE ? 0.05 : pe == Personality.CAUTIOUS ? 0.015 : 0.03;
        if (d > 3.2 && d < 9 && f.isOnGround() && f.getRandom().nextDouble() < jump) f.humanJump(); // sprint-jumping in
        if (!h.lowSaid && f.getHealth() < f.getMaxHealth() * 0.3F && target instanceof PlayerEntity p) {
            h.lowSaid = true;
            BotChat.event(f, p, "low", 0.6);
        }
        return false;
    }

    /** Crouch-spam (greeting, taunting, over a kill). */
    public static void crouchTick(FighterEntity f) {
        H h = f.human;
        if (h.crouch <= 0) return;
        h.crouch--;
        f.setPose(h.crouch > 0 && (h.crouch / 3) % 2 == 0 ? EntityPose.CROUCHING : EntityPose.STANDING);
    }

    /** Begged for mercy: ignore players for a while. */
    public static LivingEntity filterTarget(FighterEntity f, LivingEntity t) {
        if (t instanceof PlayerEntity && f.human.mercy > 0) return null;
        return t;
    }

    /** A missed swing: more when the fighter is worse, tired of losing (tilted), or just chill. */
    public static boolean whiff(FighterEntity f) {
        if (!ENABLED) return false;
        double chance = Math.max(0.02, 0.13 - f.rank * 0.011) + Math.min(0.1, f.human.tilt * 0.02);
        Personality p = of(f);
        if (p == Personality.TRYHARD) chance *= 0.5;
        if (p == Personality.CHILL) chance *= 1.3;
        return f.getRandom().nextDouble() < chance;
    }

    public static void onHurt(FighterEntity f, DamageSource src, float amount) {
        if (!(src.getAttacker() instanceof PlayerEntity p)) return;
        H h = f.human;
        if (h.mercy > 0) {
            h.mercy = 0;
            h.tilt += 2;
            BotChat.event(f, p, "betrayed", 1.0);
            return;
        }
        if (ENABLED && amount >= 5F && f.getRandom().nextDouble() < 0.35) h.flinch = 3 + f.getRandom().nextInt(5);
        if (amount >= 6F) {
            h.tilt++;
            BotChat.event(f, p, "hurt", 0.25);
        }
    }
}
