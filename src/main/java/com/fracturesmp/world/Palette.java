package com.fracturesmp.world;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;

/** The materials a district is built from. */
public record Palette(String name, Block foundation, Block wall, Block frame, Block floor, Block roofStairs, Block roofBlock,
                      Block window, Block door, Block accent, Block path, Block fence, Block trim) {

    /** Shutters / sills: a trapdoor that matches the door wood. */
    public Block trapdoor() {
        if (door == Blocks.OAK_DOOR) return Blocks.OAK_TRAPDOOR;
        if (door == Blocks.BIRCH_DOOR) return Blocks.BIRCH_TRAPDOOR;
        if (door == Blocks.JUNGLE_DOOR) return Blocks.JUNGLE_TRAPDOOR;
        if (door == Blocks.DARK_OAK_DOOR) return Blocks.DARK_OAK_TRAPDOOR;
        if (door == Blocks.CRIMSON_DOOR) return Blocks.CRIMSON_TRAPDOOR;
        return Blocks.SPRUCE_TRAPDOOR;
    }

    public BlockState s(Block b) {
        return b.getDefaultState();
    }

    public static final Palette COVENANT = new Palette("covenant", Blocks.COBBLESTONE, Blocks.WHITE_TERRACOTTA, Blocks.SPRUCE_LOG,
            Blocks.SPRUCE_PLANKS, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILES, Blocks.GLASS_PANE, Blocks.SPRUCE_DOOR,
            Blocks.BLUE_WOOL, Blocks.STONE_BRICKS, Blocks.SPRUCE_FENCE, Blocks.STRIPPED_SPRUCE_LOG);

    public static final Palette TIMBER = new Palette("timber", Blocks.STONE_BRICKS, Blocks.BIRCH_PLANKS, Blocks.DARK_OAK_LOG,
            Blocks.OAK_PLANKS, Blocks.SPRUCE_STAIRS, Blocks.SPRUCE_PLANKS, Blocks.GLASS_PANE, Blocks.OAK_DOOR,
            Blocks.RED_WOOL, Blocks.COBBLESTONE, Blocks.OAK_FENCE, Blocks.STRIPPED_DARK_OAK_LOG);

    public static final Palette STONE = new Palette("stone", Blocks.COBBLED_DEEPSLATE, Blocks.STONE_BRICKS, Blocks.OAK_LOG,
            Blocks.OAK_PLANKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICKS, Blocks.GLASS_PANE, Blocks.OAK_DOOR,
            Blocks.MOSSY_STONE_BRICKS, Blocks.ANDESITE, Blocks.OAK_FENCE, Blocks.POLISHED_ANDESITE);

    public static final Palette IRONVALE = new Palette("ironvale", Blocks.COBBLED_DEEPSLATE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.DARK_OAK_LOG,
            Blocks.DARK_OAK_PLANKS, Blocks.BLACKSTONE_STAIRS, Blocks.BLACKSTONE, Blocks.IRON_BARS, Blocks.DARK_OAK_DOOR,
            Blocks.RED_WOOL, Blocks.POLISHED_DEEPSLATE, Blocks.DARK_OAK_FENCE, Blocks.CHISELED_POLISHED_BLACKSTONE);

    public static final Palette SUNREACH = new Palette("sunreach", Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE, Blocks.STRIPPED_JUNGLE_LOG,
            Blocks.JUNGLE_PLANKS, Blocks.RED_SANDSTONE_STAIRS, Blocks.TERRACOTTA, Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.JUNGLE_DOOR,
            Blocks.YELLOW_WOOL, Blocks.SMOOTH_SANDSTONE, Blocks.JUNGLE_FENCE, Blocks.CHISELED_SANDSTONE);

    public static final Palette FLEET = new Palette("fleet", Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_OAK_LOG,
            Blocks.SPRUCE_PLANKS, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS, Blocks.GLASS_PANE, Blocks.SPRUCE_DOOR,
            Blocks.CYAN_WOOL, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_FENCE, Blocks.STRIPPED_SPRUCE_LOG);

    public static final Palette MANDATE = new Palette("mandate", Blocks.POLISHED_ANDESITE, Blocks.SMOOTH_QUARTZ, Blocks.STRIPPED_BIRCH_LOG,
            Blocks.BIRCH_PLANKS, Blocks.QUARTZ_STAIRS, Blocks.LIGHT_GRAY_CONCRETE, Blocks.WHITE_STAINED_GLASS_PANE, Blocks.BIRCH_DOOR,
            Blocks.WHITE_WOOL, Blocks.POLISHED_ANDESITE, Blocks.BIRCH_FENCE, Blocks.QUARTZ_PILLAR);

    public static final Palette RUIN = new Palette("ruin", Blocks.COBBLESTONE, Blocks.CRACKED_STONE_BRICKS, Blocks.STRIPPED_DARK_OAK_LOG,
            Blocks.COARSE_DIRT, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE, Blocks.AIR, Blocks.AIR,
            Blocks.BLACKSTONE, Blocks.GRAVEL, Blocks.DARK_OAK_FENCE, Blocks.MOSSY_COBBLESTONE);

    public static final Palette FORGE = new Palette("forge", Blocks.BASALT, Blocks.DEEPSLATE_BRICKS, Blocks.POLISHED_BASALT,
            Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICKS, Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.CRIMSON_DOOR,
            Blocks.ORANGE_WOOL, Blocks.POLISHED_BLACKSTONE, Blocks.NETHER_BRICK_FENCE, Blocks.CHISELED_DEEPSLATE);
}
