package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.2 — Le Mage de la Conquête et Iron's Spells (facultatif, tout par réflexion) : livre de sorts d'apprenti avec les sorts déjà inscrits
 * et verrouillés, posé dans l'emplacement Curios « spellbook » ; parchemin de Soin ; attributs de mana ; mana rendu.
 * Sans Iron's, l'étendard du Mage n'est pas proposé.
 */
public final class ConquestIrons {

    private ConquestIrons() {}

    private static final String MOD = "irons_spellbooks";
    /** École → sort de départ (réglable plus tard dans l'éditeur). */
    public static final Map<String, String> SCHOOLS = new LinkedHashMap<>();

    static {
        SCHOOLS.put("fire", "firebolt");
        SCHOOLS.put("ice", "icicle");
        SCHOOLS.put("lightning", "electrocute");
        SCHOOLS.put("ender", "magic_missile");
        SCHOOLS.put("holy", "wisp");
        SCHOOLS.put("blood", "blood_needles");
        SCHOOLS.put("nature", "poison_arrow");
        SCHOOLS.put("evocation", "fang_strike");
    }

    private static Boolean ok;
    private static Method getSpell, get, initPreset, createScroll, getMagicData;

    public static boolean available() {
        if (ok != null) return ok;
        ok = false;
        if (!ModList.get().isLoaded(MOD)) return false;
        try {
            Class<?> reg = Class.forName("io.redspace.ironsspellbooks.api.registry.SpellRegistry");
            Class<?> spell = Class.forName("io.redspace.ironsspellbooks.api.spells.AbstractSpell");
            Class<?> cont = Class.forName("io.redspace.ironsspellbooks.api.spells.ISpellContainer");
            Class<?> preset = Class.forName("io.redspace.ironsspellbooks.api.spells.IPresetSpellContainer");
            Class<?> magic = Class.forName("io.redspace.ironsspellbooks.api.magic.MagicData");
            getSpell = reg.getMethod("getSpell", String.class);
            get = cont.getMethod("getOrCreate", ItemStack.class);
            initPreset = preset.getMethod("initializeSpellContainer", ItemStack.class);
            createScroll = cont.getMethod("createScrollContainer", spell, int.class, ItemStack.class);
            getMagicData = magic.getMethod("getPlayerMagicData", LivingEntity.class);
            ok = true;
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] API d'Iron's incompatible, Mage indisponible : {}", t.toString());
        }
        return ok;
    }

    public static List<String> schools() { return new ArrayList<>(SCHOOLS.keySet()); }

    private static Item item(String id) {
        Item it = BuiltInRegistries.ITEM.get(new ResourceLocation(MOD, id));
        return it == net.minecraft.world.item.Items.AIR ? null : it;
    }

    private static Object spell(String school) {
        String id = ConquestRules.mageSpell(school);
        try {
            return getSpell.invoke(null, id.contains(":") ? id : MOD + ":" + id);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Method find(Object o, String name, int params) {
        for (Method m : o.getClass().getMethods()) if (m.getName().equals(name) && m.getParameterCount() == params) return m;
        return null;
    }

    /**
     * Livre d'apprenti avec le sort de départ de chaque école (même école deux fois = sort niveau 2), sorts verrouillés.
     * Vide si Iron's est absent.
     */
    public static ItemStack spellbook(String school1, String school2) {
        if (!available()) return ItemStack.EMPTY;
        Item book = item("gold_spell_book");
        if (book == null) return ItemStack.EMPTY;
        ItemStack st = new ItemStack(book);
        try {
            if (initPreset.getDeclaringClass().isInstance(book)) initPreset.invoke(book, st);
            Object c = get.invoke(null, st);
            Method add = find(c, "addSpell", 4), save = find(c, "save", 1);
            if (add == null) return st;
            Object s1 = spell(school1);
            boolean same = school2 != null && school2.equals(school1);
            if (s1 != null) add.invoke(c, s1, same ? 2 : 1, false, st);   // 2.2 : non verrouillé (le Mage peut le retirer / l'améliorer)
            if (school2 != null && !same) {
                Object s2 = spell(school2);
                if (s2 != null) add.invoke(c, s2, 1, false, st);
            }
            if (save != null) save.invoke(c, st);
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Livre de sorts du Mage : {}", t.toString());
        }
        return st;
    }

    /** Parchemin du sort Soin, niveau 1 (utilisable une fois sans livre). */
    public static ItemStack healScroll() {
        if (!available()) return ItemStack.EMPTY;
        Item scroll = item("scroll");
        if (scroll == null) return ItemStack.EMPTY;
        ItemStack st = new ItemStack(scroll);
        try {
            Object heal = getSpell.invoke(null, MOD + ":heal");
            Object c = createScroll.invoke(null, heal, 1, st);
            Method save = find(c, "save", 1);
            if (save != null) save.invoke(c, st);
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Parchemin de soin : {}", t.toString());
        }
        return st;
    }

    /** Poids des raretés de sort (commun → légendaire) pour les parchemins trouvés dans la Conquête. */
    private static final int[] RARITY_WEIGHT = {50, 28, 14, 6, 2};

    /**
     * Parchemin d'un sort au hasard : rareté tirée au poids (commun fréquent, légendaire très rare), puis un sort et un niveau de cette
     * rareté. Vide si Iron's est absent.
     */
    public static ItemStack randomScroll(java.util.Random rng) {
        if (!available()) return ItemStack.EMPTY;
        Item scroll = item("scroll");
        if (scroll == null) return ItemStack.EMPTY;
        try {
            int total = 0;
            for (int w : RARITY_WEIGHT) total += w;
            int r = rng.nextInt(total), want = 0;
            for (int i = 0; i < RARITY_WEIGHT.length; i++) { r -= RARITY_WEIGHT[i]; if (r < 0) { want = i; break; } }
            List<Object[]> cand = new ArrayList<>();
            for (int tries = want; tries >= 0 && cand.isEmpty(); tries--) {   // aucune de cette rareté : la rareté du dessous
                for (String id : com.wavesurvivor.compat.IronsSpells.spellIds()) {
                    Object sp = getSpell.invoke(null, id);
                    if (sp == null) continue;
                    Method min = find(sp, "getMinLevel", 0), max = find(sp, "getMaxLevel", 0), rar = find(sp, "getRarity", 1);
                    if (min == null || max == null || rar == null) continue;
                    int lo = (int) min.invoke(sp), hi = (int) max.invoke(sp);
                    for (int lv = lo; lv <= hi; lv++) if (((Enum<?>) rar.invoke(sp, lv)).ordinal() == tries) cand.add(new Object[]{sp, lv});
                }
            }
            if (cand.isEmpty()) return ItemStack.EMPTY;
            Object[] pick = cand.get(rng.nextInt(cand.size()));
            ItemStack st = new ItemStack(scroll);
            Object c = createScroll.invoke(null, pick[0], (int) pick[1], st);
            Method save = find(c, "save", 1);
            if (save != null) save.invoke(c, st);
            return st;
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Parchemin au hasard : {}", t.toString());
            return ItemStack.EMPTY;
        }
    }

    /** Rareté (0 commun … 4 légendaire) d'un parchemin d'Iron's, ou 0. */
    public static int scrollRarity(ItemStack st) {
        if (!available() || st.isEmpty()) return 0;
        try {
            Object c = get.invoke(null, st);
            Method all = find(c, "getAllSpells", 0);
            if (all == null) return 0;
            Object arr = all.invoke(c);
            if (arr == null || java.lang.reflect.Array.getLength(arr) == 0) return 0;
            Object slot = java.lang.reflect.Array.get(arr, 0);
            Method gs = find(slot, "getSpell", 0), gl = find(slot, "getLevel", 0);
            Object sp = gs.invoke(slot);
            Method rar = find(sp, "getRarity", 1);
            return ((Enum<?>) rar.invoke(sp, (int) gl.invoke(slot))).ordinal();
        } catch (Throwable t) {
            return 0;
        }
    }

    /** Potion de mana d'Iron's. */
    public static ItemStack manaPotion(int n) {
        if (!available()) return ItemStack.EMPTY;
        return ConquestLoot.stack("minecraft:potion{Potion:\"irons_spellbooks:instant_mana_one\"}", n);
    }

    /** Attribut d'Iron's (max_mana, mana_regen, spell_power, cooldown_reduction, cast_time_reduction, spell_resist). */
    public static Attribute attribute(String id) {
        if (!ModList.get().isLoaded(MOD)) return null;
        return BuiltInRegistries.ATTRIBUTE.get(new ResourceLocation(MOD, id));
    }

    /** Rend du mana (Siphon, Arcanes libres). */
    public static void addMana(ServerPlayer p, float amount) {
        if (!available()) return;
        try {
            Object md = getMagicData.invoke(null, p);
            Method add = find(md, "addMana", 1);
            if (add != null) add.invoke(md, amount);
        } catch (Throwable ignored) { }
    }

    /** 2.2 — Mana actuel (0 sans Iron's). */
    public static float mana(ServerPlayer p) {
        if (!available()) return 0;
        try {
            Object md = getMagicData.invoke(null, p);
            Method m = find(md, "getMana", 0);
            return m == null ? 0 : ((Number) m.invoke(md)).floatValue();
        } catch (Throwable t) {
            return 0;
        }
    }

    /** 2.2 — Remet à zéro toutes les recharges de sorts (Tisseur III). */
    public static void clearCooldowns(ServerPlayer p) {
        if (!available()) return;
        try {
            Object md = getMagicData.invoke(null, p);
            Method gc = find(md, "getPlayerCooldowns", 0);
            if (gc == null) return;
            Object cds = gc.invoke(md);
            Method cl = find(cds, "clearCooldowns", 0);
            if (cl != null) cl.invoke(cds);
            Method sync = find(cds, "syncToPlayer", 1);
            if (sync != null) sync.invoke(cds, p);
        } catch (Throwable ignored) { }
    }

    /** Pose le livre dans l'emplacement Curios « spellbook » (vide à l'entrée) ; sinon dans l'inventaire. */
    public static void equipBook(ServerPlayer p, ItemStack book) {
        if (book.isEmpty()) return;
        try {
            if (ModList.get().isLoaded("curios")) {
                Class<?> api = Class.forName("top.theillusivec4.curios.api.CuriosApi");
                Object lazy = api.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, p);
                java.util.Optional<?> h = (java.util.Optional<?>) lazy.getClass().getMethod("resolve").invoke(lazy);
                if (h.isPresent()) {
                    Object handler = h.get();
                    Method gsh = find(handler, "getStacksHandler", 1);
                    java.util.Optional<?> sh = gsh == null ? java.util.Optional.empty() : (java.util.Optional<?>) gsh.invoke(handler, "spellbook");
                    if (sh.isPresent()) {
                        Object stacks = find(sh.get(), "getStacks", 0).invoke(sh.get());
                        if (stacks instanceof net.minecraftforge.items.IItemHandlerModifiable m && m.getSlots() > 0 && m.getStackInSlot(0).isEmpty()) {
                            m.setStackInSlot(0, book);
                            return;
                        }
                    }
                }
            }
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Emplacement Curios du livre : {}", t.toString());
        }
        if (!p.getInventory().add(book)) p.drop(book, false);
    }
}
