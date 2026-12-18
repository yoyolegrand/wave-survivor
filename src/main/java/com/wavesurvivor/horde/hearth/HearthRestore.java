package com.wavesurvivor.horde.hearth;

import com.wavesurvivor.horde.hearth.HearthData.Hearth;
import com.wavesurvivor.horde.invasion.InvasionManager;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.3 — CONSTRUCTIONS ABÎMÉES PENDANT L'ASSAUT, RESTAURÉES APRÈS (Lot 5c).
 *  - Seuls les blocs POSÉS PAR UN JOUEUR dans la zone d'un foyer (depuis sa fondation) peuvent être cassés, et seulement par
 *    les assaillants (sapeurs, béliers, explosions d'assaut) ; le terrain naturel, les défenses et le Cœur jamais.
 *  - Chaque bloc cassé est noté dans un JOURNAL (état + données du bloc-entité, contenu des coffres compris) ; rien ne tombe.
 *  - Fin de l'assaut (ou redémarrage) : restauration progressive, dans l'ordre inverse, quelques blocs par tick.
 *  - {@code damageMode} : restore (défaut), none (rien n'est cassé), real (dégâts définitifs, objets lâchés).
 */
public final class HearthRestore {

    private HearthRestore() {}

    /** PV des blocs frappés par les béliers pendant l'assaut en cours : dimension|position → PV. */
    private static final Map<String, Float> BLOCK_HP = new HashMap<>();

    private static HearthConfig cfg() { return HearthConfig.get(); }

    private static String mode() { return cfg().damageMode == null ? "restore" : cfg().damageMode.toLowerCase(java.util.Locale.ROOT); }

    // ─── Blocs posés ───

    /** Bloc posé (par un joueur) dans la zone d'un foyer : il pourra être abîmé, puis restauré. */
    public static void onPlace(Level l, BlockPos pos) {
        if (l.isClientSide || l.getServer() == null) return;
        Hearth h = HearthService.at(l, pos);
        if (h == null) return;
        if (h.placed.add(pos.asLong())) HearthService.data(l.getServer()).setDirty();
    }

    /** Bloc cassé par un joueur : il n'est plus suivi. */
    public static void onPlayerBreak(Level l, BlockPos pos) {
        if (l.isClientSide || l.getServer() == null) return;
        Hearth h = HearthService.at(l, pos);
        if (h != null && h.placed.remove(pos.asLong())) HearthService.data(l.getServer()).setDirty();
    }

    /** Ce bloc peut-il être abîmé par les assaillants ? (posé par un joueur, ni défense, ni Cœur, ni bloc double) */
    public static boolean breakable(Level l, Hearth h, BlockPos pos) {
        if (!h.placed.contains(pos.asLong())) return false;
        BlockState st = l.getBlockState(pos);
        if (st.isAir() || st.getDestroySpeed(l, pos) < 0) return false;
        if (st.getBlock() instanceof HearthCoreBlock || st.getBlock() instanceof com.wavesurvivor.horde.kingdom.DefenseBlock
                || st.getBlock() instanceof com.wavesurvivor.horde.kingdom.ColliderBlock) return false;
        // Portes, lits, plantes hautes : deux blocs liés, jamais cassés (restauration impossible proprement)
        return !st.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && !st.hasProperty(BlockStateProperties.BED_PART);
    }

    /** Le bloc posé le plus proche à moins de {@code r} blocs (null sinon). */
    public static BlockPos nearestPlaced(Level l, Hearth h, BlockPos from, int r) {
        BlockPos best = null;
        double bd = (double) r * r;
        for (long v : h.placed) {
            BlockPos p = BlockPos.of(v);
            double d = p.distSqr(from);
            if (d < bd && breakable(l, h, p)) { bd = d; best = p; }
        }
        return best;
    }

    /** Casse un bloc posé pendant l'assaut : noté au journal, sans rien lâcher (mode restore). */
    public static boolean breakBlock(ServerLevel l, Hearth h, BlockPos pos) {
        if (!breakable(l, h, pos)) return false;
        // Rempart : tout le segment (3 blocs) tombe et revient ensemble
        BlockState rs = l.getBlockState(pos);
        if (rs.getBlock() instanceof com.wavesurvivor.horde.kingdom.RampartBlock && rs.hasProperty(com.wavesurvivor.horde.kingdom.RampartBlock.PART)) {
            BlockPos base = com.wavesurvivor.horde.kingdom.RampartBlock.baseOf(pos, rs);
            boolean any = false;
            for (int i = 2; i >= 0; i--) {
                BlockPos q = base.above(i);
                if (l.getBlockState(q).getBlock() instanceof com.wavesurvivor.horde.kingdom.RampartBlock && h.placed.contains(q.asLong())) any |= breakOne(l, h, q);
            }
            return any;
        }
        return breakOne(l, h, pos);
    }

    private static boolean breakOne(ServerLevel l, Hearth h, BlockPos pos) {
        String m = mode();
        if ("none".equals(m)) return false;
        if ("real".equals(m)) {
            h.placed.remove(pos.asLong());
            l.destroyBlock(pos, true);
            return true;
        }
        BlockState st = l.getBlockState(pos);
        CompoundTag e = new CompoundTag();
        e.putLong("pos", pos.asLong());
        e.put("state", NbtUtils.writeBlockState(st));
        BlockEntity be = l.getBlockEntity(pos);
        if (be != null) {
            e.put("be", be.saveWithFullMetadata());
            if (be instanceof Container c) c.clearContent();   // le contenu est dans le journal : rien ne tombe
        }
        h.journal.add(e);
        h.placed.remove(pos.asLong());
        // Sans mise à jour des voisins : rien d'accroché ne tombe (torches, échelles…), tout revient à la restauration
        l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, st), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0.1);
        HearthService.data(l.getServer()).setDirty();
        return true;
    }

    /** Coup de bélier sur un bloc posé : PV selon la dureté ; cassé à 0. */
    public static void hitBlock(ServerLevel l, Hearth h, BlockPos pos, float dmg) {
        if (!breakable(l, h, pos)) return;
        String k = l.dimension().location() + "|" + pos.asLong();
        float hardness = Math.max(0, l.getBlockState(pos).getDestroySpeed(l, pos));
        float hp = BLOCK_HP.getOrDefault(k, Math.min(400f, 10f + hardness * 15f)) - dmg;
        if (hp <= 0) {
            BLOCK_HP.remove(k);
            breakBlock(l, h, pos);
        } else {
            BLOCK_HP.put(k, hp);
            l.destroyBlockProgress(pos.hashCode(), pos, (int) Math.max(0, Math.min(9, 9 - hp / Math.min(400f, 10f + hardness * 15f) * 9)));
        }
    }

    /** Souffle d'un sapeur : blocs posés dans le rayon. */
    public static int blast(ServerLevel l, Hearth h, BlockPos at, int r) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            if (p.distSqr(at) > (double) r * r + 1) continue;
            if (breakBlock(l, h, p.immutable())) n++;
        }
        return n;
    }

    /**
     * Explosions : le Cœur ne saute jamais. Pendant l'assaut d'un foyer (ou explosion d'un assaillant), dans sa zone seuls les
     * blocs posés sautent (journalisés, sans objets) ; le terrain naturel et tout ce qui est hors de la zone restent en place.
     */
    public static void filterExplosion(Level level, List<BlockPos> affected, Entity exploder) {
        affected.removeIf(p -> level.getBlockState(p).getBlock() instanceof HearthCoreBlock);
        if (!(level instanceof ServerLevel l) || l.getServer() == null) return;
        var id = InvasionManager.activeHearth();
        boolean assaultMob = exploder != null && exploder.getPersistentData().getBoolean("ws_hearth");
        if (id == null && !assaultMob) return;
        Hearth h = id != null ? HearthService.byId(l.getServer(), id) : HearthService.at(l, exploder.blockPosition());
        if (h == null) { if (assaultMob) affected.clear(); return; }
        String dim = HearthService.dimOf(l);
        boolean inZone = exploder != null ? HearthService.inZone(h, dim, exploder.blockPosition()) : true;
        if (!inZone && !assaultMob) return;   // explosion ordinaire, ailleurs : rien à voir
        java.util.List<BlockPos> mine = new java.util.ArrayList<>();
        affected.removeIf(p -> {
            if (!HearthService.inZone(h, dim, p)) return assaultMob;   // hors zone : seuls les dégâts des assaillants sont annulés
            if (breakable(l, h, p)) mine.add(p.immutable());
            return true;
        });
        String m = mode();
        if ("none".equals(m)) return;
        for (BlockPos p : mine) breakBlock(l, h, p);
    }

    // ─── Restauration ───

    /** Restaure progressivement les journaux des foyers (chunks chargés, hors assaut de ce foyer). */
    public static void tick(MinecraftServer srv) {
        var assault = InvasionManager.activeHearth();
        for (Hearth h : HearthService.data(srv).hearths.values()) {
            if (h.journal.isEmpty() || h.id.equals(assault)) continue;
            ServerLevel l = HearthService.level(srv, h);
            if (l == null || !l.isLoaded(h.core)) continue;
            int n = Math.max(1, cfg().restorePerTick);
            boolean done = false;
            while (n-- > 0 && !h.journal.isEmpty()) {
                CompoundTag e = h.journal.remove(h.journal.size() - 1);
                BlockPos pos = BlockPos.of(e.getLong("pos"));
                if (!l.isLoaded(pos)) { h.journal.add(0, e); continue; }
                BlockState st = NbtUtils.readBlockState(l.holderLookup(Registries.BLOCK), e.getCompound("state"));
                BlockState cur = l.getBlockState(pos);
                if (!cur.isAir() && !cur.canBeReplaced()) continue;   // la place a été prise : on laisse
                l.setBlock(pos, st, 3);
                if (e.contains("be")) {
                    BlockEntity be = l.getBlockEntity(pos);
                    if (be != null) {
                        be.load(e.getCompound("be"));
                        be.setChanged();
                    }
                }
                h.placed.add(pos.asLong());
                l.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0);
                done = h.journal.isEmpty();
            }
            HearthService.data(srv).setDirty();
            if (done) {
                for (ServerPlayer p : srv.getPlayerList().getPlayers())
                    if (h.isMember(p.getUUID())) p.displayClientMessage(Component.literal(WSLang.t("hearth.restored", h.name)), true);
            }
        }
    }

    /** Fin d'assaut : PV des blocs oubliés (la restauration démarre toute seule). */
    public static void endAssault() { BLOCK_HP.clear(); }
}
