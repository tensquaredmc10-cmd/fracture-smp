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

    public static final Item STASIS_CORE = reg("stasis_core", StasisCoreItem::new, new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item CART_LAUNCHER = reg("cart_launcher", CartLauncherItem::new, new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item SCULK_RELAY = reg("sculk_relay", SculkRelayItem::new, new Item.Settings().maxCount(16).rarity(Rarity.UNCOMMON));
    public static final Item BREACH_RIG = reg("breach_rig", BreachRigItem::new, new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item RAILGUN = reg("railgun", RailgunItem::new, new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    public static final Item SHULKER_ARSENAL = reg("shulker_arsenal", ArsenalItem::new, new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    public static final Item ORBITAL_MARKER = reg("orbital_marker", OrbitalMarkerItem::new, new Item.Settings().maxCount(1).rarity(Rarity.EPIC));
    public static final Item NUKE_STRIKE = reg("nuke_strike", NukeItem::new, new Item.Settings().maxCount(1).rarity(Rarity.EPIC));
    public static final Item LORE_PAGE = reg("lore_page", LorePageItem::new, new Item.Settings().maxCount(1));
    public static final Item VAULT_KEY = reg("vault_key", Item::new, new Item.Settings().maxCount(5).rarity(Rarity.RARE));
    public static final Item RAILGUN_PART = reg("railgun_part", Item::new, new Item.Settings().maxCount(16));
    public static final Item CROWN_LEDGER = reg("crown_ledger", Item::new, new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON));
    public static final Item CODEX = reg("codex", CodexItem::new, new Item.Settings().maxCount(1).rarity(Rarity.RARE));
    public static final Item EMBER_KEY = reg("ember_key", Item::new, new Item.Settings().maxCount(1).rarity(Rarity.RARE).fireproof());
    // orbital strike rods (from the Orbital Railgun Nuke mod), sold by Rook from Arc 12
    public static final Item ARROW_SHOT = reg("arrow_shot", st -> new com.fracturesmp.item.strike.StrikeRodItem(st, com.fracturesmp.item.strike.ShotType.ARROW), new Item.Settings().maxDamage(1).rarity(Rarity.EPIC));
    public static final Item THUNDER_SHOT = reg("thunder_shot", st -> new com.fracturesmp.item.strike.StrikeRodItem(st, com.fracturesmp.item.strike.ShotType.THUNDER), new Item.Settings().maxDamage(1).rarity(Rarity.EPIC));
    public static final Item TNT_CART_STACK_SHOT = reg("tnt_cart_stack_shot", st -> new com.fracturesmp.item.strike.StrikeRodItem(st, com.fracturesmp.item.strike.ShotType.TNT_STACK), new Item.Settings().maxDamage(1).rarity(Rarity.EPIC));
    public static final Item TNT_CART_NUKE_SHOT = reg("tnt_cart_nuke_shot", st -> new com.fracturesmp.item.strike.StrikeRodItem(st, com.fracturesmp.item.strike.ShotType.TNT_NUKE), new Item.Settings().maxDamage(1).rarity(Rarity.EPIC));
    public static final Item FORGE_HEART = reg("forge_heart", ForgeHeartItem::new, new Item.Settings().maxCount(1).rarity(Rarity.EPIC).fireproof()
            .component(net.minecraft.component.DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true));

    private static Item reg(String name, java.util.function.Function<Item.Settings, Item> factory, Item.Settings settings) {
        net.minecraft.registry.RegistryKey<Item> key = net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.ITEM, FractureMod.id(name));
        Item item = factory.apply(settings.registryKey(key));
        Registry.register(Registries.ITEM, key, item);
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
