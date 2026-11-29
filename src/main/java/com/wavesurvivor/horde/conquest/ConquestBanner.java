package com.wavesurvivor.horde.conquest;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.2 — Les 7 étendards de la Conquête (§2 bis, §2 ter) : couleurs, emblème, condition de déblocage et kit selon le niveau de maîtrise
 * (niveau 2 : un objet utile de plus ; niveau 5 : kit amélioré). Chaque objet du kit porte la marque {@link #KIT_TAG} : il est retiré à la
 * sortie et ne rapporte jamais de PR. Pas de croix ni de symbole religieux (le Croisé porte un lion).
 */
public enum ConquestBanner {
    WARRIOR("warrior", 0xFFB3262E, 0xFFB8BEC6, "minecraft:shield", null, false),
    ARCHER("archer", 0xFF3F7A2E, 0xFF9A6A35, "minecraft:bow", null, true),
    MAGE("mage", 0xFF1C2A5C, 0xFFC9D2E3, "minecraft:enchanted_book", null, true),
    RAIDER("raider", 0xFF1E1E1E, 0xFFE07B1F, "minecraft:iron_axe", "fortress5", false),
    CRUSADER("crusader", 0xFFEDE8D8, 0xFFD9A93B, "minecraft:golden_sword", "warlord", true),
    ALCHEMIST("alchemist", 0xFF5B2D82, 0xFF63B33A, "minecraft:potion", "cursed", true),
    VETERAN("veteran", 0xFF6B6E72, 0xFFD9A93B, "minecraft:iron_helmet", "fortress15", false),
    /** 2.2 — Héraut : soutien au cor (sonneries de 8 s pour lui et l'équipe proche). */
    HERALD("herald", 0xFF1F6F78, 0xFFE0B040, "wavesurvivor:herald_horn", "fortress10", true);

    public static final String KIT_TAG = "ws_conquest_kit";

    public final String id;
    /** Couleur de l'étoffe et du motif (écran de choix). */
    public final int cloth, trim;
    /** Objet dessiné au centre de la bannière. */
    public final String emblem;
    /** Condition de déblocage (null = dès le départ). */
    public final String unlock;
    /** La maîtrise (niveau 10) se déclenche avec la touche d'étendard (sinon : passive). */
    public final boolean activeMastery;

    ConquestBanner(String id, int cloth, int trim, String emblem, String unlock, boolean activeMastery) {
        this.id = id;
        this.cloth = cloth;
        this.trim = trim;
        this.emblem = emblem;
        this.unlock = unlock;
        this.activeMastery = activeMastery;
    }

    public static ConquestBanner byId(String id) {
        for (ConquestBanner b : values()) if (b.id.equalsIgnoreCase(id)) return b;
        return WARRIOR;
    }

    private static ItemStack ench(ItemStack st, Enchantment e, int lv) {
        st.enchant(e, lv);
        return st;
    }

    private static ItemStack flask(int i) { return com.wavesurvivor.horde.kingdom.KingdomAlchemy.conquestFlask(i); }

    /** 2.2 — Fiole d'acide de l'Alchimiste : potion jetable de Dégâts instantanés I, nommée. */
    public static ItemStack acidVial(int n) {
        ItemStack st = net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION, n), net.minecraft.world.item.alchemy.Potions.HARMING);
        st.setHoverName(net.minecraft.network.chat.Component.translatable("item.wavesurvivor.acid_vial").withStyle(s -> s.withItalic(false)));
        return st;
    }

    /**
     * Le kit d'un niveau : objets, équipement porté (casque, plastron, jambières, bottes, main secondaire) et livre du Mage.
     * Fiche de l'éditeur pour ce niveau si elle existe, sinon le kit d'origine ; puis les objets ajoutés (« kitExtra »).
     */
    public Kit kit(int level, String school1, String school2) {
        com.google.gson.JsonObject e = ConquestRules.levelKit(this, level);
        Kit k = e != null ? fromEntry(e, school1, school2) : builtIn(level, school1, school2);
        List<ItemStack> inv = new ArrayList<>(k.items());
        inv.addAll(ConquestRules.kitExtra(this));   // objets ajoutés dans l'éditeur
        inv.removeIf(ItemStack::isEmpty);
        return new Kit(inv, k.head(), k.chest(), k.legs(), k.feet(), k.off(), k.book());
    }

    /** Kit d'une fiche de l'éditeur. */
    private Kit fromEntry(com.google.gson.JsonObject e, String school1, String school2) {
        List<ItemStack> inv = new ArrayList<>();
        if (e.has("items") && e.get("items").isJsonArray()) for (var el : e.getAsJsonArray("items")) {
            if (!el.isJsonObject()) continue;
            var o = el.getAsJsonObject();
            String id = o.has("item") ? o.get("item").getAsString() : "";
            int n = o.has("count") ? o.get("count").getAsInt() : 1;
            ItemStack st = ConquestRules.kitStack(id, n);
            if (!st.isEmpty()) inv.add(st);
        }
        int sb = e.has("spellbook") ? e.get("spellbook").getAsInt() : 0;
        ItemStack book = sb > 0 ? ConquestIrons.spellbook(school1, sb >= 2 ? school2 : null) : ItemStack.EMPTY;
        return new Kit(inv, slot(e, "head"), slot(e, "chest"), slot(e, "legs"), slot(e, "feet"), slot(e, "off"), book);
    }

    private static ItemStack slot(com.google.gson.JsonObject e, String key) {
        return e.has(key) && e.get(key).isJsonPrimitive() ? ConquestRules.kitStack(e.get(key).getAsString(), 1) : ItemStack.EMPTY;
    }

    /** Kit d'origine d'un niveau, écrit comme une fiche de l'éditeur (bouton « Charger les kits d'origine »). */
    public com.google.gson.JsonObject builtInJson(int level) {
        Kit k = builtIn(level, "fire", "ice");
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        String[] keys = {"head", "chest", "legs", "feet", "off"};
        ItemStack[] st = {k.head(), k.chest(), k.legs(), k.feet(), k.off()};
        for (int i = 0; i < keys.length; i++) if (!st[i].isEmpty()) o.addProperty(keys[i], com.wavesurvivor.horde.loot.LootItems.idOf(st[i]));
        com.google.gson.JsonArray items = new com.google.gson.JsonArray();
        for (ItemStack s : k.items()) {
            if (s.isEmpty()) continue;
            com.google.gson.JsonObject it = new com.google.gson.JsonObject();
            it.addProperty("item", com.wavesurvivor.horde.loot.LootItems.idOf(s));
            it.addProperty("count", s.getCount());
            items.add(it);
        }
        o.add("items", items);
        if (this == MAGE) o.addProperty("spellbook", level >= 5 ? 2 : 1);
        return o;
    }

    /** Niveaux où le kit d'origine change (1, 2 et 5). */
    public static final int[] BUILT_IN_STEPS = {1, 2, 5};

    /** Kit d'origine (codé en dur), sans les objets ajoutés de l'éditeur. */
    private Kit builtIn(int level, String school1, String school2) {
        List<ItemStack> inv = new ArrayList<>();
        ItemStack head = ItemStack.EMPTY, chest = ItemStack.EMPTY, legs = ItemStack.EMPTY, feet = ItemStack.EMPTY, off = ItemStack.EMPTY;
        ItemStack book = ItemStack.EMPTY;
        boolean l2 = level >= 2, l5 = level >= 5;
        switch (this) {
            case WARRIOR -> {
                inv.add(new ItemStack(l5 ? Items.IRON_SWORD : Items.STONE_SWORD));
                inv.add(new ItemStack(Items.BREAD, 4));
                if (l2) inv.add(new ItemStack(Items.GOLDEN_APPLE));
                off = new ItemStack(Items.SHIELD);
                if (l5) head = new ItemStack(Items.IRON_HELMET);
            }
            case ARCHER -> {
                inv.add(l5 ? ench(new ItemStack(Items.BOW), Enchantments.POWER_ARROWS, 1) : new ItemStack(Items.BOW));
                inv.add(new ItemStack(Items.ARROW, l2 ? 40 : 24));
                if (l2) inv.add(ConquestLoot.stack("wavesurvivor:blessed_arrow", 8));
                inv.add(new ItemStack(Items.BREAD, 3));
                chest = new ItemStack(l5 ? Items.CHAINMAIL_CHESTPLATE : Items.LEATHER_CHESTPLATE);
                feet = new ItemStack(Items.LEATHER_BOOTS);
            }
            case MAGE -> {
                book = ConquestIrons.spellbook(school1, l5 ? school2 : null);
                inv.add(new ItemStack(Items.WOODEN_SWORD));
                inv.add(ConquestIrons.manaPotion(2));
                if (l2) inv.add(ConquestIrons.healScroll());
                inv.add(new ItemStack(Items.BREAD, 3));
            }
            case RAIDER -> {
                inv.add(l5 ? ench(new ItemStack(Items.IRON_AXE), Enchantments.SHARPNESS, 2) : new ItemStack(Items.IRON_AXE));
                inv.add(ConquestLoot.stack("wavesurvivor:conquest_breach_charge", l2 ? 2 : 1));
                if (l2) inv.add(ConquestLoot.stack("wavesurvivor:lanterne_vigie", 1));
                inv.add(new ItemStack(Items.BREAD, 3));
                if (l5) chest = new ItemStack(Items.CHAINMAIL_CHESTPLATE);
            }
            case CRUSADER -> {
                inv.add(l5 ? ench(new ItemStack(Items.IRON_SWORD), Enchantments.SMITE, 1) : new ItemStack(Items.IRON_SWORD));
                inv.add(ConquestLoot.stack("wavesurvivor:conquest_rally_banner", 1));
                inv.add(new ItemStack(Items.BREAD, 3));
                if (l2) off = new ItemStack(Items.SHIELD);
                if (l5) chest = new ItemStack(Items.IRON_CHESTPLATE);
            }
            case ALCHEMIST -> {
                inv.add(new ItemStack(l5 ? Items.IRON_SWORD : Items.STONE_SWORD));
                inv.add(acidVial(2));   // 2.2 : de quoi attaquer dès le départ
                if (l5) for (int i = 0; i < 5; i++) inv.add(flask(i));
                else for (int i = 0; i < 3; i++) inv.add(flask(i));
                inv.add(ConquestLoot.stack("wavesurvivor:elixir_force", 1));
                if (l2) inv.add(ConquestLoot.stack("minecraft:splash_potion{Potion:\"minecraft:healing\"}", 2));
                inv.add(new ItemStack(Items.BREAD, 3));
            }
            case VETERAN -> {   // 2.2 : kit allégé (il se renforce au fil de la partie)
                inv.add(new ItemStack(l5 ? Items.IRON_SWORD : Items.STONE_SWORD));
                inv.add(new ItemStack(Items.BREAD, 3));
                off = new ItemStack(Items.SHIELD);
                head = new ItemStack(Items.IRON_HELMET);
                chest = new ItemStack(l5 ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE);
                if (l2) {
                    inv.add(new ItemStack(Items.COOKED_BEEF, 4));
                    feet = new ItemStack(Items.IRON_BOOTS);
                }
                if (l5) legs = new ItemStack(Items.IRON_LEGGINGS);
            }
            case HERALD -> {
                inv.add(ConquestLoot.stack("wavesurvivor:herald_horn", 1));
                inv.add(new ItemStack(l5 ? Items.IRON_SWORD : Items.STONE_SWORD));
                inv.add(new ItemStack(Items.BREAD, 4));
                if (l2) inv.add(ConquestLoot.stack("wavesurvivor:bandage", 2));
                chest = new ItemStack(l5 ? Items.CHAINMAIL_CHESTPLATE : Items.LEATHER_CHESTPLATE);
                if (l2) feet = new ItemStack(Items.LEATHER_BOOTS);
            }
        }
        inv.removeIf(ItemStack::isEmpty);
        return new Kit(inv, head, chest, legs, feet, off, book);
    }

    public record Kit(List<ItemStack> items, ItemStack head, ItemStack chest, ItemStack legs, ItemStack feet, ItemStack off, ItemStack book) {
        /** Tout le kit, pour l'aperçu de l'écran de choix. */
        public List<ItemStack> all() {
            List<ItemStack> out = new ArrayList<>();
            for (ItemStack s : new ItemStack[]{book, head, chest, legs, feet, off}) if (!s.isEmpty()) out.add(s);
            out.addAll(items);
            return out;
        }
    }

    /** Donne le kit du niveau du joueur (il vient d'être vidé). */
    public void giveKit(ServerPlayer p) {
        Kit k = kit(ConquestProfile.level(p, this), ConquestProfile.school(p, 1), ConquestProfile.school(p, 2));
        for (ItemStack st : k.items()) p.getInventory().add(mark(st.copy()));
        if (!k.head().isEmpty()) p.setItemSlot(EquipmentSlot.HEAD, mark(k.head().copy()));
        if (!k.chest().isEmpty()) p.setItemSlot(EquipmentSlot.CHEST, mark(k.chest().copy()));
        if (!k.legs().isEmpty()) p.setItemSlot(EquipmentSlot.LEGS, mark(k.legs().copy()));
        if (!k.feet().isEmpty()) p.setItemSlot(EquipmentSlot.FEET, mark(k.feet().copy()));
        if (!k.off().isEmpty()) p.setItemSlot(EquipmentSlot.OFFHAND, mark(k.off().copy()));
        if (!k.book().isEmpty()) ConquestIrons.equipBook(p, mark(k.book().copy()));
        p.inventoryMenu.broadcastChanges();
    }

    public static ItemStack mark(ItemStack st) {
        // 2.2 : nourriture et flèches du kit non marquées, pour s'empiler avec celles trouvées en route (et le Carquois inépuisable)
        if (st.isEdible() || st.getItem() instanceof net.minecraft.world.item.ArrowItem) return st;
        st.getOrCreateTag().putBoolean(KIT_TAG, true);
        return st;
    }
}
