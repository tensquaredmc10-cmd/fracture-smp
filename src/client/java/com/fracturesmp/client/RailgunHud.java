package com.fracturesmp.client;

import com.fracturesmp.item.RailgunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** While aiming the railgun: a charge bar under the crosshair, then READY. */
public final class RailgunHud {
    private RailgunHud() {}

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        var p = mc.player;
        if (p == null || !p.isUsingItem() || !(p.getActiveItem().getItem() instanceof RailgunItem)) return;
        int used = p.getItemUseTime();
        float f = Math.min(1f, used / (float) RailgunItem.CHARGE);
        int W = ctx.getScaledWindowWidth(), H = ctx.getScaledWindowHeight();
        int bw = 60, x = (W - bw) / 2, y = H / 2 + 14;
        ctx.fill(x - 1, y - 1, x + bw + 1, y + 3, 0x88000000);
        ctx.fill(x, y, x + Math.round(bw * f), y + 2, f >= 1f ? 0xFF55FFFF : 0xFFFFAA00);
        String label = f >= 1f ? "READY - release to fire" : "Charging...";
        int w = mc.textRenderer.getWidth(label);
        ctx.drawTextWithShadow(mc.textRenderer, Text.literal(label), (W - w) / 2, y + 6, f >= 1f ? 0xFF55FFFF : 0xFFFFAA00);
    }
}
