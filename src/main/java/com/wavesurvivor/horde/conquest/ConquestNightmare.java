package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.2 — Conquête en CAUCHEMAR : pas de régénération naturelle (celle de la barre de faim). Les soins restent possibles :
 * potions, pommes dorées, bandages, sorts de soin (Mage), Croisé, bénédictions… Seul le soin appelé par la faim est annulé.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestNightmare {

    private ConquestNightmare() {}

    private static final StackWalker WALKER = StackWalker.getInstance();

    @SubscribeEvent
    public static void onHeal(LivingHealEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || ConquestManager.phase() != ConquestManager.Phase.RUN
                || ConquestManager.difficulty != com.wavesurvivor.horde.difficulty.Difficulty.NIGHTMARE || !ConquestManager.inDim(p)) return;
        boolean fromFood = WALKER.walk(s -> s.limit(24).anyMatch(f -> f.getClassName().equals(net.minecraft.world.food.FoodData.class.getName())));
        if (fromFood) e.setCanceled(true);
    }
}
