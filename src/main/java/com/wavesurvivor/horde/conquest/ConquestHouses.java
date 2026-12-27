package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — Règles des lieux visitables (terrain : {@code gen/VisitPass}) : tours de façade, donjon du sommet, maisons et ruines du hameau.
 * Bâtiments des toits et repaire du Boss (gen/RoofVisit) : même règle, derrière leur propre grille.
 * Un coffre (butin par joueur) ou un tonneau de vivres dans chacun. Un à trois monstres apparaissent au premier joueur qui entre ; ils ne
 * comptent pas dans l'objectif de l'étage. La grille entre l'arène et le donjon se lève quand le Boss est vaincu ; avant cela, on ne
 * rejoint le donjon qu'en escaladant la montagne.
 */
public final class ConquestHouses {

    private ConquestHouses() { }

    private static final Random RNG = new Random();
    private static ConquestFortress fort;
    private static boolean gateOpen;
    private static long ticks;
    private static final Set<Integer> AWAKE = new HashSet<>();
    private static final Set<String> TOLD = new HashSet<>();
    /** Habitant : lieu qu'il garde. */
    private static final Map<UUID, Integer> MOBS = new HashMap<>();

    static void clear() {
        fort = null;
        gateOpen = false;
        AWAKE.clear();
        TOLD.clear();
        MOBS.clear();
    }

    /** Début d'une forteresse : coffres et tonneaux garnis. */
    static void begin(ServerLevel l, ConquestFortress f) {
        clear();
        if (f.gen.visits.isEmpty()) return;
        fort = f;
        for (int[] c : f.gen.looseBarrels) {   // tonneaux oubliés dans les bâtiments des toits
            BlockPos p = at(c);
            if (!(l.getBlockEntity(p) instanceof Container ct)) continue;
            ConquestLoot.fill(ct, f.n, ConquestLoot.Chest.BARREL, RNG);
            ConquestChests.track(ct, p, ConquestLoot.Chest.BARREL, f.n, false);
        }
        for (FortressGen.Visit v : f.gen.visits) {
            BlockPos p = at(v.chest());
            if (!(l.getBlockEntity(p) instanceof Container ct)) continue;
            ConquestLoot.Chest kind = v.barrel() ? ConquestLoot.Chest.BARREL : "keep".equals(v.kind()) ? ConquestLoot.Chest.SECRET : ConquestLoot.Chest.NORMAL;
            ConquestLoot.fill(ct, f.n, kind, RNG);
            ConquestChests.track(ct, p, kind, f.n, false);
        }
    }

    private static BlockPos at(int[] c) { return fort.world(c[0], c[1], c[2]); }

    /** Commande de test : une ligne par lieu, un clic y téléporte. */
    public static List<Component> doors() {
        List<Component> out = new ArrayList<>();
        if (fort == null) return out;
        for (FortressGen.Visit v : fort.gen.visits) {
            BlockPos d = at(v.door());
            out.add(WSLang.c("conquest.house.cmd_line", WSLang.t("conquest.house." + v.kind()), d.getX(), d.getY(), d.getZ()).copy()
                    .withStyle(s -> s.withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/tp @s " + d.getX() + " " + d.getY() + " " + d.getZ()))));
        }
        return out;
    }

    private static boolean inside(Entity e, FortressGen.Visit v) {
        BlockPos o = fort.origin, p = e.blockPosition();
        int x = p.getX() - o.getX(), y = p.getY() - o.getY(), z = p.getZ() - o.getZ();
        return v.cells().contains(BlockPos.asLong(x, y, z));
    }

    /** Appelé toutes les 10 ticks par ConquestRun. */
    static void tick(ServerLevel l, List<ServerPlayer> team) {
        if (fort == null) return;
        ticks++;
        if (!gateOpen && ConquestRun.summitCleared()) {
            gateOpen = true;
            raise(l, team, fort.gen.keepGate, "conquest.house.gate");
            raise(l, team, fort.gen.roofGate, "conquest.house.roof_gate");
        }
        List<FortressGen.Visit> vs = fort.gen.visits;
        for (ServerPlayer p : team)
            for (int i = 0; i < vs.size(); i++) {
                FortressGen.Visit v = vs.get(i);
                if (!inside(p, v)) continue;
                if (TOLD.add(p.getUUID() + v.kind())) p.displayClientMessage(WSLang.c("conquest.house." + v.kind() + ".enter"), true);
                if (AWAKE.add(i)) wake(l, i, v);
                break;
            }
        if (ticks % 4 == 0) leash(l);
    }

    private static void raise(ServerLevel l, List<ServerPlayer> team, List<int[]> gate, String msg) {
        if (gate.isEmpty()) return;
        for (int[] c : gate) {
            BlockPos p = at(c);
            if (!l.getBlockState(p).is(Blocks.IRON_BARS)) continue;
            l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            l.sendParticles(ParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 4, 0.2, 0.3, 0.2, 0.01);
        }
        l.playSound(null, at(gate.get(0)), SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.5f, 0.6f);
        for (ServerPlayer p : team) p.sendSystemMessage(WSLang.c(msg));
    }

    /** Premier joueur dans un lieu : un à trois habitants, assez petits pour y tenir. */
    private static void wake(ServerLevel l, int i, FortressGen.Visit v) {
        List<HordeEntity> pool = new ArrayList<>(ConquestRules.pool(ConquestRules.virtualWave(fort.n, 0)));
        if (pool.isEmpty() || v.spots().isEmpty()) return;
        int count = Math.min(v.spots().size(), 1 + RNG.nextInt(fort.n >= 3 ? 3 : 2));
        List<int[]> spots = new ArrayList<>(v.spots());
        Collections.shuffle(spots, RNG);
        for (int k = 0; k < count; k++) {
            BlockPos p = at(spots.get(k));
            Collections.shuffle(pool, RNG);
            for (HordeEntity t : pool) {   // un monstre trop gros pour la pièce : on passe au suivant
                LivingEntity le = ConquestRun.spawnUnit(l, t, p, 1, 1, false);
                if (le == null) continue;
                le.setPos(le.getX(), le.getY() + 0.1, le.getZ());   // au-dessus du tapis, sinon il compte comme un obstacle
                if (le.getBbWidth() > 1.2 || le.getBbHeight() > 3.2 || !l.noCollision(le)) {
                    le.discard();
                    continue;
                }
                MOBS.put(le.getUUID(), i);
                l.sendParticles(ParticleTypes.POOF, le.getX(), le.getY() + 0.8, le.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
                break;
            }
        }
    }

    /** Un habitant parti trop loin (ou tombé de l'île) revient chez lui. */
    private static void leash(ServerLevel l) {
        MOBS.keySet().removeIf(id -> l.getEntity(id) instanceof LivingEntity e && !e.isAlive());
        for (var en : MOBS.entrySet()) {
            if (!(l.getEntity(en.getKey()) instanceof LivingEntity e)) continue;
            FortressGen.Visit v = fort.gen.visits.get(en.getValue());
            if (e.distanceToSqr(Vec3.atCenterOf(at(v.door()))) <= 32 * 32) continue;
            BlockPos to = at(v.spots().get(0));
            e.fallDistance = 0;
            e.setDeltaMovement(Vec3.ZERO);
            e.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        }
    }
}
