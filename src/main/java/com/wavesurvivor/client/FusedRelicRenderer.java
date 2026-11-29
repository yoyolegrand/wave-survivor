package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.wavesurvivor.fusion.FusedRelic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 2.2 — Rendu de la RELIQUE FUSIONNÉE : la forme de la relique 1 aux couleurs de la relique 2 ({@link FusionRecolor}), en image
 * plate dessinée des deux côtés. Si la recoloration est impossible (sprite introuvable), on dessine la relique 1 telle quelle.
 */
@OnlyIn(Dist.CLIENT)
public class FusedRelicRenderer extends BlockEntityWithoutLevelRenderer {

    private static FusedRelicRenderer instance;

    public static FusedRelicRenderer get() {
        if (instance == null) instance = new FusedRelicRenderer();
        return instance;
    }

    private FusedRelicRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack st, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        ItemStack shape = FusedRelic.shape(st), colours = FusedRelic.colours(st);
        if (shape.isEmpty()) return;
        ResourceLocation tex = colours.isEmpty() ? null : FusionRecolor.texture(shape, colours);
        if (tex == null) {   // repli : la relique 1
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            Minecraft.getInstance().getItemRenderer().renderStatic(shape, ItemDisplayContext.NONE, light, overlay, pose, buf, null, 0);
            pose.popPose();
            return;
        }
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(tex));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float z = 0.5f;
        quad(vc, m, n, z + 0.03f, light, overlay, 1);
        quad(vc, m, n, z - 0.03f, light, overlay, -1);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Matrix3f n, float z, int light, int overlay, int face) {
        float[][] v = face > 0 ? new float[][]{{0, 0, 0, 1}, {1, 0, 1, 1}, {1, 1, 1, 0}, {0, 1, 0, 0}}
                : new float[][]{{0, 1, 0, 0}, {1, 1, 1, 0}, {1, 0, 1, 1}, {0, 0, 0, 1}};
        for (float[] p : v)
            vc.vertex(m, p[0], p[1], z).color(255, 255, 255, 255).uv(p[2], p[3]).overlayCoords(overlay == 0 ? OverlayTexture.NO_OVERLAY : overlay)
                    .uv2(light).normal(n, 0, 0, face).endVertex();
    }
}
