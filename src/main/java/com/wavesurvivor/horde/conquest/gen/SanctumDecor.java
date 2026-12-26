package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 2.4 — Salles de la Grâce et de la Souillure : un pilier sculpté à chaque angle, un anneau au sol autour de la statuette et, sur
 * chaque mur sans porte, un bas-relief de 9 × 5 (séraphin aux ailes ouvertes, ou démon cornu). Le fond du relief est creusé de
 * 1 bloc quand le massif est plein derrière ; sinon le motif reste à plat. Aucun tirage : même salle à chaque génération.
 */
final class SanctumDecor {

    /** W aile, H auréole, L visage lumineux, F robe, « . » fond. De haut (h = 5) en bas (h = 1). */
    private static final String[] SERAPH = {
            "W..HHH..W",
            "WW..L..WW",
            "WWW.F.WWW",
            ".WWFFFWW.",
            "...FFF..."};
    /** W cornes et crâne, L yeux, F crocs. */
    private static final String[] DEMON = {
            "W.......W",
            "WW.....WW",
            ".WWWWWWW.",
            "..WLWLW..",
            "...F.F..."};

    private final FortressGen g;
    private final FortressGen.Room rm;
    private final boolean grace;

    SanctumDecor(FortressGen g, FortressGen.Room rm) {
        this.g = g;
        this.rm = rm;
        this.grace = rm.kind == FortressGen.Kind.CHAPEL_GRACE;
    }

    private static BlockState b(Block bl) { return bl.defaultBlockState(); }

    /** @param carve creuser le fond des reliefs (pas dans une salle personnalisée : une torche pourrait y être accrochée) */
    void build(boolean carve) {
        ring();
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) corner(sx, sz);
        for (int[] d : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) if (!rm.hasDoor(d[0], d[1])) relief(d[0], d[1], carve);
    }

    /** Anneau au sol, repères aux 4 points cardinaux. */
    private void ring() {
        BlockState band = b(grace ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_BLACKSTONE), key = b(grace ? Blocks.GOLD_BLOCK : Blocks.CRYING_OBSIDIAN);
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                double d = Math.hypot(dx, dz);
                if (Math.abs(d - 4.5) >= 0.5 || g.stairZone(rm.cx + dx, rm.y0 + 1, rm.cz + dz)) continue;
                g.set(rm.cx + dx, rm.y0, rm.cz + dz, dx == 0 || dz == 0 || Math.abs(dx) == Math.abs(dz) ? key : band);
            }
    }

    private void put(int x, int h, int z, BlockState s) {
        if (g.stairZone(x, rm.y0 + h, z)) return;
        g.attach.removeIf(a -> a.x() == x && a.y() == rm.y0 + h && a.z() == z);
        g.set(x, rm.y0 + h, z, s);
    }

    /** Pilier d'angle : fût dans le coin, base et chapiteau qui débordent d'un bloc de chaque côté. */
    private void corner(int sx, int sz) {
        int x = sx < 0 ? rm.a0() : rm.a1(), z = sz < 0 ? rm.b0() : rm.b1();
        for (int h = 1; h <= FortressGen.INNER; h++) {
            BlockState s;
            if (grace) s = h == 1 || h == FortressGen.INNER ? b(Blocks.CHISELED_QUARTZ_BLOCK) : b(Blocks.QUARTZ_PILLAR).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
            else s = h == 1 || h == FortressGen.INNER ? b(Blocks.CHISELED_POLISHED_BLACKSTONE) : h == 3 || h == 4 ? b(Blocks.CRYING_OBSIDIAN) : b(Blocks.OBSIDIAN);
            put(x, h, z, s);
        }
        for (int[] d : new int[][]{{-sx, 0}, {0, -sz}}) {
            int px = x + d[0], pz = z + d[1];
            for (int h = 1; h <= FortressGen.INNER; h++) put(px, h, pz, null);
            put(px, 1, pz, b(grace ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_BLACKSTONE_BRICKS));
            put(px, 6, pz, b(grace ? Blocks.SMOOTH_QUARTZ : Blocks.POLISHED_BLACKSTONE_BRICKS));
            put(px, 2, pz, b(grace ? Blocks.WHITE_CANDLE : Blocks.PURPLE_CANDLE).setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true));
            if (grace) put(px, 5, pz, b(Blocks.END_ROD).setValue(EndRodBlock.FACING, Direction.DOWN));   // rayon de lumière sous le chapiteau
            else {   // chaîne et lanterne d'âme
                put(px, 5, pz, b(Blocks.CHAIN).setValue(ChainBlock.AXIS, Direction.Axis.Y));
                put(px, 4, pz, b(Blocks.SOUL_LANTERN).setValue(LanternBlock.HANGING, true));
            }
        }
    }

    private void relief(int dx, int dz, boolean carve) {
        String[] art = grace ? SERAPH : DEMON;
        int wx = dx == 0 ? rm.cx : dx < 0 ? rm.a0() - 1 : rm.a1() + 1, wz = dz == 0 ? rm.cz : dz < 0 ? rm.b0() - 1 : rm.b1() + 1;
        // Mur touché par une salle secrète, un passage ou une fenêtre : pas de relief
        for (int[] c : g.crackedWalls) if (Math.abs(c[0] - wx) <= 6 && Math.abs(c[2] - wz) <= 6 && Math.abs(c[1] - rm.y0) <= FortressGen.INNER) return;
        for (int u = -4; u <= 4; u++) for (int h = 1; h <= 5; h++) if (!solid(wx + u * Math.abs(dz), rm.y0 + h, wz + u * Math.abs(dx))) return;
        BlockState back = grace ? g.ir("i_low") : b(Blocks.BLACKSTONE);
        for (int u = -4; u <= 4; u++)
            for (int h = 1; h <= 5; h++) {
                int x = wx + u * Math.abs(dz), y = rm.y0 + h, z = wz + u * Math.abs(dx), fx = x - dx, fz = z - dz;
                // Rien devant : ni torche, ni bannière, ni meuble
                g.attach.removeIf(a -> a.x() == fx && a.y() == y && a.z() == fz && !a.state().is(Blocks.CHEST));
                if (!g.stairZone(fx, y, fz)) g.set(fx, y, fz, null);
                char c = art[5 - h].charAt(u + 4);
                if (c != '.') { g.set(x, y, z, ink(c)); continue; }
                if (carve && solid(x + dx, y, z + dz) && solid(x + 2 * dx, y, z + 2 * dz)) {
                    g.set(x, y, z, null);
                    g.set(x + dx, y, z + dz, back);
                } else g.set(x, y, z, back);
            }
    }

    private boolean solid(int x, int y, int z) { return g.faceWall(g.get(x, y, z)) || g.inPillar().equals(g.get(x, y, z)); }

    private BlockState ink(char c) {
        return b(switch (c) {
            case 'H' -> Blocks.GOLD_BLOCK;
            case 'L' -> grace ? Blocks.OCHRE_FROGLIGHT : Blocks.PEARLESCENT_FROGLIGHT;
            case 'F' -> grace ? Blocks.CALCITE : Blocks.BONE_BLOCK;
            default -> grace ? Blocks.SMOOTH_QUARTZ : Blocks.AMETHYST_BLOCK;
        });
    }
}
