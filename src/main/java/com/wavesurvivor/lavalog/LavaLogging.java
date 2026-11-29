package com.wavesurvivor.lavalog;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

import java.util.Optional;

/**
 * 2.2 — LAVE DANS LES ESCALIERS ET LES DALLES (comme l'eau) : état « lavalogged » ajouté par mixin à StairBlock et SlabBlock
 * (vanilla et blocs d'autres mods qui en héritent). On y verse et on y reprend la lave au seau, elle coule par la rainure,
 * brûle, éclaire, et s'éteint au contact de l'eau.
 * Logique partagée par {@code mixin/StairBlockMixin} et {@code mixin/SlabBlockMixin}.
 */
public final class LavaLogging {

    private LavaLogging() {}

    /** Valeurs dans cet ordre : « false » est la PREMIÈRE valeur, donc l'état par défaut même si un bloc dérivé repart de stateDefinition.any(). */
    public enum Lava implements StringRepresentable {
        FALSE("false"), TRUE("true");

        private final String name;

        Lava(String name) { this.name = name; }

        @Override
        public String getSerializedName() { return name; }
    }

    public static final EnumProperty<Lava> LAVALOGGED = EnumProperty.create("lavalogged", Lava.class);

    public static boolean isLava(BlockState st) {
        return st.hasProperty(LAVALOGGED) && st.getValue(LAVALOGGED) == Lava.TRUE;
    }

    private static boolean isWater(BlockState st) {
        return st.hasProperty(BlockStateProperties.WATERLOGGED) && st.getValue(BlockStateProperties.WATERLOGGED);
    }

    /** Un fluide peut-il entrer ? {@code full} = dalle double (rien n'y entre). */
    public static boolean canPlace(BlockState st, Fluid fluid, boolean full) {
        if (full || !st.hasProperty(LAVALOGGED)) return false;
        if (fluid == Fluids.LAVA) return !isWater(st) && !isLava(st);
        if (fluid == Fluids.WATER) return !isLava(st);
        return false;
    }

    /** Verse le fluide (source seulement, comme l'eau). @return vrai si placé. */
    public static boolean place(LevelAccessor level, BlockPos pos, BlockState st, FluidState fs, boolean full) {
        if (!canPlace(st, fs.getType(), full)) return false;
        if (fs.getType() == Fluids.LAVA) {
            if (!level.isClientSide()) {
                level.setBlock(pos, st.setValue(LAVALOGGED, Lava.TRUE), 3);
                level.scheduleTick(pos, Fluids.LAVA, Fluids.LAVA.getTickDelay(level));
            }
            return true;
        }
        if (fs.getType() == Fluids.WATER && !isWater(st)) {
            if (!level.isClientSide()) {
                level.setBlock(pos, st.setValue(BlockStateProperties.WATERLOGGED, true), 3);
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return true;
        }
        return false;
    }

    /** Reprise au seau : lave d'abord, sinon eau (comportement vanilla). */
    public static ItemStack pickup(LevelAccessor level, BlockPos pos, BlockState st) {
        if (isLava(st)) {
            level.setBlock(pos, st.setValue(LAVALOGGED, Lava.FALSE), 3);
            if (!st.canSurvive(level, pos)) level.destroyBlock(pos, true);
            return new ItemStack(Items.LAVA_BUCKET);
        }
        if (isWater(st)) {
            level.setBlock(pos, st.setValue(BlockStateProperties.WATERLOGGED, false), 3);
            if (!st.canSurvive(level, pos)) level.destroyBlock(pos, true);
            return new ItemStack(Items.WATER_BUCKET);
        }
        return ItemStack.EMPTY;
    }

    public static Optional<SoundEvent> pickupSound(BlockState st) {
        return Optional.of(isLava(st) ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL);
    }

    public static FluidState fluid(BlockState st) {
        return isLava(st) ? Fluids.LAVA.getSource(false) : null;
    }

    /** Pose dans une source de lave : le bloc la garde. */
    public static BlockState onPlacement(BlockState st, BlockGetter level, BlockPos pos, boolean full) {
        if (st == null || !st.hasProperty(LAVALOGGED)) return st;
        if (!full && !isWater(st) && level.getFluidState(pos).getType() == Fluids.LAVA) return st.setValue(LAVALOGGED, Lava.TRUE);
        return isLava(st) && full ? st.setValue(LAVALOGGED, Lava.FALSE) : st;
    }

    /** Mise à jour d'un voisin : la lave coule (tick du fluide) ; une eau voisine l'éteint (grésillement). */
    public static BlockState onUpdate(BlockState ret, BlockState neighbor, LevelAccessor level, BlockPos pos) {
        if (!isLava(ret)) return ret;
        if (neighbor.getFluidState().getType() == Fluids.WATER || neighbor.getFluidState().getType() == Fluids.FLOWING_WATER) {
            level.levelEvent(1501, pos, 0); // lave éteinte : son + fumée
            return ret.setValue(LAVALOGGED, Lava.FALSE);
        }
        level.scheduleTick(pos, Fluids.LAVA, Fluids.LAVA.getTickDelay(level));
        return ret;
    }

    public static int light(BlockState st, int base) {
        return isLava(st) ? Math.max(base, 15) : base;
    }
}
