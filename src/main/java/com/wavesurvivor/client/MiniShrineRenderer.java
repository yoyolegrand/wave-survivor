package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wavesurvivor.shrine.MiniShrineBlock;
import com.wavesurvivor.shrine.MiniShrineBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.2 — Rendu de la STATUE MINIATURE DU SÉRAPHIN : le modèle du Sanctuaire réduit à {@link #SCALE},
 * texture de l'étape pure (bénie) ou corrompue (souillée).
 */
@OnlyIn(Dist.CLIENT)
public class MiniShrineRenderer implements BlockEntityRenderer<MiniShrineBlockEntity> {

    /** Échelle du modèle (la grande statue fait ~5 blocs : la miniature environ 2). */
    public static final float SCALE = 0.4f;

    private static final ResourceLocation TEX_PURE = new ResourceLocation("wavesurvivor", "textures/block/seraph_shrine/stage0.png");
    private static final ResourceLocation GLOW_PURE = new ResourceLocation("wavesurvivor", "textures/block/seraph_shrine/stage0_glow.png");
    private static final ResourceLocation TEX_CORRUPT = new ResourceLocation("wavesurvivor", "textures/block/seraph_shrine/stage4.png");
    private static final ResourceLocation GLOW_CORRUPT = new ResourceLocation("wavesurvivor", "textures/block/seraph_shrine/stage4_glow.png");

    private final SeraphShrineModel model;

    public MiniShrineRenderer(BlockEntityRendererProvider.Context ctx) {
        this.model = new SeraphShrineModel(ctx.bakeLayer(SeraphShrineModel.MODEL_LAYER));
    }

    @Override
    public void render(MiniShrineBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean corrupt = be.camp() == 2;
        int stage = corrupt ? 4 : 0;
        float time = (be.getLevel() != null ? be.getLevel().getGameTime() : 0) + partialTick;
        model.setupAnim(time, stage);
        pose.pushPose();
        pose.translate(0.5, 1.5 * SCALE, 0.5);
        float yaw = be.getBlockState().getValue(MiniShrineBlock.FACING).toYRot();
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        pose.scale(-SCALE, -SCALE, SCALE);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutout(corrupt ? TEX_CORRUPT : TEX_PURE)), light, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(corrupt ? GLOW_CORRUPT : GLOW_PURE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(MiniShrineBlockEntity be) {
        return true;
    }
}
