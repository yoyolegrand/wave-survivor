package com.wavesurvivor.horde.conquest.gen;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.2 — VARIANT DE SALLE de la Conquête : l'intérieur d'une salle construit à la main (commande /ws conquest room edit … puis save),
 * de sa dalle de sol (y = 0) jusque sous le plafond (y = {@link FortressGen#INNER}). Il remplace le décor généré quand le générateur le tire ;
 * les murs, couloirs, portes, escalier et blocs de mécanique restent ceux du générateur.
 * Repère local : x de 0 à sx − 1 (ouest → est), z de 0 à sz − 1 (nord → sud), comme la salle posée en orientation 0.
 */
public final class RoomVariant {

    public static final int H = FortressGen.INNER + 1;

    public final FortressGen.Kind kind;
    public final String name;
    public final int sx, sz;
    /** États (null = air), index (x · H + y) · sz + z. */
    private final BlockState[] states;
    /**
     * Blocs des MURS (anneau autour de la salle, x = −1 ou sx, z = −1 ou sz) et du PLAFOND (y = H) que le joueur a modifiés :
     * {x, y, z} et leur état (air compris). Les autres blocs des murs et du plafond restent ceux du thème de la forteresse.
     */
    public final List<int[]> borderPos = new ArrayList<>();
    public final List<BlockState> borderState = new ArrayList<>();

    public RoomVariant(FortressGen.Kind kind, String name, int sx, int sz) {
        this.kind = kind;
        this.name = name;
        this.sx = sx;
        this.sz = sz;
        this.states = new BlockState[sx * H * sz];
    }

    private int idx(int x, int y, int z) { return (x * H + y) * sz + z; }

    public BlockState get(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= sx || y >= H || z >= sz) return null;
        return states[idx(x, y, z)];
    }

    public void set(int x, int y, int z, BlockState s) {
        if (x < 0 || y < 0 || z < 0 || x >= sx || y >= H || z >= sz) return;
        states[idx(x, y, z)] = s == null || s.isAir() ? null : s;
    }

    /** Fichier .nbt : taille, palette d'états, indices (0 = air). */
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("version", 1);
        t.putString("kind", kind.name());
        t.putInt("sx", sx);
        t.putInt("sz", sz);
        t.putInt("h", H);
        ListTag pal = new ListTag();
        Map<BlockState, Integer> idx = new HashMap<>();
        int[] data = new int[states.length];
        for (int i = 0; i < states.length; i++) {
            BlockState s = states[i];
            if (s == null) continue;
            Integer k = idx.get(s);
            if (k == null) {
                k = pal.size() + 1;
                idx.put(s, k);
                pal.add(NbtUtils.writeBlockState(s));
            }
            data[i] = k;
        }
        t.put("palette", pal);
        t.putIntArray("blocks", data);
        ListTag border = new ListTag();
        for (int i = 0; i < borderPos.size(); i++) {
            CompoundTag b = new CompoundTag();
            b.putIntArray("p", borderPos.get(i));
            b.put("s", NbtUtils.writeBlockState(borderState.get(i)));
            border.add(b);
        }
        if (!border.isEmpty()) t.put("border", border);
        return t;
    }

    /** Relit un fichier ; null s'il est illisible ou d'une autre hauteur. Blocs de mods absents → air. */
    public static RoomVariant load(CompoundTag t, String name) {
        try {
            FortressGen.Kind kind = FortressGen.Kind.valueOf(t.getString("kind"));
            int sx = t.getInt("sx"), sz = t.getInt("sz");
            if (sx <= 0 || sz <= 0 || sx > 64 || sz > 64 || t.getInt("h") != H) return null;
            RoomVariant v = new RoomVariant(kind, name, sx, sz);
            ListTag pal = t.getList("palette", Tag.TAG_COMPOUND);
            List<BlockState> states = new ArrayList<>();
            states.add(null);
            for (int i = 0; i < pal.size(); i++) {
                BlockState s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), pal.getCompound(i));
                states.add(s.is(Blocks.AIR) ? null : s);
            }
            int[] data = t.getIntArray("blocks");
            if (data.length != v.states.length) return null;
            for (int i = 0; i < data.length; i++) v.states[i] = data[i] > 0 && data[i] < states.size() ? states.get(data[i]) : null;
            ListTag border = t.getList("border", Tag.TAG_COMPOUND);
            for (int i = 0; i < border.size(); i++) {
                CompoundTag b = border.getCompound(i);
                int[] pos = b.getIntArray("p");
                if (pos.length != 3) continue;
                v.borderPos.add(pos);
                v.borderState.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), b.getCompound("s")));
            }
            return v;
        } catch (Exception e) {
            return null;
        }
    }
}
