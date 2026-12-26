package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.fx.ShowFx;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ScreenFxPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — Ascenseur runique du dernier étage ({@code FortressGen#lift}) : une fois l'objectif rempli, une colonne de lumière s'allume
 * au-dessus du plateau. Dès qu'un joueur s'y tient, il se charge (plus vite si toute l'équipe est là), le puits s'ouvre dans le sol de
 * l'arène, l'équipe monte en lévitation avec le plateau, puis le sol se referme derrière elle. Après la victoire, s'accroupir sur le
 * plateau du haut fait redescendre en douceur.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestLift {

    private static final int CHARGE = 40, CHARGE_ALL = 20, RISE = 38, UP_MAX = 70, DOWN_MAX = 90;

    private enum Mode { IDLE, UP, DOWN }

    private static ConquestFortress fort;
    private static Mode mode = Mode.IDLE;
    private static int charge, t, firstAt, cool, spin;
    private static final Set<UUID> RIDERS = new HashSet<>();
    /** Colonne de lumière : halo coloré, cœur blanc. */
    private static final List<Display> BEAM = new ArrayList<>();
    private static final List<Display> PLATE = new ArrayList<>();
    private static BlockPos lo, hi;

    private ConquestLift() {}

    private static void clear(ServerLevel l) {
        if (l != null && mode != Mode.IDLE) finish(l, mode == Mode.UP);
        for (Display d : BEAM) ShowFx.remove(d);
        for (Display d : PLATE) ShowFx.remove(d);
        BEAM.clear();
        PLATE.clear();
        RIDERS.clear();
        fort = null;
        mode = Mode.IDLE;
        charge = cool = 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ev.getServer();
        ConquestFortress f = ConquestRun.fortress();
        if (f == null && fort == null) return;
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        boolean on = l != null && f != null && f.built && f.gen.lift != null && ConquestManager.phase() == ConquestManager.Phase.RUN && ConquestRun.liftOpen();
        if (!on || f != fort) {
            if (fort != null) clear(l);
            if (!on) return;
            int[] p = f.gen.lift;
            lo = f.world(p[0], p[2], p[1]);
            hi = f.world(p[0], p[3], p[1]);
            if (!l.isLoaded(lo) || !l.getBlockState(lo).is(f.gen.get(p[0], p[2], p[1]).getBlock())) return;   // forteresse posée avant la 2.4 : elle a encore son escalier
            fort = f;
            awake(l);
        }
        if (!l.isLoaded(lo)) return;
        long now = server.getTickCount();
        List<ServerPlayer> team = new ArrayList<>();
        for (ServerPlayer p : l.players()) if (ConquestManager.member(p.getUUID()) && p.isAlive() && !p.isSpectator()) team.add(p);
        if (now % 20 == 0) beam(l, team);
        ambience(l, team, now);
        switch (mode) {
            case IDLE -> idle(l, team, now);
            case UP -> up(l);
            case DOWN -> down(l);
        }
    }

    // ─── Attente et départ ───

    private static boolean on(ServerPlayer p, BlockPos pad) {
        return Math.abs(p.getX() - pad.getX() - 0.5) <= 1.5 && Math.abs(p.getZ() - pad.getZ() - 0.5) <= 1.5 && p.getY() >= pad.getY() + 0.9 && p.getY() < pad.getY() + 2.6;
    }

    private static void idle(ServerLevel l, List<ServerPlayer> team, long now) {
        if (cool > 0) { cool--; return; }
        List<ServerPlayer> below = team.stream().filter(p -> on(p, lo)).toList(), above = List.of();
        if (below.isEmpty() && ConquestRun.summitCleared()) {
            above = team.stream().filter(p -> on(p, hi)).toList();
            if (now % 20 == 0) for (ServerPlayer p : above) if (!p.isShiftKeyDown()) p.displayClientMessage(WSLang.c("conquest.lift.down_hint"), true);
            above = above.stream().filter(ServerPlayer::isShiftKeyDown).toList();
        }
        List<ServerPlayer> go = below.isEmpty() ? above : below;
        if (go.isEmpty()) { charge = 0; return; }
        BlockPos pad = below.isEmpty() ? hi : lo;
        long up = team.stream().filter(p -> p.getY() > hi.getY()).count();
        int need = below.isEmpty() || below.size() + up >= team.size() ? CHARGE_ALL : CHARGE;
        if (charge % 5 == 0) {
            l.playSound(null, pad, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.4f, 0.6f + 0.9f * charge / need);
            double r = 2.2 - 1.2 * charge / need;
            for (int k = 0; k < 12; k++) {   // anneau qui se resserre
                double a = Math.PI * k / 6 + charge * 0.1;
                l.sendParticles(ParticleTypes.END_ROD, pad.getX() + 0.5 + r * Math.cos(a), pad.getY() + 1.1, pad.getZ() + 0.5 + r * Math.sin(a), 1, 0, 0.02, 0, 0.005);
            }
            if (pad == lo && need == CHARGE) for (ServerPlayer p : go) p.displayClientMessage(WSLang.c("conquest.lift.charging"), true);
        }
        if (++charge >= need) launch(l, go, pad == lo);
    }

    private static void launch(ServerLevel l, List<ServerPlayer> go, boolean up) {
        charge = 0;
        t = 0;
        firstAt = -1;
        mode = up ? Mode.UP : Mode.DOWN;
        RIDERS.clear();
        shaft(l, true);
        for (ServerPlayer p : go) {
            RIDERS.add(p.getUUID());
            p.fallDistance = 0;
            if (up) p.addEffect(new MobEffectInstance(MobEffects.LEVITATION, UP_MAX, 5, false, false));
            else p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, DOWN_MAX, 0, false, false));
        }
        plate(l, up);
        l.playSound(null, up ? lo : hi, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.6f, up ? 1.4f : 0.9f);
        l.playSound(null, up ? lo : hi, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.BLOCKS, 1f, up ? 1.3f : 0.8f);
        ScreenFxPacket.shakeNear(l, up ? lo : hi, 6, 0.2f, 10);
    }

    // ─── Montée et descente ───

    private static ServerPlayer rider(ServerLevel l, UUID id) {
        return l.getPlayerByUUID(id) instanceof ServerPlayer p && p.isAlive() && !p.isSpectator() ? p : null;
    }

    private static boolean off(ServerPlayer p, double margin) {
        return Math.abs(p.getX() - lo.getX() - 0.5) > 1.5 + margin || Math.abs(p.getZ() - lo.getZ() - 0.5) > 1.5 + margin;
    }

    private static void up(ServerLevel l) {
        t++;
        boolean all = true;
        for (UUID id : List.copyOf(RIDERS)) {
            ServerPlayer p = rider(l, id);
            if (p == null) { RIDERS.remove(id); continue; }
            p.fallDistance = 0;
            boolean top = p.getY() >= hi.getY() + 1.02;
            if (!top && off(p, 0.6)) {   // sorti de la colonne : il retombe en douceur
                RIDERS.remove(id);
                p.removeEffect(MobEffects.LEVITATION);
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false));
                continue;
            }
            if (top) {
                if (firstAt < 0) firstAt = t;
                if (p.hasEffect(MobEffects.LEVITATION)) p.removeEffect(MobEffects.LEVITATION);
            } else all = false;
        }
        spiral(l, t / (double) RISE);
        if (RIDERS.isEmpty() || all || firstAt >= 0 && t - firstAt >= 8 || t >= UP_MAX) finish(l, true);
    }

    private static void down(ServerLevel l) {
        t++;
        boolean all = true;
        for (UUID id : List.copyOf(RIDERS)) {
            ServerPlayer p = rider(l, id);
            if (p == null) { RIDERS.remove(id); continue; }
            p.fallDistance = 0;
            if (p.getY() > lo.getY() + 1.3 && !(p.getY() > hi.getY() && off(p, 0.3))) all = false;   // il a quitté le plateau en haut : on ne l'attend pas
        }
        spiral(l, 1 - t / 45.0);
        if (all || t >= DOWN_MAX) finish(l, false);
    }

    /** Le puits se referme ; un joueur encore dedans est posé du bon côté. */
    private static void finish(ServerLevel l, boolean up) {
        for (ServerPlayer p : l.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            boolean rides = RIDERS.contains(p.getUUID());
            if (rides) {
                p.removeEffect(MobEffects.LEVITATION);
                if (!up) p.removeEffect(MobEffects.SLOW_FALLING);
                p.fallDistance = 0;
            }
            double feet = p.getY() - hi.getY();   // 0 = dalle du puits
            boolean inside = !off(p, 0.3) && feet > -2.4 && feet < 1;
            boolean late = rides && (up ? feet < 1 : feet < 1 && p.getY() > lo.getY() + 3) && !off(p, 0.6);
            if (!inside && !late) continue;
            p.teleportTo(l, p.getX(), (up ? hi : lo).getY() + 1.05, p.getZ(), p.getYRot(), p.getXRot());
            p.setDeltaMovement(Vec3.ZERO);
            p.hurtMarked = true;
        }
        shaft(l, false);
        BlockPos at = up ? hi : lo;
        l.playSound(null, at, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.4f, up ? 1.3f : 0.9f);
        l.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 30, 0.9, 0.1, 0.9, 0.06);
        for (Display d : PLATE) ShowFx.remove(d);
        PLATE.clear();
        RIDERS.clear();
        mode = Mode.IDLE;
        charge = 0;
        cool = 20;
    }

    /** Ouvre ou referme le sol de l'arène au-dessus du puits. */
    private static void shaft(ServerLevel l, boolean open) {
        int[] c = fort.gen.lift;
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockPos p = hi.offset(x, 0, z);
            BlockState s = fort.gen.get(c[0] + x, c[3], c[1] + z);
            if (open) {
                if (!l.getBlockState(p.above()).isAir() && l.getBlockState(p.above()).canBeReplaced()) l.setBlock(p.above(), Blocks.AIR.defaultBlockState(), 2);   // neige
                l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            } else if (s != null) l.setBlock(p, s, 2);
        }
    }

    // ─── Lumière ───

    private static void awake(ServerLevel l) {
        l.playSound(null, lo, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2f, 0.7f);
        l.playSound(null, lo, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.5f, 0.6f);
        l.sendParticles(ParticleTypes.END_ROD, lo.getX() + 0.5, lo.getY() + 1, lo.getZ() + 0.5, 60, 0.8, 0.2, 0.8, 0.12);
    }

    private static Block glass() {
        return switch (fort.gen.theme.id) {
            case "nether" -> Blocks.ORANGE_STAINED_GLASS;
            case "desert" -> Blocks.YELLOW_STAINED_GLASS;
            case "ruins" -> Blocks.LIME_STAINED_GLASS;
            case "rift" -> Blocks.MAGENTA_STAINED_GLASS;
            default -> Blocks.LIGHT_BLUE_STAINED_GLASS;
        };
    }

    /** Colonne de lumière (fantôme, sans collision) : reposée si elle a disparu, son cœur tourne lentement. */
    private static void beam(ServerLevel l, List<ServerPlayer> team) {
        boolean near = team.stream().anyMatch(p -> p.distanceToSqr(Vec3.atCenterOf(lo)) < 48 * 48);
        if (!near) return;
        float h = hi.getY() - lo.getY() - 1;
        if (BEAM.isEmpty() || BEAM.stream().anyMatch(d -> d == null || d.isRemoved())) {
            for (Display d : BEAM) ShowFx.remove(d);
            BEAM.clear();
            for (int i = 0; i < 2; i++) {
                Display d = ShowFx.block(l, lo.above(), (i == 0 ? glass() : Blocks.WHITE_STAINED_GLASS).defaultBlockState(), 1 << 30);
                if (d == null) continue;
                ShowFx.bright(d);
                ShowFx.animate(d, pose(i, 0, h), 0);
                BEAM.add(d);
            }
        }
        if (BEAM.size() == 2 && l.getServer().getTickCount() % 40 == 0) { spin++; ShowFx.animate(BEAM.get(1), pose(1, spin, h), 40); }
    }

    private static net.minecraft.nbt.CompoundTag pose(int i, int turn, float h) {
        float w = i == 0 ? 2.1f : 1.0f;
        return ShowFx.blockPose(new Vector3f(0.5f, h / 2f + 0.02f, 0.5f), new Quaternionf().rotateY((float) (Math.PI / 4 * turn)), w, h, w);
    }

    /** Plateau fantôme qui monte (ou descend) avec l'équipe. */
    private static void plate(ServerLevel l, boolean up) {
        int[] c = fort.gen.lift;
        int dy = hi.getY() - lo.getY();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            BlockState s = fort.gen.get(c[0] + x, c[2], c[1] + z);
            Display d = s == null ? null : ShowFx.block(l, lo.offset(x, 0, z), s, DOWN_MAX + 20);
            if (d == null) continue;
            ShowFx.bright(d);
            float a = up ? 0.9f : dy + 0.9f, b = up ? dy + 0.9f : 0.9f;
            ShowFx.animate(d, ShowFx.blockPose(new Vector3f(0.5f, a, 0.5f), new Quaternionf(), 0.98f, 0.18f, 0.98f), 0);
            ShowFx.later(up ? 5 : 2, () -> ShowFx.animate(d, ShowFx.blockPose(new Vector3f(0.5f, b, 0.5f), new Quaternionf(), 0.98f, 0.18f, 0.98f), up ? RISE - 5 : 42));
            PLATE.add(d);
        }
    }

    private static void ambience(ServerLevel l, List<ServerPlayer> team, long now) {
        if (now % 6 == 0) l.sendParticles(ParticleTypes.END_ROD, lo.getX() + 0.5, lo.getY() + 1.2, lo.getZ() + 0.5, 1, 0.8, 0.1, 0.8, 0.02);
        if (now % 60 == 0 && !team.isEmpty()) l.playSound(null, lo, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.8f, 1.3f);
        if (now % 6 == 0 && ConquestRun.summitCleared()) l.sendParticles(ParticleTypes.END_ROD, hi.getX() + 0.5, hi.getY() + 1.1, hi.getZ() + 0.5, 1, 0.8, 0.05, 0.8, 0.01);
    }

    /** Double hélice qui accompagne le plateau ({@code k} : 0 en bas, 1 en haut). */
    private static void spiral(ServerLevel l, double k) {
        double y = lo.getY() + 1 + Math.max(0, Math.min(1, k)) * (hi.getY() - lo.getY());
        for (int i = 0; i < 2; i++) {
            double a = t * 0.45 + Math.PI * i;
            l.sendParticles(ParticleTypes.END_ROD, lo.getX() + 0.5 + 1.35 * Math.cos(a), y, lo.getZ() + 0.5 + 1.35 * Math.sin(a), 1, 0, 0, 0, 0);
        }
    }
}
