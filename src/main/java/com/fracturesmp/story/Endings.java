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
