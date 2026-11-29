package com.wavesurvivor.altar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 2.2 — Partie haute (milieu ou sommet) du Monolithe runique : invisible, elle ne fait que la collision.
 * Tout le visuel vient de la base ({@link AltarBlock} + MonolithRenderer). Clic droit = clic sur la base,
 * casser une partie casse tout le monolithe (un seul drop), comme une porte.
 */
public class MonolithPartBlock extends Block {

    public enum Part implements StringRepresentable {
        MIDDLE("middle", 1), TOP("top", 2);

        private final String name;
        /** Hauteur au-dessus de la base. */
        public final int dy;

        Part(String name, int dy) {
            this.name = name;
            this.dy = dy;
        }

        @Override
        public String getSerializedName() { return name; }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    public MonolithPartBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.MIDDLE).setValue(FACING, Direction.SOUTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(PART, FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return MonolithParts.shape(state.getValue(PART).dy, state.getValue(FACING));
    }

    /** Clic droit sur le milieu ou le sommet = clic sur la base (liaison, lancement, déliage, boutique, réparation…). */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos base = MonolithParts.baseOf(state, pos);
        BlockState bs = level.getBlockState(base);
        if (!(bs.getBlock() instanceof AltarBlock altar)) return InteractionResult.PASS;
        BlockHitResult redirected = hit.getType() == HitResult.Type.MISS ? hit
                : new BlockHitResult(hit.getLocation(), hit.getDirection(), base, hit.isInside());
        return altar.use(bs, level, base, player, hand, redirected);
    }

    /** Casser une partie casse la base (qui retire les deux parties) : un seul drop, rien en Créatif. */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            BlockPos base = MonolithParts.baseOf(state, pos);
            BlockState bs = level.getBlockState(base);
            if (bs.getBlock() instanceof AltarBlock) {
                if (!player.isCreative() && player.hasCorrectToolForDrops(bs))
                    Block.dropResources(bs, level, base, level.getBlockEntity(base), player, player.getMainHandItem());
                level.levelEvent(player, 2001, base, Block.getId(bs));
                level.setBlock(base, Blocks.AIR.defaultBlockState(), 35);
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    /** Une partie sans support (base ou milieu disparu) disparaît aussi. */
    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
        if (dir == Direction.DOWN) {
            boolean ok = state.getValue(PART) == Part.MIDDLE
                    ? neighbor.getBlock() instanceof AltarBlock
                    : neighbor.is(this) && neighbor.getValue(PART) == Part.MIDDLE;
            if (!ok) return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return new ItemStack(com.wavesurvivor.registry.ModItems.ALTAR_RUNIC_ITEM.get());
    }
}
