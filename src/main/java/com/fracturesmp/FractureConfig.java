package com.fracturesmp;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** config/fracture.properties: autoStart=true, buildSpeed=3500 (blocks per tick). */
public final class FractureConfig {
    private FractureConfig() {}

    public static boolean autoStart = true;
    /** true = hardcore story (death ends it). false = practice: you respawn and the story carries on. */
    public static boolean oneLife = true;
    /** Multiplies army size and how many enemies are on the field at once in war battles (0.5 = half, 2 = double). */
    public static double battleScale = 1.5;
    /** What enemy bots drop when they die: full (default, everything they carry), balanced or none. */
    public static String botDrops = "full";
    /** Most vanilla hostile mobs (zombies, skeletons, creepers...) allowed around a player at once. -1 = vanilla. */
    public static int mobCap = 4;

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("fracture.properties");
        Properties p = new Properties();
        try {
            if (Files.exists(file)) try (var in = Files.newInputStream(file)) {
                p.load(in);
            }
            autoStart = Boolean.parseBoolean(p.getProperty("autoStart", "true"));
            com.fracturesmp.world.BuildQueue.budgetPerTick = Integer.parseInt(p.getProperty("buildSpeed", "3500"));
            battleScale = Double.parseDouble(p.getProperty("battleScale", "1.5"));
            oneLife = Boolean.parseBoolean(p.getProperty("oneLife", "true"));
            botDrops = p.getProperty("botDrops", "full").trim().toLowerCase();
            mobCap = Integer.parseInt(p.getProperty("mobCap", "4").trim());
            p.setProperty("mobCap", String.valueOf(mobCap));
            p.setProperty("botDrops", botDrops);
            p.setProperty("oneLife", String.valueOf(oneLife));
            p.setProperty("battleScale", String.valueOf(battleScale));
            p.setProperty("autoStart", String.valueOf(autoStart));
            p.setProperty("buildSpeed", String.valueOf(com.fracturesmp.world.BuildQueue.budgetPerTick));
            try (var out = Files.newOutputStream(file)) {
                p.store(out, "Untraceable SMP settings");
            }
        } catch (Exception e) {
            LOG.warn("Could not read config/fracture.properties", e);
        }
    }

    private static final org.slf4j.Logger LOG = FractureMod.LOG;
}
