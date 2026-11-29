package com.wavesurvivor.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 2.2 — RECOLORATION des reliques fusionnées (portage de docs/fusion/recolor.py) : la relique 1 garde sa forme et son relief,
 * la palette de la relique 2 la recolore. K-moyennes k = 4 sur les pixels du « corps » (luminance ≥ 40) des deux sprites, couleurs
 * classées par surface × saturation et associées rang à rang ; nouveau = cible × (lum(px) + 8) / (lum(cluster) + 8) ; le contour
 * sombre reste tel quel. Une texture dynamique par paire, en cache (null si un sprite est introuvable : on dessine la relique 1).
 */
@OnlyIn(Dist.CLIENT)
public final class FusionRecolor {

    private FusionRecolor() {}

    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();

    public static ResourceLocation texture(ItemStack shape, ItemStack colours) {
        String key = BuiltInRegistries.ITEM.getKey(shape.getItem()) + "|" + BuiltInRegistries.ITEM.getKey(colours.getItem());
        if (CACHE.containsKey(key)) return CACHE.get(key);
        ResourceLocation out = null;
        try (NativeImage a = sprite(shape); NativeImage b = sprite(colours)) {
            if (a != null && b != null) {
                NativeImage r = fuse(a, b);
                out = new ResourceLocation(WaveSurvivorMod.MODID, "fused/" + Integer.toHexString(key.hashCode()));
                Minecraft.getInstance().getTextureManager().register(out, new DynamicTexture(r));
            }
        } catch (Exception e) {
            WaveSurvivorMod.LOGGER.debug("[Fusion] recoloration impossible pour {} : {}", key, e.toString());
        }
        CACHE.put(key, out);
        return out;
    }

    /** Première image du sprite de l'objet (lue dans les ressources, d'après l'icône de son modèle). */
    private static NativeImage sprite(ItemStack st) throws Exception {
        TextureAtlasSprite sp = Minecraft.getInstance().getItemRenderer().getModel(st, null, null, 0).getParticleIcon();
        ResourceLocation name = sp.contents().name();
        ResourceLocation file = new ResourceLocation(name.getNamespace(), "textures/" + name.getPath() + ".png");
        var res = Minecraft.getInstance().getResourceManager().getResource(file);
        if (res.isEmpty()) return null;
        try (InputStream in = res.get().open()) {
            NativeImage full = NativeImage.read(in);
            int w = full.getWidth();
            if (full.getHeight() == w) return full;
            NativeImage f0 = new NativeImage(w, w, true);   // texture animée : 1re image
            for (int y = 0; y < w; y++) for (int x = 0; x < w; x++) f0.setPixelRGBA(x, y, full.getPixelRGBA(x, y));
            full.close();
            return f0;
        }
    }

    // NativeImage stocke en ABGR
    private static int r(int c) { return c & 255; }
    private static int g(int c) { return (c >> 8) & 255; }
    private static int b(int c) { return (c >> 16) & 255; }
    private static int a(int c) { return (c >>> 24) & 255; }
    private static double lum(double r, double g, double b) { return r * 0.299 + g * 0.587 + b * 0.114; }

    private static NativeImage fuse(NativeImage A, NativeImage B) {
        int wa = A.getWidth(), ha = A.getHeight();
        double[][] pa = pixels(A, true), pb = pixels(B, true);
        if (pb.length < 4) pb = pixels(B, false);
        NativeImage out = new NativeImage(wa, ha, true);
        if (pa.length < 2 || pb.length < 1) {
            for (int y = 0; y < ha; y++) for (int x = 0; x < wa; x++) out.setPixelRGBA(x, y, A.getPixelRGBA(x, y));
            return out;
        }
        int k = 4;
        double[][] ca = kmeans(pa, k, 0), cb = kmeans(pb, k, 1);
        int[] laba = labels(pa, ca), labb = labels(pb, cb);
        int[] ra = rank(ca, laba), rb = rank(cb, labb);
        int[] map = new int[ca.length];
        for (int i = 0; i < ra.length; i++) map[ra[i]] = rb[Math.min(i, rb.length - 1)];
        for (int y = 0; y < ha; y++)
            for (int x = 0; x < wa; x++) {
                int c = A.getPixelRGBA(x, y);
                double L = lum(r(c), g(c), b(c));
                if (a(c) <= 20 || L < 40) { out.setPixelRGBA(x, y, c); continue; }   // transparent ou contour : inchangé
                int j = nearest(new double[]{r(c), g(c), b(c)}, ca);
                double[] t = cb[map[j]];
                double ratio = (L + 8) / (lum(ca[j][0], ca[j][1], ca[j][2]) + 8);
                int nr = clamp(t[0] * ratio), ng = clamp(t[1] * ratio), nb = clamp(t[2] * ratio);
                out.setPixelRGBA(x, y, (a(c) << 24) | (nb << 16) | (ng << 8) | nr);
            }
        return out;
    }

    private static int clamp(double v) { return (int) Math.max(0, Math.min(255, Math.round(v))); }

    /** Pixels opaques (alpha > 20) ; {@code body} : seulement ceux de luminance ≥ 40. */
    private static double[][] pixels(NativeImage im, boolean body) {
        java.util.List<double[]> l = new java.util.ArrayList<>();
        for (int y = 0; y < im.getHeight(); y++)
            for (int x = 0; x < im.getWidth(); x++) {
                int c = im.getPixelRGBA(x, y);
                if (a(c) <= 20) continue;
                if (body && lum(r(c), g(c), b(c)) < 40) continue;
                l.add(new double[]{r(c), g(c), b(c)});
            }
        return l.toArray(new double[0][]);
    }

    private static double[][] kmeans(double[][] X, int k, long seed) {
        k = Math.min(k, X.length);
        Random rng = new Random(seed);
        double[][] C = new double[k][];
        java.util.List<Integer> idx = new java.util.ArrayList<>();
        for (int i = 0; i < X.length; i++) idx.add(i);
        java.util.Collections.shuffle(idx, rng);
        for (int j = 0; j < k; j++) C[j] = X[idx.get(j)].clone();
        for (int it = 0; it < 20; it++) {
            double[][] sum = new double[k][3];
            int[] n = new int[k];
            for (double[] p : X) {
                int j = nearest(p, C);
                sum[j][0] += p[0]; sum[j][1] += p[1]; sum[j][2] += p[2];
                n[j]++;
            }
            for (int j = 0; j < k; j++) if (n[j] > 0) C[j] = new double[]{sum[j][0] / n[j], sum[j][1] / n[j], sum[j][2] / n[j]};
        }
        return C;
    }

    private static int nearest(double[] p, double[][] C) {
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int j = 0; j < C.length; j++) {
            double d = (p[0] - C[j][0]) * (p[0] - C[j][0]) + (p[1] - C[j][1]) * (p[1] - C[j][1]) + (p[2] - C[j][2]) * (p[2] - C[j][2]);
            if (d < bd) { bd = d; best = j; }
        }
        return best;
    }

    private static int[] labels(double[][] X, double[][] C) {
        int[] l = new int[X.length];
        for (int i = 0; i < X.length; i++) l[i] = nearest(X[i], C);
        return l;
    }

    /** Clusters classés par surface × (saturation + 20), du plus important au moins important. */
    private static int[] rank(double[][] C, int[] lab) {
        int[] area = new int[C.length];
        for (int l : lab) area[l]++;
        Integer[] order = new Integer[C.length];
        for (int i = 0; i < C.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (x, y) -> Double.compare(score(C[y], area[y]), score(C[x], area[x])));
        int[] out = new int[C.length];
        for (int i = 0; i < C.length; i++) out[i] = order[i];
        return out;
    }

    private static double score(double[] c, int area) {
        double sat = Math.max(c[0], Math.max(c[1], c[2])) - Math.min(c[0], Math.min(c[1], c[2])) + 20;
        return area * sat;
    }
}
