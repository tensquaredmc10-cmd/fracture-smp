package com.fracturesmp.client.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.LogoDrawer;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Swaps the MINECRAFT logo on the title screen for the Untraceable SMP logo. */
@Mixin(LogoDrawer.class)
public class LogoDrawerMixin {
    private static final Identifier FRACTURE_LOGO = Identifier.of("fracture", "textures/gui/logo.png");
    private static final int TW = 1024, TH = 229;

    @Inject(method = "draw(Lnet/minecraft/client/gui/DrawContext;IFI)V", at = @At("HEAD"), cancellable = true)
    private void fracture$drawLogo(DrawContext context, int screenWidth, float alpha, int y, CallbackInfo ci) {
        int w = 320, h = w * TH / TW;
        int x = screenWidth / 2 - w / 2;
        context.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, FRACTURE_LOGO, x, y - 6, 0f, 0f, w, h, TW, TH, TW, TH,
                net.minecraft.util.math.ColorHelper.getWhite(alpha));
        ci.cancel();
    }
}
