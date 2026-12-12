package com.fracturesmp.client.mixin;

import com.fracturesmp.client.SoundSpy;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Feeds every sound the game starts to the /fracture sounds detector. */
@Mixin(SoundSystem.class)
public abstract class SoundSpyMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At("HEAD"))
    private void fracture$spy(SoundInstance sound, CallbackInfo ci) {
        SoundSpy.heard(sound);
    }
}
