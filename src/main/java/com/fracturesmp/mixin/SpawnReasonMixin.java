package com.fracturesmp.mixin;

import net.minecraft.entity.EntityData;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.world.LocalDifficulty;
import net.minecraft.world.ServerWorldAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks mobs that natural spawning made, so the mob limit only thins those (never trial chambers, dungeons or eggs). */
@Mixin(MobEntity.class)
public abstract class SpawnReasonMixin {
    @Inject(method = "initialize", at = @At("HEAD"))
    private void fracture$markNatural(ServerWorldAccess world, LocalDifficulty difficulty, SpawnReason reason, EntityData data, CallbackInfoReturnable<EntityData> cir) {
        if (reason == SpawnReason.NATURAL || reason == SpawnReason.CHUNK_GENERATION)
            ((MobEntity) (Object) this).addCommandTag("fracture_natural");
    }
}
