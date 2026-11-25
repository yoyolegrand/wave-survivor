package com.wavesurvivor.warforge;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * 2.2 — FORGE DE GUERRE (salle utilitaire de la Conquête, façon « pack-a-punch ») : contre des Sceaux de Conquête, une amélioration
 * aléatoire et cumulable sans limite des statistiques d'un objet, adaptée à son type. Indépendante du Sanctuaire du Séraphin
 * (un objet peut être béni ET forgé).
 * <ul>
 *   <li>Arme de mêlée : +1 dégât, +8 % de vitesse d'attaque (de l'arme), ou +0,5 de portée.</li>
 *   <li>Arc / arbalète : +10 % de dégâts des flèches, ou +5 % de vitesse de déplacement en main.</li>
 *   <li>Armure : +2 PV max, +1 armure, +1 robustesse, ou +0,05 de résistance au recul.</li>
 * </ul>
 * Mêlée et armure : les bonus sont fusionnés dans les valeurs de l'objet (« 8 Attack Damage » au lieu de 7), comme un enchantement.
 * Flèches : une ligne dans l'info-bulle. Coût : {@link #BASE_COST} + {@link #STEP_COST} × améliorations déjà faites.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class WarForge {

    private WarForge() {}

    public static final String TAG = "ws_warforge";
    public static final int BASE_COST = 20, STEP_COST = 5;

    public enum Kind { MELEE, RANGED, ARMOR, SPELLBOOK }

    /** 2.2 — Livres de sorts (Iron's Spellbooks) : tag Curios « spellbook ». */
    private static final net.minecraft.tags.TagKey<Item> SPELLBOOKS = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
            new net.minecraft.resources.ResourceLocation("curios", "spellbook"));

    /** Livre de sorts : bonus (clé → attribut d'Iron's, opération). Les cinq sont tirés à parts égales. */
    public static final String[][] BOOK_STATS = {{"mana", "max_mana", "add"}, {"cdr", "cooldown_reduction", "mul"},
            {"cast", "cast_time_reduction", "mul"}, {"regen", "mana_regen", "mul"}, {"power", "spell_power", "mul"}};

    /** Identifiants des modificateurs de base des armes (protégés dans Item). */
    private static final class Ids extends Item {
        static final UUID DAMAGE = BASE_ATTACK_DAMAGE_UUID, SPEED = BASE_ATTACK_SPEED_UUID;
        private Ids() { super(new Properties()); }
    }

    // ─── Type d'objet, coût ───

    public static Kind kind(ItemStack st) {
        if (st.isEmpty()) return null;
        Item it = st.getItem();
        if (it instanceof ProjectileWeaponItem) return Kind.RANGED;
        if (it instanceof ArmorItem) return Kind.ARMOR;
        if (st.is(SPELLBOOKS)) return Kind.SPELLBOOK;
        if (it.getDefaultAttributeModifiers(EquipmentSlot.MAINHAND).containsKey(Attributes.ATTACK_DAMAGE)) return Kind.MELEE;
        return null;
    }

    public static CompoundTag data(ItemStack st) {
        return st.hasTag() && st.getTag().contains(TAG) ? st.getTag().getCompound(TAG) : new CompoundTag();
    }

    public static int count(ItemStack st) { return data(st).getInt("n"); }

    public static int cost(ItemStack st) { return BASE_COST + STEP_COST * count(st); }

    // ─── Tirage ───

    /** Raretés du bonus : poids (%), multiplicateur de la valeur, couleur (commun blanc, rare bleu, épique violet, légendaire or). */
    public static final int[] RARITY_WEIGHT = {60, 28, 10, 2};
    public static final double[] RARITY_MULT = {1, 1.5, 2, 3};
    public static final int[] RARITY_COLOR = {0xFFFFFF, 0x5AA0FF, 0xC86BFF, 0xFFC040};

    /** Bonus tiré : texte (« ÉPIQUE · +2 de dégâts ») et rareté (0 à 3). */
    public record Result(Component text, int rarity) {}

    /** Tire et applique une amélioration (rareté comprise) ; null si l'objet ne convient pas. */
    public static Result upgrade(ItemStack st, RandomSource rng) {
        int rr = rng.nextInt(100), rarity = 0;
        for (int i = 0; i < RARITY_WEIGHT.length; i++) { rr -= RARITY_WEIGHT[i]; if (rr < 0) { rarity = i; break; } }
        Component c = upgrade(st, rng, RARITY_MULT[rarity], rarity);
        if (c == null) return null;
        String rname = WSLang.t("warforge.rarity." + rarity);
        return new Result(Component.literal(rname + " · " + c.getString()), rarity);
    }

    private static Component upgrade(ItemStack st, RandomSource rng, double mult, int rarity) {
        Kind k = kind(st);
        if (k == null) return null;
        CompoundTag d = data(st);
        String key;
        double v;
        switch (k) {
            case MELEE -> {
                int r = rng.nextInt(100);
                if (r < 40) { key = "dmg"; v = 1; }
                else if (r < 75) {   // +8 % de la vitesse d'attaque de l'arme (valeur finale, ex. 1,6 → +0,13)
                    double base = 4;
                    for (AttributeModifier m : st.getItem().getDefaultAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED))
                        if (m.getOperation() == AttributeModifier.Operation.ADDITION) base += m.getAmount();
                    key = "spd";
                    v = Math.max(0.05, Math.round(base * 0.08 * 100) / 100.0);
                } else { key = "reach"; v = 0.5; }
            }
            case RANGED -> {
                if (rng.nextInt(100) < 65) { key = "arrow"; v = 0.10; } else { key = "move"; v = 0.05; }
            }
            case SPELLBOOK -> {   // mana max, réduction de recharge, réduction d'incantation, régénération de mana, puissance des sorts
                int r = rng.nextInt(5);
                key = BOOK_STATS[r][0];
                v = switch (key) { case "mana" -> 25; case "regen" -> 0.06; case "power" -> 0.03; default -> 0.04; };
            }
            default -> {
                int r = rng.nextInt(100);
                if (r < 30) { key = "hp"; v = 2; }
                else if (r < 60) { key = "armor"; v = 1; }
                else if (r < 85) { key = "tough"; v = 1; }
                else { key = "kb"; v = 0.05; }
            }
        }
        v = Math.round(v * mult * 1000) / 1000.0;
        d.putDouble(key, Math.round((d.getDouble(key) + v) * 1000) / 1000.0);
        d.putInt("n", d.getInt("n") + 1);
        // Historique (récapitulatif de l'écran de la forge) : rareté, bonus, valeur de chaque forge
        net.minecraft.nbt.ListTag log = d.getList("log", net.minecraft.nbt.Tag.TAG_COMPOUND);
        CompoundTag e = new CompoundTag();
        e.putInt("r", rarity);
        e.putString("k", key);
        e.putDouble("v", v);
        log.add(e);
        d.put("log", log);
        st.getOrCreateTag().put(TAG, d);
        return Component.literal(WSLang.t("warforge.bonus." + key, fmt(key, v)));
    }

    /** Valeur affichée d'un bonus (pourcentages pour flèches, déplacement). */
    public static String fmt(String key, double v) {
        if (key.equals("arrow") || key.equals("move") || key.equals("cdr") || key.equals("cast") || key.equals("regen") || key.equals("power"))
            return String.valueOf(Math.round(v * 1000) / 10.0).replaceAll("\\.0$", "");
        return v == Math.floor(v) ? String.valueOf((int) v) : String.format(java.util.Locale.ROOT, "%.2f", v).replaceAll("0+$", "");
    }

    // ─── Attributs portés par l'objet ───

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onAttributes(ItemAttributeModifierEvent e) {
        ItemStack st = e.getItemStack();
        if (!st.hasTag() || !st.getTag().contains(TAG)) return;
        Kind k = kind(st);
        CompoundTag d = data(st);
        EquipmentSlot slot = e.getSlotType();
        if (k == Kind.MELEE && slot == EquipmentSlot.MAINHAND) {
            merge(e, Attributes.ATTACK_DAMAGE, d.getDouble("dmg"), Ids.DAMAGE, "dmg");
            merge(e, Attributes.ATTACK_SPEED, d.getDouble("spd"), Ids.SPEED, "spd");
            merge(e, net.minecraftforge.common.ForgeMod.ENTITY_REACH.get(), d.getDouble("reach"), null, "reach");
        } else if (k == Kind.RANGED && slot == EquipmentSlot.MAINHAND) {
            double mv = d.getDouble("move");
            if (mv != 0) e.addModifier(Attributes.MOVEMENT_SPEED, new AttributeModifier(uuid("move", slot), "ws_warforge_move", mv, AttributeModifier.Operation.MULTIPLY_BASE));
        } else if (k == Kind.ARMOR && st.getItem() instanceof ArmorItem a && slot == a.getEquipmentSlot()) {
            merge(e, Attributes.ARMOR, d.getDouble("armor"), null, "armor");
            merge(e, Attributes.ARMOR_TOUGHNESS, d.getDouble("tough"), null, "tough");
            merge(e, Attributes.KNOCKBACK_RESISTANCE, d.getDouble("kb"), null, "kb");
            merge(e, Attributes.MAX_HEALTH, d.getDouble("hp"), null, "hp");
        }
    }

    /**
     * Ajoute {@code amount} au modificateur d'addition de base de l'attribut (même identifiant : la valeur affichée de l'objet monte,
     * « 8 Attack Damage ») ; sans modificateur de base, un modificateur propre (« +2 Max Health »).
     */
    private static void merge(ItemAttributeModifierEvent e, Attribute a, double amount, UUID prefer, String key) {
        if (amount == 0) return;
        AttributeModifier base = null;
        for (AttributeModifier m : e.getModifiers().get(a)) {
            if (m.getOperation() != AttributeModifier.Operation.ADDITION) continue;
            if (prefer != null && m.getId().equals(prefer)) { base = m; break; }
            if (base == null && prefer == null) base = m;
        }
        if (base != null) {
            e.removeModifier(a, base);
            e.addModifier(a, new AttributeModifier(base.getId(), base.getName(), base.getAmount() + amount, AttributeModifier.Operation.ADDITION));
        } else {
            e.addModifier(a, new AttributeModifier(uuid(key, e.getSlotType()), "ws_warforge_" + key, amount, AttributeModifier.Operation.ADDITION));
        }
    }

    private static UUID uuid(String key, EquipmentSlot slot) {
        return UUID.nameUUIDFromBytes(("ws_warforge_" + key + "_" + slot.getName()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    // ─── Flèches ───

    /** Flèche tirée avec un arc / une arbalète forgé : dégâts de base × (1 + bonus). */
    @SubscribeEvent
    public static void onArrow(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !(e.getEntity() instanceof AbstractArrow arrow) || !(arrow.getOwner() instanceof Player p)) return;
        if (arrow.getPersistentData().getBoolean("ws_warforge_done") || arrow.tickCount > 1) return;
        arrow.getPersistentData().putBoolean("ws_warforge_done", true);
        ItemStack bow = p.getMainHandItem().getItem() instanceof ProjectileWeaponItem ? p.getMainHandItem() : p.getOffhandItem();
        if (!(bow.getItem() instanceof ProjectileWeaponItem)) return;
        double pct = data(bow).getDouble("arrow");
        if (pct > 0) arrow.setBaseDamage(arrow.getBaseDamage() * (1 + pct));
    }

    // ─── Info-bulle ───

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent e) {
        ItemStack st = e.getItemStack();
        int n = count(st);
        if (n <= 0) return;
        e.getToolTip().add(Component.literal(WSLang.t("warforge.tip_count", n)).withStyle(ChatFormatting.GOLD));
        double arrow = data(st).getDouble("arrow");
        if (arrow > 0) e.getToolTip().add(Component.literal(WSLang.t("warforge.tip_arrow", fmt("arrow", arrow))).withStyle(ChatFormatting.DARK_GREEN));
    }

    // ─── Paiement ───

    /** Sceaux de Conquête dans l'inventaire. */
    public static int seals(ServerPlayer p) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.is(com.wavesurvivor.registry.ModItems.CONQUEST_SEAL.get())) n += s.getCount();
        return n;
    }

    /** Bonus cumulés de l'objet, dans l'ordre d'affichage : {clé, valeur} (valeurs non nulles). */
    public static final String[] BONUS_KEYS = {"dmg", "spd", "reach", "arrow", "move", "hp", "armor", "tough", "kb", "mana", "cdr", "cast", "regen", "power"};

    public static java.util.List<String> totals(ItemStack st) {
        CompoundTag d = data(st);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String k : BONUS_KEYS) if (d.getDouble(k) != 0) out.add(WSLang.t("warforge.bonus." + k, fmt(k, d.getDouble(k))));
        return out;
    }

    /** Historique des forges {rareté, texte du bonus} (les plus anciennes forges, d'avant l'historique, n'y sont pas). */
    public static java.util.List<Object[]> history(ItemStack st) {
        java.util.List<Object[]> out = new java.util.ArrayList<>();
        net.minecraft.nbt.ListTag log = data(st).getList("log", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < log.size(); i++) {
            CompoundTag e = log.getCompound(i);
            out.add(new Object[]{e.getInt("r"), WSLang.t("warforge.bonus." + e.getString("k"), fmt(e.getString("k"), e.getDouble("v")))});
        }
        return out;
    }

    /** Sceaux rendus (forge sans effet). */
    public static void refund(ServerPlayer p, int amount) {
        ItemStack st = new ItemStack(com.wavesurvivor.registry.ModItems.CONQUEST_SEAL.get(), amount);
        if (!p.getInventory().add(st)) p.drop(st, false);
    }

    public static void pay(ServerPlayer p, int amount) {
        for (ItemStack s : p.getInventory().items) {
            if (amount <= 0) break;
            if (!s.is(com.wavesurvivor.registry.ModItems.CONQUEST_SEAL.get())) continue;
            int take = Math.min(amount, s.getCount());
            s.shrink(take);
            amount -= take;
        }
        p.getInventory().setChanged();
    }
}
