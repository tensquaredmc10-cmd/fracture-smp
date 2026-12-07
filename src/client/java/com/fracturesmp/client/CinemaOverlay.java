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

    static void render(DrawContext ctx, float delta) {
        if (CinemaCamera.active) {
            on = true;
            subtitle = CinemaCamera.subtitle();
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - last) / 1.0e9f);
        last = now;
        amount = on ? Math.min(1f, amount + dt * 2.5f) : Math.max(0f, amount - dt * 2.5f);
        if (amount <= 0f) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        float black = CinemaCamera.black(delta);
        if (black > 0.01f) ctx.fill(0, 0, w, h, ((int) (black * 255) << 24));
        int bar = (int) (h * 0.13f * amount);
        ctx.fill(0, 0, w, bar, 0xFF000000);
        ctx.fill(0, h - bar, w, h, 0xFF000000);
        float sa = CinemaCamera.active ? CinemaCamera.subtitleAlpha(delta) : 1f;
        if (on && !subtitle.isEmpty() && amount > 0.9f && sa > 0.05f) {
            MinecraftClient mc = MinecraftClient.getInstance();
            int a = Math.max(8, Math.round(sa * 255));
            ctx.drawCenteredTextWithShadow(mc.textRenderer, subtitle, w / 2, h - bar / 2 - 4 + Math.round((1 - sa) * 4), (a << 24) | 0xE8E8E8);
        }
    }
}
