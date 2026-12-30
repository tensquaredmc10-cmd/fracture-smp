package com.fracturesmp.test;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.story.Conditions;
import com.fracturesmp.story.StoryData;
import com.fracturesmp.story.StoryState;
import com.fracturesmp.story.Structures;
import com.fracturesmp.story.StoryDirector;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.world.GameMode;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

/** In-game smoke tests, run on a real server in CI with -Dfabric-api.gametest. */
public class FractureGameTests {

    @GameTest
    public void playerRanks(TestContext ctx) {
        StoryState s = new StoryState();
        java.util.UUID id = java.util.UUID.randomUUID();
        ctx.assertTrue(com.fracturesmp.story.Ranks.rankOf(s, id) == 0, "new player should be Unranked");
        s.arc = 1;
        s.rankPoints.put(id, 5000);
        ctx.assertTrue(com.fracturesmp.story.Ranks.rankOf(s, id) == 2, "arc 1 caps at HT5");
        s.arc = 12;
        ctx.assertTrue(com.fracturesmp.story.Ranks.rankOf(s, id) == 10, "arc 12 with 5000 points is HT1");
        s.rankPoints.put(id, 160);
        ctx.assertTrue(com.fracturesmp.story.Ranks.rankOf(s, id) == 3, "160 points is LT4");
        ctx.complete();
    }

    @GameTest
    public void storyDataLoads(TestContext ctx) {
        ctx.assertTrue(StoryData.arcCount() == 20, "expected 20 arcs, got " + StoryData.arcCount());
        for (int i = 1; i <= 13; i++) ctx.assertTrue(StoryData.steps(i).size() > 5, "arc " + i + " has too few steps");
        ctx.assertTrue(StoryData.ending("liberator") != null && StoryData.ending("architect") != null, "endings missing");
        StoryState s = new StoryState();
        s.flags.add("lawman");
        s.addTrust("ivy", -30);
        ctx.assertTrue(Conditions.test(s, "flag:lawman && trust:ivy<-20"), "condition and");
        ctx.assertTrue(Conditions.test(s, "flag:nope || alive:ivy"), "condition or");
        ctx.assertTrue(!Conditions.test(s, "dead:ivy"), "condition dead");
        ctx.complete();
    }

    /** Fighters' armour loses durability when they take hits, like a player's. */
    @GameTest(maxTicks = 40)
    public void botArmorWears(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        StoryState state = StoryState.get(w.getServer());
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(1, 1, 1));
        f.setup("raider", "elite", "sword", true, false, 3, 3, null, state);
        f.totemStock = 0;
        var hitter = ctx.spawnEntity(net.minecraft.entity.EntityType.ZOMBIE, new BlockPos(3, 1, 1));
        int before = f.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).getDamage();
        f.damage(w, w.getDamageSources().mobAttack(hitter), 8.0F);
        int after = f.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).getDamage();
        ctx.assertTrue(after > before, "chestplate durability did not drop (" + before + " -> " + after + ")");
        f.discard(); hitter.discard();
        ctx.complete();
    }

    /** Only major named characters get a mace; generic fighters never do. */
    @GameTest(maxTicks = 20)
    public void maceIsRare(TestContext ctx) {
        StoryState state = StoryState.get(ctx.getWorld().getServer());
        FighterEntity bandit = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(1, 1, 1));
        bandit.setup("raider", "champion", "mace", false, false, 3, 3, null, state);
        FighterEntity boss = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(3, 1, 1));
        boss.setup("draxis", "champion", "mace", false, false, 3, 3, null, state);
        ctx.assertTrue(!bandit.canMace, "a generic raider must not carry a mace");
        ctx.assertTrue(boss.canMace, "a major character keeps the mace");
        bandit.discard(); boss.discard();
        ctx.complete();
    }

    /** Killed enemies drop loot; a named champion always leaves its weapon. */
    @GameTest(maxTicks = 100)
    public void botLoot(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        f.setup("talon", "champion", "sword", true, false, 3, 6, null, StoryState.get(w.getServer()));
        net.minecraft.item.Item weapon = f.getMainHandStack().getItem();
        f.kill(w);
        ctx.waitAndRun(3, () -> {
            var drops = w.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, f.getBoundingBox().expand(4), e -> true);
            ctx.assertTrue(drops.stream().anyMatch(e -> e.getStack().isOf(weapon)), "the champion did not drop its weapon (" + drops.size() + " items dropped)");
            ctx.complete();
        });
    }

    /** Six fighters on one target don't all swarm it: a few fight up close, the rest hold a ring and wait their turn. */
    @GameTest(maxTicks = 260, environment = "fracture:bots")
    public void squadTakesTurns(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) {
            ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 4; y++) ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
        }
        StoryState state = StoryState.get(w.getServer());
        FighterEntity target = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        target.setup("talon", "grunt", "sword", false, false, 0, 1, null, state);
        target.setAiDisabled(true);
        target.setInvulnerable(true);
        // keep it at full health, so the squad doesn't (rightly) gang up on a weak target
        target.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE, 20 * 60, 4));
        target.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.REGENERATION, 20 * 60, 4));
        java.util.List<FighterEntity> squad = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(i % 2 == 0 ? -8 : 8, 1, -6 + i * 2));
            f.setup("talon", "elite", "sword", true, false, 2, 4, null, state);
            f.setTarget(target);
            squad.add(f);
        }
        int[] worst = {0};
        ctx.waitAndRun(120, () -> {
            for (FighterEntity f : squad) f.setTarget(target);
        });
        for (int k = 0; k < 6; k++) {
            ctx.waitAndRun(140 + k * 15, () -> {
                int close = 0;
                if (target.getHealth() <= 7F) return; // weak target: more may commit, by design
                for (FighterEntity f : squad) if (f.isAlive() && f.squaredDistanceTo(target) < 3.5 * 3.5) close++;
                worst[0] = Math.max(worst[0], close);
            });
        }
        ctx.waitAndRun(240, () -> {
            ctx.assertTrue(worst[0] <= 4, "too many fighters swarmed the target at once: " + worst[0]);
            ctx.complete();
        });
    }

    /** A fighter you dive at with a mace slaps a block over its head. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void botRoofsMace(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 14; y++) ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
        }
        StoryState state = StoryState.get(w.getServer());
        FighterEntity bot = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        bot.setup("talon", "champion", "sword", true, false, 3, 6, null, state);
        bot.blocks = 32;
        FighterEntity diver = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 9, 0));
        diver.setup("draxis", "grunt", "sword", false, false, 0, 1, null, state);
        diver.setAiDisabled(true);
        diver.setInvulnerable(true);
        diver.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.MACE));
        bot.setTarget(diver);
        BlockPos head = ctx.getAbsolutePos(new BlockPos(0, 3, 0));
        ctx.waitAndRun(30, () -> {
            boolean roof = false;
            for (int y = 2; y <= 4; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                if (w.getBlockState(ctx.getAbsolutePos(new BlockPos(x, y, z))).isOf(Blocks.COBBLESTONE)) roof = true;
            ctx.assertTrue(roof, "no roof over the fighter's head when a mace came down (blocks left " + bot.blocks + ")");
            ctx.complete();
        });
    }

    /** A fighter that can't walk to you bridges the gap. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void botBridgesGap(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -8; x <= 8; x++) for (int z = -2; z <= 2; z++) {
            for (int y = 0; y <= 8; y++) ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
            if (Math.abs(x) >= 3) ctx.setBlockState(new BlockPos(x, 5, z), Blocks.STONE); // two ledges, a 5-wide gap, a long drop
        }
        StoryState state = StoryState.get(w.getServer());
        FighterEntity bot = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(-5, 6, 0));
        bot.setup("talon", "champion", "sword", true, false, 3, 6, null, state);
        bot.blocks = 32;
        bot.pearls = 0;
        bot.canPearl = false;
        FighterEntity target = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(5, 6, 0));
        target.setup("draxis", "grunt", "sword", false, false, 0, 1, null, state);
        target.setAiDisabled(true);
        target.setInvulnerable(true);
        bot.setTarget(target);
        ctx.waitAndRun(160, () -> {
            int bridged = 0;
            for (int x = -2; x <= 2; x++) for (int z = -1; z <= 1; z++)
                if (w.getBlockState(ctx.getAbsolutePos(new BlockPos(x, 5, z))).isOf(Blocks.COBBLESTONE)) bridged++;
            ctx.assertTrue(bridged >= 2, "the fighter did not bridge the gap (" + bridged + " blocks placed, " + bot.blocks + " left) at " + ctx.getRelativePos(bot.getBlockPos()) + " alive=" + bot.isAlive() + " " + bot.spearDebug());
            ctx.complete();
        });
    }

    /** A railgun slug kills a full-health fighter in netherite Protection IV that has gapple absorption. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void railgunSlugKills(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        StoryState state = StoryState.get(w.getServer());
        FighterEntity victim = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        victim.setup("talon", "champion", "sword", true, false, 6, 10, null, state);
        victim.setAiDisabled(true);
        victim.totemStock = 0;
        victim.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, net.minecraft.item.ItemStack.EMPTY);
        victim.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.ABSORPTION, 2400, 0));
        FighterEntity shooter = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(2, 1, 0));
        shooter.setup("draxis", "grunt", "sword", false, false, 0, 1, null, state);
        shooter.setAiDisabled(true);
        ctx.waitAndRun(5, () -> {
            float before = victim.getHealth() + victim.getAbsorptionAmount();
            victim.damage(w, w.getDamageSources().sonicBoom(shooter), com.fracturesmp.item.RailgunItem.SLUG_DAMAGE);
            ctx.assertTrue(!victim.isAlive() || victim.getHealth() <= 0F,
                    "the slug left a full-health, armoured fighter alive: " + before + " -> " + (victim.getHealth() + victim.getAbsorptionAmount()));
            ctx.complete();
        });
    }

    /** Rook sells the four orbital strike rods after the Mandate, not before. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void rookSellsStrikes(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        java.util.function.Function<Integer, Integer> count = arc -> (int) com.fracturesmp.shop.Shops.offersFor(w, arc, com.fracturesmp.shop.Shops.ARMS).stream()
                .filter(o -> o.getSellItem().getItem() instanceof com.fracturesmp.item.strike.StrikeRodItem).count();
        ctx.assertTrue(count.apply(11) == 0, "strike rods on sale before Arc 12");
        ctx.assertTrue(count.apply(12) == 4, "Rook should sell all 4 strike rods from Arc 12, sells " + count.apply(12));
        var post = com.fracturesmp.shop.Shops.offersFor(w, 15, com.fracturesmp.shop.Shops.POST);
        ctx.assertTrue(post.stream().anyMatch(o -> o.getSellItem().getItem() instanceof com.fracturesmp.item.strike.StrikeRodItem)
                && post.stream().anyMatch(o -> o.getSellItem().isOf(net.minecraft.item.Items.ENCHANTED_BOOK)), "Sable's trading post should have both Marlo's and Rook's goods");
        ctx.complete();
    }

    /** Every story step is a known type, every character it names exists, and every jump goes to a real label. */
    @GameTest
    public void storyScriptsValid(TestContext ctx) {
        java.util.Set<String> types = java.util.Set.of("title", "chat", "wait", "cutscene", "godfight", "label", "build", "secret", "npc", "do",
                "goto", "if", "ending", "dialogue", "ending_select", "revive", "fight", "battle", "collect", "reach", "rescue", "destroy", "clues",
                "gear", "await_build", "stealth", "escort", "puzzle", "defend", "chase", "war");
        java.util.Set<String> voices = java.util.Set.of("narrator", "you", "unknown", "system", "voice", "server", "");
        StringBuilder bad = new StringBuilder();
        for (int arc = 1; arc <= StoryData.arcCount(); arc++) {
            com.google.gson.JsonArray steps = StoryData.steps(arc);
            for (int i = 0; i < steps.size(); i++) {
                com.google.gson.JsonObject st = steps.get(i).getAsJsonObject();
                String type = st.has("type") ? st.get("type").getAsString() : "do";
                if (!types.contains(type)) bad.append(" arc").append(arc).append("#").append(i).append(" type ").append(type);
                checkNames(st, arc, i, voices, bad);
                for (String key : new String[]{"pass_goto", "fail_goto"}) jumps(st, key, arc, i, bad);
                if (st.has("choices")) for (var c : st.getAsJsonArray("choices")) for (String key : new String[]{"goto", "pass_goto", "fail_goto"}) jumps(c.getAsJsonObject(), key, arc, i, bad);
            }
        }
        ctx.assertTrue(bad.length() == 0, "story script problems:" + bad);
        ctx.complete();
    }

    private static void jumps(com.google.gson.JsonObject o, String key, int arc, int i, StringBuilder bad) {
        if (o.has(key) && StoryData.label(arc, o.get(key).getAsString()) >= Integer.MAX_VALUE / 2)
            bad.append(" arc").append(arc).append("#").append(i).append(" missing label ").append(o.get(key).getAsString());
    }

    private static void checkNames(com.google.gson.JsonElement e, int arc, int i, java.util.Set<String> voices, StringBuilder bad) {
        if (e.isJsonArray()) for (var x : e.getAsJsonArray()) checkNames(x, arc, i, voices, bad);
        if (!e.isJsonObject()) return;
        for (var en : e.getAsJsonObject().entrySet()) {
            if ((en.getKey().equals("char") || en.getKey().equals("speaker")) && en.getValue().isJsonPrimitive()) {
                String who = en.getValue().getAsString();
                if (!voices.contains(who) && StoryData.character(who) == null) bad.append(" arc").append(arc).append("#").append(i).append(" unknown character ").append(who);
            } else checkNames(en.getValue(), arc, i, voices, bad);
        }
    }

    /** A lever puzzle opens when the levers go in the clue's order, and resets on a wrong lever. */
    @GameTest(maxTicks = 200, environment = "fracture:missions")
    public void leverPuzzleWorks(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 4; y++) ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
        }
        StoryState s = new StoryState();
        BlockPos c = ctx.getAbsolutePos(new BlockPos(0, 1, 0));
        s.places.put("ptest", c);
        FakePlayer hero = FakePlayer.get(w);
        com.google.gson.JsonObject step = com.google.gson.JsonParser.parseString(
                "{\"type\":\"puzzle\",\"id\":\"ptest\",\"place\":\"ptest\",\"symbols\":[\"A\",\"B\",\"C\"],\"order\":[\"C\",\"A\",\"B\"],\"mistakes\":3}").getAsJsonObject();
        com.fracturesmp.story.Missions.enter(w.getServer(), w, s, hero, step, "puzzle");
        BlockPos[] lever = new BlockPos[3];
        for (int i = 0; i < 3; i++) lever[i] = c.add(i * 2 - 2, 1, -1).south();
        java.util.function.IntConsumer pull = i -> {
            var st = w.getBlockState(lever[i]);
            ctx.assertTrue(st.isOf(Blocks.LEVER), "no lever at " + lever[i]);
            w.setBlockState(lever[i], st.with(net.minecraft.block.LeverBlock.POWERED, true));
        };
        Integer r;
        pull.accept(0); // wrong first lever: resets
        r = com.fracturesmp.story.Missions.update(w.getServer(), w, s, hero, step, "puzzle");
        ctx.assertTrue(r == null && !w.getBlockState(lever[0]).get(net.minecraft.block.LeverBlock.POWERED), "a wrong lever didn't reset the puzzle");
        for (int i : new int[]{2, 0, 1}) {
            pull.accept(i);
            r = com.fracturesmp.story.Missions.update(w.getServer(), w, s, hero, step, "puzzle");
        }
        ctx.assertTrue(r != null && s.flags.contains("ptest_ok"), "the puzzle didn't open with the right order");
        ctx.complete();
    }

    /** The finale boss takes a fraction of each hit and never more than the cap; the war's battlefield plans cleanly. */
    @GameTest(maxTicks = 200, environment = "fracture:missions")
    public void bossToughness(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        StoryState state = StoryState.get(w.getServer());
        FighterEntity victim = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        victim.setup("talon", "champion", "sword", true, false, 6, 20, null, state);
        victim.setAiDisabled(true);
        victim.damageTaken = 0.45F;
        victim.hitCap = 10F;
        int ops = com.fracturesmp.story.WarFight.dryRun();
        ctx.waitAndRun(5, () -> {
            float before = victim.getHealth();
            victim.damage(w, w.getDamageSources().generic(), 100F);
            float lost = before - victim.getHealth();
            ctx.assertTrue(victim.isAlive() && lost <= 10.01F, "the boss took " + lost + " from one huge hit");
            ctx.assertTrue(ops > 20000, "the war fortresses planned only " + ops + " blocks");
            ctx.complete();
        });
    }

    /** A hurt fighter eats a golden apple like a player: Absorption + Regeneration, one fewer gap. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void botEatsGapple(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        // keep this test's chunks ticking (entities freeze in chunks that are only border-loaded)
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 4; y++) ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
        }
        StoryState state = StoryState.get(w.getServer());
        FighterEntity eater = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(-3, 1, 0));
        FighterEntity foe = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(3, 1, 0));
        eater.setup("draxis", "elite", "sword", true, false, 2, 4, null, state);
        foe.setup("talon", "grunt", "sword", false, false, 0, 1, null, state);
        foe.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 400, 6));
        int before = eater.gapples;
        ctx.assertTrue(before >= 128, "an important fighter should carry 2+ stacks of gaps, had " + before);
        eater.setHealth(6F);
        String[] first = {""};
        ctx.runAtTick(10, () -> first[0] = eater.spearDebug() + " hp=" + eater.getHealth());
        ctx.waitAndRun(80, () -> {
            ctx.assertTrue(eater.gapples < before, "the hurt fighter did not eat a gapple (" + before + " -> " + eater.gapples + ") alive=" + eater.isAlive() + " hp=" + eater.getHealth() + " " + eater.spearDebug() + " first=" + first[0]);
            ctx.assertTrue(eater.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.ABSORPTION), "no Absorption after eating");
            ctx.complete();
        });
    }

    /** A shield fighter keeps the shield up while healthy, swaps a totem into the off hand when low, and back again. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void botSwapsOffhand(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        StoryState state = StoryState.get(w.getServer());
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        f.setup("draxis", "champion", "sword_shield", true, false, 3, 6, null, state);
        ctx.assertTrue(f.totemStock >= 1, "a plot champion should carry a totem");
        ctx.waitAndRun(25, () -> {
            ctx.assertTrue(f.getOffHandStack().isOf(net.minecraft.item.Items.SHIELD), "healthy: shield expected, had " + f.getOffHandStack());
            f.setHealth(5F);
            ctx.waitAndRun(25, () -> {
                ctx.assertTrue(f.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING), "low: totem expected, had " + f.getOffHandStack());
                f.setHealth(20F);
                ctx.waitAndRun(25, () -> {
                    ctx.assertTrue(f.getOffHandStack().isOf(net.minecraft.item.Items.SHIELD), "healed: shield expected again, had " + f.getOffHandStack());
                    f.discard();
                    ctx.complete();
                });
            });
        });
    }

    /** The HT1 fighter carries the tools for their own techniques (shield, axe, pearls). */
    @GameTest(maxTicks = 20)
    public void ht1Kit(TestContext ctx) {
        StoryState state = StoryState.get(ctx.getWorld().getServer());
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(1, 1, 1));
        f.setup("riven", "champion", "sword", true, false, 6, 12, null, state);
        ctx.assertTrue(f.rank == 10, "Riven should be HT1 at the end, was " + f.rank);
        ctx.assertTrue(f.prefersShield && f.axeBreaker && f.pearls >= 4, "HT1 should carry shield, axe and pearls");
        f.discard();
        ctx.complete();
    }

    /** Bots pick up loot like a player: better armour goes on, golden apples and pearls go into their supplies. */
    @GameTest(maxTicks = 200, environment = "fracture:bots")
    public void botLootsGear(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        StoryState state = StoryState.get(w.getServer());
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        f.setup("raider", "grunt", "sword", true, false, 1, 1, null, state);
        int gaps = f.gapples, pearls = f.pearls;
        BlockPos a = f.getBlockPos(); // right at its feet: tests the pickup and re-gear logic, not path-finding
        w.spawnEntity(new net.minecraft.entity.ItemEntity(w, a.getX() + 0.5, a.getY(), a.getZ() + 0.5, new net.minecraft.item.ItemStack(net.minecraft.item.Items.DIAMOND_CHESTPLATE)));
        w.spawnEntity(new net.minecraft.entity.ItemEntity(w, a.getX() + 0.5, a.getY(), a.getZ() + 0.5, new net.minecraft.item.ItemStack(net.minecraft.item.Items.GOLDEN_APPLE, 5)));
        w.spawnEntity(new net.minecraft.entity.ItemEntity(w, a.getX() + 0.5, a.getY(), a.getZ() + 0.5, new net.minecraft.item.ItemStack(net.minecraft.item.Items.ENDER_PEARL, 3)));
        ctx.waitAndRun(15, () -> com.fracturesmp.entity.BotLife.everyTick(f, w));
        ctx.waitAndRun(20, () -> {
            ctx.assertTrue(f.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).isOf(net.minecraft.item.Items.DIAMOND_CHESTPLATE), "should wear the diamond chestplate, wears " + f.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST)
                    + " | gaps " + gaps + "->" + f.gapples + " pearls " + pearls + "->" + f.pearls + " items left " + w.getEntitiesByClass(net.minecraft.entity.ItemEntity.class, f.getBoundingBox().expand(10), e -> true).size()
                    + " bot at " + f.getBlockPos() + " item spot " + a + " alive " + f.isAlive() + " age " + f.age);
            ctx.assertTrue(f.gapples == gaps + 5 && f.pearls == pearls + 3, "gaps " + gaps + "->" + f.gapples + ", pearls " + pearls + "->" + f.pearls);
            f.discard();
            ctx.complete();
        });
    }

    /** Potting up and temporary blocks: a self-splash gives the effect, and placed cobwebs are cleaned up again. */
    @GameTest(maxTicks = 40)
    public void botPotsAndCleansUp(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        StoryState state = StoryState.get(w.getServer());
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(1, 1, 1));
        f.setup("raider", "elite", "sword", true, false, 3, 6, null, state);
        f.rank = 5;
        f.speedPots = 1;
        com.fracturesmp.entity.BotLife.resetCooldowns(f);
        ctx.assertTrue(com.fracturesmp.entity.BotLife.tryPot(f, w, null, 10), "should pot up");
        ctx.assertTrue(f.hasStatusEffect(net.minecraft.entity.effect.StatusEffects.SPEED), "speed after potting");
        BlockPos web = ctx.getAbsolutePos(new BlockPos(3, 1, 3));
        com.fracturesmp.entity.BotLife.placeTemp(f, w, web, Blocks.COBWEB, 5);
        ctx.assertTrue(w.getBlockState(web).isOf(Blocks.COBWEB), "web placed");
        f.discard();
        ctx.assertTrue(w.getBlockState(web).isAir(), "web must be removed when the bot is gone");
        ctx.complete();
    }

    /** The story's other dimensions exist and their set pieces build, with chests where the story expects them. */
    @GameTest(maxTicks = 100)
    public void dimensionsBuild(TestContext ctx) {
        var server = ctx.getWorld().getServer();
        // the gametest server only creates the vanilla dimensions; the real server check is in the self-test
        ServerWorld uw = server.getWorld(com.fracturesmp.story.Dims.UNDERWORLD);
        if (uw == null) uw = server.getWorld(net.minecraft.world.World.NETHER);
        BlockPos base = new BlockPos(5000, 20, 5000);
        var hall = com.fracturesmp.story.Structures.build(uw, "uw_hall", base, 10, "spawn");
        var forge = com.fracturesmp.story.Structures.build(uw, "uw_forge", base.add(-20, 0, -135), 10, "spawn");
        var vault = com.fracturesmp.story.Structures.build(uw, "uw_vault", base.add(-78, 0, -128), 4, "spawn");
        ctx.assertTrue(uw.getBlockState(hall.top).isAir(), "the arrival hall must be open");
        ctx.assertTrue(vault.chest != null && uw.getBlockState(vault.chest).isOf(Blocks.CHEST), "the heart vault needs its chest");
        ctx.assertTrue(uw.getBlockState(forge.center.up(5)).isOf(Blocks.CRYING_OBSIDIAN), "the First Forge anvil is missing");
        ServerWorld nether = server.getWorld(net.minecraft.world.World.NETHER);
        var keep = com.fracturesmp.story.Structures.build(nether, "cinder_keep", new BlockPos(600, 70, 600), 10, "spawn");
        ctx.assertTrue(keep.chest != null && nether.getBlockState(keep.chest).isOf(Blocks.CHEST), "the Cinder Keep needs its key chest");
        ServerWorld end = server.getWorld(net.minecraft.world.World.END);
        var shore = com.fracturesmp.story.Structures.build(end, "observatory", new BlockPos(2200, 70, 0), 10, "spawn");
        ctx.assertTrue(!end.getBlockState(shore.center.down()).isAir(), "the Far Shore needs ground");
        ctx.complete();
    }

    /** Marlo buys loot and changes money; Rook sells TNT minecarts and fireworks. */
    @GameTest(maxTicks = 20)
    public void tradersStock(TestContext ctx) {
        var marlo = com.fracturesmp.shop.Shops.offersFor(ctx.getWorld(), 1, "marlo");
        boolean buysSword = false, exchange = false;
        for (var o : marlo) {
            if (o.getOriginalFirstBuyItem().isOf(net.minecraft.item.Items.IRON_SWORD) && o.getSellItem().isOf(net.minecraft.item.Items.IRON_INGOT)) buysSword = true;
            if (o.getOriginalFirstBuyItem().isOf(net.minecraft.item.Items.IRON_INGOT) && o.getSellItem().isOf(net.minecraft.item.Items.DIAMOND)) exchange = true;
        }
        ctx.assertTrue(buysSword, "Marlo should buy an iron sword for iron");
        ctx.assertTrue(exchange, "Marlo should exchange iron for diamonds");
        var arms = com.fracturesmp.shop.Shops.offersFor(ctx.getWorld(), 9, "arms");
        boolean cart = false, rockets = false;
        for (var o : arms) {
            if (o.getSellItem().isOf(net.minecraft.item.Items.TNT_MINECART)) cart = o.getOriginalFirstBuyItem().getCount() >= 16 || cart;
            if (o.getSellItem().isOf(net.minecraft.item.Items.FIREWORK_ROCKET)) rockets = true;
        }
        ctx.assertTrue(cart && rockets, "Rook should sell expensive TNT minecarts and fireworks");
        ctx.complete();
    }

    /** Shield stun works on fighters: an axe hit on their raised shield is blocked and knocks the shield down. */
    @GameTest(maxTicks = 100, environment = "fracture:bots")
    public void botShieldStun(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        StoryState state = StoryState.get(w.getServer());
        FighterEntity blocker = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 0));
        blocker.setup("raider", "elite", "sword_shield", true, false, 3, 3, null, state);
        FighterEntity axer = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 1, 2));
        axer.setup("raider", "elite", "sword", true, false, 3, 3, null, state);
        axer.setPrimary(new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_AXE)); // its brain re-equips the primary every tick
        axer.setAiDisabled(true); // this test is about the shield, not about where the axe-wielder wanders
        blocker.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.SHIELD));
        blocker.setYaw(0F); blocker.setHeadYaw(0F); blocker.setBodyYaw(0F); // facing +z, toward the axe
        blocker.setCurrentHand(net.minecraft.util.Hand.OFF_HAND);
        ctx.waitAndRun(10, () -> {
            blocker.setYaw(0F); blocker.setHeadYaw(0F); blocker.setBodyYaw(0F);
            if (!blocker.isUsingItem()) blocker.setCurrentHand(net.minecraft.util.Hand.OFF_HAND);
        });
        ctx.waitAndRun(20, () -> {
            blocker.setYaw(0F); blocker.setHeadYaw(0F); blocker.setBodyYaw(0F);
            ctx.assertTrue(blocker.isBlocking(), "the fighter should be blocking before the axe hit");
            axer.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new net.minecraft.item.ItemStack(net.minecraft.item.Items.IRON_AXE));
            axer.refreshPositionAndAngles(blocker.getX(), blocker.getY(), blocker.getZ() + 2, 180F, 0F); // squarely in front of the shield
            float hp = blocker.getHealth();
            boolean hurt = blocker.damage(w, w.getDamageSources().mobAttack(axer), 6F);
            ctx.assertTrue(!hurt && blocker.getHealth() == hp, "the axe hit on the shield should be blocked");
            ctx.assertTrue(!blocker.isUsingItem(), "the shield should be knocked down");
            blocker.discard(); axer.discard();
            ctx.complete();
        });
    }

    /** The Codex writes pages; death messages use the plain name (no rank tag). */
    @GameTest(maxTicks = 20)
    public void codexAndDeathNames(TestContext ctx) {
        var server = ctx.getWorld().getServer();
        StoryState state = StoryState.get(server);
        ctx.assertTrue(!com.fracturesmp.story.Codex.pages(server).isEmpty(), "the Codex should always have a title page");
        FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(1, 1, 1));
        f.setup("talon", "champion", "sword", true, false, 3, 2, null, state);
        String plain = f.plainName().getString();
        ctx.assertTrue(!plain.contains("[") && plain.contains("Talon"), "plain name should be 'Talon', was '" + plain + "'");
        f.discard();
        ctx.complete();
    }

    /** The god fight sets up its anchors and runes, summons a giant invulnerable owner, and cleans up when it ends. */
    @GameTest(maxTicks = 40)
    public void godFightSetup(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        StoryState state = StoryState.get(w.getServer());
        BlockPos c = ctx.getAbsolutePos(new BlockPos(0, 1, 0)).add(0, 20, 0);
        com.fracturesmp.story.GodFight.start(w.getServer(), w, state, null, c);
        int beacons = 0;
        for (BlockPos p : BlockPos.iterate(c.add(-16, 0, -16), c.add(16, 2, 16))) if (w.getBlockState(p).isOf(Blocks.BEACON)) beacons++;
        ctx.assertTrue(beacons == 4, "expected 4 anchor beacons, found " + beacons);
        ctx.assertTrue(com.fracturesmp.story.GodFight.active(), "the fight should be running");
        var gods = w.getEntitiesByClass(FighterEntity.class, new net.minecraft.util.math.Box(c).expand(4, 12, 4), f -> "smith".equals(f.charId));
        ctx.assertTrue(gods.size() == 1 && gods.get(0).isInvulnerable() && gods.get(0).getScale() > 3.0F, "one giant invulnerable owner expected");
        com.fracturesmp.story.GodFight.finish(w.getServer(), state);
        ctx.assertTrue(!com.fracturesmp.story.GodFight.active() && state.flags.contains("_godfight_done"), "finish should end the fight");
        state.flags.remove("_godfight_done");
        ctx.complete();
    }

    /** The Forge revives exactly one fallen character, once. */
    @GameTest(maxTicks = 20)
    public void forgeReviveOnce(TestContext ctx) {
        StoryState s = StoryState.get(ctx.getWorld().getServer());
        java.util.Set<String> oldDead = new java.util.HashSet<>(s.dead);
        java.util.Set<String> oldFlags = new java.util.HashSet<>(s.flags);
        s.dead.add("ivy"); s.dead.add("orrin");
        s.flags.remove("_forge_revived");
        com.fracturesmp.story.Ops.run(ctx.getWorld().getServer(), s, java.util.List.of("revive:ivy", "revive:orrin"));
        boolean ok = s.alive("ivy") && !s.alive("orrin") && s.flags.contains("_forge_revived");
        s.dead.clear(); s.dead.addAll(oldDead); s.flags.clear(); s.flags.addAll(oldFlags);
        ctx.assertTrue(ok, "exactly one revive expected");
        ctx.complete();
    }

    private static ItemStack forgeBook(TestContext ctx, net.minecraft.registry.RegistryKey<net.minecraft.enchantment.Enchantment> k, int lvl) {
        var entry = ctx.getWorld().getRegistryManager().getOrThrow(net.minecraft.registry.RegistryKeys.ENCHANTMENT).getOrThrow(k);
        var b = new net.minecraft.component.type.ItemEnchantmentsComponent.Builder(net.minecraft.component.type.ItemEnchantmentsComponent.DEFAULT);
        b.set(entry, lvl);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        book.set(net.minecraft.component.DataComponentTypes.STORED_ENCHANTMENTS, b.build());
        return book;
    }

    /** The Forge puts forbidden enchantments on things, pushes levels past the cap, and stops at its limits. */
    @GameTest(maxTicks = 20)
    public void forgeIllegalEnchants(TestContext ctx) {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        var plan = com.fracturesmp.story.ForgeSmith.plan(sword, forgeBook(ctx, net.minecraft.enchantment.Enchantments.PROTECTION, 4));
        ctx.assertTrue(plan.problem() == null, "protection on a sword should be allowed at the Forge: " + plan.problem());
        com.fracturesmp.story.ForgeSmith.apply(sword, plan);
        ctx.assertTrue(com.fracturesmp.story.ForgeSmith.lvl(sword, net.minecraft.enchantment.Enchantments.PROTECTION) == 4, "sword should have Protection IV");
        ctx.assertTrue(sword.get(net.minecraft.component.DataComponentTypes.LORE) != null, "forged items explain themselves");
        for (int i = 0; i < 4; i++) {
            var p2 = com.fracturesmp.story.ForgeSmith.plan(sword, forgeBook(ctx, net.minecraft.enchantment.Enchantments.SHARPNESS, 5));
            if (p2.problem() == null) com.fracturesmp.story.ForgeSmith.apply(sword, p2);
        }
        ctx.assertTrue(com.fracturesmp.story.ForgeSmith.lvl(sword, net.minecraft.enchantment.Enchantments.SHARPNESS) == 8, "sharpness should stop at VIII, got " + com.fracturesmp.story.ForgeSmith.lvl(sword, net.minecraft.enchantment.Enchantments.SHARPNESS));
        com.fracturesmp.story.ForgeSmith.apply(sword, com.fracturesmp.story.ForgeSmith.plan(sword, forgeBook(ctx, net.minecraft.enchantment.Enchantments.DENSITY, 1)));
        com.fracturesmp.story.ForgeSmith.apply(sword, com.fracturesmp.story.ForgeSmith.plan(sword, forgeBook(ctx, net.minecraft.enchantment.Enchantments.THORNS, 1)));
        var fourth = com.fracturesmp.story.ForgeSmith.plan(sword, forgeBook(ctx, net.minecraft.enchantment.Enchantments.LURE, 1));
        ctx.assertTrue(fourth.problem() != null, "a fourth forbidden enchantment should be refused");
        ItemStack osc = com.fracturesmp.story.ForgeSmith.makeForgedOsc(new ItemStack(com.fracturesmp.item.ModItems.ORBITAL_MARKER));
        ctx.assertTrue(com.fracturesmp.story.ForgeSmith.forgedOsc(osc), "forged cannon should be marked");
        ctx.complete();
    }

    /** Fighters understand what you say in English and Thai. */
    @GameTest(maxTicks = 20)
    public void botChatUnderstands(TestContext ctx) {
        String[][] cases = {{"please don't kill me", "beg"}, {"ez noob", "insult"}, {"gg wp", "gg"}, {"hello there", "greet"},
                {"อย่าฆ่าเลย", "beg"}, {"กากจริง", "insult"}, {"จีจี", "gg"}, {"สวัสดีครับ", "greet"}, {"ช่วยด้วย", "help"},
                {"มาสู้กัน", "threat"}, {"555", "laugh"}, {"where are you going?", "question"}, {"yo", "greet"},
                {"Yo bro... you bring entire army to kill me, just to fall and make me rise", "speech"},
                {"and so the journey continues, alone, in the cold dark of the nether tonight", "narrate"},
                {"please please don't kill me i have a whole base to finish building", "beg"},
                {"you brought your whole army?", "question"}, {"why are there so many of you", "question"},
                {"nice armor bro", "compliment"}, {"i'm not lagging, it's you", "topic"}};
        for (String[] c : cases) {
            String got = com.fracturesmp.entity.BotChat.intent(c[0]);
            ctx.assertTrue(got.equals(c[1]), "'" + c[0] + "' should be " + c[1] + " but was " + got);
        }
        ctx.complete();
    }

    /** Every mod item has an item definition, or it shows up as the purple-and-black missing texture. */
    @GameTest(maxTicks = 20)
    public void everyItemHasAModel(TestContext ctx) {
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (var id : net.minecraft.registry.Registries.ITEM.getIds()) {
            if (!id.getNamespace().equals("fracture")) continue;
            if (FractureGameTests.class.getResource("/assets/fracture/items/" + id.getPath() + ".json") == null) missing.add(id.getPath());
        }
        ctx.assertTrue(missing.isEmpty(), "items without a model definition: " + missing);
        ctx.complete();
    }

    /** Ranks are skill, not gear: generic fighters average HT5-LT4, LT3+ is rare, only Riven reaches HT1; totems are rare. */
    @GameTest(maxTicks = 20)
    public void ranksAndTotems(TestContext ctx) {
        var rnd = net.minecraft.util.math.random.Random.create(42);
        int sum = 0, high = 0, n = 4000;
        for (int i = 0; i < n; i++) {
            int r = com.fracturesmp.story.Ranks.fighterRank("raider", 8, rnd);
            sum += r;
            if (r >= 5) high++;
            ctx.assertTrue(r <= 5, "a generic fighter rolled above LT3: " + r);
        }
        double avg = sum / (double) n;
        ctx.assertTrue(avg >= 2.0 && avg <= 3.0, "generic average should be HT5-LT4, was " + avg);
        ctx.assertTrue(high < n * 0.05, "LT3 should be rare, got " + high + "/" + n);
        ctx.assertTrue(com.fracturesmp.story.Ranks.fighterRank("riven", 12, rnd) == 10, "Riven is HT1 at the end");
        for (String c : new String[]{"draxis", "corr", "sola", "talon", "riven"})
            ctx.assertTrue(com.fracturesmp.story.Ranks.fighterRank(c, 11, rnd) < 10, c + " must not be HT1");
        StoryState state = StoryState.get(ctx.getWorld().getServer());
        FighterEntity grunt = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(1, 1, 1));
        grunt.setup("raider", "champion", "sword", true, false, 3, 10, null, state);
        ctx.assertTrue(grunt.totemStock == 0 && !grunt.getOffHandStack().isOf(net.minecraft.item.Items.TOTEM_OF_UNDYING), "generic fighters carry no totems");
        grunt.discard();
        ctx.complete();
    }

    /** Marlo's stock: plenty to buy from the start, more as the story goes on. */
    @GameTest(maxTicks = 20)
    public void merchantStock(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        int early = com.fracturesmp.shop.Shops.offers(w, 1).size();
        int late = com.fracturesmp.shop.Shops.offers(w, 9).size();
        ctx.assertTrue(early >= 18, "too few early trades: " + early);
        ctx.assertTrue(late >= early + 12, "stock should grow with the story: " + early + " -> " + late);
        boolean books = com.fracturesmp.shop.Shops.offers(w, 9).stream().anyMatch(o -> o.getSellItem().isOf(net.minecraft.item.Items.ENCHANTED_BOOK)
                && o.getSellItem().contains(net.minecraft.component.DataComponentTypes.STORED_ENCHANTMENTS));
        ctx.assertTrue(books, "enchanted books are missing their enchantments");
        StoryState wbState = StoryState.get(w.getServer());
        boolean hadWb = !wbState.flags.add("_windburst_unlocked");
        boolean coreTrade = com.fracturesmp.shop.Shops.offers(w, 2).stream().anyMatch(o -> o.getOriginalFirstBuyItem().isOf(net.minecraft.item.Items.HEAVY_CORE)
                && o.getSellItem().isOf(net.minecraft.item.Items.ENCHANTED_BOOK));
        if (!hadWb) wbState.flags.remove("_windburst_unlocked");
        ctx.assertTrue(coreTrade, "after the Hexel part a heavy core buys Wind Burst");
        FighterEntity m = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(0, 2, 0));
        m.setup("marlo", "grunt", "merchant", false, false, 0, 1, null, StoryState.get(w.getServer()));
        m.shop = "marlo";
        ctx.assertTrue(m.getEquippedStack(net.minecraft.entity.EquipmentSlot.CHEST).isEmpty(), "the merchant should not wear armour");
        ctx.complete();
    }

    /** The mob limiter only ever touches plain natural hostile mobs. */
    @GameTest(maxTicks = 20)
    public void mobLimiterTargets(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        var zombie = net.minecraft.entity.EntityType.ZOMBIE.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        var named = net.minecraft.entity.EntityType.SKELETON.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        named.setCustomName(net.minecraft.text.Text.literal("Bones"));
        var fighter = ModEntities.FIGHTER.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        var cow = net.minecraft.entity.EntityType.COW.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        var here = ctx.getAbsolutePos(new BlockPos(1, 1, 1));
        zombie.initialize(w, w.getLocalDifficulty(here), net.minecraft.entity.SpawnReason.NATURAL, null);
        var trial = net.minecraft.entity.EntityType.ZOMBIE.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        trial.initialize(w, w.getLocalDifficulty(here), net.minecraft.entity.SpawnReason.TRIAL_SPAWNER, null);
        var caged = net.minecraft.entity.EntityType.SKELETON.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        caged.initialize(w, w.getLocalDifficulty(here), net.minecraft.entity.SpawnReason.SPAWNER, null);
        ctx.assertTrue(com.fracturesmp.world.MobLimiter.isLimited(zombie), "a natural zombie should be limited");
        ctx.assertTrue(!com.fracturesmp.world.MobLimiter.isLimited(trial), "trial chamber mobs must be left alone");
        ctx.assertTrue(!com.fracturesmp.world.MobLimiter.isLimited(caged), "dungeon spawner mobs must be left alone");
        ctx.assertTrue(!com.fracturesmp.world.MobLimiter.isLimited(named), "named mobs must be left alone");
        ctx.assertTrue(!com.fracturesmp.world.MobLimiter.isLimited(fighter), "story fighters must never be limited");
        ctx.assertTrue(!com.fracturesmp.world.MobLimiter.isLimited(cow), "animals must never be limited");
        ctx.complete();
    }

    /** Builds one detailed house per district style and renders a close-up (map_houses.png). Every door must work. */
    @GameTest(maxTicks = 2000, environment = "fracture:showcase")
    public void housesShowcase(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos base = ctx.getAbsolutePos(new BlockPos(0, 1, 0)).add(600, 0, 600);
        com.fracturesmp.world.Entrances.ALL.clear();
        com.fracturesmp.world.Palette[] pals = {com.fracturesmp.world.Palette.TIMBER, com.fracturesmp.world.Palette.COVENANT,
                com.fracturesmp.world.Palette.STONE, com.fracturesmp.world.Palette.SUNREACH, com.fracturesmp.world.Palette.IRONVALE,
                com.fracturesmp.world.Palette.MANDATE};
        for (int i = 0; i < pals.length; i++) {
            final int hx = base.getX() + (i % 3) * 14, hz = base.getZ() + (i / 3) * 14;
            final com.fracturesmp.world.Palette pal = pals[i];
            final int floors = 1 + (i % 2);
            final net.minecraft.util.math.Direction dir = i % 3 == 2 ? net.minecraft.util.math.Direction.EAST : net.minecraft.util.math.Direction.SOUTH;
            com.fracturesmp.world.BuildQueue.add(w, p -> com.fracturesmp.world.Pieces.house(p.seed(42 + hx), pal, hx, hz, 9, 8, floors, dir));
        }
        com.fracturesmp.world.BuildQueue.flush(w.getServer());
        ctx.assertTrue(com.fracturesmp.world.Entrances.blocked(w) == 0, "showcase doors blocked: " + com.fracturesmp.world.Entrances.report(w));
        SelfTest.iso(w, base.add(20, 0, 13), 26, "map_houses.png", 10);
        ctx.complete();
    }

    /** 1.21.11: a spear fighter charges from range (vanilla kinetic damage) and jabs at long reach. */
    @GameTest(maxTicks = 400, environment = "fracture:spear")
    public void spearCharge(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        // keep this test's chunks ticking (entities freeze in chunks that are only border-loaded)
        BlockPos o = ctx.getAbsolutePos(BlockPos.ORIGIN);
        for (int cx = (o.getX() >> 4) - 1; cx <= (o.getX() >> 4) + 1; cx++)
            for (int cz = (o.getZ() >> 4) - 1; cz <= (o.getZ() >> 4) + 1; cz++) w.setChunkForced(cx, cz, true);
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 4; y++) ctx.setBlockState(new BlockPos(x, y, z), Blocks.AIR);
        }
        FighterEntity lancer = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(-6, 1, 0));
        FighterEntity dummy = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(6, 1, 0));
        StoryState state = StoryState.get(w.getServer());
        lancer.setup("talon", "champion", "spear", true, false, 3, 6, null, state);
        lancer.speedPots = 0; // a Speed II pot would close the gap before the charge is ready
        dummy.setup("draxis", "grunt", "sword", false, false, 0, 1, null, state);
        dummy.totemStock = 0;
        dummy.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS, 400, 10));
        ctx.assertTrue(FighterEntity.isSpear(lancer.getMainHandStack()), "the spear kit should hold a spear");
        int[] usedCharge = {0};
        String[] firstState = {""};
        ctx.runAtTick(20, () -> firstState[0] = lancer.spearDebug());
        ctx.runAtEveryTick(() -> { if (lancer.isUsingItem() && FighterEntity.isSpear(lancer.getActiveItem())) usedCharge[0]++; });
        ctx.waitAndRun(160, () -> {
            ctx.assertTrue(usedCharge[0] > 0, "the lancer never couched its spear for a charge: " + lancer.spearDebug() + " firstSeen=" + firstState[0]);
            ctx.assertTrue(!dummy.isAlive() || dummy.getHealth() < dummy.getMaxHealth(), "the spear never hurt the target");
            ctx.complete();
        });
    }

    @GameTest(maxTicks = 400)
    public void fightersDuel(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        FighterEntity a = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(-3, 1, 0));
        FighterEntity b = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(3, 1, 0));
        StoryState state = StoryState.get(w.getServer());
        a.setup("talon", "champion", "sword_shield", true, false, 3, 3, null, state);
        b.setup("draxis", "champion", "mace", false, false, 3, 3, null, state);
        ctx.waitAndRun(300, () -> {
            boolean fought = !a.isAlive() || !b.isAlive() || a.getHealth() < a.getMaxHealth() || b.getHealth() < b.getMaxHealth()
                    || a.totemStock < 7 || b.totemStock < 7;
            ctx.assertTrue(fought, "the two fighters never damaged each other");
            ctx.complete();
        });
    }

    @GameTest(maxTicks = 400)
    public void kitsAllSpawn(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        for (int x = -10; x <= 10; x++) for (int z = -10; z <= 10; z++) ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        String[] kits = {"sword", "sword_shield", "axe_shield", "mace", "crossbow", "potion", "assassin", "trident", "tnt", "pearl", "medic"};
        StoryState state = StoryState.get(w.getServer());
        for (int i = 0; i < kits.length; i++) {
            FighterEntity f = ctx.spawnEntity(ModEntities.FIGHTER, new BlockPos(-8 + i * 1, 1, i % 2 == 0 ? -6 : 6));
            f.setup("raider", i % 3 == 0 ? "grunt" : i % 3 == 1 ? "elite" : "champion", kits[i], i % 2 == 0, true, 2, 7, null, state);
        }
        ctx.waitAndRun(200, ctx::complete);
    }

    @GameTest(maxTicks = 200)
    public void structuresBuild(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos base = ctx.getAbsolutePos(BlockPos.ORIGIN).add(0, 0, 400);
        String[] types = {"arena", "room", "house", "burned", "cellar", "vault", "ruin", "railway", "tower", "bridge", "maze", "ship", "sunken", "engine", "crater", "glitch"};
        int i = 0;
        for (String t : types) {
            BlockPos c = base.add(i * 60, 0, 0);
            Structures.Result r = Structures.build(w, t, c, 10, "spawn");
            ctx.assertTrue(r.center != null, "no center for " + t);
            i++;
        }
        ctx.complete();
    }

    @GameTest(maxTicks = 48000, environment = "fracture:story_first_choices")
    public void playthroughFirstChoices(TestContext ctx) {
        playthrough(ctx, 1);
    }

    @GameTest(maxTicks = 48000, environment = "fracture:story_last_choices")
    public void playthroughLastChoices(TestContext ctx) {
        playthrough(ctx, 2);
    }

    @GameTest(maxTicks = 6000, environment = "fracture:cities")
    public void citiesBuild(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        BlockPos base = ctx.getAbsolutePos(BlockPos.ORIGIN).add(-9000, 0, 0);
        com.fracturesmp.world.BuildQueue.errors = 0;
        com.fracturesmp.world.Entrances.ALL.clear();
        int i = 0;
        for (com.fracturesmp.world.Regions.Region r : com.fracturesmp.world.Regions.ALL) {
            com.fracturesmp.world.Cities.queue(w, r.id(), base.add(r.x(), 0, r.z() + i * 0), () -> {});
            i++;
        }
        com.fracturesmp.world.Cities.queue(w, "crossroads", base, () -> {});
        com.fracturesmp.world.BuildQueue.flush(w.getServer());
        ctx.assertTrue(com.fracturesmp.world.BuildQueue.idle(), "build queue did not finish");
        ctx.assertTrue(com.fracturesmp.world.BuildQueue.errors == 0, com.fracturesmp.world.BuildQueue.errors + " building tasks failed");
        String doors = com.fracturesmp.world.Entrances.report(w);
        com.fracturesmp.FractureMod.LOG.info("Entrances: {}", doors);
        ctx.assertTrue(com.fracturesmp.world.Entrances.ALL.size() > 100, "too few entrances recorded: " + doors);
        ctx.assertTrue(com.fracturesmp.world.Entrances.blocked(w) == 0, "blocked entrances: " + doors);
        String[] show = {"crossroads", "ironvale", "sunreach", "fleet_haven", "mandate", "forge", "ashlands", "edge"};
        for (String id : show) {
            com.fracturesmp.world.Regions.Region r = com.fracturesmp.world.Regions.get(id);
            render(w, base.add(r.x(), 0, r.z()), id.equals("crossroads") ? 190 : id.equals("ashlands") ? 130 : 100, "map_" + id + ".png");
        }
        ctx.complete();
    }

    /** Draws a shaded top-down map of an area to build/gametest/<file> so the layout can be checked. */
    private static void render(ServerWorld w, BlockPos c, int r, String file) {
        int size = r * 2;
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_RGB);
        int[] prev = new int[size];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                int wx = c.getX() - r + x, wz = c.getZ() - r + z;
                w.getChunk(wx >> 4, wz >> 4);
                int y = w.getTopY(net.minecraft.world.Heightmap.Type.WORLD_SURFACE, wx, wz) - 1;
                BlockPos p = new BlockPos(wx, y, wz);
                int rgb = w.getBlockState(p).getMapColor(w, p).color;
                double shade = z == 0 ? 1.0 : y > prev[x] ? 1.15 : y < prev[x] ? 0.82 : 1.0;
                prev[x] = y;
                int rr = Math.min(255, (int) (((rgb >> 16) & 255) * shade)), gg = Math.min(255, (int) (((rgb >> 8) & 255) * shade)), bb = Math.min(255, (int) ((rgb & 255) * shade));
                img.setRGB(x, z, (rr << 16) | (gg << 8) | bb);
            }
        }
        try {
            java.io.File out = new java.io.File(file);
            javax.imageio.ImageIO.write(img, "png", out);
            com.fracturesmp.FractureMod.LOG.info("Rendered {}", out.getAbsolutePath());
        } catch (Exception e) {
            com.fracturesmp.FractureMod.LOG.error("render failed", e);
        }
    }

    @GameTest(maxTicks = 12000, environment = "fracture:quests")
    public void sideQuestsComplete(TestContext ctx) {
        ServerWorld w = ctx.getWorld();
        net.minecraft.server.MinecraftServer server = w.getServer();
        StoryState s = StoryState.get(server);
        s.clear();
        com.fracturesmp.quest.QuestState qs = com.fracturesmp.quest.QuestState.get(server);
        qs.clear();
        FakePlayer hero = FakePlayer.get(w);
        hero.changeGameMode(GameMode.CREATIVE);
        BlockPos origin = ctx.getAbsolutePos(BlockPos.ORIGIN).add(0, 0, -9000);
        s.anchor = origin;
        s.arc = 13;
        hero.refreshPositionAndAngles(origin.getX(), origin.getY() + 2, origin.getZ(), 0, 0);
        ctx.assertTrue(com.fracturesmp.quest.SideQuests.count() > 200, "expected 200+ side quests, got " + com.fracturesmp.quest.SideQuests.count());
        String[] sample = {"ladder_01", "bounty_captain_aldric_00", "courier_pell_02", "order_mira_00", "explore_old_tomas_03", "relic_00", "chain_covenant_1", "edge_00"};
        java.util.List<String> todo = new java.util.ArrayList<>(java.util.List.of(sample));
        int[] round = {0};
        for (int t = 20; t < 11900; t += 20) {
            ctx.waitAndRun(t, () -> {
                if (round[0] < 0) return;
                round[0]++;
                if (round[0] % 25 == 0) {
                    StringBuilder sb = new StringBuilder();
                    for (com.fracturesmp.quest.QuestState.Active a : qs.active(hero.getUuid())) sb.append(a.id).append("@").append(a.step).append(a.spawned ? "S" : "").append(a.fighters.size()).append(a.chest == null ? "" : "C").append(" ");
                    com.fracturesmp.FractureMod.LOG.info("quest test round {}: todo={} active={} done={}", round[0], todo, sb, qs.done(hero.getUuid()));
                }
                if (qs.active(hero.getUuid()).isEmpty() && !todo.isEmpty()) com.fracturesmp.quest.SideQuests.accept(server, hero, todo.remove(0));
                com.fracturesmp.world.BuildQueue.flush(server);
                com.fracturesmp.quest.SideQuests.autoComplete(server, hero);
                com.fracturesmp.quest.SideQuests.tickPlayer(server, hero, 0);
                if (todo.isEmpty() && qs.active(hero.getUuid()).isEmpty()) {
                    round[0] = -1;
                    for (String id : sample) ctx.assertTrue(qs.done(hero.getUuid()).contains(id), "quest not completed: " + id);
                    ctx.complete();
                }
            });
        }
    }

    /** Plays all 13 arcs with the autopilot and checks that an ending is reached without errors. */
    private void playthrough(TestContext ctx, int mode) {
        ServerWorld w = ctx.getWorld();
        StoryState s = StoryState.get(w.getServer());
        s.clear();
        FakePlayer hero = FakePlayer.get(w);
        hero.changeGameMode(GameMode.CREATIVE);
        BlockPos origin = ctx.getAbsolutePos(BlockPos.ORIGIN).add(mode * 3000, 0, 0);
        hero.refreshPositionAndAngles(origin.getX(), origin.getY() + 2, origin.getZ(), 0, 0);
        StoryDirector.testHero = hero;
        StoryDirector.autopilot = mode;
        com.fracturesmp.world.BuildQueue.budgetPerTick = 400000;
        s.started = true;
        s.hero = hero.getUuid();
        s.anchor = origin;
        s.markDirty();
        for (int t = 100; t < 47900; t += 100) {
            ctx.waitAndRun(t, () -> {
                if (s.finished) {
                    StoryDirector.testHero = null;
                    StoryDirector.autopilot = 0;
                    ctx.assertTrue(!s.ending.isEmpty(), "story finished without an ending");
                    ctx.complete();
                }
            });
        }
    }
}
