package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.fusion.FusionAstrolabeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.model.data.ModelData;

import java.util.Map;
import java.util.WeakHashMap;

import static com.wavesurvivor.fusion.FusionAstrolabeBlockEntity.*;

/**
 * 2.2 — Rendu de l'ASTROLABE DE FUSION : anneau extérieur (plan XY), anneau intérieur (plan ZY) et cœur de cristal autour du pivot
 * (8, 14, 8) px, reliques posées qui flottent de part et d'autre (face au joueur). Animation de fusion : spirales opposées qui
 * accélèrent et se resserrent, anneaux jusqu'à ×8, cœur ×1,5, contact (le cœur disparaît), résultat qui grandit ; séparation à l'envers.
 *
 * Correctif des sauts (« le loop se met mal ») :
 *  - la phase des anneaux est INTÉGRÉE image par image (vitesse × temps écoulé) et gardée par bloc : plus de retour en arrière
 *    quand l'animation se termine (avant, le supplément d'angle disparaissait d'un coup à anim = 0) ;
 *  - la phase boucle sur 40π (1,35 = 27/20 et 2 bouclent tous les deux) et chaque angle est réduit en double avant le float :
 *    plus de tremblement dû à la précision quand le temps du monde est grand ;
 *  - départ de la spirale = positions de repos (forme à gauche, couleurs à droite) ; fin de la séparation = positions de repos ;
 *  - après le contact / la pose, on dessine ce que l'animation connaît (animFused / animA, animB) tant que la synchro serveur
 *    n'est pas arrivée : plus de reliques qui réapparaissent une fraction de seconde ;
 *  - cœur caché quand une relique fusionnée occupe le centre, et qui repousse en douceur après la séparation ;
 *  - balancement des reliques calculé avec le temps partiel (plus d'à-coups à 20 Hz).
 */
@OnlyIn(Dist.CLIENT)
public class FusionAstrolabeRenderer implements BlockEntityRenderer<FusionAstrolabeBlockEntity> {

    public static final ResourceLocation RING_OUTER = new ResourceLocation(WaveSurvivorMod.MODID, "block/fusion_astrolabe_ring_outer");
    public static final ResourceLocation RING_INNER = new ResourceLocation(WaveSurvivorMod.MODID, "block/fusion_astrolabe_ring_inner");
    public static final ResourceLocation CORE = new ResourceLocation(WaveSurvivorMod.MODID, "block/fusion_astrolabe_core");

    private static final float PX = 1 / 16f, PIV_X = 0.5f, PIV_Y = 14 * PX, PIV_Z = 0.5f, SIDE = 7.5f * PX;
    private static final double BASE = 0.6 / 20.0;           // rad par tick
    private static final double TAU = Math.PI * 2;
    private static final double PERIOD = 20 * TAU;            // 1,35 × 40π = 27 tours, 2 × 40π = 40 tours : tout boucle sans saut
    private static final double INNER = -1.35, CORE_SPEED = 2.0;

    /** Phase intégrée des anneaux, par bloc : [phase, dernier instant (ticks + partiel)]. */
    private final Map<FusionAstrolabeBlockEntity, double[]> phases = new WeakHashMap<>();

    public FusionAstrolabeRenderer(BlockEntityRendererProvider.Context ctx) {}

    /** Multiplicateur de vitesse des anneaux à l'instant {@code t} (ticks) d'une animation. */
    private static double mult(int anim, double t) {
        if (t < 0) return 1;
        if (anim == 1) {
            if (t < FUSE_CONTACT) return 1 + 7 * Math.pow(t / FUSE_CONTACT, 1.6);
            return 8 - 7 * Math.min(1, (t - FUSE_CONTACT) / (FUSE_END - FUSE_CONTACT));
        }
        if (anim == 2) {
            if (t < SEP_OUT) return 8 - 7 * Math.pow(t / SEP_OUT, 0.6);
            return 1;
        }
        return 1;
    }

    /** Avance la phase de ce bloc jusqu'à {@code now} (intégration au point milieu, pas d'au plus 1 tick). */
    private double phase(FusionAstrolabeBlockEntity be, double now, int anim, double t) {
        double[] st = phases.computeIfAbsent(be, k -> new double[]{ (now * BASE) % PERIOD, now });
        double dt = now - st[1];
        if (dt < 0 || dt > 40) dt = 0;                        // retour en arrière / bloc qui revient dans la vue : on repart d'ici
        double done = 0;
        while (done < dt) {
            double step = Math.min(1, dt - done);
            double tm = anim != 0 ? t - dt + done + step / 2 : -1;
            st[0] += step * BASE * (anim != 0 ? mult(anim, tm) : 1);
            done += step;
        }
        st[0] %= PERIOD;
        st[1] = now;
        return st[0];
    }

    private static float ang(double a) { return (float) (a % TAU); }

    @Override
    public void render(FusionAstrolabeBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) return;
        double now = be.getLevel().getGameTime() + pt;
        int anim = be.anim();
        double t = anim != 0 ? now - be.animStart() : -1;
        double ph = phase(be, now, anim, t);
        var models = Minecraft.getInstance().getModelManager();
        var mr = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        var vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        // Anneaux
        pose.pushPose();
        pivot(pose);
        pose.mulPose(Axis.YP.rotation(ang(ph)));
        pose.mulPose(Axis.XP.rotation(0.5f));
        unpivot(pose);
        draw(mr, pose, vc, models.getModel(RING_OUTER), light, overlay);
        pose.popPose();
        pose.pushPose();
        pivot(pose);
        pose.mulPose(Axis.YP.rotation(ang(INNER * ph)));
        pose.mulPose(Axis.ZP.rotation(-0.5f));
        unpivot(pose);
        draw(mr, pose, vc, models.getModel(RING_INNER), light, overlay);
        pose.popPose();
        // Cœur : caché quand une relique fusionnée occupe le centre ; grossit pendant la fusion ; repousse après la séparation
        float cs;
        if (anim == 1) cs = t < FUSE_CONTACT ? (float) (1 + 0.5 * t / FUSE_CONTACT) : 0f;
        else if (anim == 2) cs = t < SEP_OUT ? 0f : (float) Math.min(1, (t - SEP_OUT) / 10.0);
        else cs = (!be.get(RESULT).isEmpty() || !be.get(FUSED).isEmpty()) ? 0f : 1f;
        if (cs > 0.01f) {
            pose.pushPose();
            pivot(pose);
            pose.mulPose(Axis.YP.rotation(ang(CORE_SPEED * ph)));
            pose.scale(cs, cs, cs);
            unpivot(pose);
            draw(mr, pose, vc, models.getModel(CORE), LightTexture.FULL_BRIGHT, overlay);
            pose.popPose();
        }
        // Reliques flottantes (repos : forme à gauche = angle sideA + π, couleurs à droite = angle sideA)
        float camYaw = Minecraft.getInstance().gameRenderer.getMainCamera().getYRot();
        double sideA = Math.toRadians(camYaw);
        double bob = Math.sin(now * 0.08) * 0.4 * PX;
        double cx = Math.cos(sideA) * SIDE, cz = Math.sin(sideA) * SIDE;
        if (anim == 1 && t < FUSE_CONTACT) {
            // spirales opposées qui accélèrent et se resserrent ; à t = 0 on part exactement des positions de repos
            double u = t / FUSE_CONTACT, s = t / 20.0;
            double theta = TAU * (0.35 * s + 2.2 * 1.6 / 2.6 * Math.pow(u, 2.6)) + sideA + Math.PI;
            double rad = SIDE * (1 - Math.pow(u, 1.4));
            double tb = Math.PI - theta + 2 * sideA;
            item(be, pose, buf, be.animA, Math.cos(theta) * rad, bob, Math.sin(theta) * rad, 0.45f, camYaw, light, now);
            item(be, pose, buf, be.animB, Math.cos(tb) * rad, -bob, Math.sin(tb) * rad, 0.45f, camYaw, light, now);
        } else if (anim == 1) {
            // après le contact : seul le résultat, même si la synchro serveur n'est pas encore arrivée
            ItemStack mid = !be.get(RESULT).isEmpty() ? be.get(RESULT) : be.animFused;
            float sc = (float) (0.2 + 0.35 * Math.min(1, (t - FUSE_CONTACT) / 10.0));   // ×0,4 → ×1,1
            item(be, pose, buf, mid, 0, bob, 0, sc, camYaw, light, now);
        } else if (anim == 2 && t < 8) {
            // la relique fusionnée tremble puis se fend
            float sh = (float) (Math.sin(t * 3) * 0.6 * PX);
            item(be, pose, buf, be.animFused, sh, bob, 0, (float) (0.55 - 0.02 * t), camYaw, light, now);
        } else if (anim == 2 && t < SEP_OUT) {
            // spirales vers l'extérieur ; à u = 1 on arrive exactement aux positions de repos
            double u = (t - 8) / (SEP_OUT - 8.0);
            double theta = TAU * 2.5 * (1 - u) * u + sideA + Math.PI * u;
            double rad = SIDE * Math.pow(u, 0.7);
            double tb = Math.PI - theta + 2 * sideA;
            item(be, pose, buf, be.animA, Math.cos(theta) * rad, bob * u, Math.sin(theta) * rad, 0.45f, camYaw, light, now);
            item(be, pose, buf, be.animB, Math.cos(tb) * rad, -bob * u, Math.sin(tb) * rad, 0.45f, camYaw, light, now);
        } else if (anim == 2) {
            // posées : les deux reliques d'origine, même avant la synchro serveur
            ItemStack a = !be.get(OUT_A).isEmpty() ? be.get(OUT_A) : be.animA;
            ItemStack b = !be.get(OUT_B).isEmpty() ? be.get(OUT_B) : be.animB;
            item(be, pose, buf, a, -cx, bob, -cz, 0.45f, camYaw, light, now);
            item(be, pose, buf, b, cx, -bob, cz, 0.45f, camYaw, light, now);
        } else {
            ItemStack left = !be.get(SHAPE).isEmpty() ? be.get(SHAPE) : be.get(OUT_A);
            ItemStack right = !be.get(COLOURS).isEmpty() ? be.get(COLOURS) : be.get(OUT_B);
            item(be, pose, buf, left, -cx, bob, -cz, 0.45f, camYaw, light, now);
            item(be, pose, buf, right, cx, -bob, cz, 0.45f, camYaw, light, now);
            ItemStack mid = !be.get(RESULT).isEmpty() ? be.get(RESULT) : be.get(FUSED);
            if (!mid.isEmpty()) item(be, pose, buf, mid, 0, bob, 0, 0.55f, camYaw, light, now);
        }
    }

    private static void pivot(PoseStack p) { p.translate(PIV_X, PIV_Y, PIV_Z); }

    private static void unpivot(PoseStack p) { p.translate(-PIV_X, -PIV_Y, -PIV_Z); }

    private static void draw(net.minecraft.client.renderer.block.ModelBlockRenderer mr, PoseStack pose, com.mojang.blaze3d.vertex.VertexConsumer vc, BakedModel m, int light, int overlay) {
        if (m == null) return;
        mr.renderModel(pose.last(), vc, null, m, 1f, 1f, 1f, light, overlay, ModelData.EMPTY, Sheets.cutoutBlockSheet());
    }

    /** Une relique posée : au pivot + décalage, face au joueur, léger balancement (temps partiel : mouvement fluide). */
    private static void item(FusionAstrolabeBlockEntity be, PoseStack pose, MultiBufferSource buf, ItemStack st, double dx, double dy, double dz,
                             float scale, float camYaw, int light, double now) {
        if (st == null || st.isEmpty() || scale <= 0.001f) return;
        pose.pushPose();
        pose.translate(PIV_X + dx, PIV_Y + dy, PIV_Z + dz);
        pose.mulPose(Axis.YP.rotationDegrees(180 - camYaw));
        pose.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(now * 0.05 + dx * 10) * 4f));
        pose.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(st, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, pose, buf, be.getLevel(), 0);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(FusionAstrolabeBlockEntity be) { return true; }
}
