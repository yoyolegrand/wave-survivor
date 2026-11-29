package com.wavesurvivor.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.ConquestBannerPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 2.2 — Touche d'étendard (réglable dans Contrôles › Wave Survivor, V par défaut) : dans la Conquête, ouvre l'écran des étendards avant
 * la partie, puis déclenche la maîtrise active de son étendard (Pluie de flèches, Arcanes libres, Cri de ralliement, Grand œuvre).
 */
public final class StandardKey {

    public static final KeyMapping KEY = new KeyMapping("key.wavesurvivor.standard", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.wavesurvivor");

    private StandardKey() {}

    @Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class StandardKeyRegistration {
        @SubscribeEvent
        public static void onKeys(RegisterKeyMappingsEvent e) { e.register(KEY); }
    }

    @Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class StandardKeyTicks {
        @SubscribeEvent
        public static void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick()) {
                if (mc.player != null && mc.screen == null && mc.player.level().dimension().location().toString().equals("wavesurvivor:conquest"))
                    NetworkHandler.CHANNEL.sendToServer(new ConquestBannerPackets.Key());
            }
        }
    }
}
