package com.wavesurvivor.horde.economy;

import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;
import net.minecraft.nbt.CompoundTag;

import java.util.List;

/**
 * 2.3 — TRÉSOR GÉNÉRIQUE : montants des cinq ressources du royaume ({@link Res} : Monnaie, Pierre, Bois, Fer, Essence),
 * avec un plafond facultatif par ressource. Aucune règle de jeu ici (bonus, synchronisation, messages) : c'est le rôle
 * de son propriétaire. Une instance pour le Kingdom (derrière {@code KingdomTreasury}), une par Foyer plus tard.
 */
public final class Treasury {

    private final int[] amt = new int[Res.values().length];
    /** Plafond par ressource (≤ 0 = aucun). */
    private final int[] cap = new int[Res.values().length];

    public int get(Res r) { return amt[r.ordinal()]; }

    public boolean has(Res r, int n) { return amt[r.ordinal()] >= n; }

    /** Ajoute (n ≤ 0 ignoré), dans la limite du plafond ; renvoie ce qui a vraiment été ajouté. */
    public int add(Res r, int n) {
        if (n <= 0) return 0;
        int i = r.ordinal(), before = amt[i];
        long v = (long) before + n;
        if (cap[i] > 0) v = Math.min(v, Math.max(before, cap[i]));
        amt[i] = (int) Math.min(Integer.MAX_VALUE, v);
        return amt[i] - before;
    }

    /** Retire sans vérifier (jamais sous zéro). */
    public void spend(Res r, int n) {
        int i = r.ordinal();
        amt[i] = Math.max(0, amt[i] - Math.max(0, n));
    }

    /** Vrai si toutes les lignes sont couvertes. */
    public boolean canAfford(List<? extends Line> cost) {
        for (Line c : cost) if (!has(c.res(), c.count())) return false;
        return true;
    }

    /** Retire toutes les lignes (à appeler après {@link #canAfford}). */
    public void spendAll(List<? extends Line> cost) {
        for (Line c : cost) spend(c.res(), c.count());
    }

    public void setCap(Res r, int max) { cap[r.ordinal()] = Math.max(0, max); }

    public int cap(Res r) { return cap[r.ordinal()]; }

    public void clear() { java.util.Arrays.fill(amt, 0); }

    /** Copie des montants (ordre de {@link Res}). */
    public int[] toArray() { return amt.clone(); }

    /** Remet exactement ces montants (valeurs négatives ramenées à zéro). */
    public void set(int[] v) {
        if (v == null) return;
        for (int i = 0; i < Math.min(v.length, amt.length); i++) amt[i] = Math.max(0, v[i]);
    }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        for (Res r : Res.values()) t.putInt(r.key, amt[r.ordinal()]);
        return t;
    }

    public void fromNbt(CompoundTag t) {
        clear();
        if (t == null) return;
        for (Res r : Res.values()) amt[r.ordinal()] = Math.max(0, t.getInt(r.key));
    }

    /** Une ligne de coût (ressource + quantité) : implémentée par {@code KingdomCosts.Cost}. */
    public interface Line {
        Res res();
        int count();
    }
}
