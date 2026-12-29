package com.fracturesmp.shop;

import com.fracturesmp.entity.FighterEntity;
import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.story.StoryState;
import com.fracturesmp.world.Regions;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.potion.Potions;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

/**
 * Marlo the Merchant: a story NPC with his own skin who trades for emeralds at the Crossroads market.
 * His stock grows as the story goes on; prices never change.
 */
public final class Shops {
    private Shops() {}

    public static final String MARLO = "marlo";

    public static final String ARMS = "arms";
    public static final String DAILY = "daily";

    /** Spawn the traders when their region is built: Marlo and Juno (notice board) at the Crossroads, Rook the arms dealer at the Edge. */
    public static void onRegionBuilt(MinecraftServer server, String region) {
        if ("crossroads".equals(region)) {
            marlo(server);
            npc(server, "crossroads", -60, 28, "juno", DAILY, 180f);
        }
        if ("edge".equals(region)) npc(server, "edge", 14, 10, "rook", ARMS, 90f);
    }

    private static void marlo(MinecraftServer server) {
        StoryState s = StoryState.get(server);
        if (s.flags.contains("shop_spawned_marlo")) return;
        ServerWorld w = server.getOverworld();
        BlockPos c = Regions.center(s, Regions.get("crossroads"));
        BlockPos at = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(c.getX() - 60, 0, c.getZ() + 21));
        FighterEntity f = createMerchant(w);
        if (f == null) return;
        f.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
        f.setup(MARLO, "grunt", "merchant", false, false, 0, s.arc, null, s);
        f.passive = true;
        f.shop = MARLO;
        f.setPersistent();
        w.spawnEntity(f);
        s.flags.add("shop_spawned_marlo");
        s.markDirty();
    }

    private static void npc(MinecraftServer server, String region, int dx, int dz, String who, String shop, float yaw) {
        StoryState s = StoryState.get(server);
        String flag = "shop_spawned_" + who;
        if (s.flags.contains(flag)) return;
        ServerWorld w = server.getOverworld();
        BlockPos c = Regions.center(s, Regions.get(region));
        BlockPos at = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, new BlockPos(c.getX() + dx, 0, c.getZ() + dz));
        FighterEntity f = createMerchant(w);
        if (f == null) return;
        f.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0f);
        f.setup(who, "grunt", ARMS.equals(shop) ? "sword" : "merchant", false, false, 0, s.arc, null, s);
        f.passive = true;
        f.shop = shop;
        f.setPersistent();
        w.spawnEntity(f);
        s.flags.add(flag);
        s.markDirty();
    }

    private static FighterEntity createMerchant(ServerWorld w) {
        return ModEntities.FIGHTER.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
    }

    /** Season 2 trading post: Marlo's goods and Rook's arms in one place, out east where Season 2 happens. */
    public static final String POST = "quartermaster";

    public static void tradingPost(MinecraftServer server, BlockPos near) {
        StoryState s = StoryState.get(server);
        if (near == null || s.flags.contains("shop_spawned_quartermaster")) return;
        ServerWorld w = server.getOverworld();
        BlockPos at = w.getTopPosition(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, near);
        FighterEntity f = createMerchant(w);
        if (f == null) return;
        f.refreshPositionAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180f, 0f);
        f.setup(POST, "grunt", "merchant", false, false, 0, s.arc, null, s);
        f.passive = true;
        f.shop = POST;
        f.setPersistent();
        w.spawnEntity(f);
        s.flags.add("shop_spawned_quartermaster");
        s.markDirty();
    }

    /** What this trader sells (and buys). */
    public static TradeOfferList offersFor(World w, int arc, String shop) {
        if (ARMS.equals(shop)) return arms(w, arc);
        if (POST.equals(shop)) {
            TradeOfferList o = offersFor(w, arc, MARLO);
            o.addAll(arms(w, arc));
            return o;
        }
        TradeOfferList o = offers(w, arc);
        buyBack(o);
        exchange(o);
        if (arc >= 11) netherite(o);
        return o;
    }

    /**
     * From Arc 11 netherite is money: Marlo buys it and sells it, pays for netherite gear in ingots,
     * and keeps a few premium goods priced in netherite.
     */
    private static void netherite(TradeOfferList o) {
        // exchange
        sellFor(o, Items.NETHERITE_INGOT, 1, Items.EMERALD, 40);
        sellFor(o, Items.EMERALD, 60, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_INGOT, 1, Items.DIAMOND, 14);
        sellFor(o, Items.DIAMOND, 20, Items.NETHERITE_INGOT, 1);
        // sell your netherite
        sellFor(o, Items.NETHERITE_SCRAP, 1, Items.EMERALD, 9);
        sellFor(o, Items.NETHERITE_SWORD, 1, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_AXE, 1, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_PICKAXE, 1, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_HELMET, 1, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_CHESTPLATE, 1, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_LEGGINGS, 1, Items.NETHERITE_INGOT, 1);
        sellFor(o, Items.NETHERITE_BOOTS, 1, Items.NETHERITE_INGOT, 1);
        // premium goods, priced in netherite
        payNetherite(o, 1, new ItemStack(Items.TOTEM_OF_UNDYING, 2));
        payNetherite(o, 1, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 2));
        payNetherite(o, 1, new ItemStack(Items.WIND_CHARGE, 64));
        payNetherite(o, 2, new ItemStack(Items.HEAVY_CORE));
    }

    private static void payNetherite(TradeOfferList o, int ingots, ItemStack sell) {
        o.add(new TradeOffer(new TradedItem(Items.NETHERITE_INGOT, ingots), sell, 9999, 0, 0f));
    }

    /** Marlo buys your loot: old gear and spare drops for iron (or diamonds for diamond gear). */
    private static void buyBack(TradeOfferList o) {
        sellFor(o, Items.IRON_SWORD, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.IRON_AXE, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.IRON_PICKAXE, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.IRON_HELMET, 1, Items.IRON_INGOT, 2);
        sellFor(o, Items.IRON_CHESTPLATE, 1, Items.IRON_INGOT, 4);
        sellFor(o, Items.IRON_LEGGINGS, 1, Items.IRON_INGOT, 3);
        sellFor(o, Items.IRON_BOOTS, 1, Items.IRON_INGOT, 2);
        sellFor(o, Items.CHAINMAIL_HELMET, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.CHAINMAIL_CHESTPLATE, 1, Items.IRON_INGOT, 2);
        sellFor(o, Items.CHAINMAIL_LEGGINGS, 1, Items.IRON_INGOT, 2);
        sellFor(o, Items.CHAINMAIL_BOOTS, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.STONE_SWORD, 2, Items.IRON_INGOT, 1);
        sellFor(o, Items.SHIELD, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.BOW, 1, Items.IRON_INGOT, 1);
        sellFor(o, Items.CROSSBOW, 1, Items.IRON_INGOT, 2);
        sellFor(o, Items.DIAMOND_SWORD, 1, Items.DIAMOND, 1);
        sellFor(o, Items.DIAMOND_AXE, 1, Items.DIAMOND, 1);
        sellFor(o, Items.DIAMOND_HELMET, 1, Items.DIAMOND, 2);
        sellFor(o, Items.DIAMOND_CHESTPLATE, 1, Items.DIAMOND, 4);
        sellFor(o, Items.DIAMOND_LEGGINGS, 1, Items.DIAMOND, 3);
        sellFor(o, Items.DIAMOND_BOOTS, 1, Items.DIAMOND, 2);
        sellFor(o, Items.ARROW, 32, Items.IRON_INGOT, 1);
        sellFor(o, Items.COBWEB, 8, Items.IRON_INGOT, 1);
        sellFor(o, Items.COBBLESTONE, 64, Items.IRON_INGOT, 1);
        sellFor(o, Items.COOKED_BEEF, 16, Items.IRON_INGOT, 1);
        sellFor(o, Items.ROTTEN_FLESH, 32, Items.IRON_INGOT, 1);
        sellFor(o, Items.BONE, 16, Items.IRON_INGOT, 1);
        sellFor(o, Items.STRING, 16, Items.IRON_INGOT, 1);
        sellFor(o, Items.GUNPOWDER, 8, Items.IRON_INGOT, 2);
        sellFor(o, Items.ENDER_PEARL, 4, Items.EMERALD, 1);
        sellFor(o, Items.GOLDEN_APPLE, 1, Items.IRON_INGOT, 3);
        sellFor(o, Items.TOTEM_OF_UNDYING, 1, Items.EMERALD, 12);
    }

    /** Money changer: trade between iron, gold, emeralds and diamonds (buying is always a little dearer than selling). */
    private static void exchange(TradeOfferList o) {
        sellFor(o, Items.IRON_INGOT, 4, Items.EMERALD, 1);
        sellFor(o, Items.EMERALD, 1, Items.IRON_INGOT, 3);
        sellFor(o, Items.IRON_INGOT, 10, Items.DIAMOND, 1);
        sellFor(o, Items.DIAMOND, 1, Items.IRON_INGOT, 8);
        sellFor(o, Items.EMERALD, 3, Items.DIAMOND, 1);
        sellFor(o, Items.DIAMOND, 1, Items.EMERALD, 2);
        sellFor(o, Items.GOLD_INGOT, 3, Items.IRON_INGOT, 2);
        sellFor(o, Items.IRON_INGOT, 2, Items.GOLD_INGOT, 2);
        sellFor(o, Items.IRON_BLOCK, 1, Items.DIAMOND, 1);
    }

    /** Rook the arms dealer (the Edge, late game): TNT minecarts and fireworks. Expensive on purpose. */
    private static TradeOfferList arms(World w, int arc) {
        TradeOfferList o = new TradeOfferList();
        add(o, 20, new ItemStack(Items.TNT_MINECART));
        o.add(new TradeOffer(new TradedItem(Items.EMERALD, 64), java.util.Optional.of(new TradedItem(Items.DIAMOND, 4)), new ItemStack(Items.TNT_MINECART, 4), 9999, 0, 0f));
        add(o, 6, new ItemStack(Items.RAIL, 16));
        add(o, 5, new ItemStack(Items.ACTIVATOR_RAIL, 4));
        add(o, 4, new ItemStack(Items.FLINT_AND_STEEL));
        add(o, 16, new ItemStack(Items.TNT, 4));
        addBook(o, 14, book(w, Enchantments.FLAME, 1));
        add(o, 12, rocket(3, 3, false));
        add(o, 28, rocket(2, 1, true));
        o.add(new TradeOffer(new TradedItem(Items.EMERALD, 48), java.util.Optional.of(new TradedItem(Items.DIAMOND, 2)), rocket(8, 1, true), 9999, 0, 0f));
        add(o, 18, new ItemStack(Items.CROSSBOW));
        // after the Mandate (Arc 12+): orbital strike rods, one use each
        if (arc >= 12) {
            add(o, 32, new ItemStack(com.fracturesmp.item.ModItems.ARROW_SHOT));
            o.add(new TradeOffer(new TradedItem(Items.EMERALD, 48), java.util.Optional.of(new TradedItem(Items.DIAMOND, 4)), new ItemStack(com.fracturesmp.item.ModItems.THUNDER_SHOT), 9999, 0, 0f));
            payNetherite(o, 2, new ItemStack(com.fracturesmp.item.ModItems.TNT_CART_STACK_SHOT));
            payNetherite(o, 6, new ItemStack(com.fracturesmp.item.ModItems.TNT_CART_NUKE_SHOT));
        }
        return o;
    }

    /** Flight rockets, or crossbow rockets packed with explosions. */
    private static ItemStack rocket(int count, int flight, boolean combat) {
        ItemStack r = new ItemStack(Items.FIREWORK_ROCKET, count);
        java.util.List<net.minecraft.component.type.FireworkExplosionComponent> boom = new java.util.ArrayList<>();
        if (combat) for (int i = 0; i < 3; i++)
            boom.add(new net.minecraft.component.type.FireworkExplosionComponent(net.minecraft.component.type.FireworkExplosionComponent.Type.LARGE_BALL,
                    it.unimi.dsi.fastutil.ints.IntList.of(0xFF3B1F, 0xFFC21F), it.unimi.dsi.fastutil.ints.IntList.of(0xFFFFFF), true, true));
        r.set(DataComponentTypes.FIREWORKS, new net.minecraft.component.type.FireworksComponent(flight, boom));
        return r;
    }

    /** The player gives count x what, and gets n x pay. */
    private static void sellFor(TradeOfferList o, Item what, int count, Item pay, int n) {
        o.add(new TradeOffer(new TradedItem(what, count), new ItemStack(pay, n), 9999, 0, 0f));
    }

    /** The current stock: base goods always, more unlocks with each part of the story. */
    public static TradeOfferList offers(World w, int arc) {
        TradeOfferList o = new TradeOfferList();
        // ---- supplies (always)
        add(o, 1, new ItemStack(Items.BREAD, 6));
        add(o, 1, new ItemStack(Items.COOKED_BEEF, 4));
        add(o, 2, new ItemStack(Items.GOLDEN_CARROT, 4));
        add(o, 1, new ItemStack(Items.ARROW, 16));
        add(o, 3, new ItemStack(Items.ENDER_PEARL, 2));
        add(o, 2, new ItemStack(Items.GOLDEN_APPLE, 1));
        add(o, 3, new ItemStack(Items.EXPERIENCE_BOTTLE, 6));
        add(o, 2, new ItemStack(Items.WATER_BUCKET));
        add(o, 3, new ItemStack(Items.COBWEB, 4));
        add(o, 4, new ItemStack(Items.SHIELD));
        add(o, 4, new ItemStack(Items.CROSSBOW));
        add(o, 4, potion(Items.SPLASH_POTION, Potions.STRONG_HEALING));
        add(o, 5, potion(Items.POTION, Potions.LONG_FIRE_RESISTANCE));
        // ---- iron kit
        add(o, 4, new ItemStack(Items.IRON_SWORD));
        add(o, 5, new ItemStack(Items.IRON_HELMET));
        add(o, 8, new ItemStack(Items.IRON_CHESTPLATE));
        add(o, 7, new ItemStack(Items.IRON_LEGGINGS));
        add(o, 4, new ItemStack(Items.IRON_BOOTS));
        extraEarly(o);
        // ---- Wind Burst unlocks early, right after the Hexel part (any choice): normal price, or swap a Heavy Core for it
        MinecraftServer sv = w.getServer();
        boolean windBurst = arc >= 5 || (sv != null && windBurstUnlocked(StoryState.get(sv)));
        if (windBurst) {
            if (arc < 5) add2(o, 48, Items.DIAMOND, 4, book(w, Enchantments.WIND_BURST, 1)); // from Arc 5 it is in the combat books
            ItemStack wb = book(w, Enchantments.WIND_BURST, 1);
            if (!wb.isEmpty()) o.add(new TradeOffer(new TradedItem(Items.HEAVY_CORE, 1), wb, 9999, 0, 0f));
        }
        // ---- from Arc 3: diamond-tier gear and PvP books
        if (arc >= 3) {
            add(o, 6, new ItemStack(Items.DIAMOND));
            add(o, 14, new ItemStack(Items.DIAMOND_SWORD));
            addBook(o, 18, book(w, Enchantments.PROTECTION, 4));
            addBook(o, 18, book(w, Enchantments.SHARPNESS, 5));
            addBook(o, 12, book(w, Enchantments.UNBREAKING, 3));
            utilityBooks(w, o);
            addBook(o, 16, book(w, Enchantments.LUNGE, 3));
            add(o, 6, potion(Items.SPLASH_POTION, Potions.STRONG_STRENGTH));
            add(o, 5, potion(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS));
            add(o, 6, new ItemStack(Items.WIND_CHARGE, 8));
            extraMid(o);
        }
        // ---- from Arc 5: rare goods
        if (arc >= 5) {
            addBook(o, 24, book(w, Enchantments.MENDING, 1));
            addBook(o, 10, book(w, Enchantments.FEATHER_FALLING, 4));
            addBook(o, 14, book(w, Enchantments.BLAST_PROTECTION, 4));
            combatBooks(w, o);
            add(o, 32, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
        // ---- from Arc 8: endgame
        if (arc >= 8) {
            add(o, 18, new ItemStack(Items.NETHERITE_SCRAP));
            add(o, 20, new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
            add(o, 40, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
        }
        return o;
    }

    /** The book library, part 1 (from Arc 3): tools, armour and bows. */
    private static void utilityBooks(World w, TradeOfferList o) {
        addBook(o, 14, book(w, Enchantments.EFFICIENCY, 5));
        addBook(o, 20, book(w, Enchantments.FORTUNE, 3));
        addBook(o, 14, book(w, Enchantments.SILK_TOUCH, 1));
        addBook(o, 16, book(w, Enchantments.LOOTING, 3));
        addBook(o, 12, book(w, Enchantments.FIRE_PROTECTION, 4));
        addBook(o, 12, book(w, Enchantments.PROJECTILE_PROTECTION, 4));
        addBook(o, 10, book(w, Enchantments.RESPIRATION, 3));
        addBook(o, 6, book(w, Enchantments.AQUA_AFFINITY, 1));
        addBook(o, 10, book(w, Enchantments.DEPTH_STRIDER, 3));
        addBook(o, 12, book(w, Enchantments.POWER, 5));
        addBook(o, 8, book(w, Enchantments.PUNCH, 2));
        addBook(o, 16, book(w, Enchantments.INFINITY, 1));
        addBook(o, 8, book(w, Enchantments.LURE, 3));
        addBook(o, 8, book(w, Enchantments.LUCK_OF_THE_SEA, 3));
        addBook(o, 10, book(w, Enchantments.QUICK_CHARGE, 3));
        addBook(o, 10, book(w, Enchantments.MULTISHOT, 1));
        addBook(o, 10, book(w, Enchantments.PIERCING, 4));
    }

    /** The book library, part 2 (from Arc 5): fighting enchantments, including the mace ones. */
    private static void combatBooks(World w, TradeOfferList o) {
        addBook(o, 16, book(w, Enchantments.FIRE_ASPECT, 2));
        addBook(o, 12, book(w, Enchantments.KNOCKBACK, 2));
        addBook(o, 10, book(w, Enchantments.SWEEPING_EDGE, 3));
        addBook(o, 10, book(w, Enchantments.SMITE, 5));
        addBook(o, 10, book(w, Enchantments.BANE_OF_ARTHROPODS, 5));
        addBook(o, 16, book(w, Enchantments.THORNS, 3));
        addBook(o, 14, book(w, Enchantments.FROST_WALKER, 2));
        addBook(o, 14, book(w, Enchantments.SOUL_SPEED, 3));
        addBook(o, 18, book(w, Enchantments.SWIFT_SNEAK, 3));
        addBook(o, 12, book(w, Enchantments.LOYALTY, 3));
        addBook(o, 14, book(w, Enchantments.RIPTIDE, 3));
        addBook(o, 16, book(w, Enchantments.CHANNELING, 1));
        addBook(o, 12, book(w, Enchantments.IMPALING, 5));
        addBook(o, 26, book(w, Enchantments.DENSITY, 5));
        addBook(o, 26, book(w, Enchantments.BREACH, 4));
        // level I (players combine books for the level they like), and deliberately expensive: it is a mace-tier advantage
        add2(o, 48, Items.DIAMOND, 4, book(w, Enchantments.WIND_BURST, 1));
    }

    /** Version-specific extras (spears on 1.21.11). */
    private static void extraEarly(TradeOfferList o) {
        add(o, 3, new ItemStack(Items.COPPER_SPEAR));
        add(o, 6, new ItemStack(Items.IRON_SPEAR));
    }

    private static void extraMid(TradeOfferList o) {
        add(o, 15, new ItemStack(Items.DIAMOND_SPEAR));
    }

    /** Unlocked once the story is past the Hexel part, also for worlds that got there before this update. */
    private static boolean windBurstUnlocked(StoryState s) {
        if (s.flags.contains("_windburst_unlocked") || s.arc > 2) return true;
        if (s.arc < 2) return false;
        int raid = com.fracturesmp.story.StoryData.label(2, "raid");
        return raid >= 0 && s.step > raid;
    }

    private static void add(TradeOfferList o, int emeralds, ItemStack sell) {
        if (sell.isEmpty()) return;
        // 9999 uses: effectively unlimited stock; no price multiplier, so prices never change
        o.add(new TradeOffer(new TradedItem(Items.EMERALD, Math.min(64, emeralds)), sell, 9999, 0, 0f));
    }

    /** Enchanted books are expensive: 2.5x the old emerald price, plus 1-4 diamonds depending on how strong the book is. */
    private static void addBook(TradeOfferList o, int base, ItemStack sell) {
        int emeralds = Math.min(64, Math.round(base * 2.5f));
        int diamonds = base <= 10 ? 1 : base <= 16 ? 2 : base <= 20 ? 3 : 4;
        add2(o, emeralds, Items.DIAMOND, diamonds, sell);
    }

    private static void add2(TradeOfferList o, int emeralds, Item second, int count, ItemStack sell) {
        if (sell.isEmpty()) return;
        o.add(new TradeOffer(new TradedItem(Items.EMERALD, Math.min(64, emeralds)), java.util.Optional.of(new TradedItem(second, count)), sell, 9999, 0, 0f));
    }

    private static ItemStack potion(Item item, RegistryEntry<Potion> p) {
        return PotionContentsComponent.createStack(item, p);
    }

    private static ItemStack book(World w, RegistryKey<Enchantment> key, int level) {
        var reg = w.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
        var entry = reg.getOptional(key).orElse(null);
        if (entry == null) return ItemStack.EMPTY;
        ItemStack b = new ItemStack(Items.ENCHANTED_BOOK);
        ItemEnchantmentsComponent.Builder builder = new ItemEnchantmentsComponent.Builder(ItemEnchantmentsComponent.DEFAULT);
        builder.add(entry, level);
        b.set(DataComponentTypes.STORED_ENCHANTMENTS, builder.build());
        return b;
    }
}
