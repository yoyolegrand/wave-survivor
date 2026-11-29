package com.wavesurvivor.fusion;

import com.wavesurvivor.registry.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.event.CurioAttributeModifierEvent;
import top.theillusivec4.curios.api.event.CurioChangeEvent;
import top.theillusivec4.curios.api.event.CurioEquipEvent;
import top.theillusivec4.curios.api.event.CurioUnequipEvent;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 2.2 — SEULE classe qui touche à l'API Curios pour la fusion (chargée uniquement si Curios est présent, voir {@link FusionRules}).
 * <ul>
 *   <li>La relique fusionnée ne s'équipe que dans le slot commun enregistré ;</li>
 *   <li>SLOT FANTÔME {@code fusion} (caché, datapack) : les composantes des reliques fusionnées équipées y sont recopiées, Curios
 *       applique leurs effets et attributs ; impossible de les retirer, détruites à la mort (règle du slot) ; recalculé toutes les
 *       10 ticks et à chaque changement d'équipement (retrait, mort, reconnexion) ;</li>
 *   <li>l'état des copies (charges, recharges…) est réécrit dans la relique fusionnée pour ne pas se perdre.</li>
 * </ul>
 */
public final class FusionCurios {

    private FusionCurios() {}

    public static final String PHANTOM = "fusion";
    private static final String GENERIC = "curio";

    /** Mise en route (setup commun) : comportement Curios de la relique fusionnée + événements. */
    public static void init() {
        CuriosApi.registerCurio(ModItems.FUSED_RELIC.get(), new ICurioItem() {
            @Override
            public boolean canEquip(SlotContext ctx, ItemStack st) {
                String slot = FusedRelic.slot(st);
                return !PHANTOM.equals(ctx.identifier()) && (slot.isEmpty() || slot.equals(ctx.identifier()));
            }
        });
        MinecraftForge.EVENT_BUS.register(FusionCurios.class);
        com.wavesurvivor.WaveSurvivorMod.LOGGER.info("[Fusion] Intégration Curios active (slot caché « {} »).", PHANTOM);
    }

    /** Équipement : la relique fusionnée seulement dans son slot d'origine ; rien d'autre ne va dans le slot caché à la main. */
    @SubscribeEvent
    public static void onEquip(CurioEquipEvent e) {
        String id = e.getSlotContext().identifier();
        ItemStack st = e.getStack();
        if (FusedRelic.isFused(st)) {
            String slot = FusedRelic.slot(st);
            if (PHANTOM.equals(id) || (!slot.isEmpty() && !slot.equals(id))) e.setResult(Event.Result.DENY);
        }
    }

    /**
     * Attributs : la relique fusionnée porte ceux de SES DEUX composantes, calculés comme si chacune était dans le slot d'origine
     * (beaucoup de reliques ne donnent leurs bonus que dans « ring », « necklace »…) ; les copies du slot caché n'en donnent aucun
     * (sinon ils compteraient deux fois).
     */
    @SubscribeEvent
    public static void onAttributes(CurioAttributeModifierEvent e) {
        String id = e.getSlotContext().identifier();
        if (PHANTOM.equals(id)) { e.clearModifiers(); return; }
        ItemStack st = e.getItemStack();
        if (!FusedRelic.isFused(st)) return;
        String slot = FusedRelic.slot(st);
        if (!slot.isEmpty() && !slot.equals(id)) return;   // l'infobulle de Curios ne liste que le slot d'origine
        // Bonus des deux composantes ADDITIONNÉS par attribut et par opération : deux reliques du même mod réutilisent souvent le même
        // identifiant de modificateur (le second serait alors ignoré comme doublon) → un seul modificateur avec le total
        ItemStack[] comps = {FusedRelic.shape(st), FusedRelic.colours(st)};
        java.util.Map<String, Object[]> total = new java.util.LinkedHashMap<>();   // clé → {attribut, opération, somme}
        for (int i = 0; i < 2; i++) {
            if (comps[i].isEmpty()) continue;
            java.util.UUID u = java.util.UUID.nameUUIDFromBytes((e.getUuid() + "|ws_fusion|" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            try {
                for (var en : CuriosApi.getAttributeModifiers(e.getSlotContext(), u, comps[i]).entries()) {
                    var m = en.getValue();
                    String key = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE.getKey(en.getKey()) + "|" + m.getOperation().name();
                    Object[] t = total.computeIfAbsent(key, k -> new Object[]{en.getKey(), m.getOperation(), 0.0});
                    t[2] = (double) t[2] + m.getAmount();
                }
            } catch (Exception ex) {
                com.wavesurvivor.WaveSurvivorMod.LOGGER.debug("[Fusion] attributs de {} illisibles : {}", comps[i], ex.toString());
            }
        }
        for (var en : total.entrySet()) {
            Object[] t = en.getValue();
            java.util.UUID id2 = java.util.UUID.nameUUIDFromBytes((e.getUuid() + "|ws_fusion|" + en.getKey()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            e.addModifier((net.minecraft.world.entity.ai.attributes.Attribute) t[0], new net.minecraft.world.entity.ai.attributes.AttributeModifier(id2, "ws_fusion",
                    (double) t[2], (net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation) t[1]));
        }
    }

    /** 2.2 — Livre de sorts forgé à la Forge de guerre : ses bonus (mana, recharge, incantation, régénération, puissance) s'ajoutent. */
    @SubscribeEvent
    public static void onForgedBook(CurioAttributeModifierEvent e) {
        ItemStack st = e.getItemStack();
        if (PHANTOM.equals(e.getSlotContext().identifier()) || com.wavesurvivor.warforge.WarForge.kind(st) != com.wavesurvivor.warforge.WarForge.Kind.SPELLBOOK) return;
        var d = com.wavesurvivor.warforge.WarForge.data(st);
        for (String[] s : com.wavesurvivor.warforge.WarForge.BOOK_STATS) {
            double v = d.getDouble(s[0]);
            if (v == 0) continue;
            var attr = com.wavesurvivor.horde.conquest.ConquestIrons.attribute(s[1]);
            if (attr == null) continue;
            java.util.UUID u = java.util.UUID.nameUUIDFromBytes((e.getUuid() + "|ws_warforge|" + s[0]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            e.addModifier(attr, new net.minecraft.world.entity.ai.attributes.AttributeModifier(u, "ws_warforge_" + s[0], v,
                    "add".equals(s[2]) ? net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION
                            : net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    /** Titres « When worn as … : » de Curios (pour couper l'infobulle d'une composante avant sa section d'attributs). */
    public static java.util.Set<String> modifierHeaders() {
        java.util.Set<String> out = new HashSet<>();
        for (String id : CuriosApi.getSlots(true).keySet()) out.add("curios.modifiers." + id);
        out.add("curios.modifiers.curio");
        return out;
    }

    /** Lignes d'effets d'une composante (attributs qu'elle donne dans le slot {@code slot}) pour l'infobulle. */
    public static List<net.minecraft.network.chat.Component> describe(ItemStack comp, String slot, Player who) {
        List<net.minecraft.network.chat.Component> out = new ArrayList<>();
        if (comp.isEmpty()) return out;
        try {
            SlotContext ctx = new SlotContext(slot == null || slot.isEmpty() ? "curio" : slot, who, 0, false, true);
            var mods = CuriosApi.getAttributeModifiers(ctx, java.util.UUID.nameUUIDFromBytes("ws_fusion_tip".getBytes()), comp);
            for (var en : mods.entries()) {
                var m = en.getValue();
                double v = m.getAmount();
                String name = net.minecraft.network.chat.Component.translatable(en.getKey().getDescriptionId()).getString();
                String num;
                if (m.getOperation() == net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION)
                    num = (v >= 0 ? "+" : "") + (v == Math.rint(v) ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.2f", v));
                else num = (v >= 0 ? "+" : "") + Math.round(v * 100) + "%";
                out.add(net.minecraft.network.chat.Component.literal(num + " " + name));
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Slots Curios où une relique peut aller (sans le slot fantôme). */
    public static Set<String> slots(ItemStack st, boolean client) {
        Set<String> out = new HashSet<>(CuriosApi.getItemStackSlots(st, client).keySet());
        out.remove(PHANTOM);
        return out;
    }

    /** Slot commun aux deux reliques (le générique « curio » seulement s'il n'y a rien d'autre… et alors refusé), ou null. */
    public static String commonSlot(ItemStack a, ItemStack b, boolean client) {
        Set<String> sa = slots(a, client), sb = slots(b, client);
        sa.retainAll(sb);
        sa.remove(GENERIC);
        if (sa.isEmpty()) return null;
        List<String> l = new ArrayList<>(sa);
        l.sort(String::compareTo);
        return l.get(0);
    }

    // ─── Slot fantôme ───

    private record Comp(ItemStack fused, boolean shape) {}

    /** Recopie dans le slot fantôme les composantes de toutes les reliques fusionnées équipées (et rien d'autre). */
    public static void reconcile(Player p) {
        CuriosApi.getCuriosInventory(p).ifPresent(h -> {
            Optional<ICurioStacksHandler> ph = h.getStacksHandler(PHANTOM);
            if (ph.isEmpty()) return;
            List<Comp> want = new ArrayList<>();
            for (var e : h.getCurios().entrySet()) {
                if (PHANTOM.equals(e.getKey())) continue;
                IDynamicStackHandler s = e.getValue().getStacks();
                for (int i = 0; i < s.getSlots(); i++) {
                    ItemStack st = s.getStackInSlot(i);
                    if (!FusedRelic.isFused(st)) continue;
                    want.add(new Comp(st, true));
                    want.add(new Comp(st, false));
                }
            }
            IDynamicStackHandler stacks = ph.get().getStacks();
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack cur = stacks.getStackInSlot(i);
                if (i >= want.size()) {
                    if (!cur.isEmpty()) stacks.setStackInSlot(i, ItemStack.EMPTY);
                    continue;
                }
                Comp c = want.get(i);
                ItemStack target = c.shape() ? FusedRelic.shape(c.fused()) : FusedRelic.colours(c.fused());
                if (cur.isEmpty() || cur.getItem() != target.getItem()) stacks.setStackInSlot(i, target.copy());   // même relique : on la laisse vivre (charges…)
            }
        });
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 10 != 0) return;
        reconcile(p);
    }

    @SubscribeEvent
    public static void onChange(CurioChangeEvent e) {
        if (PHANTOM.equals(e.getIdentifier()) || !(e.getEntity() instanceof ServerPlayer p)) return;
        if (FusedRelic.isFused(e.getFrom()) || FusedRelic.isFused(e.getTo())) reconcile(p);
    }

    /** Les copies du slot fantôme ne se retirent pas à la main. */
    @SubscribeEvent
    public static void onUnequip(CurioUnequipEvent e) {
        if (PHANTOM.equals(e.getSlotContext().identifier())) e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) { reconcile(e.getEntity()); }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent e) { reconcile(e.getEntity()); }
}
