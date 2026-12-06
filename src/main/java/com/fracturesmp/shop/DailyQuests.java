package com.fracturesmp.shop;

import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.story.StoryState;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Juno's notice board at the Crossroads market: three small jobs every Minecraft day, paid mostly in iron
 * (so the weekly sixteen-iron tax is never out of reach). Talk to Juno to see the board and hand jobs in.
 */
public final class DailyQuests {
    private DailyQuests() {}

    private record Task(String text, Item item, int count, int kills, int iron, int emeralds, Item bonus, int bonusCount) {}

    private static final List<Task> POOL = List.of(
            new Task("Bring 32 cobblestone for the wall repairs", Items.COBBLESTONE, 32, 0, 4, 0, null, 0),
            new Task("Bring 16 wheat for the bakery", Items.WHEAT, 16, 0, 5, 0, Items.BREAD, 4),
            new Task("Bring 12 logs for the market stalls", Items.OAK_LOG, 12, 0, 4, 1, null, 0),
            new Task("Bring 10 sugar cane for the paper mill", Items.SUGAR_CANE, 10, 0, 3, 2, null, 0),
            new Task("Bring 24 sand for the glassblower", Items.SAND, 24, 0, 4, 1, null, 0),
            new Task("Bring 16 coal for the forges", Items.COAL, 16, 0, 6, 0, null, 0),
            new Task("Bring 8 bones for the farmers", Items.BONE, 8, 0, 5, 0, Items.BONE_MEAL, 8),
            new Task("Bring 6 leather for the saddler", Items.LEATHER, 6, 0, 5, 1, null, 0),
            new Task("Bring 16 bread for the guards", Items.BREAD, 16, 0, 6, 0, null, 0),
            new Task("Bring 20 carrots for the stables", Items.CARROT, 20, 0, 5, 0, Items.GOLDEN_CARROT, 2),
            new Task("Bring 20 potatoes for the soup kitchen", Items.POTATO, 20, 0, 5, 0, Items.BAKED_POTATO, 6),
            new Task("Bring 8 string for the bowyer", Items.STRING, 8, 0, 5, 0, Items.ARROW, 16),
            new Task("Bring 3 gold ingots for the jeweller", Items.GOLD_INGOT, 3, 0, 6, 1, null, 0),
            new Task("Bring 16 raw iron for the smelter", Items.RAW_IRON, 16, 0, 14, 0, null, 0),
            new Task("Bring 4 gunpowder for the quarry", Items.GUNPOWDER, 4, 0, 6, 2, null, 0),
            new Task("Defeat 1 hostile fighter", null, 0, 1, 5, 1, null, 0),
            new Task("Defeat 3 hostile fighters", null, 0, 3, 10, 3, Items.GOLDEN_APPLE, 1),
            new Task("Defeat 5 hostile fighters", null, 0, 5, 16, 5, Items.GOLDEN_APPLE, 2));

    public static int day(MinecraftServer server) {
        return (int) (server.getOverworld().getTimeOfDay() / 24000L);
    }

    private static List<Integer> today(int day) {
        Random r = new Random(day * 7919L + 31);
        List<Integer> picks = new ArrayList<>();
        boolean fight = false;
        while (picks.size() < 3) {
            int i = r.nextInt(POOL.size());
            if (picks.contains(i)) continue;
            if (POOL.get(i).kills > 0) {
                if (fight) continue; // at most one fighting job a day
                fight = true;
            }
            picks.add(i);
        }
        return picks;
    }

    /** A hostile fighter died to a player: counts for today's fighting job. */
    public static void onKill(MinecraftServer server) {
        StoryState s = StoryState.get(server);
        int d = day(server);
        int n = kills(s, d);
        s.flags.remove("_dk:" + d + ":" + n);
        s.flags.add("_dk:" + d + ":" + (n + 1));
        s.markDirty();
    }

    private static int kills(StoryState s, int d) {
        String prefix = "_dk:" + d + ":";
        for (String f : s.flags) if (f.startsWith(prefix)) return Integer.parseInt(f.substring(prefix.length()));
        return 0;
    }

    /** Talking to Juno: hand in whatever is finished, then show the board. */
    public static void talk(ServerPlayerEntity p, FighterEntity npc) {
        MinecraftServer server = p.getEntityWorld().getServer();
        StoryState s = StoryState.get(server);
        int d = day(server);
        s.flags.removeIf(f -> (f.startsWith("_daily:") || f.startsWith("_dk:")) && !f.startsWith("_daily:" + d + ":") && !f.startsWith("_dk:" + d + ":"));
        List<Integer> jobs = today(d);
        int kills = kills(s, d);
        p.sendMessage(Text.literal("— Juno's Notice Board, day " + (d + 1) + " —").formatted(Formatting.GOLD), false);
        for (int i = 0; i < jobs.size(); i++) {
            Task t = POOL.get(jobs.get(i));
            String key = "_daily:" + d + ":" + i;
            boolean done = s.flags.contains(key);
            if (!done) {
                boolean ready = t.kills > 0 ? kills >= t.kills : count(p.getInventory(), t.item) >= t.count;
                if (ready) {
                    if (t.item != null) take(p.getInventory(), t.item, t.count);
                    pay(p, t);
                    s.flags.add(key);
                    s.markDirty();
                    done = true;
                    p.getEntityWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_VILLAGER_YES, SoundCategory.NEUTRAL, 0.8f, 1f);
                    p.sendMessage(Text.literal("  Paid: " + t.text + "  (+" + rewardText(t) + ")").formatted(Formatting.GREEN), false);
                    continue;
                }
            }
            String progress = t.kills > 0 ? " (" + Math.min(kills, t.kills) + "/" + t.kills + ")"
                    : " (" + Math.min(count(p.getInventory(), t.item), t.count) + "/" + t.count + " on you)";
            p.sendMessage(Text.literal((done ? "  [✔] " : "  [ ] ") + t.text + (done ? "" : progress) + "  →  " + rewardText(t))
                    .formatted(done ? Formatting.DARK_GRAY : Formatting.WHITE), false);
        }
        p.sendMessage(Text.literal("New jobs every sunrise. Bring the goods and talk to me to get paid.").formatted(Formatting.GRAY), false);
    }

    private static String rewardText(Task t) {
        String r = t.iron + " iron";
        if (t.emeralds > 0) r += ", " + t.emeralds + " emerald" + (t.emeralds > 1 ? "s" : "");
        if (t.bonus != null) r += ", " + t.bonusCount + " " + Registries.ITEM.getId(t.bonus).getPath().replace('_', ' ');
        return r;
    }

    private static void pay(ServerPlayerEntity p, Task t) {
        p.getInventory().offerOrDrop(new ItemStack(Items.IRON_INGOT, t.iron));
        if (t.emeralds > 0) p.getInventory().offerOrDrop(new ItemStack(Items.EMERALD, t.emeralds));
        if (t.bonus != null) p.getInventory().offerOrDrop(new ItemStack(t.bonus, t.bonusCount));
    }

    /** "Logs" accepts any kind of log. */
    private static boolean matches(ItemStack st, Item item) {
        return item == Items.OAK_LOG ? st.isIn(net.minecraft.registry.tag.ItemTags.LOGS) : st.isOf(item);
    }

    private static int count(PlayerInventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.size(); i++) if (matches(inv.getStack(i), item)) n += inv.getStack(i).getCount();
        return n;
    }

    private static void take(PlayerInventory inv, Item item, int count) {
        for (int i = 0; i < inv.size() && count > 0; i++) {
            ItemStack st = inv.getStack(i);
            if (!matches(st, item)) continue;
            int t = Math.min(count, st.getCount());
            st.decrement(t);
            count -= t;
        }
        inv.markDirty();
    }
}
