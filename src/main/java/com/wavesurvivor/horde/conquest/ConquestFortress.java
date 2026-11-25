package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.conquest.gen.FortressGen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * 2.2 — Une forteresse posée dans la dimension de la Conquête : son plan ({@link FortressGen}), son coin local (0, 0, 0) dans le monde
 * et sa boîte. Les coordonnées locales du plan se convertissent avec {@link #world(int, int, int)}.
 */
public final class ConquestFortress {

    public final int n;
    public final FortressGen gen;
    public final BlockPos origin;
    public boolean built;
    /** Type de forteresse choisi sur la carte (§4). */
    public ConquestMap.Type type = ConquestMap.Type.COMBAT;
    /** Maudite (type ou Autel corrompu) : mutateur imposé pendant la forteresse. */
    public com.wavesurvivor.horde.mutator.Mutator curse;
    /** Graine et objectifs du plan (reprise après redémarrage : la même forteresse est reconstruite). */
    public long seed;
    public java.util.List<FortressGen.Objective> objectives;

    public ConquestFortress(int n, FortressGen gen, BlockPos origin) {
        this.n = n;
        this.gen = gen;
        this.origin = origin;
    }

    public BlockPos world(int x, int y, int z) { return origin.offset(x, y, z); }

    public BlockPos min() { return origin; }

    public BlockPos max() { return origin.offset(gen.sizeX - 1, gen.sizeY - 1, gen.sizeZ - 1); }

    /** Bout extérieur du pont (là où arrive l'équipe), sur les planches. */
    public BlockPos bridgeEnd() { return world(gen.bridgeX, gen.bridgeY, gen.bridgeZ); }

    /** Point d'arrivée de l'équipe : sur le pont, 12 blocs avant son bout (déjà au-delà de la forteresse précédente). */
    public BlockPos arrivalPoint() { return world(gen.bridgeX, gen.bridgeY, gen.bridgeZ - 12); }

    /** Centre du sommet (dalle de runes du Monolithe), au niveau du sol de l'arène. */
    public BlockPos summit() { return world(gen.summitX, gen.summitY, gen.summitZ); }

    public AABB box() {
        BlockPos a = min(), b = max();
        return new AABB(a.getX(), a.getY(), a.getZ(), b.getX() + 1, b.getY() + 1, b.getZ() + 1);
    }

    /** Couloir du pont (côté avant, au-dessus du vide) : à ne pas effacer avec la forteresse précédente. */
    public AABB bridgeCorridor() {
        BlockPos e = bridgeEnd();
        return new AABB(e.getX() - 2, e.getY() - 2, origin.getZ(), e.getX() + 3, e.getY() + 3, e.getZ() + 2);
    }
}
