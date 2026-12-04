package com.fracturesmp.item;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.story.StoryState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/** Sculk Spy Net: place a relay; it pings you when anyone not sneaking moves within 12 blocks. Break it to stop it. */
public class SculkRelayItem extends Item {
    public SculkRelayItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext ctx) {
        PlayerEntity p = ctx.getPlayer();
        if (p == null) return ActionResult.PASS;
        BlockPos pos = ctx.getBlockPos().offset(ctx.getSide());
        if (!ctx.getWorld().getBlockState(pos).isReplaceable()) return ActionResult.FAIL;
        if (!(ctx.getWorld() instanceof ServerWorld sw)) return ActionResult.SUCCESS;
        sw.setBlockState(pos, Blocks.SCULK_SENSOR.getDefaultState());
        StoryState s = StoryState.get(sw.getServer());
        StoryState.Relay r = new StoryState.Relay();
        r.owner = NbtX.getUuid(p, );
        r.pos = pos;
        s.relays.add(r);
        s.markDirty();
        ctx.getStack().decrementUnlessCreative(1, p);
        p.sendMessage(Text.literal("Sculk relay online.").formatted(Formatting.DARK_AQUA), true);
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        tooltip.accept(Text.literal("Pings you when someone moves near it").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Sneaking players and wool hide from it").formatted(Formatting.DARK_GRAY));
    }
}
