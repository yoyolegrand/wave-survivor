package com.wavesurvivor.fusion;

import com.wavesurvivor.registry.ModBlockEntities;
import com.wavesurvivor.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 2.2 — Entité de l'ASTROLABE DE FUSION : garde les objets posés (ils flottent au-dessus du bloc) et l'état de l'animation.
 * Cases : 0 forme, 1 couleurs, 2 catalyseur, 3 résultat (onglet Fusionner) · 4 relique fusionnée, 5-6 reliques rendues (onglet Séparer).
 * L'échange des objets est atomique au moment du « contact » de l'animation : casser le bloc avant ne fait rien perdre.
 */
public class FusionAstrolabeBlockEntity extends BlockEntity {

    public static final int SHAPE = 0, COLOURS = 1, CATALYST = 2, RESULT = 3, FUSED = 4, OUT_A = 5, OUT_B = 6, SIZE = 7;
    /** Fusion : contact à 1,6 s, fin (anneaux revenus au calme) à 2,6 s. Séparation : reliques posées à 1,8 s, fin à 2,6 s. */
    public static final int FUSE_CONTACT = 32, FUSE_END = 52, SEP_OUT = 36, SEP_END = 52;

    public final SimpleContainer items = new SimpleContainer(SIZE) {
        @Override
        public void setChanged() {
            super.setChanged();
            FusionAstrolabeBlockEntity.this.changed();
        }
    };
    /** Animation : 0 aucune, 1 fusion, 2 séparation ; début (temps du monde). */
    private int anim;
    private long animStart;
    private String pendingSlot = "";
    /** Client : reliques figées au début de l'animation (pour les spirales). */
    public ItemStack animA = ItemStack.EMPTY, animB = ItemStack.EMPTY, animFused = ItemStack.EMPTY;

    public FusionAstrolabeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FUSION_ASTROLABE.get(), pos, state);
    }

    public boolean busy() { return anim != 0; }

    public int anim() { return anim; }

    public long animStart() { return animStart; }

    public ItemStack get(int i) { return items.getItem(i); }

    // ─── Lancement (serveur) ───

    public void startFuse(String slot) {
        if (level == null) return;
        pendingSlot = slot == null ? "" : slot;
        begin(1);
    }

    public void startSeparate() { begin(2); }

    private void begin(int type) {
        anim = type;
        animStart = level.getGameTime();
        setActive(true);
        level.blockEvent(worldPosition, getBlockState().getBlock(), 1, type);   // le client lance l'animation
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.8f, 1.6f);
        changed();
    }

    private void setActive(boolean on) {
        if (level == null) return;
        BlockState st = getBlockState();
        if (st.hasProperty(FusionAstrolabeBlock.ACTIVE) && st.getValue(FusionAstrolabeBlock.ACTIVE) != on)
            level.setBlock(worldPosition, st.setValue(FusionAstrolabeBlock.ACTIVE, on), Block.UPDATE_ALL);
    }

    // ─── Boucle (serveur) ───

    public static void serverTick(Level level, BlockPos pos, BlockState state, FusionAstrolabeBlockEntity be) {
        if (be.anim == 0) return;
        ServerLevel sl = (ServerLevel) level;
        long t = level.getGameTime() - be.animStart;
        double cx = pos.getX() + 0.5, cy = pos.getY() + 0.875, cz = pos.getZ() + 0.5;
        if (be.anim == 1) {
            if (t < FUSE_CONTACT && t % 2 == 0) {   // particules de plus en plus nombreuses
                int n = 1 + (int) (t / 5);
                sl.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, n, 0.35, 0.25, 0.35, 0.02);
                sl.sendParticles(ParticleTypes.WITCH, cx, cy, cz, n, 0.35, 0.25, 0.35, 0.02);
            }
            if (t == FUSE_CONTACT) {   // contact : échange atomique, flash, onde, sons
                ItemStack a = be.items.getItem(SHAPE), b = be.items.getItem(COLOURS);
                if (!a.isEmpty() && !b.isEmpty()) {
                    ItemStack res = FusedRelic.create(ModItems.FUSED_RELIC.get(), a, b, be.pendingSlot);
                    be.items.setItem(SHAPE, ItemStack.EMPTY);
                    be.items.setItem(COLOURS, ItemStack.EMPTY);
                    be.items.setItem(RESULT, res);
                }
                wave(sl, pos);
                sl.sendParticles(ParticleTypes.FLASH, cx, cy, cz, 1, 0, 0, 0, 0);
                sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.4f, 1f);
                com.wavesurvivor.fx.ShowFx.later(4, () -> sl.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.2f, 1.2f));
            }
            if (t >= FUSE_END) be.finish();
        } else {
            if (t < SEP_OUT && t % 2 == 0) sl.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, 2 + (int) (t / 8), 0.3, 0.2, 0.3, 0.03);
            if (t == 8) {
                sl.sendParticles(ParticleTypes.FLASH, cx, cy, cz, 1, 0, 0, 0, 0);
                sl.playSound(null, pos, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.2f, 0.8f);
            }
            if (t == SEP_OUT) {   // les deux reliques se posent : échange atomique
                ItemStack f = be.items.getItem(FUSED);
                if (FusedRelic.isFused(f)) {
                    be.items.setItem(OUT_A, FusedRelic.shape(f));
                    be.items.setItem(OUT_B, FusedRelic.colours(f));
                    be.items.setItem(FUSED, ItemStack.EMPTY);
                }
                wave(sl, pos);
                sl.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.2f, 0.8f);
            }
            if (t >= SEP_END) be.finish();
        }
    }

    /** Onde au sol : cercle de particules sur le socle (rayon 9 → 15 px). */
    private static void wave(ServerLevel sl, BlockPos pos) {
        for (int ring = 0; ring < 3; ring++) {
            double r = (9 + ring * 3) / 16.0;
            for (int i = 0; i < 20; i++) {
                double a = Math.PI * 2 * i / 20;
                sl.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5 + Math.cos(a) * r, pos.getY() + 0.55, pos.getZ() + 0.5 + Math.sin(a) * r, 1, 0, 0.01, 0, 0.01);
            }
        }
    }

    private void finish() {
        anim = 0;
        pendingSlot = "";
        setActive(false);
        changed();
    }

    // ─── Animation (client) ───

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id != 1) return super.triggerEvent(id, type);
        anim = type;
        animStart = level != null ? level.getGameTime() : 0;
        if (type == 1) {
            animA = items.getItem(SHAPE).copy();
            animB = items.getItem(COLOURS).copy();
            animFused = animA.isEmpty() || animB.isEmpty() ? ItemStack.EMPTY : FusedRelic.create(ModItems.FUSED_RELIC.get(), animA, animB, "");
        } else {
            animFused = items.getItem(FUSED).copy();
            animA = FusedRelic.shape(animFused);
            animB = FusedRelic.colours(animFused);
        }
        return true;
    }

    /** Client : l'animation est-elle terminée (temps écoulé) ? */
    public void clientTick() {
        if (anim != 0 && level != null && level.getGameTime() - animStart > (anim == 1 ? FUSE_END : SEP_END) + 5) anim = 0;
    }

    // ─── Sauvegarde et synchronisation ───

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        net.minecraft.core.NonNullList<ItemStack> l = net.minecraft.core.NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) l.set(i, items.getItem(i));
        ContainerHelper.saveAllItems(tag, l, true);
        tag.putInt("Anim", anim);
        tag.putLong("AnimStart", animStart);
        tag.putString("Slot", pendingSlot);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        net.minecraft.core.NonNullList<ItemStack> l = net.minecraft.core.NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, l);
        for (int i = 0; i < SIZE; i++) items.setItem(i, l.get(i));   // pas de setChanged pendant le chargement : le monde n'est pas encore là
        if (level == null || !level.isClientSide) {   // le client garde son animation en cours (déclenchée par l'événement de bloc)
            anim = tag.getInt("Anim");
            animStart = tag.getLong("AnimStart");
            pendingSlot = tag.getString("Slot");
        }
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
    public net.minecraft.world.phys.AABB getRenderBoundingBox() { return new net.minecraft.world.phys.AABB(worldPosition).inflate(0.5, 1, 0.5); }
}
