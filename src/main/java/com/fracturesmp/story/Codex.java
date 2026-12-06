package com.fracturesmp.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Untraceable Codex: a book that writes itself. People you've met (with what you know of them, and who's dead),
 * places you've reached, every lore page you've found, your secrets and your standing.
 */
public final class Codex {
    private Codex() {}

    private static final Map<String, String> PLACES = Map.ofEntries(
            Map.entry("crossroads", "The Crossroads|Spawn. The Covenant's town, where every reset begins."),
            Map.entry("hamlets", "The Hamlets|Small villages along the roads. They pay whoever is strongest."),
            Map.entry("ironvale", "Ironvale|A fortress city of iron and stone. It takes what is left open."),
            Map.entry("sunreach", "Sunreach|A golden kingdom that pays better than Ironvale bleeds."),
            Map.entry("ashlands", "The Ashlands|Burnt country. Something happened here before you arrived."),
            Map.entry("undervault", "The Undervault|Vaults under the world. Locked for a reason."),
            Map.entry("fleet_haven", "Fleet Haven|The harbour of the server's only navy."),
            Map.entry("forge", "The Forge|Workshops of fire. They build what others only draw."),
            Map.entry("edge", "The Edge|Where the world stops. Or used to."),
            Map.entry("mandate", "The Mandate|Law, order, and someone deciding what those mean."),
            Map.entry("engine_waste", "The Hollow Waste|Ground that looks eaten."),
            Map.entry("@underworld_seen", "The Underworld|No sky, no wind. A world under the world."),
            Map.entry("@far_shore_seen", "The Far Shore|An island in the void, lit like a lighthouse."),
            Map.entry("outlands", "The Outlands|Where Reset #6 began. Everyone is new. Except you."),
            Map.entry("ledger", "The Ledger|A city of paper. Every name is written somewhere in it."),
            Map.entry("tide_courts", "The Tide Courts|A fleet that never docks, and a sea that talks."),
            Map.entry("ashborn", "The Ashborn Hills|They burn so something will notice them."),
            Map.entry("choir", "The Hollow Choir|A cathedral that sings to the dark."),
            Map.entry("seam", "The Seam|Where the world was never finished."));

    /** Pages of the book for the current story. */
    public static List<RawFilteredPair<Text>> pages(MinecraftServer server) {
        StoryState s = StoryState.get(server);
        List<String> lines = new ArrayList<>();
        List<RawFilteredPair<Text>> pages = new ArrayList<>();

        page(pages, Text.literal("THE UNTRACEABLE CODEX\n\n").formatted(Formatting.DARK_RED, Formatting.BOLD)
                .append(Text.literal("Reset #5\n").formatted(Formatting.BLACK))
                .append(Text.literal(s.started ? "Arc " + s.arc + "\n\n" : "Not started\n\n").formatted(Formatting.DARK_GRAY))
                .append(Text.literal("Fear " + s.fear + "\nRenown " + s.renown + "\nCrown " + s.crown + "\n\n").formatted(Formatting.DARK_GRAY))
                .append(Text.literal("Lore pages " + s.count("page_") + "/" + StoryData.lore().size() + "\nSecrets " + s.count("secret_")).formatted(Formatting.DARK_GRAY)));

        // people
        JsonObject chars = StoryData.characters();
        List<Text> people = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : chars.entrySet()) {
            JsonObject c = e.getValue().getAsJsonObject();
            String id = e.getKey();
            if (Json.bool(c, "generic", false) || !c.has("bio") || !s.flags.contains("met_" + id)) continue;
            boolean dead = s.dead.contains(id);
            people.add(Text.literal(Json.str(c, "name", id) + (dead ? " (dead)" : "") + "\n").formatted(dead ? Formatting.DARK_GRAY : Formatting.DARK_BLUE, Formatting.BOLD)
                    .append(Text.literal(Json.str(c, "bio", "") + "\n\n").formatted(Formatting.BLACK)));
        }
        if (!people.isEmpty()) {
            page(pages, Text.literal("PEOPLE\n\n").formatted(Formatting.DARK_RED, Formatting.BOLD)
                    .append(Text.literal("Everyone you've met, and what you know of them.").formatted(Formatting.DARK_GRAY)));
            packed(pages, people);
        }

        // places
        List<Text> places = new ArrayList<>();
        for (Map.Entry<String, String> e : PLACES.entrySet()) {
            String k = e.getKey();
            boolean known = k.startsWith("@") ? s.flags.contains(k.substring(1)) : s.regionsBuilt.contains(k);
            if (!known) continue;
            String[] v = e.getValue().split("\\|", 2);
            places.add(Text.literal(v[0] + "\n").formatted(Formatting.DARK_GREEN, Formatting.BOLD).append(Text.literal(v[1] + "\n\n").formatted(Formatting.BLACK)));
        }
        if (!places.isEmpty()) {
            page(pages, Text.literal("PLACES\n\n").formatted(Formatting.DARK_RED, Formatting.BOLD)
                    .append(Text.literal("Where the story has taken you.").formatted(Formatting.DARK_GRAY)));
            packed(pages, places);
        }

        // lore pages: each on its own page
        JsonObject lore = StoryData.lore();
        boolean any = false;
        for (int n = 1; n <= 30; n++) {
            if (!s.flags.contains("page_" + n) || !lore.has(String.valueOf(n))) continue;
            if (!any) {
                page(pages, Text.literal("LORE\n\n").formatted(Formatting.DARK_RED, Formatting.BOLD)
                        .append(Text.literal("Pages someone left behind.").formatted(Formatting.DARK_GRAY)));
                any = true;
            }
            StringBuilder b = new StringBuilder();
            for (JsonElement l : lore.getAsJsonArray(String.valueOf(n))) b.append(l.getAsString()).append("\n");
            for (String chunk : split(b.toString(), 230))
                page(pages, Text.literal("Page " + n + "\n").formatted(Formatting.DARK_PURPLE, Formatting.BOLD).append(Text.literal(chunk).formatted(Formatting.BLACK)));
        }

        // secrets
        List<Text> secrets = new ArrayList<>();
        for (String f : s.flags)
            if (f.startsWith("secret_")) {
                String n = f.substring(7).replace('_', ' ');
                secrets.add(Text.literal("- " + Character.toUpperCase(n.charAt(0)) + n.substring(1) + "\n").formatted(Formatting.GOLD));
            }
        if (!secrets.isEmpty()) {
            page(pages, Text.literal("SECRETS FOUND\n\n").formatted(Formatting.DARK_RED, Formatting.BOLD));
            packed(pages, secrets);
        }
        return pages;
    }

    private static void page(List<RawFilteredPair<Text>> pages, Text t) {
        pages.add(RawFilteredPair.of(t));
    }

    /** Pack entries onto pages (about 220 characters each). */
    private static void packed(List<RawFilteredPair<Text>> pages, List<Text> entries) {
        net.minecraft.text.MutableText cur = Text.empty();
        int len = 0;
        for (Text e : entries) {
            int l = e.getString().length();
            if (len > 0 && len + l > 220) {
                page(pages, cur);
                cur = Text.empty();
                len = 0;
            }
            cur.append(e);
            len += l;
        }
        if (len > 0) page(pages, cur);
    }

    private static List<String> split(String s, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : s.split(" ")) {
            if (cur.length() + word.length() + 1 > max) {
                out.add(cur.toString());
                cur = new StringBuilder();
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }
}
