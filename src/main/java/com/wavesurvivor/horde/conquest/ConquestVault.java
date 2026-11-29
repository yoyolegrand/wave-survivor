package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.VaultPackets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * 2.2 — Salle forte : une porte de fer derrière le mur d'une salle (environ 1 forteresse sur 3), un coffre-fort au butin du gardien.
 * Clic droit sur la porte : mini-jeu de crochetage (3 goupilles, écran LockpickScreen). Réussi : la porte s'ouvre. Raté : l'alarme sonne,
 * des gardes d'élite accourent ; on ne peut réessayer qu'une fois tombés. Le Crochet du cambrioleur élargit beaucoup les zones (consommé
 * à la réussite).
 */
public final class ConquestVault {

    private ConquestVault() {}

    private static final Random RNG = new Random();
    private static boolean opened;
    private static final List<UUID> GUARDS = new ArrayList<>();

    private static int[] plan(ConquestFortress f) { return f == null ? null : f.gen.vault; }

    /** Début de forteresse : porte de fer posée, coffre-fort rempli (butin du gardien). */
    static void onFortress(ServerLevel l, ConquestFortress f) {
        opened = false;
        GUARDS.clear();
        int[] v = plan(f);
        if (v == null) return;
        Direction toRoom = Direction.getNearest(-v[9], 0, -v[10]);
        BlockPos d0 = f.world(v[0], v[1], v[2]);
        BlockState door = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, toRoom).setValue(DoorBlock.HINGE, DoorHingeSide.LEFT)
                .setValue(DoorBlock.OPEN, false);
        l.setBlock(d0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2 | 16);
        l.setBlock(d0.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2 | 16);
        BlockPos c = f.world(v[3], v[4], v[5]);
        l.setBlock(c, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, toRoom), 3);
        if (l.getBlockEntity(c) instanceof Container ct) ConquestLoot.fill(ct, f.n, ConquestLoot.Chest.GUARDIAN, RNG);
    }

    /** Porte de la salle forte (bas), en coordonnées du monde ; null sans salle forte. */
    static BlockPos door(ConquestFortress f) {
        int[] v = plan(f);
        return v == null ? null : f.world(v[0], v[1], v[2]);
    }

    /** Étage de la salle forte (−1 sans). */
    static int floor(ConquestFortress f) {
        int[] v = plan(f);
        return v == null ? -1 : v[6];
    }

    private static boolean guardsAlive(ServerLevel l) {
        GUARDS.removeIf(id -> {
            Entity e = l.getEntity(id);
            return e == null || !e.isAlive();
        });
        return !GUARDS.isEmpty();
    }

    /** Clic droit sur un bloc : la porte de la salle forte ouvre le mini-jeu. */
    static boolean click(ServerPlayer p, ConquestFortress f, BlockPos pos) {
        BlockPos d0 = door(f);
        if (d0 == null || (!pos.equals(d0) && !pos.equals(d0.above()))) return false;
        if (opened) return true;
        if (guardsAlive(p.serverLevel())) {
            p.displayClientMessage(WSLang.c("conquest.vault.guards"), true);
            return true;
        }
        boolean pick = hasLockpick(p);
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new VaultPackets.Open(d0, pick));
        p.serverLevel().playSound(null, d0, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 0.8f, 1.4f);
        return true;
    }

    private static boolean hasLockpick(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(com.wavesurvivor.registry.ModItems.LOCKPICK.get())) return true;
        return false;
    }

    /** Résultat du mini-jeu (paquet). */
    public static void result(ServerPlayer p, BlockPos pos, boolean ok) {
        ConquestFortress f = ConquestRun.fortress();
        BlockPos d0 = door(f);
        ServerLevel l = p.serverLevel();
        if (d0 == null || !d0.equals(pos) || opened || p.distanceToSqr(d0.getX() + 0.5, d0.getY(), d0.getZ() + 0.5) > 64 || guardsAlive(l)) return;
        if (ok) {
            opened = true;
            if (hasLockpick(p) && !p.isCreative()) {   // le crochet sert une fois
                var inv = p.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++)
                    if (inv.getItem(i).is(com.wavesurvivor.registry.ModItems.LOCKPICK.get())) { inv.getItem(i).shrink(1); break; }
            }
            l.setBlock(d0.above(), Blocks.AIR.defaultBlockState(), 2 | 16);
            l.setBlock(d0, Blocks.AIR.defaultBlockState(), 3);
            l.playSound(null, d0, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1f, 0.7f);
            l.playSound(null, d0, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6f, 1.6f);
            l.sendParticles(ParticleTypes.WAX_ON, d0.getX() + 0.5, d0.getY() + 1, d0.getZ() + 0.5, 30, 0.4, 0.8, 0.4, 0.2);
            for (ServerPlayer o : l.players()) o.sendSystemMessage(WSLang.c("conquest.vault.opened", p.getGameProfile().getName()));
            ConquestChronicle.event("treasure", "chronicle.ev.vault", p.getGameProfile().getName(), f.n);
            return;
        }
        // Raté : l'alarme sonne, des gardes d'élite accourent devant la porte
        int[] v = plan(f);
        BlockPos out = f.world(v[7], v[1], v[8]);
        l.playSound(null, d0, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 0.6f);
        l.playSound(null, d0, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.5f, 1.6f);
        int n = f.n >= 10 ? 3 : 2;
        GUARDS.addAll(ConquestRun.vaultGuards(l, out, n));
        for (ServerPlayer o : l.players()) o.sendSystemMessage(WSLang.c("conquest.vault.alarm", p.getGameProfile().getName()));
    }

    public static void reset() {
        opened = false;
        GUARDS.clear();
    }

    /** /ws conquest vault (test) : {étage, x, y, z} de la porte, ou null sans salle forte. */
    public static int[] where() {
        ConquestFortress f = ConquestRun.fortress();
        BlockPos d = door(f);
        return d == null ? null : new int[]{floor(f) + 1, d.getX(), d.getY(), d.getZ()};
    }

    static ItemStack lockpick() { return new ItemStack(com.wavesurvivor.registry.ModItems.LOCKPICK.get()); }
}
