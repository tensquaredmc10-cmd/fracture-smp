package com.fracturesmp.story;

import com.fracturesmp.entity.FighterEntity;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.WallSignBlock;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.entity.SignText;
import net.minecraft.block.enums.BlockFace;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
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
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Story missions that aren't straight fights:
 *  stealth - reach a spot without the patrolling guards seeing you; get seen and they all come for you
 *  escort  - keep someone alive while you lead them somewhere (ambush on the way)
 *  puzzle  - pull levers in the right order (the clue is in the story); too many mistakes sets off the alarm
 *  defend  - fortify a spot, then keep someone alive through timed waves
 *  chase   - catch someone before they get away down their route
 * Every mission ends in "pass" or "fail": it sets flag "<id>_ok" or "<id>_failed", runs the matching ops, and can jump
 * to "pass_goto" / "fail_goto". Later steps use those flags, so how you do changes the story.
 */
public final class Missions {
    private Missions() {}

    static final java.util.Set<String> TYPES = java.util.Set.of("stealth", "escort", "puzzle", "defend", "chase");
    private static final String TAG = "fracture_mission";

    /** The mission in progress (only one at a time: the story is linear). */
    private static final class M {
        String type;
        final List<UUID> actors = new ArrayList<>();   // guards, ambushers, waves
        UUID main;                                      // escorted / defended / chased person
        BlockPos center, goal;
        final List<BlockPos> levers = new ArrayList<>();
        final List<Boolean> leverOn = new ArrayList<>();
        final List<BlockPos> door = new ArrayList<>();
        final List<int[]> route = new ArrayList<>();
        double meter;
        int phase, ticks, progress, mistakes, waypoint, waveTimer, cdWeb, pearls;
        boolean spotted, ambushed, done, passed;
    }

    private static M m;
    static boolean autoPass = true;

    // ------------------------------------------------------------------ helpers

    private static BlockPos rel(ServerWorld w, BlockPos c, int[] a) {
        return StoryDirector.ground(w, c.getX() + a[0], c.getZ() + (a.length > 2 ? a[2] : a[1]), 0);
    }

    private static int[] xz(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        return a.size() >= 3 ? new int[]{a.get(0).getAsInt(), a.get(2).getAsInt()} : new int[]{a.get(0).getAsInt(), a.get(1).getAsInt()};
    }

    private static FighterEntity fighter(ServerWorld w, UUID id) {
        if (id == null) return null;
        Entity e = w.getEntity(id);
        return e instanceof FighterEntity f && f.isAlive() ? f : null;
    }

    private static FighterEntity spawn(ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject who, boolean hostile, Vec3d at, int nearY) {
        FighterEntity f = StoryDirector.spawnFighter(w, s, hero, Json.str(who, "char", "raider"), Json.str(who, "tier", "elite"),
                Json.str(who, "kit", "sword"), hostile, Json.bool(who, "yield", false), at, nearY);
        f.addCommandTag(TAG);
        return f;
    }

    private static void bar(ServerPlayerEntity hero, String text, Formatting color) {
        hero.sendMessage(Text.literal(text).formatted(color), true);
    }

    private static void say(ServerPlayerEntity hero, String text, Formatting color) {
        if (!text.isEmpty()) hero.sendMessage(Text.literal(text).formatted(color), false);
    }

    /** Clear any actors left over from a mission (a restart mid-mission). */
    private static void clearOld(ServerWorld w, BlockPos c) {
        for (FighterEntity f : w.getEntitiesByClass(FighterEntity.class, new net.minecraft.util.math.Box(c).expand(80),
                e -> e.getCommandTags().contains(TAG))) f.discard();
    }

    private static void finish(MinecraftServer server, ServerWorld w, StoryState s, JsonObject step, boolean pass) {
        String id = Json.str(step, "id", "mission");
        s.flags.add(id + (pass ? "_ok" : "_failed"));
        Ops.run(server, s, Json.arr(step, pass ? "pass" : "fail"));
        m.done = true;
        m.passed = pass;
        for (UUID a : m.actors) {
            FighterEntity f = fighter(w, a);
            if (f != null && !s.fightHostiles.contains(a)) f.discard();
        }
        FighterEntity main = fighter(w, m.main);
        if (main != null && (Characters.generic(main.charId) || Json.bool(step, "despawn", true))) {
            w.spawnParticles(ParticleTypes.POOF, main.getX(), main.getY() + 1, main.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            main.discard();
        }
        for (BlockPos p : m.door) w.setBlockState(p, Blocks.AIR.getDefaultState());
    }

    private static Integer result(StoryState s, JsonObject step) {
        String target = Json.str(step, m.passed ? "pass_goto" : "fail_goto", "");
        m = null;
        return target.isEmpty() ? -1 : StoryData.label(s.arc, target);
    }

    // ------------------------------------------------------------------ enter

    public static void enter(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, String type) {
        BlockPos c = StoryDirector.resolve(w, s, step, hero);
        clearOld(w, c);
        m = new M();
        m.type = type;
        m.center = c;
        switch (type) {
            case "stealth" -> {
                m.goal = rel(w, c, Json.ints(step, "goal", 0, 0, 20));
                for (JsonElement e : Json.arr(step, "guards")) {
                    JsonObject g = e.getAsJsonObject();
                    int[] at = Json.ints(g, "at", 0, 0, 0);
                    FighterEntity f = spawn(w, s, hero, g, true, new Vec3d(c.getX() + at[0] + 0.5, 0, c.getZ() + at[2] + 0.5), c.getY());
                    f.passive = true;
                    f.scripted = true;
                    m.actors.add(f.getUuid());
                    List<int[]> r = new ArrayList<>();
                    for (JsonElement p : Json.arr(g, "route")) r.add(xz(p));
                    if (r.isEmpty()) r.add(new int[]{at[0], at[2]});
                    ROUTES.put(f.getUuid(), r);
                }
                say(hero, Json.str(step, "hint", "Get there without being seen. Crouch and stay out of their sight."), Formatting.GOLD);
            }
            case "escort" -> {
                // from where you are now to a story place (or an offset from the step's spot)
                m.center = hero.getBlockPos();
                String to = Json.str(step, "to_place", "");
                m.goal = !to.isEmpty() && s.places.containsKey(to) ? s.places.get(to) : rel(w, c, Json.ints(step, "to", 0, 0, 40));
                JsonObject who = new JsonObject();
                who.addProperty("char", Json.str(step, "char", "citizen_a"));
                who.addProperty("tier", "grunt");
                FighterEntity f = spawn(w, s, hero, who, false, new Vec3d(hero.getX() + 1.5, 0, hero.getZ() + 1.5), (int) hero.getY());
                f.passive = false;
                f.scripted = true;
                f.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                f.equipStack(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 600, 0, false, false));
                f.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 600, 0, false, false));
                m.main = f.getUuid();
                say(hero, Json.str(step, "hint", "Get " + Characters.name(f.charId) + " to safety. Stay close."), Formatting.GOLD);
            }
            case "puzzle" -> {
                List<String> symbols = new ArrayList<>();
                for (JsonElement e : Json.arr(step, "symbols")) symbols.add(e.getAsString());
                if (symbols.isEmpty()) symbols = List.of("Sun", "Moon", "Star", "Tide");
                int n = symbols.size();
                // a stone wall with a lever and a sign for each symbol, and an iron gate in front of the goal
                for (int i = 0; i < n; i++) {
                    BlockPos back = c.add(i * 2 - (n - 1), 1, -1);
                    for (int y = 0; y <= 2; y++) w.setBlockState(back.add(0, y - 1, 0), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
                    if (i < n - 1) for (int y = 0; y <= 2; y++) w.setBlockState(back.add(1, y - 1, 0), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
                    BlockPos lever = back.south();
                    w.setBlockState(lever, Blocks.LEVER.getDefaultState().with(LeverBlock.FACE, BlockFace.WALL)
                            .with(LeverBlock.FACING, Direction.SOUTH).with(LeverBlock.POWERED, false));
                    BlockPos sign = back.up().south();
                    w.setBlockState(sign, Blocks.DARK_OAK_WALL_SIGN.getDefaultState().with(WallSignBlock.FACING, Direction.SOUTH));
                    if (w.getBlockEntity(sign) instanceof SignBlockEntity be) {
                        be.setText(new SignText().withMessage(1, Text.literal(symbols.get(i))).withGlowing(true), true);
                        be.markDirty();
                    }
                    m.levers.add(lever);
                    m.leverOn.add(false);
                }
                int[] d = Json.ints(step, "door", 0, 0, -2);
                BlockPos door = c.add(d[0], 1, d[2]);
                for (int dx = -1; dx <= 1; dx++) for (int y = 0; y < 3; y++) {
                    BlockPos p = door.add(dx, y, 0);
                    if (w.getBlockState(p).isAir() || !Json.bool(step, "keep_blocks", false)) {
                        w.setBlockState(p, Blocks.IRON_BARS.getDefaultState());
                        m.door.add(p);
                    }
                }
                ORDER.clear();
                for (JsonElement e : Json.arr(step, "order")) {
                    int k = symbols.indexOf(e.getAsString());
                    if (k >= 0) ORDER.add(k);
                }
                if (ORDER.isEmpty()) for (int i = 0; i < n; i++) ORDER.add(i);
                for (String l : Json.lines(step, "clue")) say(hero, l, Formatting.AQUA);
                say(hero, Json.str(step, "hint", "Pull the levers in the right order."), Formatting.GOLD);
            }
            case "defend" -> {
                JsonObject who = new JsonObject();
                who.addProperty("char", Json.str(step, "char", "citizen_a"));
                who.addProperty("tier", "grunt");
                int[] at = Json.ints(step, "core", 0, 0, 0);
                FighterEntity f = spawn(w, s, hero, who, false, new Vec3d(c.getX() + at[0] + 0.5, 0, c.getZ() + at[2] + 0.5), c.getY());
                f.setAiDisabled(true);
                f.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 900, 0, false, false));
                f.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 900, 0, false, false));
                m.main = f.getUuid();
                m.phase = 0;
                for (JsonElement e : Json.arr(step, "give")) {
                    ItemStack st = Ops.stack(e.getAsString());
                    hero.getInventory().offerOrDrop(st);
                }
                say(hero, Json.str(step, "hint", "Fortify before they arrive. Then keep " + Characters.name(f.charId) + " alive."), Formatting.GOLD);
            }
            case "chase" -> {
                JsonObject who = new JsonObject();
                who.addProperty("char", Json.str(step, "char", "raider"));
                who.addProperty("tier", "grunt");
                for (JsonElement p : Json.arr(step, "route")) m.route.add(xz(p));
                if (m.route.isEmpty()) m.route.add(new int[]{0, 60});
                Vec3d start = new Vec3d(hero.getX() + 9, 0, hero.getZ());
                FighterEntity f = spawn(w, s, hero, who, false, start, (int) hero.getY());
                f.passive = true;
                f.scripted = true;
                f.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 600, 0, false, false));
                m.main = f.getUuid();
                m.pearls = Json.num(step, "pearls", 1);
                say(hero, Json.str(step, "hint", "Catch " + Characters.name(f.charId) + " before they get away!"), Formatting.GOLD);
            }
            default -> {
            }
        }
    }

    private static final java.util.Map<UUID, List<int[]>> ROUTES = new java.util.HashMap<>();
    private static final java.util.Map<UUID, Integer> ROUTE_AT = new java.util.HashMap<>();
    private static final List<Integer> ORDER = new ArrayList<>();

    // ------------------------------------------------------------------ update

    /** @return null to keep going, or the next step index (-1 = next). */
    public static Integer update(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step, String type) {
        if (m == null || !type.equals(m.type)) enter(server, w, s, hero, step, type); // restarted mid-mission
        m.ticks++;
        if (m.done) {
            if (!m.spotted) return result(s, step);
            // seen in a stealth mission: the guards come for you, beat them first
            s.fightHostiles.removeIf(id -> fighter(w, id) == null || fighter(w, id).surrendered);
            StoryDirector.keepFightFindable(w, s, hero);
            if (!s.fightHostiles.isEmpty()) {
                if (m.ticks % 60 == 0) bar(hero, "Enemies remaining: " + s.fightHostiles.size(), Formatting.RED);
                return null;
            }
            return result(s, step);
        }
        if (StoryDirector.autopilot > 0) {
            finish(server, w, s, step, StoryDirector.autopilot == 1);
            m.spotted = false;
            return result(s, step);
        }
        return switch (type) {
            case "stealth" -> stealth(server, w, s, hero, step);
            case "escort" -> escort(server, w, s, hero, step);
            case "puzzle" -> puzzle(server, w, s, hero, step);
            case "defend" -> defend(server, w, s, hero, step);
            case "chase" -> chase(server, w, s, hero, step);
            default -> -1;
        };
    }

    private static Integer stealth(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        double sight = Json.num(step, "sight", 14);
        boolean seenNow = false;
        for (UUID id : m.actors) {
            FighterEntity g = fighter(w, id);
            if (g == null) continue;
            // walk the patrol route
            List<int[]> r = ROUTES.get(id);
            if (r != null && g.getNavigation().isIdle() && m.ticks % 10 == 0) {
                int k = (ROUTE_AT.getOrDefault(id, -1) + 1) % r.size();
                ROUTE_AT.put(id, k);
                BlockPos p = StoryDirector.ground(w, m.center.getX() + r.get(k)[0], m.center.getZ() + r.get(k)[1], 0);
                g.getNavigation().startMovingTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0.55);
            }
            if (g.alerted) { m.meter = 100; break; } // you hit one: everyone knows
            double d = Math.sqrt(g.squaredDistanceTo(hero));
            if (d > sight) continue;
            Vec3d look = g.getRotationVector().multiply(1, 0, 1);
            Vec3d to = new Vec3d(hero.getX() - g.getX(), 0, hero.getZ() - g.getZ());
            boolean inFront = look.lengthSquared() < 1e-4 || to.lengthSquared() < 1e-4 || look.normalize().dotProduct(to.normalize()) > 0.35;
            if (d < 2.2) inFront = true; // bumped into
            if (!inFront || !g.canSee(hero)) continue;
            double gain = (hero.isSneaking() ? 0.9 : 2.6) * (d < 5 ? 3 : d < 9 ? 1.6 : 1);
            if (w.getLightLevel(hero.getBlockPos()) < 7) gain *= 0.5;
            m.meter += gain;
            seenNow = true;
            g.getLookControl().lookAt(hero, 20f, 20f);
        }
        if (!seenNow) m.meter = Math.max(0, m.meter - 0.6);
        if (m.meter >= 100) {
            m.spotted = true;
            w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 1f, 1.3f);
            say(hero, Json.str(step, "spotted", "You've been spotted!"), Formatting.RED);
            for (UUID id : m.actors) {
                FighterEntity g = fighter(w, id);
                if (g == null) continue;
                g.passive = false;
                g.scripted = false;
                g.setTarget(hero);
                s.fightHostiles.add(id);
            }
            finish(server, w, s, step, false);
            return null;
        }
        double gd = Math.sqrt(hero.squaredDistanceTo(Vec3d.ofBottomCenter(m.goal)));
        if (m.ticks % 20 == 0) w.spawnParticles(ParticleTypes.END_ROD, m.goal.getX() + 0.5, m.goal.getY() + 1.2, m.goal.getZ() + 0.5, 6, 0.3, 0.6, 0.3, 0.01);
        if (m.ticks % 5 == 0) {
            int pct = (int) Math.min(99, m.meter);
            bar(hero, (pct == 0 ? "Unseen" : "Being noticed: " + pct + "%") + "   ·   goal " + (int) gd + " blocks", pct == 0 ? Formatting.GREEN : pct < 60 ? Formatting.YELLOW : Formatting.RED);
        }
        if (gd <= Json.num(step, "radius", 3)) {
            say(hero, Json.str(step, "success", "You made it without being seen."), Formatting.GREEN);
            finish(server, w, s, step, true);
            return result(s, step);
        }
        return null;
    }

    private static Integer escort(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        FighterEntity e = fighter(w, m.main);
        if (e == null) {
            say(hero, Json.str(step, "lost", "You lost them."), Formatting.RED);
            finish(server, w, s, step, false);
            return result(s, step);
        }
        double d = Math.sqrt(e.squaredDistanceTo(hero));
        if (m.ticks % 10 == 0) {
            if (d > 3.5) { e.setSprinting(d > 8); e.getNavigation().startMovingTo(hero, d > 8 ? 1.15 : 0.9); }
            else e.getNavigation().stop();
        }
        if (d > 48 && m.ticks % 20 == 0) e.requestTeleport(hero.getX() + 1, hero.getY(), hero.getZ() + 1); // never left behind for good
        Vec3d start = Vec3d.ofBottomCenter(m.center), goal = Vec3d.ofBottomCenter(m.goal);
        double total = Math.max(1, Math.sqrt(start.squaredDistanceTo(goal)));
        double left = Math.sqrt(new Vec3d(e.getX(), e.getY(), e.getZ()).squaredDistanceTo(goal));
        if (!m.ambushed && left < total * Json.num(step, "ambush_at", 55) / 100.0) {
            m.ambushed = true;
            say(hero, Json.str(step, "ambush_text", "Ambush!"), Formatting.RED);
            w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 0.9f, 1.1f);
            int i = 0;
            for (JsonElement el : Json.arr(step, "ambush")) {
                JsonObject a = el.getAsJsonObject();
                if (!Conditions.test(s, Json.str(a, "if", "true"))) continue;
                for (int k = 0; k < Json.num(a, "count", 1); k++, i++) {
                    double ang = i * 1.3;
                    FighterEntity f = spawn(w, s, hero, a, true, new Vec3d(e.getX() + Math.cos(ang) * 12, 0, e.getZ() + Math.sin(ang) * 12), (int) e.getY());
                    f.setTarget(e);
                    m.actors.add(f.getUuid());
                }
            }
        }
        // ambushers go for the one you're protecting unless you're right on top of them
        if (m.ticks % 20 == 0) for (UUID id : m.actors) {
            FighterEntity f = fighter(w, id);
            if (f != null && f.squaredDistanceTo(hero) > 25) f.setTarget(e);
        }
        if (m.ticks % 20 == 0) w.spawnParticles(ParticleTypes.END_ROD, goal.x, goal.y + 1.2, goal.z, 6, 0.3, 0.6, 0.3, 0.01);
        if (m.ticks % 10 == 0) bar(hero, Characters.name(e.charId) + ": " + (int) Math.ceil(e.getHealth() / 2) + " hearts   ·   " + (int) left + " blocks to go", Formatting.GOLD);
        if (left <= Json.num(step, "radius", 4)) {
            say(hero, Json.str(step, "success", "They made it."), Formatting.GREEN);
            finish(server, w, s, step, true);
            return result(s, step);
        }
        return null;
    }

    private static Integer puzzle(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        int max = Json.num(step, "mistakes", 3);
        for (int i = 0; i < m.levers.size(); i++) {
            BlockState st = w.getBlockState(m.levers.get(i));
            if (!st.isOf(Blocks.LEVER)) continue;
            boolean on = st.get(LeverBlock.POWERED);
            boolean was = m.leverOn.get(i);
            m.leverOn.set(i, on);
            if (!on || was) continue;
            if (m.progress < ORDER.size() && ORDER.get(m.progress) == i) {
                m.progress++;
                w.playSound(null, m.levers.get(i), SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), SoundCategory.BLOCKS, 1f, 0.8f + m.progress * 0.15f);
            } else {
                m.mistakes++;
                m.progress = 0;
                w.playSound(null, m.levers.get(i), SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(), SoundCategory.BLOCKS, 1.2f, 0.5f);
                for (int k = 0; k < m.levers.size(); k++) {
                    BlockState ls = w.getBlockState(m.levers.get(k));
                    if (ls.isOf(Blocks.LEVER)) w.setBlockState(m.levers.get(k), ls.with(LeverBlock.POWERED, false));
                    m.leverOn.set(k, false);
                }
                if (m.mistakes >= max) {
                    say(hero, Json.str(step, "alarm", "Wrong again. Somewhere, an alarm starts ringing."), Formatting.RED);
                    finish(server, w, s, step, false);
                    return result(s, step);
                }
                say(hero, "Wrong order. The levers snap back. (" + (max - m.mistakes) + " tries left)", Formatting.RED);
                break;
            }
        }
        if (m.ticks % 20 == 0) bar(hero, Json.str(step, "hint", "Pull the levers in the right order.") + "  (" + m.progress + "/" + ORDER.size() + ")", Formatting.GOLD);
        if (m.progress >= ORDER.size()) {
            w.playSound(null, m.center, SoundEvents.BLOCK_IRON_DOOR_OPEN, SoundCategory.BLOCKS, 1.5f, 0.6f);
            say(hero, Json.str(step, "success", "Something heavy unlocks."), Formatting.GREEN);
            finish(server, w, s, step, true);
            return result(s, step);
        }
        return null;
    }

    private static Integer defend(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        FighterEntity core = fighter(w, m.main);
        if (core == null) {
            say(hero, Json.str(step, "lost", "They fell. It's over."), Formatting.RED);
            finish(server, w, s, step, false);
            return result(s, step);
        }
        int prep = Json.num(step, "prep", 45) * 20, len = Json.num(step, "seconds", 120) * 20;
        if (m.phase == 0) {
            int left = (prep - m.ticks) / 20;
            if (m.ticks % 10 == 0) bar(hero, "Fortify! They arrive in " + Math.max(0, left) + " s", Formatting.YELLOW);
            if (m.ticks >= prep) {
                m.phase = 1;
                m.ticks = 0;
                m.waveTimer = 0;
                say(hero, Json.str(step, "start", "Here they come!"), Formatting.RED);
                w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.EVENT_RAID_HORN.value(), SoundCategory.HOSTILE, 1f, 1f);
            }
            return null;
        }
        if (--m.waveTimer <= 0) {
            m.waveTimer = Json.num(step, "every", 20) * 20;
            int i = 0;
            double base = w.random.nextDouble() * Math.PI * 2;
            for (JsonElement el : Json.arr(step, "waves")) {
                JsonObject a = el.getAsJsonObject();
                for (int k = 0; k < Json.num(a, "count", 1); k++, i++) {
                    double ang = base + i * 0.5;
                    FighterEntity f = spawn(w, s, hero, a, true, new Vec3d(core.getX() + Math.cos(ang) * 18, 0, core.getZ() + Math.sin(ang) * 18), (int) core.getY());
                    f.setTarget(core);
                    m.actors.add(f.getUuid());
                }
            }
        }
        if (m.ticks % 20 == 0) for (UUID id : m.actors) {
            FighterEntity f = fighter(w, id);
            if (f != null && f.squaredDistanceTo(hero) > 36) f.setTarget(core);
        }
        int left = (len - m.ticks) / 20;
        if (m.ticks % 10 == 0) bar(hero, Characters.name(core.charId) + ": " + (int) Math.ceil(core.getHealth() / 2) + " hearts   ·   hold for " + Math.max(0, left) + " s", Formatting.GOLD);
        if (m.ticks >= len) {
            say(hero, Json.str(step, "success", "They break and run. You held."), Formatting.GREEN);
            finish(server, w, s, step, true);
            return result(s, step);
        }
        return null;
    }

    private static Integer chase(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        FighterEntity r = fighter(w, m.main);
        if (r == null) {
            finish(server, w, s, step, false);
            return result(s, step);
        }
        double d = Math.sqrt(r.squaredDistanceTo(hero));
        if (d <= Json.num(step, "radius", 2) + 0.5 || r.alerted) {
            r.getNavigation().stop();
            say(hero, Json.str(step, "success", "Got them!"), Formatting.GREEN);
            finish(server, w, s, step, true);
            return result(s, step);
        }
        int[] wp = m.route.get(Math.min(m.waypoint, m.route.size() - 1));
        BlockPos target = StoryDirector.ground(w, m.center.getX() + wp[0], m.center.getZ() + wp[1], 0);
        double tw = Math.sqrt(r.squaredDistanceTo(Vec3d.ofBottomCenter(target)));
        if (tw < 2.5) {
            m.waypoint++;
            if (m.waypoint >= m.route.size()) {
                say(hero, Json.str(step, "escaped", "They got away."), Formatting.RED);
                finish(server, w, s, step, false);
                return result(s, step);
            }
        }
        // a head start: it waits for you to get close, then runs at nearly your speed
        if (m.phase == 0 && d < 14) m.phase = 1;
        if (m.phase == 1 && m.ticks % 5 == 0) {
            r.setSprinting(true);
            double speed = d < 6 ? 1.2 : d > 24 ? 0.85 : 1.08;
            r.getNavigation().startMovingTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, speed);
        }
        // tricks: a cobweb behind it when you're close, a pearl to break away once
        if (m.cdWeb > 0) m.cdWeb--;
        if (m.phase == 1 && d < 7 && m.cdWeb <= 0) {
            m.cdWeb = 140;
            BlockPos behind = BlockPos.ofFloored(r.getX() + (hero.getX() - r.getX()) * 0.3, r.getY(), r.getZ() + (hero.getZ() - r.getZ()) * 0.3);
            if (w.getBlockState(behind).isAir()) com.fracturesmp.entity.BotLife.placeTemp(r, w, behind, Blocks.COBWEB, 100);
        }
        if (m.phase == 1 && d < 3.5 && m.pearls > 0) {
            m.pearls--;
            Vec3d dir = Vec3d.ofBottomCenter(target).subtract(r.getX(), r.getY(), r.getZ()).multiply(1, 0, 1);
            if (dir.lengthSquared() > 1e-4) {
                Vec3d to = new Vec3d(r.getX(), r.getY(), r.getZ()).add(dir.normalize().multiply(Math.min(10, tw)));
                Vec3d land = StoryDirector.placeOn(w, to, (int) r.getY());
                w.playSound(null, r.getX(), r.getY(), r.getZ(), SoundEvents.ENTITY_ENDER_PEARL_THROW, SoundCategory.HOSTILE, 1f, 1f);
                r.requestTeleport(land.x, land.y, land.z);
            }
        }
        int limit = Json.num(step, "seconds", 120) * 20;
        if (m.ticks >= limit) {
            say(hero, Json.str(step, "escaped", "They got away."), Formatting.RED);
            finish(server, w, s, step, false);
            return result(s, step);
        }
        if (m.ticks % 5 == 0) bar(hero, "Catch " + Characters.name(r.charId) + ": " + (int) d + " blocks   ·   " + Math.max(0, (limit - m.ticks) / 20) + " s", d < 8 ? Formatting.GREEN : Formatting.GOLD);
        return null;
    }
}
