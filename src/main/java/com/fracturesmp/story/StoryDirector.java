package com.fracturesmp.story;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.item.Strikes;
import com.fracturesmp.net.DialoguePayload;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runs the story script one step at a time. Steps: title, chat, say, dialogue, wait, build, secret, fight,
 * collect, reach, npc, rescue, destroy, do, if, goto, label, ending, ending_select.
 */
public final class StoryDirector {
    private StoryDirector() {}

    private static int pendingChoice = Integer.MIN_VALUE;
    private static boolean dialogueSent = false;
    private static final List<JsonObject> shownChoices = new ArrayList<>();
    private static int ticks = 0;

    /** Test harness only: a fake hero and an autopilot that plays the script (1 = first choices, 2 = last choices). */
    public static ServerPlayerEntity testHero = null;
    public static int autopilot = 0;
    private static int season2Wait = 0;

    /** Reset #6: the story goes on into Season 2 (arcs 14-20). */
    static void beginSeason2(MinecraftServer server, StoryState s) {
        s.flags.remove("_s2_pending");
        s.flags.add("season2");
        s.finished = false;
        s.arc = 14;
        s.surrendered.clear();
        s.npcs.clear();
        go(s, 0);
        server.getPlayerManager().broadcast(Text.literal("— Season 2 —").formatted(Formatting.DARK_RED, Formatting.BOLD), false);
        com.fracturesmp.FractureMod.LOG.info("Season 2 begins");
    }
    private static final java.util.Set<String> SPATIAL = java.util.Set.of("reach", "fight", "battle", "rescue", "destroy", "clues", "await_build",
            "stealth", "escort", "puzzle", "defend", "chase");

    /** True while the story is being driven by a test (no real player to teleport between dimensions). */
    public static boolean testing() {
        return autopilot > 0 || testHero != null;
    }

    // =================================================================== main loop

    public static void tick(MinecraftServer server) {
        ticks++;
        WarFight.replayTick(server);
        Strikes.tick(server);
        com.fracturesmp.world.BuildQueue.tick(server);
        com.fracturesmp.world.Regions.tick(server, ticks);
        com.fracturesmp.quest.SideQuests.tick(server, ticks);
        autoStart(server);
        StoryState s = StoryState.get(server);
        if (ticks % 20 == 0) {
            tickSecrets(server, s);
            tickRelays(server, s);
        }
        // Season 2 starts a little while after a Season 1 ending
        if (s.started && s.finished && s.flags.contains("_s2_pending")) {
            if (++season2Wait > 600) {
                season2Wait = 0;
                beginSeason2(server, s);
            }
            return;
        }
        if (!s.started || s.finished) return;
        // Sable's trading post opens once Season 2 reaches Arc 15 (also for worlds that were already past that point)
        if (s.flags.contains("season2") && s.arc >= 15 && !s.flags.contains("shop_spawned_quartermaster") && server.getTicks() % 100 == 0)
            openTradingPost(server, s);
        ServerPlayerEntity hero = testHero != null ? testHero : server.getPlayerManager().getPlayer(s.hero);
        if (hero == null || !hero.isAlive()) return;
        ServerWorld overworld = server.getOverworld();
        for (int guard = 0; guard < 40; guard++) {
            if (s.finished) return;
            if (s.arc > StoryData.arcCount()) {
                Endings.run(server, s, "liberator");
                return;
            }
            JsonArray steps = StoryData.steps(s.arc);
            if (s.step >= steps.size()) {
                endArc(server, overworld, s);
                return;
            }
            JsonObject step = steps.get(s.step).getAsJsonObject();
            String type = Json.str(step, "type", "do");
            // Steps can happen in another dimension ("dim": nether / end / underworld). Steps that need the hero
            // somewhere wait until the hero is in that dimension; everything else plays wherever the hero is.
            String dim = Json.str(step, "dim", "overworld");
            ServerWorld world = Dims.world(server, dim);
            if (SPATIAL.contains(type) && hero.getEntityWorld() != world && autopilot == 0 && testHero == null) {
                if (ticks % 100 == 0) hero.sendMessage(Text.literal("The story continues in " + Dims.name(dim) + ".").formatted(Formatting.GRAY), true);
                return;
            }
            if (!s.entered && !"if".equals(type) && step.has("if") && !Conditions.test(s, Json.str(step, "if", "true"))) {
                go(s, s.step + 1); // this step doesn't apply to the choices made so far
                continue;
            }
            // the dead don't talk: their chat lines are skipped, and a choice they'd have offered is offered by the narrator
            if (("chat".equals(type) || "dialogue".equals(type)) && deadSpeaker(s, step)) {
                JsonArray ch = step.has("choices") ? step.getAsJsonArray("choices") : null;
                if ("chat".equals(type) || ch == null || ch.isEmpty()) {
                    if (!s.entered) {
                        go(s, s.step + 1);
                        continue;
                    }
                } else step = voiceless(step);
            }
            if (!s.entered) {
                s.entered = true;
                s.timer = 0;
                s.markDirty();
                enter(server, world, s, hero, step, type);
            }
            if (autopilot > 0) autoAssist(world, s, hero, step, type);
            Integer next = update(server, world, s, hero, step, type);
            if (next == null) return;
            go(s, next < 0 ? s.step + 1 : next);
        }
    }

    private static void go(StoryState s, int index) {
        s.step = index;
        s.entered = false;
        s.timer = 0;
        dialogueSent = false;
        pendingChoice = Integer.MIN_VALUE;
        s.markDirty();
    }

    private static void autoAssist(ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, String type) {
        switch (type) {
            case "title", "chat", "wait" -> s.timer = 1_000_000;
            case "dialogue", "ending_select", "revive" -> {
                if (dialogueSent && pendingChoice == Integer.MIN_VALUE)
                    pendingChoice = shownChoices.isEmpty() ? -1 : (autopilot == 1 ? 0 : shownChoices.size() - 1);
            }
            case "reach" -> {
                BlockPos t = resolve(w, s, step, hero);
                hero.refreshPositionAndAngles(t.getX() + 0.5, t.getY(), t.getZ() + 0.5, 0, 0);
            }
            case "fight" -> {
                if (s.timer < 10) return;
                for (UUID id : new ArrayList<>(s.fightHostiles)) {
                    Entity e = w.getEntity(id);
                    if (e instanceof FighterEntity f && f.isAlive() && !f.surrendered) {
                        if (f.yields) f.surrender();
                        else f.kill((net.minecraft.server.world.ServerWorld) f.getEntityWorld());
                    } else if (e == null) s.fightHostiles.remove(id);
                }
            }
            case "rescue" -> {
                for (UUID id : s.rescue.values()) {
                    Entity e = w.getEntity(id);
                    if (e != null) {
                        hero.refreshPositionAndAngles(e.getX(), e.getY(), e.getZ(), 0, 0);
                        break;
                    }
                }
            }
            case "destroy" -> {
                for (BlockPos p : s.destroyTargets) w.setBlockState(p, Blocks.AIR.getDefaultState());
            }
            case "clues" -> {
                for (String f : new ArrayList<>(s.flags)) if (f.startsWith("_witness:")) s.flags.add("_clue:" + f.substring(9));
            }
            case "battle" -> {
                if (s.timer < 5) return;
                BlockPos c = resolve(w, s, step, hero);
                hero.refreshPositionAndAngles(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 0, 0);
                for (UUID id : new ArrayList<>(s.fightHostiles)) {
                    Entity e = w.getEntity(id);
                    if (e instanceof FighterEntity f && f.isAlive() && !f.surrendered) {
                        if (f.yields) f.surrender();
                        else f.kill((net.minecraft.server.world.ServerWorld) f.getEntityWorld());
                    } else if (e == null) s.fightHostiles.remove(id);
                }
                s.battleProgress += 200;
                if ("survive".equals(Json.str(step, "mode", ""))) s.timer = Math.max(s.timer, Json.num(step, "seconds", 120) * 20);
            }
            case "secret" -> {
                if (autopilot == 1 && !s.secrets.isEmpty()) {
                    BlockEntity be = w.getBlockEntity(s.secrets.get(s.secrets.size() - 1).pos);
                    if (be instanceof ChestBlockEntity chest) chest.clear();
                }
            }
            default -> {
            }
        }
    }

    // =================================================================== entering a step

    private static void enter(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, String type) {
        switch (type) {
            case "title" -> {
                // Arc and chapter names are no longer shown on screen: they gave away what was coming.
                if (s.flags.remove("_recap")) recap(server, s);
            }
            case "chat" -> {
                String who = Json.str(step, "speaker", "");
                Text line = who.isEmpty()
                        ? Text.literal("[Untraceable] ").formatted(Formatting.DARK_RED).append(Text.literal(Json.str(step, "text", "")).formatted(Formatting.RED))
                        : Text.literal("<").append(Characters.styledName(who)).append(Text.literal("> " + Json.str(step, "text", "")).formatted(Formatting.WHITE));
                server.getPlayerManager().broadcast(line, false);
            }
            case "build" -> {
                BlockPos c = resolve(w, s, step, hero);
                Structures.Result r = Structures.build(w, Json.str(step, "structure", "arena"), c, Json.num(step, "size", 10), Json.str(step, "style", "spawn"));
                String name = Json.str(step, "name", "");
                if (!name.isEmpty()) {
                    s.places.put(name, r.center);
                    s.places.put(name + ".top", r.top);
                    if (r.chest != null) s.places.put(name + ".chest", r.chest);
                }
                if (!r.targets.isEmpty()) {
                    s.destroyTargets.clear();
                    s.destroyTargets.addAll(r.targets);
                }
                if (step.has("items") && r.chest != null) Structures.fillChest(w, r.chest, items(step));
            }
            case "secret" -> {
                BlockPos c = resolve(w, s, step, hero);
                Structures.Result r = Structures.build(w, Json.str(step, "structure", "ruin"), c, Json.num(step, "size", 4), Json.str(step, "style", "spawn"));
                List<ItemStack> loot = items(step);
                Structures.fillChest(w, r.chest, loot);
                StoryState.Secret sec = new StoryState.Secret();
                sec.pos = r.chest;
                sec.item = loot.isEmpty() ? "minecraft:air" : Registries.ITEM.getId(loot.get(0).getItem()).toString();
                sec.name = Json.str(step, "name", "a secret");
                sec.arc = s.arc;
                sec.dim = Json.str(step, "dim", "overworld");
                for (JsonElement e : Json.arr(step, "do")) sec.ops.add(e.getAsString());
                sec.ops.add("flag:secret_" + sec.name.toLowerCase().replace(' ', '_'));
                if (r.chest != null) s.secrets.add(sec);
            }
            case "fight" -> spawnFight(server, w, s, hero, step);
            case "cutscene" -> {
                if (!testing()) Cinema.start(server, w, s, hero, step);
            }
            case "battle" -> Battles.enter(server, w, s, hero, step, resolve(w, s, step, hero));
            case "npc" -> {
                BlockPos c = resolve(w, s, step, hero);
                String who = Json.str(step, "char", "kael");
                if (!Json.bool(step, "any", false) && !s.alive(who)) return;
                FighterEntity f = spawn(w, s, hero, who, "elite", Json.str(step, "kit", "sword"), false, false, Vec3d.ofBottomCenter(c));
                f.passive = true;
                f.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                s.npcs.put(who, f.getUuid());
            }
            case "rescue" -> {
                s.rescue.clear();
                s.rescued = 0;
                BlockPos c = resolve(w, s, step, hero);
                for (JsonElement e : Json.arr(step, "targets")) {
                    JsonObject t = e.getAsJsonObject();
                    String who = Json.str(t, "char", "");
                    if (!s.alive(who)) continue;
                    int[] at = Json.ints(t, "at", 0, 0, 0);
                    BlockPos p = ground(w, c.getX() + at[0], c.getZ() + at[2], 0);
                    FighterEntity f = spawn(w, s, hero, who, "grunt", "sword", false, false, Vec3d.ofBottomCenter(p));
                    f.passive = true;
                    f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 120, 0, false, false));
                    s.rescue.put(who, f.getUuid());
                    w.setBlockState(p.add(1, 0, 0), Blocks.FIRE.getDefaultState());
                    w.setBlockState(p.add(-1, 0, 1), Blocks.FIRE.getDefaultState());
                }
            }
            case "clues" -> {
                BlockPos c = resolve(w, s, step, hero);
                s.flags.removeIf(f -> f.startsWith("_clue:"));
                for (JsonElement e : Json.arr(step, "npcs")) {
                    JsonObject n = e.getAsJsonObject();
                    String who = Json.str(n, "char", "");
                    if (!Conditions.test(s, Json.str(n, "if", "true"))) continue;
                    if (!Characters.generic(who) && !s.alive(who)) continue;
                    int[] at = Json.ints(n, "at", 0, 0, 0);
                    BlockPos p = ground(w, c.getX() + at[0], c.getZ() + at[2], 0);
                    FighterEntity f = spawn(w, s, hero, who, "grunt", "sword", false, false, Vec3d.ofBottomCenter(p));
                    f.passive = true;
                    f.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                    f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 60 * 30, 0, false, false));
                    s.npcs.put(who, f.getUuid());
                    s.flags.add("_witness:" + who);
                }
                String hint = Json.str(step, "intro", "");
                if (!hint.isEmpty()) hero.sendMessage(Text.literal(hint).formatted(Formatting.GOLD), false);
            }
            case "dialogue", "ending_select", "revive" -> sendDialogue(server, s, step, type);
            case "stealth", "escort", "puzzle", "defend", "chase" -> Missions.enter(server, w, s, hero, step, type);
            default -> {
            }
        }
    }

    // =================================================================== updating a step

    /** @return null to keep waiting, -1 for "next step", or an explicit step index. */
    private static Integer update(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, String type) {
        s.timer++;
        switch (type) {
            case "title":
                return s.timer >= Json.num(step, "pause", 60) ? -1 : null;
            case "chat":
                return s.timer >= Json.num(step, "pause", 50) ? -1 : null;
            case "wait":
                return s.timer >= Json.num(step, "ticks", 100) ? -1 : null;
            case "cutscene":
                return Cinema.playing() ? null : -1;
            case "war":
                if (s.flags.contains("_godfight_done")) return -1;
                if (testing()) {
                    WarFight.skip(s);
                    return -1;
                }
                if (!WarFight.active()) WarFight.start(server, s, hero);
                return WarFight.tick(server, s, hero) ? -1 : null;
            case "godfight":
                if (s.flags.contains("_godfight_done")) return -1;
                if (!GodFight.active()) {
                    if (testing()) {
                        s.flags.add("_godfight_done");
                        return -1;
                    }
                    GodFight.start(server, w, s, hero, resolve(w, s, step, hero));
                }
                return null;
            case "label":
            case "build":
            case "secret":
            case "npc":
                return -1;
            case "do":
                Ops.run(server, s, Json.arr(step, "do"));
                return -1;
            case "goto":
                return StoryData.label(s.arc, Json.str(step, "label", ""));
            case "if": {
                boolean ok = Conditions.test(s, Json.str(step, "cond", "true"));
                String target = Json.str(step, ok ? "then" : "else", "");
                return target.isEmpty() ? -1 : StoryData.label(s.arc, target);
            }
            case "ending":
                Endings.run(server, s, Json.str(step, "id", "liberator"));
                return null;
            case "dialogue":
            case "ending_select":
            case "revive":
                return updateDialogue(server, s, step, type);
            case "fight":
                return updateFight(server, w, s, hero, step);
            case "battle": {
                if (!Battles.update(server, w, s, hero, step, resolve(w, s, step, hero))) return null;
                for (UUID id : s.fightAllies) {
                    Entity e = w.getEntity(id);
                    if (e != null) e.discard();
                }
                s.fightAllies.clear();
                Ops.run(server, s, Json.arr(step, "win"));
                return s.finished ? null : -1;
            }
            case "stealth":
            case "escort":
            case "puzzle":
            case "defend":
            case "chase":
                return Missions.update(server, w, s, hero, step, type);
            case "collect":
                return updateCollect(s, hero, step);
            case "reach":
                return updateReach(w, s, hero, step);
            case "rescue":
                return updateRescue(server, w, s, hero, step);
            case "destroy":
                return updateDestroy(w, s, hero, step);
            case "clues": {
                int total = 0, talked = 0;
                for (String f : s.flags) if (f.startsWith("_witness:")) {
                    total++;
                    if (s.flags.contains("_clue:" + f.substring(9))) talked++;
                }
                if (s.timer % 30 == 0) hero.sendMessage(Text.literal(Json.str(step, "hint", "Question the witnesses (right-click the glowing people)") + "  (" + talked + "/" + total + ")").formatted(Formatting.GOLD), true);
                if (talked < total) return null;
                for (String f : new ArrayList<>(s.flags)) if (f.startsWith("_witness:")) {
                    String who = f.substring(9);
                    UUID id = s.npcs.remove(who);
                    Entity e = id == null ? null : w.getEntity(id);
                    if (e != null) e.discard();
                }
                s.flags.removeIf(f -> f.startsWith("_witness:") || f.startsWith("_clue:"));
                Ops.run(server, s, Json.arr(step, "do"));
                return -1;
            }
            case "gear": {
                String tier = Json.str(step, "tier", "iron");
                int need = Json.num(step, "pieces", 4);
                int have = hero.isCreative() ? need : gearCount(hero, tier);
                if (s.timer % 40 == 0) hero.sendMessage(Text.literal(Json.str(step, "hint", "Get stronger") + "  (" + Math.min(have, need) + "/" + need + " " + tier + " armour pieces worn)").formatted(Formatting.GOLD), true);
                return have >= need ? -1 : null;
            }
            case "await_build": {
                String region = Json.str(step, "region", "crossroads");
                if (s.regionsBuilt.contains(region)) {
                    if (Json.bool(step, "teleport", false)) {
                        BlockPos c = regionCenter(w, s);
                        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) p.requestTeleport(c.getX() + 0.5, c.getY() + 1, c.getZ() + 6.5);
                        if (testHero != null) testHero.refreshPositionAndAngles(c.getX() + 0.5, c.getY() + 1, c.getZ() + 6.5, 0, 0);
                    }
                    return -1;
                }
                if (s.timer % 20 == 0) {
                    for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList())
                        p.sendMessage(Text.literal("The world is being built around you... (" + com.fracturesmp.world.BuildQueue.pending() + " pieces left)").formatted(Formatting.GRAY), true);
                }
                return null;
            }
            default:
                return -1;
        }
    }

    // ------------------------------------------------------------------- dialogue

    private static void sendDialogue(MinecraftServer server, StoryState s, JsonObject step, String type) {
        shownChoices.clear();
        JsonArray source = new JsonArray();
        if ("ending_select".equals(type)) {
            int season = s.arc >= 14 ? 2 : 1;
            for (Map.Entry<String, JsonElement> e : StoryData.endings().entrySet()) {
                JsonObject end = e.getValue().getAsJsonObject();
                if (!Json.bool(end, "selectable", false)) continue;
                if (Json.num(end, "season", 1) != season) continue;
                JsonObject ch = new JsonObject();
                ch.addProperty("text", Endings.fill(s, Json.str(end, "choice", Json.str(end, "title", e.getKey()))));
                ch.addProperty("if", Json.str(end, "cond", "true"));
                JsonArray d = new JsonArray();
                d.add("ending:" + e.getKey());
                ch.add("do", d);
                source.add(ch);
            }
        } else if ("revive".equals(type)) {
            // The Forge can bring back exactly one fallen character, once per playthrough.
            if (!s.flags.contains("_forge_revived")) {
                java.util.List<String> fallen = new java.util.ArrayList<>(s.dead);
                java.util.Collections.sort(fallen);
                int n = 0;
                for (String who : fallen) {
                    if (n >= 7 || Characters.generic(who) || "smith".equals(who) || !s.flags.contains("met_" + who)) continue;
                    JsonObject ch = new JsonObject();
                    ch.addProperty("text", "Bring back " + Characters.name(who) + ".");
                    JsonArray d = new JsonArray();
                    d.add("revive:" + who);
                    ch.add("do", d);
                    source.add(ch);
                    n++;
                }
            }
            JsonObject rest = new JsonObject();
            rest.addProperty("text", source.isEmpty() ? "There's no one to bring back." : "Let the dead rest.");
            rest.add("do", new JsonArray());
            source.add(rest);
        } else {
            source = Json.arr(step, "choices");
        }
        for (JsonElement e : source) {
            JsonObject c = e.getAsJsonObject();
            if (Conditions.test(s, Json.str(c, "if", "true"))) shownChoices.add(c);
        }
        String who = Json.str(step, "speaker", "narrator");
        ensureSpeaker(server, s, who);
        JsonObject payload = new JsonObject();
        payload.addProperty("name", Characters.name(who));
        payload.addProperty("skin", Characters.skin(who));
        payload.addProperty("color", Characters.color(who).getColorValue() == null ? 0xFFFFFF : Characters.color(who).getColorValue());
        JsonArray lines = new JsonArray();
        for (String l : Json.lines(step, "lines")) lines.add(l);
        payload.add("lines", lines);
        JsonArray choices = new JsonArray();
        for (JsonObject c : shownChoices) choices.add(Json.str(c, "text", "..."));
        payload.add("choices", choices);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            JsonObject copy = payload.deepCopy();
            copy.addProperty("canChoose", p.getUuid().equals(s.hero));
            ServerPlayNetworking.send(p, new DialoguePayload(copy.toString()));
        }
        dialogueSent = true;
        pendingChoice = Integer.MIN_VALUE;
    }

    private static Integer updateDialogue(MinecraftServer server, StoryState s, JsonObject step, String type) {
        if (!dialogueSent) sendDialogue(server, s, step, type);
        if (pendingChoice == Integer.MIN_VALUE) return null;
        int pick = pendingChoice;
        pendingChoice = Integer.MIN_VALUE;
        if (shownChoices.isEmpty()) {
            Ops.run(server, s, Json.arr(step, "do"));
            return -1;
        }
        if (pick < 0 || pick >= shownChoices.size()) return null;
        JsonObject c = shownChoices.get(pick);
        Ops.run(server, s, Json.arr(c, "do"));
        String target = Json.str(c, "goto", "");
        if (c.has("check")) {
            // a persuasion choice: it works only if your standing is high enough ("[Renown 30] Talk him down.")
            boolean ok = Conditions.test(s, Json.str(c, "check", "true"));
            Ops.run(server, s, Json.arr(c, ok ? "pass" : "fail"));
            String said = Json.str(c, ok ? "pass_text" : "fail_text", ok ? "It works." : "It doesn't work.");
            ServerPlayerEntity h = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
            if (h != null) h.sendMessage(Text.literal(said).formatted(ok ? Formatting.GREEN : Formatting.RED), false);
            String t = Json.str(c, ok ? "pass_goto" : "fail_goto", "");
            if (!t.isEmpty()) target = t;
        }
        Ops.run(server, s, Json.arr(step, "do"));
        if (s.finished) return null;
        return target.isEmpty() ? -1 : StoryData.label(s.arc, target);
    }

    private static int rank(String path) {
        if (path.startsWith("netherite_")) return 3;
        if (path.startsWith("diamond_")) return 2;
        if (path.startsWith("iron_") || path.startsWith("chainmail_")) return 1;
        return 0;
    }

    static int gearCount(ServerPlayerEntity hero, String tier) {
        int want = rank(tier + "_");
        int n = 0;
        for (net.minecraft.entity.EquipmentSlot slot : new net.minecraft.entity.EquipmentSlot[]{net.minecraft.entity.EquipmentSlot.HEAD,
                net.minecraft.entity.EquipmentSlot.CHEST, net.minecraft.entity.EquipmentSlot.LEGS, net.minecraft.entity.EquipmentSlot.FEET}) {
            ItemStack st = hero.getEquippedStack(slot);
            if (!st.isEmpty() && rank(Registries.ITEM.getId(st.getItem()).getPath()) >= want) n++;
        }
        return n;
    }

    /** A player right-clicked a story character. */
    public static void onNpcTalk(ServerPlayerEntity player, FighterEntity f) {
        StoryState s = StoryState.get(player.getEntityWorld().getServer());
        if (!s.started || s.finished) return;
        JsonArray steps = StoryData.steps(s.arc);
        if (s.step >= steps.size()) return;
        JsonObject step = steps.get(s.step).getAsJsonObject();
        JsonArray lines = new JsonArray();
        if ("clues".equals(Json.str(step, "type", ""))) {
            for (JsonElement e : Json.arr(step, "npcs")) {
                JsonObject n = e.getAsJsonObject();
                if (f.charId.equals(Json.str(n, "char", ""))) for (String l : Json.lines(n, "lines")) lines.add(l);
            }
            if (!lines.isEmpty()) {
                s.flags.add("_clue:" + f.charId);
                s.markDirty();
            }
        }
        if (lines.isEmpty()) lines.add("...");
        JsonObject payload = new JsonObject();
        payload.addProperty("name", Characters.name(f.charId));
        payload.addProperty("skin", Characters.skin(f.charId));
        Integer color = Characters.color(f.charId).getColorValue();
        payload.addProperty("color", color == null ? 0xFFFFFF : color);
        payload.add("lines", lines);
        payload.add("choices", new JsonArray());
        payload.addProperty("canChoose", true);
        payload.addProperty("offset", 3000);
        ServerPlayNetworking.send(player, new DialoguePayload(payload.toString()));
    }

    public static void onChoice(ServerPlayerEntity player, int index) {
        if (index >= com.fracturesmp.quest.SideQuests.OFFER - 1) {
            com.fracturesmp.quest.SideQuests.onChoice(player, index);
            return;
        }
        StoryState s = StoryState.get(player.getEntityWorld().getServer());
        if (!s.started || s.finished || !player.getUuid().equals(s.hero)) return;
        pendingChoice = index;
    }

    public static void resendDialogue() {
        dialogueSent = false;
    }

    // ------------------------------------------------------------------- fights

    private static void spawnFight(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        if (!s.fightHostiles.isEmpty()) return; // already spawned (server restarted mid-fight)
        BlockPos c = resolve(w, s, step, hero);
        int i = 0;
        for (JsonElement e : Json.arr(step, "enemies")) {
            JsonObject en = e.getAsJsonObject();
            if (!Conditions.test(s, Json.str(en, "if", "true"))) continue;
            String who = Json.str(en, "char", "raider");
            if (!Characters.generic(who) && !s.alive(who)) continue;
            int count = Json.num(en, "count", 1);
            for (int k = 0; k < count; k++, i++) {
                double a = Math.PI + i * 0.9;
                Vec3d p = new Vec3d(c.getX() + 0.5 + Math.cos(a) * 6, 0, c.getZ() + 0.5 + Math.sin(a) * 6);
                FighterEntity f = spawn(w, s, hero, who, Json.str(en, "tier", "elite"), Json.str(en, "kit", "sword"), true,
                        Json.bool(en, "yield", false), placeOn(w, p, c.getY()));
                s.fightHostiles.add(f.getUuid());
            }
        }
        int j = 0;
        for (JsonElement e : Json.arr(step, "allies")) {
            JsonObject en = e.getAsJsonObject();
            if (!Conditions.test(s, Json.str(en, "if", "true"))) continue;
            String who = Json.str(en, "char", "ivy");
            if (!Characters.generic(who) && !s.alive(who)) continue;
            Vec3d p = new Vec3d(hero.getX() + 2 - j * 1.5, 0, hero.getZ() + 2);
            FighterEntity f = spawn(w, s, hero, who, Json.str(en, "tier", "elite"), Json.str(en, "kit", "sword"), false, false, placeOn(w, p, (int) hero.getY()));
            s.fightAllies.add(f.getUuid());
            j++;
        }
        String hint = Json.str(step, "hint", "");
        if (!hint.isEmpty()) hero.sendMessage(Text.literal(hint).formatted(Formatting.GOLD), false);
        w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.8f, 1.2f);
        if (s.fightHostiles.isEmpty()) s.flags.add("_empty_fight");
    }

    private static final java.util.Map<UUID, Integer> missingTicks = new java.util.HashMap<>(), farTicks = new java.util.HashMap<>();

    /**
     * Nobody can hide forever: an enemy that has vanished (unloaded, fell out of the world, despawned) for 10 s is dropped
     * from the count; one that is far off or out of sight for 15 s comes back to the fight; and the last few glow so you
     * can find them.
     */
    static void keepFightFindable(ServerWorld w, StoryState s, ServerPlayerEntity hero) {
        int left = s.fightHostiles.size();
        for (UUID id : new ArrayList<>(s.fightHostiles)) {
            Entity e = w.getEntity(id);
            if (e == null) {
                int m = missingTicks.merge(id, 1, Integer::sum);
                if (m > 200) { s.fightHostiles.remove(id); missingTicks.remove(id); farTicks.remove(id); }
                continue;
            }
            missingTicks.remove(id);
            if (!(e instanceof FighterEntity f) || !f.isAlive()) continue;
            if (left <= 2 && w.getTime() % 40 == 0)
                f.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.GLOWING, 100, 0, false, false));
            double d2 = f.squaredDistanceTo(hero);
            boolean lost = d2 > 40 * 40 || (left <= 2 && d2 > 20 * 20 && !f.canSee(hero));
            int far = lost ? farTicks.merge(id, 1, Integer::sum) : 0;
            if (!lost) farTicks.remove(id);
            if (far > 300) {
                farTicks.remove(id);
                double a = w.random.nextDouble() * Math.PI * 2;
                Vec3d p = placeOn(w, new Vec3d(hero.getX() + Math.cos(a) * 10, 0, hero.getZ() + Math.sin(a) * 10), (int) hero.getY());
                f.requestTeleport(p.x, p.y, p.z);
                f.setTarget(hero);
            }
        }
    }

    private static Integer updateFight(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        s.fightHostiles.removeIf(id -> {
            Entity e = w.getEntity(id);
            return e instanceof FighterEntity f && (f.surrendered || !f.isAlive());
        });
        keepFightFindable(w, s, hero);
        if (!s.fightHostiles.isEmpty()) {
            if (s.timer % 60 == 0) hero.sendMessage(Text.literal("Enemies remaining: " + s.fightHostiles.size()).formatted(Formatting.RED), true);
            return null;
        }
        s.flags.remove("_empty_fight");
        for (UUID id : s.fightAllies) {
            Entity e = w.getEntity(id);
            if (e != null && e.isAlive()) {
                w.spawnParticles(ParticleTypes.CLOUD, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.5, 0.3, 0.02);
                e.discard();
            }
        }
        s.fightAllies.clear();
        Ops.run(server, s, Json.arr(step, "win"));
        return s.finished ? null : -1;
    }

    static FighterEntity spawnFighter(ServerWorld w, StoryState s, ServerPlayerEntity hero, String who, String tier, String kit, boolean hostile, boolean yields, Vec3d xz, int nearY) {
        return spawn(w, s, hero, who, tier, kit, hostile, yields, placeOn(w, xz, nearY));
    }

    private static final java.util.Set<String> NO_BODY = java.util.Set.of("narrator", "you", "unknown", "system", "voice", "server");

    /** Whoever is talking should be standing there: if they aren't nearby, they walk in and stay for the conversation. */
    static void ensureSpeaker(MinecraftServer server, StoryState s, String who) {
        if (who != null && !who.isEmpty()) s.flags.add("met_" + who); // for the Codex
        if (who == null || who.isEmpty() || NO_BODY.contains(who) || !s.alive(who)) return;
        ServerPlayerEntity hero = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
        if (hero == null) return;
        ServerWorld w = hero.getEntityWorld();
        for (FighterEntity f : w.getEntitiesByClass(FighterEntity.class, hero.getBoundingBox().expand(24), e -> e.isAlive() && who.equals(e.charId))) {
            if (f.ambientIdle >= 0) f.ambientIdle = 0;
            return;
        }
        Vec3d look = hero.getRotationVec(1f).multiply(1, 0, 1);
        if (look.lengthSquared() < 1.0E-4) look = new Vec3d(0, 0, 1);
        Vec3d at = hero.getEntityPos().add(look.normalize().multiply(3.5));
        Vec3d pos = placeOn(w, at, (int) Math.floor(hero.getY()));
        FighterEntity f = ModEntities.FIGHTER.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (f == null) return;
        float yaw = (float) (Math.atan2(hero.getZ() - pos.z, hero.getX() - pos.x) * 57.2957795) - 90f;
        f.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0);
        f.setup(who, "elite", "sword", false, false, 1, s.arc, hero, s);
        f.passive = true;
        f.ambientIdle = 0;
        f.setHeadYaw(yaw);
        f.setBodyYaw(yaw);
        w.spawnEntity(f);
        w.spawnParticles(ParticleTypes.POOF, pos.x, pos.y + 1, pos.z, 12, 0.3, 0.5, 0.3, 0.02);
    }

    private static FighterEntity spawn(ServerWorld w, StoryState s, ServerPlayerEntity hero, String who, String tier, String kit, boolean hostile, boolean yields, Vec3d pos) {
        FighterEntity f = ModEntities.FIGHTER.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (f == null) throw new IllegalStateException("Could not create fighter");
        f.refreshPositionAndAngles(pos.x, pos.y, pos.z, w.random.nextFloat() * 360f, 0);
        int meetings = s.meetings.getOrDefault(who, 0);
        if (!Characters.generic(who)) s.meetings.put(who, meetings + 1);
        int level = 1 + s.arc / 3 + ("champion".equals(tier) ? 2 : 0) + Math.min(3, meetings);
        f.setup(who, tier, kit, hostile, yields, level, s.arc, hero, s);
        w.spawnEntity(f);
        w.spawnParticles(ParticleTypes.POOF, pos.x, pos.y + 1, pos.z, 15, 0.3, 0.5, 0.3, 0.02);
        return f;
    }

    static Vec3d placeOn(ServerWorld w, Vec3d p, int nearY) {
        w.getChunk(((int) Math.floor(p.x)) >> 4, ((int) Math.floor(p.z)) >> 4);
        int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(p.x), (int) Math.floor(p.z));
        if (Math.abs(top - nearY) <= 10) nearY = top;
        BlockPos b = BlockPos.ofFloored(p.x, nearY, p.z);
        for (int dy = 0; dy < 6; dy++) {
            BlockPos up = b.up(dy);
            if (w.getBlockState(up).isAir() && w.getBlockState(up.up()).isAir() && !w.getBlockState(up.down()).isAir()) return Vec3d.ofBottomCenter(up);
            BlockPos down = b.down(dy);
            if (w.getBlockState(down).isAir() && w.getBlockState(down.up()).isAir() && !w.getBlockState(down.down()).isAir()) return Vec3d.ofBottomCenter(down);
        }
        return new Vec3d(p.x, nearY, p.z);
    }

    public static void onSurrender(MinecraftServer server, FighterEntity f) {
        StoryState s = StoryState.get(server);
        if (f.questOwner != null) return; // side quest enemy
        s.fightHostiles.remove(f.getUuid());
        s.surrendered.put(f.charId, f.getUuid());
        s.markDirty();
        server.getPlayerManager().broadcast(Characters.styledName(f.charId).append(Text.literal(" yields.").formatted(Formatting.GRAY)), false);
    }

    private static final java.util.Set<String> VOICES = java.util.Set.of("", "narrator", "you", "unknown", "system", "voice", "server");

    /** A named character who has died is the speaker (and the step isn't written for their death). */
    private static boolean deadSpeaker(StoryState s, JsonObject step) {
        String who = Json.str(step, "speaker", "");
        if (VOICES.contains(who) || Characters.generic(who) || StoryData.character(who) == null || s.alive(who)) return false;
        return !Json.str(step, "if", "").contains("dead:" + who);
    }

    private static JsonObject voiceless(JsonObject step) {
        JsonObject c = step.deepCopy();
        String who = Json.str(step, "speaker", "");
        c.addProperty("speaker", "narrator");
        JsonArray lines = new JsonArray();
        lines.add(Characters.name(who) + " would have had something to say here. Now it's on you.");
        c.add("lines", lines);
        return c;
    }

    /** Called when any fighter dies. */
    public static void onFighterDeath(MinecraftServer server, FighterEntity f, Entity killer) {
        com.fracturesmp.quest.SideQuests.onFighterGone(server, f.getUuid());
        StoryState s = StoryState.get(server);
        if (f.questOwner != null) return;
        s.fightHostiles.remove(f.getUuid());
        s.fightAllies.remove(f.getUuid());
        if (!Characters.generic(f.charId) && s.alive(f.charId)) {
            s.dead.add(f.charId);
            if (f.hostile && killer instanceof ServerPlayerEntity) s.namedKills++;
            server.getPlayerManager().broadcast(Characters.styledName(f.charId).append(Text.literal(" has died. They will not come back.").formatted(Formatting.DARK_GRAY)), false);
        }
        s.markDirty();
    }

    // ------------------------------------------------------------------- objectives

    private static Integer updateCollect(StoryState s, ServerPlayerEntity hero, JsonObject step) {
        ItemStack want = Ops.stack(Json.str(step, "item", "minecraft:iron_ingot"));
        int need = Json.num(step, "count", want.getCount());
        int have = hero.isCreative() ? need : hero.getInventory().count(want.getItem());
        if (s.timer % 40 == 0) hero.sendMessage(Text.literal(Json.str(step, "hint", "Collect items") + "  (" + Math.min(have, need) + "/" + need + ")").formatted(Formatting.GOLD), true);
        if (have < need) return null;
        if (Json.bool(step, "take", false)) com.fracturesmp.item.Abilities.take(hero, want.getItem(), need);
        return -1;
    }

    private static Integer updateReach(ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        BlockPos target = resolve(w, s, step, hero);
        int r = Json.num(step, "radius", 5);
        double dx = hero.getX() - (target.getX() + 0.5), dz = hero.getZ() - (target.getZ() + 0.5);
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double dy = Math.abs(hero.getY() - target.getY());
        if (s.timer % 30 == 0) {
            hero.sendMessage(Text.literal(Json.str(step, "hint", "Travel") + "  —  " + (int) horizontal + "m  (x " + target.getX() + ", y " + target.getY() + ", z " + target.getZ() + ")").formatted(Formatting.GOLD), true);
        }
        return horizontal <= r && dy <= Json.num(step, "height", 8) ? -1 : null;
    }

    private static Integer updateRescue(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        int limit = Json.num(step, "limit", 2);
        int seconds = Json.num(step, "seconds", 40);
        Iterator<Map.Entry<String, UUID>> it = s.rescue.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, UUID> e = it.next();
            Entity ent = w.getEntity(e.getValue());
            if (ent != null && hero.squaredDistanceTo(ent) < 9 && s.rescued < limit) {
                s.flags.add("saved_" + e.getKey());
                s.rescued++;
                server.getPlayerManager().broadcast(Text.literal("You pulled ").append(Characters.styledName(e.getKey())).append(Text.literal(" out of the fire.")).formatted(Formatting.GREEN), false);
                w.spawnParticles(ParticleTypes.CLOUD, ent.getX(), ent.getY() + 1, ent.getZ(), 30, 0.3, 0.5, 0.3, 0.02);
                ent.discard();
                it.remove();
            }
        }
        int left = seconds - s.timer / 20;
        if (s.timer % 20 == 0) hero.sendMessage(Text.literal("Save who you can: " + s.rescued + "/" + limit + " — " + Math.max(0, left) + "s").formatted(Formatting.RED), true);
        if (s.rescued < limit && left > 0 && !s.rescue.isEmpty()) return null;
        for (Map.Entry<String, UUID> e : s.rescue.entrySet()) {
            Entity ent = w.getEntity(e.getValue());
            if (ent != null) {
                w.spawnParticles(ParticleTypes.LARGE_SMOKE, ent.getX(), ent.getY() + 1, ent.getZ(), 40, 0.4, 0.8, 0.4, 0.02);
                ent.discard();
            }
            if (s.alive(e.getKey())) {
                s.dead.add(e.getKey());
                server.getPlayerManager().broadcast(Characters.styledName(e.getKey()).append(Text.literal(" died in the fire.").formatted(Formatting.DARK_GRAY)), false);
            }
        }
        s.rescue.clear();
        return -1;
    }

    private static Integer updateDestroy(ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        int left = 0;
        for (BlockPos p : s.destroyTargets) if (!w.getBlockState(p).isAir()) left++;
        if (s.timer % 40 == 0) hero.sendMessage(Text.literal(Json.str(step, "hint", "Destroy the targets") + "  (" + left + " left)").formatted(Formatting.GOLD), true);
        if (left > 0) return null;
        s.destroyTargets.clear();
        return -1;
    }

    // ------------------------------------------------------------------- arcs

    private static void endArc(MinecraftServer server, ServerWorld w, StoryState s) {
        server.getPlayerManager().broadcast(Text.literal("— Arc " + s.arc + " complete —").formatted(Formatting.GOLD), false);
        com.fracturesmp.FractureMod.LOG.info("Arc {} complete. Fear {} Renown {} Crown {} Dead {}", s.arc, s.fear, s.renown, s.crown, s.dead);
        for (UUID id : s.surrendered.values()) {
            Entity e = w.getEntity(id);
            if (e != null) e.discard();
        }
        for (UUID id : s.npcs.values()) {
            Entity e = w.getEntity(id);
            if (e != null) e.discard();
        }
        s.surrendered.clear();
        s.npcs.clear();
        s.arc++;
        s.step = 0;
        s.entered = false;
        s.timer = 0;
        s.flags.add("_recap");
        Ranks.addAll(server, 30);
        s.markDirty();
    }

    /** "Previously on Untraceable": what the player did in the arc before this one. */
    static void recap(MinecraftServer server, StoryState s) {
        List<String> lines = new ArrayList<>();
        for (JsonElement e : StoryData.recaps()) {
            JsonObject r = e.getAsJsonObject();
            if (Json.num(r, "arc", 0) == s.arc - 1 && Conditions.test(s, Json.str(r, "if", "true"))) lines.add(Json.str(r, "text", ""));
        }
        if (lines.isEmpty()) return;
        server.getPlayerManager().broadcast(Text.literal("Previously on Untraceable...").formatted(Formatting.DARK_GRAY, Formatting.ITALIC), false);
        for (String l : lines) server.getPlayerManager().broadcast(Text.literal("  " + l).formatted(Formatting.GRAY, Formatting.ITALIC), false);
    }

    public static void jumpToArc(MinecraftServer server, int arc) {
        StoryState s = StoryState.get(server);
        cleanupFight(server, s);
        s.arc = arc;
        go(s, 0);
    }

    public static void skipStep(MinecraftServer server) {
        StoryState s = StoryState.get(server);
        cleanupFight(server, s);
        go(s, s.step + 1);
    }

    private static void cleanupFight(MinecraftServer server, StoryState s) {
        Battles.hideBar();
        ServerWorld w = server.getOverworld();
        List<UUID> all = new ArrayList<>(s.fightHostiles);
        all.addAll(s.fightAllies);
        for (UUID id : all) {
            Entity e = w.getEntity(id);
            if (e != null) e.discard();
        }
        s.fightHostiles.clear();
        s.fightAllies.clear();
    }

    // ------------------------------------------------------------------- secrets and relays

    private static void tickSecrets(MinecraftServer server, StoryState s) {
        if (s.secrets.isEmpty()) return;
        Iterator<StoryState.Secret> it = s.secrets.iterator();
        List<StoryState.Secret> found = new ArrayList<>();
        while (it.hasNext()) {
            StoryState.Secret sec = it.next();
            ServerWorld w = Dims.world(server, sec.dim);
            if (s.started && s.arc > sec.arc + 1) { // secrets can be missed: the ruin collapses after the next arc
                if (w.isChunkLoaded(sec.pos.getX() >> 4, sec.pos.getZ() >> 4)) {
                    BlockEntity be = w.getBlockEntity(sec.pos);
                    if (be instanceof ChestBlockEntity chest) chest.clear();
                }
                it.remove();
                continue;
            }
            if (!w.isChunkLoaded(sec.pos.getX() >> 4, sec.pos.getZ() >> 4)) continue;
            BlockEntity be = w.getBlockEntity(sec.pos);
            boolean stillThere = false;
            if (be instanceof ChestBlockEntity chest) {
                for (int i = 0; i < chest.size(); i++) {
                    if (Registries.ITEM.getId(chest.getStack(i).getItem()).equals(Identifier.of(sec.item))) {
                        stillThere = true;
                        break;
                    }
                }
            }
            if (!stillThere) {
                found.add(sec);
                it.remove();
            }
        }
        for (StoryState.Secret sec : found) {
            server.getPlayerManager().broadcast(Text.literal("Secret found: " + sec.name).formatted(Formatting.LIGHT_PURPLE, Formatting.BOLD), false);
            Ops.run(server, s, sec.ops);
        }
        if (!found.isEmpty()) s.markDirty();
    }

    private static void tickRelays(MinecraftServer server, StoryState s) {
        if (s.relays.isEmpty()) return;
        ServerWorld w = server.getOverworld();
        Iterator<StoryState.Relay> it = s.relays.iterator();
        while (it.hasNext()) {
            StoryState.Relay r = it.next();
            if (!w.isChunkLoaded(r.pos.getX() >> 4, r.pos.getZ() >> 4)) continue;
            if (!w.getBlockState(r.pos).isOf(Blocks.SCULK_SENSOR)) {
                it.remove();
                s.markDirty();
                continue;
            }
            ServerPlayerEntity owner = server.getPlayerManager().getPlayer(r.owner);
            if (owner == null) continue;
            List<Entity> near = w.getOtherEntities(owner, new net.minecraft.util.math.Box(r.pos).expand(12), e ->
                    (e instanceof ServerPlayerEntity p && !p.isSpectator() && !p.isSneaking()) || (e instanceof FighterEntity f && f.hostile && !f.passive));
            for (Entity e : near) {
                if (e instanceof net.minecraft.entity.LivingEntity le) le.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 60, 0, false, false));
                owner.sendMessage(Text.literal("Relay (" + r.pos.getX() + ", " + r.pos.getZ() + "): ").formatted(Formatting.DARK_AQUA)
                        .append(e.getDisplayName()).append(Text.literal(" detected")), true);
            }
        }
    }

    // ------------------------------------------------------------------- positions

    public static BlockPos ground(ServerWorld w, int x, int z, int dy) {
        // other dimensions have fixed building levels: the pieces there carve and build their own floors
        if (w.getRegistryKey() == net.minecraft.world.World.NETHER || w.getRegistryKey() == net.minecraft.world.World.END || w.getRegistryKey() == Dims.FORGE) return new BlockPos(x, 70 + dy, z);
        if (w.getRegistryKey() == Dims.UNDERWORLD) return new BlockPos(x, 20 + dy, z);
        w.getChunk(x >> 4, z >> 4);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y + dy, z);
    }

    private static int[] region(StoryState s, JsonObject step) {
        int[] arcRegion = Json.ints(StoryData.arc(s.arc), "region", 0, 0);
        return Json.ints(step, "region", arcRegion[0], arcRegion[1]);
    }

    private static void openTradingPost(MinecraftServer server, StoryState s) {
        ServerWorld w = server.getOverworld();
        BlockPos c = ground(w, s.anchor.getX() + 3500, s.anchor.getZ(), 0); // ~300 blocks east of where Season 2 begins
        Structures.Result r = Structures.build(w, "arena", c, 10, "spawn");
        s.places.put("s2_post", r.center);
        com.fracturesmp.shop.Shops.tradingPost(server, r.center);
        s.markDirty();
        server.getPlayerManager().broadcast(Text.literal("A trading post has opened about 300 blocks east of where Season 2 began. Sable sells everything Marlo and Rook do.")
                .formatted(Formatting.GOLD), false);
    }

    public static BlockPos regionCenter(ServerWorld w, StoryState s) {
        int[] r = Json.ints(StoryData.arc(s.arc), "region", 0, 0);
        return ground(w, s.anchor.getX() + r[0], s.anchor.getZ() + r[1], 0);
    }

    /** Where a step happens: "place" (something built earlier), "at": "hero", or "at": [dx, dy, dz] from the arc's region. */
    public static BlockPos resolve(ServerWorld w, StoryState s, JsonObject step, ServerPlayerEntity hero) {
        String place = Json.str(step, "place", "");
        if (!place.isEmpty() && s.places.containsKey(place)) {
            int[] off = Json.ints(step, "offset", 0, 0, 0);
            return s.places.get(place).add(off[0], off[1], off[2]);
        }
        if (step.has("at") && step.get("at").isJsonPrimitive()) {
            Vec3d look = hero.getRotationVec(1f).multiply(1, 0, 1).normalize();
            int dist = Json.num(step, "ahead", 8);
            return ground(w, (int) Math.floor(hero.getX() + look.x * dist), (int) Math.floor(hero.getZ() + look.z * dist), 0);
        }
        int[] r = region(s, step);
        int[] at = Json.ints(step, "at", 0, 0, 0);
        int x = s.anchor.getX() + r[0] + at[0], z = s.anchor.getZ() + r[1] + at[2];
        if (w.getRegistryKey() == net.minecraft.world.World.NETHER) { // nether coordinates are an eighth of the overworld's
            x = Math.floorDiv(x, 8);
            z = Math.floorDiv(z, 8);
        }
        return ground(w, x, z, at[1]);
    }

    private static List<ItemStack> items(JsonObject step) {
        List<ItemStack> out = new ArrayList<>();
        for (JsonElement e : Json.arr(step, "items")) out.add(Ops.stack(e.getAsString()));
        return out;
    }

    // ------------------------------------------------------------------- start

    private static UUID autoStartPlayer = null;
    private static int autoStartAt = 0;

    /** The story begins on its own a few seconds after the first player joins a fresh world. */
    public static void queueAutoStart(ServerPlayerEntity player) {
        StoryState s = StoryState.get(player.getEntityWorld().getServer());
        if (s.started || s.finished || !com.fracturesmp.FractureConfig.autoStart) return;
        autoStartPlayer = player.getUuid();
        autoStartAt = ticks + 100;
    }

    private static void autoStart(MinecraftServer server) {
        if (autoStartPlayer == null || ticks < autoStartAt) return;
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(autoStartPlayer);
        autoStartPlayer = null;
        StoryState s = StoryState.get(server);
        if (p == null || s.started || s.finished) return;
        BlockPos spawn = server.getOverworld().getSpawnPoint().getPos();
        start(server, p, new BlockPos(spawn.getX(), p.getBlockY(), spawn.getZ()));
    }

    public static void start(MinecraftServer server, ServerPlayerEntity hero) {
        start(server, hero, hero.getBlockPos());
    }

    public static void start(MinecraftServer server, ServerPlayerEntity hero, BlockPos anchor) {
        StoryState s = StoryState.get(server);
        s.clear();
        com.fracturesmp.quest.QuestState.get(server).clear();
        s.started = true;
        s.hero = hero.getUuid();
        hero.giveItemStack(new net.minecraft.item.ItemStack(com.fracturesmp.item.ModItems.CODEX));
        s.anchor = anchor;
        s.markDirty();
        go(s, 0);
        JsonObject echo = Echo.load();
        int runs = Json.num(echo, "runs", 0);
        // the opening is kept clean: the story's own welcome and rules are the only messages
        if (runs > 0) com.fracturesmp.FractureMod.LOG.info("Echo #{}", runs);
    }
}
