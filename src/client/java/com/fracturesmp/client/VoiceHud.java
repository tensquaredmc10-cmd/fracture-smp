package com.fracturesmp.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/** The push-to-talk key and the little voice indicator above the hotbar. */
public final class VoiceHud {
    private VoiceHud() {}

    public static KeyBinding TALK;

    public static void register() {
        TALK = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.fracture.talk", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, KeyBinding.Category.create(com.fracturesmp.FractureMod.id("main"))));
    }

    static boolean held(MinecraftClient mc) {
        if (mc.currentScreen == null) return TALK.isPressed();
        if (!(mc.currentScreen instanceof DialogueScreen)) return false;
        InputUtil.Key k = KeyBindingHelper.getBoundKeyOf(TALK);
        return k.getCategory() == InputUtil.Type.KEYSYM && GLFW.glfwGetKey(mc.getWindow().getHandle(), k.getCode()) == GLFW.GLFW_PRESS;
    }

    public static void tick(MinecraftClient mc) {
        if (mc.player == null) return;
        boolean down = held(mc);
        if (down && VoiceInput.state != VoiceInput.State.LISTENING) VoiceInput.press();
        if (!down && VoiceInput.state == VoiceInput.State.LISTENING) VoiceInput.release();
    }

    public static void render(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        var tr = mc.textRenderer;
        int W = ctx.getScaledWindowWidth(), H = ctx.getScaledWindowHeight();
        int y = H - 64;
        String line = null;
        int col = 0xFFFFFFFF;
        switch (VoiceInput.state) {
            case LISTENING -> {
                long t = System.currentTimeMillis() / 300;
                line = (t % 2 == 0 ? "● " : "○ ") + "Listening...";
                col = 0xFFFF5A4E;
                int bw = 80, bx = (W - bw) / 2;
                ctx.fill(bx, y + 11, bx + bw, y + 13, 0x66000000);
                ctx.fill(bx, y + 11, bx + Math.round(bw * VoiceInput.level), y + 13, 0xFFFF5A4E);
            }
            case THINKING -> line = "…";
            case DOWNLOADING -> {
                line = VoiceInput.status + " " + Math.round(VoiceInput.progress * 100) + "%";
                int bw = 120, bx = (W - bw) / 2;
                ctx.fill(bx, y + 11, bx + bw, y + 13, 0x66000000);
                ctx.fill(bx, y + 11, bx + Math.round(bw * VoiceInput.progress), y + 13, UiKit.GOLD);
            }
            case LOADING -> line = VoiceInput.status;
            case ERROR -> {
                if (System.currentTimeMillis() - VoiceInput.lastHeardAt < 6000) {
                    line = VoiceInput.status;
                    col = 0xFFD0433A;
                } else VoiceInput.state = VoiceInput.State.IDLE;
            }
            case IDLE -> {
                if (System.currentTimeMillis() - VoiceInput.lastHeardAt < 4000) {
                    line = VoiceInput.lastHeard.isEmpty() ? VoiceInput.status : "🎙 " + VoiceInput.lastHeard;
                    col = 0xFFE8E4EE;
                }
            }
        }
        if (line == null || line.isEmpty()) return;
        int w = tr.getWidth(line);
        ctx.fill((W - w) / 2 - 6, y - 3, (W + w) / 2 + 6, y + 10, 0x99000000);
        ctx.drawTextWithShadow(tr, net.minecraft.text.Text.literal(line), (W - w) / 2, y, col);
    }
}
