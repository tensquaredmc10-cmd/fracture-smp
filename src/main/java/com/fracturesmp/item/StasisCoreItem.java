package com.fracturesmp.item;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/** Pearl Stasis Chamber: sneak-use a block to set home; hold 3 s to pearl back there. Costs 1 ender pearl. */
public class StasisCoreItem extends Item {
    public StasisCoreItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        PlayerEntity p = ctx.getPlayer();
        if (p == null || !p.isSneaking()) return ActionResult.PASS;
        if (!ctx.getWorld().isClient()) {
            BlockPos pos = ctx.getBlockPos().up();
            NbtCompound nbt = new NbtCompound();
            nbt.putLong("anchor", pos.asLong());
            nbt.putString("dim", ctx.getWorld().getRegistryKey().getValue().toString());
            ctx.getStack().set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
            p.sendMessage(Text.literal("Stasis anchor set at " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ()).formatted(Formatting.LIGHT_PURPLE), true);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return 60;
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user.isSneaking()) return ActionResult.PASS;
        NbtCompound nbt = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
        if (!nbt.contains("anchor")) {
            if (!world.isClient()) Abilities.warn(user, "Sneak + use on a block to set your stasis anchor first.");
            return ActionResult.FAIL;
        }
        if (!Abilities.has(user, Items.ENDER_PEARL, 1)) {
            if (!world.isClient()) Abilities.warn(user, "You need an ender pearl in the chamber.");
            return ActionResult.FAIL;
        }
        user.setCurrentHand(hand);
        return ActionResult.CONSUME;
    }

    @Override
    public ItemStack finishUsing(ItemStack stack, World world, LivingEntity user) {
        if (world.isClient() || !(user instanceof ServerPlayerEntity p)) return stack;
        NbtCompound nbt = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
        if (!nbt.getString("dim", "").equals(world.getRegistryKey().getValue().toString())) {
            Abilities.warn(p, "Your stasis anchor is in another dimension.");
            return stack;
        }
        Abilities.take(p, Items.ENDER_PEARL, 1);
        BlockPos pos = BlockPos.fromLong(nbt.getLong("anchor", 0L));
        world.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1f, 1f);
        p.requestTeleport(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        p.fallDistance = 0;
        world.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1f, 1f);
        p.getItemCooldownManager().set(new ItemStack(this), 20 * 60);
        return stack;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        tooltip.accept(Text.literal("Sneak + use a block: set anchor").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Hold 3 s: pearl home (costs 1 pearl, 60 s cooldown)").formatted(Formatting.GRAY));
    }
}
