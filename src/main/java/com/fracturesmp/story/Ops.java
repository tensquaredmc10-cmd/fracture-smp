package com.fracturesmp.story;

import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.item.LorePageItem;
import com.fracturesmp.item.Strikes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.List;
import java.util.UUID;

/**
 * Story operations. Examples: "flag:x", "unflag:x", "trust:ivy:+10", "fear:+5", "renown:-5", "crown:+10",
 * "kill:orrin", "spare:talon", "give:fracture:railgun", "give:minecraft:tnt*16", "take:fracture:railgun_part*3",
 * "msg:text", "weather:thunder", "bombard:16:12", "ending:ashes", "page:4", "despawn:kael".
 */
public final class Ops {
    private Ops() {}

    public static void run(MinecraftServer server, StoryState s, JsonArray ops) {
        for (JsonElement e : ops) run(server, s, e.getAsString());
    }

    public static void run(MinecraftServer server, StoryState s, List<String> ops) {
        for (String op : ops) run(server, s, op);
    }

    public static void run(MinecraftServer server, StoryState s, String op) {
        String[] p = op.split(":", 2);
        String key = p[0];
        String arg = p.length > 1 ? p[1] : "";
        ServerWorld world = server.getOverworld();
        switch (key) {
            case "flag" -> s.flags.add(arg);
            case "tradepost" -> com.fracturesmp.shop.Shops.tradingPost(server, s.places.get(arg));
            case "unflag" -> s.flags.remove(arg);
            case "trust" -> {
                String[] t = arg.split(":");
                s.addTrust(t[0], Integer.parseInt(t[1].replace("+", "")));
            }
            case "fear" -> s.fear = clamp(s.fear + Integer.parseInt(arg.replace("+", "")));
            case "renown" -> s.renown = clamp(s.renown + Integer.parseInt(arg.replace("+", "")));
            case "crown" -> s.crown = clamp(s.crown + Integer.parseInt(arg.replace("+", "")));
            case "kill" -> kill(server, s, arg);
            case "revive" -> revive(server, s, arg);
            case "spare" -> spare(server, s, arg, false);
            case "escape" -> spare(server, s, arg, true);
            case "despawn" -> despawn(server, s, arg);
            case "give" -> {
                ServerPlayerEntity hero = server.getPlayerManager().getPlayer(s.hero);
                if (hero != null) {
                    ItemStack stack = stack(arg);
                    if (!hero.giveItemStack(stack)) hero.dropItem(stack, false);
                }
            }
            case "take" -> {
                ServerPlayerEntity hero = server.getPlayerManager().getPlayer(s.hero);
                ItemStack want = stack(arg);
                if (hero != null) com.fracturesmp.item.Abilities.take(hero, want.getItem(), want.getCount());
            }
            case "page" -> s.flags.add("page_" + arg);
            case "msg" -> server.getPlayerManager().broadcast(Text.literal(arg).formatted(Formatting.GRAY, Formatting.ITALIC), false);
            case "server" -> server.getPlayerManager().broadcast(Text.literal("[Untraceable] ").formatted(Formatting.DARK_RED)
                    .append(Text.literal(arg).formatted(Formatting.RED)), false);
            case "weather" -> {
                switch (arg) {
                    case "thunder" -> world.setWeather(0, 20 * 600, true, true);
                    case "rain" -> world.setWeather(0, 20 * 600, true, false);
                    default -> world.setWeather(20 * 600, 0, false, false);
                }
            }
            case "bombard" -> {
                String[] b = arg.split(":");
                BlockPos c = StoryDirector.regionCenter(world, s);
                Strikes.bombard(world, c, Integer.parseInt(b[0]), b.length > 1 ? Integer.parseInt(b[1]) : 10);
            }
            case "ending" -> Endings.run(server, s, arg);
            case "tp" -> teleport(server, s, arg);
            case "quake" -> WorldEvents.quake(arg.isEmpty() ? 100 : Integer.parseInt(arg));
            case "eclipse" -> WorldEvents.eclipse(server, arg.isEmpty() ? 400 : Integer.parseInt(arg));
            case "meteors", "burn", "lightning" -> {
                // meteors:place:count   burn:place:radius   lightning:place:count  (place = a story place, or "hero")
                String[] a = arg.split(":");
                ServerPlayerEntityHolder h = ServerPlayerEntityHolder.of(server, s);
                BlockPos c = a[0].equals("hero") || !s.places.containsKey(a[0]) ? h.pos : s.places.get(a[0]);
                ServerWorld w = h.world;
                int n = a.length > 1 ? Integer.parseInt(a[1]) : 8;
                if (key.equals("meteors")) WorldEvents.meteors(w, c, n, 24);
                else if (key.equals("burn")) WorldEvents.burn(w, c, n, n * 2);
                else WorldEvents.lightning(w, c, n, 16);
            }
            case "removegiver" -> {
                UUID gid = s.givers.remove(arg);
                if (gid != null) {
                    Entity e = world.getEntity(gid);
                    if (e != null) e.discard();
                }
                s.flags.add("giver_" + arg + "_gone");
            }
            case "strike" -> {
                com.fracturesmp.world.Regions.Region r = com.fracturesmp.world.Regions.get(arg);
                if (r != null) {
                    BlockPos c = StoryDirector.ground(world, s.anchor.getX() + r.x(), s.anchor.getZ() + r.z(), 0);
                    Strikes.nuke(world, net.minecraft.util.math.Vec3d.ofCenter(c), null);
                    Strikes.nuke(world, net.minecraft.util.math.Vec3d.ofCenter(c.add(30, 0, 20)), null);
                    Strikes.nuke(world, net.minecraft.util.math.Vec3d.ofCenter(c.add(-30, 0, -20)), null);
                }
            }
            default -> com.fracturesmp.FractureMod.LOG.warn("Unknown story op: {}", op);
        }
        s.markDirty();
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }

    /** "fracture:lore_page#3", "minecraft:tnt*16" */
    public static ItemStack stack(String spec) {
        int count = 1;
        int page = -1;
        String id = spec;
        if (id.contains("*")) {
            count = Integer.parseInt(id.substring(id.indexOf('*') + 1));
            id = id.substring(0, id.indexOf('*'));
        }
        if (id.contains("#")) {
            page = Integer.parseInt(id.substring(id.indexOf('#') + 1));
            id = id.substring(0, id.indexOf('#'));
        }
        if (id.equals("fracture:lore_page") && page > 0) return LorePageItem.page(page);
        Item item = Registries.ITEM.get(Identifier.of(id));
        return new ItemStack(item, count);
    }

    /** tp:dim:place  - moves every player to a story place in another dimension (or back). */
    private static void teleport(MinecraftServer server, StoryState s, String arg) {
        if (StoryDirector.testing()) return;
        int i = arg.indexOf(':');
        if (i < 0) return;
        String dim = arg.substring(0, i), place = arg.substring(i + 1);
        net.minecraft.util.math.BlockPos at = s.places.get(place);
        if (at == null) return;
        ServerWorld w = Dims.world(server, dim);
        double x = at.getX() + 0.5, y = at.getY() + 0.1, z = at.getZ() + 0.5;
        for (net.minecraft.server.network.ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.teleport(w, x, y, z, java.util.Set.of(), p.getYaw(), p.getPitch(), true);
            p.fallDistance = 0;
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE, 100, 4));
        }
        w.playSound(null, x, y, z, net.minecraft.sound.SoundEvents.BLOCK_PORTAL_TRAVEL, net.minecraft.sound.SoundCategory.MASTER, 0.4f, 1.4f);
    }

    private static FighterEntity find(MinecraftServer server, StoryState s, String who) {
        UUID id = s.surrendered.get(who);
        if (id == null) id = s.npcs.get(who);
        if (id == null) return null;
        for (ServerWorld world : server.getWorlds()) { // story characters can be in any dimension
            Entity e = world.getEntity(id);
            if (e instanceof FighterEntity f) return f;
        }
        return null;
    }

    /** The Forge brings one fallen character back. Only once per playthrough. */
    private static void revive(MinecraftServer server, StoryState s, String who) {
        if (s.alive(who) || s.flags.contains("_forge_revived")) return;
        s.dead.remove(who);
        s.flags.add("_forge_revived");
        s.flags.add("revived_" + who);
        s.markDirty();
        server.getPlayerManager().broadcast(Text.literal("The anvil rings once. ").formatted(Formatting.GOLD)
                .append(Characters.styledName(who)).append(Text.literal(" is back.").formatted(Formatting.GOLD)), false);
        StoryDirector.ensureSpeaker(server, s, who);
        ServerPlayerEntity hero = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
        if (hero != null) {
            ServerWorld w = (ServerWorld) hero.getEntityWorld();
            w.playSound(null, hero.getX(), hero.getY(), hero.getZ(), SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 1.2f, 0.6f);
            w.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, hero.getX(), hero.getY() + 1, hero.getZ(), 80, 2, 1.5, 2, 0.4);
        }
        server.getPlayerManager().broadcast(Characters.styledName(who).append(Text.literal(": ...I was gone. I remember being gone. You brought me back.").formatted(Formatting.WHITE)), false);
    }

    private static void kill(MinecraftServer server, StoryState s, String who) {
        if (s.alive(who) && !Characters.generic(who)) {
            s.namedKills++;
            server.getPlayerManager().broadcast(Characters.styledName(who).append(Text.literal(" is dead. They will not come back.").formatted(Formatting.DARK_GRAY)), false);
        }
        s.dead.add(who);
        FighterEntity f = find(server, s, who);
        if (f != null) {
            f.surrendered = false;
            f.passive = false;
            f.kill((net.minecraft.server.world.ServerWorld) f.getEntityWorld());
        }
        s.surrendered.remove(who);
        s.npcs.remove(who);
    }

    private static void spare(MinecraftServer server, StoryState s, String who, boolean escape) {
        FighterEntity f = find(server, s, who);
        if (f != null) {
            ServerWorld w = server.getOverworld();
            w.spawnParticles(escape ? ParticleTypes.PORTAL : ParticleTypes.CLOUD, f.getX(), f.getY() + 1, f.getZ(), 40, 0.3, 0.6, 0.3, 0.05);
            f.discard();
        }
        s.surrendered.remove(who);
        s.npcs.remove(who);
    }

    private static void despawn(MinecraftServer server, StoryState s, String who) {
        spare(server, s, who, false);
    }

    /** Where the hero is (or spawn when nobody is online). */
    private record ServerPlayerEntityHolder(ServerWorld world, BlockPos pos) {
        static ServerPlayerEntityHolder of(MinecraftServer server, StoryState s) {
            net.minecraft.server.network.ServerPlayerEntity hero = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
            if (hero != null) return new ServerPlayerEntityHolder((ServerWorld) hero.getEntityWorld(), hero.getBlockPos());
            return new ServerPlayerEntityHolder(server.getOverworld(), s.anchor == null ? BlockPos.ORIGIN : s.anchor);
        }
    }
}
