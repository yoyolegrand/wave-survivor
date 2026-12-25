package com.wavesurvivor.horde.conquest;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.3 — CERCLE DES ÉTENDARDS : autour du feu de camp de l'île de départ, puis de chaque camp des survivants, l'étendard de chaque
 * joueur de la partie (son étendard, son rang et son design personnalisé), tourné vers le feu. Simple décor : incassable comme le
 * reste de la Conquête. Pas de limite de joueurs : des anneaux de rayon 5, 7, 9, 11 autour du feu, remplis en partant de l'arrière
 * (côté opposé à l'arrivée) et en alternant à gauche et à droite, un étendard tous les 2 blocs ; une case n'est prise que si le sol est
 * plein et dégagé sur 3 de haut (jamais sur les sentiers ni les planchers du camp). Un joueur qui quitte la partie : son étendard s'en va ;
 * un joueur déconnecté garde le sien. Mis à jour toutes les 2 s (choix d'étendard dans la salle d'attente compris).
 */
public final class ConquestHall {

    private ConquestHall() { }

    private record Look(int banner, int level, BannerDesign design) { }

    private static BlockPos fire;
    /** Cases libres autour du feu, dans l'ordre de remplissage. */
    private static final List<BlockPos> SLOTS = new ArrayList<>();
    /** Joueur → case (ordre d'arrivée). */
    private static final Map<UUID, BlockPos> TAKEN = new LinkedHashMap<>();
    private static final Map<UUID, Look> LOOK = new HashMap<>();

    public static void reset() {
        fire = null;
        SLOTS.clear();
        TAKEN.clear();
        LOOK.clear();
    }

    /** Nouveau camp (île de départ ou camp des survivants) : le cercle s'y installe (l'ancien part avec son île). */
    static void at(ServerLevel l, BlockPos campfire) {
        reset();
        fire = campfire.immutable();
        int fy = fire.getY();
        for (double rad : new double[]{5, 7, 9, 11}) {
            int n = (int) Math.floor(2 * Math.PI * rad / 2.2);
            List<Double> angles = new ArrayList<>();   // arrière d'abord (+z, à l'opposé de l'arrivée), puis à gauche et à droite
            for (int k = 0; k <= n / 2; k++) {
                angles.add(Math.PI / 2 + k * 2 * Math.PI / n);
                if (k > 0 && k * 2 != n) angles.add(Math.PI / 2 - k * 2 * Math.PI / n);
            }
            for (double a : angles) {
                if (Math.abs(Math.sin(a) + 1) < 0.35) continue;   // jamais devant le feu, côté sentier d'arrivée (−z)
                BlockPos p = new BlockPos((int) Math.round(fire.getX() + Math.cos(a) * rad), fy, (int) Math.round(fire.getZ() + Math.sin(a) * rad));
                if (free(l, p)) SLOTS.add(p);
            }
        }
    }

    private static boolean free(ServerLevel l, BlockPos p) {
        for (BlockPos q : SLOTS) if (q.distManhattan(p) < 2) return false;
        BlockState g = l.getBlockState(p.below());
        if (!g.isSolidRender(l, p.below()) || g.is(Blocks.DIRT_PATH) || g.is(Blocks.PACKED_MUD) || g.is(Blocks.COBBLESTONE)
                || g.is(Blocks.MOSSY_COBBLESTONE) || g.is(Blocks.GRAVEL) || g.is(Blocks.BLACKSTONE) || g.is(Blocks.CUT_SANDSTONE) || g.is(Blocks.PURPUR_BLOCK)
                || g.is(net.minecraft.tags.BlockTags.PLANKS)) return false;
        for (int y = 0; y <= 2; y++) if (!l.getBlockState(p.above(y)).canBeReplaced()) return false;   // herbe, fleurs : remplacées
        return true;
    }

    /** Toutes les 2 s (ConquestManager). */
    static void tick(MinecraftServer server) {
        if (fire == null) return;
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (l == null || !l.isLoaded(fire)) return;
        // Partis de la partie : leur étendard s'en va
        for (UUID id : new ArrayList<>(TAKEN.keySet()))
            if (!ConquestManager.member(id)) {
                BlockPos p = TAKEN.remove(id);
                LOOK.remove(id);
                if (l.getBlockState(p).is(com.wavesurvivor.registry.ModBlocks.STANDARD_BANNER.get())) l.removeBlock(p, false);
            }
        for (ServerPlayer pl : server.getPlayerList().getPlayers()) {
            if (!ConquestManager.member(pl.getUUID())) continue;
            ConquestBanner b = ConquestStandards.bannerOf(pl);
            if (b == null) b = ConquestProfile.chosen(pl);
            Look look = new Look(b.ordinal(), ConquestProfile.rank(pl, b), ConquestProfile.design(pl, b));
            BlockPos p = TAKEN.get(pl.getUUID());
            if (p == null) {
                for (BlockPos s : SLOTS) if (!TAKEN.containsValue(s)) { p = s; break; }
                if (p == null) continue;   // plus de place (au-delà de ~70 joueurs)
                TAKEN.put(pl.getUUID(), p);
            }
            boolean there = l.getBlockState(p).is(com.wavesurvivor.registry.ModBlocks.STANDARD_BANNER.get());
            if (there && look.equals(LOOK.get(pl.getUUID()))) continue;
            place(l, p, look);
            LOOK.put(pl.getUUID(), look);
        }
    }

    private static void place(ServerLevel l, BlockPos at, Look look) {
        float yaw = (float) Math.toDegrees(Math.atan2(at.getX() - fire.getX(), fire.getZ() - at.getZ()));   // face au feu
        BlockState st = com.wavesurvivor.registry.ModBlocks.STANDARD_BANNER.get().defaultBlockState()
                .setValue(StandardBannerBlock.ROTATION, RotationSegment.convertToSegment(yaw));
        l.setBlock(at, st, 3);
        if (l.getBlockEntity(at) instanceof StandardBannerBlockEntity be) {
            be.banner = look.banner();
            be.level = look.level();
            be.design = look.design();
            be.setChanged();
            l.sendBlockUpdated(at, st, st, 3);
        }
    }
}
