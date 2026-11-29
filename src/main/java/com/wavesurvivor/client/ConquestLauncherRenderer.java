package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.ConquestLauncherBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.Map;
import java.util.WeakHashMap;

import static com.wavesurvivor.horde.conquest.ConquestLauncherBlockEntity.*;

/**
 * 2.2 — Rendu de l'ÎLOT ENCHAÎNÉ (version HD, modèles OBJ) : îlot flottant (centre à 26 px, qui tourne et flotte) et sa coque lumineuse,
 * 2 anneaux inclinés qui tournent en sens opposés, dais lumineux qui pulse, 4 chaînes faites de maillons, des bornes au dessous de l'îlot.
 * Lancement (reference/preview.py) : chaînes qui se chargent puis cassent, îlot qui s'arrache en accélérant (18·(t−2)² px, max 46),
 * faisceau, retour en douceur, chaînes qui repoussent. Phases de rotation intégrées par bloc et réduites modulo 2π (aucun saut).
 */
@OnlyIn(Dist.CLIENT)
public class ConquestLauncherRenderer implements BlockEntityRenderer<ConquestLauncherBlockEntity> {

    public static final ResourceLocation ISLAND = new ResourceLocation(WaveSurvivorMod.MODID, "block/chained_islet_islet");
    public static final ResourceLocation ISLAND_GLOW = new ResourceLocation(WaveSurvivorMod.MODID, "block/chained_islet_islet_glow");
    public static final ResourceLocation DAIS_GLOW = new ResourceLocation(WaveSurvivorMod.MODID, "block/chained_islet_dais_glow");
    public static final ResourceLocation CHAIN_LINK = new ResourceLocation(WaveSurvivorMod.MODID, "block/chained_islet_chain_link");
    public static final ResourceLocation RING_TEAL = new ResourceLocation(WaveSurvivorMod.MODID, "block/chained_islet_ring_teal");
    public static final ResourceLocation RING_VIOLET = new ResourceLocation(WaveSurvivorMod.MODID, "block/chained_islet_ring_violet");

    private static final float PX = 1 / 16f;
    private static final double TAU = Math.PI * 2, ISL_Y = 26, ISL_S = 1.0;   // HD : le modèle est déjà à l'échelle
    /** Écart entre deux maillons (px) et affaissement des chaînes au milieu (px). */
    private static final double LINK_STEP = 1.18, SAG = 0.8;
    private static final net.minecraft.util.RandomSource RAND = net.minecraft.util.RandomSource.create();

    /** Phases intégrées par bloc : [rotation de l'îlot, anneau turquoise, anneau violet, dernier instant (ticks)]. */
    private final Map<ConquestLauncherBlockEntity, double[]> phases = new WeakHashMap<>();

    public ConquestLauncherRenderer(BlockEntityRendererProvider.Context ctx) {}

    /** Vitesse de rotation de l'îlot (rad/s) à l'instant t (s) du lancement (−1 = repos). */
    private static double spinRate(double t) {
        if (t < 2) return 0.25;
        if (t < 4.6) return 0.25 + 2.4 * (t - 2);
        if (t < 6) return 0.25 + 2.4 * 2.6 * (1 - (t - 4.6) / 1.4);
        return 0.25;
    }

    /** Multiplicateur des anneaux : jusqu'à ×10 pendant le lancement, retour à ×1. */
    private static double ringMult(double t) {
        if (t < 0) return 1;
        if (t < 4.6) return 1 + Math.min(9, 3 * t);
        return 1 + 9 * Math.max(0, 1 - (t - 4.6) / 1.9);
    }

    /** Montée de l'îlot (px). */
    private static double rise(double t) {
        if (t < 2) return 0;
        if (t >= 4.6) return Math.max(0, 46 * (1 - (t - 4.6) / 1.4));
        return Math.min(46, 18 * (t - 2) * (t - 2));
    }

    @Override
    public void render(ConquestLauncherBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) return;
        double now = be.getLevel().getGameTime() + pt;
        double t = be.launching() ? (now - be.animStart()) / 20.0 : -1;
        if (t > (END + 5) / 20.0) t = -1;
        // Intégration des phases (pas d'au plus 1 tick)
        double[] st = phases.computeIfAbsent(be, k -> new double[]{0, (now * 0.04) % TAU, 0, now});
        double dt = now - st[3];
        if (dt < 0 || dt > 40) dt = 0;
        double done = 0;
        while (done < dt) {
            double step = Math.min(1, dt - done), tm = t < 0 ? -1 : t - (dt - done - step / 2) / 20.0;
            st[0] += step / 20.0 * spinRate(tm);
            double w = step / 20.0 * 0.8 * ringMult(tm);
            st[1] += w;
            st[2] -= 1.4 * w;   // le violet tourne en sens inverse, 1,4 fois plus vite (phase à part : aucun saut au modulo)
            done += step;
        }
        st[0] %= TAU;
        st[1] %= TAU;
        st[2] %= TAU;
        st[3] = now;
        double spin = st[0], ph = st[1], phV = st[2];
        double bob = 0.8 * Math.sin(now * 0.06);
        double cy = ISL_Y + rise(t) + bob;   // centre de l'îlot (px)
        var models = Minecraft.getInstance().getModelManager();
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        int full = LightTexture.FULL_BRIGHT;
        // Dais lumineux : pulsation lente au repos, rapide pendant le lancement
        float k = (float) (t >= 0 ? 0.6 + 0.4 * Math.sin(now * 0.5) : 0.75 + 0.25 * Math.sin(now * 0.08));
        draw(pose, vc, models.getModel(DAIS_GLOW), k, k, k, full, overlay);
        // Îlot + sa coque lumineuse (veines, cristaux), même pose
        pose.pushPose();
        pose.translate(0.5, cy * PX, 0.5);
        pose.mulPose(Axis.YP.rotation((float) spin));
        pose.scale((float) ISL_S, (float) ISL_S, (float) ISL_S);
        pose.translate(-0.5, -0.5, -0.5);
        draw(pose, vc, models.getModel(ISLAND), 1f, 1f, 1f, light, overlay);
        draw(pose, vc, models.getModel(ISLAND_GLOW), 1f, 1f, 1f, full, overlay);
        pose.popPose();
        // Anneaux (centrés 5,2 px au-dessus du centre de l'îlot)
        pose.pushPose();
        pose.translate(0.5, (cy + 5.2) * PX, 0.5);
        pose.mulPose(Axis.YP.rotation((float) ph));
        pose.mulPose(Axis.XP.rotation(0.35f));
        pose.translate(-0.5, -0.5, -0.5);
        draw(pose, vc, models.getModel(RING_TEAL), 1f, 1f, 1f, full, overlay);
        pose.popPose();
        pose.pushPose();
        pose.translate(0.5, (cy + 5.2) * PX, 0.5);
        pose.mulPose(Axis.YP.rotation((float) phV));
        pose.mulPose(Axis.ZP.rotation(-0.5f));
        pose.translate(-0.5, -0.5, -0.5);
        draw(pose, vc, models.getModel(RING_VIOLET), 1f, 1f, 1f, full, overlay);
        pose.popPose();
        // Chaînes (maillons)
        BakedModel link = models.getModel(CHAIN_LINK);
        for (int c = 0; c < 4; c++) chain(pose, vc, link, c, t, cy, light, overlay);
        // Faisceau vertical depuis le haut du cristal-cœur pendant l'arrachement
        if (t >= 2.0 && t < 4.8) {
            int h = (int) Math.max(1, 6 * Math.min(1, (t - 2.0) * 1.5));
            pose.pushPose();
            pose.translate(0, (cy + 15) * PX, 0);
            BeaconRenderer.renderBeaconBeam(pose, buf, BeaconRenderer.BEAM_LOCATION, pt, 1f, be.getLevel().getGameTime(), 0, h,
                    new float[]{0.78f, 1f, 1f}, 0.12f, 0.2f);
            pose.popPose();
        }
    }

    /**
     * Une chaîne de maillons (un tous les ~1,18 px, un sur deux tourné de 90°) de la borne au dessous de l'îlot, affaissement de 0,8 px.
     * Chargée (turquoise, pleine lumière), cassée (la moitié basse retombe contre la borne, la haute pend sous l'îlot), qui repousse.
     */
    private void chain(PoseStack pose, VertexConsumer base, BakedModel link, int k, double t, double cy, int light, int overlay) {
        if (link == null) return;
        double bx = POSTS[k][0], bz = POSTS[k][1];
        double regrowStart = DESCEND / 20.0 + REGROW_GAP / 20.0 * k, breakAt = BREAK0 / 20.0 + BREAK_GAP / 20.0 * k;
        Double regrow = t >= regrowStart ? Math.min(1, (t - regrowStart) / 1.0) : null;
        boolean broken = t >= breakAt && t < regrowStart;
        boolean charged = t >= CHARGE0 / 20.0 + CHARGE_GAP / 20.0 * k && t < breakAt;
        Vector3d a = new Vector3d(8 + (bx - 8) * 0.97, 10.24, 8 + (bz - 8) * 0.97);
        Vector3d b = new Vector3d(8 + (bx - 8) * 0.33, cy - 3.9, 8 + (bz - 8) * 0.33);
        double fall = broken ? Math.min(1, (t - breakAt) * 3) : 0;
        // Longueur de la courbe (au repos) pour répartir les maillons
        double len = 0;
        Vector3d prev = at(a, b, 0, false, 0);
        for (int s = 1; s <= 24; s++) {
            Vector3d q = at(a, b, s / 24.0, false, 0);
            len += q.distance(prev);
            prev = q;
        }
        int n = Math.max(2, (int) Math.round(len / LINK_STEP));
        VertexConsumer vc = charged ? new Tinted(base, 0.45f, 1f, 0.95f) : base;
        int li = charged ? LightTexture.FULL_BRIGHT : light;
        for (int i = 0; i < n; i++) {
            double u = (i + 0.5) / n;
            if (regrow != null && u > regrow) continue;          // repousse maillon par maillon
            if (broken && Math.abs(u - 0.5) < 0.5 / n + 0.02) continue;   // la cassure
            Vector3d p = at(a, b, u, broken, fall);
            double e = 0.5 / n;
            Vector3d d = at(a, b, Math.min(1, u + e), broken, fall).sub(at(a, b, Math.max(0, u - e), broken, fall));
            double dl = d.length();
            if (dl < 1e-4) d.set(0, 1, 0); else d.div(dl);
            pose.pushPose();
            pose.translate(p.x * PX, p.y * PX, p.z * PX);
            pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z));
            if ((i & 1) == 1) pose.mulPose(Axis.YP.rotationDegrees(90));
            draw(pose, vc, link, 1f, 1f, 1f, li, overlay);
            pose.popPose();
        }
    }

    /** Point de la chaîne à u ∈ [0, 1] (px) : courbe affaissée, ou chaîne cassée (moitiés qui retombent / pendent). */
    private static Vector3d at(Vector3d a, Vector3d b, double u, boolean broken, double fall) {
        if (!broken) {
            Vector3d q = new Vector3d(b).sub(a).mul(u).add(a);
            q.y -= Math.sin(u * Math.PI) * SAG;
            return q;
        }
        if (u <= 0.5) {   // la moitié basse retombe contre la borne
            double f = u * (1 - fall) * 0.8;
            return new Vector3d(a.x + (b.x - a.x) * f, Math.max(4.8, a.y + (b.y - a.y) * u * (1 - fall) - u * 8 * fall), a.z + (b.z - a.z) * f);
        }
        return new Vector3d(b.x, b.y - (1 - u) * 8, b.z);   // la moitié haute pend sous l'îlot
    }

    /** Toutes les faces du modèle, teinte imposée (les OBJ n'ont pas d'index de teinte). */
    private static void draw(PoseStack pose, VertexConsumer vc, BakedModel m, float r, float g, float b, int light, int overlay) {
        if (m == null) return;
        PoseStack.Pose last = pose.last();
        for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values())
            for (var q : m.getQuads(null, d, RAND, ModelData.EMPTY, null)) vc.putBulkData(last, q, r, g, b, light, overlay);
        for (var q : m.getQuads(null, null, RAND, ModelData.EMPTY, null)) vc.putBulkData(last, q, r, g, b, light, overlay);
    }

    @Override
    public boolean shouldRenderOffScreen(ConquestLauncherBlockEntity be) { return true; }

    @Override
    public int getViewDistance() { return 96; }

    /** Teinte multiplicative (chaînes chargées, turquoise lumineux). */
    private static final class Tinted implements VertexConsumer {
        private final VertexConsumer in;
        private final float r, g, b;

        Tinted(VertexConsumer in, float r, float g, float b) { this.in = in; this.r = r; this.g = g; this.b = b; }

        @Override
        public void vertex(float x, float y, float z, float cr, float cg, float cb, float ca, float u, float v, int ov, int li, float nx, float ny, float nz) {
            in.vertex(x, y, z, cr * r, cg * g, cb * b, ca, u, v, ov, li, nx, ny, nz);
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { in.vertex(x, y, z); return this; }
        @Override public VertexConsumer color(int cr, int cg, int cb, int ca) { in.color((int) (cr * r), (int) (cg * g), (int) (cb * b), ca); return this; }
        @Override public VertexConsumer uv(float u, float v) { in.uv(u, v); return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { in.overlayCoords(u, v); return this; }
        @Override public VertexConsumer uv2(int u, int v) { in.uv2(u, v); return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { in.normal(x, y, z); return this; }
        @Override public void endVertex() { in.endVertex(); }
        @Override public void defaultColor(int cr, int cg, int cb, int ca) { in.defaultColor(cr, cg, cb, ca); }
        @Override public void unsetDefaultColor() { in.unsetDefaultColor(); }
    }
}
