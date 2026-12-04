package com.fracturesmp.entity;

import com.fracturesmp.FractureMod;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEntities {
    private ModEntities() {}

    public static final EntityType<FighterEntity> FIGHTER = Registry.register(
            Registries.ENTITY_TYPE,
            FractureMod.id("fighter"),
            EntityType.Builder.<FighterEntity>create(FighterEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .maxTrackingRange(10)
                    .build(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.ENTITY_TYPE, FractureMod.id("fighter"))));

    public static void register() {
        FabricDefaultAttributeRegistry.register(FIGHTER, FighterEntity.createAttributes());
    }
}
