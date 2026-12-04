package com.fracturesmp.quest;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.net.DialoguePayload;
import com.fracturesmp.story.Characters;
import com.fracturesmp.story.Conditions;
import com.fracturesmp.story.Json;
import com.fracturesmp.story.Ops;
import com.fracturesmp.story.StoryState;
import com.fracturesmp.story.Structures;
import com.fracturesmp.world.BuildQueue;
import com.fracturesmp.world.Pieces;
import com.fracturesmp.world.Regions;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Side quests: givers stand in every city. Talk to them (right-click) to take quests.
 * Objectives: reach, collect, fight, loot, talk. Progress shows on a boss bar.
 */
public final class SideQuests {
    private SideQuests() {}

    public static final int MAX_ACTIVE = 4;
    public static final int OFFER = 1000, CONFIRM = 2000;

    private static final Map<String, JsonObject> QUESTS = new LinkedHashMap<>();
    private static JsonObject givers = new JsonObject();
    private static final Map<UUID, List<String>> offers = new HashMap<>();
    private static final Map<UUID, String> confirming = new HashMap<>();
    private static final Map<UUID, ServerBossBar> bars = new HashMap<>();
    private static final Map<UUID, UUID[]> fighterOwner = new HashMap<>(); // fighter -> {player}

    public static void load() {
        QUESTS.clear();
        try (InputStream in = SideQuests.class.getResourceAsStream("/data/fracture/story/quests.json")) {
            if (in == null) return;
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            givers = root.getAsJsonObject("givers");
            for (JsonElement e : root.getAsJsonArray("quests")) {
                JsonObject q = e.getAsJsonObject();
                QUESTS.put(Json.str(q, "id", ""), q);
            }
        } catch (Exception ex) {
            com.fracturesmp.FractureMod.LOG.error("Could not load quests", ex);
        }
    }

    public static int count() {
        return QUESTS.size();
    }

    public static JsonObject quest(String id) {
        return QUESTS.get(id);
    }

    public static Iterable<String> ids() {
        return QUESTS.keySet();
    }

    // ================================================================= givers

    /** Puts the quest givers of a region into the world once it is built. */
    public static void onRegionBuilt(MinecraftServer server, String region) {
        StoryState s = StoryState.get(server);
        ServerWorld w = server.getOverworld();
        for (Map.Entry<String, JsonElement> e : givers.entrySet()) {
            JsonObject g = e.getValue().getAsJsonObject();
            if (!region.equals(Json.str(g, "region", ""))) continue;
            if (s.flags.contains("giver_" + e.getKey() + "_gone")) continue;
            if (s.givers.containsKey(e.getKey()) && w.getEntity(s.givers.get(e.getKey())) != null) continue;
            spawnGiver(w, s, e.getKey(), g);
        }
    }

    public static void spawnGiver(ServerWorld w, StoryState s, String id, JsonObject g) {
        Regions.Region r = Regions.get(Json.str(g, "region", "crossroads"));
        if (r == null) return;
        int[] at = Json.ints(g, "at", 0, 0);
        int x = s.anchor.getX() + r.x() + at[0], z = s.anchor.getZ() + r.z() + at[1];
        w.getChunk(x >> 4, z >> 4);
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        FighterEntity f = ModEntities.FIGHTER.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (f == null) return;
        f.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 0, 0);
        f.setup(id, "grunt", "sword", false, false, 1, 1, null, null);
        f.passive = true;
        f.questGiver = id;
        f.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        f.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, ItemStack.EMPTY);
        f.equipStack(net.minecraft.entity.EquipmentSlot.CHEST, ItemStack.EMPTY);
        f.equipStack(net.minecraft.entity.EquipmentSlot.LEGS, ItemStack.EMPTY);
        f.equipStack(net.minecraft.entity.EquipmentSlot.FEET, ItemStack.EMPTY);
        f.setCustomName(Characters.styledName(id).append(Text.literal(" [!]").formatted(Formatting.GOLD)));
        f.setCustomNameVisible(true);
        w.spawnEntity(f);
        s.givers.put(id, NbtX.getUuid(f, ));
        s.markDirty();
        // a little signpost platform
        w.setBlockState(new BlockPos(x, y - 1, z), Blocks.CHISELED_STONE_BRICKS.getDefaultState());
    }

    // ================================================================= talking

    public static void talk(ServerPlayerEntity player, FighterEntity giver) {
        MinecraftServer server = player.getEntityWorld().getServer();
        if (server == null) return;
        QuestState qs = QuestState.get(server);
        StoryState s = StoryState.get(server);
        String gid = giver.questGiver;

        // hand-ins
        for (QuestState.Active a : qs.active(NbtX.getUuid(player, ))) {
            JsonObject obj = objective(a);
            if (obj != null && "talk".equals(Json.str(obj, "type", "")) && gid.equals(Json.str(obj, "giver", ""))) {
                advance(server, player, a);
                return;
            }
        }

        List<String> list = new ArrayList<>();
        for (JsonObject q : QUESTS.values()) {
            String id = Json.str(q, "id", "");
            if (!gid.equals(Json.str(q, "giver", ""))) continue;
            if (qs.done(NbtX.getUuid(player, )).contains(id) || isActive(qs, NbtX.getUuid(player, ), id)) continue;
            if (s.arc < Json.num(q, "minArc", 1)) continue;
            String after = Json.str(q, "after", "");
            if (!after.isEmpty() && !qs.done(NbtX.getUuid(player, )).contains(after)) continue;
            if (!Conditions.test(s, Json.str(q, "if", "true"))) continue;
            list.add(id);
            if (list.size() >= 5) break;
        }
        JsonObject g = givers.has(gid) ? givers.getAsJsonObject(gid) : new JsonObject();
        JsonArray lines = new JsonArray();
        lines.add(Json.str(g, "greeting", "What do you need?"));
        JsonArray choices = new JsonArray();
        if (list.isEmpty()) {
            int remaining = 0;
            for (JsonObject q : QUESTS.values()) if (gid.equals(Json.str(q, "giver", "")) && !qs.done(NbtX.getUuid(player, )).contains(Json.str(q, "id", ""))) remaining++;
            lines.add(remaining == 0 ? "You've done everything I could ask. Thank you." : "Nothing more for you yet. Come back as the story moves on.");
        } else {
            lines.add("I have " + list.size() + " job" + (list.size() == 1 ? "" : "s") + " for you.");
            for (String id : list) choices.add(Json.str(QUESTS.get(id), "title", id) + "  " + stars(QUESTS.get(id)));
            choices.add("Not now.");
        }
        offers.put(NbtX.getUuid(player, ), list);
        send(player, gid, lines, choices, OFFER);
    }

    private static String stars(JsonObject q) {
        int d = Json.num(q, "difficulty", 1);
        return "*".repeat(Math.max(1, Math.min(5, d)));
    }

    private static void send(ServerPlayerEntity player, String speaker, JsonArray lines, JsonArray choices, int offset) {
        JsonObject payload = new JsonObject();
        payload.addProperty("name", Characters.name(speaker));
        payload.addProperty("skin", Characters.skin(speaker));
        Integer color = Characters.color(speaker).getColorValue();
        payload.addProperty("color", color == null ? 0xFFFFFF : color);
        payload.add("lines", lines);
        payload.add("choices", choices);
        payload.addProperty("canChoose", true);
        payload.addProperty("offset", offset);
        ServerPlayNetworking.send(player, new DialoguePayload(payload.toString()));
    }

    /** Choices from quest dialogues arrive here (indexes >= 999). */
    public static void onChoice(ServerPlayerEntity player, int index) {
        MinecraftServer server = player.getEntityWorld().getServer();
        if (server == null) return;
        if (index >= CONFIRM - 1) {
            String id = confirming.remove(NbtX.getUuid(player, ));
            if (id == null || index != CONFIRM) return;
            accept(server, player, id);
            return;
        }
        List<String> list = offers.remove(NbtX.getUuid(player, ));
        int pick = index - OFFER;
        if (list == null || pick < 0 || pick >= list.size()) return;
        String id = list.get(pick);
        JsonObject q = QUESTS.get(id);
        JsonArray lines = new JsonArray();
        for (String l : Json.lines(q, "text")) lines.add(l);
        lines.add("Reward: " + Json.str(q, "rewardText", "a fair payment"));
        JsonArray choices = new JsonArray();
        choices.add("Accept.");
        choices.add("Decline.");
        confirming.put(NbtX.getUuid(player, ), id);
        send(player, Json.str(q, "giver", "narrator"), lines, choices, CONFIRM);
    }

    private static boolean isActive(QuestState qs, UUID player, String id) {
        for (QuestState.Active a : qs.active(player)) if (a.id.equals(id)) return true;
        return false;
    }

    public static void accept(MinecraftServer server, ServerPlayerEntity player, String id) {
        QuestState qs = QuestState.get(server);
        List<QuestState.Active> act = qs.active(NbtX.getUuid(player, ));
        if (act.size() >= MAX_ACTIVE) {
            player.sendMessage(Text.literal("You already carry " + MAX_ACTIVE + " quests. Finish or abandon one (/quests).").formatted(Formatting.RED), false);
            return;
        }
        if (isActive(qs, NbtX.getUuid(player, ), id) || !QUESTS.containsKey(id)) return;
        QuestState.Active a = new QuestState.Active();
        a.id = id;
        act.add(a);
        qs.markDirty();
        JsonObject q = QUESTS.get(id);
        player.sendMessage(Text.literal("Quest accepted: ").formatted(Formatting.GOLD).append(Text.literal(Json.str(q, "title", id)).formatted(Formatting.YELLOW)), false);
        Ops.run(server, StoryState.get(server), Json.arr(q, "onAccept"));
        prepare(server, player, a);
    }

    // ================================================================= objectives

    static JsonObject objective(QuestState.Active a) {
        JsonObject q = QUESTS.get(a.id);
        if (q == null) return null;
        JsonArray objs = Json.arr(q, "objectives");
        return a.step < objs.size() ? objs.get(a.step).getAsJsonObject() : null;
    }

    /** Resolves where an objective happens and builds what it needs (camp, shrine, ruin, chest). */
    static void prepare(MinecraftServer server, ServerPlayerEntity player, QuestState.Active a) {
        JsonObject obj = objective(a);
        if (obj == null || a.prepared) return;
        StoryState s = StoryState.get(server);
        ServerWorld w = server.getOverworld();
        a.prepared = true;
        String type = Json.str(obj, "type", "reach");
        if ("talk".equals(type)) {
            UUID gid = s.givers.get(Json.str(obj, "giver", ""));
            Entity g = gid == null ? null : w.getEntity(gid);
            a.target = g != null ? g.getBlockPos() : regionPos(s, obj);
            return;
        }
        if ("collect".equals(type)) return;
        BlockPos t = regionPos(s, obj);
        a.target = t;
        String structure = Json.str(obj, "structure", "");
        List<ItemStack> loot = new ArrayList<>();
        for (JsonElement e : Json.arr(obj, "items")) loot.add(Ops.stack(e.getAsString()));
        if (!structure.isEmpty()) {
            QuestState qs = QuestState.get(server);
            BuildQueue.add(w, p -> {
                BlockPos chest = switch (structure) {
                    case "camp" -> Pieces.camp(p, t.getX(), t.getZ(), net.minecraft.block.Blocks.BROWN_WOOL);
                    case "shrine" -> Pieces.shrine(p, t.getX(), t.getZ(), net.minecraft.block.Blocks.MOSSY_STONE_BRICKS, net.minecraft.block.Blocks.CHISELED_STONE_BRICKS);
                    case "ruin" -> {
                        Pieces.ruinHouse(p, t.getX() - 4, t.getZ() - 4, 8, 8);
                        yield null;
                    }
                    case "tower" -> {
                        Pieces.roundTower(p, t.getX(), t.getZ(), 3, 14, net.minecraft.block.Blocks.MOSSY_STONE_BRICKS, net.minecraft.block.Blocks.STONE_BRICKS, net.minecraft.block.Blocks.GRAY_BANNER);
                        yield null;
                    }
                    default -> null;
                };
                a.chest = chest;
                qs.markDirty();
            });
            if (!loot.isEmpty()) {
                BuildQueue.add(w, p -> {
                    if (a.chest == null) {
                        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, t.getX(), t.getZ());
                        a.chest = new BlockPos(t.getX() + 1, y, t.getZ() + 1);
                        w.setBlockState(a.chest, Blocks.CHEST.getDefaultState());
                    }
                    Structures.fillChest(w, a.chest, loot);
                });
            }
        } else if (!loot.isEmpty()) {
            BuildQueue.add(w, p -> {
                int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, t.getX(), t.getZ());
                a.chest = new BlockPos(t.getX(), y, t.getZ());
                w.setBlockState(a.chest, Blocks.CHEST.getDefaultState());
                Structures.fillChest(w, a.chest, loot);
            });
        }
    }

    static BlockPos regionPos(StoryState s, JsonObject obj) {
        Regions.Region r = Regions.get(Json.str(obj, "region", "crossroads"));
        int[] at = Json.ints(obj, "at", 0, 0);
        int rx = r == null ? 0 : r.x(), rz = r == null ? 0 : r.z();
        return new BlockPos(s.anchor.getX() + rx + at[0], 64, s.anchor.getZ() + rz + at[1]);
    }

    public static void tick(MinecraftServer server, int ticks) {
        if (ticks % 20 != 0) return;
        QuestState qs = QuestState.get(server);
        ServerWorld w = server.getOverworld();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) tickPlayer(server, player, ticks);
    }

    public static void tickPlayer(MinecraftServer server, ServerPlayerEntity player, int ticks) {
        QuestState qs = QuestState.get(server);
        ServerWorld w = server.getOverworld();
        {
            List<QuestState.Active> list = qs.active(NbtX.getUuid(player, ));
            ServerBossBar bar = bars.get(NbtX.getUuid(player, ));
            if (list.isEmpty()) {
                if (bar != null) bar.setVisible(false);
                return;
            }
            for (QuestState.Active a : new ArrayList<>(list)) progress(server, w, player, a);
            list = qs.active(NbtX.getUuid(player, ));
            if (list.isEmpty()) {
                if (bar != null) bar.setVisible(false);
                return;
            }
            QuestState.Active show = list.get((ticks / 100) % list.size());
            updateBar(player, show, list.size());
        }
    }

    private static void updateBar(ServerPlayerEntity player, QuestState.Active a, int count) {
        JsonObject q = QUESTS.get(a.id);
        JsonObject obj = objective(a);
        if (q == null || obj == null) return;
        ServerBossBar bar = bars.computeIfAbsent(NbtX.getUuid(player, ), k -> {
            ServerBossBar b = new ServerBossBar(Text.literal(""), BossBar.Color.YELLOW, BossBar.Style.NOTCHED_6);
            b.addPlayer(player);
            return b;
        });
        if (!bar.getPlayers().contains(player)) bar.addPlayer(player);
        String dist = "";
        String type = Json.str(obj, "type", "reach");
        if (!"collect".equals(type)) {
            double dx = player.getX() - a.target.getX(), dz = player.getZ() - a.target.getZ();
            dist = "  " + (int) Math.sqrt(dx * dx + dz * dz) + "m (" + a.target.getX() + ", " + a.target.getZ() + ")";
        } else {
            ItemStack want = Ops.stack(Json.str(obj, "item", "minecraft:stone"));
            dist = "  " + Math.min(player.getInventory().count(want.getItem()), Json.num(obj, "count", 1)) + "/" + Json.num(obj, "count", 1);
        }
        bar.setName(Text.literal((count > 1 ? "[" + count + "] " : "") + Json.str(q, "title", "") + ": " + Json.str(obj, "hint", "") + dist));
        bar.setPercent(Math.max(0.05F, (float) a.step / Math.max(1, Json.arr(q, "objectives").size())));
        bar.setVisible(true);
    }

    private static void progress(MinecraftServer server, ServerWorld w, ServerPlayerEntity player, QuestState.Active a) {
        JsonObject obj = objective(a);
        if (obj == null) {
            finish(server, player, a);
            return;
        }
        if (!a.prepared) prepare(server, player, a);
        String type = Json.str(obj, "type", "reach");
        double dx = player.getX() - a.target.getX(), dz = player.getZ() - a.target.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        switch (type) {
            case "reach" -> {
                if (dist <= Json.num(obj, "radius", 8)) advance(server, player, a);
            }
            case "talk" -> {
                if (dist <= 3.5) advance(server, player, a);
            }
            case "collect" -> {
                ItemStack want = Ops.stack(Json.str(obj, "item", "minecraft:stone"));
                int need = Json.num(obj, "count", 1);
                if (player.getInventory().count(want.getItem()) >= need) {
                    if (Json.bool(obj, "take", true)) com.fracturesmp.item.Abilities.take(player, want.getItem(), need);
                    advance(server, player, a);
                }
            }
            case "loot" -> {
                if (a.chest == null || !w.isChunkLoaded(a.chest.getX() >> 4, a.chest.getZ() >> 4)) return;
                BlockEntity be = w.getBlockEntity(a.chest);
                boolean empty = true;
                if (be instanceof ChestBlockEntity chest) for (int i = 0; i < chest.size(); i++) if (!chest.getStack(i).isEmpty()) empty = false;
                if (empty) advance(server, player, a);
            }
            case "fight" -> {
                if (!a.spawned) {
                    if (dist > 48) return;
                    spawnEnemies(server, w, player, a, obj);
                    return;
                }
                a.fighters.removeIf(id -> {
                    Entity e = w.getEntity(id);
                    return e instanceof FighterEntity f && (!f.isAlive() || f.surrendered);
                });
                if (a.fighters.isEmpty()) {
                    advance(server, player, a);
                }
            }
            default -> advance(server, player, a);
        }
    }

    private static void spawnEnemies(MinecraftServer server, ServerWorld w, ServerPlayerEntity player, QuestState.Active a, JsonObject obj) {
        StoryState s = StoryState.get(server);
        int i = 0;
        for (JsonElement e : Json.arr(obj, "enemies")) {
            JsonObject en = e.getAsJsonObject();
            int count = Json.num(en, "count", 1);
            for (int k = 0; k < count; k++, i++) {
                double ang = i * 1.3;
                int x = a.target.getX() + (int) Math.round(Math.cos(ang) * 5), z = a.target.getZ() + (int) Math.round(Math.sin(ang) * 5);
                w.getChunk(x >> 4, z >> 4);
                int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
                FighterEntity f = ModEntities.FIGHTER.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
                if (f == null) continue;
                f.refreshPositionAndAngles(x + 0.5, y, z + 0.5, 0, 0);
                int level = 1 + Math.max(s.arc, Json.num(QUESTS.get(a.id), "minArc", 1)) / 3 + ("champion".equals(Json.str(en, "tier", "elite")) ? 2 : 0);
                f.setup(Json.str(en, "char", "raider"), Json.str(en, "tier", "elite"), Json.str(en, "kit", "sword"), true,
                        Json.bool(en, "yield", false), level, Math.max(s.arc, Json.num(QUESTS.get(a.id), "minArc", 1)), player, s);
                String name = Json.str(en, "name", "");
                if (!name.isEmpty()) {
                    f.setCustomName(Text.empty().append(com.fracturesmp.entity.FighterEntity.tierTag(f.tier, Math.max(s.arc, Json.num(QUESTS.get(a.id), "minArc", 1)), true)).append(Text.literal(name).formatted(Formatting.RED)));
                    f.setCustomNameVisible(true);
                }
                f.questOwner = NbtX.getUuid(player, );
                w.spawnEntity(f);
                a.fighters.add(NbtX.getUuid(f, ));
            }
        }
        a.spawned = true;
        QuestState.get(server).markDirty();
        String hint = Json.str(obj, "intro", "");
        if (!hint.isEmpty()) player.sendMessage(Text.literal(hint).formatted(Formatting.RED), false);
        w.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.6f, 1.4f);
    }

    static void advance(MinecraftServer server, ServerPlayerEntity player, QuestState.Active a) {
        JsonObject obj = objective(a);
        if (obj != null) {
            String say = Json.str(obj, "done", "");
            if (!say.isEmpty()) player.sendMessage(Text.literal(say).formatted(Formatting.GRAY, Formatting.ITALIC), false);
        }
        a.step++;
        a.prepared = false;
        a.spawned = false;
        a.fighters.clear();
        a.chest = null;
        QuestState.get(server).markDirty();
        if (objective(a) == null) finish(server, player, a);
        else {
            player.getEntityWorld().playSound(null, player.getBlockPos(), SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.6f, 1.2f);
            prepare(server, player, a);
        }
    }

    static void finish(MinecraftServer server, ServerPlayerEntity player, QuestState.Active a) {
        QuestState qs = QuestState.get(server);
        qs.active(NbtX.getUuid(player, )).remove(a);
        qs.done(NbtX.getUuid(player, )).add(a.id);
        qs.markDirty();
        JsonObject q = QUESTS.get(a.id);
        StoryState s = StoryState.get(server);
        for (JsonElement e : Json.arr(q, "reward")) {
            String op = e.getAsString();
            if (op.startsWith("give:")) {
                ItemStack st = Ops.stack(op.substring(5));
                if (st.isOf(net.minecraft.item.Items.EMERALD)) qs.emeraldsEarned.merge(NbtX.getUuid(player, ), st.getCount(), Integer::sum);
                if (!player.giveItemStack(st)) player.dropItem(st, false);
            } else {
                Ops.run(server, s, op);
            }
        }
        player.sendMessage(Text.literal("Quest complete: ").formatted(Formatting.GREEN, Formatting.BOLD)
                .append(Text.literal(Json.str(q, "title", a.id)).formatted(Formatting.GREEN))
                .append(Text.literal("  (" + qs.done(NbtX.getUuid(player, )).size() + "/" + QUESTS.size() + " side quests)").formatted(Formatting.DARK_GREEN)), false);
        player.getEntityWorld().playSound(null, player.getBlockPos(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.7f, 1.0f);
    }

    public static void abandon(MinecraftServer server, ServerPlayerEntity player, int index) {
        QuestState qs = QuestState.get(server);
        List<QuestState.Active> list = qs.active(NbtX.getUuid(player, ));
        if (index < 0 || index >= list.size()) return;
        QuestState.Active a = list.remove(index);
        ServerWorld w = server.getOverworld();
        for (UUID id : a.fighters) {
            Entity e = w.getEntity(id);
            if (e != null) e.discard();
        }
        qs.markDirty();
        player.sendMessage(Text.literal("Quest abandoned: " + Json.str(QUESTS.get(a.id), "title", a.id)).formatted(Formatting.GRAY), false);
    }

    public static void list(ServerPlayerEntity player) {
        QuestState qs = QuestState.get(player.getEntityWorld().getServer());
        List<QuestState.Active> list = qs.active(NbtX.getUuid(player, ));
        player.sendMessage(Text.literal("Side quests done: " + qs.done(NbtX.getUuid(player, )).size() + "/" + QUESTS.size()).formatted(Formatting.GOLD), false);
        if (list.isEmpty()) player.sendMessage(Text.literal("No active quests. Look for people with a gold [!] in the cities.").formatted(Formatting.GRAY), false);
        for (int i = 0; i < list.size(); i++) {
            QuestState.Active a = list.get(i);
            JsonObject obj = objective(a);
            player.sendMessage(Text.literal((i + 1) + ". " + Json.str(QUESTS.get(a.id), "title", a.id) + " — " + (obj == null ? "done" : Json.str(obj, "hint", "")) + "  @ " + a.target.getX() + ", " + a.target.getZ()).formatted(Formatting.YELLOW), false);
        }
    }

    /** A quest enemy died or yielded. */
    public static void onFighterGone(MinecraftServer server, UUID fighter) {
        QuestState qs = QuestState.get(server);
        for (List<QuestState.Active> list : qs.active.values())
            for (QuestState.Active a : list)
                if (a.fighters.remove(fighter)) qs.markDirty();
    }

    public static void removeBar(UUID player) {
        ServerBossBar b = bars.remove(player);
        if (b != null) b.clearPlayers();
    }

    /** Test helper: walks the active quests of a player to completion. */
    public static void autoComplete(MinecraftServer server, ServerPlayerEntity player) {
        QuestState qs = QuestState.get(server);
        ServerWorld w = server.getOverworld();
        for (QuestState.Active a : new ArrayList<>(qs.active(NbtX.getUuid(player, )))) {
            JsonObject obj = objective(a);
            if (obj == null) continue;
            String type = Json.str(obj, "type", "reach");
            w.setChunkForced(a.target.getX() >> 4, a.target.getZ() >> 4, true); // a fake player loads no chunks
            switch (type) {
                case "reach", "talk" -> player.refreshPositionAndAngles(a.target.getX() + 0.5, a.target.getY(), a.target.getZ() + 0.5, 0, 0);
                case "collect" -> {
                    ItemStack want = Ops.stack(Json.str(obj, "item", "minecraft:stone"));
                    want.setCount(Json.num(obj, "count", 1));
                    player.getInventory().insertStack(want);
                }
                case "loot" -> {
                    if (a.chest != null && w.getBlockEntity(a.chest) instanceof ChestBlockEntity c) c.clear();
                }
                case "fight" -> {
                    player.refreshPositionAndAngles(a.target.getX() + 0.5, a.target.getY(), a.target.getZ() + 0.5, 0, 0);
                    for (UUID id : new ArrayList<>(a.fighters)) {
                        Entity e = w.getEntity(id);
                        if (e instanceof FighterEntity f && f.isAlive()) {
                            if (f.yields) f.surrender();
                            else f.kill((net.minecraft.server.world.ServerWorld) f.getEntityWorld());
                        }
                    }
                }
                default -> {
                }
            }
        }
    }
}
