package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 2.2 — Étapes sans combat de la carte (§5 bis) : Campement, Autel du pacte et les 12 événements aléatoires (texte + 2 ou 3 choix, vote).
 * Les récompenses d'équipe tombent au pied du Monolithe ; les coûts (sceaux, charge de brèche, nourriture) se paient sur l'inventaire de
 * l'équipe. Les effets « jusqu'à la forteresse suivante » passent par {@link ConquestBonus}.
 */
public final class ConquestEvents {

    private ConquestEvents() {}

    private static final Random RNG = new Random();

    /** Événements aléatoires : identifiant, forteresse minimum, multijoueur seulement. */
    private record Def(String id, int minN, boolean multi) {}

    private static final List<Def> EVENTS = List.of(
            new Def("peddler", 2, false), new Def("altar", 3, false), new Def("soldier", 1, false), new Def("dice", 2, false),
            new Def("spring", 1, false), new Def("forge", 2, false), new Def("reliquary", 3, false), new Def("oracle", 2, false),
            new Def("camp_deserted", 1, false), new Def("fountain", 1, true), new Def("mercenary", 3, false), new Def("bridge", 1, false));

    private static String last = "";

    /** Identifiants des événements aléatoires (commandes de test). */
    static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (Def d : EVENTS) out.add(d.id);
        return out;
    }

    /** Équipe présente dans la dimension. */
    static List<ServerPlayer> team(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (ConquestManager.member(p.getUUID()) && ConquestManager.inDim(p)) out.add(p);
        return out;
    }

    /** Tirage d'un événement possible à la forteresse n (jamais deux fois de suite le même). */
    static String pick(MinecraftServer server, int n) {
        int players = team(server).size();
        List<String> ok = new ArrayList<>();
        List<Integer> w = new ArrayList<>();
        int total = 0;
        for (Def d : EVENTS) {
            if (!ConquestRules.eventEnabled(d.id) || n < ConquestRules.eventInt(d.id, "minFortress", d.minN) || (d.multi && players < 2) || d.id.equals(last)) continue;
            int wt = Math.max(0, ConquestRules.eventInt(d.id, "weight", 10));
            if (wt <= 0) continue;
            ok.add(d.id);
            w.add(wt);
            total += wt;
        }
        if (ok.isEmpty()) {
            last = "spring";
            return last;
        }
        int r = RNG.nextInt(total), acc = 0;
        last = ok.get(ok.size() - 1);
        for (int i = 0; i < ok.size(); i++) {
            acc += w.get(i);
            if (r < acc) { last = ok.get(i); break; }
        }
        return last;
    }

    /** Clés de texte des options (titre et texte : conquest.ev.<id>.title / .text). */
    static List<String> options(String id) {
        if (id.equals("camp_pact")) return ConquestPacts.options();   // 2.2 : pactes tirés au camp
        int n = switch (id) {
            case "camp" -> 1;
            case "pact" -> 2;
            default -> 3;
        };
        List<String> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add("conquest.ev." + id + ".o" + i);
        return out;
    }

    // ─── Coûts ───

    private static int count(MinecraftServer server, String itemId) {
        int c = 0;
        for (ServerPlayer p : team(server)) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(itemId)) c += st.getCount();
            }
        }
        return c;
    }

    private static boolean take(MinecraftServer server, String itemId, int n) {
        if (count(server, itemId) < n) return false;
        for (ServerPlayer p : team(server)) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
                ItemStack st = inv.getItem(i);
                if (st.isEmpty() || !BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(itemId)) continue;
                int k = Math.min(n, st.getCount());
                st.shrink(k);
                n -= k;
            }
        }
        return true;
    }

    private static final String SEAL = "wavesurvivor:conquest_seal", BREACH = "wavesurvivor:conquest_breach_charge";

    /** Coût en sceaux (Marchandage du Pillard : −25 %). */
    private static int cost(MinecraftServer server, int base) { return (int) Math.ceil(base * ConquestStandards.eventCostMult(server)); }

    private static boolean isFood(ItemStack st) {
        return !st.isEmpty() && (st.isEdible() || st.getItem() instanceof PotionItem);
    }

    private static boolean hasFood(MinecraftServer server) {
        for (ServerPlayer p : team(server)) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (isFood(inv.getItem(i))) return true;
        }
        return false;
    }

    private static void takeFood(MinecraftServer server) {
        for (ServerPlayer p : team(server)) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++)
                if (isFood(inv.getItem(i))) { inv.getItem(i).shrink(1); return; }
        }
    }

    /** Cette option est-elle possible (coût payable, conditions) ? */
    static boolean available(MinecraftServer server, String id, int o) {
        List<ServerPlayer> t = team(server);
        return switch (id + ":" + o) {
            case "peddler:0" -> count(server, SEAL) >= cost(server, ConquestRules.eventInt("peddler", "cost", 30));
            case "soldier:0" -> hasFood(server);
            case "dice:1" -> count(server, SEAL) >= cost(server, ConquestRules.eventInt("dice", "cost", 10));
            case "reliquary:1" -> count(server, BREACH) >= 1;
            case "mercenary:0" -> count(server, SEAL) >= cost(server, ConquestRules.eventInt("mercenary", "cost", 40));
            case "mercenary:1" -> count(server, SEAL) >= cost(server, ConquestRules.eventInt("mercenary", "cost2", 80));
            case "pact:0" -> t.stream().anyMatch(p -> ConquestLives.lives(p.getUUID()) >= 1);
            case "fountain:0" -> t.size() >= 2 && t.stream().anyMatch(p -> ConquestLives.lives(p.getUUID()) >= 1);
            case "fountain:1" -> t.size() >= 2 && t.stream().allMatch(p -> ConquestLives.lives(p.getUUID()) >= 1);
            default -> true;
        };
    }

    // ─── Effets ───

    private static void tell(MinecraftServer server, String key, Object... args) {
        for (ServerPlayer p : team(server)) p.sendSystemMessage(WSLang.c(key, args));
    }

    private static int vw() {
        ConquestFortress f = ConquestManager.current();
        return ConquestRules.virtualWave(f != null ? f.n : 1, 0);
    }

    private static int tier() {
        ConquestFortress f = ConquestManager.current();
        return ConquestLoot.tier(f != null ? f.n : 1);
    }

    private static void loot(int rolls, int tier) {
        for (int i = 0; i < rolls; i++) ConquestRun.dropAtMonolith(ConquestLoot.roll(Math.min(3, tier), RNG));
    }

    private static void healAll(MinecraftServer server, boolean cleanse) {
        for (ServerPlayer p : team(server)) {
            p.setHealth(p.getMaxHealth());
            p.getFoodData().setFoodLevel(20);
            p.getFoodData().setSaturation(10f);
            if (cleanse) {
                for (MobEffectInstance fx : new ArrayList<>(p.getActiveEffects()))
                    if (fx.getEffect().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(fx.getEffect());
            }
        }
    }

    private static void repairAll(MinecraftServer server) {
        for (ServerPlayer p : team(server)) {
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (!st.isEmpty() && st.isDamageableItem()) st.setDamageValue(0);
            }
        }
    }

    /** Arme à améliorer : celle en main, sinon la première arme / outil enchantable de l'inventaire. */
    private static ItemStack weapon(ServerPlayer p) {
        ItemStack main = p.getMainHandItem();
        if (!main.isEmpty() && main.isEnchantable() || !main.isEmpty() && main.isEnchanted()) return main;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.isDamageableItem() && (st.isEnchantable() || st.isEnchanted())) return st;
        }
        return ItemStack.EMPTY;
    }

    /** Forge abandonnée : un enchantement de plus (ou +1 niveau d'un existant), sans risque de casse. */
    private static boolean upgrade(ItemStack st) {
        if (st.isEmpty()) return false;
        Map<Enchantment, Integer> ench = new java.util.LinkedHashMap<>(EnchantmentHelper.getEnchantments(st));
        List<Enchantment> fresh = new ArrayList<>();
        for (Enchantment e : BuiltInRegistries.ENCHANTMENT) {
            if (ench.containsKey(e) || e.isCurse() || !e.canEnchant(st)) continue;
            boolean ok = true;
            for (Enchantment h : ench.keySet()) if (!e.isCompatibleWith(h)) { ok = false; break; }
            if (ok) fresh.add(e);
        }
        List<Enchantment> up = new ArrayList<>();
        for (var en : ench.entrySet()) if (!en.getKey().isCurse() && en.getValue() < en.getKey().getMaxLevel() + 1) up.add(en.getKey());
        if (!fresh.isEmpty() && (up.isEmpty() || RNG.nextBoolean())) ench.put(fresh.get(RNG.nextInt(fresh.size())), 1);
        else if (!up.isEmpty()) {
            Enchantment e = up.get(RNG.nextInt(up.size()));
            ench.put(e, ench.get(e) + 1);
        } else return false;
        EnchantmentHelper.setEnchantments(ench, st);
        return true;
    }

    /**
     * Applique l'option {@code o} de l'événement {@code id}. @return vrai si un combat a commencé (la carte reviendra après).
     */
    static boolean apply(MinecraftServer server, String id, int o) {
        List<ServerPlayer> t = team(server);
        WaveSurvivorMod.LOGGER.info("[Conquête] Événement {} : option {}.", id, o);
        for (ServerPlayer p : t) p.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.MASTER, 0.6f, 0.8f);
        switch (id + ":" + o) {
            // ── Étapes ──
            case "camp:0" -> {
                healAll(server, true);
                repairAll(server);
                ConquestStandards.campRefill(server);   // 2.2 : Distillation de l'Alchimiste
                tell(server, "conquest.ev.camp.r0");
            }
            case "pact:0" -> {
                for (ServerPlayer p : t)
                    if (ConquestLives.takeLife(p.getUUID())) com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, vw() + 20, ConquestRules.blessInt("pactRarity", 1));   // rare au moins (promis)
                tell(server, "conquest.ev.pact.r0");
            }
            // ── Le colporteur louche ──
            case "peddler:0" -> {
                if (!take(server, SEAL, cost(server, ConquestRules.eventInt("peddler", "cost", 30)))) return false;
                if (RNG.nextBoolean()) {
                    ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1));
                    tell(server, "conquest.ev.peddler.r0_win");
                } else tell(server, "conquest.ev.peddler.r0_lose");
            }
            case "peddler:1" -> {
                tell(server, "conquest.ev.peddler.r1");
                int tr = tier();
                return ConquestRun.eventFight(server, 2, 2.5, true, () -> loot(4, tr + 1));
            }
            // ── L'autel corrompu ──
            case "altar:0" -> {
                for (ServerPlayer p : t) com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, 60, ConquestRules.blessInt("altarRarity", 3));   // cartes toutes légendaires
                ConquestBonus.curseLeft += Math.max(0, ConquestRules.blessInt("altarCurses", 2));
                tell(server, "conquest.ev.altar.r0");
            }
            case "altar:1" -> {
                ConquestBonus.prMult += 0.15;
                ConquestBonus.addTemp(server, "frail");
                tell(server, "conquest.ev.altar.r1");
            }
            // ── Le soldat blessé ──
            case "soldier:0" -> {
                takeFood(server);
                ConquestBonus.ALLIES.add(new ConquestBonus.Ally(false, "conquest.ally.soldier", 1));
                tell(server, "conquest.ev.soldier.r0");
            }
            case "soldier:1" -> {
                loot(2, tier());
                tell(server, "conquest.ev.soldier.r1");
            }
            // ── Le joueur de dés ──
            case "dice:0" -> {
                boolean win = RNG.nextBoolean();
                for (ServerPlayer p : t) {
                    double w = ConquestLoot.worth(p) * 0.25;
                    ConquestBonus.FLAT.merge(p.getUUID(), win ? w : -w, Double::sum);
                }
                tell(server, win ? "conquest.ev.dice.r0_win" : "conquest.ev.dice.r0_lose");
            }
            case "dice:1" -> {
                if (!take(server, SEAL, cost(server, ConquestRules.eventInt("dice", "cost", 10)))) return false;
                boolean win = RNG.nextBoolean();
                if (win) for (ServerPlayer p : t) com.wavesurvivor.horde.benediction.RogueUpgradeManager.addRerolls(p, 3);
                tell(server, win ? "conquest.ev.dice.r1_win" : "conquest.ev.dice.r1_lose");
            }
            // ── La source claire ──
            case "spring:0" -> {
                healAll(server, true);
                tell(server, "conquest.ev.spring.r0");
            }
            case "spring:1" -> {
                for (ServerPlayer p : t) {
                    ItemStack pot = ConquestLoot.stack("minecraft:potion{Potion:\"minecraft:healing\"}", 2);
                    if (!p.getInventory().add(pot)) p.drop(pot, false);
                }
                tell(server, "conquest.ev.spring.r1");
            }
            case "spring:2" -> {
                ConquestBonus.addTemp(server, "blessed");
                tell(server, "conquest.ev.spring.r2");
            }
            // ── La forge abandonnée ──
            case "forge:0" -> {
                for (ServerPlayer p : t) {
                    ItemStack w = weapon(p);
                    p.sendSystemMessage(WSLang.c(upgrade(w) ? "conquest.ev.forge.r0" : "conquest.ev.forge.r0_none", w.isEmpty() ? "-" : w.getHoverName().getString()));
                }
            }
            case "forge:1" -> {
                repairAll(server);
                tell(server, "conquest.ev.forge.r1");
            }
            case "forge:2" -> {
                for (ServerPlayer p : t) {
                    ItemStack st = p.getMainHandItem();
                    double v = ConquestLoot.value(st);
                    if (st.isEmpty() || v <= 0) {
                        p.sendSystemMessage(WSLang.c("conquest.ev.forge.r2_none"));
                        continue;
                    }
                    int seals = Math.max(1, (int) Math.round(v * 2));
                    p.getInventory().removeItem(st);
                    ItemStack s = ConquestLoot.stack(SEAL, seals);
                    if (!p.getInventory().add(s)) p.drop(s, false);
                    p.sendSystemMessage(WSLang.c("conquest.ev.forge.r2", seals));
                }
            }
            // ── Le reliquaire scellé ──
            case "reliquary:0" -> {
                ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1));
                ConquestBonus.addTemp(server, "blood");
                tell(server, "conquest.ev.reliquary.r0");
            }
            case "reliquary:1" -> {
                if (!take(server, BREACH, 1)) return false;
                ConquestRun.dropAtMonolith(ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1));
                tell(server, "conquest.ev.reliquary.r1");
            }
            // ── L'oracle aveugle ──
            case "oracle:0" -> {
                ConquestMap.revealMore();
                tell(server, "conquest.ev.oracle.r0");
            }
            case "oracle:1" -> {
                for (ServerPlayer p : t) {
                    var lv = com.wavesurvivor.horde.benediction.RogueUpgradeManager.levels(p);
                    if (lv.isEmpty()) {
                        p.sendSystemMessage(WSLang.c("conquest.ev.oracle.r1_none"));
                        continue;
                    }
                    List<String> ids = new ArrayList<>(lv.keySet());
                    com.wavesurvivor.horde.benediction.RogueUpgradeManager.removeOneLevel(p, ids.get(RNG.nextInt(ids.size())));
                    com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, vw() + 15);
                }
                tell(server, "conquest.ev.oracle.r1");
            }
            case "oracle:2" -> {
                ConquestBonus.prophecy = true;
                tell(server, "conquest.ev.oracle.r2");
            }
            // ── Le campement déserté ──
            case "camp_deserted:0" -> {
                healAll(server, false);
                for (ServerPlayer p : t)
                    if (RNG.nextBoolean()) {
                        ConquestLives.addLife(p.getUUID());
                        p.sendSystemMessage(WSLang.c("conquest.vial_gained", ConquestLives.lives(p.getUUID())));
                    }
                if (RNG.nextInt(100) < 40) {
                    tell(server, "conquest.ev.camp_deserted.r0_ambush");
                    return ConquestRun.eventFight(server, -1, 1, false, null);
                }
                tell(server, "conquest.ev.camp_deserted.r0");
            }
            case "camp_deserted:1" -> {
                loot(4, tier());
                tell(server, "conquest.ev.camp_deserted.r1");
            }
            // ── La fontaine des âmes ──
            case "fountain:0" -> {
                ServerPlayer rich = null, poor = null;
                for (ServerPlayer p : t) {
                    if (rich == null || ConquestLives.lives(p.getUUID()) > ConquestLives.lives(rich.getUUID())) rich = p;
                    if (poor == null || ConquestLives.lives(p.getUUID()) < ConquestLives.lives(poor.getUUID())) poor = p;
                }
                if (rich != null && poor != null && rich != poor && ConquestLives.takeLife(rich.getUUID())) {
                    ConquestLives.addLife(poor.getUUID());
                    tell(server, "conquest.ev.fountain.r0", rich.getGameProfile().getName(), poor.getGameProfile().getName());
                } else tell(server, "conquest.ev.fountain.r0_none");
            }
            case "fountain:1" -> {
                for (ServerPlayer p : t) {
                    ConquestLives.takeLife(p.getUUID());
                    com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, vw() + 10, ConquestRules.blessInt("fountainRarity", 1));   // rare au moins (promis)
                }
                tell(server, "conquest.ev.fountain.r1");
            }
            // ── Le mercenaire ──
            case "mercenary:0" -> {
                if (!take(server, SEAL, cost(server, ConquestRules.eventInt("mercenary", "cost", 40)))) return false;
                ConquestBonus.ALLIES.add(new ConquestBonus.Ally(false, "conquest.ally.mercenary", 2));
                tell(server, "conquest.ev.mercenary.r0");
            }
            case "mercenary:1" -> {
                if (!take(server, SEAL, cost(server, ConquestRules.eventInt("mercenary", "cost2", 80)))) return false;
                ConquestBonus.ALLIES.add(new ConquestBonus.Ally(true, "conquest.ally.mercenary_elite", 2));
                tell(server, "conquest.ev.mercenary.r1");
            }
            // ── Le pont qui grince ──
            case "bridge:1" -> {
                ConquestBonus.threatNext = 0.85;
                tell(server, "conquest.ev.bridge.r1");
            }
            case "bridge:2" -> {
                tell(server, "conquest.ev.bridge.r2");
                int tr = tier();
                return ConquestRun.eventFight(server, 1, 4, true, () -> loot(5, tr + 1));
            }
            default -> tell(server, "conquest.ev.leave");
        }
        return false;
    }
}
