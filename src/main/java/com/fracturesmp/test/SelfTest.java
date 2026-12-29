package com.fracturesmp.test;

import com.fracturesmp.FractureMod;
import com.fracturesmp.story.StoryDirector;
import com.fracturesmp.story.StoryState;
import com.fracturesmp.world.BuildQueue;
import com.fracturesmp.world.Cities;
import com.fracturesmp.world.Regions;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.Heightmap;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;

/**
 * Real-terrain self test (run with -Dfracture.selftest=true on a normal world):
 * plays the whole story with the autopilot, builds every region, renders pictures of each one, then stops the server.
 */
public final class SelfTest {
    private SelfTest() {}

    private static int phase = 0;
    private static int ticks = 0;
    private static long startMs;

    public static void register() {
        if (!Boolean.getBoolean("fracture.selftest")) return;
        ServerLifecycleEvents.SERVER_STARTED.register(server -> phase = 1);
        ServerTickEvents.END_SERVER_TICK.register(SelfTest::tick);
    }

    private static void tick(MinecraftServer server) {
        if (phase == 0) return;
        ticks++;
        ServerWorld w = server.getOverworld();
        StoryState s = StoryState.get(server);
        switch (phase) {
            case 1 -> {
                startMs = System.currentTimeMillis();
                BuildQueue.budgetPerTick = 60000;
                FakePlayer hero = FakePlayer.get(w);
                hero.changeGameMode(GameMode.CREATIVE);
                BlockPos spawn = w.getSpawnPoint().getPos();
                hero.refreshPositionAndAngles(spawn.getX(), spawn.getY(), spawn.getZ(), 0, 0);
                StoryDirector.testHero = hero;
                StoryDirector.autopilot = 2;
                StoryDirector.start(server, hero, spawn);
                FractureMod.LOG.info("SELFTEST: story started at {}", spawn);
                phase = 2;
            }
            case 2 -> {
                if ((s.finished && !s.flags.contains("_s2_pending")) || ticks > 20 * 60 * 60) {
                    FractureMod.LOG.info("SELFTEST: story ended '{}' at arc {} after {} s", s.ending, s.arc, (System.currentTimeMillis() - startMs) / 1000);
                    StoryDirector.autopilot = 0;
                    StoryDirector.testHero = null;
                    for (Regions.Region r : Regions.ALL) {
                        if (!s.regionsBuilt.contains(r.id()) && !s.regionsQueued.contains(r.id())) {
                            s.regionsQueued.add(r.id());
                            Cities.queue(w, r.id(), Regions.center(s, r), () -> s.regionsBuilt.add(r.id()));
                        }
                    }
                    phase = 3;
                }
            }
            case 3 -> {
                if (!BuildQueue.idle()) return;
                for (Regions.Region r : Regions.ALL) {
                    if (r.id().equals("hamlets")) continue;
                    int radius = switch (r.id()) {
                        case "crossroads" -> 125;
                        case "ashlands", "engine_waste" -> 110;
                        case "forge" -> 120;
                        default -> 85;
                    };
                    BlockPos c = Regions.center(s, r);
                    if (r.id().equals("forge")) c = c.add(0, 0, 40);
                    iso(w, c, radius, "iso_" + r.id() + ".png");
                }
                StringBuilder sb = new StringBuilder();
                sb.append("seed=").append(w.getSeed()).append('\n');
                sb.append("ending=").append(s.ending).append(" arc=").append(s.arc).append('\n');
                sb.append("regions=").append(s.regionsBuilt).append('\n');
                sb.append("buildErrors=").append(BuildQueue.errors).append('\n');
                sb.append("entrances=").append(com.fracturesmp.world.Entrances.report(server.getOverworld())).append('\n');
                sb.append("underworld=").append(server.getWorld(com.fracturesmp.story.Dims.UNDERWORLD) != null ? "present" : "MISSING").append('\n');
                sb.append("tradingpost=").append(s.flags.contains("shop_spawned_quartermaster") ? "open" : "MISSING").append('\n');
                sb.append("missions=").append(s.flags.stream().filter(f -> f.endsWith("_ok") || f.endsWith("_failed")).sorted().toList()).append('\n');
                sb.append("seconds=").append((System.currentTimeMillis() - startMs) / 1000).append('\n');
                try {
                    Files.writeString(new File("selftest_result.txt").toPath(), sb.toString());
                } catch (Exception ignored) {
                }
                FractureMod.LOG.info("SELFTEST DONE:\n{}", sb);
                phase = 4;
                server.stop(false);
            }
            default -> {
            }
        }
    }

    /** An isometric picture of an area: every exposed block face, shaded, back to front. */
    public static void iso(ServerWorld w, BlockPos c, int r, String file) {
        iso(w, c, r, file, 2);
    }

    public static void iso(ServerWorld w, BlockPos c, int r, String file, int px) {
        int size = 2 * r;
        int[][] top = new int[size][size];
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int dx = 0; dx < size; dx++)
            for (int dz = 0; dz < size; dz++) {
                int x = c.getX() - r + dx, z = c.getZ() - r + dz;
                w.getChunk(x >> 4, z >> 4);
                top[dx][dz] = w.getTopY(Heightmap.Type.WORLD_SURFACE, x, z) - 1;
                minY = Math.min(minY, top[dx][dz]);
                maxY = Math.max(maxY, top[dx][dz]);
            }
        int floor = Math.max(minY - 6, w.getBottomY());
        int width = size * 2 * px * 2 + 8, height = 2 * size * px + (maxY - floor + 2) * px * 2 + 8;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int sky = 0x9CC7F0;
        for (int i = 0; i < width; i++) for (int j = 0; j < height; j++) img.setRGB(i, j, sky);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int sum = 0; sum <= 2 * (size - 1); sum++) {
            for (int dx = Math.max(0, sum - size + 1); dx <= Math.min(size - 1, sum); dx++) {
                int dz = sum - dx;
                int x = c.getX() - r + dx, z = c.getZ() - r + dz;
                for (int y = floor; y <= top[dx][dz]; y++) {
                    m.set(x, y, z);
                    BlockState st = w.getBlockState(m);
                    if (st.isAir()) continue;
                    boolean upOpen = !w.getBlockState(m.up()).isOpaque();
                    boolean southOpen = !w.getBlockState(m.south()).isOpaque();
                    boolean eastOpen = !w.getBlockState(m.east()).isOpaque();
                    if (!upOpen && !southOpen && !eastOpen && y != floor) continue;
                    int rgb = st.getMapColor(w, m).color;
                    if (rgb == 0) rgb = 0x707070;
                    int sx = (dx - dz) * px * 2 + width / 2;
                    int sy = (dx + dz) * px - (y - floor) * px * 2 + (maxY - floor + 2) * px * 2 + 2;
                    // top face, left (south) face, right (east) face
                    fill(img, sx - 2 * px, sy - px, 4 * px, px, shade(rgb, upOpen ? 1.0 : 0.85));
                    fill(img, sx - 2 * px, sy, 2 * px, 2 * px, shade(rgb, 0.78));
                    fill(img, sx, sy, 2 * px, 2 * px, shade(rgb, 0.62));
                }
            }
        }
        try {
            javax.imageio.ImageIO.write(img, "png", new File(file));
        } catch (Exception e) {
            FractureMod.LOG.error("iso render failed", e);
        }
    }

    private static int shade(int rgb, double f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f)), g = Math.min(255, (int) (((rgb >> 8) & 255) * f)), b = Math.min(255, (int) ((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    private static void fill(BufferedImage img, int x, int y, int w, int h, int rgb) {
        for (int i = x; i < x + w; i++)
            for (int j = y; j < y + h; j++)
                if (i >= 0 && j >= 0 && i < img.getWidth() && j < img.getHeight()) img.setRGB(i, j, rgb);
    }
}
