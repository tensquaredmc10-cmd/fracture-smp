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

    /** Rank points for beating a fighter of each rank (index = rank). Skill counts, not gear. */
    private static final int[] KILL_POINTS = {0, 1, 1, 2, 3, 6, 10, 16, 25, 40, 80};

    public static void onKill(MinecraftServer server, FighterEntity f, Entity attacker) {
        if (!(attacker instanceof ServerPlayerEntity p) || !f.hostile) return;
        add(server, p, KILL_POINTS[Math.max(1, Math.min(10, f.rank))]);
    }

    public static Text tagText(int rank) {
        return tag(rank);
    }

    public static net.minecraft.text.MutableText tag(int rank) {
        int r = Math.max(1, Math.min(10, rank));
        return Text.literal("[" + NAMES[r] + "] ").formatted(COLOR[r], Formatting.BOLD);
    }

    /**
     * Fixed skill ranks for the story's characters (1 = LT5 ... 10 = HT1). Riven is the only HT1, and only once he
     * has adapted to everything (arc 12+). Characters not listed are solid but ordinary (HT4).
     */
    private static final java.util.Map<String, Integer> CHARACTER_RANK = java.util.Map.ofEntries(
            java.util.Map.entry("riven", 9), java.util.Map.entry("draxis", 8), java.util.Map.entry("corr", 7),
            java.util.Map.entry("sola", 6), java.util.Map.entry("kael", 6), java.util.Map.entry("mara", 6), java.util.Map.entry("wick", 6),
            java.util.Map.entry("silas", 5), java.util.Map.entry("brine", 5), java.util.Map.entry("hexel", 5), java.util.Map.entry("glitch", 5),
            java.util.Map.entry("talon", 4), java.util.Map.entry("orrin", 4), java.util.Map.entry("ivy", 4), java.util.Map.entry("tess", 4),
            java.util.Map.entry("quill", 4), java.util.Map.entry("bolt", 4), java.util.Map.entry("ember_a", 4), java.util.Map.entry("ember_b", 4),
            java.util.Map.entry("garrick", 3),
            java.util.Map.entry("varn", 5), java.util.Map.entry("forgekeeper", 7),
            java.util.Map.entry("wren", 5), java.util.Map.entry("hollis", 5), java.util.Map.entry("sallow", 6), java.util.Map.entry("neris", 6),
            java.util.Map.entry("kesh", 7), java.util.Map.entry("vey", 8), java.util.Map.entry("smith", 9));

    /**
     * The skill rank a fighter gets. Generic soldiers, bandits and raiders roll on a curve centred on HT5-LT4:
     * LT5 22%, HT5 34%, LT4 30%, HT4 12%, LT3 2%. Gear has nothing to do with it.
     */
    public static int fighterRank(String charId, int arc, net.minecraft.util.math.random.Random random) {
        if (!Characters.generic(charId)) {
            int r = CHARACTER_RANK.getOrDefault(charId, 4);
            // only one HT1 at a time: Riven at the end of Season 1, the Smith at the end of Season 2
            if ("riven".equals(charId) && arc >= 12 && arc <= 13) r = 10;
            if ("smith".equals(charId) && arc >= 20) r = 10;
            return r;
        }
        int roll = random.nextInt(100);
        if (roll < 22) return 1;
        if (roll < 56) return 2;
        if (roll < 86) return 3;
        if (roll < 98) return 4;
        return 5;
    }

    /** Wars and arcs reward everyone in the story. */
    public static void addAll(MinecraftServer server, int pts) {
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) add(server, p, pts);
    }

    public static void add(MinecraftServer server, ServerPlayerEntity p, int pts) {
        StoryState s = StoryState.get(server);
        int before = rankOf(s, p.getUuid());
        s.rankPoints.merge(p.getUuid(), pts, Integer::sum);
        int after = rankOf(s, p.getUuid());
        if (after > before) {
            s.rankBest.put(p.getUuid(), after);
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
        int r = rankOf(StoryState.get(server), p.getUuid());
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
        int r = rankOf(s, p.getUuid());
        int pts = s.rankPoints.getOrDefault(p.getUuid(), 0);
        String next = r + 1 < NAMES.length ? " (next: " + NAMES[r + 1] + " at " + NEED[r + 1] + ")" : "";
        return NAMES[r] + ", " + pts + " rank points" + next;
    }
}
