package com.fracturesmp.client.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Untraceable SMP picture (cover-scaled) instead of the rotating panorama on the title screen and menus. */
@Mixin({Screen.class, TitleScreen.class})
public abstract class MenuBackgroundMixin {
    private static final Identifier BG = Identifier.of("fracture", "textures/gui/menu_background.png");
    private static final int TW = 1920, TH = 1080;

    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true, require = 0)
    private void fracture$background(DrawContext context, float delta, CallbackInfo ci) {
        Screen self = (Screen) (Object) this;
        int w = self.width, h = self.height;
        float scale = Math.max(w / (float) TW, h / (float) TH);
        int dw = Math.round(TW * scale), dh = Math.round(TH * scale);
        context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, BG, (w - dw) / 2, (h - dh) / 2, 0f, 0f, dw, dh, TW, TH, TW, TH);
        ci.cancel();
    }
}
