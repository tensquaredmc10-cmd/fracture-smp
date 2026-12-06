package com.fracturesmp.story;

import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/** The dimensions the story visits: the Overworld, the Nether, the End and the story's own Underworld. */
public final class Dims {
    private Dims() {}

    public static final RegistryKey<World> UNDERWORLD = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "underworld"));
    public static final RegistryKey<World> FORGE = RegistryKey.of(RegistryKeys.WORLD, Identifier.of("fracture", "the_forge"));

    public static RegistryKey<World> key(String dim) {
        return switch (dim) {
            case "nether" -> World.NETHER;
            case "end" -> World.END;
            case "underworld" -> UNDERWORLD;
            case "forge" -> FORGE;
            default -> World.OVERWORLD;
        };
    }

    public static ServerWorld world(MinecraftServer server, String dim) {
        ServerWorld w = server.getWorld(key(dim));
        return w != null ? w : server.getOverworld();
    }

    public static String name(String dim) {
        return switch (dim) {
            case "nether" -> "the Nether";
            case "end" -> "the End";
            case "underworld" -> "the Underworld";
            case "forge" -> "the Forge";
            default -> "the Overworld";
        };
    }
}
