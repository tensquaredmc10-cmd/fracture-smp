package com.fracturesmp.story;

import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.entity.ModEntities;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.particle.DustParticleEffect;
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
import net.minecraft.util.math.random.Random;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The last fight of Season 2: the owner of the server, a god of the world. It can't be hurt by a sword.
 *  1. Anchors - break the four beacons that hold it in the world, while it throws meteors and lightning at you.
 *  2. Judgement - it marks where you stand and strikes; be on a mirror rune when it lands and the strike hits its own heart (3 times).
 *  3. Memories - every lore page, secret and friend you kept alive is thrown back at it; the more, the weaker it gets.
 *  4. The Rewrite - it tries to delete you: the platform falls apart from the edge in. Survive until it runs out of power.
 */
public final class GodFight {
    private GodFight() {}

    private static int phase = 0, t = 0, reflections = 0, rewriteTicks = 0, rewriteLen = 0, attackCd = 0, markTimer = -1;
    private static ServerWorld world;
    private static BlockPos center, heart;
    private static final List<BlockPos> anchors = new ArrayList<>(), runes = new ArrayList<>();
    private static Vec3d mark = null;
    private static UUID god = null;
    private static final List<String> memories = new ArrayList<>();

    public static boolean active() {
        return phase > 0;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(GodFight::tick);
    }

    public static void start(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, BlockPos c) {
        world = w;
        center = c;
        heart = c.add(0, 8, 0);
        anchors.clear();
        runes.clear();
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            BlockPos p = c.add((int) Math.round(Math.cos(a) * 15), 0, (int) Math.round(Math.sin(a) * 15));
            w.setBlockState(p, Blocks.CRYING_OBSIDIAN.getDefaultState());
            w.setBlockState(p.up(), Blocks.BEACON.getDefaultState());
            w.setBlockState(p.up(2), Blocks.END_ROD.getDefaultState());
            anchors.add(p.up());
            BlockPos r = c.add((int) Math.round(Math.cos(a + Math.PI / 4) * 10), -1, (int) Math.round(Math.sin(a + Math.PI / 4) * 10));
            w.setBlockState(r, Blocks.SEA_LANTERN.getDefaultState());
            runes.add(r);
        }
        FighterEntity g = new FighterEntity(ModEntities.FIGHTER, w);
        g.refreshPositionAndAngles(heart.getX() + 0.5, heart.getY() + 1, heart.getZ() + 0.5, 180f, 0f);
        g.setup("smith", "champion", "mace", false, false, 6, 20, null, s);
        g.passive = true;
        g.setAiDisabled(true);
        g.setNoGravity(true);
        g.setInvulnerable(true);
        g.setPersistent();
        EntityAttributeInstance scale = g.getAttributeInstance(SCALE);
        if (scale != null) scale.setBaseValue(4.0);
        w.spawnEntity(g);
        god = g.getUuid();
        phase = 1;
        t = 0;
        reflections = 0;
        attackCd = 60;
        markTimer = -1;
        say(server, Characters.name("smith"), "You want my server? Then take it from me. Not with a sword. Nothing here can cut me.", Formatting.DARK_RED);
        say(server, null, "Break the four beacons that anchor it to the world.", Formatting.GOLD);
    }

    /** Ends the fight (also used by tests). */
    public static void finish(MinecraftServer server, StoryState s) {
        if (world != null && god != null) {
            var e = world.getEntity(god);
            if (e != null) e.discard();
        }
        phase = 0;
        god = null;
        s.flags.add("_godfight_done");
        s.markDirty();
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

    private static void tick(MinecraftServer server) {
        if (phase == 0 || world == null) return;
        StoryState s = StoryState.get(server);
        ServerPlayerEntity hero = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
        if (hero == null || hero.getEntityWorld() != world) return;
        t++;
        Random r = world.random;
        FighterEntity g = god == null ? null : (FighterEntity) world.getEntity(god);
        if (g != null) { // always faces you
            Vec3d d = hero.getEntityPos().subtract(g.getEntityPos());
            float yaw = (float) (MathHelper.atan2(d.z, d.x) * 57.2957795) - 90f;
            g.setYaw(yaw);
            g.setHeadYaw(yaw);
            g.setBodyYaw(yaw);
            if (t % 10 == 0) world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, g.getX(), g.getY() + 3, g.getZ(), 6, 1.2, 2.5, 1.2, 0.01);
        }
        // the void doesn't take you: it throws you back, and it hurts
        if (hero.getY() < center.getY() - 8) {
            hero.requestTeleport(center.getX() + 0.5, center.getY() + 1, center.getZ() + 8.5);
            hero.fallDistance = 0;
            hero.damage(world, world.getDamageSources().magic(), 6F);
            say(server, Characters.name("smith"), "Falling isn't leaving.", Formatting.DARK_RED);
        }
        switch (phase) {
            case 1 -> anchorsPhase(server, hero, r);
            case 2 -> judgementPhase(server, hero, r);
            case 3 -> memoriesPhase(server, s, hero);
            case 4 -> rewritePhase(server, s, hero, r, g);
            default -> {
            }
        }
    }

    private static void anchorsPhase(MinecraftServer server, ServerPlayerEntity hero, Random r) {
        int left = 0;
        for (BlockPos a : anchors) {
            if (world.getBlockState(a).isOf(Blocks.BEACON)) {
                left++;
                if (t % 10 == 0) beam(Vec3d.ofCenter(a), Vec3d.ofCenter(heart).add(0, 2, 0), ParticleTypes.END_ROD);
            }
        }
        if (--attackCd <= 0) {
            attackCd = 70 - (4 - left) * 8;
            if (r.nextBoolean()) WorldEvents.meteors(world, hero.getBlockPos(), 2, 3);
            else markLightning(hero);
            if (t % 3 == 0) spawnAdds(server, hero, 2);
        }
        lightningTick();
        if (left == 0) {
            phase = 2;
            t = 0;
            attackCd = 60;
            world.playSound(null, heart, SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, 2f, 0.6f);
            title(hero, "UNANCHORED", "Now it can feel pain.");
            say(server, Characters.name("smith"), "You cut my strings. Fine. Then I will judge you myself.", Formatting.DARK_RED);
            say(server, null, "When it marks the ground, stand on a glowing rune. Let its own strike hit its heart.", Formatting.GOLD);
        }
    }

    private static int lightningAt = -1;
    private static Vec3d lightningPos = null;

    private static void markLightning(ServerPlayerEntity hero) {
        lightningPos = hero.getEntityPos();
        lightningAt = 30;
    }

    private static void lightningTick() {
        if (lightningPos == null) return;
        world.spawnParticles(ParticleTypes.ELECTRIC_SPARK, lightningPos.x, lightningPos.y + 0.2, lightningPos.z, 6, 1.0, 0.1, 1.0, 0.01);
        if (--lightningAt <= 0) {
            LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, net.minecraft.entity.SpawnReason.TRIGGERED);
            if (bolt != null) {
                bolt.refreshPositionAfterTeleport(lightningPos.x, lightningPos.y, lightningPos.z);
                world.spawnEntity(bolt);
            }
            lightningPos = null;
        }
    }

    private static void judgementPhase(MinecraftServer server, ServerPlayerEntity hero, Random r) {
        lightningTick();
        if (markTimer < 0 && --attackCd <= 0) {
            mark = hero.getEntityPos();
            markTimer = 55;
            world.playSound(null, mark.x, mark.y, mark.z, SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.HOSTILE, 2f, 0.5f);
            hero.sendMessage(Text.literal("The Owner raises its hand. Get to a rune!").formatted(Formatting.RED, Formatting.BOLD), true);
        }
        if (markTimer >= 0) {
            ring(mark, 2.5, new DustParticleEffect(0xFF1A1A, 1.5f));
            for (BlockPos rn : runes) if (t % 5 == 0) ring(Vec3d.ofCenter(rn).add(0, 0.6, 0), 1.0, ParticleTypes.END_ROD);
            if (--markTimer < 0) strike(server, hero);
        }
    }

    private static void strike(MinecraftServer server, ServerPlayerEntity hero) {
        BlockPos under = hero.getBlockPos().down();
        boolean onRune = runes.stream().anyMatch(rn -> rn.equals(under) || rn.equals(hero.getBlockPos()));
        attackCd = 80;
        if (onRune) {
            reflections++;
            beam(hero.getEntityPos().add(0, 1, 0), Vec3d.ofCenter(heart), ParticleTypes.FLAME);
            world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, heart.getX() + 0.5, heart.getY() + 1, heart.getZ() + 0.5, 1, 0, 0, 0, 0);
            world.playSound(null, heart, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), SoundCategory.HOSTILE, 3f, 0.7f);
            say(server, Characters.name("smith"), reflections >= 3 ? "...My own fire. You turned my own fire on me." : "You... used my strike?", Formatting.DARK_RED);
            if (reflections >= 3) {
                phase = 3;
                t = 0;
                title(hero, "IT REMEMBERS PAIN", "Now show it what you remember.");
            }
        } else {
            world.createExplosion(null, mark.x, mark.y, mark.z, 2.0F, false, net.minecraft.world.World.ExplosionSourceType.NONE);
            if (hero.getEntityPos().squaredDistanceTo(mark) < 9) hero.damage(world, world.getDamageSources().magic(), 6F);
        }
    }

    private static void memoriesPhase(MinecraftServer server, StoryState s, ServerPlayerEntity hero) {
        if (t == 1) {
            memories.clear();
            for (int n = 1; n <= 40; n++) if (s.flags.contains("page_" + n)) memories.add("Lore page " + n);
            for (String f : s.flags) if (f.startsWith("secret_")) memories.add(f.substring(7).replace('_', ' '));
            for (String who : new String[]{"kael", "ivy", "mara", "sola", "tess", "wren", "old_tomas", "neris", "brine"})
                if (s.alive(who) && s.flags.contains("met_" + who)) memories.add(Characters.name(who) + " is still alive");
            if (s.flags.contains("remnant_trusted")) memories.add("The Remnant came with you");
            if (s.flags.contains("forge_heart")) memories.add("The heart of the First Forge");
            say(server, null, "Your Codex burns open in your hands. Everything you kept, you throw at it.", Formatting.GOLD);
        }
        int i = (t - 20) / 25;
        if (t >= 20 && (t - 20) % 25 == 0 && i < Math.min(14, memories.size())) {
            beam(hero.getEntityPos().add(0, 1.5, 0), Vec3d.ofCenter(heart).add(0, 2, 0), ParticleTypes.ENCHANT);
            world.playSound(null, heart, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 2f, 0.6f + i * 0.05f);
            hero.sendMessage(Text.literal("Memory: " + memories.get(i)).formatted(Formatting.LIGHT_PURPLE), true);
        }
        if (t > 20 + 25 * Math.min(14, memories.size()) + 30) {
            int m = memories.size();
            rewriteLen = MathHelper.clamp(150 - 6 * m, 40, 150) * 20;
            rewriteTicks = 0;
            phase = 4;
            t = 0;
            title(hero, "THE REWRITE", "Survive " + rewriteLen / 20 + " seconds.");
            say(server, Characters.name("smith"), m >= 12 ? "Too much. You remember too much..." : "Then I will delete you, line by line.", Formatting.DARK_RED);
        }
    }

    private static void rewritePhase(MinecraftServer server, StoryState s, ServerPlayerEntity hero, Random r, FighterEntity g) {
        rewriteTicks++;
        lightningTick();
        // the platform is erased from the edge inward; the centre ring always holds
        double safe = 29 - 20.0 * rewriteTicks / Math.max(1, rewriteLen);
        if (t % 4 == 0) {
            for (int k = 0; k < 10; k++) {
                double a = r.nextDouble() * Math.PI * 2, d = safe + r.nextDouble() * (30 - safe);
                BlockPos p = center.add((int) (Math.cos(a) * d), -1, (int) (Math.sin(a) * d));
                for (int y = -1; y >= -4; y--) {
                    BlockPos q = p.up(y + 1);
                    if (!world.getBlockState(q).isAir()) {
                        world.spawnParticles(ParticleTypes.REVERSE_PORTAL, q.getX() + 0.5, q.getY() + 0.5, q.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
                        world.setBlockState(q, Blocks.AIR.getDefaultState());
                    }
                }
            }
        }
        if (--attackCd <= 0) {
            attackCd = 60;
            if (r.nextBoolean()) WorldEvents.meteors(world, hero.getBlockPos(), 2, 4);
            else markLightning(hero);
        }
        if (rewriteTicks % 100 == 0) {
            int left = (rewriteLen - rewriteTicks) / 20;
            hero.sendMessage(Text.literal("The Rewrite: " + left + " s").formatted(Formatting.DARK_PURPLE), true);
        }
        if (g != null) {
            EntityAttributeInstance scale = g.getAttributeInstance(SCALE);
            if (scale != null) scale.setBaseValue(4.0 - 3.0 * rewriteTicks / Math.max(1, rewriteLen));
        }
        if (rewriteTicks >= rewriteLen) {
            world.playSound(null, heart, SoundEvents.ENTITY_WITHER_DEATH, SoundCategory.HOSTILE, 2f, 0.5f);
            world.spawnParticles(ParticleTypes.EXPLOSION_EMITTER, heart.getX() + 0.5, heart.getY() + 1, heart.getZ() + 0.5, 3, 1, 1, 1, 0);
            title(hero, "IT KNEELS", "The server is yours to decide.");
            say(server, Characters.name("smith"), "...Enough. You win. Nobody has ever won.", Formatting.DARK_RED);
            finish(server, s);
        }
    }

    private static void spawnAdds(MinecraftServer server, ServerPlayerEntity hero, int n) {
        StoryState s = StoryState.get(server);
        for (int i = 0; i < n; i++) {
            double a = world.random.nextDouble() * Math.PI * 2;
            Vec3d at = Vec3d.ofBottomCenter(center).add(Math.cos(a) * 12, 0, Math.sin(a) * 12);
            FighterEntity f = new FighterEntity(ModEntities.FIGHTER, world);
            f.refreshPositionAndAngles(at.x, at.y, at.z, 0f, 0f);
            f.setup("seam_warden", "elite", i == 0 ? "sword_shield" : "sword", true, false, 3, 20, null, s);
            world.spawnEntity(f);
        }
    }

    private static void beam(Vec3d a, Vec3d b, net.minecraft.particle.ParticleEffect fx) {
        Vec3d d = b.subtract(a);
        int n = (int) (d.length() * 2);
        for (int i = 0; i <= n; i++) {
            Vec3d p = a.add(d.multiply(i / (double) n));
            world.spawnParticles(fx, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    private static void ring(Vec3d c, double r, net.minecraft.particle.ParticleEffect fx) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            world.spawnParticles(fx, c.x + Math.cos(a) * r, c.y + 0.1, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static final net.minecraft.registry.entry.RegistryEntry<net.minecraft.entity.attribute.EntityAttribute> SCALE =
            net.minecraft.entity.attribute.EntityAttributes.SCALE;
}
