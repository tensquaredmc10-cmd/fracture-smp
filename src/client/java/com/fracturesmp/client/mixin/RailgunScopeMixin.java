package com.fracturesmp.client.mixin;

import com.fracturesmp.item.RailgunItem;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Aiming the handheld railgun looks through a scope, exactly like a spyglass (zoom, overlay, slower mouse). */
@Mixin(PlayerEntity.class)
public abstract class RailgunScopeMixin {
    @Inject(method = "isUsingSpyglass", at = @At("HEAD"), cancellable = true)
    private void fracture$railgunScope(CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity self = (PlayerEntity) (Object) this;
        if (self.isUsingItem() && self.getActiveItem().getItem() instanceof RailgunItem) cir.setReturnValue(true);
    }
}
