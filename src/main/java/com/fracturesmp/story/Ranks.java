package com.fracturesmp.story;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.entity.FighterEntity;
import net.minecraft.entity.Entity;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * The server's ranking system for players: Unranked -> LT5 ... HT1.
 * Rank points come from beating ranked fighters, winning wars and finishing arcs,
 * but the story caps how high you can climb, so HT1 is only reachable near the end.
 * The tag is a scoreboard team prefix, so it shows above your head and in the tab list.
 */
public final class Ranks {
    private Ranks() {}

    public static final String[] NAMES = {"Unranked", "LT5", "HT5", "LT4", "HT4", "LT3", "HT3", "LT2", "HT2", "LT1", "HT1"};
    private static final int[] NEED = {0, 15, 60, 150, 300, 500, 800, 1200, 1800, 2600, 3600};
    private static final Formatting[] COLOR = {Formatting.DARK_GRAY, Formatting.GRAY, Formatting.GRAY, Formatting.AQUA, Formatting.AQUA,
            Formatting.LIGHT_PURPLE, Formatting.LIGHT_PURPLE, Formatting.GOLD, Formatting.GOLD, Formatting.DARK_RED, Formatting.DARK_RED};

    /** Highest rank index the story allows at this arc. */
    static int cap(int arc) {
        if (arc <= 1) return 2;
        if (arc == 2) return 3;
        if (arc == 3) return 4;
        if (arc == 4) return 5;
        if (arc <= 6) return 6;
        if (arc <= 8) return 7;
        if (arc <= 10) return 8;
        if (arc == 11) return 9;
        return 10;
    }

    public static int rankOf(StoryState s, java.util.UUID id) {
        int pts = s.rankPoints.getOrDefault(id, 0);
        int r = 0;
        for (int i = NAMES.length - 1; i >= 0; i--) if (pts >= NEED[i]) { r = i; break; }
        return Math.min(r, Math.max(cap(s.arc), s.rankBest.getOrDefault(id, 0)));
    }

    public static void onKill(MinecraftServer server, FighterEntity f, Entity attacker) {
        if (!(attacker instanceof ServerPlayerEntity p) || !f.hostile) return;
        int pts = switch (f.tier) {
            case "champion", "netherite" -> Characters.generic(f.charId) ? 5 : 20;
            case "elite", "diamond" -> 2;
            default -> 1;
        };
        add(server, p, pts);
    }

    /** Wars and arcs reward everyone in the story. */
    public static void addAll(MinecraftServer server, int pts) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) add(server, p, pts);
    }

    public static void add(MinecraftServer server, ServerPlayerEntity p, int pts) {
        StoryState s = StoryState.get(server);
        int before = rankOf(s, NbtX.getUuid(p, ));
        s.rankPoints.merge(NbtX.getUuid(p, ), pts, Integer::sum);
        int after = rankOf(s, NbtX.getUuid(p, ));
        if (after > before) {
            s.rankBest.put(NbtX.getUuid(p, ), after);
            server.getPlayerManager().broadcast(Text.literal("[Untraceable] ").formatted(Formatting.DARK_RED)
                    .append(Text.literal(p.getName().getString() + " is now ").formatted(Formatting.RED))
                    .append(Text.literal(NAMES[after]).formatted(COLOR[after], Formatting.BOLD)), false);
            p.getEntityWorld().playSound(null, p.getBlockPos(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f, 1.2f);
        }
        s.markDirty();
        apply(server, p);
    }

    /** Puts the player on the scoreboard team for their rank (tag above head + tab list). */
    public static void apply(MinecraftServer server, ServerPlayerEntity p) {
        int r = rankOf(StoryState.get(server), NbtX.getUuid(p, ));
        Scoreboard sb = server.getScoreboard();
        String teamName = "utr_" + NAMES[r].toLowerCase();
        Team t = sb.getTeam(teamName);
        if (t == null) {
            t = sb.addTeam(teamName);
            t.setPrefix(Text.literal("[" + NAMES[r] + "] ").formatted(COLOR[r], Formatting.BOLD));
        }
        Team cur = sb.getScoreHolderTeam(p.getNameForScoreboard());
        if (cur != t) sb.addScoreHolderToTeam(p.getNameForScoreboard(), t);
    }

    public static String describe(StoryState s, ServerPlayerEntity p) {
        int r = rankOf(s, NbtX.getUuid(p, ));
        int pts = s.rankPoints.getOrDefault(NbtX.getUuid(p, ), 0);
        String next = r + 1 < NAMES.length ? " (next: " + NAMES[r + 1] + " at " + NEED[r + 1] + ")" : "";
        return NAMES[r] + ", " + pts + " rank points" + next;
    }
}
