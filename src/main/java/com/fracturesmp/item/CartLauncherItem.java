package com.fracturesmp.item;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.TntMinecartEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** TNT Minecart Line: use on a rail to launch a primed TNT cart down the track. 1 TNT, 5 s cooldown. */
public class CartLauncherItem extends Item {
    public CartLauncherItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        PlayerEntity p = ctx.getPlayer();
        if (p == null) return ActionResult.PASS;
        BlockPos pos = ctx.getBlockPos();
        if (!ctx.getWorld().getBlockState(pos).isIn(BlockTags.RAILS)) {
            if (!ctx.getWorld().isClient()) Abilities.warn(p, "Use this on a rail.");
            return ActionResult.FAIL;
        }
        if (!(ctx.getWorld() instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        if (!Abilities.has(p, Items.TNT, 1)) {
            Abilities.warn(p, "You need TNT.");
            return ActionResult.FAIL;
        }
        TntMinecartEntity cart = EntityType.TNT_MINECART.create(sw, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (cart == null) return ActionResult.FAIL;
        cart.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, p.getYaw(), 0);
        Vec3d dir = p.getRotationVec(1f).multiply(1, 0, 1).normalize().multiply(1.6);
        cart.setVelocity(dir);
        sw.spawnEntity(cart);
        cart.prime(null);
        Abilities.take(p, Items.TNT, 1);
        sw.playSound(null, pos, SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.PLAYERS, 1f, 1f);
        p.getItemCooldownManager().set(new ItemStack(this), 100);
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        tooltip.accept(Text.literal("Use on a rail: launch a primed TNT cart").formatted(Formatting.GRAY));
    }
}
