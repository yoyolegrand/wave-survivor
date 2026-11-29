package com.wavesurvivor.fusion;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 2.2 — RELIQUE FUSIONNÉE ({@code wavesurvivor:fused_relic}) : garde les deux reliques d'origine en NBT
 * ({@code WSFusion { shape, colours, slot }}). Forme de la 1re, couleurs de la 2e (recoloration côté client), effets des deux
 * (appliqués par le slot Curios caché {@code wavesurvivor:fusion}, voir {@link FusionCurios}). Ne se fusionne plus ; se sépare à
 * l'Astrolabe de fusion.
 */
public class FusedRelic extends Item {

    public static final String TAG = "WSFusion";

    public FusedRelic(Properties props) { super(props.stacksTo(1).rarity(Rarity.EPIC)); }

    // ─── NBT ───

    public static ItemStack create(Item fusedItem, ItemStack shape, ItemStack colours, String slot) {
        ItemStack st = new ItemStack(fusedItem);
        CompoundTag f = new CompoundTag();
        f.put("shape", shape.copyWithCount(1).save(new CompoundTag()));
        f.put("colours", colours.copyWithCount(1).save(new CompoundTag()));
        f.putString("slot", slot == null ? "" : slot);
        st.getOrCreateTag().put(TAG, f);
        return st;
    }

    private static CompoundTag data(ItemStack st) {
        return st.getTag() != null && st.getTag().contains(TAG) ? st.getTag().getCompound(TAG) : null;
    }

    public static boolean isFused(ItemStack st) { return st.getItem() instanceof FusedRelic && data(st) != null; }

    public static ItemStack shape(ItemStack st) {
        CompoundTag d = data(st);
        return d == null ? ItemStack.EMPTY : ItemStack.of(d.getCompound("shape"));
    }

    public static ItemStack colours(ItemStack st) {
        CompoundTag d = data(st);
        return d == null ? ItemStack.EMPTY : ItemStack.of(d.getCompound("colours"));
    }

    public static String slot(ItemStack st) {
        CompoundTag d = data(st);
        return d == null ? "" : d.getString("slot");
    }

    /** Remet à jour une composante (son état a évolué dans le slot caché : charges, recharges…). */
    public static void setComponent(ItemStack st, boolean shape, ItemStack comp) {
        CompoundTag d = data(st);
        if (d != null) d.put(shape ? "shape" : "colours", comp.copyWithCount(1).save(new CompoundTag()));
    }

    // ─── Affichage ───

    @Override
    public Component getName(ItemStack st) {
        ItemStack a = shape(st), b = colours(st);
        if (a.isEmpty() || b.isEmpty()) return super.getName(st);
        return Component.literal(fusedName(a.getHoverName().getString(), b.getHoverName().getString())).withStyle(ChatFormatting.LIGHT_PURPLE);
    }

    // ─── Nom fusionné ───

    private static final java.util.regex.Pattern OF = java.util.regex.Pattern.compile("(?i)^(.+?)\\s+(of|de|du|des)\\s+(.+)$");

    /** Nom découpé : objet (« Ring »), liaison (« of »), qualificatif (« Salted Depths »), forme « X of Y » ou « Y X ». */
    private record Parts(String head, String link, String qual, boolean of) {}

    private static Parts parse(String n) {
        n = n.replaceAll("§.", "").trim();
        var m = OF.matcher(n);
        if (m.matches()) return new Parts(m.group(1), m.group(2), m.group(3), true);
        int sp = n.lastIndexOf(' ');
        return sp < 0 ? new Parts(n, "", "", false) : new Parts(n.substring(sp + 1), "", n.substring(0, sp), false);
    }

    /** Mot distinctif : dernier mot, sans « 's », dernière partie d'un mot composé (« Elytra-Jetpack » → « Jetpack »). */
    private static String core(String s) {
        String w = s.trim();
        int sp = w.lastIndexOf(' ');
        if (sp >= 0) w = w.substring(sp + 1);
        w = w.replaceAll("['’]s$", "");
        int dash = w.lastIndexOf('-');
        if (dash > 0 && dash < w.length() - 1) w = w.substring(dash + 1);
        return w;
    }

    private static boolean vowel(char c) { return "aeiouyAEIOUYéèêàâîôû".indexOf(c) >= 0; }

    /** Mot-valise : début du 1er mot (jusqu'à sa 1re syllabe) + fin du 2e (« Hydrocharge » + « Cryostorm » → « Hydrostorm »). */
    private static String portmanteau(String w1, String w2) {
        int i = -1, j = -1;
        for (int k = 3; k < w1.length() - 1; k++) if (vowel(w1.charAt(k - 1)) && !vowel(w1.charAt(k))) { i = k; break; }
        for (int k = 2; k < w2.length() - 2; k++) if (vowel(w2.charAt(k - 1)) && !vowel(w2.charAt(k))) { j = k; break; }
        if (i < 0 || j < 0) return null;
        String suf = w2.substring(j);
        boolean hasVowel = false;
        for (char c : suf.toCharArray()) if (vowel(c)) { hasVowel = true; break; }
        if (suf.length() < 4 || !hasVowel) return null;   // « Poi » + « pths » : refusé
        return w1.substring(0, i) + suf.toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Nom de la relique fusionnée : la 1re relique (la forme) garde son objet et sa construction, la 2e (les couleurs) lui prête
     * son mot distinctif.
     * <ul>
     *   <li>« X of A B » : le dernier mot du qualificatif est remplacé — Ring Of Salted Depths + Guided Currents Ring →
     *       Ring Of Salted Currents ; Sigil of the Spider Sorcerer + Conjurer's Talisman → Sigil of the Spider Conjurer ;</li>
     *   <li>« A X » (un seul mot devant l'objet) : mot-valise — Hydrocharge Bracelet + Cryostorm Bracelet → Hydrostorm Bracelet ;</li>
     *   <li>« A B X » : le premier mot est remplacé — Pocket Black Hole + Elytra-Jetpack Component → Jetpack Black Hole ;
     *       Bottled Fairy Dust + Champion Belt → Champion Fairy Dust ;</li>
     *   <li>repli (mots identiques, nom impossible) : « A + B ».</li>
     * </ul>
     */
    public static String fusedName(String a, String b) {
        Parts p = parse(a), q = parse(b);
        String last = core(!q.qual().isEmpty() ? q.qual() : q.head());                 // « Guided Currents » → « Currents »
        String first = core(!q.qual().isEmpty() ? q.qual().split(" ")[0] : q.head());  // « Guided Currents » → « Guided »
        String fallback = a.replaceAll("§.", "").trim() + " + " + b.replaceAll("§.", "").trim();
        String low = (a + " " + p.head()).toLowerCase(java.util.Locale.ROOT);
        if (last.isEmpty() || low.contains(last.toLowerCase(java.util.Locale.ROOT))) return fallback;
        String of = WSLang.t("fusion.name.of"), and = WSLang.t("fusion.name.and");
        String out;
        if (p.of()) {
            String[] w = p.qual().split(" ");
            if (w.length == 1) out = p.head() + " " + p.link() + " " + w[0] + " " + and + " " + last;   // Ring of Recovery and Mana
            else {
                w[w.length - 1] = last;                                                                // Ring Of Salted Currents
                out = p.head() + " " + p.link() + " " + String.join(" ", w);
            }
        } else if (p.qual().isEmpty()) {
            out = last + " " + p.head();
        } else {
            String[] w = p.qual().split(" ");
            if (w.length == 1) {
                String pm = portmanteau(w[0], last);                                                   // Hydrostorm Bracelet
                out = pm != null ? pm + " " + p.head() : w[0] + " " + p.head() + " " + of + " " + last; // Poisonward Ring of Depths
            } else {
                w[0] = low.contains(first.toLowerCase(java.util.Locale.ROOT)) ? last : first;          // Salted Currents Ring
                out = String.join(" ", w) + " " + p.head();
            }
        }
        return out.equalsIgnoreCase(a) ? fallback : out;
    }

    @Override
    public boolean isFoil(ItemStack st) { return false; }

    @Override
    public void appendHoverText(ItemStack st, Level level, List<Component> tip, TooltipFlag flag) {
        ItemStack a = shape(st), b = colours(st);
        tip.add(Component.literal(WSLang.t("fusion.tip.slot", slotName(slot(st)))).withStyle(ChatFormatting.GOLD));
        component(a, slot(st), level, tip, flag, ChatFormatting.AQUA);
        component(b, slot(st), level, tip, flag, ChatFormatting.LIGHT_PURPLE);
        tip.add(Component.literal(WSLang.t("fusion.tip.unique")).withStyle(ChatFormatting.DARK_GRAY));
        tip.add(Component.literal(WSLang.t("fusion.tip.separable")).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void component(ItemStack c, String slot, Level level, List<Component> tip, TooltipFlag flag, ChatFormatting col) {
        if (c.isEmpty()) return;
        tip.add(Component.literal("◆ ").withStyle(col).append(c.getHoverName().copy().withStyle(col)));
        List<Component> sub = new ArrayList<>();
        if (FusionRules.curios()) sub.addAll(FusionCurios.describe(c, slot, null));   // ce que la relique donnait (attributs)
        // Description complète (y compris le texte ajouté par son mod à l'affichage : passifs, effets spéciaux…)
        List<Component> desc = level != null && level.isClientSide
                ? net.minecraftforge.fml.DistExecutor.unsafeCallWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                        () -> () -> com.wavesurvivor.client.FusedRelicTooltip.componentLines(c, flag))
                : null;
        if (desc != null) sub.addAll(desc);
        else try { c.getItem().appendHoverText(c, level, sub, flag); } catch (Exception ignored) { }
        for (Component line : sub) tip.add(Component.literal("  ").append(line.copy().withStyle(s -> s.getColor() == null ? s.withColor(col) : s)));
    }

    /** Nom affiché d'un slot Curios (« Ring », « Necklace »…). */
    public static String slotName(String id) {
        if (id == null || id.isEmpty()) return "?";
        String key = "curios.identifier." + id;
        String t = Component.translatable(key).getString();
        return t.equals(key) ? Character.toUpperCase(id.charAt(0)) + id.substring(1) : t;
    }

    /** Rendu sur mesure (forme de la 1re relique, palette de la 2e). */
    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return com.wavesurvivor.client.FusedRelicRenderer.get();
            }
        });
    }
}
