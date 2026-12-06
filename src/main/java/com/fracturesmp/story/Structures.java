package com.fracturesmp.story;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Builds the story's set pieces out of vanilla blocks, right where the script asks for them.
 * Every structure returns where its chest is, where its "top" is, and any targets to destroy.
 */
public final class Structures {
    private Structures() {}

    public static final class Result {
        public BlockPos center;
        public BlockPos top;
        public BlockPos chest;
        public final List<BlockPos> targets = new ArrayList<>();
    }

    private record Style(BlockState floor, BlockState wall, BlockState accent, BlockState light) {}

    private static Style style(String name) {
        return switch (name) {
            case "throne" -> new Style(Blocks.QUARTZ_BRICKS.getDefaultState(), Blocks.POLISHED_ANDESITE.getDefaultState(), Blocks.GOLD_BLOCK.getDefaultState(), Blocks.LANTERN.getDefaultState());
            case "ash" -> new Style(Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(), Blocks.BASALT.getDefaultState(), Blocks.MAGMA_BLOCK.getDefaultState(), Blocks.SOUL_LANTERN.getDefaultState());
            case "deep" -> new Style(Blocks.DEEPSLATE_TILES.getDefaultState(), Blocks.COBBLED_DEEPSLATE.getDefaultState(), Blocks.SCULK.getDefaultState(), Blocks.SOUL_LANTERN.getDefaultState());
            case "dark" -> new Style(Blocks.DEEPSLATE_TILES.getDefaultState(), Blocks.COBBLED_DEEPSLATE.getDefaultState(), Blocks.SCULK.getDefaultState(), Blocks.AIR.getDefaultState());
            case "sky" -> new Style(Blocks.WHITE_STAINED_GLASS.getDefaultState(), Blocks.GLASS.getDefaultState(), Blocks.SEA_LANTERN.getDefaultState(), Blocks.AIR.getDefaultState());
            case "law" -> new Style(Blocks.POLISHED_ANDESITE.getDefaultState(), Blocks.STONE_BRICKS.getDefaultState(), Blocks.IRON_BLOCK.getDefaultState(), Blocks.LANTERN.getDefaultState());
            case "engine" -> new Style(Blocks.OBSIDIAN.getDefaultState(), Blocks.CRYING_OBSIDIAN.getDefaultState(), Blocks.MAGMA_BLOCK.getDefaultState(), Blocks.AIR.getDefaultState());
            case "core" -> new Style(Blocks.POLISHED_BLACKSTONE.getDefaultState(), Blocks.BLACKSTONE.getDefaultState(), Blocks.CRYING_OBSIDIAN.getDefaultState(), Blocks.SOUL_LANTERN.getDefaultState());
            case "forge" -> new Style(Blocks.DEEPSLATE_BRICKS.getDefaultState(), Blocks.POLISHED_BASALT.getDefaultState(), Blocks.LAVA.getDefaultState(), Blocks.LANTERN.getDefaultState());
            case "edge" -> new Style(Blocks.OBSIDIAN.getDefaultState(), Blocks.BEDROCK.getDefaultState(), Blocks.END_STONE.getDefaultState(), Blocks.END_ROD.getDefaultState());
            default -> new Style(Blocks.STONE_BRICKS.getDefaultState(), Blocks.POLISHED_ANDESITE.getDefaultState(), Blocks.BLUE_CONCRETE.getDefaultState(), Blocks.LANTERN.getDefaultState());
        };
    }

    private static void set(ServerWorld w, BlockPos p, BlockState s) {
        w.setBlockState(p, s, Block.NOTIFY_LISTENERS);
    }

    public static Result build(ServerWorld w, String type, BlockPos c, int size, String styleName) {
        Result r = new Result();
        r.center = c;
        r.top = c;
        Style st = style(styleName);
        if (DimStructures.build(w, type, c, r)) return r;
        switch (type) {
            case "arena" -> arena(w, c, size, st, false, r);
            case "room" -> arena(w, c, size, st, true, r);
            case "house" -> house(w, c, r);
            case "burned" -> burned(w, c, r);
            case "cellar" -> cellar(w, c, r);
            case "vault" -> vault(w, c, r);
            case "ruin" -> ruin(w, c, size, r);
            case "railway" -> railway(w, c, r);
            case "tower" -> tower(w, c, size, st, r);
            case "bridge" -> bridge(w, c, r);
            case "maze" -> maze(w, c, r);
            case "ship" -> ship(w, c, r);
            case "sunken" -> sunken(w, c, r);
            case "engine" -> engine(w, c, size, r);
            case "crater" -> crater(w, c, size, r);
            case "glitch" -> glitch(w, c, size);
            default -> arena(w, c, size, st, false, r);
        }
        return r;
    }

    // ------------------------------------------------------------ pieces

    /** A round fighting floor. Underground ("room") versions get walls, a ceiling and a scaffolding shaft up. */
    private static void arena(ServerWorld w, BlockPos c, int radius, Style st, boolean closed, Result r) {
        int h = 7;
        for (int dx = -radius - 1; dx <= radius + 1; dx++) {
            for (int dz = -radius - 1; dz <= radius + 1; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius + 1.2) continue;
                BlockPos base = c.add(dx, 0, dz);
                boolean edge = d > radius - 0.5;
                set(w, base.down(), (dx + dz) % 7 == 0 ? st.accent.isOf(Blocks.LAVA) ? st.floor : st.accent : st.floor);
                set(w, base.down(2), st.wall);
                for (int y = 0; y < h; y++) {
                    BlockState fill = Blocks.AIR.getDefaultState();
                    if (edge && (closed || y < 2)) {
                        boolean gate = !closed && (Math.abs(dx) <= 1 || Math.abs(dz) <= 1);
                        fill = gate ? Blocks.AIR.getDefaultState() : st.wall;
                    }
                    set(w, base.up(y), fill);
                }
                if (closed) set(w, base.up(h), st.wall);
            }
        }
        if (!st.light.isAir()) {
            for (int i = 0; i < 4; i++) {
                int ox = (i % 2 == 0 ? 1 : -1) * (radius - 2), oz = (i < 2 ? 1 : -1) * (radius - 2);
                set(w, c.add(ox, 0, oz), Blocks.ANDESITE_WALL.getDefaultState());
                set(w, c.add(ox, 1, oz), st.light);
            }
        }
        if (closed) shaft(w, c.add(0, 0, radius - 2));
    }

    /** A 1x1 column of scaffolding from the floor up to the surface. Climb by jumping; sneak to go down. */
    public static void shaft(ServerWorld w, BlockPos bottom) {
        int x = bottom.getX(), z = bottom.getZ();
        w.getChunk(x >> 4, z >> 4);
        int top = w.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        for (int y = bottom.getY(); y <= top; y++) {
            BlockPos p = new BlockPos(x, y, z);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    BlockPos side = p.add(dx, 0, dz);
                    BlockState s = w.getBlockState(side);
                    if (y > bottom.getY() + 7 && (s.isAir() || !s.getFluidState().isEmpty())) set(w, side, Blocks.STONE_BRICKS.getDefaultState());
                }
            set(w, p, Blocks.SCAFFOLDING.getDefaultState());
        }
    }

    private static void house(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                set(w, c.add(dx, -1, dz), Blocks.SPRUCE_PLANKS.getDefaultState());
                boolean wall = Math.abs(dx) == 3 || Math.abs(dz) == 3;
                for (int y = 0; y < 4; y++) {
                    BlockState s = Blocks.AIR.getDefaultState();
                    if (wall && y < 3 && !(dz == 3 && dx == 0 && y < 2)) s = (Math.abs(dx) == 3 && Math.abs(dz) == 3) ? Blocks.SPRUCE_LOG.getDefaultState() : Blocks.OAK_PLANKS.getDefaultState();
                    if (y == 3) s = Blocks.SPRUCE_SLAB.getDefaultState();
                    set(w, c.add(dx, y, dz), s);
                }
            }
        set(w, c.add(-2, 0, -2), Blocks.CRAFTING_TABLE.getDefaultState());
        set(w, c.add(2, 0, -2), Blocks.FURNACE.getDefaultState());
        set(w, c.add(0, 0, -2), Blocks.LANTERN.getDefaultState());
        r.chest = c.add(-2, 0, 2);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    private static void burned(ServerWorld w, BlockPos c, Result r) {
        Random rnd = new Random(c.asLong());
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                set(w, c.add(dx, -1, dz), rnd.nextBoolean() ? Blocks.NETHERRACK.getDefaultState() : Blocks.COAL_BLOCK.getDefaultState());
                for (int y = 0; y < 4; y++) set(w, c.add(dx, y, dz), Blocks.AIR.getDefaultState());
                if (rnd.nextInt(3) == 0) set(w, c.add(dx, 0, dz), Blocks.FIRE.getDefaultState());
                else if (rnd.nextInt(6) == 0) set(w, c.add(dx, 0, dz), Blocks.BLUE_BANNER.getDefaultState());
            }
        set(w, c.add(3, 0, 3), Blocks.SPRUCE_LOG.getDefaultState());
        set(w, c.add(-3, 0, -3), Blocks.SPRUCE_LOG.getDefaultState());
    }

    private static void cellar(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int y = -1; y <= 4; y++) {
                    boolean shell = Math.abs(dx) == 3 || Math.abs(dz) == 3 || y == -1 || y == 4;
                    BlockState s = shell ? Blocks.MOSSY_STONE_BRICKS.getDefaultState() : y == 0 ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState();
                    set(w, c.add(dx, y, dz), s);
                }
        set(w, c.add(2, 1, -2), Blocks.STONE_BRICKS.getDefaultState());
        set(w, c.add(2, 2, -2), Blocks.LEVER.getDefaultState());
        set(w, c.add(-2, 1, -2), Blocks.SOUL_LANTERN.getDefaultState());
        r.chest = c.add(0, 1, -2);
        set(w, r.chest.down(), Blocks.MOSSY_STONE_BRICKS.getDefaultState());
        set(w, r.chest, Blocks.CHEST.getDefaultState());
        shaft(w, c.add(0, 1, 2));
    }

    private static void vault(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++)
                for (int y = -1; y <= 5; y++) {
                    boolean shell = Math.abs(dx) == 4 || Math.abs(dz) == 4 || y == -1 || y == 5;
                    set(w, c.add(dx, y, dz), shell ? Blocks.DEEPSLATE_BRICKS.getDefaultState() : Blocks.AIR.getDefaultState());
                }
        for (int dx = -3; dx <= 3; dx += 2) set(w, c.add(dx, 0, -3), Blocks.IRON_BARS.getDefaultState());
        set(w, c.add(3, 0, 3), Blocks.SOUL_LANTERN.getDefaultState());
        set(w, c.add(-3, 0, 3), Blocks.SOUL_LANTERN.getDefaultState());
        r.chest = c.add(0, 0, -2);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
        shaft(w, c.add(0, 0, 3));
    }

    private static void ruin(ServerWorld w, BlockPos c, int size, Result r) {
        Random rnd = new Random(c.asLong());
        int s = Math.max(3, size);
        for (int dx = -s; dx <= s; dx++)
            for (int dz = -s; dz <= s; dz++) {
                set(w, c.add(dx, -1, dz), rnd.nextInt(3) == 0 ? Blocks.CRACKED_STONE_BRICKS.getDefaultState() : Blocks.MOSSY_COBBLESTONE.getDefaultState());
                boolean wall = Math.abs(dx) == s || Math.abs(dz) == s;
                int height = wall ? rnd.nextInt(4) : 0;
                for (int y = 0; y < 4; y++) set(w, c.add(dx, y, dz), y < height ? Blocks.CRACKED_STONE_BRICKS.getDefaultState() : Blocks.AIR.getDefaultState());
            }
        r.chest = c;
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    private static void railway(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -15; dx <= 15; dx++) {
            set(w, c.add(dx, -1, 0), Blocks.GRAVEL.getDefaultState());
            set(w, c.add(dx, -1, 0), Blocks.STONE.getDefaultState());
            for (int y = 0; y < 3; y++) set(w, c.add(dx, y, 0), Blocks.AIR.getDefaultState());
            set(w, c.add(dx, 0, 0), Math.abs(dx) % 6 == 0 ? Blocks.POWERED_RAIL.getDefaultState() : Blocks.RAIL.getDefaultState());
            if (Math.abs(dx) % 6 == 0) set(w, c.add(dx, -1, 0), Blocks.REDSTONE_BLOCK.getDefaultState());
        }
        for (int dz = 1; dz <= 2; dz++) for (int dx = 10; dx <= 15; dx++) set(w, c.add(dx, 0, dz), Blocks.COBBLESTONE.getDefaultState());
        r.chest = c.add(12, 0, -1);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    private static void tower(ServerWorld w, BlockPos c, int height, Style st, Result r) {
        int h = Math.max(10, height);
        for (int y = 0; y < h; y++)
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    boolean core = dx == 0 && dz == 0;
                    boolean door = y < 2 && dz == 2 && dx == 0;
                    BlockPos p = c.add(dx, y, dz);
                    if (core) set(w, p, Blocks.SCAFFOLDING.getDefaultState());
                    else if (door) set(w, p, Blocks.AIR.getDefaultState());
                    else if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) set(w, p, Blocks.AIR.getDefaultState());
                    else set(w, p, st.wall);
                }
        for (int dz = 1; dz <= 2; dz++) set(w, c.add(0, 0, dz), Blocks.AIR.getDefaultState());
        for (int y = 0; y < h; y++) set(w, c.add(0, y, 1), Blocks.AIR.getDefaultState());
        BlockPos top = c.up(h);
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                set(w, top.add(dx, -1, dz), st.floor);
                for (int y = 0; y < 4; y++) set(w, top.add(dx, y, dz), Blocks.AIR.getDefaultState());
                if (Math.abs(dx) == 5 || Math.abs(dz) == 5) set(w, top.add(dx, 0, dz), Blocks.POLISHED_BLACKSTONE_WALL.getDefaultState());
            }
        set(w, top.down(), Blocks.SCAFFOLDING.getDefaultState());
        r.top = top;
        r.chest = top.add(3, 0, 3);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    private static void bridge(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -16; dx <= 16; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                for (int y = -5; y < 6; y++) set(w, c.add(dx, y, dz), Blocks.AIR.getDefaultState());
                set(w, c.add(dx, -6, dz), Blocks.BASALT.getDefaultState());
                set(w, c.add(dx, -5, dz), Blocks.LAVA.getDefaultState());
                if (Math.abs(dz) <= 1) set(w, c.add(dx, -1, dz), Blocks.TINTED_GLASS.getDefaultState());
            }
        for (int side = -1; side <= 1; side += 2)
            for (int dx = -6; dx <= 6; dx++)
                for (int dz = -6; dz <= 6; dz++) {
                    BlockPos p = c.add(side * 22 + dx, -1, dz);
                    set(w, p, Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState());
                    for (int y = 1; y < 5; y++) set(w, p.up(y), Blocks.AIR.getDefaultState());
                }
    }

    private static void maze(ServerWorld w, BlockPos c, Result r) {
        int n = 7, cell = 3;
        boolean[][] seen = new boolean[n][n];
        boolean[][] eastOpen = new boolean[n][n], southOpen = new boolean[n][n];
        Random rnd = new Random(c.asLong());
        carve(0, 0, n, seen, eastOpen, southOpen, rnd);
        int size = n * cell;
        BlockPos o = c.add(-size / 2, 0, -size / 2);
        for (int x = 0; x <= size; x++)
            for (int z = 0; z <= size; z++) {
                set(w, o.add(x, -1, z), Blocks.STONE_BRICKS.getDefaultState());
                for (int y = 0; y < 3; y++) set(w, o.add(x, y, z), Blocks.STONE_BRICKS.getDefaultState());
                set(w, o.add(x, 3, z), Blocks.AIR.getDefaultState());
            }
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) {
                BlockPos cellPos = o.add(i * cell + 1, 0, j * cell + 1);
                for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int y = 0; y < 3; y++) set(w, cellPos.add(a, y, b), Blocks.AIR.getDefaultState());
                if (eastOpen[i][j]) for (int b = 0; b < 2; b++) for (int y = 0; y < 3; y++) set(w, cellPos.add(2, y, b), Blocks.AIR.getDefaultState());
                if (southOpen[i][j]) for (int a = 0; a < 2; a++) for (int y = 0; y < 3; y++) set(w, cellPos.add(a, y, 2), Blocks.AIR.getDefaultState());
                if ((i + j) % 3 == 1 && rnd.nextInt(2) == 0 && !(i == 0 && j == 0)) {
                    set(w, cellPos.down(2), Blocks.TNT.getDefaultState());
                    set(w, cellPos, Blocks.STONE_PRESSURE_PLATE.getDefaultState());
                }
            }
        for (int y = 0; y < 3; y++) {
            set(w, o.add(1, y, 0), Blocks.AIR.getDefaultState());
            set(w, o.add(size - 1, y, size), Blocks.AIR.getDefaultState());
        }
        r.center = o.add(1, 0, -2);
        r.top = o.add(size - 1, 0, size + 3);
    }

    private static void carve(int i, int j, int n, boolean[][] seen, boolean[][] east, boolean[][] south, Random rnd) {
        seen[i][j] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int k = dirs.length - 1; k > 0; k--) {
            int m = rnd.nextInt(k + 1);
            int[] t = dirs[k];
            dirs[k] = dirs[m];
            dirs[m] = t;
        }
        for (int[] d : dirs) {
            int ni = i + d[0], nj = j + d[1];
            if (ni < 0 || nj < 0 || ni >= n || nj >= n || seen[ni][nj]) continue;
            if (d[0] == 1) east[i][j] = true;
            if (d[0] == -1) east[ni][nj] = true;
            if (d[1] == 1) south[i][j] = true;
            if (d[1] == -1) south[ni][nj] = true;
            carve(ni, nj, n, seen, east, south, rnd);
        }
    }

    private static void ship(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -18; dx <= 18; dx++)
            for (int dz = -9; dz <= 9; dz++) {
                set(w, c.add(dx, -5, dz), Blocks.SAND.getDefaultState());
                for (int y = -4; y <= -1; y++) set(w, c.add(dx, y, dz), Blocks.WATER.getDefaultState());
                for (int y = 0; y < 8; y++) set(w, c.add(dx, y, dz), Blocks.AIR.getDefaultState());
            }
        for (int dx = -9; dx <= 9; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                boolean rail = Math.abs(dz) == 3 || Math.abs(dx) == 9;
                set(w, c.add(dx, -2, dz), Blocks.DARK_OAK_PLANKS.getDefaultState());
                set(w, c.add(dx, -1, dz), Blocks.SPRUCE_PLANKS.getDefaultState());
                if (rail) set(w, c.add(dx, 0, dz), Blocks.DARK_OAK_FENCE.getDefaultState());
            }
        for (int y = 0; y < 9; y++) set(w, c.add(0, y, 0), Blocks.SPRUCE_LOG.getDefaultState());
        for (int dz = -3; dz <= 3; dz++) for (int y = 4; y <= 7; y++) set(w, c.add(1, y, dz), Blocks.WHITE_WOOL.getDefaultState());
        r.chest = c.add(-7, 0, 0);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    private static void sunken(ServerWorld w, BlockPos c, Result r) {
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int y = -1; y <= 3; y++) {
                    boolean shell = Math.abs(dx) == 3 || Math.abs(dz) == 3 || y == -1 || y == 3;
                    set(w, c.add(dx, y, dz), shell ? Blocks.PRISMARINE_BRICKS.getDefaultState() : Blocks.AIR.getDefaultState());
                }
        set(w, c.add(2, 0, 2), Blocks.SEA_LANTERN.getDefaultState());
        r.chest = c.add(0, 0, -2);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
        shaft(w, c.add(0, 0, 2));
    }

    private static void engine(ServerWorld w, BlockPos c, int radius, Result r) {
        arena(w, c, radius, style("engine"), false, r);
        int[][] spots = {{9, 0}, {-9, 0}, {0, 9}, {0, -9}};
        for (int[] s : spots) {
            BlockPos base = c.add(s[0], 0, s[1]);
            set(w, base, Blocks.OBSIDIAN.getDefaultState());
            set(w, base.up(), Blocks.OBSIDIAN.getDefaultState());
            set(w, base.up(2), Blocks.CRYING_OBSIDIAN.getDefaultState());
            r.targets.add(base.up(2));
        }
        for (int y = 0; y < 12; y++) set(w, c.up(y), y % 3 == 0 ? Blocks.REDSTONE_BLOCK.getDefaultState() : Blocks.OBSIDIAN.getDefaultState());
        r.chest = c.add(-3, 0, -3);
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    private static void crater(ServerWorld w, BlockPos c, int radius, Result r) {
        Random rnd = new Random(c.asLong());
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > radius) continue;
                int depth = (int) ((1 - d / radius) * 4);
                for (int y = -depth; y < 6; y++) set(w, c.add(dx, y, dz), Blocks.AIR.getDefaultState());
                set(w, c.add(dx, -depth - 1, dz), rnd.nextInt(3) == 0 ? Blocks.NETHERRACK.getDefaultState() : Blocks.BLACKSTONE.getDefaultState());
                if (rnd.nextInt(9) == 0) set(w, c.add(dx, -depth, dz), Blocks.FIRE.getDefaultState());
            }
        r.chest = c.add(0, -4, 0);
        set(w, r.chest.down(), Blocks.BLACKSTONE.getDefaultState());
        set(w, r.chest, Blocks.CHEST.getDefaultState());
    }

    /** The Edge: terrain that has started to break into stripes and walls. */
    private static void glitch(ServerWorld w, BlockPos c, int radius) {
        Random rnd = new Random(c.asLong());
        BlockState[] mix = {Blocks.BEDROCK.getDefaultState(), Blocks.END_STONE.getDefaultState(), Blocks.OBSIDIAN.getDefaultState(), Blocks.STONE.getDefaultState(), Blocks.GRAVEL.getDefaultState()};
        for (int i = 0; i < radius * 2; i++) {
            int x = rnd.nextInt(radius * 2) - radius, z = rnd.nextInt(radius * 2) - radius;
            if (Math.abs(x) < 8 && Math.abs(z) < 8) continue;
            int h = 6 + rnd.nextInt(30);
            BlockState s = mix[rnd.nextInt(mix.length)];
            for (int y = 0; y < h; y++) set(w, c.add(x, y, z), s);
        }
    }

    public static void fillChest(ServerWorld w, BlockPos pos, List<ItemStack> items) {
        if (pos == null) return;
        BlockEntity be = w.getBlockEntity(pos);
        if (be instanceof ChestBlockEntity chest) {
            int slot = 11;
            for (ItemStack s : items) {
                if (slot >= chest.size()) break;
                chest.setStack(slot, s);
                slot += 2;
            }
            chest.markDirty();
        }
    }
}
