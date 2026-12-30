package com.fracturesmp.story;

import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.item.ModItems;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The finale: the Last War. A 520-block battlefield valley in the Forge, your camp in the west, the Smith's fortress in
 * the east. You alone against his army: every old enemy of the server, about 160 of them, coming in waves of up to 70
 * at once, mace divers everywhere. Break the army and the Smith himself comes down: a vanilla-style player fighter with
 * heavy damage reduction and fast healing. Bring him to his knees to win.
 */
public final class WarFight {
    private WarFight() {}

    public static final int ARMY = 160, CAP = 70;
    private static final String TAG = "fracture_war";
    private static final int HALF_X = 260, HALF_Z = 105;

    /** /fracture war: replay the Last War in a finished world (no story changes, nothing to lose). */
    private static boolean replaying = false;

    public static void replay(MinecraftServer server, ServerPlayerEntity hero) {
        StoryState s = StoryState.get(server);
        if (active()) return;
        replaying = true;
        s.flags.remove("_war_armed");
        start(server, s, hero);
    }

    /** Drives a replay (the story isn't running it). */
    public static void replayTick(MinecraftServer server) {
        if (!replaying || !active()) return;
        StoryState s = StoryState.get(server);
        ServerPlayerEntity hero = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
        if (hero == null) return;
        if (tick(server, s, hero)) replaying = false;
    }

    private static int phase = 0; // 0 off, 1 building, 2 intro, 3 army, 4 the Smith, 5 won
    private static int t, spawned, killed, column, bossTimer, lostTicks;
    private static BlockPos v;
    private static UUID boss;
    private static final List<UUID> army = new ArrayList<>();
    private static final Map<UUID, Integer> missing = new HashMap<>();
    private static ServerBossBar bar;
    private static List<long[]> structureOps;
    private static int structureAt;

    public static boolean active() {
        return phase > 0;
    }

    private static ServerWorld forge(MinecraftServer server) {
        return Dims.world(server, "forge");
    }

    private static ServerWorld heroWorld(ServerPlayerEntity hero) {
        return hero.getEntityWorld();
    }

    private static Vec3d pos(net.minecraft.entity.Entity e) {
        return new Vec3d(e.getX(), e.getY(), e.getZ());
    }

    private static void say(MinecraftServer server, String who, String line, Formatting color) {
        Text t = who == null ? Text.literal(line).formatted(color, Formatting.ITALIC)
                : Text.literal("<" + who + "> ").formatted(color, Formatting.BOLD).append(Text.literal(line).formatted(Formatting.WHITE));
        server.getPlayerManager().broadcast(t, false);
    }

    private static void title(ServerPlayerEntity p, String main, String sub) {
        p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.TitleS2CPacket(Text.literal(main).formatted(Formatting.DARK_RED)));
        p.networkHandler.sendPacket(new net.minecraft.network.packet.s2c.play.SubtitleS2CPacket(Text.literal(sub).formatted(Formatting.GOLD)));
    }

    // =================================================================== start / finish

    public static void start(MinecraftServer server, StoryState s, ServerPlayerEntity hero) {
        ServerWorld w = forge(server);
        BlockPos f = s.places.getOrDefault("true_forge", BlockPos.ORIGIN);
        v = new BlockPos(f.getX(), 120, f.getZ() + 2200);
        s.places.put("war_valley", v);
        // anything left from a war that was interrupted (a restart) goes
        for (FighterEntity e : w.getEntitiesByClass(FighterEntity.class, new net.minecraft.util.math.Box(v).expand(HALF_X + 40, 90, HALF_Z + 40),
                e -> e.getCommandTags().contains(TAG))) e.discard();
        army.clear();
        missing.clear();
        spawned = killed = 0;
        boss = null;
        t = 0;
        column = 0;
        structureOps = null;
        structureAt = 0;
        phase = s.flags.contains("_war_valley_built") ? 2 : 1;
        if (bar == null) bar = new ServerBossBar(Text.literal("The Last War"), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
        bar.clearPlayers();
        bar.addPlayer(hero);
        bar.setPercent(0f);
        bar.setName(Text.literal("The Forge is building the battlefield..."));
    }

    private static boolean finish(MinecraftServer server, StoryState s, ServerPlayerEntity hero) {
        ServerWorld w = forge(server);
        for (UUID id : army) {
            var e = w.getEntity(id);
            if (e != null) e.discard();
        }
        if (boss != null) {
            var e = w.getEntity(boss);
            if (e != null) e.discard();
        }
        army.clear();
        if (bar != null) bar.clearPlayers();
        com.fracturesmp.entity.Tactics.warMode = false;
        phase = 0;
        if (!replaying) s.flags.add("_godfight_done");
        s.markDirty();
        BlockPos top = s.places.get("true_forge.top");
        if (top != null && hero != null) ForgeSmith.teleport(hero, w, Vec3d.ofBottomCenter(top).add(0, 0.1, 0));
        return true;
    }

    // =================================================================== the battlefield

    /** Height of the ground at (x, z), relative to the valley floor: rolling field, craters, steep valley walls. */
    private static int height(int x, int z) {
        double h = 2.5 * Math.sin(x / 23.0) + 2.0 * Math.cos(z / 17.0) + 1.5 * Math.sin((x + z) / 31.0) + Math.sin(x / 7.0) * Math.cos(z / 9.0);
        int az = Math.abs(z);
        if (az > 70) h += (az - 70) * (az - 70) / 32.0;              // the valley walls
        int ax = Math.abs(x);
        if (ax > 245) h += (ax - 245) * (ax - 245) / 6.0;            // closed at both ends
        // shell craters in no man's land
        for (int[] c : CRATERS) {
            double d = Math.hypot(x - c[0], z - c[1]);
            if (d < c[2]) h -= (c[2] - d) * 0.9;
        }
        return (int) Math.round(Math.min(h, 34));
    }

    private static final int[][] CRATERS = {{-60, 20, 6}, {-20, -35, 5}, {15, 12, 7}, {48, -18, 5}, {85, 30, 6}, {-95, -10, 5}, {120, -40, 6},
            {-130, 38, 4}, {0, 50, 5}, {60, 52, 4}, {-40, -60, 4}, {150, 15, 5}};

    private static long seed(int x, int z) {
        long h = x * 73428767L ^ z * 912931L;
        return (h * h + 0x9E3779B97F4A7C15L) >>> 13;
    }

    /** Builds a slice of the valley floor each tick (a few thousand blocks), then the fortresses. Returns progress 0..1. */
    private static float buildStep(ServerWorld w) {
        int width = HALF_X * 2 + 1, depth = HALF_Z * 2 + 1;
        int total = width * depth;
        int budget = 4200;
        BlockState grass = Blocks.GRASS_BLOCK.getDefaultState(), dirt = Blocks.DIRT.getDefaultState(), stone = Blocks.STONE.getDefaultState(),
                deep = Blocks.DEEPSLATE.getDefaultState(), coarse = Blocks.COARSE_DIRT.getDefaultState(), gravel = Blocks.GRAVEL.getDefaultState(),
                podzol = Blocks.PODZOL.getDefaultState(), moss = Blocks.MOSS_BLOCK.getDefaultState();
        // walk the valley chunk by chunk so each chunk loads once
        int chunksX = (width + 15) / 16, chunksZ = (depth + 15) / 16;
        while (budget > 0 && column < total) {
            int chunk = column / 256, inChunk = column % 256;
            int cx = chunk % chunksX, cz = chunk / chunksX;
            if (cz >= chunksZ) { column = total; break; }
            int lx = cx * 16 + inChunk % 16, lz = cz * 16 + inChunk / 16;
            column++;
            if (lx >= width || lz >= depth) continue;
            int x = lx - HALF_X, z = lz - HALF_Z;
            int h = height(x, z);
            int top = v.getY() + h;
            long r = seed(x, z);
            boolean noMansLand = Math.abs(x) < 150;
            boolean crater = false;
            for (int[] c : CRATERS) if (Math.hypot(x - c[0], z - c[1]) < c[2]) crater = true;
            for (int y = v.getY() - 6; y <= top; y++) {
                BlockState st;
                if (y == top) st = crater ? (r % 3 == 0 ? gravel : coarse) : noMansLand && r % 7 == 0 ? coarse : !noMansLand && r % 11 == 0 ? podzol : h > 14 && r % 5 == 0 ? moss : grass;
                else if (y > top - 3) st = dirt;
                else if (y < v.getY() - 3) st = deep;
                else st = stone;
                w.setBlockState(new BlockPos(v.getX() + x, y, v.getZ() + z), st, Block.NOTIFY_LISTENERS);
                budget--;
            }
            // clear anything above (End islands poking through)
            for (int y = top + 1; y <= top + 3; y++) {
                BlockPos p = new BlockPos(v.getX() + x, y, v.getZ() + z);
                if (!w.getBlockState(p).isAir()) w.setBlockState(p, Blocks.AIR.getDefaultState(), Block.NOTIFY_LISTENERS);
            }
        }
        if (column < total) return 0.85f * column / total;
        if (structureOps == null) structureOps = structures();
        while (budget > 0 && structureAt < structureOps.size()) {
            long[] op = structureOps.get(structureAt++);
            w.setBlockState(BlockPos.fromLong(op[0]), Block.getStateFromRawId((int) op[1]), Block.NOTIFY_LISTENERS);
            budget--;
        }
        return structureAt >= structureOps.size() ? 1f : 0.85f + 0.15f * structureAt / Math.max(1, structureOps.size());
    }

    private static void op(List<long[]> ops, int x, int y, int z, BlockState s) {
        ops.add(new long[]{new BlockPos(v.getX() + x, v.getY() + y, v.getZ() + z).asLong(), Block.getRawIdFromState(s)});
    }

    private static void box(List<long[]> ops, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) op(ops, x, y, z, s);
    }

    /** Your camp, his fortress, cover, dead trees and lamps. */
    private static List<long[]> structures() {
        List<long[]> ops = new ArrayList<>();
        Random r = new Random(20261230L);
        BlockState log = Blocks.SPRUCE_LOG.getDefaultState(), air = Blocks.AIR.getDefaultState(), lantern = Blocks.LANTERN.getDefaultState(),
                soul = Blocks.SOUL_LANTERN.getDefaultState(), cob = Blocks.COBBLESTONE.getDefaultState(), mossy = Blocks.MOSSY_COBBLESTONE.getDefaultState(),
                cwall = Blocks.COBBLESTONE_WALL.getDefaultState(), bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(),
                cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.getDefaultState(), tiles = Blocks.DEEPSLATE_TILES.getDefaultState(),
                floor = Blocks.POLISHED_BLACKSTONE.getDefaultState(), gold = Blocks.GILDED_BLACKSTONE.getDefaultState(),
                fire = Blocks.CAMPFIRE.getDefaultState(), barrel = Blocks.BARREL.getDefaultState(), glow = Blocks.SHROOMLIGHT.getDefaultState();

        // ---- your camp (west): a palisade ring with a gate facing the enemy, campfires and supplies
        int cx = -215;
        int base = height(cx, 0);
        for (int x = cx - 18; x <= cx + 18; x++) for (int z = -18; z <= 18; z++) {
            double d = Math.hypot(x - cx, z);
            if (d <= 15) { // flatten the camp
                for (int y = base + 1; y <= base + 8; y++) op(ops, x, y, z, air);
                op(ops, x, base, z, Blocks.PACKED_MUD.getDefaultState());
            }
            if (d > 14 && d <= 15 && !(x > cx && Math.abs(z) <= 3)) for (int y = base + 1; y <= base + 4; y++) op(ops, x, y, z, log);
        }
        for (int[] c : new int[][]{{-5, -5}, {5, 5}, {-5, 5}, {5, -5}}) {
            op(ops, cx + c[0], base + 1, c[1], fire);
            op(ops, cx + c[0] + 1, base + 1, c[1], barrel);
        }
        for (int y = 1; y <= 5; y++) op(ops, cx - 8, base + y, 0, log);
        op(ops, cx - 8, base + 6, 0, glow);

        // ---- his fortress (east)
        int fx1 = 185, fx2 = 250, fz = 45, wallH = 14;
        int fb = height(215, 0);
        for (int x = fx1 - 4; x <= fx2 + 4; x++) for (int z = -fz - 4; z <= fz + 4; z++) {
            for (int y = fb + 1; y <= fb + 30; y++) op(ops, x, y, z, air);
            op(ops, x, fb, z, floor);
            for (int y = fb - 1; y >= fb - 6; y--) op(ops, x, y, z, tiles);
        }
        for (int x = fx1; x <= fx2; x++) for (int z = -fz; z <= fz; z++) {
            boolean edge = x - fx1 < 3 || fx2 - x < 3 || fz - Math.abs(z) < 3;
            if (!edge) continue;
            boolean gate = x - fx1 < 3 && Math.abs(z) <= 4;
            for (int y = 1; y <= wallH; y++) {
                if (gate && y <= 10) continue;
                op(ops, x, fb + y, z, r.nextInt(9) == 0 ? cracked : bricks);
            }
            if ((x + z) % 2 == 0) op(ops, x, fb + wallH + 1, z, bricks); // battlements
        }
        for (int[] c : new int[][]{{fx1, -fz}, {fx1, fz}, {fx2, -fz}, {fx2, fz}}) {
            for (int x = c[0] - 4; x <= c[0] + 4; x++) for (int z = c[1] - 4; z <= c[1] + 4; z++) {
                boolean shell = Math.abs(x - c[0]) == 4 || Math.abs(z - c[1]) == 4;
                for (int y = 1; y <= 24; y++) if (shell || y == 23) op(ops, x, fb + y, z, y > 20 ? tiles : bricks);
                if ((x + z) % 2 == 0 && shell) op(ops, x, fb + 25, z, tiles);
            }
            op(ops, c[0], fb + 24, c[1], soul);
        }
        // the keep and the throne
        for (int x = 225; x <= 245; x++) for (int z = -15; z <= 15; z++) {
            boolean shell = x == 225 || x == 245 || Math.abs(z) == 15;
            for (int y = 1; y <= 20; y++) if (shell && !(x == 225 && Math.abs(z) <= 2 && y <= 6)) op(ops, x, fb + y, z, bricks);
            op(ops, x, fb + 21, z, tiles);
        }
        box(ops, 222, fb + 21, -3, 226, fb + 21, 3, gold);
        op(ops, 223, fb + 22, 0, Blocks.POLISHED_BLACKSTONE_STAIRS.getDefaultState());
        for (int z = -14; z <= 14; z += 7) op(ops, 226, fb + 22, z, soul);
        for (int x = fx1 + 6; x < 222; x += 8) for (int z = -fz + 6; z <= fz - 6; z += 12) op(ops, x, fb + 1, z, Blocks.SOUL_CAMPFIRE.getDefaultState());

        // ---- cover in no man's land: broken walls
        for (int k = 0; k < 34; k++) {
            int x = -150 + r.nextInt(300), z = -55 + r.nextInt(110), len = 4 + r.nextInt(7);
            boolean alongZ = r.nextBoolean();
            for (int i = 0; i < len; i++) {
                int wx = alongZ ? x : x + i, wz = alongZ ? z + i : z;
                int hh = height(wx, wz), tall = 1 + r.nextInt(3);
                if (r.nextInt(5) == 0) continue; // a gap
                for (int y = 1; y <= tall; y++) op(ops, wx, hh + y, wz, r.nextInt(3) == 0 ? mossy : cob);
                if (r.nextInt(4) == 0) op(ops, wx, hh + tall + 1, wz, cwall);
            }
        }
        // dead trees
        for (int k = 0; k < 40; k++) {
            int x = -200 + r.nextInt(380), z = -65 + r.nextInt(130), hh = height(x, z), tall = 4 + r.nextInt(4);
            for (int y = 1; y <= tall; y++) op(ops, x, hh + y, z, Blocks.DARK_OAK_LOG.getDefaultState());
            int bx = r.nextBoolean() ? 1 : -1;
            op(ops, x + bx, hh + tall - 1, z, Blocks.DARK_OAK_LOG.getDefaultState());
            op(ops, x, hh + tall, z + bx, Blocks.DARK_OAK_LOG.getDefaultState());
        }
        // lamps across the field so the fight is never pitch dark
        for (int x = -200; x <= 180; x += 24) for (int z = -60; z <= 60; z += 24) {
            int hh = height(x, z);
            for (int y = 1; y <= 3; y++) op(ops, x, hh + y, z, cwall);
            op(ops, x, hh + 4, z, lantern);
        }
        return ops;
    }

    // =================================================================== the fight

    /** @return true when the war is over (won). */
    public static boolean tick(MinecraftServer server, StoryState s, ServerPlayerEntity hero) {
        ServerWorld w = forge(server);
        t++;
        if (hero != null && bar != null && !bar.getPlayers().contains(hero)) bar.addPlayer(hero);
        switch (phase) {
            case 1 -> {
                float done = buildStep(w);
                bar.setPercent(done);
                if (t % 20 == 0 && hero != null) hero.sendMessage(Text.literal("The Forge is building the battlefield: " + (int) (done * 100) + "%").formatted(Formatting.GOLD), true);
                if (done >= 1f) {
                    s.flags.add("_war_valley_built");
                    s.markDirty();
                    phase = 2;
                    t = 0;
                }
            }
            case 2 -> intro(server, w, s, hero);
            case 3 -> armyPhase(server, w, s, hero);
            case 4 -> {
                return smithPhase(server, w, s, hero);
            }
            default -> {
            }
        }
        return false;
    }

    private static BlockPos camp(ServerWorld w) {
        return new BlockPos(v.getX() - 215, v.getY() + height(-215, 0) + 1, v.getZ());
    }

    private static void intro(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero) {
        if (hero == null) return;
        if (t == 1) {
            BlockPos c = camp(w);
            ForgeSmith.teleport(hero, w, Vec3d.ofBottomCenter(c));
            com.google.gson.JsonObject step = com.google.gson.JsonParser.parseString(
                    "{\"place\":\"war_valley\",\"dim\":\"forge\",\"shots\":["
                            + "{\"from\":[-250,45,-80],\"to\":[-40,55,-95],\"look\":[0,5,0],\"ticks\":170,\"text\":\"The Last War.\"},"
                            + "{\"from\":[120,32,-60],\"to\":[170,26,-30],\"look\":[215,14,0],\"ticks\":150,\"text\":\"His fortress. His army. Every enemy this server ever had.\"},"
                            + "{\"from\":[-190,14,10],\"to\":[-205,6,4],\"look\":[-150,4,0],\"ticks\":110,\"text\":\"And you. Alone.\"}]}").getAsJsonObject();
            Cinema.start(server, w, s, hero, step);
            say(server, Characters.name("smith"), "You want the hammer? Then win a war for it. Everyone you ever beat, all at once.", Formatting.DARK_RED);
        }
        if (Cinema.playing()) return;
        if (t < 30) return;
        // your arsenal: the Forge arms its challenger (once)
        if (!s.flags.contains("_war_armed")) for (ItemStack st : new ItemStack[]{new ItemStack(ModItems.ARROW_SHOT, 1), new ItemStack(ModItems.ARROW_SHOT, 1), new ItemStack(ModItems.ARROW_SHOT, 1),
                new ItemStack(ModItems.ARROW_SHOT, 1), new ItemStack(ModItems.ARROW_SHOT, 1), new ItemStack(ModItems.ARROW_SHOT, 1),
                new ItemStack(ModItems.THUNDER_SHOT, 1), new ItemStack(ModItems.THUNDER_SHOT, 1), new ItemStack(ModItems.THUNDER_SHOT, 1),
                new ItemStack(ModItems.THUNDER_SHOT, 1), new ItemStack(ModItems.THUNDER_SHOT, 1), new ItemStack(ModItems.THUNDER_SHOT, 1),
                new ItemStack(ModItems.TNT_CART_STACK_SHOT, 1), new ItemStack(ModItems.TNT_CART_STACK_SHOT, 1), new ItemStack(ModItems.TNT_CART_STACK_SHOT, 1),
                new ItemStack(ModItems.TNT_CART_STACK_SHOT, 1), new ItemStack(ModItems.TNT_CART_NUKE_SHOT, 1), new ItemStack(ModItems.TNT_CART_NUKE_SHOT, 1)})
            hero.getInventory().offerOrDrop(st);
        s.flags.add("_war_armed");
        title(hero, "THE LAST WAR", "Break his army. Then him.");
        say(server, null, "The Forge arms you: 6 Arrow Shots, 6 Thunder Shots, 4 TNT Cart Stacks and 2 Nukes. Use them.", Formatting.GOLD);
        w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 4f, 0.7f);
        com.fracturesmp.entity.Tactics.warMode = true;
        bar.setName(Text.literal("The Smith's Army"));
        bar.setColor(BossBar.Color.RED);
        bar.setPercent(1f);
        phase = 3;
        t = 0;
    }

    private static final String[] CHARS = {"seam_warden", "chorister", "ashborn", "ledger_guard", "tide_sailor"};
    private static final String[] KITS = {"mace", "mace", "mace", "sword_shield", "sword_shield", "sword", "crossbow", "crossbow", "potion", "tnt"};

    private static void spawnSquad(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, int n, boolean maceOnly) {
        Random r = new Random(w.getTime() * 31 + spawned);
        boolean flank = r.nextInt(4) == 0;
        double hx = hero.getX() - v.getX(), hz = hero.getZ() - v.getZ();
        double sx, sz;
        if (flank) {
            sx = MathHelper.clamp(hx + 20 + r.nextInt(50), -230, 200);
            sz = r.nextBoolean() ? 62 + r.nextInt(8) : -(62 + r.nextInt(8));
        } else {
            sx = MathHelper.clamp(hx + 55 + r.nextInt(35), -200, 182);
            sz = MathHelper.clamp(hz - 35 + r.nextInt(70), -65, 65);
        }
        for (int i = 0; i < n && spawned < ARMY + 400; i++) {
            String who = CHARS[r.nextInt(CHARS.length)];
            String kit = maceOnly ? "mace" : KITS[r.nextInt(KITS.length)];
            int roll = r.nextInt(100);
            String tier = roll < 15 ? "champion" : roll < 70 ? "elite" : "grunt";
            double ox = sx + r.nextInt(9) - 4, oz = sz + r.nextInt(9) - 4;
            FighterEntity f = StoryDirector.spawnFighter(w, s, hero, who, tier, kit, true, false,
                    new Vec3d(v.getX() + ox + 0.5, 0, v.getZ() + oz + 0.5), v.getY() + height((int) ox, (int) oz) + 1);
            f.addCommandTag(TAG);
            f.setPersistent();
            f.setTarget(hero);
            army.add(f.getUuid());
            spawned++;
        }
    }

    private static int alive(ServerWorld w, ServerPlayerEntity hero) {
        int n = 0;
        for (UUID id : new ArrayList<>(army)) {
            var e = w.getEntity(id);
            if (e instanceof FighterEntity f && f.isAlive() && !f.surrendered) {
                missing.remove(id);
                n++;
                // stragglers stuck far away come back to the fight
                if (hero != null && t % 100 == 0 && f.squaredDistanceTo(hero) > 110 * 110) {
                    double a = w.random.nextDouble() * Math.PI * 2;
                    Vec3d p = StoryDirector.placeOn(w, new Vec3d(hero.getX() + Math.cos(a) * 40, 0, hero.getZ() + Math.sin(a) * 40), (int) hero.getY());
                    f.requestTeleport(p.x, p.y, p.z);
                }
                continue;
            }
            if (e == null && missing.merge(id, 1, Integer::sum) < 200) { n++; continue; } // unloaded for a moment
            army.remove(id);
            missing.remove(id);
            killed++;
            if (e instanceof FighterEntity f && f.surrendered) f.discard();
        }
        return n;
    }

    /** The Forge drags you back if you die or wander off. */
    private static boolean keepHeroHere(MinecraftServer server, ServerWorld w, ServerPlayerEntity hero) {
        if (hero == null || !hero.isAlive()) return false;
        if (heroWorld(hero) != w || Math.abs(hero.getX() - v.getX()) > HALF_X + 60 || Math.abs(hero.getZ() - v.getZ()) > HALF_Z + 60 || hero.getY() < v.getY() - 30) {
            if (++lostTicks > 40) {
                lostTicks = 0;
                ForgeSmith.teleport(hero, w, Vec3d.ofBottomCenter(camp(w)));
                hero.sendMessage(Text.literal("The Forge drags you back to the war.").formatted(Formatting.DARK_RED), false);
            }
            return false;
        }
        lostTicks = 0;
        return true;
    }

    private static void armyPhase(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero) {
        if (!keepHeroHere(server, w, hero)) return;
        int alive = alive(w, hero);
        if (t % 40 == 0 && spawned < ARMY && alive < CAP) {
            int n = Math.min(Math.min(ARMY - spawned, CAP - alive), 8 + w.random.nextInt(5));
            spawnSquad(server, w, s, hero, n, false);
            if (w.random.nextInt(3) == 0) w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 3f, 0.8f + w.random.nextFloat() * 0.4f);
        }
        int left = ARMY - killed;
        bar.setPercent(MathHelper.clamp(left / (float) ARMY, 0f, 1f));
        bar.setName(Text.literal("The Smith's Army: " + Math.max(0, left) + " left"));
        if (t % 600 == 0 && t > 0) {
            String[] taunts = {"Every one of them remembers you.", "You can't win a war alone.", "Keep swinging. They keep coming.", "This is what a server is: everyone against you."};
            say(server, Characters.name("smith"), taunts[(t / 600) % taunts.length], Formatting.DARK_RED);
        }
        if (spawned >= ARMY && alive == 0) {
            phase = 4;
            t = 0;
            descend(server, w, s, hero);
        }
    }

    private static void descend(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero) {
        title(hero, "THE ARMY BREAKS", "The Smith comes down himself.");
        say(server, Characters.name("smith"), "...Fine. I'll do it myself. Like the first day.", Formatting.DARK_RED);
        BlockPos gate = new BlockPos(v.getX() + 175, v.getY() + height(175, 0) + 1, v.getZ());
        LightningEntity bolt = net.minecraft.entity.EntityType.LIGHTNING_BOLT.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.refreshPositionAfterTeleport(Vec3d.ofBottomCenter(gate));
            bolt.setCosmetic(true);
            w.spawnEntity(bolt);
        }
        FighterEntity g = StoryDirector.spawnFighter(w, s, hero, "smith", "champion", "mace", true, true,
                new Vec3d(gate.getX() + 0.5, 0, gate.getZ() + 0.5), gate.getY());
        g.addCommandTag(TAG);
        g.setPersistent();
        g.totemStock = 0;
        g.damageTaken = 0.45F;   // takes less than half of every hit
        g.hitCap = 10F;          // and no single hit (or nuke) does more than 5 hearts
        g.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 20 * 3600, 0, false, false));
        g.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 3600, 0, false, false));
        EntityAttributeInstance scale = g.getAttributeInstance(SCALE);
        if (scale != null) scale.setBaseValue(1.8);
        g.setTarget(hero);
        boss = g.getUuid();
        bar.setName(Text.literal(Characters.name("smith")));
        bar.setColor(BossBar.Color.PURPLE);
        bar.setPercent(1f);
        bossTimer = 0;
        w.playSound(null, gate, SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, 6f, 0.6f);
    }

    private static boolean smithPhase(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero) {
        if (!keepHeroHere(server, w, hero)) return false;
        alive(w, hero);
        var e = boss == null ? null : w.getEntity(boss);
        if (!(e instanceof FighterEntity g) || !g.isAlive() || g.surrendered) {
            // he's down (he yields at the very end, so the story can go on)
            title(hero, "VICTORY", "The Smith kneels.");
            say(server, Characters.name("smith"), "...Enough. Enough. Nobody has ever won.", Formatting.DARK_RED);
            return finish(server, s, hero);
        }
        bar.setPercent(MathHelper.clamp(g.getHealth() / g.getMaxHealth(), 0f, 1f));
        if (g.squaredDistanceTo(hero) > 90 * 90 && t % 100 == 0) {
            Vec3d p = StoryDirector.placeOn(w, new Vec3d(hero.getX() + 12, 0, hero.getZ()), (int) hero.getY());
            g.requestTeleport(p.x, p.y, p.z);
        }
        // his honour guard keeps dropping in: mace divers
        if (++bossTimer >= 900) {
            bossTimer = 0;
            spawnSquad(server, w, s, hero, 5, true);
            say(server, Characters.name("smith"), "Guards!", Formatting.DARK_RED);
        }
        if (t % 10 == 0) w.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, g.getX(), g.getY() + 2.5, g.getZ(), 4, 0.6, 1.0, 0.6, 0.01);
        return false;
    }

    /** For tests: plans the fortresses and cover without placing anything, returns how many blocks it would place. */
    public static int dryRun() {
        v = new BlockPos(0, 120, 0);
        int h = 0;
        for (int x = -HALF_X; x <= HALF_X; x += 13) for (int z = -HALF_Z; z <= HALF_Z; z += 7) h = Math.max(h, height(x, z));
        return structures().size() + h * 0;
    }

    /** For tests and the autopilot. */
    public static void skip(StoryState s) {
        phase = 0;
        com.fracturesmp.entity.Tactics.warMode = false;
        s.flags.add("_godfight_done");
        s.markDirty();
    }

    private static final net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> SCALE =
            net.minecraft.entity.attribute.EntityAttributes.SCALE;
}
