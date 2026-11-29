package com.wavesurvivor.horde.chaos;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;

/**
 * Tracker des entités éphémères (marchands du chaos) à despawn après un délai.
 * Ticked chaque seconde par HordeTickHandler.
 */
public class ChaosTracker {

    /** 2.2 : suivi par l'identifiant unique (et le tag de suivi, porté aussi par un éventuel remplaçant), plus par l'identifiant temporaire. */
    private static class Pending {
        final java.util.UUID id;
        final long despawnTick;
        Pending(java.util.UUID id, long despawnTick) {
            this.id = id;
            this.despawnTick = despawnTick;
        }
    }

    private static final List<Pending> PENDING = new ArrayList<>();

    public static void schedule(java.util.UUID id, long despawnTick) {
        if (id != null) PENDING.add(new Pending(id, despawnTick));
    }

    public static void tick(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        long now = server.getTickCount();
        var it = PENDING.iterator();
        while (it.hasNext()) {
            Pending p = it.next();
            if (now < p.despawnTick) continue;

            // L'entité (ou son remplaçant repris), dans toutes les dimensions
            Entity e = com.wavesurvivor.horde.merchant.WsVillagers.findAnywhere(server, p.id);
            if (e != null && e.isAlive() && e.level() instanceof ServerLevel lvl) {
                // Effet visuel + sonore au despawn (poof + villager.no comme le JS d'origine)
                lvl.sendParticles(ParticleTypes.POOF,
                        e.getX(), e.getY() + 1.0, e.getZ(),
                        20, 0.5, 0.5, 0.5, 0.05);
                lvl.playSound(null, e.blockPosition(),
                        SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0f, 1.0f);
                e.discard();
            }
            it.remove();
        }
    }

    public static void clearAll(MinecraftServer server) {
        if (PENDING.isEmpty()) return;
        for (Pending p : PENDING) {
            Entity e = com.wavesurvivor.horde.merchant.WsVillagers.findAnywhere(server, p.id);
            if (e != null && e.isAlive()) e.discard();
        }
        PENDING.clear();
    }
}
