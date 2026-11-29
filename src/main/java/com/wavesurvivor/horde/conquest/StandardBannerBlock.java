package com.wavesurvivor.horde.conquest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 2.2 — Étendard planté (Étendard du Croisé, Bannière de ralliement) : la hampe et l'étoffe aux couleurs de l'étendard personnalisé
 * du joueur qui l'a planté (rendu {@code StandardBannerRenderer}). Sans collision, comme une bannière ; ne lâche rien.
 */
public class StandardBannerBlock extends BaseEntityBlock {

    public static final IntegerProperty ROTATION = BlockStateProperties.ROTATION_16;
    private static final VoxelShape SHAPE = Block.box(6, 0, 6, 10, 16, 10);

    public StandardBannerBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(ROTATION, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ROTATION); }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return Shapes.empty(); }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }

    /** 2.2 — ★3 de Renommée : particules autour de l'étendard planté (selon l'étendard). */
    @Override
    public void animateTick(BlockState s, net.minecraft.world.level.Level l, BlockPos p, net.minecraft.util.RandomSource rnd) {
        if (!(l.getBlockEntity(p) instanceof StandardBannerBlockEntity be) || be.level < 13 || rnd.nextInt(3) != 0) return;
        net.minecraft.core.particles.ParticleOptions fx = switch (be.bannerType()) {
            case CRUSADER, HERALD -> net.minecraft.core.particles.ParticleTypes.WAX_ON;
            case MAGE -> net.minecraft.core.particles.ParticleTypes.ENCHANT;
            case ALCHEMIST -> net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER;
            case RAIDER, WARRIOR -> net.minecraft.core.particles.ParticleTypes.SMALL_FLAME;
            default -> net.minecraft.core.particles.ParticleTypes.END_ROD;
        };
        double a = rnd.nextDouble() * Math.PI * 2, r = 0.6 + rnd.nextDouble() * 0.6;
        l.addParticle(fx, p.getX() + 0.5 + Math.cos(a) * r, p.getY() + 0.8 + rnd.nextDouble() * 2, p.getZ() + 0.5 + Math.sin(a) * r, 0, 0.02, 0);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new StandardBannerBlockEntity(pos, state); }
}
