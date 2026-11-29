package com.wavesurvivor.altar;

import com.wavesurvivor.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * BlockEntity de l'Autel Runique (bloc de base du Monolithe runique).
 *   Serveur : pose les parties manquantes (anciens autels), tient à jour l'état du lien et synchronise
 *             l'id du préréglage de particules (les préréglages Glyphes / Orbes / Éclats sont générés côté client).
 *   Client  : particules d'orbite (MonolithFx) et horloge d'animation du rendu.
 */
public class AltarBlockEntity extends BlockEntity {

    /** Horloge client (pulsation du rendu). */
    public int time;
    /** Préréglage de particules (synchronisé par le serveur, null tant qu'il n'est pas connu). */
    private String particle;
    private boolean partsChecked, loggedBlocked;

    // Arène (1.8) : si l'autel appartient à une arène toute faite, de quoi retrouver ses repères (coin d'origine, rotation, niveau du sol)
    private String arenaId = null;
    private int arenaRot, arenaOx, arenaY0, arenaOz;
    private boolean arenaRewarded = false;

    public String arenaId() { return arenaId; }
    public int arenaRot() { return arenaRot; }
    public int arenaOx() { return arenaOx; }
    public int arenaY0() { return arenaY0; }
    public int arenaOz() { return arenaOz; }
    public boolean arenaRewarded() { return arenaRewarded; }
    public String particle() { return particle; }

    public void setArena(String id, int rot, int ox, int y0, int oz) {
        arenaId = id;
        arenaRot = rot;
        arenaOx = ox;
        arenaY0 = y0;
        arenaOz = oz;
    }

    public void setArenaRewarded(boolean v) {
        arenaRewarded = v;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (arenaId != null) {
            tag.putString("ArenaId", arenaId);
            tag.putInt("ArenaRot", arenaRot);
            tag.putInt("ArenaOx", arenaOx);
            tag.putInt("ArenaY0", arenaY0);
            tag.putInt("ArenaOz", arenaOz);
            tag.putBoolean("ArenaRewarded", arenaRewarded);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        arenaId = tag.contains("ArenaId") ? tag.getString("ArenaId") : null;
        arenaRot = tag.getInt("ArenaRot");
        arenaOx = tag.getInt("ArenaOx");
        arenaY0 = tag.getInt("ArenaY0");
        arenaOz = tag.getInt("ArenaOz");
        arenaRewarded = tag.getBoolean("ArenaRewarded");
        if (tag.contains("Particle")) particle = tag.getString("Particle");
    }

    // ─── Synchronisation client (préréglage de particules) ───

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        if (particle != null) tag.putString("Particle", particle);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        if (tag.contains("Particle")) particle = tag.getString("Particle");
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.getTag();
        if (tag != null && tag.contains("Particle")) particle = tag.getString("Particle");
    }

    public AltarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ALTAR_RUNIC.get(), pos, state);
    }

    // ─── Ticks ───

    public static void serverTick(Level level, BlockPos pos, BlockState state, AltarBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) return;
        long t = level.getGameTime() + (pos.asLong() & 7);
        // Anciens autels (2.1) ou parties effacées : on repose le milieu et le sommet si l'air le permet
        if (!be.partsChecked || t % 100 == 0) {
            be.partsChecked = true;
            if (!MonolithParts.ensure(level, pos, state, 3) && !be.loggedBlocked) {
                be.loggedBlocked = true;
                MonolithParts.logBlocked(pos);
            }
        }
        if (t % 10 == 0) {
            AltarBlock.syncLink(sl, pos);
            be.syncParticle(sl);
        }
    }

    /** Préréglage voulu : celui du store (âmes si ancien autel sans réglage), Glyphes si l'autel n'est pas enregistré. */
    private void syncParticle(ServerLevel sl) {
        AltarStore.AltarEntry e = AltarStore.get(sl.dimension().location().toString(), worldPosition);
        String want = e == null ? AltarParticles.GLYPHES.id : (e.particle != null ? e.particle : AltarParticles.AMES.id);
        if (want.equals(particle)) return;
        particle = want;
        setChanged();
        BlockState st = getBlockState();
        sl.sendBlockUpdated(worldPosition, st, st, 3);
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, AltarBlockEntity be) {
        be.time++;
        com.wavesurvivor.client.MonolithFx.tick(level, pos, state, be);
    }

    /** Le monolithe fait plus de 3 blocs de haut et ses éboulis débordent : boîte de rendu élargie. */
    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition.offset(-1, 0, -1), worldPosition.offset(2, 4, 2));
    }
}
