package com.fracturesmp.world;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The cities and wild regions of Fracture. Each building is its own queued task, so terrain is read
 * right before it is built and the work is spread across many ticks.
 */
public final class Cities {
    private Cities() {}

    /** A zone the house generator must leave empty (story arenas, landmarks). */
    record Zone(int x, int z, int r) {
        boolean hits(int px, int pz, int pad) {
            int dx = px - x, dz = pz - z;
            return dx * dx + dz * dz < (r + pad) * (r + pad);
        }
    }

    public static void queue(ServerWorld w, String id, BlockPos c, Runnable done) {
        switch (id) {
            case "crossroads", "outlands" -> crossroads(w, c);
            case "ledger" -> mandate(w, c);
            case "tide_courts" -> fleetHaven(w, c);
            case "ashborn" -> ashlands(w, c);
            case "choir" -> undervault(w, c);
            case "seam" -> edge(w, c);
            case "ironvale" -> ironvale(w, c);
            case "sunreach" -> sunreach(w, c);
            case "fleet_haven" -> fleetHaven(w, c);
            case "mandate" -> mandate(w, c);
            case "forge" -> forge(w, c);
            case "ashlands" -> ashlands(w, c);
            case "edge" -> edge(w, c);
            case "engine_waste" -> engineWaste(w, c);
            case "undervault" -> undervault(w, c);
            case "hamlets" -> hamlets(w, c);
            default -> {
            }
        }
        // after everything else in the region is placed: make sure every doorway still works
        BuildQueue.add(w, p -> {});
        BuildQueue.add(w, Entrances::reopenAll);
        BuildQueue.add(w, p -> done.run());
    }

    // ================================================================ shared layout

    /** A ring-walled city with main roads, towers, gates, lamps and houses on plots. */
    static void walledCity(ServerWorld w, BlockPos c, int r, Palette[] styles, Block wall, Block towerTop, Block banner,
                           List<Zone> keepOut, int seed, boolean square) {
        int cx = c.getX(), cz = c.getZ();
        // walls and towers
        int towers = 12;
        for (int i = 0; i < towers; i++) {
            double a0 = 2 * Math.PI * i / towers, a1 = 2 * Math.PI * (i + 1) / towers;
            int x0 = cx + (int) Math.round(Math.cos(a0) * r), z0 = cz + (int) Math.round(Math.sin(a0) * r);
            int x1 = cx + (int) Math.round(Math.cos(a1) * r), z1 = cz + (int) Math.round(Math.sin(a1) * r);
            if (square) {
                int[][] corners = {{-r, -r}, {r, -r}, {r, r}, {-r, r}};
                if (i >= 4) break;
                x0 = cx + corners[i][0];
                z0 = cz + corners[i][1];
                x1 = cx + corners[(i + 1) % 4][0];
                z1 = cz + corners[(i + 1) % 4][1];
            }
            final int ax = x0, az = z0, bx = x1, bz = z1;
            BuildQueue.add(w, p -> Pieces.wall(p, ax, az, bx, bz, 9, wall, Blocks.STONE_BRICK_SLAB));
            boolean gate = !square && i % 3 == 0; // the gatehouses stand at 0, 90, 180 and 270 degrees
            // tower doors face the city centre, so the ring wall never blocks them
            final Direction in = Math.abs(cx - ax) > Math.abs(cz - az) ? (cx > ax ? Direction.EAST : Direction.WEST) : (cz > az ? Direction.SOUTH : Direction.NORTH);
            if (!gate) BuildQueue.add(w, p -> Pieces.roundTower(p, ax, az, 4, 16, wall, towerTop, banner, in));
        }
        // gates
        BuildQueue.add(w, p -> Pieces.gatehouse(p, cx, cz - r, true, wall, banner, Direction.SOUTH));
        BuildQueue.add(w, p -> Pieces.gatehouse(p, cx, cz + r, true, wall, banner, Direction.NORTH));
        BuildQueue.add(w, p -> Pieces.gatehouse(p, cx - r, cz, false, wall, banner, Direction.EAST));
        BuildQueue.add(w, p -> Pieces.gatehouse(p, cx + r, cz, false, wall, banner, Direction.WEST));
        // main roads
        BuildQueue.add(w, p -> Roads.street(p, cx, cz - r, cx, cz + r, 5, styles[0].path()));
        BuildQueue.add(w, p -> Roads.street(p, cx - r, cz, cx + r, cz, 5, styles[0].path()));
        // ring road
        BuildQueue.add(w, p -> {
            int rr = (int) (r * 0.6);
            if (square) {
                for (int i = -rr; i <= rr; i++) {
                    Roads.pave(p, cx + i, cz - rr, 3, styles[0].path());
                    Roads.pave(p, cx + i, cz + rr, 3, styles[0].path());
                    Roads.pave(p, cx - rr, cz + i, 3, styles[0].path());
                    Roads.pave(p, cx + rr, cz + i, 3, styles[0].path());
                }
            } else for (int a = 0; a < 360; a += 1) {
                int x = cx + (int) Math.round(Math.cos(Math.toRadians(a)) * rr), z = cz + (int) Math.round(Math.sin(Math.toRadians(a)) * rr);
                Roads.pave(p, x, z, 3, styles[0].path());
            }
        });
        // outer lane just inside the walls
        BuildQueue.add(w, p -> {
            int ro = (int) (r * 0.84);
            if (square) {
                for (int i = -ro; i <= ro; i++) {
                    Roads.pave(p, cx + i, cz - ro, 2, styles[0].path());
                    Roads.pave(p, cx + i, cz + ro, 2, styles[0].path());
                    Roads.pave(p, cx - ro, cz + i, 2, styles[0].path());
                    Roads.pave(p, cx + ro, cz + i, 2, styles[0].path());
                }
            } else for (double a = 0; a < 360; a += 0.6) {
                int x = cx + (int) Math.round(Math.cos(Math.toRadians(a)) * ro), z = cz + (int) Math.round(Math.sin(Math.toRadians(a)) * ro);
                Roads.pave(p, x, z, 2, styles[0].path());
            }
        });
        // lamps along roads
        BuildQueue.add(w, p -> {
            for (int o = 12; o < r - 6; o += 12) {
                Pieces.lamp(p, cx + 4, cz + o, Blocks.SPRUCE_FENCE);
                Pieces.lamp(p, cx - 4, cz - o, Blocks.SPRUCE_FENCE);
                Pieces.lamp(p, cx + o, cz - 4, Blocks.SPRUCE_FENCE);
                Pieces.lamp(p, cx - o, cz + 4, Blocks.SPRUCE_FENCE);
            }
        });
        // ---- lots: an occupancy grid so houses line every street without overlapping
        int size = 2 * r + 1;
        boolean[][] used = new boolean[size][size];
        int ring = (int) (r * 0.6);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                double d = square ? Math.max(Math.abs(x), Math.abs(z)) : Math.sqrt(x * x + z * z);
                boolean road = Math.abs(x) <= 3 || Math.abs(z) <= 3 || Math.abs(d - ring) <= 2 || Math.abs(d - (int) (r * 0.84)) <= 1
                        || (d > 26 && Math.abs(Math.abs(x) - Math.abs(z)) <= 2); // diagonal streets
                boolean outside = d > r - 8;
                boolean zone = false;
                for (Zone zn : keepOut) if (zn.hits(x, z, 2)) zone = true;
                used[x + r][z + r] = road || outside || zone;
            }
        // pave the diagonal streets
        BuildQueue.add(w, p -> {
            for (int i = 26; i < r - 8; i++) {
                int[][] dirs = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
                for (int[] dd : dirs) {
                    double k = square ? i : i / Math.sqrt(2);
                    int x = (int) Math.round(dd[0] * k), z = (int) Math.round(dd[1] * k);
                    boolean blocked = false;
                    for (Zone zn : keepOut) if (zn.hits(x, z, 0)) blocked = true;
                    if (!blocked) Roads.pave(p, cx + x, cz + z, 3, styles[0].path());
                }
            }
        });
        Random rnd = new Random(seed);
        int placed = 0;
        for (int pass = 0; pass < 3; pass++) {
            int step = pass == 0 ? 2 : 1;
            for (int gx = -r; gx <= r; gx += step)
                for (int gz = -r; gz <= r; gz += step) {
                    int hw = (pass == 0 ? 8 : pass == 1 ? 6 : 5) + rnd.nextInt(3), hd = (pass == 0 ? 7 : pass == 1 ? 6 : 5) + rnd.nextInt(3);
                    if (!free(used, r, gx - 1, gz - 1, gx + hw, gz + hd)) continue;
                    Direction door = facing(used, r, gx, gz, hw, hd);
                    if (door == null) continue; // only lots that touch a street
                    for (int x = gx - 1; x <= gx + hw; x++) for (int z = gz - 1; z <= gz + hd; z++) used[x + r][z + r] = true;
                    Palette pal = styles[rnd.nextInt(styles.length)];
                    double dist = Math.sqrt((gx + hw / 2.0) * (gx + hw / 2.0) + (gz + hd / 2.0) * (gz + hd / 2.0));
                    int floors = 1 + rnd.nextInt(dist < r * 0.5 ? 3 : 2);
                    final int fx = cx + gx, fz = cz + gz, fw = hw, fd = hd;
                    final long sd = rnd.nextLong();
                    final Direction dr = door;
                    BuildQueue.add(w, p -> Pieces.house(p.seed(sd), pal, fx, fz, fw, fd, floors, dr));
                    placed++;
                }
        }
        // trees and small gardens in the gaps that are left
        for (int i = 0; i < r * 2; i++) {
            int x = rnd.nextInt(2 * r - 20) - r + 10, z = rnd.nextInt(2 * r - 20) - r + 10;
            if (!free(used, r, x - 2, z - 2, x + 2, z + 2)) continue;
            for (int a = x - 2; a <= x + 2; a++) for (int b = z - 2; b <= z + 2; b++) used[a + r][b + r] = true;
            final int tx = cx + x, tz = cz + z;
            final boolean flowers = rnd.nextInt(3) == 0;
            BuildQueue.add(w, p -> {
                if (flowers) {
                    int g = p.ground(tx, tz);
                    for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) p.set(tx + a, g, tz + b, Pieces.st(new Block[]{Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.ALLIUM}[Math.abs(a * 3 + b) % 4]));
                } else Pieces.tree(p, tx, tz, Blocks.OAK_LOG, Blocks.OAK_LEAVES, 4 + p.rnd.nextInt(2));
            });
        }
        com.fracturesmp.FractureMod.LOG.info("City at {} planned with {} houses", c, placed);
    }

    private static boolean free(boolean[][] used, int r, int x1, int z1, int x2, int z2) {
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                if (x < -r || z < -r || x > r || z > r) return false;
                if (used[x + r][z + r]) return false;
            }
        return true;
    }

    /** Which side of the lot faces a street (within 3 blocks), or null if the lot is landlocked. */
    private static Direction facing(boolean[][] used, int r, int x0, int z0, int w, int d) {
        int midX = x0 + w / 2, midZ = z0 + d / 2;
        Direction best = null;
        int bestGap = 99;
        int[][] probes = {{midX, z0 - 1, 0, -1}, {midX, z0 + d, 0, 1}, {x0 - 1, midZ, -1, 0}, {x0 + w, midZ, 1, 0}};
        Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 6; k++) {
                int x = probes[i][0] + probes[i][2] * k, z = probes[i][1] + probes[i][3] * k;
                if (x < -r || z < -r || x > r || z > r) break;
                if (isStreet(x, z, r)) {
                    if (k < bestGap) {
                        bestGap = k;
                        best = dirs[i];
                    }
                    break;
                }
            }
        }
        return best;
    }

    private static int ringOf(int r) {
        return (int) (r * 0.6);
    }

    private static boolean isStreet(int x, int z, int r) {
        double d = Math.sqrt(x * x + z * z);
        int outer = (int) (r * 0.84);
        return Math.abs(x) <= 3 || Math.abs(z) <= 3 || Math.abs(d - ringOf(r)) <= 2 || Math.abs(Math.max(Math.abs(x), Math.abs(z)) - ringOf(r)) <= 2
                || Math.abs(d - outer) <= 1 || Math.abs(Math.max(Math.abs(x), Math.abs(z)) - outer) <= 1
                || (d > 26 && Math.abs(Math.abs(x) - Math.abs(z)) <= 2);
    }

    static void plaza(ServerWorld w, int cx, int cz, int r, Block a, Block b) {
        BuildQueue.add(w, p -> {
            int y = p.ground(cx, cz);
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++) {
                    if (x * x + z * z > r * r) continue;
                    int g = p.ground(cx + x, cz + z);
                    for (int yy = Math.min(g, y - 1); yy < y; yy++) p.set(cx + x, yy, cz + z, Pieces.st(Blocks.STONE));
                    p.set(cx + x, y - 1, cz + z, Pieces.st(((x + z) & 3) == 0 ? b : a));
                    for (int yy = y; yy < Math.max(y + 6, g + 2); yy++) p.set(cx + x, yy, cz + z, Pieces.AIR);
                }
            for (int i = 0; i < 12; i++) {
                double ang = i * Math.PI / 6;
                Pieces.lamp(p, cx + (int) Math.round(Math.cos(ang) * (r - 2)), cz + (int) Math.round(Math.sin(ang) * (r - 2)), Blocks.SPRUCE_FENCE);
            }
        });
    }

    // ================================================================ Crossroads (spawn, the Covenant)

    static void crossroads(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 104, false, new int[1]);
        List<Zone> keep = new ArrayList<>();
        keep.add(new Zone(0, 0, 24));      // plaza + story arena
        keep.add(new Zone(0, -57, 28));    // Covenant keep
        keep.add(new Zone(52, 46, 28));    // colosseum
        keep.add(new Zone(-50, 34, 22));   // market
        keep.add(new Zone(-52, -40, 14));  // gardens
        plaza(w, cx, cz, 22, Blocks.POLISHED_ANDESITE, Blocks.CHISELED_STONE_BRICKS);
        walledCity(w, c, 100, new Palette[]{Palette.COVENANT, Palette.TIMBER, Palette.STONE}, Blocks.STONE_BRICKS, Blocks.POLISHED_ANDESITE, Blocks.BLUE_BANNER, keep, 1001, false);
        // the Covenant keep: a walled castle around an open throne courtyard
        BuildQueue.add(w, p -> Keep.build(p, cx, cz - 57, 24, 24, Blocks.STONE_BRICKS, Blocks.BLUE_BANNER, Palette.COVENANT));
        BuildQueue.add(w, p -> Pieces.colosseum(p, cx + 52, cz + 46, 16, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE_SLAB));
        for (int i = 0; i < 6; i++) {
            final int sx = cx - 62 + (i % 3) * 9, sz = cz + 24 + (i / 3) * 9;
            final Block w1 = new Block[]{Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.YELLOW_WOOL, Blocks.GREEN_WOOL, Blocks.PURPLE_WOOL, Blocks.ORANGE_WOOL}[i];
            BuildQueue.add(w, p -> Pieces.stall(p, sx, sz, w1, Blocks.WHITE_WOOL));
        }
        BuildQueue.add(w, p -> Pieces.well(p, cx - 50, cz + 46));
        BuildQueue.add(w, p -> Pieces.fountain(p, cx + 26, cz + 26, p.ground(cx + 26, cz + 26)));
        BuildQueue.add(w, p -> Pieces.fountain(p, cx - 26, cz - 26, p.ground(cx - 26, cz - 26)));
        // gardens
        for (int i = 0; i < 6; i++) {
            final int tx = cx - 60 + (i % 3) * 8, tz = cz - 46 + (i / 3) * 10;
            BuildQueue.add(w, p -> Pieces.tree(p, tx, tz, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES, 5));
        }
        // farms outside the walls
        BuildQueue.add(w, p -> Pieces.farm(p, cx + 112, cz - 46, 16, 12));
        BuildQueue.add(w, p -> Pieces.farm(p, cx - 130, cz + 20, 16, 12));
        BuildQueue.add(w, p -> Pieces.farm(p, cx + 24, cz + 112, 12, 16));
        BuildQueue.add(w, p -> Pieces.farm(p, cx - 40, cz - 120, 14, 12));
        BuildQueue.add(w, p -> Pieces.farm(p, cx + 112, cz + 30, 12, 14));
    }

    // ================================================================ Ironvale (warlords' fortress)

    static void ironvale(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 70, true, new int[1]);
        List<Zone> keep = new ArrayList<>();
        keep.add(new Zone(0, 0, 18));
        keep.add(new Zone(-30, 30, 14)); // training yard
        plaza(w, cx, cz, 16, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.GILDED_BLACKSTONE);
        walledCity(w, c, 66, new Palette[]{Palette.IRONVALE, Palette.STONE}, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.BLACKSTONE, Blocks.RED_BANNER, keep, 2002, true);
        // the citadel: a huge tower at the heart of the city
        BuildQueue.add(w, p -> Pieces.roundTower(p, cx, cz, 9, 46, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE, Blocks.RED_BANNER));
        BuildQueue.add(w, p -> {
            int y = p.ground(cx - 30, cz + 30);
            p.foundation(cx - 42, cz + 18, cx - 18, cz + 42, y, Pieces.st(Blocks.COBBLED_DEEPSLATE), 6);
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 12; z++) {
                p.set(cx - 30 + x, y - 1, cz + 30 + z, Pieces.st(Blocks.SAND));
                if (Math.abs(x) == 12 || Math.abs(z) == 12) p.set(cx - 30 + x, y, cz + 30 + z, Pieces.st(Blocks.DARK_OAK_FENCE));
            }
            for (int i = 0; i < 6; i++) {
                int x = cx - 38 + i * 3, z = cz + 24;
                p.set(x, y, z, Pieces.st(Blocks.HAY_BLOCK));
                p.set(x, y + 1, z, Pieces.st(Blocks.HAY_BLOCK));
                p.set(x, y + 2, z, Pieces.st(Blocks.CARVED_PUMPKIN));
            }
            p.set(cx - 30, y, cz + 38, Pieces.st(Blocks.ANVIL));
            p.set(cx - 28, y, cz + 38, Pieces.st(Blocks.GRINDSTONE));
            p.set(cx - 26, y, cz + 38, Pieces.st(Blocks.SMITHING_TABLE));
            p.set(cx - 32, y, cz + 38, Pieces.st(Blocks.BLAST_FURNACE));
        });
        BuildQueue.add(w, p -> {
            int y = p.ground(cx + 30, cz + 30);
            for (int x = 26; x <= 34; x++) for (int z = 26; z <= 34; z++) p.set(cx + x, y - 1, cz + z, Pieces.st(Blocks.MAGMA_BLOCK));
            p.set(cx + 30, y - 1, cz + 30, Pieces.st(Blocks.LAVA));
        });
    }

    // ================================================================ Sunreach (merchant queen's city)

    static void sunreach(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 74, false, new int[1]);
        List<Zone> keep = new ArrayList<>();
        keep.add(new Zone(0, 0, 24));
        keep.add(new Zone(-36, -10, 16)); // bazaar
        keep.add(new Zone(48, 0, 8));     // lighthouse
        plaza(w, cx, cz, 14, Blocks.SMOOTH_SANDSTONE, Blocks.CHISELED_RED_SANDSTONE);
        walledCity(w, c, 70, new Palette[]{Palette.SUNREACH}, Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.YELLOW_BANNER, keep, 3003, false);
        // palace with a golden-banded dome
        BuildQueue.add(w, p -> {
            int y = p.avgGround(cx - 12, cz - 30, cx + 12, cz - 14);
            p.foundation(cx - 14, cz - 32, cx + 14, cz - 14, y, Pieces.st(Blocks.SMOOTH_SANDSTONE), 24);
            for (int x = -12; x <= 12; x++) for (int z = -30; z <= -16; z++) {
                boolean edge = Math.abs(x) == 12 || z == -30 || z == -16;
                p.set(cx + x, y - 1, cz + z, Pieces.st(Blocks.SMOOTH_QUARTZ));
                for (int k = 0; k < 8; k++) p.set(cx + x, y + k, cz + z, edge ? (k % 4 == 2 && x % 3 == 0 ? Pieces.st(Blocks.YELLOW_STAINED_GLASS) : Pieces.st(Blocks.CUT_SANDSTONE)) : Pieces.AIR);
                p.set(cx + x, y + 8, cz + z, Pieces.st(Blocks.SMOOTH_SANDSTONE));
            }
            for (int k = 0; k < 3; k++) p.set(cx, y + k, cz - 16, Pieces.AIR);
            p.set(cx, y, cz - 28, Pieces.st(Blocks.GOLD_BLOCK));
            p.set(cx, y + 1, cz - 28, Pieces.stairs(Blocks.QUARTZ_STAIRS, Direction.SOUTH, false));
            Pieces.dome(p, cx, y + 9, cz - 23, 8, Blocks.WHITE_TERRACOTTA, Blocks.GOLD_BLOCK);
        });
        for (int i = 0; i < 8; i++) {
            final int sx = cx - 46 + (i % 4) * 7, sz = cz - 20 + (i / 4) * 9;
            final Block w1 = i % 2 == 0 ? Blocks.ORANGE_WOOL : Blocks.MAGENTA_WOOL;
            BuildQueue.add(w, p -> Pieces.stall(p, sx, sz, w1, Blocks.YELLOW_WOOL));
        }
        BuildQueue.add(w, p -> Pieces.lighthouse(p, cx + 48, cz));
        for (int i = 0; i < 10; i++) {
            final double a = i * Math.PI / 5;
            final int tx = cx + (int) (Math.cos(a) * 19), tz = cz + (int) (Math.sin(a) * 19);
            BuildQueue.add(w, p -> Pieces.tree(p, tx, tz, Blocks.JUNGLE_LOG, Blocks.JUNGLE_LEAVES, 6));
        }
        BuildQueue.add(w, p -> Pieces.fountain(p, cx, cz, p.ground(cx, cz)));
    }

    // ================================================================ Fleet Haven (pirate town on stilts)

    static void fleetHaven(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Random rnd = new Random(4004);
        // a deck of boardwalks on posts, wherever there is water or land
        BuildQueue.add(w, p -> {
            for (int x = -44; x <= 44; x++) for (int z = -30; z <= 30; z++) {
                boolean walk = Math.abs(z) % 15 <= 1 || Math.abs(x) % 22 <= 1;
                if (!walk) continue;
                int y = Math.max(p.surface(cx + x, cz + z), p.ground(cx + x, cz + z));
                p.set(cx + x, y, cz + z, Pieces.st(Blocks.SPRUCE_PLANKS));
                for (int k = 1; k < 4; k++) p.set(cx + x, y + k, cz + z, Pieces.AIR);
                if ((x + z) % 10 == 0) for (int k = 1; k < 9; k++) {
                    BlockPos b = new BlockPos(cx + x, y - k, cz + z);
                    if (p.w.getBlockState(b).isOpaque()) break;
                    p.set(b, Pieces.log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
                }
                if ((x * 7 + z * 3) % 29 == 0) p.set(cx + x, y + 1, cz + z, Pieces.st(Blocks.SPRUCE_FENCE));
                if ((x * 7 + z * 3) % 58 == 0) p.set(cx + x, y + 2, cz + z, Pieces.st(Blocks.LANTERN));
            }
        });
        for (int i = 0; i < 22; i++) {
            final int hx = cx - 40 + rnd.nextInt(76), hz = cz - 26 + rnd.nextInt(48);
            if (Math.abs((hz - cz)) % 15 <= 3) continue;
            final long s = rnd.nextLong();
            BuildQueue.add(w, p -> {
                int y = Math.max(p.surface(hx + 3, hz + 3), p.ground(hx + 3, hz + 3)) + 1;
                for (int x = 0; x < 7; x++) for (int z = 0; z < 6; z++) {
                    for (int k = 1; k < 10; k++) {
                        BlockPos b = new BlockPos(hx + x, y - k, hz + z);
                        if ((x == 0 || x == 6) && (z == 0 || z == 5)) {
                            if (p.w.getBlockState(b).isOpaque()) break;
                            p.set(b, Pieces.log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
                        }
                    }
                }
                Pieces.house(p.seed(s), Palette.FLEET, hx, hz, 7, 6, 1 + (int) (s & 1), Direction.SOUTH);
            });
        }
        BuildQueue.add(w, p -> Pieces.pier(p, cx, cz + 30, Direction.SOUTH, 30));
        BuildQueue.add(w, p -> Pieces.pier(p, cx - 30, cz + 30, Direction.SOUTH, 22));
        BuildQueue.add(w, p -> Pieces.ship(p, cx - 14, cz + 52, 24, Blocks.DARK_OAK_PLANKS, Blocks.BLACK_WOOL));
        BuildQueue.add(w, p -> Pieces.ship(p, cx + 22, cz + 48, 20, Blocks.SPRUCE_PLANKS, Blocks.WHITE_WOOL));
        BuildQueue.add(w, p -> Pieces.roundTower(p, cx + 40, cz - 24, 3, 22, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.BLACK_BANNER));
        BuildQueue.add(w, p -> Pieces.lighthouse(p, cx - 46, cz + 28));
    }

    // ================================================================ The Mandate (orderly law town)

    static void mandate(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 68, true, new int[1]);
        List<Zone> keep = new ArrayList<>();
        keep.add(new Zone(0, 0, 24));
        keep.add(new Zone(50, 40, 16));
        walledCity(w, c, 64, new Palette[]{Palette.MANDATE, Palette.STONE}, Blocks.STONE_BRICKS, Blocks.SMOOTH_STONE, Blocks.WHITE_BANNER, keep, 5005, true);
        BuildQueue.add(w, p -> Pieces.roundTower(p, cx - 40, cz - 40, 4, 22, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_STONE, Blocks.WHITE_BANNER));
        BuildQueue.add(w, p -> Pieces.roundTower(p, cx + 40, cz - 40, 4, 22, Blocks.SMOOTH_QUARTZ, Blocks.SMOOTH_STONE, Blocks.WHITE_BANNER));
    }

    // ================================================================ The Forge (volcano)

    static void forge(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz - 20, 46, false, new int[1]);
        BuildQueue.add(w, p -> Pieces.volcano(p, cx, cz + 80, 46, 52));
        for (int i = 0; i < 4; i++) {
            final int hx = cx - 30 + i * 16, hz = cz - 30;
            final long s = 6006 + i;
            final int floors = 1 + (i % 2);
            BuildQueue.add(w, p -> Pieces.house(p.seed(s), Palette.FORGE, hx, hz, 9, 8, floors, Direction.SOUTH));
        }
        BuildQueue.add(w, p -> Roads.street(p, cx, cz - 60, cx, cz - 12, 3, Blocks.POLISHED_BLACKSTONE));
    }

    // ================================================================ The Ashlands (burned ruins)

    static void ashlands(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 112, false, new int[1], Blocks.COARSE_DIRT.getDefaultState());
        BuildQueue.add(w, p -> {
            for (int x = -110; x <= 110; x += 1) for (int z = -110; z <= 110; z += 1) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 110 || d < 46) continue;
                if (p.rnd.nextInt(100) > 70 - (int) (d / 3)) continue;
                int g = p.ground(cx + x, cz + z) - 1;
                int roll = p.rnd.nextInt(10);
                p.set(cx + x, g, cz + z, Pieces.st(roll < 4 ? Blocks.COARSE_DIRT : roll < 7 ? Blocks.BLACKSTONE : roll < 9 ? Blocks.BASALT : Blocks.MAGMA_BLOCK));
                p.set(cx + x, g + 1, cz + z, p.rnd.nextInt(40) == 0 ? Pieces.st(Blocks.FIRE) : Pieces.AIR);
            }
        });
        Random rnd = new Random(7007);
        for (int i = 0; i < 24; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 50 + rnd.nextDouble() * 60;
            final int hx = cx + (int) (Math.cos(a) * d), hz = cz + (int) (Math.sin(a) * d);
            if (Math.abs(hx - (cx + 40)) < 22 && Math.abs(hz - (cz + 45)) < 10) continue; // railway
            final long s = rnd.nextLong();
            BuildQueue.add(w, p -> Pieces.ruinHouse(p.seed(s), hx, hz, 6 + (int) (s & 3), 6 + (int) ((s >> 2) & 3)));
        }
        for (int i = 0; i < 30; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 48 + rnd.nextDouble() * 60;
            final int bx = cx + (int) (Math.cos(a) * d), bz = cz + (int) (Math.sin(a) * d);
            final int h = 4 + rnd.nextInt(10);
            BuildQueue.add(w, p -> {
                int g = p.ground(bx, bz);
                for (int k = 0; k < h; k++) p.set(bx, g + k, bz, Pieces.log(Blocks.BASALT, Direction.Axis.Y));
            });
        }
    }

    // ================================================================ The Edge

    static void edge(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 30, false, new int[1]);
        Terraform.patch(w, cx - 40, cz + 30, 10);
        BuildQueue.add(w, p -> Pieces.camp(p.seed(8008), cx - 40, cz + 30, Blocks.GRAY_WOOL));
        BuildQueue.add(w, p -> {
            for (int i = 0; i < 40; i++) {
                int x = cx + p.rnd.nextInt(160) - 80, z = cz + p.rnd.nextInt(160) - 80;
                if (Math.abs(x - cx) < 14 && Math.abs(z - cz) < 14) continue;
                int g = p.ground(x, z);
                int h = 10 + p.rnd.nextInt(50);
                Block b = new Block[]{Blocks.BEDROCK, Blocks.END_STONE, Blocks.OBSIDIAN, Blocks.CRYING_OBSIDIAN, Blocks.PURPUR_BLOCK}[p.rnd.nextInt(5)];
                for (int k = 0; k < h; k++) p.set(x, g + k, z, Pieces.st(b));
                if (p.rnd.nextInt(3) == 0) for (int k = 0; k < 6; k++) p.set(x + k, g + h, z, Pieces.st(b));
            }
            for (int i = 0; i < 10; i++) {
                int x = cx + p.rnd.nextInt(120) - 60, z = cz + p.rnd.nextInt(120) - 60, y = p.ground(x, z) + 25 + p.rnd.nextInt(20);
                for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -3; dy <= 0; dy++)
                    if (dx * dx + dz * dz + dy * dy * 2 <= 10) p.set(x + dx, y + dy, z + dz, Pieces.st(dy == 0 ? Blocks.GRASS_BLOCK : Blocks.END_STONE));
            }
        });
    }

    // ================================================================ The Hollow Engine's wasteland

    static void engineWaste(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        Terraform.site(w, cx, cz, 34, false, new int[1]);
        BuildQueue.add(w, p -> {
            for (int i = 0; i < 18; i++) {
                double a = p.rnd.nextDouble() * Math.PI * 2, d = 30 + p.rnd.nextDouble() * 60;
                int x = cx + (int) (Math.cos(a) * d), z = cz + (int) (Math.sin(a) * d);
                int g = p.ground(x, z);
                int h = 8 + p.rnd.nextInt(18);
                for (int k = 0; k < h; k++) for (int dx = 0; dx <= (k < h / 2 ? 1 : 0); dx++) p.set(x + dx, g + k, z, Pieces.st(k % 5 == 4 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN));
            }
            for (int x = -90; x <= 90; x += 1) for (int z = -90; z <= 90; z += 1) {
                double d = Math.sqrt(x * x + z * z);
                if (d < 26 || d > 90 || p.rnd.nextInt(3) != 0) continue;
                int g = p.ground(cx + x, cz + z) - 1;
                p.set(cx + x, g, cz + z, Pieces.st(p.rnd.nextInt(4) == 0 ? Blocks.SOUL_SOIL : Blocks.GRAVEL));
                p.set(cx + x, g + 1, cz + z, Pieces.AIR);
            }
        });
    }

    // ================================================================ The Undervault (tunnels)

    static void undervault(ServerWorld w, BlockPos c) {
        int cx = c.getX(), cz = c.getZ();
        BuildQueue.add(w, p -> {
            int y = p.ground(cx, cz) - 30;
            tunnel(p, cx, y, cz + 12, cx, y - 4, cz + 34);
            tunnel(p, cx, y, cz, cx + 40, y - 2, cz - 10);
            tunnel(p, cx, y, cz, cx - 36, y - 2, cz + 6);
            int[][] rooms = {{cx + 40, cz - 10}, {cx - 36, cz + 6}};
            for (int[] r : rooms) {
                for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) for (int k = -1; k <= 4; k++) {
                    boolean shell = Math.abs(x) == 5 || Math.abs(z) == 5 || k == -1 || k == 4;
                    p.set(r[0] + x, y - 2 + k, r[1] + z, shell ? Pieces.st(Blocks.DEEPSLATE_BRICKS) : Pieces.AIR);
                }
                p.set(r[0], y - 2, r[1], Pieces.st(Blocks.SOUL_LANTERN));
                p.set(r[0] + 3, y - 2, r[1] + 3, Pieces.st(Blocks.BARREL));
                p.set(r[0] - 3, y - 2, r[1] + 3, Pieces.st(Blocks.SCULK_SHRIEKER));
            }
        });
    }

    static void tunnel(Plan p, int x0, int y0, int z0, int x1, int y1, int z1) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        for (int i = 0; i <= steps; i++) {
            int x = x0 + (x1 - x0) * i / Math.max(1, steps), z = z0 + (z1 - z0) * i / Math.max(1, steps), y = y0 + (y1 - y0) * i / Math.max(1, steps);
            for (int a = -2; a <= 2; a++) for (int k = -1; k <= 4; k++) {
                boolean shell = Math.abs(a) == 2 || k == -1 || k == 4;
                int xx = Math.abs(x1 - x0) >= Math.abs(z1 - z0) ? x : x + a;
                int zz = Math.abs(x1 - x0) >= Math.abs(z1 - z0) ? z + a : z;
                p.set(xx, y + k, zz, shell ? Pieces.st(i % 9 == 0 && k == 3 ? Blocks.SOUL_LANTERN : Blocks.COBBLED_DEEPSLATE) : Pieces.AIR);
            }
        }
    }

    // ================================================================ hamlets and waystations along the roads

    static void hamlets(ServerWorld w, BlockPos c) {
        // one hamlet halfway along each road out of the Crossroads, set a little off the road
        java.util.List<int[]> list = new java.util.ArrayList<>();
        for (Regions.Region r : Regions.ALL) {
            if (r.id().equals("crossroads") || r.id().equals("hamlets")) continue;
            double len = Math.sqrt((double) r.x() * r.x() + (double) r.z() * r.z());
            double f = Math.min(0.5, 420 / len);
            list.add(new int[]{(int) Math.round(r.x() * f - r.z() / len * 28), (int) Math.round(r.z() * f + r.x() / len * 28)});
        }
        int[][] spots = list.toArray(new int[0][]);
        Random rnd = new Random(9009);
        for (int[] s : spots) {
            int hx = c.getX() + s[0], hz = c.getZ() + s[1];
            Terraform.patch(w, hx, hz, 24);
            BuildQueue.add(w, p -> Pieces.well(p, hx, hz));
            for (int i = 0; i < 4; i++) {
                final int x = hx + (i % 2 == 0 ? -12 : 4), z = hz + (i < 2 ? -12 : 4);
                final long seed = rnd.nextLong();
                final Palette pal = new Palette[]{Palette.TIMBER, Palette.STONE, Palette.COVENANT}[i % 3];
                BuildQueue.add(w, p -> Pieces.house(p.seed(seed), pal, x, z, 8, 7, 1 + (int) (seed & 1), Direction.SOUTH));
            }
            BuildQueue.add(w, p -> Pieces.farm(p, hx + 16, hz - 8, 10, 10));
        }
    }
}
