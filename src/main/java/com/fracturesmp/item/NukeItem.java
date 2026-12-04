package com.fracturesmp.item;

import com.fracturesmp.story.StoryState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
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

/** Nuke Strike: one use in the whole game. Levels a base. */
public class NukeItem extends Item {
    public NukeItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!(world instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        HitResult hr = user.raycast(250, 0f, false);
        if (hr.getType() != HitResult.Type.BLOCK) {
            Abilities.warn(user, "No target in range (250 blocks).");
            return ActionResult.FAIL;
        }
        Strikes.nuke(sw, ((BlockHitResult) hr).getBlockPos().toCenterPos(), user);
        sw.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ENTITY_WITHER_SPAWN, SoundCategory.PLAYERS, 2f, 0.5f);
        StoryState s = StoryState.get(sw.getServer());
        if (s.started && !s.finished) {
            s.fear = Math.min(100, s.fear + 30);
            s.flags.add("used_nuke");
            s.markDirty();
        }
        stack.decrementUnlessCreative(1, user);
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        tooltip.accept(Text.literal("One use. Ever.").formatted(Formatting.DARK_RED));
    }
}
