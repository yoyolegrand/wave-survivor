package com.wavesurvivor.altar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Bloc « Autel Runique » — 2.2 : le Monolithe runique (3 blocs de haut, comme une porte).
 * Ce bloc est la BASE : il porte le BlockEntity, l'état (couleur, orientation, lien) et le modèle de roche.
 * Les deux blocs du dessus sont des {@link MonolithPartBlock} invisibles (collision + clic redirigé ici).
 *
 *   Clic droit       : autel vierge → écran de liaison (recettes) ; autel lié → écran de lancement
 *   Shift + clic     : délier l'autel (main vide, confirmation par un 2e shift+clic)
 */
public class AltarBlock extends Block implements EntityBlock {

    public enum AltarType {
        HORDE_TRIGGER,   // Déclenche une horde à cet emplacement
        HORDE_TARGET     // (futur) Objectif à protéger pendant la horde
    }

    /** État du lien, tenu à jour par le serveur : vierge / lié / horde (ou défense, Faille) en cours. */
    public enum Link implements StringRepresentable {
        FREE("free", 3), BOUND("bound", 7), ACTIVE("active", 12);

        private final String name;
        public final int light;

        Link(String name, int light) {
            this.name = name;
            this.light = light;
        }

        @Override
        public String getSerializedName() { return name; }
    }

    private final AltarType altarType;

    /** Couleur des cristaux / fissures / rune (colorant). Violet (améthyste) pour les nouveaux autels. */
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
    /** La rune regarde le joueur qui a posé l'autel (sud pour les anciens autels). */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<Link> LINK = EnumProperty.create("link", Link.class);

    public AltarBlock(Properties properties, AltarType type) {
        super(properties);
        this.altarType = type;
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(COLOR, DyeColor.PURPLE)
                .setValue(FACING, Direction.SOUTH)
                .setValue(LINK, Link.FREE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COLOR, FACING, LINK);
    }

    public AltarType getAltarType() {
        return altarType;
    }

    /** Position de la base de l'autel à partir de n'importe lequel de ses 3 blocs. */
    public static BlockPos basePos(BlockState state, BlockPos pos) {
        return MonolithParts.baseOf(state, pos);
    }

    // ─── Forme et pose ───

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return MonolithParts.shape(0, state.getValue(FACING));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        if (!MonolithParts.roomAbove(ctx.getLevel(), ctx.getClickedPos())) return null; // il faut 2 blocs libres au-dessus
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) MonolithParts.ensure(level, pos, state);
    }

    /** L'autel disparaît : ses deux parties aussi (sans drop). */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) MonolithParts.removeParts(level, pos);
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) {
        return state.setValue(FACING, rot.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    // ─── BlockEntity : particules (client), parties + lien + préréglage (serveur) ───

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AltarBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != com.wavesurvivor.registry.ModBlockEntities.ALTAR_RUNIC.get()) return null;
        if (level.isClientSide())
            return (BlockEntityTicker<T>) (BlockEntityTicker<AltarBlockEntity>) AltarBlockEntity::clientTick;
        return (BlockEntityTicker<T>) (BlockEntityTicker<AltarBlockEntity>) AltarBlockEntity::serverTick;
    }

    // ─── Interaction ───

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        if (!(level instanceof ServerLevel sl)) return InteractionResult.PASS;

        // Défense du Monolithe : réparation avec l'item configuré (poudre d'os par défaut)
        if (!sp.isShiftKeyDown() && AltarDefense.tryRepair(sp, sl, pos, sp.getItemInHand(hand))) {
            return InteractionResult.CONSUME;
        }
        // Défense en cours : clic droit = boutique d'améliorations (tout le monde, op ou non)
        if (!sp.isShiftKeyDown() && AltarDefense.tryOpenShop(sp, sl, pos)) {
            return InteractionResult.CONSUME;
        }

        if (sp.isShiftKeyDown()) {
            AltarManager.onShiftClick(sp, sl, pos);
        } else {
            AltarManager.onRightClick(sp, sl, pos, this.altarType);
        }
        return InteractionResult.CONSUME;
    }

    // ─── Lien (serveur) ───

    /** État du lien attendu pour cet autel, d'après le store et les parties en cours. */
    public static Link computeLink(ServerLevel level, BlockPos pos) {
        String dim = level.dimension().location().toString();
        if (isActiveHere(level, dim, pos)) return Link.ACTIVE;
        AltarStore.AltarEntry e = AltarStore.get(dim, pos);
        if (e != null && e.hordeName != null && !e.hordeName.isBlank()) return Link.BOUND;
        // Monolithe de l'île de la Faille : relié tant que la Faille est ouverte
        if (isRiftMonolith(level, pos) && com.wavesurvivor.horde.rift.RiftManager.isActive()) return Link.BOUND;
        return Link.FREE;
    }

    private static boolean isRiftMonolith(ServerLevel level, BlockPos pos) {
        return level.dimension() == com.wavesurvivor.horde.rift.RiftManager.RIFT_DIM
                && pos.equals(com.wavesurvivor.horde.rift.RiftManager.MONOLITH);
    }

    private static boolean isActiveHere(ServerLevel level, String dim, BlockPos pos) {
        if (AltarDefense.isActiveAt(dim, pos)) return true;
        var hm = com.wavesurvivor.horde.HordeManager.get();
        if (hm.isRunning() && pos.equals(hm.altarPos()) && dim.equals(hm.altarDim())) return true;
        if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive()
                && pos.equals(com.wavesurvivor.horde.kingdom.KingdomManager.center())
                && com.wavesurvivor.horde.kingdom.KingdomManager.level() == level) return true;
        return hm.isRunning() && isRiftMonolith(level, pos) && com.wavesurvivor.horde.rift.RiftManager.isActive();
    }

    /** Met à jour l'état du lien (et donc la lumière) si besoin. */
    public static void syncLink(ServerLevel level, BlockPos pos) {
        BlockState st = level.getBlockState(pos);
        if (!(st.getBlock() instanceof AltarBlock) || !st.hasProperty(LINK)) return;
        Link want = computeLink(level, pos);
        if (st.getValue(LINK) != want) level.setBlock(pos, st.setValue(LINK, want), 3);
    }
}
