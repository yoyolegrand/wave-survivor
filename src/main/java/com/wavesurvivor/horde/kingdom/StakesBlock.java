package com.wavesurvivor.horde.kingdom;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 2.3 — PIEUX (Lot 6b) : fossé de pieux traversable mais douloureux pour les monstres hostiles (Lenteur I + 1 dégât par
 * seconde), jamais pour les joueurs ni les soldats. S'use : tous les 25 contacts, un cran d'usure ; au 4e cran il ne fait plus
 * rien, puis se répare tout seul (quelques minutes).
 */
public class StakesBlock extends Block {

    public static final IntegerProperty WEAR = IntegerProperty.create("wear", 0, 4);
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 9, 15);

    public StakesBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(WEAR, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(WEAR); }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState st, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState st, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    @Override
    @SuppressWarnings("deprecation")
    public boolean canSurvive(BlockState st, LevelReader l, BlockPos p) {
        return l.getBlockState(p.below()).isFaceSturdy(l, p.below(), net.minecraft.core.Direction.UP);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void entityInside(BlockState st, Level level, BlockPos pos, Entity e) {
        if (!(level instanceof ServerLevel l) || !TrapBlock.isHostile(e) || st.getValue(WEAR) >= 4) return;
        Mob m = (Mob) e;
        m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, true));
        if (m.tickCount % 20 != 0) return;
        m.hurt(l.damageSources().sweetBerryBush(), 1f);
        // Usure : un cran tous les 25 coups environ
        if (l.random.nextInt(25) == 0) l.setBlock(pos, st.setValue(WEAR, Math.min(4, st.getValue(WEAR) + 1)), 3);
    }

    @Override
    public boolean isRandomlyTicking(BlockState st) { return st.getValue(WEAR) > 0; }

    /** Réparation lente et automatique. */
    @Override
    @SuppressWarnings("deprecation")
    public void randomTick(BlockState st, ServerLevel l, BlockPos pos, RandomSource r) {
        if (r.nextInt(3) == 0) l.setBlock(pos, st.setValue(WEAR, Math.max(0, st.getValue(WEAR) - 1)), 3);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<net.minecraft.network.chat.Component> tip, TooltipFlag flag) {
        for (String line : WSLang.t("build.desc.stakes").split("\n")) tip.add(net.minecraft.network.chat.Component.literal("§7" + line));
    }
}
