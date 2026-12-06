package com.fracturesmp.item;

import com.fracturesmp.story.Codex;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.OpenWrittenBookS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** The Untraceable Codex: right-click to read everything you've learned. It rewrites itself every time you open it. */
public class CodexItem extends Item {
    public CodexItem(Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (user instanceof ServerPlayerEntity p) {
            stack.set(DataComponentTypes.WRITTEN_BOOK_CONTENT, new WrittenBookContentComponent(
                    RawFilteredPair.of("The Untraceable Codex"), "You", 0, Codex.pages(p.getServer()), true));
            p.playerScreenHandler.sendContentUpdates();
            p.currentScreenHandler.sendContentUpdates();
            p.networkHandler.sendPacket(new OpenWrittenBookS2CPacket(hand));
        }
        return TypedActionResult.success(stack, world.isClient);
    }
}
