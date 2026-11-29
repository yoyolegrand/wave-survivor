package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.difficulty.Difficulty;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 2.2 — Îlot enchaîné : minutage du lancement côté serveur (sons, particules, embarquement) ; le client reçoit le départ par un
 * événement de bloc et anime l'îlot (voir {@code ConquestLauncherRenderer}). Timeline en ticks (fiche, reference/preview.py).
 */
public class ConquestLauncherBlockEntity extends BlockEntity {

    // ─── Timeline (ticks depuis le clic) ───
    public static final int CHARGE0 = 4, CHARGE_GAP = 4, BREAK0 = 20, BREAK_GAP = 5, RISE = 40, FLASH = 72, EMBARK = 78,
            DESCEND = 92, REGROW_GAP = 6, END = 130;
    /** Rayon d'embarquement (blocs). */
    public static final double RADIUS = 6;
    /** Attaches des chaînes sur les bornes (px). */
    public static final double[][] POSTS = {{1.6, 1.6}, {14.4, 1.6}, {1.6, 14.4}, {14.4, 14.4}};   // HD : centres des bornes (px)

    private boolean launching;
    private long animStart;
    private UUID opener;
    private String difficulty = "", hordeName = "";

    public ConquestLauncherBlockEntity(BlockPos pos, BlockState state) {
        super(com.wavesurvivor.registry.ModBlockEntities.CONQUEST_LAUNCHER.get(), pos, state);
    }

    public boolean launching() { return launching; }

    public long animStart() { return animStart; }

    // ─── Clic ───

    private static HordeConfigMultiData conquestHorde() {
        var cfg = WaveSurvivorMod.getConfig();
        if (cfg == null || cfg.hordeConfigMulti == null) return null;
        for (HordeConfigMultiData h : cfg.hordeConfigMulti) if (h != null && h.configData != null && h.configData.isConquest()) return h;
        return null;
    }

    /** Clic droit : écran de lancement (comme l'autel) avec toutes les Conquêtes de la config ; déjà en cours : l'état. */
    void use(ServerPlayer p) {
        if (!(level instanceof ServerLevel l)) return;
        if (ConquestManager.active()) {
            for (Component c : ConquestManager.status(l.getServer())) p.sendSystemMessage(c);
            return;
        }
        if (launching) return;
        // 2.2 — Accroupi + clic droit, deux fois en 5 s : délier la Conquête
        if (p.isShiftKeyDown() && !bound.isEmpty()) {
            long now = l.getGameTime();
            if (p.getUUID().equals(unbindBy) && now - unbindAt <= 100) {
                String old = bound;
                setBound("");
                unbindBy = null;
                l.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.CHAIN_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 1.2f, 0.8f);
                p.sendSystemMessage(WSLang.c("conquest.launcher.unbound", WSLang.t(old)));
            } else {
                unbindBy = p.getUUID();
                unbindAt = now;
                p.displayClientMessage(WSLang.c("conquest.launcher.unbind_confirm", WSLang.t(bound)), true);
            }
            return;
        }
        HordeConfigMultiData h = bound.isEmpty() ? null : WaveSurvivorMod.getConfig().findHorde(bound);
        if (h == null || h.configData == null || !h.configData.isConquest()) {   // pas (ou plus) de Conquête liée : écran de liaison
            if (!bound.isEmpty()) setBound("");
            com.wavesurvivor.altar.AltarManager.openBindScreen(p, worldPosition, true);
            return;
        }
        openLaunch(p);
    }

    /** Écran de lancement de la Conquête liée (difficulté, Lancer). */
    public void openLaunch(ServerPlayer p) {
        var cfg = WaveSurvivorMod.getConfig();
        HordeConfigMultiData h = cfg == null || bound.isEmpty() ? null : cfg.findHorde(bound);
        if (h == null) return;
        List<com.wavesurvivor.network.OpenAltarConfirmScreenPacket.Variant> variants = new ArrayList<>();
        variants.add(com.wavesurvivor.altar.AltarManager.variantOf(p, h, WSLang.t(h.hordeName)));
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.OpenAltarConfirmScreenPacket(worldPosition, h.hordeName, variants));
    }

    /** 2.2 — Conquête liée à l'îlot (vide = aucune). */
    private String bound = "";
    private UUID unbindBy;
    private long unbindAt;

    public String bound() { return bound; }

    public void setBound(String name) {
        bound = name == null ? "" : name;
        setChanged();
    }

    /** Bouton « Lancer » de l'écran : mêmes vérifications que l'autel, puis l'animation (embarquement à 3,9 s). */
    public void startFromMenu(ServerPlayer p, HordeConfigMultiData h, String diffId) {
        if (!(level instanceof ServerLevel l) || launching) return;
        if (ConquestManager.active()) {
            for (Component c : ConquestManager.status(l.getServer())) p.sendSystemMessage(c);
            return;
        }
        if (h == null || h.configData == null || !h.configData.isConquest()) {
            p.displayClientMessage(WSLang.c("conquest.launcher.no_horde"), true);
            return;
        }
        if (p.distanceToSqr(worldPosition.getCenter()) > 10 * 10) return;
        if (!com.wavesurvivor.horde.difficulty.HordeProgress.unlocked(p, h) && !p.isCreative()) {
            com.wavesurvivor.horde.difficulty.HordeProgress.explain(p, h);
            return;
        }
        if (!com.wavesurvivor.altar.HordeModRequirements.allInstalled(com.wavesurvivor.altar.HordeModRequirements.of(h))) {
            p.displayClientMessage(WSLang.c("conquest.launcher.mods"), true);
            return;
        }
        List<Difficulty> allowed = new ArrayList<>(Difficulty.allowed(h.configData.difficulties));
        Difficulty cur = Difficulty.byId(diffId);
        if (cur == null || !allowed.contains(cur)) cur = Difficulty.defaultFor(h.configData.difficulties);
        if (!ConquestManager.canLaunch(p)) return;
        hordeName = h.hordeName;
        difficulty = cur.id;
        launching = true;
        animStart = l.getGameTime();
        opener = p.getUUID();
        l.setBlock(worldPosition, getBlockState().setValue(ConquestLauncherBlock.ACTIVE, true), 3);
        l.blockEvent(worldPosition, getBlockState().getBlock(), 1, 0);   // le client lance l'animation
        l.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.4f, 1f);
        for (ServerPlayer o : l.players())
            if (o.distanceToSqr(worldPosition.getCenter()) < 32 * 32)
                o.displayClientMessage(WSLang.c("conquest.launcher.gather", p.getGameProfile().getName(), WSLang.t("difficulty." + cur.id)), true);
        setChanged();
    }

    // ─── Serveur ───

    public static void serverTick(Level level, BlockPos pos, BlockState state, ConquestLauncherBlockEntity be) {
        if (!be.launching || !(level instanceof ServerLevel l)) return;
        long t = l.getGameTime() - be.animStart;
        double cx = pos.getX() + 0.5, cy = pos.getY(), cz = pos.getZ() + 0.5;
        // Les chaînes se chargent (aigu croissant), puis cassent une à une
        for (int k = 0; k < 4; k++) {
            if (t == CHARGE0 + (long) CHARGE_GAP * k) l.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1f, 0.9f + 0.25f * k);
            if (t == BREAK0 + (long) BREAK_GAP * k) {
                l.playSound(null, pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1.2f, 0.8f);
                l.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5f, 0.5f);
                double mx = pos.getX() + (POSTS[k][0] + 8) / 32, mz = pos.getZ() + (POSTS[k][1] + 8) / 32;
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, mx, cy + 1.1, mz, 14, 0.15, 0.2, 0.15, 0.15);
                l.sendParticles(ParticleTypes.END_ROD, mx, cy + 1.1, mz, 6, 0.1, 0.15, 0.1, 0.05);
            }
            if (t == DESCEND + (long) REGROW_GAP * k) l.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1f, 1f);
        }
        if (t == RISE) l.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.4f, 0.8f);
        if (t == RISE + 4) l.playSound(null, pos, SoundEvents.ELYTRA_FLYING, SoundSource.BLOCKS, 0.35f, 1.2f);
        // Rayon d'embarquement : cercle de particules jusqu'au départ
        if (t < EMBARK && t % 4 == 0)
            for (int i = 0; i < 48; i++) {
                double a = i * Math.PI * 2 / 48 + t * 0.02;
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, cx + Math.cos(a) * RADIUS, cy + 0.15, cz + Math.sin(a) * RADIUS, 1, 0, 0.02, 0, 0);
            }
        // Onde au sol (10 → 40 px) pendant l'arrachement
        if (t >= RISE && t < 96 && t % 2 == 0) {
            double r = (10 + 30 * Math.min(1, (t - RISE) / 50.0)) / 16.0;
            for (int i = 0; i < 28; i++) {
                double a = i * Math.PI * 2 / 28;
                l.sendParticles(ParticleTypes.GLOW, cx + Math.cos(a) * r, cy + 0.3, cz + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
        }
        // Flash de départ
        if (t == FLASH) {
            l.sendParticles(ParticleTypes.FLASH, cx, cy + 1.5, cz, 1, 0, 0, 0, 0);
            l.playSound(null, pos, SoundEvents.PORTAL_TRAVEL, SoundSource.BLOCKS, 0.25f, 1.6f);
            l.playSound(null, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.2f, 0.7f);
        }
        if (t >= FLASH && t < 88 && t % 2 == 0) l.sendParticles(ParticleTypes.END_ROD, cx, cy + 1.5, cz, 10, 0.8, 0.8, 0.8, 0.12);
        // Embarquement : tous les joueurs à 6 blocs partent
        if (t == EMBARK) be.embark(l);
        if (t >= END) {
            be.launching = false;
            l.setBlock(pos, state.setValue(ConquestLauncherBlock.ACTIVE, false), 3);
            be.setChanged();
        }
    }

    private void embark(ServerLevel l) {
        var cfg = WaveSurvivorMod.getConfig();
        HordeConfigMultiData h = cfg != null && !hordeName.isEmpty() ? cfg.findHorde(hordeName) : null;
        if (h == null) h = conquestHorde();
        List<ServerPlayer> team = new ArrayList<>();
        for (ServerPlayer p : l.getEntitiesOfClass(ServerPlayer.class, new AABB(worldPosition).inflate(RADIUS + 1, 4, RADIUS + 1)))
            if (!p.isSpectator() && p.isAlive() && p.position().distanceTo(worldPosition.getCenter()) <= RADIUS + 0.5) team.add(p);
        ServerPlayer who = opener == null ? null : l.getServer().getPlayerList().getPlayer(opener);
        if (who == null && !team.isEmpty()) who = team.get(0);
        if (h == null || team.isEmpty() || who == null) {
            l.playSound(null, worldPosition, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1f, 0.5f);
            return;
        }
        Difficulty d = Difficulty.byId(difficulty);
        if (d == null) d = Difficulty.defaultFor(h.configData.difficulties);
        ConquestManager.difficulty = d;
        if (!ConquestManager.launch(who, l, h, team)) l.playSound(null, worldPosition, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1f, 0.5f);
    }

    // ─── Client ───

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id != 1) return super.triggerEvent(id, param);
        launching = true;
        animStart = level != null ? level.getGameTime() : 0;
        return true;
    }

    public void clientTick() {
        if (launching && level != null && level.getGameTime() - animStart > END + 5) launching = false;
    }

    // ─── Sauvegarde / synchro ───

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Difficulty", difficulty);
        tag.putString("Bound", bound);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        difficulty = tag.getString("Difficulty");
        bound = tag.getString("Bound");
        if (tag.contains("AnimStart")) {   // synchro client (chunk chargé pendant un lancement)
            launching = tag.getBoolean("Launching");
            animStart = tag.getLong("AnimStart");
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag t = super.getUpdateTag();
        t.putString("Difficulty", difficulty);
        t.putBoolean("Launching", launching);
        t.putLong("AnimStart", animStart);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public AABB getRenderBoundingBox() { return new AABB(worldPosition).inflate(1, 0, 1).expandTowards(0, 8, 0); }
}
