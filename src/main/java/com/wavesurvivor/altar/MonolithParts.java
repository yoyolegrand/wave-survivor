package com.wavesurvivor.altar;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 2.2 — Outils du Monolithe runique (3 blocs de haut) : pose, parties, formes de collision.
 * TOUT code qui pose l'autel passe par {@link #place} (arènes, Faille, commandes).
 */
public final class MonolithParts {

    private MonolithParts() {}

    // Formes (pixels, rune vers le sud) : base x 2–14 / z 4–12 · milieu x 3–13 / z 5–11 · sommet x 4–12 / z 5–11.
    // Elles sont centrées : tournées de 90° (est / ouest), x et z s'échangent.
    private static final VoxelShape[] NS = {
            Block.box(2, 0, 4, 14, 16, 12), Block.box(3, 0, 5, 13, 16, 11), Block.box(4, 0, 5, 12, 16, 11)};
    private static final VoxelShape[] EW = {
            Block.box(4, 0, 2, 12, 16, 14), Block.box(5, 0, 3, 11, 16, 13), Block.box(5, 0, 4, 11, 16, 12)};

    /** Forme de collision : part 0 = base, 1 = milieu, 2 = sommet. */
    public static VoxelShape shape(int part, Direction facing) {
        int i = Math.max(0, Math.min(2, part));
        return facing.getAxis() == Direction.Axis.X ? EW[i] : NS[i];
    }

    /** Les deux blocs au-dessus de la base sont-ils libres (remplaçables) ? */
    public static boolean roomAbove(LevelReader level, BlockPos base) {
        for (int dy = 1; dy <= 2; dy++) {
            BlockPos p = base.above(dy);
            if (p.getY() >= level.getMaxBuildHeight()) return false;
            if (!level.getBlockState(p).canBeReplaced()) return false;
        }
        return true;
    }

    /** Position de la base à partir d'un des 3 blocs. */
    public static BlockPos baseOf(BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof MonolithPartBlock) return pos.below(state.getValue(MonolithPartBlock.PART).dy);
        return pos;
    }

    /** Vrai si l'état est la base ou une partie du monolithe. */
    public static boolean isMonolith(BlockState state) {
        return state.getBlock() instanceof AltarBlock || state.getBlock() instanceof MonolithPartBlock;
    }

    /** Pose un autel neuf (état par défaut, rune vers {@code facing}) et ses deux parties. */
    public static void place(LevelAccessor level, BlockPos pos, Direction facing, int flags) {
        BlockState st = ModBlocks.ALTAR_RUNIC.get().defaultBlockState();
        if (facing != null && facing.getAxis().isHorizontal()) st = st.setValue(AltarBlock.FACING, facing);
        level.setBlock(pos, st, flags);
        ensure(level, pos, st, flags);
    }

    public static void ensure(LevelAccessor level, BlockPos base, BlockState baseState) {
        ensure(level, base, baseState, 3);
    }

    /**
     * Pose (ou réoriente) les deux parties au-dessus de la base si la place le permet.
     * @return true si les deux parties sont en place.
     */
    public static boolean ensure(LevelAccessor level, BlockPos base, BlockState baseState, int flags) {
        if (!(baseState.getBlock() instanceof AltarBlock)) return false;
        Direction f = baseState.hasProperty(AltarBlock.FACING) ? baseState.getValue(AltarBlock.FACING) : Direction.SOUTH;
        boolean all = true;
        for (MonolithPartBlock.Part part : MonolithPartBlock.Part.values()) {
            BlockPos p = base.above(part.dy);
            BlockState want = ModBlocks.MONOLITH_PART.get().defaultBlockState()
                    .setValue(MonolithPartBlock.PART, part).setValue(MonolithPartBlock.FACING, f);
            BlockState cur = level.getBlockState(p);
            if (cur == want) continue;
            if (cur.getBlock() instanceof MonolithPartBlock || cur.canBeReplaced()) {
                level.setBlock(p, want, flags);
            } else {
                all = false;
                break; // pas de sommet sans milieu
            }
        }
        return all;
    }

    /** Retire les deux parties (sans drop). */
    public static void removeParts(LevelAccessor level, BlockPos base) {
        for (int dy = 2; dy >= 1; dy--) {
            BlockPos p = base.above(dy);
            if (level.getBlockState(p).getBlock() instanceof MonolithPartBlock)
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 35);
        }
    }

    /** Journal (une fois par autel) quand un ancien autel n'a pas la place de recevoir ses parties. */
    static void logBlocked(BlockPos base) {
        WaveSurvivorMod.LOGGER.info("[Monolith] Pas assez de place au-dessus de l'autel {} : rendu sans collision en hauteur.", base);
    }
}
