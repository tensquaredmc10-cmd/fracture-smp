package com.fracturesmp;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** config/fracture.properties: autoStart=true, buildSpeed=3500 (blocks per tick). */
public final class FractureConfig {
    private FractureConfig() {}

    public static boolean autoStart = true;
    /** Multiplies army size and how many enemies are on the field at once in war battles (0.5 = half, 2 = double). */
    public static double battleScale = 1.0;

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("fracture.properties");
        Properties p = new Properties();
        try {
            if (Files.exists(file)) try (var in = Files.newInputStream(file)) {
                p.load(in);
            }
            autoStart = Boolean.parseBoolean(p.getProperty("autoStart", "true"));
            com.fracturesmp.world.BuildQueue.budgetPerTick = Integer.parseInt(p.getProperty("buildSpeed", "3500"));
            battleScale = Double.parseDouble(p.getProperty("battleScale", "1.0"));
            p.setProperty("battleScale", String.valueOf(battleScale));
            p.setProperty("autoStart", String.valueOf(autoStart));
            p.setProperty("buildSpeed", String.valueOf(com.fracturesmp.world.BuildQueue.budgetPerTick));
            try (var out = Files.newOutputStream(file)) {
                p.store(out, "Fracture SMP settings");
            }
        } catch (Exception e) {
            LOG.warn("Could not read config/fracture.properties", e);
        }
    }

    private static final org.slf4j.Logger LOG = FractureMod.LOG;
}
