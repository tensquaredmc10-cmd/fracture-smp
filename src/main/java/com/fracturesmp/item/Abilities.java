package com.fracturesmp.item;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Shared helpers: every ability costs real vanilla materials. */
public final class Abilities {
    private Abilities() {}

    public static boolean has(PlayerEntity p, Item item, int count) {
        return p.isCreative() || p.getInventory().count(item) >= count;
    }

    public static void take(PlayerEntity p, Item item, int count) {
        if (p.isCreative()) return;
        int left = count;
        for (int i = 0; i < p.getInventory().size() && left > 0; i++) {
            ItemStack s = p.getInventory().getStack(i);
            if (s.isOf(item)) {
                int n = Math.min(left, s.getCount());
                s.decrement(n);
                left -= n;
            }
        }
    }

    public static void warn(PlayerEntity p, String msg) {
        p.sendMessage(Text.literal(msg).formatted(Formatting.RED), true);
    }
}
