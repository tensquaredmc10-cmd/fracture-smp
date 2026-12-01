package com.fracturesmp.test;

import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.story.Conditions;
import com.fracturesmp.story.StoryData;
import com.fracturesmp.story.StoryState;
import com.fracturesmp.story.Structures;
import com.fracturesmp.story.StoryDirector;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.world.GameMode;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;

/** In-game smoke tests, run on a real server in CI with -Dfabric-api.gametest. */
public class FractureGameTests implements FabricGameTest {

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void storyDataLoads(TestContext ctx) {
        ctx.assertTrue(StoryData.arcCount() == 13, "expected 13 arcs, got " + StoryData.arcCount());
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

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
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

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 400)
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

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 200)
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

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 48000, batchId = "story_first_choices")
    public void playthroughFirstChoices(TestContext ctx) {
        playthrough(ctx, 1);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, tickLimit = 48000, batchId = "story_last_choices")
    public void playthroughLastChoices(TestContext ctx) {
        playthrough(ctx, 2);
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
