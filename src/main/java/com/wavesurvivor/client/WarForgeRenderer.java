package com.wavesurvivor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.wavesurvivor.warforge.WarForgeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.2 — Rendu de la FORGE DE GUERRE : l'arme posée flotte au-dessus de l'enclume.
 * HOLD : balancement et rotation lente · FORGING : posée sur l'enclume, tremblement aux coups, pleine lumière ·
 * RESULT : remonte en tournant vite, puis redescend.
 */
@OnlyIn(Dist.CLIENT)
public class WarForgeRenderer implements BlockEntityRenderer<WarForgeBlockEntity> {

    public WarForgeRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(WarForgeBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        ItemStack st = be.display();
        if (st.isEmpty() || be.getLevel() == null) return;
        float now = be.getLevel().getGameTime() + pt;
        float t = now - be.phaseStart();
        double y = 1.3;
        float spin = now * 2f;
        int lt = light;
        switch (be.phase()) {
            case WarForgeBlockEntity.FORGING -> {
                y = 1.27;
                spin = 90;   // à plat sur l'enclume
                lt = LightTexture.FULL_BRIGHT;
                for (int h : new int[]{6, 16, 26}) if (t >= h && t < h + 3) y += 0.04 * Math.sin((t - h) * 6);   // tremblement au coup
            }
            case WarForgeBlockEntity.RESULT -> {
                float k = Math.min(1f, t / 10f), back = Math.max(0f, (t - 28) / 12f);
                y = 1.3 + 0.4 * k - 0.4 * Math.min(1f, back);
                spin = now * 14f;
                lt = LightTexture.FULL_BRIGHT;
            }
            default -> y = 1.3 + 0.1 * Math.sin(now * 0.08);
        }
        pose.pushPose();
        pose.translate(0.5, y, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        if (be.phase() == WarForgeBlockEntity.FORGING) pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(0.6f, 0.6f, 0.6f);
        Minecraft.getInstance().getItemRenderer().renderStatic(st, ItemDisplayContext.FIXED, lt, OverlayTexture.NO_OVERLAY, pose, buf, be.getLevel(), 0);
        pose.popPose();
    }
}
