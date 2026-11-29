package com.wavesurvivor.mixin;

import com.wavesurvivor.client.ui.GuiScaleLock;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 2.2 — Client : dans Minecraft.resizeDisplay (m_5741_), l'échelle passée à Window.setGuiScale (m_85378_) est imposée à 2 tant qu'un
 * écran de Wave Survivor est ouvert (voir GuiScaleLock). Cibles en noms SRG, remap = false (voir StairBlockMixin).
 */
@Mixin(value = Minecraft.class, remap = false)
public abstract class MinecraftGuiScaleMixin {

    @ModifyArg(method = "m_5741_", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;m_85378_(D)V"), index = 0)
    private double ws$lockGuiScale(double scale) {
        return GuiScaleLock.adjust(scale);
    }
}
