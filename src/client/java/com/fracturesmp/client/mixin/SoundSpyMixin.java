package com.fracturesmp.client.mixin;

import com.fracturesmp.client.SoundSpy;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Feeds every sound the game starts to the /fracturesounds detector (works whether play() returns nothing or a result). */
@Mixin(SoundSystem.class)
public abstract class SoundSpyMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At("HEAD"), require = 0)
    private void fracture$spy(SoundInstance sound, CallbackInfo ci) {
        SoundSpy.heard(sound);
    }

    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)Lnet/minecraft/client/sound/SoundSystem$PlayResult;", at = @At("HEAD"), require = 0)
    private void fracture$spyResult(SoundInstance sound, CallbackInfoReturnable<?> cir) {
        SoundSpy.heard(sound);
    }
}
