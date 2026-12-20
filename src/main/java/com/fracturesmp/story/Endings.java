package com.fracturesmp.story;

import com.google.gson.JsonObject;
import net.minecraft.network.packet.s2c.play.SubtitleS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleFadeS2CPacket;
import net.minecraft.network.packet.s2c.play.TitleS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Plays an ending: title card, epilogue, final server message. */
public final class Endings {
    private Endings() {}

    public static void run(MinecraftServer server, StoryState s, String id) {
        if (s.finished) return;
        JsonObject e = StoryData.ending(id);
        String title = e == null ? id : Json.str(e, "title", id);
        s.ending = id;
        Battles.hideBar();
        com.fracturesmp.FractureMod.LOG.info("Ending reached: {} (arc {})", id, s.arc);
        s.finished = true;
        s.markDirty();
        if ("tyrant".equals(id) && tyrantShot(server, s)) {
            Cinema.after(() -> announce(server, s, id, e, title)); // the title card waits until the camera has pulled back
            return;
        }
        announce(server, s, id, e, title);
    }

    /**
     * The Tyrant's moment: a quiet close-up on you, then a slow pull-back and rise until you are small on the throne.
     * No text, no music cue: room to laugh.
     */
    private static boolean tyrantShot(MinecraftServer server, StoryState s) {
        ServerPlayerEntity hero = s.hero == null ? null : server.getPlayerManager().getPlayer(s.hero);
        if (hero == null) return false;
        float yaw = hero.getYaw() * (float) Math.PI / 180f;
        int fx = (int) Math.round(-Math.sin(yaw) * 3), fz = (int) Math.round(Math.cos(yaw) * 3); // in front of you, facing you
        if (fx == 0 && fz == 0) fz = 3;
        int bx = fx * 4, bz = fz * 4;
        JsonObject step = new JsonObject();
        com.google.gson.JsonArray shots = new com.google.gson.JsonArray();
        shots.add(shot(fx, 0, fz, fx, 0, fz, 0, 0, 0, 90)); // eye level, on your face
        shots.add(shot(fx, 0, fz, bx, 11, bz, 0, 0, 0, 160));
        step.add("shots", shots);
        Cinema.start(server, (net.minecraft.server.world.ServerWorld) hero.getEntityWorld(), s, hero, step);
        return Cinema.playing();
    }

    private static JsonObject shot(int fx, int fy, int fz, int tx, int ty, int tz, int lx, int ly, int lz, int ticks) {
        JsonObject o = new JsonObject();
        o.add("from", ints(fx, fy, fz));
        o.add("to", ints(tx, ty, tz));
        o.add("look", ints(lx, ly, lz));
        o.addProperty("ticks", ticks);
        return o;
    }

    private static com.google.gson.JsonArray ints(int... v) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (int i : v) a.add(i);
        return a;
    }

    private static void announce(MinecraftServer server, StoryState s, String id, JsonObject e, String title) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.networkHandler.sendPacket(new TitleFadeS2CPacket(20, 140, 40));
            p.networkHandler.sendPacket(new TitleS2CPacket(Text.literal(title).formatted(Formatting.GOLD)));
            p.networkHandler.sendPacket(new SubtitleS2CPacket(Text.literal("Ending " + Json.str(e, "number", "?") + " of " + StoryData.endings().size()).formatted(Formatting.GRAY)));
        }
        server.getPlayerManager().broadcast(Text.literal("========== " + title + " ==========").formatted(Formatting.GOLD, Formatting.BOLD), false);
        if (e != null) for (String line : Json.lines(e, "lines")) server.getPlayerManager().broadcast(Text.literal(fill(s, line)).formatted(Formatting.YELLOW), false);
        // whoever you brought back at the Forge is part of how it ends
        if (e != null && e.has("revived") && revived(s) != null)
            server.getPlayerManager().broadcast(Text.literal(fill(s, Json.str(e, "revived", ""))).formatted(Formatting.GOLD, Formatting.ITALIC), false);
        if ("fallen".equals(id)) recap(server, s);
        if (e != null && e.has("server")) server.getPlayerManager().broadcast(Text.literal("[Untraceable] " + fill(s, Json.str(e, "server", ""))).formatted(Formatting.DARK_RED), false);
        boolean seasonOne = e == null || Json.num(e, "season", 1) == 1;
        if (seasonOne && !"fallen".equals(id) && StoryData.arcCount() >= 14) {
            s.flags.add("_s2_pending");
            s.flags.add("s1_end_" + id);
            server.getPlayerManager().broadcast(Text.literal("Season 1 complete. But the server is not done with you...").formatted(Formatting.DARK_RED, Formatting.ITALIC), false);
        } else {
            server.getPlayerManager().broadcast(Text.literal("Your story is over. Run /fracture echo to begin again as an Echo.").formatted(Formatting.DARK_GRAY), false);
        }
        Echo.record(s);
    }

    /** The character the Forge brought back, if any. */
    public static String revived(StoryState s) {
        for (String f : s.flags) if (f.startsWith("revived_")) return f.substring(8);
        return null;
    }

    public static String fill(StoryState s, String text) {
        String r = revived(s);
        return text.replace("{revived}", r == null ? "them" : Characters.name(r));
    }

    private static void recap(MinecraftServer server, StoryState s) {
        String[] lines = {
                "You reached Arc " + s.arc + ".",
                "Named players killed by your hand: " + s.namedKills,
                "Characters dead: " + s.dead.size(),
                "Fear " + s.fear + "  Renown " + s.renown + "  Crown " + s.crown,
                "Secrets found: " + s.count("secret_") + "   Lore pages: " + s.count("page_") + "/" + StoryData.lore().size() + "   Vault keys: " + s.count("key_") + "/5"
        };
        for (String l : lines) server.getPlayerManager().broadcast(Text.literal("  " + l).formatted(Formatting.GRAY), false);
    }
}
