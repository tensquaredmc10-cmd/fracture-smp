package com.fracturesmp.story;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.entity.FighterEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Random;
import java.util.UUID;

/**
 * Outnumbered battles. A whole army is coming, but only a few fighters are on the field at a time;
 * the rest arrive as reinforcements from the edges of the battlefield.
 * Modes: annihilate, survive, hold, capture, commander.
 */
public final class Battles {
    private Battles() {}

    private static ServerBossBar bar;

    static void enter(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, BlockPos c) {
        s.battleSpawned = 0;
        s.battleProgress = 0;
        s.battleCommander = null;
        // allies first (if any)
        int j = 0;
        for (JsonElement e : Json.arr(step, "allies")) {
            JsonObject en = e.getAsJsonObject();
            if (!Conditions.test(s, Json.str(en, "if", "true"))) continue;
            String who = Json.str(en, "char", "raider");
            if (!Characters.generic(who) && !s.alive(who)) continue;
            int count = Json.num(en, "count", 1);
            for (int k = 0; k < count; k++, j++) {
                Vec3d p = new Vec3d(c.getX() + 0.5 + (j % 3) * 1.5 - 1.5, 0, c.getZ() + 0.5 + (j / 3) * 1.5);
                FighterEntity f = StoryDirector.spawnFighter(w, s, hero, who, Json.str(en, "tier", "elite"), Json.str(en, "kit", "sword"), false, false, p, c.getY());
                s.fightAllies.add(f.getUuid());
            }
        }
        // the commander
        JsonObject cmd = step.has("commander") ? step.getAsJsonObject("commander") : null;
        if (cmd != null) {
            double a = new Random(c.asLong()).nextDouble() * Math.PI * 2;
            Vec3d p = new Vec3d(c.getX() + Math.cos(a) * 16, 0, c.getZ() + Math.sin(a) * 16);
            FighterEntity f = StoryDirector.spawnFighter(w, s, hero, Json.str(cmd, "char", "raider"), Json.str(cmd, "tier", "champion"),
                    Json.str(cmd, "kit", "sword_shield"), true, Json.bool(cmd, "yield", false), p, c.getY());
            String name = Json.str(cmd, "name", "");
            if (!name.isEmpty()) {
                // the commander of a war: the big fight of the battle
                f.makeBoss(5 + w.random.nextInt(2), 2, Text.literal(name).formatted(Formatting.DARK_RED, Formatting.BOLD));
            }
            f.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.GLOWING, 20 * 60 * 30, 0, false, false));
            s.battleCommander = f.getUuid();
            s.fightHostiles.add(f.getUuid());
        }
        String hint = Json.str(step, "hint", "");
        if (!hint.isEmpty()) server.getPlayerManager().broadcast(Text.literal(hint).formatted(Formatting.GOLD), false);
        w.playSound(null, c, SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 4f, 0.8f);
        reinforce(w, s, hero, step, c, true);
    }

    /** @return true when the battle is won. */
    static boolean update(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, BlockPos c) {
        String mode = Json.str(step, "mode", "annihilate");
        int total = scaled(Json.num(step, "total", 30));
        int seconds = Json.num(step, "seconds", 120);
        int radius = Json.num(step, "radius", 6);
        s.fightHostiles.removeIf(id -> {
            Entity e = w.getEntity(id);
            return e instanceof FighterEntity f && (!f.isAlive() || f.surrendered);
        });
        StoryDirector.keepFightFindable(w, s, hero);
        int alive = s.fightHostiles.size();

        if (s.timer % 20 == 0 || StoryDirector.autopilot > 0) reinforce(w, s, hero, step, c, false);

        boolean won;
        String status;
        double dx = hero.getX() - (c.getX() + 0.5), dz = hero.getZ() - (c.getZ() + 0.5);
        // Generous zone for the hero: wind-charge jumps and knockback keep counting (2x the flag radius + 4 across, 30 up, 8 down).
        int zone = radius * 2 + 4;
        double dy = hero.getY() - c.getY();
        boolean onPoint = dx * dx + dz * dz <= zone * zone && dy < 30 && dy > -8;
        switch (mode) {
            case "survive" -> {
                int left = Math.max(0, seconds - s.timer / 20);
                won = left <= 0;
                status = "SURVIVE  " + left + "s   enemies on the field: " + alive;
                progress(s.timer / 20f / seconds);
            }
            case "hold" -> {
                if (onPoint) s.battleProgress++;
                int left = Math.max(0, seconds - s.battleProgress / 20);
                won = left <= 0;
                status = "HOLD THE POINT  " + left + "s" + (onPoint ? "" : "   (get back on the point!)") + "   enemies: " + alive;
                progress(s.battleProgress / 20f / seconds);
            }
            case "capture" -> {
                int enemiesNear = 0;
                for (UUID id : s.fightHostiles) {
                    Entity e = w.getEntity(id);
                    if (e != null && e.squaredDistanceTo(Vec3d.ofCenter(c)) < (radius + 2) * (radius + 2)) enemiesNear++;
                }
                if (onPoint && enemiesNear == 0) s.battleProgress += 2;
                else if (!onPoint) s.battleProgress = Math.max(0, s.battleProgress - 1);
                won = s.battleProgress / 20 >= seconds;
                status = "CAPTURE  " + Math.min(100, s.battleProgress * 5 / Math.max(1, seconds)) + "%" + (enemiesNear > 0 ? "   (contested: " + enemiesNear + " enemies on the flag)" : onPoint ? "" : "   (stand on the flag)");
                progress(s.battleProgress / 20f / seconds);
            }
            case "commander" -> {
                Entity cmd = s.battleCommander == null ? null : w.getEntity(s.battleCommander);
                boolean down = s.battleCommander != null && !s.fightHostiles.contains(s.battleCommander) && (cmd == null || !cmd.isAlive() || (cmd instanceof FighterEntity f && f.surrendered));
                won = down;
                status = "KILL THE COMMANDER   army on the field: " + alive + "   (" + Math.max(0, total - s.battleSpawned) + " more coming)";
                progress(1f - (float) Math.min(total, s.battleSpawned) / Math.max(1, total));
            }
            default -> {
                won = s.battleSpawned >= total && alive == 0;
                status = "ANNIHILATE   " + (total - s.battleSpawned + alive) + " enemies left";
                progress(1f - (float) (total - s.battleSpawned + alive) / Math.max(1, total));
            }
        }
        if (s.timer % 10 == 0) showBar(server, Json.str(step, "name", "Battle") + ": " + status);
        if (!won) return false;
        Ranks.addAll(server, 20);

        // the rest of the army breaks and runs
        for (UUID id : new ArrayList<>(s.fightHostiles)) {
            Entity e = w.getEntity(id);
            if (e != null) {
                w.spawnParticles(ParticleTypes.CLOUD, e.getX(), e.getY() + 1, e.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
                e.discard();
            }
        }
        s.fightHostiles.clear();
        hideBar();
        server.getPlayerManager().broadcast(Text.literal("VICTORY: " + Json.str(step, "name", "the battle")).formatted(Formatting.GOLD, Formatting.BOLD), false);
        w.playSound(null, hero.getBlockPos(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.MASTER, 1f, 1f);
        return true;
    }

    private static float pct;

    private static void progress(float p) {
        pct = Math.max(0f, Math.min(1f, p));
    }

    private static void showBar(MinecraftServer server, String text) {
        if (bar == null) bar = new ServerBossBar(Text.literal(""), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
        bar.setName(Text.literal(text).formatted(Formatting.RED));
        bar.setPercent(pct);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        bar.setVisible(true);
    }

    public static void hideBar() {
        if (bar != null) {
            bar.setVisible(false);
            bar.clearPlayers();
        }
    }

    /** Tops the army up to max-alive from points around the edge of the battlefield. */
    static void reinforce(ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, BlockPos c, boolean first) {
        String mode = Json.str(step, "mode", "annihilate");
        int total = scaled(Json.num(step, "total", 30));
        int maxAlive = Math.max(2, scaled(Json.num(step, "maxAlive", 8)));
        boolean endless = mode.equals("survive") || mode.equals("hold") || mode.equals("capture");
        int alive = s.fightHostiles.size();
        int room = maxAlive - alive;
        if (!endless) room = Math.min(room, total - s.battleSpawned);
        if (room <= 0) return;
        int spawnNow = first || StoryDirector.autopilot > 0 ? room : Math.min(room, Json.num(step, "perWave", 3));
        JsonArray army = Json.arr(step, "army");
        if (army.isEmpty()) return;
        Random rnd = new Random(c.asLong() * 31 + s.battleSpawned);
        int ringMin = Json.num(step, "ring", 20);
        for (int i = 0; i < spawnNow; i++) {
            JsonObject en = pick(army, s, rnd);
            if (en == null) return;
            double a = rnd.nextDouble() * Math.PI * 2;
            double r = ringMin + rnd.nextDouble() * 8;
            Vec3d p = new Vec3d(c.getX() + 0.5 + Math.cos(a) * r, 0, c.getZ() + 0.5 + Math.sin(a) * r);
            FighterEntity f = StoryDirector.spawnFighter(w, s, hero, Json.str(en, "char", "raider"), Json.str(en, "tier", "grunt"),
                    Json.str(en, "kit", "sword"), true, false, p, c.getY());
            s.fightHostiles.add(f.getUuid());
            s.battleSpawned++;
        }
        s.markDirty();
    }

    static int scaled(int n) {
        return Math.max(1, (int) Math.round(n * com.fracturesmp.FractureConfig.battleScale));
    }

    private static JsonObject pick(JsonArray army, StoryState s, Random rnd) {
        int sum = 0;
        for (JsonElement e : army) {
            JsonObject en = e.getAsJsonObject();
            if (Conditions.test(s, Json.str(en, "if", "true"))) sum += Json.num(en, "weight", 1);
        }
        if (sum <= 0) return null;
        int roll = rnd.nextInt(sum);
        for (JsonElement e : army) {
            JsonObject en = e.getAsJsonObject();
            if (!Conditions.test(s, Json.str(en, "if", "true"))) continue;
            roll -= Json.num(en, "weight", 1);
            if (roll < 0) return en;
        }
        return null;
    }
}
