package com.fracturesmp.world;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.Direction;

/** A castle keep: curtain walls with corner towers around an open courtyard, a great hall and a throne. */
public final class Keep {
    private Keep() {}

    public static void build(Plan p, int cx, int cz, int halfW, int halfD, Block wall, Block banner, Palette pal) {
        int y = p.ground(cx, cz);
        p.foundation(cx - halfW, cz - halfD, cx + halfW, cz + halfD, y, Pieces.st(Blocks.COBBLESTONE), 22);
        // courtyard floor
        for (int x = -halfW; x <= halfW; x++)
            for (int z = -halfD; z <= halfD; z++)
                p.set(cx + x, y - 1, cz + z, Pieces.st((x + z) % 5 == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS));
        // curtain walls
        for (int x = -halfW; x <= halfW; x++)
            for (int z = -halfD; z <= halfD; z++) {
                boolean edge = Math.abs(x) == halfW || Math.abs(z) == halfD;
                if (!edge) continue;
                boolean gate = z == halfD && Math.abs(x) <= 2;
                for (int k = 0; k < 12; k++) p.set(cx + x, y + k, cz + z, gate && k < 6 ? Pieces.AIR : Pieces.st(wall));
                if ((x + z) % 2 == 0) p.set(cx + x, y + 12, cz + z, Pieces.st(wall));
                if (Math.abs(x) == halfW && z % 6 == 0 && !gate) p.set(cx + x, y + 7, cz + z, Pieces.st(Blocks.IRON_BARS));
            }
        // corner towers
        int[][] corners = {{-halfW, -halfD}, {halfW, -halfD}, {-halfW, halfD}, {halfW, halfD}};
        for (int[] c : corners) Pieces.roundTower(p, cx + c[0], cz + c[1], 4, 20, wall, Blocks.POLISHED_ANDESITE, banner);
        // great hall along the north wall
        int hz0 = cz - halfD + 1, hz1 = cz - halfD + 9;
        for (int x = -halfW + 5; x <= halfW - 5; x++)
            for (int z = hz0; z <= hz1; z++) {
                boolean shell = Math.abs(x) == halfW - 5 || z == hz1;
                for (int k = 0; k < 10; k++) {
                    boolean window = shell && z == hz1 && k >= 2 && k <= 6 && x % 4 == 0;
                    p.set(cx + x, y + k, z, shell ? (window ? Pieces.st(Blocks.BLUE_STAINED_GLASS_PANE) : Pieces.st(wall)) : Pieces.AIR);
                }
                p.set(cx + x, y - 1, z, Pieces.st(Blocks.POLISHED_ANDESITE));
                p.set(cx + x, y + 10, z, Pieces.st(wall));
            }
        for (int x = -halfW + 6; x <= halfW - 6; x++) p.set(cx + x, y - 1, hz0 + 4, Pieces.st(Blocks.BLUE_WOOL));
        for (int k = 0; k < 4; k++) for (int x = -1; x <= 1; x++) p.set(cx + x, y + k, hz1, Pieces.AIR);
        Entrances.add(cx, y, hz1, Direction.SOUTH);           // great hall door
        Entrances.add(cx, y, cz + halfD, Direction.SOUTH);     // courtyard gate
        // throne
        p.set(cx, y, hz0 + 1, Pieces.st(Blocks.GOLD_BLOCK));
        p.set(cx, y + 1, hz0 + 1, Pieces.stairs(Blocks.QUARTZ_STAIRS, Direction.SOUTH, false));
        p.set(cx - 1, y + 1, hz0 + 1, Pieces.st(Blocks.BLUE_BANNER));
        p.set(cx + 1, y + 1, hz0 + 1, Pieces.st(Blocks.BLUE_BANNER));
        for (int x = -halfW + 7; x <= halfW - 7; x += 4) p.set(cx + x, y + 8, hz0 + 4, Pieces.hangingLantern());
        // courtyard banners
        for (int x = -halfW + 3; x <= halfW - 3; x += 6) {
            p.set(cx + x, y + 9, cz + halfD - 1, Pieces.st(banner));
            p.set(cx + x, y + 9, cz - halfD + 10, Pieces.st(banner));
        }
    }
}
