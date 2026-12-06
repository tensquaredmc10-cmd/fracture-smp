package com.fracturesmp.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Letterbox bars that slide in for cutscenes, with a subtitle in the lower bar. */
public final class CinemaOverlay {
    private CinemaOverlay() {}

    static boolean on = false;
    static String subtitle = "";
    private static float amount = 0f;
    private static long last = System.nanoTime();

    static void set(boolean show, String text) {
        on = show;
        subtitle = text == null ? "" : text;
    }

    static void render(DrawContext ctx) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1.0e9f);
        last = now;
        amount = on ? Math.min(1f, amount + dt * 2.5f) : Math.max(0f, amount - dt * 2.5f);
        if (amount <= 0f) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        int bar = (int) (h * 0.13f * amount);
        ctx.fill(0, 0, w, bar, 0xFF000000);
        ctx.fill(0, h - bar, w, h, 0xFF000000);
        if (on && !subtitle.isEmpty() && amount > 0.9f) {
            MinecraftClient mc = MinecraftClient.getInstance();
            ctx.drawCenteredTextWithShadow(mc.textRenderer, subtitle, w / 2, h - bar / 2 - 4, 0xFFE8E8E8);
        }
    }
}
