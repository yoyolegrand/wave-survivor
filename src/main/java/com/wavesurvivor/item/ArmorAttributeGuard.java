package com.wavesurvivor.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — GARDE-FOU DES ATTRIBUTS DE NOS ARMURES (Séraphin, Séraphin déchu, Faille). Gardé par sécurité.
 * Vraie cause du bug des jambières sans stats : notre slot Curios caché « fusion » utilisait le validateur « curios:all », donc Curios
 * voyait TOUS les objets comme des curios ; or Apothic Curios se sert de l'emplacement LEGS comme emplacement factice et vide les
 * modificateurs LEGS de tout objet qui est un curio (removeFakeCurioAttributes) → toutes les jambières du pack perdaient leurs stats.
 * Corrigé dans data/wavesurvivor/curios/slots/fusion.json (« curios:tag »). Ici : si un autre mod vide encore les attributs d'une de nos
 * pièces, on reconstruit ceux de base depuis le matériau et, tout à la fin du calcul (priorité la plus basse), on remet ceux qui manquent.
 */
public final class ArmorAttributeGuard {

    private ArmorAttributeGuard() {}

    private static final Set<String> LOGGED = new HashSet<>();

    /** Identifiant stable du modificateur d'armure d'un emplacement (quand celui d'origine manque). */
    public static UUID armorId(ArmorItem.Type t) {
        return UUID.nameUUIDFromBytes(("wavesurvivor_armor_" + t.getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Attributs de base complets : ceux reçus, plus armure / robustesse / recul du matériau s'ils manquent. */
    public static Multimap<Attribute, AttributeModifier> withDefaults(ArmorItem item, Multimap<Attribute, AttributeModifier> base) {
        if (base.containsKey(Attributes.ARMOR)) return base;
        var b = ImmutableMultimap.<Attribute, AttributeModifier>builder();
        b.putAll(base);
        UUID id = armorId(item.getType());
        var mat = item.getMaterial();
        b.put(Attributes.ARMOR, new AttributeModifier(id, "Armor modifier", mat.getDefenseForType(item.getType()), AttributeModifier.Operation.ADDITION));
        if (mat.getToughness() > 0)
            b.put(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(id, "Armor toughness", mat.getToughness(), AttributeModifier.Operation.ADDITION));
        if (mat.getKnockbackResistance() > 0)
            b.put(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(id, "Armor knockback resistance", mat.getKnockbackResistance(), AttributeModifier.Operation.ADDITION));
        log(item, "base");
        return b.build();
    }

    private static boolean ours(Object it) {
        return it instanceof SeraphArmorItem || it instanceof FallenSeraphArmorItem || it instanceof RiftArmorItem;
    }

    /** Tout à la fin : si un autre mod a retiré les attributs de la pièce sur son emplacement, on remet les nôtres. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttributes(ItemAttributeModifierEvent e) {
        ItemStack st = e.getItemStack();
        if (!(st.getItem() instanceof ArmorItem a) || !ours(a)) return;
        EquipmentSlot slot = e.getSlotType();
        if (slot != a.getType().getSlot() || e.getModifiers().containsKey(Attributes.ARMOR)) return;
        Multimap<Attribute, AttributeModifier> full = a.getAttributeModifiers(slot, st);
        for (Map.Entry<Attribute, AttributeModifier> en : full.entries())
            if (!e.getModifiers().containsEntry(en.getKey(), en.getValue())) e.addModifier(en.getKey(), en.getValue());
        log(a, "event");
    }

    private static void log(ArmorItem a, String where) {
        String k = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(a) + "/" + where;
        if (LOGGED.add(k))
            WaveSurvivorMod.LOGGER.warn("[Armure] Attributs de {} absents ({}) : rétablis par Wave Survivor (un autre mod les retirait).",
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(a), where.equals("base") ? "valeurs par défaut vides" : "retirés après calcul");
    }
}
