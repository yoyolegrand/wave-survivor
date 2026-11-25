package com.wavesurvivor.warforge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

/**
 * 2.2 — FORGE DE GUERRE (bloc incassable des salles de la Conquête) : clic droit = menu de forge.
 * {@code forging} = braises chauffées à blanc pendant la forge ; l'entité de bloc garde l'arme affichée et la phase d'animation.
 */
public class WarForgeBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty FORGING = BooleanProperty.create("forging");

    public WarForgeBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FORGING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORGING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new WarForgeBlockEntity(pos, state); }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, com.wavesurvivor.registry.ModBlockEntities.WAR_FORGE.get(), WarForgeBlockEntity::serverTick);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp) {
            if (level.getBlockEntity(pos) instanceof WarForgeBlockEntity be && be.busy()) {
                sp.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("warforge.busy")), true);
                return InteractionResult.CONSUME;
            }
            net.minecraftforge.network.NetworkHooks.openScreen(sp,
                    new SimpleMenuProvider((id, inv, pl) -> new WarForgeMenu(id, inv, pos), Component.translatable(getDescriptionId())),
                    buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.CONSUME;
    }

    /** Au repos : flammèche ou fumée devant la gueule, étincelle de temps en temps. */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource r) {
        Direction f = state.getValue(FACING);
        double x = pos.getX() + 0.5 + f.getStepX() * 0.55 + (r.nextDouble() - 0.5) * 0.3;
        double z = pos.getZ() + 0.5 + f.getStepZ() * 0.55 + (r.nextDouble() - 0.5) * 0.3;
        double y = pos.getY() + 0.35;
        if (r.nextInt(3) == 0) level.addParticle(r.nextBoolean() ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE, x, y, z, 0, 0.01, 0);
        if (r.nextInt(12) == 0) level.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
        if (state.getValue(FORGING)) level.addParticle(ParticleTypes.FLAME, x, y + 0.1, z, f.getStepX() * 0.02, 0.03, f.getStepZ() * 0.02);
    }
}
