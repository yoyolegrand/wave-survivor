package com.wavesurvivor.horde.conquest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Arrays;
import java.util.Base64;
import java.util.Random;

/**
 * 2.2 — Étendard personnalisé (docs/conquete/etendards/perso/FICHE_ETENDARD_PERSO.md) : 7 zones (chef, bordure, coins, flancs, halo,
 * pointe, hampe), chacune un motif et une couleur, plus l'option « Éclat ». Index STABLES (réseau, code de partage) : on n'ajoute
 * qu'en fin de liste. Déblocages par étendard aux niveaux 3, 6, 9 et 10 ; {@link #sanitize} retire ce qui est verrouillé.
 */
public record BannerDesign(byte[] motif, byte[] color, boolean shine) {

    public static final int ZONES = 7, CHEF = 0, BORDER = 1, CORNERS = 2, FLANKS = 3, HALO = 4, TAIL = 5, POLE = 6;
    public static final String[] ZONE_IDS = {"chef", "border", "corners", "flanks", "halo", "tail", "pole"};

    /** Motifs de chaque zone (null = aucun) — même ordre que les tableaux de la fiche. */
    public static final String[][] MOTIFS = {
            {null, "band", "double", "crenels", "zigzag", "stars", "crown"},
            {null, "line", "dots", "checker", "braid", "runes"},
            {null, "dots", "triangles", "fleuron", "fangs", "gems", "shields"},
            {null, "stars", "moons", "flames", "bolts", "feathers", "waves", "chains", "spears", "crosses"},
            {null, "ring", "diamond", "sun", "laurels", "wings", "signature", "renown"},
            {"split", "straight", "round", "triple", "fringe", "flame"},
            {"knob", "tassels", "spear", "orb", "crown", "crescent"}};
    /**
     * Niveau requis de chaque motif. 2.2 : 11 à 15 = étoile de Renommée (rang 10 + étoiles) ; 21, 22, 23 = défi de maîtrise 1, 2, 3
     * de cet étendard (voir {@link #motifOk}).
     */
    public static final int[][] MOTIF_LV = {
            {1, 1, 3, 3, 6, 9, 23},
            {1, 3, 3, 6, 9, 9},
            {1, 3, 3, 6, 6, 9, 22},
            {1, 6, 6, 6, 6, 6, 6, 9, 9, 21},
            {1, 6, 6, 9, 9, 9, 10, 12},
            {1, 3, 3, 6, 9, 10},
            {1, 6, 9, 9, 9, 9}};
    /** Motif par défaut de chaque zone (rendu actuel : bande haute, pointe fendue, hampe simple). */
    public static final byte[] DEFAULT_MOTIF = {1, 0, 0, 0, 0, 0, 0};

    /** Couleurs : 0 = couleur de bande, 1-16 teintures (ordre DyeColor), 17-20 métaux, 21 irisée, 22 braise, 23 aurore (★5). */
    public static final int COLORS = 24, IRIS = 21, EMBER = 22, AURORA = 23;
    public static final String[] COLOR_IDS = {"trim", "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray",
            "cyan", "purple", "blue", "brown", "green", "red", "black", "silver", "gold", "bronze", "obsidian", "iris", "ember", "aurora"};
    /** RGB fixes (0 et 21-22 : calculés). */
    public static final int[] RGB = {0, 0xF9FFFE, 0xF9801D, 0xC74EBD, 0x3AB3DA, 0xFED83D, 0x80C71F, 0xF38BAA, 0x474F52, 0x9D9D97,
            0x169C9C, 0x8932B8, 0x3C44AA, 0x835432, 0x5E7C16, 0xB02E26, 0x1D1D21, 0xC3CBD9, 0xE9C25A, 0xB87333, 0x3A2858, 0, 0, 0};

    public static int colorLevel(int c) { return c == 0 ? 1 : c <= 16 ? 3 : c <= 20 ? 9 : c <= 22 ? 10 : 15; }

    /** 2.2 — Motif {@code i} de la zone {@code z} débloqué au rang {@code rank} (niveau, puis 10 + étoiles) avec ces défis réussis (bits 0-2) ? */
    public static boolean motifOk(int z, int i, int rank, int challenges) {
        int need = MOTIF_LV[z][i];
        if (need >= 21) return rank >= 3 && ((challenges >> (need - 21)) & 1) == 1;
        return need <= rank;
    }

    public static boolean metal(int c) { return c >= 17 && c <= 20; }

    /** La zone a-t-elle une couleur pour ce motif ? (pointe : seulement la frange) */
    public static boolean colored(int zone, int motif) { return zone != TAIL || motif == 4; }

    /** Couleur RGB d'un index à l'instant {@code t} (secondes) : bande de l'étendard, teinture, métal, irisée ou braise. */
    public static int rgb(int c, int trim, double t) {
        if (c <= 0 || c >= COLORS) return trim & 0xFFFFFF;
        if (c == IRIS) return java.awt.Color.HSBtoRGB((float) ((t / 4.0) % 1.0), 0.55f, 1f) & 0xFFFFFF;
        if (c == EMBER) {
            double f = 0.5 + 0.5 * Math.sin(t * 2 * Math.PI / 1.6);
            int r = (int) (200 + (255 - 200) * f), g = (int) (60 + (200 - 60) * f), b = (int) (20 + (80 - 20) * f);
            return (r << 16) | (g << 8) | b;
        }
        if (c == AURORA) {   // 2.2 : aurore (★5) — vert, turquoise, violet qui ondulent
            double f = (t / 6.0) % 1.0;
            float h = (float) (0.33 + 0.45 * (0.5 - 0.5 * Math.cos(f * 2 * Math.PI)));
            return java.awt.Color.HSBtoRGB(h, 0.65f, 1f) & 0xFFFFFF;
        }
        return RGB[c];
    }

    public static BannerDesign defaults() { return new BannerDesign(DEFAULT_MOTIF.clone(), new byte[ZONES], false); }

    public BannerDesign copy() { return new BannerDesign(motif.clone(), color.clone(), shine); }

    /** Tout ce qui est verrouillé (ou hors bornes) reprend sa valeur par défaut ; avant le niveau 3 : le design par défaut. */
    public BannerDesign sanitize(ConquestBanner b, int level) { return sanitize(b, level, 0); }

    /** 2.2 — Idem avec les défis de maîtrise réussis (bits 0-2) ; {@code level} = rang (niveau, puis 10 + étoiles). */
    public BannerDesign sanitize(ConquestBanner b, int level, int challenges) {
        if (level < 3) return defaults();
        byte[] m = new byte[ZONES], c = new byte[ZONES];
        for (int z = 0; z < ZONES; z++) {
            int mi = z < motif.length ? motif[z] : DEFAULT_MOTIF[z];
            if (mi < 0 || mi >= MOTIFS[z].length || !motifOk(z, mi, level, challenges)) mi = DEFAULT_MOTIF[z];
            int ci = z < color.length ? color[z] : 0;
            if (ci < 0 || ci >= COLORS || colorLevel(ci) > level || !colored(z, mi)) ci = 0;
            m[z] = (byte) mi;
            c[z] = (byte) ci;
        }
        return new BannerDesign(m, c, shine && level >= 10);
    }

    /** Le design change-t-il en passant par {@link #sanitize} ? (code collé : des décors retirés) */
    public boolean lossyAt(ConquestBanner b, int level, int challenges) { return !equals(sanitize(b, level, challenges)); }

    /** Tirage parmi ce qui est débloqué. */
    public static BannerDesign random(int level, int challenges, Random rng) {
        byte[] m = new byte[ZONES], c = new byte[ZONES];
        for (int z = 0; z < ZONES; z++) {
            int mi;
            do mi = rng.nextInt(MOTIFS[z].length); while (!motifOk(z, mi, level, challenges));
            int ci;
            do ci = rng.nextInt(COLORS); while (colorLevel(ci) > level);
            m[z] = (byte) mi;
            c[z] = (byte) (colored(z, mi) ? ci : 0);
        }
        return new BannerDesign(m, c, level >= 10 && rng.nextBoolean());
    }

    // ─── Réseau, NBT, code de partage ───

    public void write(FriendlyByteBuf b) {
        b.writeBytes(Arrays.copyOf(motif, ZONES));
        b.writeBytes(Arrays.copyOf(color, ZONES));
        b.writeBoolean(shine);
    }

    public static BannerDesign read(FriendlyByteBuf b) {
        byte[] m = new byte[ZONES], c = new byte[ZONES];
        b.readBytes(m);
        b.readBytes(c);
        return new BannerDesign(m, c, b.readBoolean());
    }

    public CompoundTag toNbt() {
        CompoundTag t = new CompoundTag();
        t.putByteArray("m", Arrays.copyOf(motif, ZONES));
        t.putByteArray("c", Arrays.copyOf(color, ZONES));
        t.putBoolean("s", shine);
        return t;
    }

    public static BannerDesign fromNbt(CompoundTag t) {
        if (t == null || !t.contains("m")) return defaults();
        return new BannerDesign(Arrays.copyOf(t.getByteArray("m"), ZONES), Arrays.copyOf(t.getByteArray("c"), ZONES), t.getBoolean("s"));
    }

    /** « WSB1- » + base64url de 15 octets (7 motifs, 7 couleurs, 1 drapeau). */
    public String toCode() {
        byte[] raw = new byte[15];
        System.arraycopy(Arrays.copyOf(motif, ZONES), 0, raw, 0, ZONES);
        System.arraycopy(Arrays.copyOf(color, ZONES), 0, raw, ZONES, ZONES);
        raw[14] = (byte) (shine ? 1 : 0);
        return "WSB1-" + Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    }

    /** Code de partage → design (non vérifié), ou null s'il est invalide. */
    public static BannerDesign fromCode(String code) {
        if (code == null) return null;
        code = code.trim();
        if (!code.startsWith("WSB1-")) return null;
        try {
            byte[] raw = Base64.getUrlDecoder().decode(code.substring(5));
            if (raw.length != 15) return null;
            return new BannerDesign(Arrays.copyOfRange(raw, 0, ZONES), Arrays.copyOfRange(raw, ZONES, 2 * ZONES), raw[14] != 0);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof BannerDesign d && Arrays.equals(motif, d.motif) && Arrays.equals(color, d.color) && shine == d.shine;
    }

    @Override
    public int hashCode() { return Arrays.hashCode(motif) * 31 + Arrays.hashCode(color) + (shine ? 1 : 0); }
}
