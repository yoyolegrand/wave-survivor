package com.wavesurvivor.fusion;

import com.wavesurvivor.registry.ModItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

/**
 * 2.2 — Règles de l'Astrolabe de fusion, communes au serveur (validation) et au client (gemmes de contrôle de l'écran).
 * Tout appel à Curios passe par {@link FusionCurios}, jamais chargée si Curios est absent.
 */
public final class FusionRules {

    private FusionRules() {}

    public static boolean curios() { return ModList.get().isLoaded("curios"); }

    /** Une relique Curios (au moins un slot) ? */
    public static boolean isRelic(ItemStack st, boolean client) {
        return !st.isEmpty() && curios() && !FusionCurios.slots(st, client).isEmpty();
    }

    /** Slot commun (contrôle « Same slot »), ou null. */
    public static String sameSlot(ItemStack a, ItemStack b, boolean client) {
        if (a.isEmpty() || b.isEmpty() || !curios()) return null;
        return FusionCurios.commonSlot(a, b, client);
    }

    /** Contrôle « Different relics ». */
    public static boolean different(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !b.isEmpty() && BuiltInRegistries.ITEM.getKey(a.getItem()) != null
                && !BuiltInRegistries.ITEM.getKey(a.getItem()).equals(BuiltInRegistries.ITEM.getKey(b.getItem()));
    }

    /** Contrôle « Never fused » (ni l'une ni l'autre n'est une relique fusionnée ou de Wave Survivor). */
    public static boolean neverFused(ItemStack a, ItemStack b) {
        return !a.isEmpty() && !b.isEmpty() && !FusedRelic.isFused(a) && !FusedRelic.isFused(b);
    }

    public static boolean isCatalyst(ItemStack st) { return st.is(ModItems.FUSION_CATALYST.get()); }
}
