package com.fracturesmp.item;

import com.fracturesmp.story.StoryData;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

/** A page from the Architect's log. Use it to read. */
public class LorePageItem extends Item {
    public LorePageItem(Settings settings) {
        super(settings);
    }

    public static ItemStack page(int n) {
        ItemStack s = new ItemStack(ModItems.LORE_PAGE);
        net.minecraft.nbt.NbtCompound nbt = new net.minecraft.nbt.NbtCompound();
        nbt.putInt("page", n);
        s.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
        s.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Lore Page " + n).formatted(Formatting.GOLD));
        return s;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            int n = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt().getInt("page");
            user.sendMessage(Text.literal("--- The Architect's Log, page " + n + " ---").formatted(Formatting.GOLD), false);
            for (String line : StoryData.lorePage(n)) user.sendMessage(Text.literal(line).formatted(Formatting.YELLOW, Formatting.ITALIC), false);
        }
        return TypedActionResult.success(stack);
    }
}
