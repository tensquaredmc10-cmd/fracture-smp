package com.fracturesmp.item;

import com.fracturesmp.FractureMod;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Rarity;

import java.util.ArrayList;
import java.util.List;

public final class ModItems {
    private ModItems() {}

    private static final List<Item> ALL = new ArrayList<>();

    public static final Item STASIS_CORE = reg("stasis_core", new StasisCoreItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
    public static final Item CART_LAUNCHER = reg("cart_launcher", new CartLauncherItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
    public static final Item SCULK_RELAY = reg("sculk_relay", new SculkRelayItem(new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON)));
    public static final Item BREACH_RIG = reg("breach_rig", new BreachRigItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
    public static final Item RAILGUN = reg("railgun", new RailgunItem(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));
    public static final Item SHULKER_ARSENAL = reg("shulker_arsenal", new ArsenalItem(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));
    public static final Item ORBITAL_MARKER = reg("orbital_marker", new OrbitalMarkerItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC)));
    public static final Item NUKE_STRIKE = reg("nuke_strike", new NukeItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC)));
    public static final Item LORE_PAGE = reg("lore_page", new LorePageItem(new Item.Settings().maxCount(1)));
    public static final Item VAULT_KEY = reg("vault_key", new Item(new Item.Settings().maxCount(5).rarity(Rarity.RARE)));
    public static final Item RAILGUN_PART = reg("railgun_part", new Item(new Item.Settings().maxCount(16)));
    public static final Item CROWN_LEDGER = reg("crown_ledger", new Item(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
    public static final Item CODEX = reg("codex", new CodexItem(new Item.Settings().maxCount(1).rarity(Rarity.RARE)));
    public static final Item EMBER_KEY = reg("ember_key", new Item(new Item.Settings().maxCount(1).rarity(Rarity.RARE).fireproof()));
    // orbital strike rods (from the Orbital Railgun Nuke mod), sold by Rook from Arc 12
    public static final Item ARROW_SHOT = reg("arrow_shot", new com.fracturesmp.item.strike.StrikeRodItem(new Item.Settings().maxDamage(1).rarity(Rarity.EPIC), com.fracturesmp.item.strike.ShotType.ARROW));
    public static final Item THUNDER_SHOT = reg("thunder_shot", new com.fracturesmp.item.strike.StrikeRodItem(new Item.Settings().maxDamage(1).rarity(Rarity.EPIC), com.fracturesmp.item.strike.ShotType.THUNDER));
    public static final Item TNT_CART_STACK_SHOT = reg("tnt_cart_stack_shot", new com.fracturesmp.item.strike.StrikeRodItem(new Item.Settings().maxDamage(1).rarity(Rarity.EPIC), com.fracturesmp.item.strike.ShotType.TNT_STACK));
    public static final Item TNT_CART_NUKE_SHOT = reg("tnt_cart_nuke_shot", new com.fracturesmp.item.strike.StrikeRodItem(new Item.Settings().maxDamage(1).rarity(Rarity.EPIC), com.fracturesmp.item.strike.ShotType.TNT_NUKE));
    public static final Item FORGE_HEART = reg("forge_heart", new ForgeHeartItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()
            .component(net.minecraft.component.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true)));

    private static Item reg(String name, Item item) {
        Registry.register(Registries.ITEM, FractureMod.id(name), item);
        ALL.add(item);
        return item;
    }

    public static void register() {
        Registry.register(Registries.ITEM_GROUP, FractureMod.id("main"), FabricItemGroup.builder()
                .icon(() -> new ItemStack(ORBITAL_MARKER))
                .displayName(Text.translatable("itemGroup.fracture.main"))
                .entries((context, entries) -> ALL.forEach(entries::add))
                .build());
    }
}
