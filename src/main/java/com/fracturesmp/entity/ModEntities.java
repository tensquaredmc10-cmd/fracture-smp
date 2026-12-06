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

    /** The cutscene camera: an invisible stand that syncs its position every tick, for smooth camera moves. */
    public static final EntityType<net.minecraft.entity.decoration.ArmorStandEntity> CAMERA = Registry.register(
            Registries.ENTITY_TYPE,
            FractureMod.id("camera"),
            EntityType.Builder.<net.minecraft.entity.decoration.ArmorStandEntity>create(net.minecraft.entity.decoration.ArmorStandEntity::new, SpawnGroup.MISC)
                    .dimensions(0.1F, 0.1F)
                    .eyeHeight(0.05F)
                    .maxTrackingRange(16)
                    .trackingTickInterval(1)
                    .build(net.minecraft.registry.RegistryKey.of(net.minecraft.registry.RegistryKeys.ENTITY_TYPE, FractureMod.id("camera"))));

    public static void register() {
        FabricDefaultAttributeRegistry.register(CAMERA, net.minecraft.entity.decoration.ArmorStandEntity.createArmorStandAttributes());
        FabricDefaultAttributeRegistry.register(FIGHTER, FighterEntity.createAttributes());
    }
}
