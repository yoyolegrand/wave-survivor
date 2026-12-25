package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;

import java.util.Random;

/**
 * 2.2 — Façonnage des îles volantes (forteresse, jardin, campements) : contour irrégulier, épaisseur qui varie en douceur (bruit lissé),
 * strates de roche (andésite, tuf), coque moussue, cœur d'ardoise des abîmes, stalactites terminées par un spéléothème, racines
 * pendantes au bord. Ne fait que poser des blocs par {@link Out} : utilisable par le générateur et par la pose directe des camps.
 */
public final class IslandShaper {

    private IslandShaper() {}

    public interface Out {
        void set(int x, int y, int z, BlockState s);

        boolean empty(int x, int y, int z);
    }

    // ─── Bruit lissé (valeurs aléatoires sur une grille, interpolées) ───

    static double hash(long x, long z, long seed) {
        long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return (h >>> 11) / (double) (1L << 53);
    }

    /** Bruit lissé de 0 à 1. */
    public static double noise(double x, double z, long seed) {
        long x0 = (long) Math.floor(x), z0 = (long) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = hash(x0, z0, seed), b = hash(x0 + 1, z0, seed), c = hash(x0, z0 + 1, seed), d = hash(x0 + 1, z0 + 1, seed);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    /** Contour irrégulier : multiplicateur du rayon selon l'angle (≈ 0,85 à 1,15). */
    public static double rim(double angle, long seed) {
        double p1 = hash(1, 2, seed) * 6.28, p2 = hash(3, 4, seed) * 6.28, p3 = hash(5, 6, seed) * 6.28;
        return 1 + 0.09 * Math.sin(3 * angle + p1) + 0.05 * Math.sin(5 * angle + p2) + 0.03 * Math.sin(9 * angle + p3);
    }

    /**
     * Une colonne d'île : dessus en {@code topY − 1}, puis sous-sol, roche et cœur. {@code t} = 1 au centre, 0 au bord ;
     * {@code maxDepth} = épaisseur au centre. Ne remplace que des cases vides (pas d'écrasement d'une forteresse ou d'un décor).
     */
    public static void column(Out o, int x, int z, int topY, double t, double maxDepth, long seed, Random rng,
                              BlockState top, BlockState sub, BlockState rock, BlockState deep) {
        t = Math.max(0, Math.min(1, t));
        double n = noise(x * 0.21, z * 0.21, seed) * 2 - 1, n2 = noise(x * 0.07, z * 0.07, seed + 17);
        int depth = (int) Math.round(1.5 + Math.pow(t, 0.55) * maxDepth * (0.7 + 0.6 * n2) + n * 2.2);
        // 2.3.1 : quelques grandes pointes effilées sous l'île (rien au bord)
        if (t > 0.15) depth += (int) Math.round(IslandDecor.spike(x, z, seed, Math.max(9, maxDepth * 0.9), maxDepth * 0.95) * Math.min(1, (t - 0.15) * 3));
        depth = Math.max(1, depth);
        BlockState andesite = Blocks.ANDESITE.defaultBlockState(), tuff = Blocks.TUFF.defaultBlockState(), moss = Blocks.MOSS_BLOCK.defaultBlockState();
        boolean dirtTop = sub.is(Blocks.DIRT) && !top.is(Blocks.SNOW_BLOCK);
        for (int k = 1; k <= depth; k++) {
            int y = topY - k;
            BlockState s;
            if (k == 1) s = top;
            else if (k <= 3) s = sub;
            else if (k > depth * 0.55 && t > 0.45) s = deep;
            else {
                int band = Math.floorMod(y + (int) Math.round(n * 3), 7);
                s = band == 0 && rock.is(Blocks.STONE) ? andesite : band == 3 && rock.is(Blocks.STONE) ? tuff : rock;   // strates seulement dans la pierre
            }
            if (k == depth && k > 2 && t < 0.6 && dirtTop && rng.nextInt(3) == 0) s = moss;   // dessous moussu près du bord
            if (o.empty(x, y, z)) o.set(x, y, z, s);
        }
        int bottom = topY - depth;
        // Rares petites stalactites, pointe en spéléothème
        if (t > 0.25 && rng.nextDouble() < 0.012) {
            int len = 1 + rng.nextInt(3);
            for (int i = 1; i <= len; i++) if (o.empty(x, bottom - i, z)) o.set(x, bottom - i, z, i == len ? Blocks.COBBLESTONE.defaultBlockState() : rock);
            if (o.empty(x, bottom - len - 1, z))
                o.set(x, bottom - len - 1, z, Blocks.POINTED_DRIPSTONE.defaultBlockState()
                        .setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, DripstoneThickness.TIP));
        } else if (t < 0.3 && depth <= 5 && dirtTop && rng.nextDouble() < 0.22 && o.empty(x, bottom - 1, z)) {   // racines pendantes au bord
            o.set(x, bottom, z, Blocks.ROOTED_DIRT.defaultBlockState());
            o.set(x, bottom - 1, z, Blocks.HANGING_ROOTS.defaultBlockState());
        }
    }
}
