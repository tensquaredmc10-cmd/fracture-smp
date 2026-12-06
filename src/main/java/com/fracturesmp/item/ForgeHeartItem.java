package com.fracturesmp.item;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * The heart of the First Forge. Used once, it reforges everything you wear and the weapon in your hand:
 * every enchantment goes up one level (past the normal limit) and the gear becomes unbreakable.
 */
public class ForgeHeartItem extends Item {
    public ForgeHeartItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack heart = user.getStackInHand(hand);
        if (world.isClient) return TypedActionResult.success(heart);
        int reforged = 0;
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
                hand == Hand.MAIN_HAND ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND}) {
            ItemStack gear = user.getEquippedStack(slot);
            if (gear.isEmpty() || !gear.isDamageable()) continue;
            reforge(gear);
            reforged++;
        }
        if (reforged == 0) {
            user.sendMessage(Text.literal("The heart is warm, but there is nothing on you to reforge. Wear your gear and hold your weapon in the other hand.").formatted(Formatting.GRAY), true);
            return TypedActionResult.fail(heart);
        }
        if (world instanceof ServerWorld sw) {
            sw.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 1f, 0.5f);
            sw.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.6f, 0.6f);
            sw.spawnParticles(ParticleTypes.LAVA, user.getX(), user.getY() + 1, user.getZ(), 40, 0.6, 0.8, 0.6, 0.1);
            sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, user.getX(), user.getY() + 1, user.getZ(), 60, 0.6, 1.0, 0.6, 0.05);
        }
        user.sendMessage(Text.literal("The First Forge remembers. " + reforged + " pieces reforged: every enchantment +1, unbreakable.").formatted(Formatting.GOLD), false);
        heart.decrement(1);
        return TypedActionResult.success(heart);
    }

    static void reforge(ItemStack gear) {
        EnchantmentHelper.apply(gear, b -> {
            List<RegistryEntry<Enchantment>> list = new ArrayList<>(b.getEnchantments());
            for (RegistryEntry<Enchantment> e : list) b.set(e, Math.min(255, b.getLevel(e) + 1));
        });
        gear.set(DataComponentTypes.UNBREAKABLE, new net.minecraft.component.type.UnbreakableComponent(true));
    }
}
