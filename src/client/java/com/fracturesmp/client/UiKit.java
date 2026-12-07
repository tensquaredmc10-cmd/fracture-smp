package com.fracturesmp.client;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Drawing helpers for the dark cinematic screens (kept in one place so the 1.21.11 port only touches this file). */
public final class UiKit {
    private UiKit() {}

    public static final int GOLD = 0xFFD9A441;
    public static final int RED = 0xFFB3261E;
    public static final int INK = 0xFF07060A;
    public static final int MUTED = 0xFF8C8794;

    public static int alpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 255) * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (argb & 0xFFFFFF);
    }

    public static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    /** A dark glass panel with a thin accent line on top. */
    public static void panel(DrawContext ctx, int x1, int y1, int x2, int y2, int accent, float a) {
        ctx.fillGradient(x1, y1, x2, y2, alpha(0xE6101016, a), alpha(0xF0060508, a));
        ctx.fill(x1, y1, x2, y1 + 1, alpha(0xFF000000 | accent, a));
        ctx.fill(x1, y2 - 1, x2, y2, alpha(0x40FFFFFF, a));
    }

    /** Horizontal line that fades out at both ends. */
    public static void rule(DrawContext ctx, int x1, int x2, int y, int color, float a) {
        int mid = (x1 + x2) / 2;
        int seg = Math.max(1, (x2 - x1) / 24);
        for (int x = x1; x < x2; x += seg) {
            float f = 1f - Math.abs((x - mid) / (float) Math.max(1, (x2 - x1) / 2));
            ctx.fill(x, y, Math.min(x2, x + seg), y + 1, alpha(0xFF000000 | (color & 0xFFFFFF), a * f));
        }
    }

    public static void text(DrawContext ctx, TextRenderer tr, String s, int x, int y, int color) {
        ctx.drawTextWithShadow(tr, Text.literal(s), x, y, color);
    }

    public static void text(DrawContext ctx, TextRenderer tr, Text s, int x, int y, int color) {
        ctx.drawTextWithShadow(tr, s, x, y, color);
    }

    /** Text drawn at a larger scale (titles and names). */
    public static void big(DrawContext ctx, TextRenderer tr, String s, int x, int y, float scale, int color) {
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawTextWithShadow(tr, Text.literal(s), 0, 0, color);
        ctx.getMatrices().popMatrix();
    }

    /** The face (plus hat layer) of a skin, with a soft coloured glow frame. */
    public static void portrait(DrawContext ctx, Identifier skin, int x, int y, int size, int color, float a) {
        for (int i = 4; i >= 1; i--)
            ctx.fill(x - i * 2, y - i * 2, x + size + i * 2, y + size + i * 2, alpha(0xFF000000 | color, a * 0.09f * (5 - i)));
        ctx.fill(x - 1, y - 1, x + size + 1, y + size + 1, alpha(0xFF000000 | color, a));
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, skin, x, y, 8.0F, 8.0F, size, size, 8, 8, 64, 64);
        ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, skin, x, y, 40.0F, 8.0F, size, size, 8, 8, 64, 64);
        ctx.fillGradient(x, y + size / 2, x + size, y + size, 0x00000000, alpha(0x66000000, a));
    }

    public static void item(DrawContext ctx, TextRenderer tr, ItemStack st, int x, int y) {
        if (st.isEmpty()) return;
        ctx.drawItem(st, x, y);
        ctx.drawStackOverlay(tr, st, x, y);
    }

    public static void itemTooltip(DrawContext ctx, TextRenderer tr, ItemStack st, int x, int y) {
        ctx.drawItemTooltip(tr, st, x, y);
    }

    public static void playClick(float pitch) {
        net.minecraft.client.MinecraftClient.getInstance().getSoundManager().play(
                net.minecraft.client.sound.PositionedSoundInstance.master(net.minecraft.sound.SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.35f));
    }

    public static void playTick() {
        net.minecraft.client.MinecraftClient.getInstance().getSoundManager().play(
                net.minecraft.client.sound.PositionedSoundInstance.master(net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(), 1.8f, 0.08f));
    }
}
