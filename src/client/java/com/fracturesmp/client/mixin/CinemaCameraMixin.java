package com.fracturesmp.client.mixin;

import com.fracturesmp.client.CinemaCamera;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** During a cutscene the camera is placed every frame straight from the smooth path: no tick stepping, no lag. */
@Mixin(Camera.class)
public abstract class CinemaCameraMixin {
    @Shadow protected abstract void setPos(Vec3d pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("TAIL"))
    private void fracture$cinemaFrame(CallbackInfo ci) {
        double[] f = CinemaCamera.frame();
        if (f == null) return;
        setRotation((float) f[3], (float) f[4]);
        setPos(new Vec3d(f[0], f[1], f[2]));
    }
}
