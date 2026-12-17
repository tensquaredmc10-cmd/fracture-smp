package com.fracturesmp.entity;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;

/**
 * Gear by tier and kit. Rival strength is set to maximum: from Arc 6 on, elites wear netherite.
 * No stat multipliers anywhere: a fighter in netherite is exactly as tough as a player in netherite.
 */
public final class Kits {
    private Kits() {}

    public static void apply(FighterEntity f, String kit, String tier, int arc, ServerPlayerEntity hero) {
        World w = f.getEntityWorld();
        boolean champion = "champion".equals(tier);
        boolean elite = "elite".equals(tier);
        boolean lateGame = arc >= 6;
        // Gear grows with the story, not just the tier: early game (arcs 1-2) is iron/diamond, mid game (3-5)
        // diamond, late game (6+) netherite. A champion is always a step above the people around them.
        int g = arc <= 2 ? 0 : arc <= 5 ? 1 : 2;

        // ---- a merchant carries goods, not gear
        if ("merchant".equals(kit)) {
            f.setPrimary(new ItemStack(Items.EMERALD));
            f.equipStack(net.minecraft.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.EMERALD));
            return;
        }

        // ---- armour
        if ("copy".equals(kit) && hero != null) {
            copyHero(f, hero);
            return;
        }
        if (!"assassin".equals(kit)) {
            int armourLevel = champion ? g + 1 : elite ? g : g - 1; // -1 chain, 0 iron, 1 diamond, 2+ netherite
            if (armourLevel >= 2) armor(f, w, Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS, 4); // netherite always comes with Prot IV, so it is never weaker than diamond Prot IV
            else if (armourLevel == 1) armor(f, w, Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS, champion ? 2 : 1 + g);
            else if (armourLevel == 0) armor(f, w, Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS, elite ? 1 : 0);
            else armor(f, w, Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS, 0);
        }

        // ---- main weapon
        int weaponLevel = champion ? g + 1 : elite ? g : g - 1; // -1 stone, 0 iron, 1 diamond, 2+ netherite
        Item swordItem = weaponLevel >= 2 ? Items.NETHERITE_SWORD : weaponLevel == 1 ? Items.DIAMOND_SWORD : weaponLevel == 0 ? Items.IRON_SWORD : Items.STONE_SWORD;
        int sharp = g == 0 ? (champion ? 1 : 0) : g == 1 ? (champion ? 3 : elite ? 2 : 0) : (champion ? 5 : elite ? 4 : 1);
        Item axeItem = weaponLevel >= 2 ? Items.NETHERITE_AXE : weaponLevel == 1 ? Items.DIAMOND_AXE : Items.IRON_AXE;
        ItemStack sword = ench(w, new ItemStack(swordItem), Enchantments.SHARPNESS, sharp);
        f.setPrimary(sword);

        // ---- resources
        f.totemStock = champion ? 6 + arc / 3 : elite ? (lateGame ? 4 : 2) : (arc >= 9 ? 1 : 0);
        f.pearls = champion ? 4 : elite ? 1 : 0;
        f.canPearl = f.pearls > 0;
        f.healPotions = champion ? 3 : elite ? 1 : 0;
        if (!"grunt".equals(tier)) f.giveAxe(new ItemStack(axeItem));

        // ---- spears (1.21.11): a charge opener for champions, often for elites, sometimes for late-game grunts
        Item spearItem = weaponLevel >= 2 ? Items.NETHERITE_SPEAR : weaponLevel == 1 ? Items.DIAMOND_SPEAR : weaponLevel == 0 ? Items.IRON_SPEAR : Items.COPPER_SPEAR;
        boolean carriesSpear = champion || (elite && f.getRandom().nextFloat() < 0.6f) || (arc >= 4 && f.getRandom().nextFloat() < 0.25f);
        if ("sword".equals(kit) && f.getRandom().nextFloat() < 0.4f) kit = "spear";
        if (carriesSpear && !"spear".equals(kit)) f.giveSpear(spearStack(w, spearItem, sharp, champion && g > 0 ? 1 : 0));

        switch (kit) {
            case "spear" -> {
                ItemStack sp = spearStack(w, spearItem, sharp, Math.min(3, g + (champion ? 1 : 0)));
                f.setPrimary(sp);
                f.giveSpear(sp.copy());
            }
            case "sword_shield" -> {
                f.prefersShield = true;
                f.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case "axe_shield" -> {
                f.prefersShield = true;
                f.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                f.setPrimary(ench(w, new ItemStack(axeItem), Enchantments.SHARPNESS, sharp));
            }
            case "mace" -> f.giveMace(ench(w, new ItemStack(Items.MACE), Enchantments.DENSITY, champion ? 1 + g : g == 0 ? 0 : 1));
            case "crossbow" -> {
                f.giveCrossbow(ench(w, new ItemStack(Items.CROSSBOW), Enchantments.PIERCING, champion ? 3 : 1));
                f.canPotion = true;
                f.splashPotions = champion ? 4 : 1;
            }
            case "potion" -> {
                f.canPotion = true;
                f.splashPotions = champion ? 8 : 3;
                f.healPotions += 2;
            }
            case "assassin" -> {
                f.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 20 * 60 * 60, 0, false, false));
                if (champion) f.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 20 * 60 * 60, 0, false, false));
                f.canPotion = true;
                f.splashPotions = champion ? 6 : 2;
                f.pearls += 2;
                f.canPearl = true;
            }
            case "trident" -> {
                ItemStack tr = ench(w, new ItemStack(Items.TRIDENT), Enchantments.IMPALING, champion ? 5 : 2);
                tr = ench(w, tr, Enchantments.CHANNELING, 1);
                f.giveTrident(tr);
                f.setPrimary(tr.copy());
            }
            case "tnt" -> f.canTnt = true;
            case "pearl" -> {
                f.pearls = 16;
                f.canPearl = true;
                f.followsPearls = true;
            }
            case "medic" -> {
                f.canMedic = true;
                f.healPotions += 3;
            }
            default -> {
            }
        }
    }

    private static ItemStack spearStack(World w, Item item, int sharp, int lunge) {
        ItemStack st = ench(w, new ItemStack(item), Enchantments.SHARPNESS, sharp);
        return ench(w, st, Enchantments.LUNGE, lunge);
    }

    /** Riven: wears a copy of the hero's own gear and uses every technique. */
    private static void copyHero(FighterEntity f, ServerPlayerEntity hero) {
        World w = f.getEntityWorld();
        EquipmentSlot[] armor = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        boolean any = false;
        for (EquipmentSlot slot : armor) {
            ItemStack s = hero.getEquippedStack(slot).copy();
            if (!s.isEmpty()) any = true;
            f.equipStack(slot, s);
        }
        if (!any) armor(f, w, Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS, 4);
        ItemStack main = hero.getMainHandStack().copy();
        if (main.isEmpty() || main.getItem() instanceof net.minecraft.item.BlockItem) main = ench(w, new ItemStack(Items.NETHERITE_SWORD), Enchantments.SHARPNESS, 5);
        f.setPrimary(main);
        if (hero.getOffHandStack().isOf(Items.SHIELD)) {
            f.prefersShield = true;
            f.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        }
        f.totemStock = Math.max(4, hero.getInventory().count(Items.TOTEM_OF_UNDYING));
        f.pearls = Math.max(4, hero.getInventory().count(Items.ENDER_PEARL));
        f.healPotions = 3;
        f.canPearl = true;
        f.followsPearls = true;
        f.dodgesDives = true;
        f.giveAxe(new ItemStack(Items.NETHERITE_AXE));
        if (hero.getInventory().count(Items.MACE) > 0) f.giveMace(new ItemStack(Items.MACE));
        f.canPotion = true;
        f.splashPotions = 4;
    }

    private static void armor(FighterEntity f, World w, Item head, Item chest, Item legs, Item feet, int prot) {
        f.equipStack(EquipmentSlot.HEAD, ench(w, new ItemStack(head), Enchantments.PROTECTION, prot));
        f.equipStack(EquipmentSlot.CHEST, ench(w, new ItemStack(chest), Enchantments.PROTECTION, prot));
        f.equipStack(EquipmentSlot.LEGS, ench(w, new ItemStack(legs), Enchantments.PROTECTION, prot));
        f.equipStack(EquipmentSlot.FEET, ench(w, new ItemStack(feet), Enchantments.PROTECTION, prot));
    }

    public static ItemStack ench(World w, ItemStack stack, RegistryKey<Enchantment> key, int level) {
        if (level <= 0) return stack;
        RegistryEntry<Enchantment> entry = w.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOptional(key).orElse(null);
        if (entry != null) stack.addEnchantment(entry, level);
        return stack;
    }
}
