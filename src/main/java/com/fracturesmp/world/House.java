package com.fracturesmp.world;

import net.minecraft.block.BarrelBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.PillarBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.Direction;

/**
 * A detailed medieval house, drawn in a local frame where the front door is always on the local south side,
 * then rotated onto the lot. Half-timber walls on a stone plinth, tall shuttered windows with flower boxes,
 * a porch awning with lanterns, eaves, gable windows, a smoking chimney and furnished rooms that never block the door.
 *
 * Local frame: x = 0..W-1 across the front, z = 0..D-1 from back (0) to front (D-1), y = floor level + k.
 */
final class House {
    private final Plan p;
    private final Palette pal;
    private final int x0, z0, W, D, y;
    private final Direction side;
    private final BlockRotation rot;

    private House(Plan p, Palette pal, int x0, int z0, int w, int d, int y, Direction doorSide) {
        this.p = p;
        this.pal = pal;
        this.x0 = x0;
        this.z0 = z0;
        this.y = y;
        this.side = doorSide;
        boolean sideways = doorSide == Direction.EAST || doorSide == Direction.WEST;
        this.W = sideways ? d : w;
        this.D = sideways ? w : d;
        this.rot = switch (doorSide) {
            case NORTH -> BlockRotation.CLOCKWISE_180;
            case EAST -> BlockRotation.COUNTERCLOCKWISE_90;
            case WEST -> BlockRotation.CLOCKWISE_90;
            default -> BlockRotation.NONE;
        };
    }

    // ------------------------------------------------------------------ local -> world

    private int wx(int lx, int lz) {
        return switch (side) {
            case NORTH -> x0 + (W - 1 - lx);
            case EAST -> x0 + lz;
            case WEST -> x0 + (D - 1 - lz);
            default -> x0 + lx;
        };
    }

    private int wz(int lx, int lz) {
        return switch (side) {
            case NORTH -> z0 + (D - 1 - lz);
            case EAST -> z0 + (W - 1 - lx);
            case WEST -> z0 + lx;
            default -> z0 + lz;
        };
    }

    /** Sets a block given in local orientation (facing as if the door were on the south). */
    private void set(int lx, int k, int lz, BlockState s) {
        p.set(wx(lx, lz), y + k, wz(lx, lz), s.rotate(rot));
    }

    private static BlockState st(Block b) {
        return b.getDefaultState();
    }

    private static BlockState stairs(Block b, Direction f, boolean top) {
        return b.getDefaultState().with(StairsBlock.FACING, f).with(StairsBlock.HALF, top ? BlockHalf.TOP : BlockHalf.BOTTOM);
    }

    private static BlockState log(Block b, Direction.Axis a) {
        BlockState s = b.getDefaultState();
        return s.contains(PillarBlock.AXIS) ? s.with(PillarBlock.AXIS, a) : s;
    }

    private BlockState shutter(Direction facing) {
        return pal.trapdoor().getDefaultState().with(TrapdoorBlock.FACING, facing).with(TrapdoorBlock.OPEN, true);
    }

    private BlockState sill(Direction facing) {
        return pal.trapdoor().getDefaultState().with(TrapdoorBlock.FACING, facing).with(TrapdoorBlock.HALF, BlockHalf.TOP);
    }

    private static final BlockState AIR = Blocks.AIR.getDefaultState();

    // ------------------------------------------------------------------ build

    static void build(Plan p, Palette pal, int x0, int z0, int w, int d, int floors, Direction doorSide) {
        int y = p.avgGround(x0, z0, x0 + w - 1, z0 + d - 1);
        p.foundation(x0 - 1, z0 - 1, x0 + w, z0 + d, y, Pieces.st(pal.foundation()), 5 * floors + Math.max(w, d) / 2 + 5);
        new House(p, pal, x0, z0, w, d, y, doorSide).draw(floors);
    }

    private void draw(int floors) {
        this.floors = floors;
        int h = 4 * floors;
        int door = W / 2;
        int ladderX = W - 2, ladderZ = 1;
        int chimX = 1, chimZ = 1;
        boolean plaster = p.rnd.nextInt(3) > 0;
        boolean stonePlinth = pal.foundation() != pal.wall();

        // ---- shell, floor by floor
        for (int lx = 0; lx < W; lx++)
            for (int lz = 0; lz < D; lz++) {
                boolean edgeX = lx == 0 || lx == W - 1, edgeZ = lz == 0 || lz == D - 1;
                set(lx, -1, lz, st(pal.foundation()));
                for (int f = 0; f < floors; f++) {
                    int fy = f * 4;
                    if (edgeX || edgeZ) {
                        boolean corner = edgeX && edgeZ;
                        int along = edgeZ ? lx : lz;
                        boolean post = !corner && along % 4 == 0;
                        for (int k = 0; k < 4; k++) {
                            BlockState s;
                            if (corner || (post && k < 3)) s = log(pal.frame(), Direction.Axis.Y);
                            else if (k == 3) s = log(pal.frame(), edgeZ ? Direction.Axis.X : Direction.Axis.Z);
                            else if (f == 0 && k == 0 && stonePlinth) s = p.rnd.nextInt(5) == 0 ? st(pal.trim()) : st(pal.foundation());
                            else if ((k == 1 || k == 2) && along % 2 == 0 && pal.window() != Blocks.AIR) s = st(pal.window());
                            else s = st(plaster || f == 0 ? pal.wall() : pal.floor());
                            set(lx, fy + k, lz, s);
                        }
                    } else {
                        set(lx, fy - 1, lz, st(pal.floor()));
                        for (int k = 0; k < 4; k++) set(lx, fy + k, lz, AIR);
                    }
                }
            }

        // ---- windows get shutters and sills/flower boxes outside (on all four walls)
        for (int f = 0; f < floors; f++) {
            int fy = f * 4;
            for (int lx = 1; lx < W - 1; lx++) {
                if (lx % 2 != 0 || lx % 4 == 0) continue;
                decorateWindow(lx, fy, D - 1, Direction.SOUTH, f == 0 && Math.abs(lx - door) <= 2);
                decorateWindow(lx, fy, 0, Direction.NORTH, false);
            }
            for (int lz = 1; lz < D - 1; lz++) {
                if (lz % 2 != 0 || lz % 4 == 0) continue;
                decorateWindow(0, fy, lz, Direction.WEST, false);
                decorateWindow(W - 1, fy, lz, Direction.EAST, false);
            }
        }

        // ---- the door: always openable, always reachable
        Block doorBlock = pal.door();
        if (doorBlock == Blocks.AIR || doorBlock == Blocks.IRON_DOOR) doorBlock = Blocks.SPRUCE_DOOR;
        set(door, 0, D - 1, doorBlock.getDefaultState().with(DoorBlock.FACING, Direction.SOUTH).with(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(door, 1, D - 1, doorBlock.getDefaultState().with(DoorBlock.FACING, Direction.SOUTH).with(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        set(door, 2, D - 1, log(pal.frame(), Direction.Axis.X));
        // porch: path step, awning of upside-down stairs, lanterns either side
        set(door, -1, D, st(pal.path()));
        set(door, 0, D, AIR);
        set(door, 1, D, AIR);
        for (int o = -1; o <= 1; o++) set(door + o, 2, D, stairs(pal.roofStairs(), Direction.NORTH, true));
        set(door - 1, 1, D, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        set(door + 1, 1, D, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        // a bench and a barrel by the front wall, clear of the doorway
        if (door - 3 >= 0 && p.rnd.nextBoolean()) set(door - 3, 0, D, stairs(Blocks.SPRUCE_STAIRS, Direction.NORTH, false));
        if (door + 3 < W) set(door + 3, 0, D, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));

        // ---- ladder between floors (back corner)
        for (int f = 0; f < floors - 1; f++)
            for (int k = 0; k < 5; k++) set(ladderX, f * 4 + k, ladderZ, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.SOUTH));


        // ---- rooms
        groundFloor(door, ladderX, ladderZ, chimX, chimZ);
        for (int f = 1; f < floors; f++) upperFloor(f * 4, ladderX, ladderZ, chimX, chimZ);

        // ---- roof with eaves and gable windows (world-space roof, then details)
        int wx0 = Math.min(wx(0, 0), wx(W - 1, D - 1)), wx1 = Math.max(wx(0, 0), wx(W - 1, D - 1));
        int wz0 = Math.min(wz(0, 0), wz(W - 1, D - 1)), wz1 = Math.max(wz(0, 0), wz(W - 1, D - 1));
        Pieces.roof(p, pal, wx0 - 1, wz0 - 1, wx1 + 1, wz1 + 1, y + h);
        boolean alongX = (wx1 - wx0) >= (wz1 - wz0);
        int half = ((alongX ? wz1 - wz0 : wx1 - wx0) + 2) / 2;
        if (half >= 3 && pal.window() != Blocks.AIR) {
            int midZ = (wz0 + wz1) / 2, midX = (wx0 + wx1) / 2;
            if (alongX) {
                p.set(wx0, y + h + 1, midZ, st(pal.window()));
                p.set(wx1, y + h + 1, midZ, st(pal.window()));
            } else {
                p.set(midX, y + h + 1, wz0, st(pal.window()));
                p.set(midX, y + h + 1, wz1, st(pal.window()));
            }
        }

        // ---- chimney with a fireplace, smoking at the top
        int ch = h + Math.min(W, D) / 2 + 2;
        for (int k = 0; k < ch; k++) set(chimX, k, chimZ, st(k < 2 ? Blocks.BRICKS : (k % 3 == 0 ? Blocks.STONE_BRICKS : Blocks.BRICKS)));
        set(chimX, 0, chimZ, Blocks.CAMPFIRE.getDefaultState());
        set(chimX, 1, chimZ, AIR);
        set(chimX, ch, chimZ, Blocks.CAMPFIRE.getDefaultState());

        // ---- the doorway is kept clear last, so nothing above can ever block it
        set(door, 0, D - 2, AIR);
        set(door, 1, D - 2, AIR);
        set(door, 0, D, AIR);
        set(door, 1, D, AIR);
        Entrances.add(wx(door, D - 1), y, wz(door, D - 1), rot.rotate(Direction.SOUTH));
    }

    private void decorateWindow(int lx, int fy, int lz, Direction out, boolean nearDoor) {
        if (pal.window() == Blocks.AIR) return;
        int ox = out.getOffsetX(), oz = out.getOffsetZ();
        // shutters either side, on the outside face
        Direction along = out.rotateYClockwise();
        int ax = along.getOffsetX(), az = along.getOffsetZ();
        if (nearDoor) return;
        for (int k = 1; k <= 2; k++) {
            set(lx + ax + ox, fy + k, lz + az + oz, shutter(out));
            set(lx - ax + ox, fy + k, lz - az + oz, shutter(out));
        }
        if (fy == 0) {
            // flower box at the foot of a ground-floor window
            Block plant = new Block[]{Blocks.POTTED_FLOWERING_AZALEA_BUSH, Blocks.POTTED_AZALEA_BUSH, Blocks.POTTED_RED_TULIP, Blocks.POTTED_CORNFLOWER}[p.rnd.nextInt(4)];
            set(lx + ox, 0, lz + oz, st(plant));
        } else {
            set(lx + ox, fy, lz + oz, sill(out.getOpposite()));
        }
    }

    /** Living room / workshop: furniture only along the back and side walls, never in the door's path. */
    private int floors;

    private void groundFloor(int door, int ladderX, int ladderZ, int chimX, int chimZ) {
        int k = 0;
        int backZ = 1;
        // back wall: workbench row
        int[] backItems = {0, 1, 2, 3};
        int slot = 0;
        for (int lx = 1; lx < W - 1; lx++) {
            if ((lx == chimX && backZ == chimZ) || (lx == ladderX && backZ == ladderZ) || lx == chimX + 1 && false) continue;
            if (lx == chimX) continue;
            if (lx == ladderX) continue;
            BlockState s = switch (backItems[slot++ % backItems.length]) {
                case 0 -> st(Blocks.CRAFTING_TABLE);
                case 1 -> Blocks.FURNACE.getDefaultState();
                case 2 -> Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP);
                default -> st(Blocks.BOOKSHELF);
            };
            set(lx, k, backZ, s);
            if (s.isOf(Blocks.BARREL)) set(lx, k + 1, backZ, Blocks.FLOWER_POT.getDefaultState());
        }
        // a table with two chairs in the middle of the room (only if the room is deep enough to keep the door row free)
        int midX = W / 2 == door ? Math.max(1, door - 2) : W / 2;
        int midZ = Math.max(2, (D - 1) / 2);
        if (D >= 6 && midZ < D - 3 && midX >= 1 && midX + 1 < W - 1) {
            set(midX, k, midZ, st(pal.fence()));
            set(midX, k + 1, midZ, st(Blocks.SPRUCE_PRESSURE_PLATE));
            set(midX - 1, k, midZ, stairs(Blocks.SPRUCE_STAIRS, Direction.WEST, false));
            set(midX + 1, k, midZ, stairs(Blocks.SPRUCE_STAIRS, Direction.EAST, false));
        }
        // rug and light
        if (W >= 5 && D >= 5) set(W / 2, k, D / 2, st(Blocks.RED_CARPET));
        if (floors > 1) set(W / 2, 2, D / 2, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
        else if (D >= 6 && W >= 5) set(W - 2, 1, D - 3, Blocks.LANTERN.getDefaultState()); // on the cauldron
        else set(1, 0, D - 2, Blocks.LANTERN.getDefaultState());
        // side wall: a chest and a cauldron
        if (D >= 6) {
            set(1, k, D - 3, Blocks.CHEST.getDefaultState().rotate(BlockRotation.CLOCKWISE_90));
            set(W - 2, k, D - 3, st(Blocks.CAULDRON));
        }
    }

    /** Bedroom upstairs. */
    private void upperFloor(int fy, int ladderX, int ladderZ, int chimX, int chimZ) {
        // ladder hole is kept clear by the ladder itself; bed against the side wall
        if (W >= 5 && D >= 5) {
            Block bed = new Block[]{Blocks.RED_BED, Blocks.BLUE_BED, Blocks.WHITE_BED, Blocks.GREEN_BED}[p.rnd.nextInt(4)];
            set(1, fy, D - 3, bed.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.HEAD));
            set(1, fy, D - 2, bed.getDefaultState().with(BedBlock.FACING, Direction.NORTH).with(BedBlock.PART, BedPart.FOOT));
            set(2, fy, D - 3, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
            set(2, fy + 1, D - 3, Blocks.LANTERN.getDefaultState());
            set(W - 2, fy, D - 2, st(Blocks.BOOKSHELF));
            set(W - 2, fy + 1, D - 2, Blocks.FLOWER_POT.getDefaultState());
            set(W / 2, fy, D / 2, st(p.rnd.nextBoolean() ? Blocks.LIGHT_BLUE_CARPET : Blocks.BROWN_CARPET));
        }
        if (fy / 4 < floors - 1) set(W / 2, fy + 2, 2, Blocks.LANTERN.getDefaultState().with(LanternBlock.HANGING, true));
    }
}
