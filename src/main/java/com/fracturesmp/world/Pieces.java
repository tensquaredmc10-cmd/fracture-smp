package com.fracturesmp.world;

import net.minecraft.block.BarrelBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.util.math.Direction;

/** Reusable, detailed building pieces. Every method plans blocks into a Plan. */
public final class Pieces {
    private Pieces() {}

    static final BlockState AIR = Blocks.AIR.getDefaultState();

    static BlockState st(Block b) {
        return b.getDefaultState();
    }

    static BlockState stairs(Block b, Direction facing, boolean top) {
        return b.getDefaultState().with(StairsBlock.FACING, facing).with(StairsBlock.HALF, top ? BlockHalf.TOP : BlockHalf.BOTTOM);
    }

    static BlockState slab(Block b, boolean top) {
        return b.getDefaultState().with(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    static BlockState log(Block b, Direction.Axis axis) {
        BlockState s = b.getDefaultState();
        return s.contains(PillarBlock.AXIS) ? s.with(PillarBlock.AXIS, axis) : s;
    }

    static BlockState hangingLantern() {
        return Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true);
    }

    public static void door(Plan p, int x, int y, int z, Block door, Direction facing) {
        if (door == Blocks.AIR) {
            p.set(x, y, z, AIR);
            p.set(x, y + 1, z, AIR);
            return;
        }
        p.set(x, y, z, door.getDefaultState().with(DoorBlock.FACING, facing).with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        p.set(x, y + 1, z, door.getDefaultState().with(DoorBlock.FACING, facing).with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    static void bed(Plan p, int x, int y, int z, Block bed, Direction facing) {
        p.set(x, y, z, bed.getDefaultState().with(BedBlock.FACING, facing).with(BedBlock.PART, BedPart.FOOT));
        p.set(x + facing.getOffsetX(), y, z + facing.getOffsetZ(), bed.getDefaultState().with(BedBlock.FACING, facing).with(BedBlock.PART, BedPart.HEAD));
    }

    // ------------------------------------------------------------------ houses

    /**
     * A house with a stone foundation, log frame, windows, a door facing the street, a pitched stair roof,
     * a chimney and a furnished interior. w and d are the outer size, floors 1-3.
     */
    public static void house(Plan p, Palette pal, int x0, int z0, int w, int d, int floors, Direction doorSide) {
        int y = p.avgGround(x0, z0, x0 + w - 1, z0 + d - 1);
        p.foundation(x0 - 1, z0 - 1, x0 + w, z0 + d, y, st(pal.foundation()), 5 * floors + w / 2 + 4);
        int h = 4 * floors;
        int x1 = x0 + w - 1, z1 = z0 + d - 1;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean edgeX = x == x0 || x == x1, edgeZ = z == z0 || z == z1;
                p.set(x, y - 1, z, st(pal.foundation()));
                for (int f = 0; f < floors; f++) {
                    int fy = y + f * 4;
                    if (edgeX || edgeZ) {
                        boolean corner = edgeX && edgeZ;
                        for (int k = 0; k < 4; k++) {
                            BlockState s;
                            if (corner) s = log(pal.frame(), Direction.Axis.Y);
                            else if (k == 3) s = log(pal.frame(), edgeX ? Direction.Axis.Z : Direction.Axis.X);
                            else if (k == 1 && ((edgeX && (z - z0) % 2 == 0) || (edgeZ && (x - x0) % 2 == 0)) && pal.window() != Blocks.AIR) s = st(pal.window());
                            else s = st(f == 0 && k == 0 ? pal.foundation() : pal.wall());
                            p.set(x, fy + k, z, s);
                        }
                    } else {
                        p.set(x, fy - (f == 0 ? 1 : 0), z, st(pal.floor()));
                        if (f > 0) p.set(x, fy, z, st(pal.floor()));
                        for (int k = (f == 0 ? 0 : 1); k < 4; k++) p.set(x, fy + k, z, AIR);
                    }
                }
            }
        // ceiling between floors + ladder
        for (int f = 1; f < floors; f++) p.set(x1 - 1, y + f * 4, z1 - 1, Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, Direction.NORTH));
        for (int f = 0; f < floors - 1; f++) for (int k = 0; k < 4; k++) p.set(x1 - 1, y + f * 4 + k, z1 - 1, Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, Direction.NORTH));

        // door in the middle of the street side
        int dx, dz;
        Direction face;
        switch (doorSide) {
            case NORTH -> { dx = x0 + w / 2; dz = z0; face = Direction.NORTH; }
            case SOUTH -> { dx = x0 + w / 2; dz = z1; face = Direction.SOUTH; }
            case WEST -> { dx = x0; dz = z0 + d / 2; face = Direction.WEST; }
            default -> { dx = x1; dz = z0 + d / 2; face = Direction.EAST; }
        }
        door(p, dx, y, dz, pal.door(), face);
        p.set(dx + face.getOffsetX(), y - 1, dz + face.getOffsetZ(), st(pal.path()));
        p.set(dx + face.getOffsetX(), y + 2, dz + face.getOffsetZ(), Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));

        // pitched roof along the long axis
        roof(p, pal, x0 - 1, z0 - 1, x1 + 1, z1 + 1, y + h);

        // chimney
        int cx = x0 + 1, cz = z0 + 1;
        for (int k = 0; k < h + Math.min(w, d) / 2 + 2; k++) p.set(cx, y + k, cz, st(Blocks.BRICKS));
        p.set(cx, y, cz, Blocks.CAMPFIRE.getDefaultState());
        p.set(cx, y + 1, cz, AIR);

        // furniture
        interior(p, pal, x0 + 1, z0 + 1, x1 - 1, z1 - 1, y);
        // flower boxes under front windows
        if (pal.window() != Blocks.AIR) {
            int fx = dx + face.getOffsetX(), fz = dz + face.getOffsetZ();
            if (face.getAxis() == Direction.Axis.Z) {
                p.set(fx - 2, y, fz, Blocks.POTTED_RED_TULIP.getDefaultState());
                p.set(fx + 2, y, fz, Blocks.POTTED_POPPY.getDefaultState());
            } else {
                p.set(fx, y, fz - 2, Blocks.POTTED_DANDELION.getDefaultState());
                p.set(fx, y, fz + 2, Blocks.POTTED_BLUE_ORCHID.getDefaultState());
            }
        }
    }

    static void interior(Plan p, Palette pal, int x0, int z0, int x1, int z1, int y) {
        if (x1 - x0 < 2 || z1 - z0 < 2) return;
        bed(p, x1, y, z0, p.rnd.nextBoolean() ? Blocks.RED_BED : Blocks.BLUE_BED, Direction.SOUTH);
        p.set(x0 + 1, y, z1, Blocks.CRAFTING_TABLE.getDefaultState());
        p.set(x0 + 2, y, z1, Blocks.FURNACE.getDefaultState());
        p.set(x1, y, z1 - 1, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
        p.set(x0 + (x1 - x0) / 2, y, z0 + (z1 - z0) / 2, Blocks.SPRUCE_FENCE.getDefaultState());
        p.set(x0 + (x1 - x0) / 2, y + 1, z0 + (z1 - z0) / 2, Blocks.SPRUCE_PRESSURE_PLATE.getDefaultState());
        p.set(x0 + (x1 - x0) / 2, y + 3, z0 + (z1 - z0) / 2, hangingLantern());
        p.set(x0, y, z0 + 1, Blocks.BOOKSHELF.getDefaultState());
        p.set(x0, y + 1, z0 + 1, Blocks.FLOWER_POT.getDefaultState());
        p.set(x0 + 1, y, z0, Blocks.RED_CARPET.getDefaultState());
    }

    /** Gabled roof made of stairs, with overhang and slab ridge. */
    public static void roof(Plan p, Palette pal, int x0, int z0, int x1, int z1, int y) {
        boolean alongX = (x1 - x0) >= (z1 - z0);
        int span = alongX ? (z1 - z0) : (x1 - x0);
        int half = span / 2;
        for (int i = 0; i <= half; i++) {
            int yy = y + i;
            if (alongX) {
                for (int x = x0; x <= x1; x++) {
                    p.set(x, yy, z0 + i, stairs(pal.roofStairs(), Direction.SOUTH, false));
                    p.set(x, yy, z1 - i, stairs(pal.roofStairs(), Direction.NORTH, false));
                    if (i > 0) for (int z = z0 + i; z <= z1 - i; z++) if (x == x0 + 1 || x == x1 - 1) p.set(x, yy - 1, z, st(pal.wall()));
                }
                if (span % 2 == 0) for (int x = x0; x <= x1; x++) p.set(x, y + half, z0 + half, st(pal.roofBlock()));
            } else {
                for (int z = z0; z <= z1; z++) {
                    p.set(x0 + i, yy, z, stairs(pal.roofStairs(), Direction.EAST, false));
                    p.set(x1 - i, yy, z, stairs(pal.roofStairs(), Direction.WEST, false));
                    if (i > 0) for (int x = x0 + i; x <= x1 - i; x++) if (z == z0 + 1 || z == z1 - 1) p.set(x, yy - 1, z, st(pal.wall()));
                }
                if (span % 2 == 0) for (int z = z0; z <= z1; z++) p.set(x0 + half, y + half, z, st(pal.roofBlock()));
            }
        }
    }

    // ------------------------------------------------------------------ defences

    /** A round tower with a door, spiral of slabs inside, crenellations and a flag. */
    public static void roundTower(Plan p, int cx, int cz, int r, int h, Block wall, Block top, Block banner) {
        int y = p.ground(cx, cz);
        p.foundation(cx - r, cz - r, cx + r, cz + r, y, st(wall), h + 4);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > r + 0.4) continue;
                boolean shell = d > r - 0.9;
                p.set(cx + x, y - 1, cz + z, st(wall));
                for (int k = 0; k < h; k++) p.set(cx + x, y + k, cz + z, shell ? (k % 6 == 3 && (x == 0 || z == 0) ? st(Blocks.IRON_BARS) : st(wall)) : AIR);
                p.set(cx + x, y + h, cz + z, st(top));
                if (shell && (x + z) % 2 == 0) p.set(cx + x, y + h + 1, cz + z, st(wall));
            }
        // inner ladder
        for (int k = 0; k <= h; k++) p.set(cx, y + k, cz - r + 1, Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, Direction.SOUTH));
        p.set(cx, y + h, cz - r + 1, Blocks.LADDER.getDefaultState().with(net.minecraft.block.LadderBlock.FACING, Direction.SOUTH));
        door(p, cx, y, cz + r, Blocks.AIR, Direction.SOUTH);
        // flag pole
        for (int k = 1; k <= 5; k++) p.set(cx, y + h + k, cz, st(Blocks.SPRUCE_FENCE));
        p.set(cx + 1, y + h + 5, cz, st(banner));
        p.set(cx + 1, y + h + 4, cz, st(banner));
        p.set(cx, y + h + 1, cz + 1, Blocks.LANTERN.getDefaultState());
    }

    /** A wall segment between two points following the terrain, with walkway and crenellations. */
    public static void wall(Plan p, int x1, int z1, int x2, int z2, int h, Block wall, Block cap) {
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(z2 - z1));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + Math.round((float) (x2 - x1) * i / steps);
            int z = z1 + Math.round((float) (z2 - z1) * i / steps);
            int g = p.ground(x, z);
            for (int yy = g - 2; yy < g + h; yy++) p.set(x, yy, z, st(wall));
            p.set(x, g + h, z, st(cap));
            if (i % 2 == 0) p.set(x, g + h + 1, z, st(wall));
            if (i % 12 == 6) p.set(x, g + h - 2, z, st(Blocks.IRON_BARS));
        }
    }

    /** A gatehouse: two square towers and an arch with a portcullis of iron bars. */
    public static void gatehouse(Plan p, int cx, int cz, boolean alongX, Block wall, Block banner) {
        int y = p.ground(cx, cz);
        int[][] towers = alongX ? new int[][]{{cx - 5, cz}, {cx + 5, cz}} : new int[][]{{cx, cz - 5}, {cx, cz + 5}};
        for (int[] t : towers) {
            p.foundation(t[0] - 2, t[1] - 2, t[0] + 2, t[1] + 2, y, st(wall), 16);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                boolean shell = Math.abs(x) == 2 || Math.abs(z) == 2;
                for (int k = 0; k < 13; k++) p.set(t[0] + x, y + k, t[1] + z, shell ? st(wall) : AIR);
                p.set(t[0] + x, y + 13, t[1] + z, st(wall));
                if (shell && (x + z) % 2 == 0) p.set(t[0] + x, y + 14, t[1] + z, st(wall));
            }
            p.set(t[0], y + 15, t[1], st(Blocks.SPRUCE_FENCE));
            p.set(t[0], y + 16, t[1], st(banner));
        }
        // arch
        for (int o = -3; o <= 3; o++)
            for (int k = 0; k < 11; k++) {
                int x = alongX ? cx + o : cx, z = alongX ? cz : cz + o;
                for (int depth = -2; depth <= 2; depth++) {
                    int xx = alongX ? x : x + depth, zz = alongX ? z + depth : z;
                    boolean opening = Math.abs(o) <= 2 && k < 6 + (Math.abs(o) <= 1 ? 1 : 0);
                    p.set(xx, y + k, zz, opening ? AIR : st(wall));
                    p.set(xx, y - 1, zz, st(Blocks.STONE_BRICKS));
                }
            }
        for (int o = -2; o <= 2; o++) {
            int x = alongX ? cx + o : cx, z = alongX ? cz : cz + o;
            p.set(x, y + 6, z, st(Blocks.IRON_BARS));
            p.set(x, y + 5, z, Math.abs(o) == 2 ? st(Blocks.IRON_BARS) : AIR);
        }
        p.set(cx, y + 4, cz, hangingLantern());
    }

    // ------------------------------------------------------------------ civic

    public static void lamp(Plan p, int x, int z, Block post) {
        int y = p.ground(x, z);
        p.set(x, y - 1, z, st(Blocks.STONE_BRICKS));
        for (int k = 0; k < 3; k++) p.set(x, y + k, z, st(post));
        p.set(x, y + 3, z, Blocks.LANTERN.getDefaultState());
    }

    public static void fountain(Plan p, int cx, int cz, int y) {
        for (int x = -4; x <= 4; x++)
            for (int z = -4; z <= 4; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > 4.4) continue;
                p.set(cx + x, y - 1, cz + z, st(Blocks.CHISELED_STONE_BRICKS));
                if (d > 3.5) p.set(cx + x, y, cz + z, st(Blocks.STONE_BRICK_WALL));
                else p.set(cx + x, y, cz + z, st(Blocks.WATER));
            }
        for (int k = 0; k < 4; k++) p.set(cx, y + k, cz, st(Blocks.QUARTZ_PILLAR));
        p.set(cx, y + 4, cz, st(Blocks.SEA_LANTERN));
        p.set(cx, y + 5, cz, st(Blocks.WATER));
    }

    public static void well(Plan p, int cx, int cz) {
        int y = p.ground(cx, cz);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            for (int k = -6; k < 0; k++) p.set(cx + x, y + k, cz + z, Math.abs(x) == 1 || Math.abs(z) == 1 ? st(Blocks.COBBLESTONE) : st(Blocks.WATER));
            p.set(cx + x, y, cz + z, Math.abs(x) == 1 || Math.abs(z) == 1 ? st(Blocks.COBBLESTONE_WALL) : AIR);
            p.set(cx + x, y + 3, cz + z, slab(Blocks.SPRUCE_SLAB, false));
        }
        p.set(cx - 1, y + 1, cz - 1, st(Blocks.SPRUCE_FENCE));
        p.set(cx + 1, y + 1, cz + 1, st(Blocks.SPRUCE_FENCE));
        p.set(cx - 1, y + 2, cz - 1, st(Blocks.SPRUCE_FENCE));
        p.set(cx + 1, y + 2, cz + 1, st(Blocks.SPRUCE_FENCE));
        p.set(cx, y + 2, cz, hangingLantern());
    }

    /** Market stall with a striped wool canopy, counter and goods. */
    public static void stall(Plan p, int x0, int z0, Block wool1, Block wool2) {
        int y = p.avgGround(x0, z0, x0 + 4, z0 + 3);
        p.foundation(x0, z0, x0 + 4, z0 + 3, y, st(Blocks.COBBLESTONE), 5);
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 3; z++) p.set(x0 + x, y - 1, z0 + z, st(Blocks.SPRUCE_PLANKS));
        int[][] posts = {{0, 0}, {4, 0}, {0, 3}, {4, 3}};
        for (int[] q : posts) for (int k = 0; k < 3; k++) p.set(x0 + q[0], y + k, z0 + q[1], st(Blocks.SPRUCE_FENCE));
        for (int x = -1; x <= 5; x++) for (int z = -1; z <= 4; z++) p.set(x0 + x, y + 3, z0 + z, st((x + 1) % 2 == 0 ? wool1 : wool2));
        for (int x = 1; x <= 3; x++) p.set(x0 + x, y, z0, st(Blocks.BARREL));
        p.set(x0 + 1, y + 1, z0, st(Blocks.MELON));
        p.set(x0 + 2, y + 1, z0, st(Blocks.PUMPKIN));
        p.set(x0 + 3, y + 1, z0, st(Blocks.HAY_BLOCK));
        p.set(x0 + 2, y + 2, z0 + 2, hangingLantern());
    }

    public static void tree(Plan p, int x, int z, Block log, Block leaves, int h) {
        int y = p.ground(x, z);
        for (int k = 0; k < h; k++) p.set(x, y + k, z, st(log));
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int dy = -1; dy <= 1; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) > 3) continue;
                    if (dx == 0 && dz == 0 && dy < 1) continue;
                    p.set(x + dx, y + h + dy, z + dz, leaves.getDefaultState().with(net.minecraft.block.LeavesBlock.PERSISTENT, true));
                }
    }

    public static void farm(Plan p, int x0, int z0, int w, int d) {
        int y = p.avgGround(x0, z0, x0 + w, z0 + d);
        p.foundation(x0, z0, x0 + w, z0 + d, y, st(Blocks.DIRT), 3);
        Block[] crops = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};
        for (int x = 0; x <= w; x++)
            for (int z = 0; z <= d; z++) {
                boolean border = x == 0 || z == 0 || x == w || z == d;
                if (border) {
                    p.set(x0 + x, y - 1, z0 + z, st(Blocks.OAK_LOG));
                } else if (x % 4 == 2) {
                    p.set(x0 + x, y - 1, z0 + z, st(Blocks.WATER));
                } else {
                    p.set(x0 + x, y - 1, z0 + z, Blocks.FARMLAND.getDefaultState().with(net.minecraft.block.FarmlandBlock.MOISTURE, 7));
                    p.set(x0 + x, y, z0 + z, st(crops[(x / 4) % crops.length]));
                }
            }
    }

    /** A colosseum: oval floor, tiered seating, arches, torches. Used by the Arena Ladder. */
    public static void colosseum(Plan p, int cx, int cz, int r, Block wall, Block seat) {
        int y = p.ground(cx, cz);
        int outer = r + 9;
        p.foundation(cx - outer, cz - outer, cx + outer, cz + outer, y, st(wall), 14);
        for (int x = -outer; x <= outer; x++)
            for (int z = -outer; z <= outer; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > outer + 0.5) continue;
                p.set(cx + x, y - 1, cz + z, d <= r ? st(Blocks.SAND) : st(wall));
                if (d > r && d <= r + 1) for (int k = 0; k < 3; k++) p.set(cx + x, y + k, cz + z, st(wall));
                for (int tier = 0; tier < 7; tier++) {
                    if (d > r + 1 + tier && d <= r + 2 + tier) {
                        for (int k = 0; k <= 2 + tier; k++) p.set(cx + x, y + k, cz + z, st(wall));
                        p.set(cx + x, y + 3 + tier, cz + z, st(seat));
                    }
                }
                if (d > r + 8 && d <= outer + 0.5) {
                    for (int k = 0; k < 13; k++) {
                        boolean arch = (Math.round(Math.atan2(z, x) * 12) % 2 == 0) && k >= 1 && k <= 4;
                        p.set(cx + x, y + k, cz + z, arch ? AIR : st(wall));
                    }
                    p.set(cx + x, y + 13, cz + z, (x + z) % 2 == 0 ? st(wall) : AIR);
                }
            }
        for (int i = 0; i < 4; i++) {
            int gx = i == 0 ? r + 1 : i == 1 ? -r - 1 : 0, gz = i == 2 ? r + 1 : i == 3 ? -r - 1 : 0;
            for (int k = 0; k < 3; k++) p.set(cx + gx, y + k, cz + gz, AIR);
        }
        for (int a = 0; a < 16; a++) {
            double ang = a * Math.PI / 8;
            int x = (int) Math.round(Math.cos(ang) * (r + 1)), z = (int) Math.round(Math.sin(ang) * (r + 1));
            p.set(cx + x, y + 3, cz + z, Blocks.LANTERN.getDefaultState());
        }
        // tunnel through the stands at south
        for (int o = r; o <= outer + 1; o++) for (int k = 0; k < 3; k++) for (int w = -1; w <= 1; w++) p.set(cx + w, y + k, cz + o, AIR);
    }

    /** A dome of quartz with a gold band and glowstone crown. */
    public static void dome(Plan p, int cx, int y, int cz, int r, Block shell, Block band) {
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                for (int k = 0; k <= r; k++) {
                    double d = Math.sqrt(x * x + z * z + k * k);
                    if (d <= r && d > r - 1.2) p.set(cx + x, y + k, cz + z, st(k == r / 3 ? band : shell));
                    else if (d < r - 1.2) p.set(cx + x, y + k, cz + z, AIR);
                }
        p.set(cx, y + r + 1, cz, st(Blocks.GOLD_BLOCK));
        p.set(cx, y + r + 2, cz, st(Blocks.END_ROD));
    }

    public static void lighthouse(Plan p, int cx, int cz) {
        roundTower(p, cx, cz, 4, 30, Blocks.WHITE_CONCRETE, Blocks.SMOOTH_STONE, Blocks.RED_BANNER);
        int y = p.ground(cx, cz) + 31;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            boolean edge = Math.abs(x) == 2 || Math.abs(z) == 2;
            for (int k = 0; k < 4; k++) p.set(cx + x, y + k, cz + z, edge && k < 3 ? st(Blocks.GLASS) : edge ? st(Blocks.RED_CONCRETE) : AIR);
        }
        p.set(cx, y, cz, st(Blocks.GLOWSTONE));
        p.set(cx, y + 1, cz, st(Blocks.SEA_LANTERN));
        p.set(cx, y + 4, cz, st(Blocks.RED_CONCRETE));
    }

    /** A moored sailing ship. Hull along X. */
    public static void ship(Plan p, int cx, int cz, int len, Block hull, Block sail) {
        int y = p.surface(cx, cz);
        int half = len / 2;
        for (int x = -half; x <= half; x++) {
            int width = Math.max(1, 3 - Math.max(0, Math.abs(x) - half + 3));
            for (int z = -width; z <= width; z++) {
                p.set(cx + x, y - 2, cz + z, st(hull));
                p.set(cx + x, y - 1, cz + z, Math.abs(z) == width ? st(hull) : st(Blocks.SPRUCE_PLANKS));
                p.set(cx + x, y, cz + z, Math.abs(z) == width ? st(Blocks.DARK_OAK_FENCE) : AIR);
                for (int k = 1; k < 10; k++) p.set(cx + x, y + k, cz + z, AIR);
            }
        }
        for (int m : new int[]{-half / 2, half / 3}) {
            for (int k = 0; k < 12; k++) p.set(cx + m, y + k, cz, log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
            for (int z = -3; z <= 3; z++) for (int k = 5; k <= 10; k++) p.set(cx + m + 1, y + k, cz + z, st(sail));
            p.set(cx + m, y + 12, cz, st(Blocks.BLACK_BANNER));
        }
        // captain's cabin at the stern
        for (int x = half - 4; x <= half - 1; x++) for (int z = -2; z <= 2; z++) for (int k = 0; k < 3; k++) {
            boolean shell = x == half - 4 || x == half - 1 || Math.abs(z) == 2 || k == 2;
            p.set(cx + x, y + k, cz + z, shell ? st(Blocks.DARK_OAK_PLANKS) : AIR);
        }
        p.set(cx + half - 4, y, cz, AIR);
        p.set(cx + half - 4, y + 1, cz, AIR);
        p.set(cx + half - 2, y, cz + 1, Blocks.CHEST.getDefaultState());
        p.set(cx + half - 2, y + 1, cz, hangingLantern());
    }

    /** A plank pier from (x0,z0) in a direction, on posts down to the sea floor. */
    public static void pier(Plan p, int x0, int z0, Direction dir, int len) {
        int y = p.surface(x0, z0);
        for (int i = 0; i < len; i++) {
            int x = x0 + dir.getOffsetX() * i, z = z0 + dir.getOffsetZ() * i;
            for (int w = -1; w <= 1; w++) {
                int xx = x + (dir.getAxis() == Direction.Axis.Z ? w : 0), zz = z + (dir.getAxis() == Direction.Axis.X ? w : 0);
                p.set(xx, y, zz, st(Blocks.SPRUCE_PLANKS));
                for (int k = 1; k < 3; k++) p.set(xx, y + k, zz, AIR);
                if (i % 4 == 0 && w != 0) {
                    for (int k = 1; k < 8; k++) {
                        if (p.w.getBlockState(new net.minecraft.util.math.BlockPos(xx, y - k, zz)).isOpaque()) break;
                        p.set(xx, y - k, zz, log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
                    }
                    p.set(xx, y + 1, zz, st(Blocks.SPRUCE_FENCE));
                    if (i % 8 == 0) p.set(xx, y + 2, zz, Blocks.LANTERN.getDefaultState());
                }
            }
        }
    }

    /** A burned-out house: broken walls, charred floor, fire. */
    public static void ruinHouse(Plan p, int x0, int z0, int w, int d) {
        int y = p.avgGround(x0, z0, x0 + w, z0 + d);
        p.foundation(x0, z0, x0 + w, z0 + d, y, st(Blocks.COBBLESTONE), 6);
        for (int x = 0; x <= w; x++)
            for (int z = 0; z <= d; z++) {
                boolean edge = x == 0 || z == 0 || x == w || z == d;
                p.set(x0 + x, y - 1, z0 + z, p.rnd.nextInt(3) == 0 ? st(Blocks.COAL_BLOCK) : st(Blocks.BLACKSTONE));
                if (edge) {
                    int hh = p.rnd.nextInt(5);
                    for (int k = 0; k < hh; k++) p.set(x0 + x, y + k, z0 + z, p.rnd.nextInt(4) == 0 ? st(Blocks.CRACKED_STONE_BRICKS) : st(Blocks.STONE_BRICKS));
                } else if (p.rnd.nextInt(8) == 0) p.set(x0 + x, y, z0 + z, st(Blocks.FIRE));
            }
    }

    /** A camp: tents, campfire, fences, a chest. Used for bandit and bounty camps. */
    public static net.minecraft.util.math.BlockPos camp(Plan p, int cx, int cz, Block tent) {
        int y = p.avgGround(cx - 6, cz - 6, cx + 6, cz + 6);
        p.foundation(cx - 6, cz - 6, cx + 6, cz + 6, y, st(Blocks.COARSE_DIRT), 5);
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            p.set(cx + x, y - 1, cz + z, p.rnd.nextInt(3) == 0 ? st(Blocks.COARSE_DIRT) : st(Blocks.PODZOL));
            if ((Math.abs(x) == 6 || Math.abs(z) == 6) && p.rnd.nextInt(3) > 0) p.set(cx + x, y, cz + z, st(Blocks.SPRUCE_FENCE));
        }
        p.set(cx, y, cz, st(Blocks.CAMPFIRE));
        int[][] tents = {{-4, -3}, {3, -4}, {-3, 3}};
        for (int[] t : tents) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 2; z++) {
                p.set(cx + t[0] + x, y + (x == 0 ? 1 : 0), cz + t[1] + z, st(tent));
                if (x == 0) p.set(cx + t[0], y, cz + t[1] + z, AIR);
            }
        }
        p.set(cx + 3, y, cz + 3, st(Blocks.BARREL));
        net.minecraft.util.math.BlockPos chest = new net.minecraft.util.math.BlockPos(cx - 2, y, cz + 1);
        p.set(chest, Blocks.CHEST.getDefaultState());
        return chest;
    }

    /** A small shrine/landmark for exploration quests: pillars around a lectern and chest. */
    public static net.minecraft.util.math.BlockPos shrine(Plan p, int cx, int cz, Block stone, Block accent) {
        int y = p.avgGround(cx - 4, cz - 4, cx + 4, cz + 4);
        p.foundation(cx - 4, cz - 4, cx + 4, cz + 4, y, st(stone), 9);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) p.set(cx + x, y - 1, cz + z, (x + z) % 2 == 0 ? st(stone) : st(accent));
        int[][] pillars = {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}};
        for (int[] q : pillars) {
            int hh = 3 + p.rnd.nextInt(4);
            for (int k = 0; k < hh; k++) p.set(cx + q[0], y + k, cz + q[1], st(stone));
            p.set(cx + q[0], y + hh, cz + q[1], st(Blocks.SOUL_LANTERN));
        }
        p.set(cx, y, cz - 1, st(Blocks.LECTERN));
        net.minecraft.util.math.BlockPos chest = new net.minecraft.util.math.BlockPos(cx, y, cz + 1);
        p.set(chest, Blocks.CHEST.getDefaultState());
        return chest;
    }

    /** A volcano cone with a lava crater and lava streams. */
    public static void volcano(Plan p, int cx, int cz, int r, int h) {
        int base = p.ground(cx, cz);
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > r) continue;
                double noise = (Math.sin(x * 0.4) + Math.cos(z * 0.35)) * 1.5;
                int top = base + (int) Math.round(h * Math.pow(1 - d / r, 1.3) + noise);
                int g = p.ground(cx + x, cz + z);
                boolean crater = d < r * 0.16;
                int craterFloor = base + h - 8;
                for (int y = g; y <= top; y++) {
                    if (crater && y > craterFloor) {
                        p.set(cx + x, y, cz + z, y == craterFloor + 1 ? st(Blocks.LAVA) : AIR);
                        continue;
                    }
                    BlockState s = y >= top - 1 ? (p.rnd.nextInt(5) == 0 ? st(Blocks.MAGMA_BLOCK) : (d < r * 0.5 ? st(Blocks.BASALT) : st(Blocks.BLACKSTONE)))
                            : st(Blocks.STONE);
                    p.set(cx + x, y, cz + z, s);
                }
                boolean stream = (Math.abs(x) <= 1 && z > 0 && z < r * 0.8) || (Math.abs(z) <= 1 && x < 0 && x > -r * 0.7);
                if (stream && !crater) p.set(cx + x, top, cz + z, st(Blocks.MAGMA_BLOCK));
            }
    }
}
