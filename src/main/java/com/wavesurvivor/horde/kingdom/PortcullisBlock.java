package com.wavesurvivor.horde.kingdom;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 2.3 — HERSE (Lot 6b) : grille de fer qui se FERME SEULE à l'alerte (Assaut du Kingdom, assaut d'un foyer) et S'OUVRE à la fin.
 * Clic droit = ouvrir / fermer toute la herse (les blocs de herse qui se touchent bougent ensemble). Fermée : un mur ; ouverte :
 * on passe. Les monstres doivent la briser (comme un mur posé).
 */
public class PortcullisBlock extends Block {

    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    /** Sens de la grille (X : elle court d'est en ouest ; Z : du nord au sud). */
    public static final net.minecraft.world.level.block.state.properties.EnumProperty<Direction.Axis> AXIS =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS;
    /** Bloc du haut de la herse (pas de herse au-dessus) : lui seul porte la traverse ; ouvert, il garde la grille relevée. */
    public static final BooleanProperty TOP = BooleanProperty.create("top");
    private static final VoxelShape X_CLOSED = Block.box(0, 0, 6, 16, 16, 10), Z_CLOSED = Block.box(6, 0, 0, 10, 16, 16);
    private static final VoxelShape X_OPEN = Block.box(0, 12, 6, 16, 16, 10), Z_OPEN = Block.box(6, 12, 0, 10, 16, 16);

    public PortcullisBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(OPEN, false).setValue(AXIS, Direction.Axis.X).setValue(TOP, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(OPEN, AXIS, TOP); }

    /** Pose : la grille fait face au joueur ; collée à une autre herse, elle prend son sens (grille continue). */
    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext ctx) {
        Direction.Axis axis = ctx.getHorizontalDirection().getAxis() == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
        var l = ctx.getLevel();
        BlockPos p = ctx.getClickedPos();
        for (Direction d : new Direction[]{Direction.UP, Direction.DOWN, Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH}) {
            BlockState n = l.getBlockState(p.relative(d));
            if (n.getBlock() instanceof PortcullisBlock) {
                axis = n.getValue(AXIS);
                BlockState st = defaultBlockState().setValue(AXIS, axis).setValue(OPEN, n.getValue(OPEN));
                return st.setValue(TOP, !(l.getBlockState(p.above()).getBlock() instanceof PortcullisBlock));
            }
        }
        return defaultBlockState().setValue(AXIS, axis).setValue(TOP, !(l.getBlockState(p.above()).getBlock() instanceof PortcullisBlock));
    }

    /** Une herse posée / retirée au-dessus : la traverse passe au bloc du haut. */
    @Override
    @SuppressWarnings("deprecation")
    public BlockState updateShape(BlockState st, Direction dir, BlockState other, net.minecraft.world.level.LevelAccessor l, BlockPos p, BlockPos op) {
        if (dir == Direction.UP) return st.setValue(TOP, !(other.getBlock() instanceof PortcullisBlock));
        return st;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getCollisionShape(BlockState st, BlockGetter l, BlockPos p, CollisionContext c) {
        if (st.getValue(OPEN)) return Shapes.empty();
        return st.getValue(AXIS) == Direction.Axis.X ? X_CLOSED : Z_CLOSED;
    }

    @Override
    @SuppressWarnings("deprecation")
    public VoxelShape getShape(BlockState st, BlockGetter l, BlockPos p, CollisionContext c) {
        boolean x = st.getValue(AXIS) == Direction.Axis.X;
        if (st.getValue(OPEN)) return st.getValue(TOP) ? (x ? X_OPEN : Z_OPEN) : (x ? X_OPEN : Z_OPEN);
        return x ? X_CLOSED : Z_CLOSED;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState st, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) return InteractionResult.CONSUME;
        var h = com.wavesurvivor.horde.hearth.HearthService.at(sl, pos);
        if (h != null && !h.isMember(sp.getUUID())) {
            sp.displayClientMessage(WSLang.c("hearth.not_member"), true);
            return InteractionResult.CONSUME;
        }
        setAll(sl, pos, !st.getValue(OPEN));
        return InteractionResult.CONSUME;
    }

    /** Ouvre / ferme toute la herse à laquelle appartient ce bloc (blocs de herse voisins, 64 au plus). */
    public static void setAll(ServerLevel l, BlockPos start, boolean open) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(start.immutable());
        while (!q.isEmpty() && seen.size() < 64) {
            BlockPos p = q.poll();
            if (!seen.add(p)) continue;
            BlockState s = l.getBlockState(p);
            if (!(s.getBlock() instanceof PortcullisBlock)) continue;
            if (s.getValue(OPEN) != open) l.setBlock(p, s.setValue(OPEN, open), 3);
            for (Direction d : Direction.values()) q.add(p.relative(d));
        }
        l.playSound(null, start, open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.2f, 0.7f);
    }

    /** Alerte / fin d'assaut : toutes les herses de ces positions (blocs posés d'une zone). */
    public static void setMany(ServerLevel l, Iterable<BlockPos> positions, boolean open) {
        for (BlockPos p : positions) {
            if (!l.isLoaded(p)) continue;
            BlockState s = l.getBlockState(p);
            if (s.getBlock() instanceof PortcullisBlock && s.getValue(OPEN) != open) l.setBlock(p, s.setValue(OPEN, open), 3);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level, List<net.minecraft.network.chat.Component> tip, TooltipFlag flag) {
        for (String line : WSLang.t("build.desc.portcullis").split("\n")) tip.add(net.minecraft.network.chat.Component.literal("§7" + line));
    }
}
