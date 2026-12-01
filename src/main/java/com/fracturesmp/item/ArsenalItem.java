package com.fracturesmp.item;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/** Shulker Arsenal: sneak-use stores your armour + offhand; use swaps your current set for the stored one. 5 min cooldown. */
public class ArsenalItem extends Item {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    public ArsenalItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) return TypedActionResult.success(stack);
        RegistryWrapper.WrapperLookup reg = world.getRegistryManager();
        NbtCompound data = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
        if (user.isSneaking() || !data.contains("stored")) {
            NbtCompound stored = new NbtCompound();
            for (EquipmentSlot slot : SLOTS) {
                stored.put(slot.getName(), user.getEquippedStack(slot).encodeAllowEmpty(reg));
                user.equipStack(slot, ItemStack.EMPTY);
            }
            data.put("stored", stored);
            stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
            user.sendMessage(Text.literal("Kit packed into the arsenal.").formatted(Formatting.AQUA), true);
            return TypedActionResult.success(stack);
        }
        NbtCompound stored = data.getCompound("stored");
        NbtCompound swapped = new NbtCompound();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack current = user.getEquippedStack(slot);
            swapped.put(slot.getName(), current.encodeAllowEmpty(reg));
            ItemStack next = ItemStack.fromNbtOrEmpty(reg, stored.getCompound(slot.getName()));
            user.equipStack(slot, next);
        }
        data.put("stored", swapped);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(data));
        world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BLOCK_SHULKER_BOX_OPEN, SoundCategory.PLAYERS, 1f, 1f);
        user.getItemCooldownManager().set(this, 20 * 300);
        return TypedActionResult.success(stack);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        tooltip.add(Text.literal("Sneak-use: pack your armour + offhand").formatted(Formatting.GRAY));
        tooltip.add(Text.literal("Use: instantly swap kits (5 min cooldown)").formatted(Formatting.GRAY));
    }
}
