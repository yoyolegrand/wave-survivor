package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 2.2 — ÎLOT ENCHAÎNÉ (docs/conquete/ilot_enchaine/FICHE_ILOT_ENCHAINE.md) : bloc de lancement de la Conquête. Dais à gradins et
 * 4 bornes d'amarrage ; l'îlot flottant, ses anneaux et ses chaînes sont rendus par {@code ConquestLauncherRenderer}.
 * Clic droit : lance la Conquête (mêmes conditions que l'autel) ; accroupi + clic droit : change la difficulté.
 * Conquête déjà en cours : affiche l'état. Incassable pendant le lancement.
 */
public class ConquestLauncherBlock extends BaseEntityBlock {

    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 4.5, 16),
            Block.box(0.2, 0, 0.2, 3.0, 11.8, 3.0), Block.box(13.0, 0, 0.2, 15.8, 11.8, 3.0),      // HD : bornes à chapeau d'or
            Block.box(0.2, 0, 13.0, 3.0, 11.8, 15.8), Block.box(13.0, 0, 13.0, 15.8, 11.8, 15.8));

    public ConquestLauncherBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(ACTIVE); }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) { return SHAPE; }

    @Override
    public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ConquestLauncherBlockEntity(pos, state); }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide)
            return createTickerHelper(type, com.wavesurvivor.registry.ModBlockEntities.CONQUEST_LAUNCHER.get(), (l, p, s, be) -> be.clientTick());
        return createTickerHelper(type, com.wavesurvivor.registry.ModBlockEntities.CONQUEST_LAUNCHER.get(), ConquestLauncherBlockEntity::serverTick);
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp) || !(level.getBlockEntity(pos) instanceof ConquestLauncherBlockEntity be))
            return InteractionResult.CONSUME;
        be.use(sp);
        return InteractionResult.CONSUME;
    }

    /** Incassable pendant le lancement. */
    @Override
    @SuppressWarnings("deprecation")
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return state.getValue(ACTIVE) ? 0f : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        BlockEntity be = level.getBlockEntity(pos);
        return be != null && be.triggerEvent(id, param);
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable BlockGetter level, List<Component> tip, TooltipFlag flag) {
        tip.add(WSLang.c("block.conquest_launcher.tooltip").copy().withStyle(ChatFormatting.GRAY));
    }
}
