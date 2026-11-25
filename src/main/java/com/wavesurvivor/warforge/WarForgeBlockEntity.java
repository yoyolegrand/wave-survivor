package com.wavesurvivor.warforge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.UUID;

/**
 * 2.2 — Entité de la FORGE DE GUERRE. L'objet est GARDÉ PAR L'ENCLUME (pas par le menu) : on le pose, on clique « Forger », le menu se
 * ferme et l'animation se joue devant le joueur ; on rouvre la forge pour reprendre l'objet amélioré. Seul celui qui l'a posé peut le
 * reprendre. Phases synchronisées avec les clients : IDLE (rien) → HOLD (objet posé, il flotte) → FORGING (30 ticks, 3 coups de marteau)
 * → RESULT (40 ticks, couleur de la rareté) → HOLD.
 */
public class WarForgeBlockEntity extends BlockEntity {

    public static final int IDLE = 0, HOLD = 1, FORGING = 2, RESULT = 3;
    public static final int FORGE_TICKS = 30, RESULT_TICKS = 40;
    private static final int[] HITS = {6, 16, 26};

    private ItemStack stored = ItemStack.EMPTY;
    private UUID owner;
    private int phase = IDLE;
    /** Heure (game time) du début de la phase en cours. */
    private long phaseStart;
    private int color = 0xFFFFFF;
    /** Prix payé pour la forge en cours (rendu si elle échoue). */
    private int paid;

    public WarForgeBlockEntity(BlockPos pos, BlockState state) {
        super(com.wavesurvivor.registry.ModBlockEntities.WAR_FORGE.get(), pos, state);
    }

    /** Objet sur l'enclume (aussi celui que le rendu fait flotter). */
    public ItemStack display() { return stored; }
    public ItemStack stored() { return stored; }
    public int phase() { return phase; }
    public long phaseStart() { return phaseStart; }
    public int color() { return color; }
    public boolean busy() { return phase == FORGING || phase == RESULT; }

    // ─── Côté serveur ───

    /** Le joueur peut-il reprendre l'objet (celui qui l'a posé, ou un créatif) ? */
    public boolean canTake(Player p) { return stored.isEmpty() || owner == null || owner.equals(p.getUUID()) || p.isCreative(); }

    /** Objet posé ou retiré par la case du menu. */
    public void put(ItemStack st, Player by) {
        if (busy()) return;
        stored = st.copy();
        owner = stored.isEmpty() ? null : by != null ? by.getUUID() : owner;
        setPhase(stored.isEmpty() ? IDLE : HOLD);
    }

    /** Clic sur « Forger » : prix déjà payé par le menu ; l'animation commence. */
    public void startForging(ServerPlayer p, int cost) {
        owner = p.getUUID();
        paid = cost;
        setForgingState(true);
        setPhase(FORGING);
    }

    private void setForgingState(boolean on) {
        if (level == null) return;
        BlockState st = getBlockState();
        if (st.hasProperty(WarForgeBlock.FORGING) && st.getValue(WarForgeBlock.FORGING) != on) level.setBlock(worldPosition, st.setValue(WarForgeBlock.FORGING, on), Block.UPDATE_ALL);
    }

    private void setPhase(int p) {
        phase = p;
        phaseStart = level != null ? level.getGameTime() : 0;
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, WarForgeBlockEntity be) {
        if (be.phase != FORGING && be.phase != RESULT) return;
        long t = level.getGameTime() - be.phaseStart;
        ServerLevel sl = (ServerLevel) level;
        double cx = pos.getX() + 0.5, cy = pos.getY() + 1.3, cz = pos.getZ() + 0.5;
        if (be.phase == FORGING) {
            for (int i = 0; i < HITS.length; i++) if (t == HITS[i]) {   // coup de marteau
                sl.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 0.8f + i * 0.1f);
                sl.sendParticles(ParticleTypes.LAVA, cx, cy, cz, 4, 0.15, 0.05, 0.15, 0);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, cx, cy, cz, 14, 0.25, 0.1, 0.25, 0.25);
                sl.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 8, 0.2, 0.1, 0.2, 0.3);
            }
            if (t >= FORGE_TICKS) be.finish(sl);
        } else {
            if (be.revealRarity >= 0) be.revealTick(sl, t);
            if (t >= RESULT_TICKS) be.setPhase(be.stored.isEmpty() ? IDLE : HOLD);
        }
    }

    /** Fin de la forge : bonus tiré et appliqué à l'objet de l'enclume, effets de la rareté ; le joueur est prévenu. */
    private void finish(ServerLevel sl) {
        setForgingState(false);
        ServerPlayer p = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        WarForge.Result r = stored.isEmpty() ? null : WarForge.upgrade(stored, sl.getRandom());
        if (r == null) {   // rien à forger : on rend les Sceaux
            if (p != null && paid > 0) WarForge.refund(p, paid);
            paid = 0;
            setPhase(stored.isEmpty() ? IDLE : HOLD);
            return;
        }
        paid = 0;
        color = WarForge.RARITY_COLOR[r.rarity()];
        revealRarity = r.rarity();   // la rareté se dévoile palier par palier pendant la phase RESULT
        revealText = r.text();
        setPhase(RESULT);
    }

    /** Rareté en cours de révélation (−1 = rien) et texte du bonus, annoncé à la fin. */
    private int revealRarity = -1;
    private Component revealText;

    private DustParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(new Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), size);
    }

    private void ring(ServerLevel sl, int rgb, double radius, double y) {
        DustParticleOptions d = dust(rgb, 1.4f);
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            sl.sendParticles(d, worldPosition.getX() + 0.5 + Math.cos(a) * radius, worldPosition.getY() + y, worldPosition.getZ() + 0.5 + Math.sin(a) * radius, 1, 0, 0.02, 0, 0);
        }
    }

    /**
     * Révélation façon « machine à sous » : un anneau par palier franchi (blanc, bleu, violet, or) sur une note qui monte,
     * puis l'éclat de la rareté obtenue. Épique et légendaire : grand titre pour le forgeron (« JACKPOT » en or).
     */
    private void revealTick(ServerLevel sl, long t) {
        int r = revealRarity;
        BlockPos pos = worldPosition;
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5;
        for (int k = 0; k <= r; k++) if (t == 2 + k * 6L) {
            ring(sl, WarForge.RARITY_COLOR[k], 0.5 + k * 0.15, 1.45);
            sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.1f, 0.7f + 0.25f * k);
        }
        if (t != 2 + r * 6L + 4) return;
        revealRarity = -1;
        ServerPlayer p = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        int rgb = WarForge.RARITY_COLOR[r];
        ring(sl, rgb, 0.9, 1.5);
        sl.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8f, 1.0f + r * 0.15f);
        if (r >= 1) {
            sl.playSound(null, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1f, 1.2f);
            sl.sendParticles(ParticleTypes.END_ROD, cx, pos.getY() + 1.6, cz, 12 + r * 8, 0.3, 0.4, 0.3, 0.05);
        }
        if (r >= 2) {   // spirale qui monte
            DustParticleOptions d = dust(rgb, 1.2f);
            for (int i = 0; i < 36; i++) {
                double a = i * 0.55, rad = 0.7 - i * 0.012;
                sl.sendParticles(d, cx + Math.cos(a) * rad, pos.getY() + 1.2 + i * 0.09, cz + Math.sin(a) * rad, 1, 0, 0, 0, 0);
            }
            sl.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.2f, 0.9f);
        }
        if (r >= 3) {   // jackpot : colonne de lumière dorée, gerbes, fanfare
            DustParticleOptions d = dust(rgb, 2f);
            for (double y = 1.2; y < 14; y += 0.4) sl.sendParticles(d, cx, pos.getY() + y, cz, 2, 0.08, 0.1, 0.08, 0);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, cx, pos.getY() + 1.8, cz, 60, 0.4, 0.6, 0.4, 0.5);
            sl.sendParticles(ParticleTypes.FIREWORK, cx, pos.getY() + 2.5, cz, 40, 0.5, 0.8, 0.5, 0.15);
            sl.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 1.2f, 1f);
            if (p != null) p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.7f, 1.1f);
        }
        if (p == null) return;
        String text = revealText != null ? revealText.getString() : "";
        p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("warforge.ready", text)), false);
        if (r >= 2 && p.distanceToSqr(cx, pos.getY(), cz) < 32 * 32) {
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(4, 30, 10));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(com.wavesurvivor.i18n.WSLang.t("warforge.jackpot." + r))));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.literal(text)));
        }
    }

    /** La forge va disparaître (forteresse effacée) : l'objet oublié revient à son propriétaire (ou tombe sur place). */
    public void returnToOwner(ServerLevel sl) {
        if (stored.isEmpty()) return;
        ItemStack st = stored;
        stored = ItemStack.EMPTY;
        ServerPlayer p = owner == null ? null : sl.getServer().getPlayerList().getPlayer(owner);
        if (p != null) {
            if (!p.getInventory().add(st)) p.drop(st, false);
            p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("warforge.returned")), false);
        } else {
            sl.addFreshEntity(new ItemEntity(sl, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, st));
        }
        owner = null;
        setPhase(IDLE);
    }

    // ─── Synchronisation ───

    @Override
    protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        if (!stored.isEmpty()) t.put("display", stored.save(new CompoundTag()));
        if (owner != null) t.putUUID("owner", owner);
        t.putInt("phase", phase);
        t.putLong("start", phaseStart);
        t.putInt("color", color);
        t.putInt("paid", paid);
    }

    @Override
    public void load(CompoundTag t) {
        super.load(t);
        stored = t.contains("display") ? ItemStack.of(t.getCompound("display")) : ItemStack.EMPTY;
        owner = t.hasUUID("owner") ? t.getUUID("owner") : null;
        phase = t.getInt("phase");
        phaseStart = t.getLong("start");
        color = t.contains("color") ? t.getInt("color") : 0xFFFFFF;
        paid = t.getInt("paid");
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = new CompoundTag();
        saveAdditional(t);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public AABB getRenderBoundingBox() { return new AABB(worldPosition).inflate(1, 2, 1); }
}
