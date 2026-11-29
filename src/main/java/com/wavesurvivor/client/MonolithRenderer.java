package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.altar.AltarBlock;
import com.wavesurvivor.altar.AltarBlockEntity;
import com.wavesurvivor.altar.AltarColors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.model.data.ModelData;

/**
 * 2.2 — Rendu du Monolithe runique (remplace le livre flottant). La roche vient du blockstate (modèle OBJ) ;
 * ce BER dessine les cristaux, les fissures et la rune, teintés selon la couleur et l'état du lien :
 *   vierge : cristaux sombres, lumière du monde · relié : cristaux plus clairs, pleine lumière ·
 *   actif  : cristaux pleine intensité + fissures et rune lumineuses qui pulsent doucement.
 */
@OnlyIn(Dist.CLIENT)
public class MonolithRenderer implements BlockEntityRenderer<AltarBlockEntity> {

    public static final ResourceLocation CRYSTALS = new ResourceLocation(WaveSurvivorMod.MODID, "block/monolith_crystals");
    public static final ResourceLocation GLOW = new ResourceLocation(WaveSurvivorMod.MODID, "block/monolith_glow");
    public static final ResourceLocation RUNE = new ResourceLocation(WaveSurvivorMod.MODID, "block/monolith_rune");

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final RandomSource RAND = RandomSource.create();

    public MonolithRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(AltarBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof AltarBlock)) return;
        AltarBlock.Link link = state.hasProperty(AltarBlock.LINK) ? state.getValue(AltarBlock.LINK) : AltarBlock.Link.FREE;
        DyeColor dye = state.hasProperty(AltarBlock.COLOR) ? state.getValue(AltarBlock.COLOR) : DyeColor.PURPLE;
        Direction facing = state.hasProperty(AltarBlock.FACING) ? state.getValue(AltarBlock.FACING) : Direction.SOUTH;
        int rgb = AltarColors.rgb(dye);

        var models = Minecraft.getInstance().getModelManager();
        VertexConsumer vc = buffers.getBuffer(RenderType.cutout());

        pose.pushPose();
        // Même rotation que le blockstate (sud 0, ouest 90, nord 180, est 270) autour de (0.5, 0, 0.5)
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-yRot(facing)));
        pose.translate(-0.5, 0, -0.5);

        float[] crystal = mix(rgb, 0.25f);
        float k = switch (link) { case FREE -> 0.55f; case BOUND -> 0.70f; case ACTIVE -> 1f; };
        draw(pose, vc, models.getModel(CRYSTALS), crystal[0] * k, crystal[1] * k, crystal[2] * k,
                link == AltarBlock.Link.FREE ? light : FULL_BRIGHT);

        // Fissures + rune : toujours visibles (le dessin du monolithe), de plus en plus vives selon le lien.
        //   vierge : faible, lumière du monde · relié : moyen, pleine lumière · actif : plein, pleine lumière, pulsation
        float[] glow = mix(rgb, 0f);
        float[] rune = mix(rgb, 0.45f);
        float g = switch (link) {
            case FREE -> 0.30f;
            case BOUND -> 0.55f;
            case ACTIVE -> 0.85f + 0.15f * (float) Math.sin((be.time + pt) / 10f);
        };
        int gl = link == AltarBlock.Link.FREE ? light : FULL_BRIGHT;
        draw(pose, vc, models.getModel(GLOW), glow[0] * g, glow[1] * g, glow[2] * g, gl);
        draw(pose, vc, models.getModel(RUNE), rune[0] * g, rune[1] * g, rune[2] * g, gl);
        pose.popPose();
    }

    private static int yRot(Direction f) {
        return switch (f) { case WEST -> 90; case NORTH -> 180; case EAST -> 270; default -> 0; };
    }

    /** Couleur mélangée avec du blanc (t = part de blanc), en flottants 0..1. */
    private static float[] mix(int rgb, float t) {
        float r = ((rgb >> 16) & 0xFF) / 255f, g = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        return new float[]{r + (1 - r) * t, g + (1 - g) * t, b + (1 - b) * t};
    }

    /** Dessine toutes les faces du modèle avec une teinte imposée (les OBJ n'ont pas d'index de teinte). */
    private static void draw(PoseStack pose, VertexConsumer vc, BakedModel model, float r, float g, float b, int light) {
        if (model == null) return;
        PoseStack.Pose last = pose.last();
        for (Direction d : Direction.values())
            for (BakedQuad q : model.getQuads(null, d, RAND, ModelData.EMPTY, null))
                vc.putBulkData(last, q, r, g, b, light, OverlayTexture.NO_OVERLAY);
        for (BakedQuad q : model.getQuads(null, null, RAND, ModelData.EMPTY, null))
            vc.putBulkData(last, q, r, g, b, light, OverlayTexture.NO_OVERLAY);
    }

    @Override
    public boolean shouldRenderOffScreen(AltarBlockEntity be) {
        return true;
    }
}
