package com.fracturesmp.item;

import com.fracturesmp.story.StoryState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.World;

import java.util.List;

/** Orbital Strike Cannon remote: mark a spot up to 200 blocks away; 64 TNT rains from the sky 3 s later. */
public class OrbitalMarkerItem extends Item {
    public OrbitalMarkerItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        if (!Abilities.has(user, Items.TNT, 64)) {
            Abilities.warn(user, "The cannon needs 64 TNT loaded.");
            return ActionResult.FAIL;
        }
        boolean forged = com.fracturesmp.story.ForgeSmith.forgedOsc(stack);
        int range = forged ? 400 : 200;
        HitResult hr = user.raycast(range, 0f, false);
        if (hr.getType() != HitResult.Type.BLOCK) {
            Abilities.warn(user, "No target in range (" + range + " blocks).");
            return ActionResult.FAIL;
        }
        Abilities.take(user, Items.TNT, 64);
        if (forged) Strikes.annihilate(sw, ((BlockHitResult) hr).getBlockPos().up().toCenterPos(), user);
        else Strikes.orbital(sw, ((BlockHitResult) hr).getBlockPos().up().toCenterPos(), user);
        sw.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 1f, 0.6f);
        user.getItemCooldownManager().set(new ItemStack(this), 20 * (forged ? 600 : 300));
        StoryState s = StoryState.get(sw.getServer());
        if (s.started && !s.finished) {
            s.fear = Math.min(100, s.fear + 5);
            s.markDirty();
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        if (com.fracturesmp.story.ForgeSmith.forgedOsc(stack)) {
            tooltip.accept(Text.literal("Marks a target up to 400 blocks away").formatted(Formatting.GRAY));
            tooltip.accept(Text.literal("Bores to bedrock, then levels everything around it").formatted(Formatting.DARK_RED));
            tooltip.accept(Text.literal("Costs 64 TNT. 10 minute cooldown.").formatted(Formatting.DARK_GRAY));
            return;
        }
        tooltip.accept(Text.literal("Marks a target up to 200 blocks away").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Costs 64 TNT. 5 minute cooldown.").formatted(Formatting.DARK_GRAY));
    }
}
