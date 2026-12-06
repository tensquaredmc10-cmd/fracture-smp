package com.fracturesmp.story;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChainBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

import java.util.Random;

/**
 * Set pieces for the story's other dimensions: the sealed gate under the forge, the Cinder Keep in the Nether,
 * the Underworld (arrival hall, ash ruins, the First Forge and its hidden heart), and the Far Shore observatory in the End.
 * Everything is carved and built when the story reaches it, like the overworld regions.
 */
public final class DimStructures {
    private DimStructures() {}

    /** Where the Underworld's hub (arrival hall) and the First Forge are, so later pieces can tunnel to them. */
    private static BlockPos hub = null, forge = null;

    /** @return true if this type is one of ours (and was built). */
    public static boolean build(ServerWorld w, String type, BlockPos c, Structures.Result r) {
        switch (type) {
            case "undergate" -> undergate(w, c, r);
            case "cinder_keep" -> cinderKeep(w, c, r);
            case "uw_hall" -> hall(w, c, r);
            case "uw_ruins" -> ruins(w, c, r);
            case "uw_forge" -> firstForge(w, c, r);
            case "uw_vault" -> heartVault(w, c, r);
            case "observatory" -> observatory(w, c, r);
            case "rift" -> rift(w, c, r);
            case "true_forge" -> trueForge(w, c, r);
            default -> {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private static void set(ServerWorld w, BlockPos p, BlockState s) {
        w.setBlockState(p, s, Block.NOTIFY_LISTENERS);
    }

    private static void set(ServerWorld w, BlockPos p, Block b) {
        set(w, p, b.getDefaultState());
    }

    private static void box(ServerWorld w, BlockPos a, BlockPos b, BlockState s) {
        for (int x = Math.min(a.getX(), b.getX()); x <= Math.max(a.getX(), b.getX()); x++)
            for (int y = Math.min(a.getY(), b.getY()); y <= Math.max(a.getY(), b.getY()); y++)
                for (int z = Math.min(a.getZ(), b.getZ()); z <= Math.max(a.getZ(), b.getZ()); z++) set(w, new BlockPos(x, y, z), s);
    }

    /** Carve an ellipsoid cavern: air inside, a floor at c.y-1, natural walls kept. Lava and water inside are removed. */
    private static void cavern(ServerWorld w, BlockPos c, int rx, int ry, int rz, BlockState floor, BlockState sub, Random rnd) {
        for (int x = -rx; x <= rx; x++)
            for (int z = -rz; z <= rz; z++) {
                double h = 1 - (x * x) / (double) (rx * rx) - (z * z) / (double) (rz * rz);
                if (h < 0) continue;
                int top = (int) (ry * Math.sqrt(h)) + rnd.nextInt(2);
                for (int y = 0; y <= top; y++) set(w, c.add(x, y, z), Blocks.AIR);
                set(w, c.add(x, -1, z), floor);
                set(w, c.add(x, -2, z), sub);
                set(w, c.add(x, top + 1, z), sub); // a sealed ceiling, so no lava or water leaks in
            }
    }

    /** A 3-wide, 4-tall tunnel with a floor between two points (straight line on the floor level of a). */
    private static void tunnel(ServerWorld w, BlockPos a, BlockPos b, BlockState floor, BlockState lining) {
        int steps = (int) Math.ceil(Math.sqrt(a.getSquaredDistance(b)));
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : i / (double) steps;
            int x = (int) Math.round(a.getX() + (b.getX() - a.getX()) * t);
            int y = (int) Math.round(a.getY() + (b.getY() - a.getY()) * t);
            int z = (int) Math.round(a.getZ() + (b.getZ() - a.getZ()) * t);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int dy = -1; dy <= 4; dy++) {
                        BlockPos p = new BlockPos(x + dx, y + dy, z + dz);
                        boolean inside = Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= 0 && dy <= 3;
                        if (inside) set(w, p, Blocks.AIR);
                        else if (dy == -1) set(w, p, floor);
                        else {
                            BlockState old = w.getBlockState(p);
                            if (old.isAir() || !old.getFluidState().isEmpty()) set(w, p, lining);
                        }
                    }
            if (i % 9 == 4) set(w, new BlockPos(x, y + 3, z), Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        }
    }

    private static void hangingLantern(ServerWorld w, BlockPos top, int chain) {
        for (int i = 0; i < chain; i++) set(w, top.down(i), Blocks.IRON_CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.Y));
        set(w, top.down(chain), Blocks.SOUL_LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
    }

    private static void chest(ServerWorld w, BlockPos p, Structures.Result r) {
        set(w, p, Blocks.CHEST);
        r.chest = p;
    }

    // ------------------------------------------------------------------ the sealed gate under the forge

    private static void undergate(ServerWorld w, BlockPos c, Structures.Result r) {
        BlockState bricks = Blocks.DEEPSLATE_BRICKS.getDefaultState();
        for (int dx = -6; dx <= 6; dx++)
            for (int dz = -6; dz <= 6; dz++)
                for (int y = -1; y <= 7; y++) {
                    boolean shell = Math.abs(dx) == 6 || Math.abs(dz) == 6 || y == -1 || y == 7;
                    set(w, c.add(dx, y, dz), shell ? (y == -1 && (dx + dz) % 2 == 0 ? Blocks.POLISHED_BLACKSTONE.getDefaultState() : bricks) : Blocks.AIR.getDefaultState());
                }
        // the gate on the north wall: a crying obsidian frame around a seal of black glass and sculk
        for (int dx = -3; dx <= 3; dx++)
            for (int y = 0; y <= 6; y++) {
                boolean frame = Math.abs(dx) == 3 || y == 0 || y == 6;
                set(w, c.add(dx, y, -5), frame ? Blocks.CRYING_OBSIDIAN.getDefaultState() : (y % 2 == 0 ? Blocks.SCULK.getDefaultState() : Blocks.BLACK_STAINED_GLASS.getDefaultState()));
            }
        set(w, c.add(0, 3, -4), Blocks.LODESTONE);
        for (int dx : new int[]{-5, 5}) {
            set(w, c.add(dx, 0, -4), Blocks.SOUL_CAMPFIRE);
            hangingLantern(w, c.add(dx, 6, 0), 2);
        }
        // runes on the floor leading to the gate
        for (int dz = -3; dz <= 4; dz += 2) set(w, c.add(0, -1, dz), Blocks.CHISELED_DEEPSLATE);
        r.center = c;
        r.top = c.add(0, 0, -2);
        Structures.shaft(w, c.add(0, 0, 5));
    }

    // ------------------------------------------------------------------ the Nether: Cinder Keep

    private static void cinderKeep(ServerWorld w, BlockPos c, Structures.Result r) {
        Random rnd = new Random(c.asLong());
        BlockState floor = Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState();
        BlockState wall = Blocks.BLACKSTONE.getDefaultState();
        // a wide bubble of air, cleared of lava, with a floating stone floor held up by basalt pillars
        for (int x = -24; x <= 24; x++)
            for (int z = -24; z <= 24; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 24) continue;
                for (int y = 0; y <= 16; y++) set(w, c.add(x, y, z), Blocks.AIR);
                set(w, c.add(x, 17, z), Blocks.NETHERRACK);
                if (d <= 20) set(w, c.add(x, -1, z), (x + z) % 5 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.getDefaultState() : floor);
                else set(w, c.add(x, -1, z), Blocks.BASALT);
                if (d > 20 && d <= 21) for (int y = 0; y <= 1; y++) set(w, c.add(x, y, z), Blocks.NETHER_BRICK_FENCE);
            }
        for (int x = -18; x <= 18; x += 6)
            for (int z = -18; z <= 18; z += 6)
                if (x * x + z * z <= 400) for (int y = -2; y >= -30; y--) {
                    BlockPos p = c.add(x, y, z);
                    if (!w.getBlockState(p).isAir() && w.getBlockState(p).getFluidState().isEmpty()) break;
                    set(w, p, Blocks.BASALT);
                }
        // the keep: walls, battlements, two towers, a gate facing south
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++) {
                boolean edge = Math.abs(x) == 7 || Math.abs(z) == 7;
                if (!edge) continue;
                boolean gate = z == 7 && Math.abs(x) <= 1;
                for (int y = 0; y <= 6; y++) if (!(gate && y <= 3)) set(w, c.add(x, y, z), y == 6 ? Blocks.POLISHED_BLACKSTONE_BRICK_WALL.getDefaultState() : (rnd.nextInt(6) == 0 ? Blocks.GILDED_BLACKSTONE.getDefaultState() : wall));
            }
        for (int[] t : new int[][]{{-7, -7}, {7, -7}}) {
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int y = 0; y <= 11; y++) {
                        boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        set(w, c.add(t[0] + dx, y, t[1] + dz), edge ? wall : (y == 0 || y == 11 ? floor : Blocks.AIR.getDefaultState()));
                    }
            set(w, c.add(t[0], 12, t[1]), Blocks.SOUL_CAMPFIRE);
        }
        // lava moat lines inside, magma accents, soul fire braziers
        for (int x = -5; x <= 5; x += 10) for (int z = -5; z <= 3; z++) set(w, c.add(x, -1, z), Blocks.MAGMA_BLOCK);
        for (int[] b : new int[][]{{-4, 5}, {4, 5}, {-4, -4}, {4, -4}}) {
            set(w, c.add(b[0], 0, b[1]), Blocks.SOUL_SOIL);
            set(w, c.add(b[0], 1, b[1]), Blocks.SOUL_FIRE);
        }
        // the key on an altar at the back
        box(w, c.add(-1, 0, -5), c.add(1, 0, -4), Blocks.CRYING_OBSIDIAN.getDefaultState());
        chest(w, c.add(0, 1, -5), r);
        for (int y = 0; y <= 4; y++) set(w, c.add(0, y, -7), Blocks.CRYING_OBSIDIAN);
        // four bridges out through the rock, so it can be reached from any direction
        BlockState bridge = Blocks.BLACKSTONE.getDefaultState();
        tunnel(w, c.add(0, 0, 22), c.add(0, 0, 70), bridge, Blocks.BASALT.getDefaultState());
        tunnel(w, c.add(0, 0, -22), c.add(0, 0, -70), bridge, Blocks.BASALT.getDefaultState());
        tunnel(w, c.add(22, 0, 0), c.add(70, 0, 0), bridge, Blocks.BASALT.getDefaultState());
        tunnel(w, c.add(-22, 0, 0), c.add(-70, 0, 0), bridge, Blocks.BASALT.getDefaultState());
        r.center = c;
        r.top = c.add(0, 0, 10);
    }

    // ------------------------------------------------------------------ the Underworld

    private static void hall(ServerWorld w, BlockPos c, Structures.Result r) {
        Random rnd = new Random(c.asLong());
        cavern(w, c, 20, 11, 20, Blocks.POLISHED_BASALT.getDefaultState(), Blocks.BLACKSTONE.getDefaultState(), rnd);
        // the arrival circle
        for (int x = -4; x <= 4; x++)
            for (int z = -4; z <= 4; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= 4.5 && d > 3.5) set(w, c.add(x, -1, z), Blocks.CRYING_OBSIDIAN);
                else if (d <= 3.5) set(w, c.add(x, -1, z), Blocks.POLISHED_BLACKSTONE);
            }
        set(w, c.add(0, -1, 0), Blocks.RESPAWN_ANCHOR);
        // broken pillars and hanging lights
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int px = (int) (Math.cos(a) * 12), pz = (int) (Math.sin(a) * 12);
            int h = 3 + rnd.nextInt(6);
            for (int y = 0; y < h; y++) set(w, c.add(px, y, pz), y == h - 1 ? Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState() : Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
            hangingLantern(w, c.add(px / 2, 9, pz / 2), 2 + rnd.nextInt(3));
        }
        // sculk creeping over the floor near the walls
        for (int i = 0; i < 40; i++) {
            int x = rnd.nextInt(37) - 18, z = rnd.nextInt(37) - 18;
            if (x * x + z * z > 14 * 14 && x * x + z * z < 19 * 19) set(w, c.add(x, -1, z), Blocks.SCULK);
        }
        // the way back: a gate like the one under the forge
        for (int dx = -2; dx <= 2; dx++)
            for (int y = 0; y <= 5; y++) {
                boolean frame = Math.abs(dx) == 2 || y == 0 || y == 5;
                set(w, c.add(dx, y, 17), frame ? Blocks.CRYING_OBSIDIAN.getDefaultState() : Blocks.BLACK_STAINED_GLASS.getDefaultState());
            }
        hub = c;
        r.center = c;
        r.top = c.add(0, 0, 3);
    }

    private static void ruins(ServerWorld w, BlockPos c, Structures.Result r) {
        Random rnd = new Random(c.asLong());
        cavern(w, c, 18, 9, 18, Blocks.COBBLED_DEEPSLATE.getDefaultState(), Blocks.DEEPSLATE.getDefaultState(), rnd);
        // a dead town: broken houses, ash, cobwebs
        int[][] houses = {{-9, -8}, {6, -10}, {-11, 5}, {8, 6}, {0, 11}};
        for (int[] h : houses) {
            int hw = 3 + rnd.nextInt(2);
            for (int dx = -hw; dx <= hw; dx++)
                for (int dz = -hw; dz <= hw; dz++) {
                    boolean edge = Math.abs(dx) == hw || Math.abs(dz) == hw;
                    int height = edge ? rnd.nextInt(5) : 0;
                    for (int y = 0; y < height; y++)
                        set(w, c.add(h[0] + dx, y, h[1] + dz), rnd.nextInt(4) == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS.getDefaultState() : Blocks.DEEPSLATE_BRICKS.getDefaultState());
                    if (!edge && rnd.nextInt(7) == 0) set(w, c.add(h[0] + dx, 0, h[1] + dz), Blocks.COBWEB);
                }
            set(w, c.add(h[0], 0, h[1]), rnd.nextBoolean() ? Blocks.SOUL_CAMPFIRE.getDefaultState() : Blocks.SKELETON_SKULL.getDefaultState());
        }
        for (int i = 0; i < 30; i++) {
            int x = rnd.nextInt(33) - 16, z = rnd.nextInt(33) - 16;
            if (x * x + z * z < 15 * 15) set(w, c.add(x, -1, z), rnd.nextBoolean() ? Blocks.SOUL_SAND.getDefaultState() : Blocks.GRAVEL.getDefaultState());
        }
        for (int i = 0; i < 6; i++) hangingLantern(w, c.add(rnd.nextInt(21) - 10, 8, rnd.nextInt(21) - 10), 1 + rnd.nextInt(3));
        // the old smithy with a chest
        box(w, c.add(-2, -1, -2), c.add(2, -1, 2), Blocks.POLISHED_DEEPSLATE.getDefaultState());
        set(w, c.add(-1, 0, 0), Blocks.ANVIL);
        set(w, c.add(1, 0, 0), Blocks.BLAST_FURNACE);
        chest(w, c.add(0, 0, -1), r);
        if (hub != null) tunnel(w, c, hub, Blocks.COBBLED_DEEPSLATE.getDefaultState(), Blocks.DEEPSLATE_BRICKS.getDefaultState());
        r.center = c;
        r.top = c.add(0, 0, 3);
    }

    private static void firstForge(ServerWorld w, BlockPos c, Structures.Result r) {
        Random rnd = new Random(c.asLong());
        cavern(w, c, 28, 18, 28, Blocks.POLISHED_BLACKSTONE.getDefaultState(), Blocks.BLACKSTONE.getDefaultState(), rnd);
        // a ring of lava channels around the arena, held in by a blackstone rim
        for (int x = -24; x <= 24; x++)
            for (int z = -24; z <= 24; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 19 && d <= 21) {
                    set(w, c.add(x, -1, z), Blocks.LAVA);
                    set(w, c.add(x, -2, z), Blocks.BLACKSTONE);
                } else if (d > 21 && d <= 22) set(w, c.add(x, -1, z), Blocks.POLISHED_BLACKSTONE_BRICKS);
                else if (d <= 19 && (int) d % 4 == 0) set(w, c.add(x, -1, z), Blocks.POLISHED_BLACKSTONE_BRICKS);
            }
        // four bridges across the lava
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
            for (int i = 18; i <= 23; i++)
                for (int s = -1; s <= 1; s++) set(w, c.add(d[0] * i + d[1] * s, -1, d[1] * i + d[0] * s), Blocks.POLISHED_BLACKSTONE_BRICKS);
        // lava falls from the ceiling into the channels
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            BlockPos fall = c.add((int) (Math.cos(a) * 20), 0, (int) (Math.sin(a) * 20));
            for (int y = 18; y >= 0; y--) if (w.getBlockState(fall.up(y)).isAir()) { set(w, fall.up(y), Blocks.LAVA); break; }
        }
        // the great anvil in the centre: the First Forge
        box(w, c.add(-4, 0, -4), c.add(4, 0, 4), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
        box(w, c.add(-3, 1, -2), c.add(3, 1, 2), Blocks.IRON_BLOCK.getDefaultState());
        box(w, c.add(-1, 2, -1), c.add(1, 3, 1), Blocks.IRON_BLOCK.getDefaultState());
        box(w, c.add(-4, 4, -2), c.add(4, 4, 2), Blocks.IRON_BLOCK.getDefaultState());
        set(w, c.add(0, 5, 0), Blocks.CRYING_OBSIDIAN);
        set(w, c.add(0, 6, 0), Blocks.SOUL_CAMPFIRE);
        // pillars with chains and soul lanterns around the arena
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int px = (int) (Math.cos(a) * 15), pz = (int) (Math.sin(a) * 15);
            for (int y = 0; y <= 16; y++) {
                BlockPos p = c.add(px, y, pz);
                if (!w.getBlockState(p).isAir() && y > 0) break;
                set(w, p, y % 5 == 4 ? Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState() : Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
            }
            hangingLantern(w, c.add(px / 2, 15, pz / 2), 3 + rnd.nextInt(4));
            set(w, c.add((int) (Math.cos(a) * 9), -1, (int) (Math.sin(a) * 9)), Blocks.MAGMA_BLOCK);
        }
        if (hub != null) {
            double dx = hub.getX() - c.getX(), dz = hub.getZ() - c.getZ(), len = Math.max(1, Math.sqrt(dx * dx + dz * dz));
            tunnel(w, c.add((int) (dx / len * 26), 0, (int) (dz / len * 26)), hub, Blocks.POLISHED_BLACKSTONE.getDefaultState(), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
        }
        forge = c;
        r.center = c;
        r.top = c.add(0, 0, 10);
    }

    private static void heartVault(ServerWorld w, BlockPos c, Structures.Result r) {
        // a small sealed chamber; reached by a crawlspace from the First Forge's wall that ends in a single cracked block
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++)
                for (int y = -1; y <= 5; y++) {
                    boolean shell = Math.abs(dx) == 4 || Math.abs(dz) == 4 || y == -1 || y == 5;
                    set(w, c.add(dx, y, dz), shell ? Blocks.GILDED_BLACKSTONE.getDefaultState() : Blocks.AIR.getDefaultState());
                }
        for (int dx = -3; dx <= 3; dx += 6)
            for (int dz = -3; dz <= 3; dz += 6) {
                set(w, c.add(dx, 0, dz), Blocks.SOUL_SOIL);
                set(w, c.add(dx, 1, dz), Blocks.SOUL_FIRE);
            }
        box(w, c.add(-1, 0, -1), c.add(1, 0, 1), Blocks.CRYING_OBSIDIAN.getDefaultState());
        chest(w, c.add(0, 1, 0), r);
        if (forge != null) {
            // crawlspace: 1 wide, 2 tall, ending in one cracked block flush with the forge cavern wall
            BlockPos a = c.add(c.getX() < forge.getX() ? 4 : -4, 0, 0);
            int steps = (int) Math.ceil(Math.sqrt(a.getSquaredDistance(forge)));
            BlockPos last = a;
            for (int i = 0; i <= steps; i++) {
                double t = i / (double) steps;
                BlockPos p = new BlockPos((int) Math.round(a.getX() + (forge.getX() - a.getX()) * t), c.getY(), (int) Math.round(a.getZ() + (forge.getZ() - a.getZ()) * t));
                if (w.getBlockState(p).isAir() && w.getBlockState(p.up()).isAir() && i > 2) {
                    // reached the forge cavern: seal the opening behind a cracked block
                    set(w, last, Blocks.CRACKED_DEEPSLATE_BRICKS);
                    set(w, last.up(), Blocks.CHISELED_DEEPSLATE);
                    break;
                }
                set(w, p, Blocks.AIR);
                set(w, p.up(), Blocks.AIR);
                set(w, p.down(), Blocks.BLACKSTONE);
                last = p;
            }
        }
        r.center = c;
        r.top = c;
    }

    // ------------------------------------------------------------------ the End: the Far Shore

    private static void observatory(ServerWorld w, BlockPos c, Structures.Result r) {
        Random rnd = new Random(c.asLong());
        // a broad floating island with a rim wall, so nobody gets knocked into the void without a fight
        for (int x = -24; x <= 24; x++)
            for (int z = -24; z <= 24; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 24) continue;
                for (int y = 0; y <= 14; y++) set(w, c.add(x, y, z), Blocks.AIR);
                set(w, c.add(x, -1, z), d < 22 ? ((x + z) % 4 == 0 ? Blocks.PURPUR_BLOCK.getDefaultState() : Blocks.END_STONE_BRICKS.getDefaultState()) : Blocks.END_STONE.getDefaultState());
                int depth = (int) ((24 - d) / 2.5) + rnd.nextInt(2);
                for (int y = 2; y <= depth + 1; y++) set(w, c.add(x, -y, z), Blocks.END_STONE);
                if (d > 22 && d <= 23.2) {
                    set(w, c.add(x, 0, z), Blocks.PURPUR_BLOCK);
                    set(w, c.add(x, 1, z), Blocks.PURPUR_SLAB);
                }
            }
        // the observatory dome
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++)
                for (int y = 0; y <= 8; y++) {
                    double d = Math.sqrt(x * x + z * z + (y * 0.9) * (y * 0.9));
                    if (d >= 7 && d < 8) {
                        boolean door = z == 7 - 0 && Math.abs(x) <= 1 && y <= 2 || z >= 6 && Math.abs(x) <= 1 && y <= 2;
                        if (!door) set(w, c.add(x, y, z), y % 3 == 0 ? Blocks.PURPUR_PILLAR.getDefaultState() : Blocks.MAGENTA_STAINED_GLASS.getDefaultState());
                    }
                }
        // the telescope: a tilted column of end rods pointing at the sky
        set(w, c.add(0, 0, 0), Blocks.LODESTONE);
        for (int i = 1; i <= 6; i++) set(w, c.add(0, i, -i / 2), Blocks.END_ROD);
        chest(w, c.add(3, 0, -3), r);
        set(w, c.add(-3, 0, -3), Blocks.LECTERN);
        set(w, c.add(-3, 0, 3), Blocks.ENDER_CHEST);
        // pillars of obsidian around the island with end rods
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            int px = (int) (Math.cos(a) * 17), pz = (int) (Math.sin(a) * 17);
            int h = 5 + rnd.nextInt(5);
            for (int y = 0; y < h; y++) set(w, c.add(px, y, pz), Blocks.OBSIDIAN);
            set(w, c.add(px, h, pz), Blocks.END_ROD);
        }
        // the return pad
        box(w, c.add(-1, -1, 18), c.add(1, -1, 20), Blocks.CRYING_OBSIDIAN.getDefaultState());
        r.center = c;
        r.top = c.add(0, 0, 12);
    }

    // ------------------------------------------------------------------ the Forge (Season 2 finale)

    /** The true Forge: a floating platform in the void, a city-sized anvil, and a hammer hanging over it. */
    private static void trueForge(ServerWorld w, BlockPos c, Structures.Result r) {
        Random rnd = new Random(c.asLong());
        for (int x = -30; x <= 30; x++)
            for (int z = -30; z <= 30; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 30) continue;
                for (int y = 0; y <= 40; y++) set(w, c.add(x, y, z), Blocks.AIR);
                BlockState floor = d < 8 ? Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState()
                        : (int) d % 6 == 0 ? Blocks.GILDED_BLACKSTONE.getDefaultState()
                        : rnd.nextInt(9) == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.getDefaultState() : Blocks.POLISHED_BLACKSTONE.getDefaultState();
                set(w, c.add(x, -1, z), floor);
                int depth = (int) ((30 - d) / 2.2) + rnd.nextInt(2);
                for (int y = 2; y <= depth + 1; y++) set(w, c.add(x, -y, z), y > depth - 1 ? Blocks.MAGMA_BLOCK.getDefaultState() : Blocks.BLACKSTONE.getDefaultState());
                if (d > 28 && d <= 29.3) {
                    set(w, c.add(x, 0, z), Blocks.POLISHED_BLACKSTONE_WALL);
                    if ((x + z) % 5 == 0) {
                        set(w, c.add(x, 1, z), Blocks.POLISHED_BLACKSTONE_WALL);
                        set(w, c.add(x, 2, z), Blocks.SOUL_LANTERN);
                    }
                }
            }
        // the anvil, three storeys tall
        box(w, c.add(-6, 0, -4), c.add(6, 1, 4), Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
        box(w, c.add(-4, 2, -3), c.add(4, 2, 3), Blocks.IRON_BLOCK.getDefaultState());
        box(w, c.add(-2, 3, -2), c.add(2, 5, 2), Blocks.IRON_BLOCK.getDefaultState());
        box(w, c.add(-7, 6, -3), c.add(7, 7, 3), Blocks.IRON_BLOCK.getDefaultState());
        box(w, c.add(-9, 6, -1), c.add(-8, 6, 1), Blocks.IRON_BLOCK.getDefaultState());
        set(w, c.add(0, 8, 0), Blocks.CRYING_OBSIDIAN);
        // the hammer, hanging over the anvil on chains
        box(w, c.add(-3, 18, -3), c.add(3, 22, 3), Blocks.NETHERITE_BLOCK.getDefaultState());
        for (int y = 23; y <= 34; y++) set(w, c.add(0, y, 0), Blocks.DARK_OAK_LOG);
        for (int[] ch : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}})
            for (int y = 23; y <= 38; y++) set(w, c.add(ch[0], y, ch[1]), Blocks.IRON_CHAIN.getDefaultState().with(ChainBlock.AXIS, Direction.Axis.Y));
        // four chimneys with lava falls
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 4 + i * Math.PI / 2;
            int px = (int) (Math.cos(a) * 20), pz = (int) (Math.sin(a) * 20);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    for (int y = 0; y <= 26; y++) {
                        boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                        if (edge) set(w, c.add(px + dx, y, pz + dz), y % 7 == 6 ? Blocks.CHISELED_POLISHED_BLACKSTONE.getDefaultState() : Blocks.BASALT.getDefaultState());
                    }
            set(w, c.add(px, 26, pz), Blocks.LAVA);
            set(w, c.add(px, -1, pz), Blocks.MAGMA_BLOCK);
        }
        // braziers on the way in
        for (int z = 10; z <= 26; z += 4)
            for (int x : new int[]{-4, 4}) {
                set(w, c.add(x, 0, z), Blocks.SOUL_SOIL);
                set(w, c.add(x, 1, z), Blocks.SOUL_FIRE);
            }
        set(w, c.add(0, 0, 12), Blocks.ANVIL); // the smithing anvil: what the rules won't allow
        r.center = c;
        r.top = c.add(0, 0, 22);
    }

    /** The rift in the overworld that the story opens to the End: a ring of crying obsidian and end rods. */
    private static void rift(ServerWorld w, BlockPos c, Structures.Result r) {
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 6) continue;
                for (int y = 0; y <= 6; y++) set(w, c.add(x, y, z), Blocks.AIR);
                set(w, c.add(x, -1, z), d > 4.5 ? Blocks.OBSIDIAN.getDefaultState() : d > 3.5 ? Blocks.CRYING_OBSIDIAN.getDefaultState() : Blocks.END_STONE_BRICKS.getDefaultState());
            }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            BlockPos p = c.add((int) (Math.cos(a) * 5), 0, (int) (Math.sin(a) * 5));
            set(w, p, Blocks.OBSIDIAN);
            set(w, p.up(), Blocks.END_ROD);
        }
        set(w, c.add(0, -1, 0), Blocks.RESPAWN_ANCHOR.getDefaultState().with(Properties.CHARGES, 4));
        r.center = c;
        r.top = c;
    }
}
