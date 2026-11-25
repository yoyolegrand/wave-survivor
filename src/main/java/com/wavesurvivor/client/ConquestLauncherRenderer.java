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
 * 2.2 — Rendu de l'ÎLOT ENCHAÎNÉ : îlot flottant (échelle 1,3, centre à 26 px, qui tourne et flotte), 2 anneaux inclinés qui tournent
 * en sens opposés, 4 chaînes (segments du modèle vanilla de la chaîne) des bornes jusqu'au dessous de l'îlot.
 * Lancement (reference/preview.py) : chaînes qui se chargent puis cassent, îlot qui s'arrache en accélérant (18·(t−2)² px, max 46),
 * faisceau, retour en douceur, chaînes qui repoussent. Phases de rotation intégrées par bloc et réduites modulo 2π (aucun saut).
 */
@OnlyIn(Dist.CLIENT)
public class ConquestLauncherRenderer implements BlockEntityRenderer<ConquestLauncherBlockEntity> {

    public static final ResourceLocation ISLAND = new ResourceLocation(WaveSurvivorMod.MODID, "block/conquest_launcher_island");
    public static final ResourceLocation RING_TEAL = new ResourceLocation(WaveSurvivorMod.MODID, "block/conquest_launcher_ring_teal");
    public static final ResourceLocation RING_VIOLET = new ResourceLocation(WaveSurvivorMod.MODID, "block/conquest_launcher_ring_violet");

    private static final float PX = 1 / 16f;
    private static final double TAU = Math.PI * 2, ISL_Y = 26, ISL_S = 1.3;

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
        ModelBlockRenderer mr = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        // Îlot
        pose.pushPose();
        pose.translate(0.5, cy * PX, 0.5);
        pose.mulPose(Axis.YP.rotation((float) spin));
        pose.scale((float) ISL_S, (float) ISL_S, (float) ISL_S);
        pose.translate(-0.5, -0.5, -0.5);
        draw(mr, pose, vc, models.getModel(ISLAND), light, overlay);
        pose.popPose();
        // Anneaux (centrés 2 px au-dessus de l'îlot)
        int ringLight = LightTexture.FULL_BRIGHT;
        pose.pushPose();
        pose.translate(0.5, (cy + 2) * PX, 0.5);
        pose.mulPose(Axis.YP.rotation((float) ph));
        pose.mulPose(Axis.XP.rotation(0.35f));
        pose.translate(-0.5, -0.5, -0.5);
        draw(mr, pose, vc, models.getModel(RING_TEAL), ringLight, overlay);
        pose.popPose();
        pose.pushPose();
        pose.translate(0.5, (cy + 2) * PX, 0.5);
        pose.mulPose(Axis.YP.rotation((float) phV));
        pose.mulPose(Axis.ZP.rotation(-0.5f));
        pose.translate(-0.5, -0.5, -0.5);
        draw(mr, pose, vc, models.getModel(RING_VIOLET), ringLight, overlay);
        pose.popPose();
        // Chaînes
        BakedModel chain = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.CHAIN.defaultBlockState());
        for (int k = 0; k < 4; k++) chain(pose, buf, mr, chain, k, t, cy, light, overlay);
        // Faisceau vertical depuis le cristal pendant l'arrachement
        if (t >= 2.0 && t < 4.8) {
            int h = (int) Math.max(1, 6 * Math.min(1, (t - 2.0) * 1.5));
            pose.pushPose();
            pose.translate(0, (cy + 14) * PX, 0);
            BeaconRenderer.renderBeaconBeam(pose, buf, BeaconRenderer.BEAM_LOCATION, pt, 1f, be.getLevel().getGameTime(), 0, h,
                    new float[]{0.78f, 1f, 1f}, 0.12f, 0.2f);
            pose.popPose();
        }
    }

    /** Une chaîne : 16 points de la borne au dessous de l'îlot (affaissement de 1,6 px), chargée / cassée / qui repousse. */
    private void chain(PoseStack pose, MultiBufferSource buf, ModelBlockRenderer mr, BakedModel chain, int k, double t, double cy, int light, int overlay) {
        double px = POSTS[k][0], pz = POSTS[k][1];
        double regrowStart = DESCEND / 20.0 + REGROW_GAP / 20.0 * k, breakAt = BREAK0 / 20.0 + BREAK_GAP / 20.0 * k;
        Double regrow = t >= regrowStart ? Math.min(1, (t - regrowStart) / 1.0) : null;
        boolean broken = t >= breakAt && t < regrowStart;
        boolean charged = t >= CHARGE0 / 20.0 + CHARGE_GAP / 20.0 * k && t < breakAt;
        Vector3d a = new Vector3d(px, 10.6, pz), b = new Vector3d(8 + (px - 8) * 0.35, cy - 6.5, 8 + (pz - 8) * 0.35);
        int n = 16;
        Vector3d[] p = new Vector3d[n];
        boolean[] show = new boolean[n];
        for (int s = 0; s < n; s++) {
            double u = s / (double) (n - 1);
            show[s] = regrow == null || u <= regrow;
            Vector3d q = new Vector3d(b).sub(a).mul(u).add(a);
            if (!broken) q.y -= Math.sin(u * Math.PI) * 1.6;
            else {
                double fall = Math.min(1, (t - breakAt) * 3);
                if (u <= 0.5) {   // la moitié basse retombe contre la borne
                    double f = u * (1 - fall) * 0.8;
                    q = new Vector3d(a.x + (b.x - a.x) * f, Math.max(4.8, a.y + (b.y - a.y) * u * (1 - fall) - u * 8 * fall), a.z + (b.z - a.z) * f);
                } else q = new Vector3d(b.x, b.y - (1 - u) * 8, b.z);   // la moitié haute pend sous l'îlot
            }
            p[s] = q;
        }
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        if (charged) vc = new Tinted(vc, 0.45f, 1f, 0.95f);
        int li = charged ? LightTexture.FULL_BRIGHT : light;
        for (int s = 0; s + 1 < n; s++) {
            if (!show[s] || !show[s + 1]) continue;
            if (broken && s == (n - 1) / 2) continue;   // la cassure
            Vector3d d = new Vector3d(p[s + 1]).sub(p[s]);
            double len = d.length();
            if (len < 0.01) continue;
            pose.pushPose();
            pose.translate(p[s].x * PX, p[s].y * PX, p[s].z * PX);
            pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) (d.x / len), (float) (d.y / len), (float) (d.z / len)));
            pose.scale(0.7f, (float) (len * PX), 0.7f);
            pose.translate(-0.5, 0, -0.5);
            draw(mr, pose, vc, chain, li, overlay);
            pose.popPose();
        }
    }

    private static void draw(ModelBlockRenderer mr, PoseStack pose, VertexConsumer vc, BakedModel m, int light, int overlay) {
        if (m == null) return;
        mr.renderModel(pose.last(), vc, null, m, 1f, 1f, 1f, light, overlay, ModelData.EMPTY, Sheets.cutoutBlockSheet());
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
