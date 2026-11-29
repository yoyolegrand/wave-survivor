package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.BannerDesign;
import com.wavesurvivor.horde.conquest.ConquestBanner;
import com.wavesurvivor.horde.conquest.StandardBannerBlock;
import com.wavesurvivor.horde.conquest.StandardBannerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import static com.wavesurvivor.horde.conquest.BannerDesign.*;

/**
 * 2.2 — Rendu d'un étendard planté : hampe en chêne noir et étoffe composée des mêmes masques que l'écran (BannerArt), teintés, sur les
 * deux faces, avec un léger balancement ; emblème au centre. 1 px de la toile = 1/40 de bloc (toile de 1,35 × 2 blocs).
 */
@OnlyIn(Dist.CLIENT)
public class StandardBannerRenderer implements BlockEntityRenderer<StandardBannerBlockEntity> {

    private static final float PX = 1 / 40f, TOP = 2.75f;

    public StandardBannerRenderer(BlockEntityRendererProvider.Context ctx) {}

    private static ResourceLocation tex(String path) {
        return new ResourceLocation(WaveSurvivorMod.MODID, "textures/gui/conquest/banner/" + path + ".png");
    }

    @Override
    public void render(StandardBannerBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) return;
        float t = (be.getLevel().getGameTime() + pt) / 20f;
        int rot = be.getBlockState().hasProperty(StandardBannerBlock.ROTATION) ? be.getBlockState().getValue(StandardBannerBlock.ROTATION) : 0;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-rot * 22.5f));
        // Hampe : un poteau de barrière en chêne noir étiré
        pose.pushPose();
        pose.translate(-0.5, 0, -0.75);   // hampe derrière l'étoffe
        pose.scale(1, TOP + 0.1f, 1);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.DARK_OAK_FENCE.defaultBlockState(), pose, buf, light, overlay,
                net.minecraftforge.client.model.data.ModelData.EMPTY, null);
        pose.popPose();
        // Étoffe : balancement léger autour de la barre du haut
        pose.translate(0, TOP, -0.06);
        pose.mulPose(Axis.XP.rotationDegrees((float) Math.sin(t * 1.3 + be.getBlockPos().asLong() % 7) * 3f));
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            if (side == 1) pose.mulPose(Axis.YP.rotationDegrees(180));
            drawCanvas(be, pose, buf, light, t);
            pose.popPose();
        }
        pose.popPose();
    }

    private void drawCanvas(StandardBannerBlockEntity be, PoseStack pose, MultiBufferSource buf, int light, float t) {
        ConquestBanner b = be.bannerType();
        BannerDesign d = be.design == null ? BannerDesign.defaults() : be.design;
        int cloth = b.cloth & 0xFFFFFF, trim = b.trim & 0xFFFFFF;
        int tail = d.motif()[TAIL];
        String tailId = MOTIFS[TAIL][Math.max(0, Math.min(MOTIFS[TAIL].length - 1, tail))];
        float[] z = {0};
        layer(pose, buf, light, "cloth/" + tailId, cloth, 1f, 1f, z);
        layer(pose, buf, light, "fixed/bottom_band", trim, 1.25f, 1f, z);
        for (int zn : new int[]{HALO, BORDER, CHEF, CORNERS, FLANKS}) {
            int m = d.motif()[zn];
            if (m <= 0 || m >= MOTIFS[zn].length || MOTIFS[zn][m] == null) continue;
            String path = ZONE_IDS[zn] + "/" + ("signature".equals(MOTIFS[zn][m]) ? "signature_" + b.id : MOTIFS[zn][m]);
            int c = d.color()[zn];
            layer(pose, buf, light, path, BannerDesign.rgb(c, trim, t), 1.25f, 1f, z);
            if (d.shine() && metal(c)) {
                double s = Math.pow(Math.max(0, Math.sin(t * 2 * Math.PI / 3.0)), 8);
                if (s > 0.01) layer(pose, buf, light, path, 0xFFFFF0, 1.25f, (float) (0.45 * s), z);
            }
        }
        if ("fringe".equals(tailId)) layer(pose, buf, light, "tail/fringe_threads", BannerDesign.rgb(d.color()[TAIL], trim, t), 1f, 1f, z);
        int lv = be.level, fr = lv < 7 ? 0xFFFFFF : lv < 10 ? 0xC3CBD9 : 0xE9C25A;
        float k = lv < 7 ? 0.55f : 0.85f;
        int fc = 0;
        for (int sh = 16; sh >= 0; sh -= 8) {
            float a0 = ((cloth >> sh) & 255) * 0.85f, b0 = (fr >> sh) & 255;
            fc |= Math.min(255, Math.round(a0 + (b0 - a0) * k)) << sh;
        }
        layer(pose, buf, light, "frame/" + tailId, fc, 1f, 1f, z);
        layer(pose, buf, light, "pole/bar", lv >= 15 ? 0xE9C25A : 0xFFFFFF, lv >= 15 ? 1.1f : 1f, 1f, z);   // hampe dorée (★5)
        if (lv > 10) layer(pose, buf, light, "fixed/renown" + Math.min(5, lv - 10), 0xE9C25A, 1.2f, 1f, z);   // étoiles de Renommée
        int pole = d.motif()[POLE];
        if (pole > 0 && pole < MOTIFS[POLE].length) layer(pose, buf, light, "pole/" + MOTIFS[POLE][pole], BannerDesign.rgb(d.color()[POLE], trim, t), 1.25f, 1f, z);
        // Emblème (16 px de la toile, en (19, 39))
        ItemStack em = new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(b.emblem)));
        pose.pushPose();
        pose.translate((19 + 8 - 27) * PX, -(39 + 8) * PX, z[0] + 0.004f);
        pose.mulPose(Axis.YP.rotationDegrees(180));   // FIXED regarde vers -z (comme dans un cadre)
        pose.scale(32 * PX, 32 * PX, 0.02f);          // FIXED réduit de moitié
        Minecraft.getInstance().getItemRenderer().renderStatic(em, ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buf, be.getLevel(), 0);
        pose.popPose();
    }

    /** Un calque : la toile entière (54 × 80 px) teintée, un peu devant le précédent. */
    private static void layer(PoseStack pose, MultiBufferSource buf, int light, String path, int rgb, float boost, float alpha, float[] z) {
        float r = Math.min(1f, ((rgb >> 16) & 255) / 255f * boost), g = Math.min(1f, ((rgb >> 8) & 255) / 255f * boost), bl = Math.min(1f, (rgb & 255) / 255f * boost);
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucent(tex(path)));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float x0 = -27 * PX, x1 = 27 * PX, y0 = 0, y1 = -80 * PX, zz = z[0];
        vert(vc, m, n, x0, y0, zz, r, g, bl, alpha, 0, 0, light);
        vert(vc, m, n, x0, y1, zz, r, g, bl, alpha, 0, 1, light);
        vert(vc, m, n, x1, y1, zz, r, g, bl, alpha, 1, 1, light);
        vert(vc, m, n, x1, y0, zz, r, g, bl, alpha, 1, 0, light);
        z[0] += 0.0015f;
    }

    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float z, float r, float g, float b, float a, float u, float v, int light) {
        vc.vertex(m, x, y, z).color(r, g, b, a).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 0, 1).endVertex();
    }

    @Override
    public int getViewDistance() { return 96; }
}
