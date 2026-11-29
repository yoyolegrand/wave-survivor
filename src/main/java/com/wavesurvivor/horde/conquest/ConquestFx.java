package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.fx.ShowFx;
import com.wavesurvivor.network.ScreenFxPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 2.2 — Mises en scène de la Conquête avec des blocs fantômes (aucune collision, terrain intact) :
 * grille qui saute (barreaux tordus qui tombent à plat, éclats de pierre, secousse), verrou de l'escalier dont les barreaux
 * remontent un à un, onde de choc du Seigneur de guerre, renforts qui sortent du sol.
 */
public final class ConquestFx {

    private ConquestFx() {}

    private static final Random RNG = new Random();

    private static float rnd(float a) { return (RNG.nextFloat() * 2 - 1) * a; }

    /** Action différée (planificateur des animations, indépendant des hordes). */
    static void later(int delay, Runnable r) { ShowFx.later(delay, r); }

    private static Vector3f o(double x, double y, double z) { return new Vector3f((float) x, (float) y, (float) z); }

    /** Barreaux reliés dans le plan de la grille (une rangée en X ou en Z). */
    private static BlockState bars(boolean alongZ) {
        BlockState s = Blocks.IRON_BARS.defaultBlockState();
        return alongZ ? s.setValue(CrossCollisionBlock.NORTH, true).setValue(CrossCollisionBlock.SOUTH, true)
                : s.setValue(CrossCollisionBlock.EAST, true).setValue(CrossCollisionBlock.WEST, true);
    }

    private static boolean alongZ(List<BlockPos> l) {
        for (BlockPos b : l) if (b.getX() != l.get(0).getX()) return false;
        return true;
    }

    // ─── Grille de couloir ───

    /** La grille saute : chaque barreau se tord puis bascule et tombe à plat, des éclats de pierre volent, l'écran tremble. */
    public static void gate(ServerLevel l, List<BlockPos> barsAt) {
        if (barsAt.isEmpty()) return;
        boolean az = alongZ(barsAt);   // grille dans le plan Y-Z : elle tombe le long de X
        BlockState st = bars(az);
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (BlockPos b : barsAt) { minY = Math.min(minY, b.getY()); maxY = Math.max(maxY, b.getY()); }
        final int floorY = minY;
        float nx = az ? 1 : 0, nz = az ? 0 : 1;          // normale de la grille
        float ax = az ? 0 : 1, azz = az ? 1 : 0;         // axe de bascule (horizontal, dans le plan)
        int side = RNG.nextBoolean() ? 1 : -1;
        float sgn = az ? -side : side;                    // sens de rotation pour que le haut parte du côté « side »
        int n = 0;
        for (BlockPos b : barsAt) {
            if (n++ >= 32) break;
            int dy = b.getY() - floorY;
            ShowFx.later(1 + RNG.nextInt(3), () -> {
                Display d = ShowFx.block(l, b, st, 64);
                if (d == null) return;
                // 1. les barreaux se tordent sous le choc
                Quaternionf tw = new Quaternionf().rotateY(rnd(0.5f)).rotateAxis(sgn * (0.2f + RNG.nextFloat() * 0.2f), ax, 0, azz);
                ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(o(0.5 + side * nx * 0.2, 0.5, 0.5 + side * nz * 0.2), tw, 1, 1, 1), 4));
                // 2. ils basculent et tombent à plat sur le sol
                float out = 0.6f + RNG.nextFloat() * 0.8f + dy * 0.4f;
                Quaternionf fall = new Quaternionf().rotateY(rnd(0.4f)).rotateAxis(sgn * (1.5708f + rnd(0.15f)), ax, 0, azz);
                Vector3f end = o(0.5 + side * nx * out + rnd(0.3f) * azz, floorY - b.getY() + 0.07, 0.5 + side * nz * out + rnd(0.3f) * ax);
                ShowFx.later(5, () -> ShowFx.animate(d, ShowFx.blockPose(end, fall, 1, 1, 1), 7));
                // 3. puis s'effacent
                ShowFx.later(50, () -> ShowFx.animate(d, ShowFx.blockPose(end, fall, 0.02f, 0.02f, 0.02f), 10));
            });
        }
        BlockPos mid = barsAt.get(barsAt.size() / 2);
        BlockPos top = new BlockPos(mid.getX(), maxY + 1, mid.getZ());
        BlockState wall = l.getBlockState(top);
        if (wall.isAir() || !wall.isSolidRender(l, top)) wall = Blocks.COBBLESTONE.defaultBlockState();
        final BlockState chip = wall;
        // Éclats de pierre arrachés au linteau
        for (int i = 0; i < 7; i++) {
            BlockPos from = new BlockPos(mid.getX(), maxY, mid.getZ());
            Display d = ShowFx.block(l, from, chip, 56);
            if (d == null) continue;
            float sc = 0.18f + RNG.nextFloat() * 0.14f;
            ShowFx.animate(d, ShowFx.blockPose(o(0.5 + rnd(0.4f), 0.7, 0.5 + rnd(0.4f)), new Quaternionf(), sc, sc, sc), 0);
            int s2 = RNG.nextBoolean() ? 1 : -1;
            float dist = 1f + RNG.nextFloat() * 2f;
            Quaternionf rot = new Quaternionf().rotateXYZ(rnd(3f), rnd(3f), rnd(3f));
            Vector3f end = o(0.5 + s2 * nx * dist + rnd(1.2f) * azz, floorY - maxY + sc / 2, 0.5 + s2 * nz * dist + rnd(1.2f) * ax);
            ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(end, rot, sc, sc, sc), 8));
            ShowFx.later(42, () -> ShowFx.animate(d, ShowFx.blockPose(end, rot, 0.01f, 0.01f, 0.01f), 10));
        }
        ShowFx.later(12, () -> l.playSound(null, mid, SoundEvents.CHAIN_FALL, SoundSource.BLOCKS, 1.2f, 0.7f));
        ScreenFxPacket.shakeNear(l, mid, 14, 0.9f, 12);
    }

    // ─── Verrou de l'escalier ───

    /** Objectif rempli : les barreaux du verrou remontent dans le plafond, colonne après colonne. */
    public static void lockLift(ServerLevel l, List<BlockPos> lock) {
        if (lock.isEmpty()) return;
        Map<Long, List<BlockPos>> cols = new LinkedHashMap<>();
        List<BlockPos> sorted = new ArrayList<>(lock);
        sorted.sort((a, b) -> a.getX() != b.getX() ? Integer.compare(a.getX(), b.getX()) : a.getZ() != b.getZ() ? Integer.compare(a.getZ(), b.getZ()) : Integer.compare(a.getY(), b.getY()));
        for (BlockPos b : sorted) cols.computeIfAbsent(((long) b.getX() << 32) ^ (b.getZ() & 0xffffffffL), k -> new ArrayList<>()).add(b);
        BlockState st = bars(alongZ(lock));
        int i = 0;
        for (List<BlockPos> col : cols.values()) {
            if (i >= 16) break;
            final int ci = i++;
            int h = col.size();
            ShowFx.later(2 + ci * 4, () -> {
                BlockPos low = col.get(0);
                l.playSound(null, low, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.9f, 0.55f + ci * 0.04f);
                l.playSound(null, low, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.7f, 0.8f);
                l.sendParticles(ParticleTypes.CLOUD, low.getX() + 0.5, low.getY() + 0.1, low.getZ() + 0.5, 4, 0.2, 0.05, 0.2, 0.01);
                for (BlockPos b : col) {
                    Display d = ShowFx.block(l, b, st, 22);
                    if (d == null) continue;
                    Vector3f up = o(0.5, 0.5 + h + 0.3, 0.5);
                    ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(up, new Quaternionf(), 1, 1, 1), 12));
                    ShowFx.later(14, () -> ShowFx.animate(d, ShowFx.blockPose(up, new Quaternionf(), 1, 0.02f, 1), 4));
                }
            });
        }
    }

    // ─── Seigneur de guerre ───

    /** Onde de choc : les dalles du sol se soulèvent en anneaux qui s'élargissent autour de {@code c}. */
    public static void shockwave(ServerLevel l, Vec3 c) {
        int fy = (int) Math.floor(c.y + 0.01) - 1;
        DustParticleOptions red = new DustParticleOptions(new Vector3f(0.9f, 0.1f, 0.1f), 1.6f);
        for (int s = 0; s < 8; s++) {
            final int step = s;
            ShowFx.later(1 + s * 2, () -> {
                double r = 1.5 + step * 1.6;
                int n = Math.min(32, 8 + step * 3);
                for (int k = 0; k < n; k++) {
                    double a = Math.PI * 2 * k / n + step * 0.3;
                    double x = c.x + r * Math.cos(a), z = c.z + r * Math.sin(a);
                    BlockPos bp = BlockPos.containing(x, fy, z);
                    if (l.getBlockState(bp).isAir()) bp = bp.below();
                    BlockState st = l.getBlockState(bp);
                    if (st.isAir() || !st.isSolidRender(l, bp) || !l.getBlockState(bp.above()).isAir()) continue;
                    Display d = ShowFx.block(l, bp, st, 10);
                    if (d == null) continue;
                    ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.5, 0.5), new Quaternionf(), 0.99f, 0.99f, 0.99f), 0);
                    Quaternionf tilt = new Quaternionf().rotateAxis(0.3f, (float) -Math.sin(a), 0, (float) Math.cos(a));
                    ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.95, 0.5), tilt, 0.99f, 0.99f, 0.99f), 2));
                    ShowFx.later(4, () -> ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.5, 0.5), new Quaternionf(), 0.99f, 0.99f, 0.99f), 4));
                    l.sendParticles(red, x, bp.getY() + 1.3, z, 1, 0.1, 0.1, 0.1, 0);
                }
            });
        }
        l.playSound(null, BlockPos.containing(c), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.2f, 0.6f);
        l.playSound(null, BlockPos.containing(c), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0f, 0.7f);
    }

    // ─── Prisonnier ───

    /** Les fers du captif sautent : 4 bouts de chaîne volent et retombent au sol. */
    public static void chainsBreak(ServerLevel l, Vec3 at) {
        BlockPos base = BlockPos.containing(at);
        BlockState chain = Blocks.CHAIN.defaultBlockState();
        double ox = at.x - base.getX(), oz = at.z - base.getZ(), floorY = Math.floor(at.y) - base.getY();
        for (int i = 0; i < 4; i++) {
            double a = Math.PI / 2 * i + 0.4;
            Display d = ShowFx.block(l, base, chain, 44);
            if (d == null) continue;
            Quaternionf r0 = new Quaternionf().rotateY((float) a).rotateZ(1.5708f);
            ShowFx.animate(d, ShowFx.blockPose(o(ox + Math.cos(a) * 0.35, floorY + 1.0, oz + Math.sin(a) * 0.35), r0, 0.6f, 0.6f, 0.6f), 0);
            double dist = 1.2 + RNG.nextFloat() * 1.3;
            Quaternionf r1 = new Quaternionf().rotateXYZ(rnd(3f), rnd(3f), 1.5708f);
            Vector3f end = o(ox + Math.cos(a) * dist, floorY + 0.06, oz + Math.sin(a) * dist);
            ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(end, r1, 0.6f, 0.6f, 0.6f), 8));
            ShowFx.later(34, () -> ShowFx.animate(d, ShowFx.blockPose(end, r1, 0.02f, 0.02f, 0.02f), 9));
        }
        l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, chain), at.x, at.y + 1, at.z, 24, 0.3, 0.3, 0.3, 0.15);
        l.playSound(null, base, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 1.2f, 0.7f);
        l.playSound(null, base, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4f, 1.6f);
    }

    // ─── Pièges ───

    /** Dalle fissurée qui tremble avant de céder ({@code ticks}), puis tombe dans le vide en tournoyant. */
    public static void tileShake(ServerLevel l, BlockPos at, BlockState st, int ticks) {
        Display d = ShowFx.block(l, at, st, ticks + 14);
        if (d == null) return;
        ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.5, 0.5), new Quaternionf(), 1.01f, 1.01f, 1.01f), 0);
        for (int k = 1; k < ticks; k += 2) {
            final int kk = k;
            ShowFx.later(k, () -> {
                float s = 0.03f + 0.04f * kk / ticks;   // de plus en plus fort
                ShowFx.animate(d, ShowFx.blockPose(o(0.5 + rnd(s), 0.5 + rnd(s * 0.5f), 0.5 + rnd(s)), new Quaternionf().rotateXYZ(rnd(s), 0, rnd(s)), 1.01f, 1.01f, 1.01f), 1);
                if (kk % 4 == 1) l.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, st), at.getX() + 0.5, at.getY() - 0.05, at.getZ() + 0.5, 3, 0.3, 0, 0.3, 0);
            });
        }
        Quaternionf tumble = new Quaternionf().rotateXYZ(rnd(1.5f), rnd(1.5f), rnd(1.5f));
        ShowFx.later(ticks, () -> ShowFx.animate(d, ShowFx.blockPose(o(0.5, -3.5, 0.5), tumble, 0.8f, 0.8f, 0.8f), 12));
    }

    /** Lanceur sur le point de tirer : il rougeoit (lueur rouge qui pulse) pendant {@code ticks}. */
    public static void dispenserWarn(ServerLevel l, BlockPos at, Direction face, int ticks) {
        Display d = ShowFx.block(l, at, Blocks.RED_STAINED_GLASS.defaultBlockState(), ticks + 1);
        if (d == null) return;
        ShowFx.bright(d);
        ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.5, 0.5), new Quaternionf(), 1.04f, 1.04f, 1.04f), 0);
        ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.5, 0.5), new Quaternionf(), 1.12f, 1.12f, 1.12f), ticks / 2));
        ShowFx.later(1 + ticks / 2, () -> ShowFx.animate(d, ShowFx.blockPose(o(0.5, 0.5, 0.5), new Quaternionf(), 1.05f, 1.05f, 1.05f), ticks / 2));
        DustParticleOptions red = new DustParticleOptions(new Vector3f(1f, 0.15f, 0.1f), 1.2f);
        double fx = at.getX() + 0.5 + face.getStepX() * 0.6, fz = at.getZ() + 0.5 + face.getStepZ() * 0.6;
        l.sendParticles(red, fx, at.getY() + 0.5, fz, 8, 0.15, 0.15, 0.15, 0);
        l.playSound(null, at, SoundEvents.DISPENSER_FAIL, SoundSource.BLOCKS, 0.6f, 1.6f);
    }

    // ─── Charge de brèche ───

    /**
     * Pose la Charge de brèche (petit modèle en blocs fantômes) contre le mur, au point {@code p}, tournée vers {@code (nx, nz)} :
     * tonnelet sanglé de fer, sceau rouge, mèche qui grésille ; elle clignote avant d'exploser au bout de {@code fuse} ticks.
     */
    public static void breachCharge(ServerLevel l, Vec3 p, int nx, int nz, int fuse) {
        BlockPos a = BlockPos.containing(p);
        Vector3f o0 = o(p.x - a.getX(), p.y - a.getY(), p.z - a.getZ());
        Quaternionf yaw = new Quaternionf().rotateY((float) Math.atan2(nx, nz));
        // {bloc, sx, sy, sz, lx, ly, lz, couché (le dessus vers l'extérieur)}
        Object[][] parts = {
                {Blocks.BARREL.defaultBlockState(), 0.46f, 0.34f, 0.46f, 0f, 0f, 0.17f, true},
                {Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 0.5f, 0.05f, 0.37f, 0f, 0.13f, 0.18f, false},
                {Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 0.5f, 0.05f, 0.37f, 0f, -0.13f, 0.18f, false},
                {Blocks.REDSTONE_BLOCK.defaultBlockState(), 0.13f, 0.13f, 0.06f, 0f, 0f, 0.37f, false},
                {Blocks.IRON_BLOCK.defaultBlockState(), 0.07f, 0.07f, 0.05f, 0.21f, 0.21f, 0.02f, false},
                {Blocks.IRON_BLOCK.defaultBlockState(), 0.07f, 0.07f, 0.05f, -0.21f, 0.21f, 0.02f, false},
                {Blocks.IRON_BLOCK.defaultBlockState(), 0.07f, 0.07f, 0.05f, 0.21f, -0.21f, 0.02f, false},
                {Blocks.IRON_BLOCK.defaultBlockState(), 0.07f, 0.07f, 0.05f, -0.21f, -0.21f, 0.02f, false},
                {Blocks.CHAIN.defaultBlockState(), 0.35f, 0.22f, 0.35f, 0.1f, 0.28f, 0.28f, false}};
        java.util.List<Object[]> live = new ArrayList<>();
        for (Object[] pt : parts) {
            Display d = ShowFx.block(l, a, (BlockState) pt[0], fuse + 2);
            if (d == null) continue;
            Quaternionf rot = new Quaternionf(yaw);
            if ((boolean) pt[7]) rot.rotateX(-1.5708f);
            Vector3f c = new Vector3f((float) pt[4], (float) pt[5], (float) pt[6]);
            yaw.transform(c);
            c.add(o0);
            ShowFx.animate(d, ShowFx.blockPose(c, rot, (float) pt[1], (float) pt[2], (float) pt[3]), 0);
            live.add(new Object[]{d, c, rot, pt[1], pt[2], pt[3]});
        }
        Vector3f tip = new Vector3f(0.13f, 0.42f, 0.3f);
        yaw.transform(tip);
        double tx = p.x + tip.x, ty = p.y + tip.y, tz = p.z + tip.z;
        l.playSound(null, a, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1f, 0.8f);
        for (int k = 1; k < fuse; k++) {
            final int kk = k;
            ShowFx.later(k, () -> {
                l.sendParticles(ParticleTypes.SMALL_FLAME, tx, ty, tz, 1, 0.02, 0.02, 0.02, 0.01);
                if (kk % 2 == 0) l.sendParticles(ParticleTypes.SMOKE, tx, ty + 0.05, tz, 1, 0.02, 0.02, 0.02, 0.01);
                if (kk % 8 == 0) l.playSound(null, a, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.25f, 1.8f);
                if (kk >= fuse - 14 && kk % 3 == 0) {   // clignote : le tonnelet gonfle et dégonfle
                    float s = (kk / 3) % 2 == 0 ? 1.12f : 1f;
                    for (Object[] lv : live)
                        ShowFx.animate((Display) lv[0], ShowFx.blockPose((Vector3f) lv[1], (Quaternionf) lv[2], (float) lv[3] * s, (float) lv[4] * s, (float) lv[5] * s), 1);
                    l.playSound(null, a, SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.BLOCKS, 0.6f, 1.6f);
                }
            });
        }
    }

    /** Le mur fissuré vole en éclats : chaque bloc part en tournoyant vers le poseur et retombe, puis s'efface. */
    public static void wallDebris(ServerLevel l, List<BlockPos> blocks, BlockState st, int nx, int nz) {
        if (blocks.isEmpty()) return;
        int floorY = Integer.MAX_VALUE;
        for (BlockPos b : blocks) floorY = Math.min(floorY, b.getY());
        for (BlockPos b : blocks) {
            Display d = ShowFx.block(l, b, st, 58);
            if (d == null) continue;
            float dist = 1.2f + RNG.nextFloat() * 2.5f + (b.getY() - floorY) * 0.3f;
            float sc = 0.55f + RNG.nextFloat() * 0.3f;
            Quaternionf rot = new Quaternionf().rotateXYZ(rnd(3f), rnd(3f), rnd(3f));
            Vector3f end = o(0.5 + nx * dist + rnd(1f) * Math.abs(nz), floorY - b.getY() + sc / 2, 0.5 + nz * dist + rnd(1f) * Math.abs(nx));
            ShowFx.later(1, () -> ShowFx.animate(d, ShowFx.blockPose(end, rot, sc, sc, sc), 9));
            ShowFx.later(46, () -> ShowFx.animate(d, ShowFx.blockPose(end, rot, 0.02f, 0.02f, 0.02f), 10));
        }
        BlockPos mid = blocks.get(blocks.size() / 2);
        ShowFx.later(10, () -> l.playSound(null, mid, SoundEvents.STONE_FALL, SoundSource.BLOCKS, 1.4f, 0.6f));
        ScreenFxPacket.shakeNear(l, mid, 18, 1.2f, 16);
    }

    // ─── Morts et réapparitions ───

    /** Plume du Phénix : colonne de flammes en spirale et ailes de feu qui battent dans le dos du joueur. */
    public static void phoenix(ServerLevel l, LivingEntity p) {
        double x = p.getX(), y = p.getY(), z = p.getZ();
        float yaw = (float) Math.toRadians(p.getYRot());
        double rx = Math.cos(yaw), rz = Math.sin(yaw), bx = Math.sin(yaw) * 0.35, bz = -Math.cos(yaw) * 0.35;   // droite et dos du joueur
        DustParticleOptions ember = new DustParticleOptions(new Vector3f(1f, 0.45f, 0.05f), 1.3f);
        l.playSound(null, p.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1f, 0.7f);
        l.playSound(null, p.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1f, 0.8f);
        for (int k = 0; k < 28; k++) {
            final int kk = k;
            ShowFx.later(k + 1, () -> {
                for (int j = 0; j < 3; j++) {   // colonne
                    double a = kk * 0.55 + j * 2.1, h = (kk % 14) * 0.27;
                    l.sendParticles(ParticleTypes.FLAME, x + Math.cos(a) * 0.7, y + h, z + Math.sin(a) * 0.7, 1, 0, 0.02, 0, 0.01);
                }
                if (kk >= 8 && kk % 4 == 0) {   // ailes : un battement tous les 4 ticks
                    double flap = Math.sin(kk * 0.8) * 0.4;
                    for (int s = -1; s <= 1; s += 2)
                        for (int i = 0; i <= 14; i++) {
                            double t = i / 14.0, spread = 0.35 + 1.7 * t;
                            double up = 1.3 + Math.sin(t * Math.PI) * (0.9 + flap) - t * 0.3;
                            l.sendParticles(i % 3 == 0 ? ParticleTypes.FLAME : ember, x + rx * s * spread + bx, y + up, z + rz * s * spread + bz, 1, 0, 0, 0, 0);
                        }
                }
            });
        }
    }

    /** Un renfort sort du sol : il remonte en {@code ticks}, immobile et invulnérable le temps de sortir. */
    public static void rise(ServerLevel l, LivingEntity e, int ticks) {
        Vec3 to = e.position();
        double depth = Math.max(1.8, e.getBbHeight() + 0.2);
        boolean hadAi = e instanceof Mob m && !m.isNoAi();
        if (e instanceof Mob m) m.setNoAi(true);
        e.setInvulnerable(true);
        e.setNoGravity(true);
        e.setPos(to.x, to.y - depth, to.z);
        BlockState floor = l.getBlockState(BlockPos.containing(to.x, to.y - 0.5, to.z));
        l.playSound(null, BlockPos.containing(to), SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 1.2f, 0.6f);
        for (int k = 1; k <= ticks; k++) {
            final int kk = k;
            ShowFx.later(k, () -> {
                if (e.isRemoved()) return;
                double f = kk / (double) ticks;
                f = 1 - (1 - f) * (1 - f);
                e.setPos(to.x, to.y - depth * (1 - f), to.z);
                if (kk % 3 == 0 && !floor.isAir())
                    l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), to.x, to.y + 0.1, to.z, 8, 0.4, 0.05, 0.4, 0.1);
                if (kk == ticks) {
                    e.setPos(to.x, to.y, to.z);
                    e.setNoGravity(false);
                    e.setInvulnerable(false);
                    if (hadAi && e instanceof Mob m) m.setNoAi(false);
                }
            });
        }
    }
}
