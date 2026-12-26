package com.wavesurvivor.horde.benediction;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.OpenBenedictionScreenPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.network.PacketDistributor;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Gestionnaire central des bénédictions rogue-like.
 *
 * Persistance : dans player.getPersistentData() sous la clé NBT_KEY (CompoundTag mapping id -> level).
 * L'anti-farm est stocké dans le NBT joueur sous NBT_LAST_WAVE_KEY (un choix par vague).
 *
 * Cycle de vie :
 *   - Fin de vague N   -> openMenu(player) pour chaque joueur en ligne (envoie packet -> GUI client)
 *   - Joueur choisit   -> addUpgrade(player, id) -> +1 level -> reapplyAll (multiplié par level)
 *   - Joueur respawn   -> reapplyAll (si horde en cours), sinon clearAll
 *   - Joueur login     -> reapplyAll (si horde en cours)
 *   - Fin de horde     -> clearAllPlayers (dissipe tout)
 */
public class RogueUpgradeManager {

    private static final String NBT_KEY = "wave_survivor_benedictions";
    private static final String NBT_LAST_WAVE_KEY = "wave_survivor_last_wave";
    private static final Random RNG = new Random();
    private static final int MENU_CHOICES = 3;

    // ================================================================
    // Persistance NBT (level par upgrade)
    // ================================================================

    /**
     * Données des bénédictions : dans la partie « PlayerPersisted » (conservée à la mort), pour qu'un joueur mort puis
     * réapparu (multi, Kingdom) garde ses bénédictions jusqu'à la fin de la horde.
     */
    private static CompoundTag store(ServerPlayer p) {
        CompoundTag root = p.getPersistentData();
        CompoundTag persisted = root.getCompound("PlayerPersisted");
        root.put("PlayerPersisted", persisted);
        // Migration : anciennes données à la racine (partie en cours lors de la mise à jour)
        if (root.contains(NBT_KEY)) {
            persisted.put(NBT_KEY, root.getCompound(NBT_KEY));
            root.remove(NBT_KEY);
        }
        if (root.contains(NBT_LAST_WAVE_KEY)) {
            persisted.putInt(NBT_LAST_WAVE_KEY, root.getInt(NBT_LAST_WAVE_KEY));
            root.remove(NBT_LAST_WAVE_KEY);
        }
        return persisted;
    }

    /** Envoie au joueur le résumé de ses bénédictions et de leurs bonus cumulés (/ws benediction mine). */
    public static void sendSummary(ServerPlayer p) {
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.BlessingSummaryPacket(levels(p), (float) difficultyMult()));
    }

    /** Tous les niveaux de bénédiction du joueur (identifiant → niveau). */
    public static java.util.Map<String, Integer> levels(ServerPlayer p) {
        CompoundTag b = store(p).getCompound(NBT_KEY);
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        for (String k : b.getAllKeys()) if (b.getInt(k) > 0) out.put(k, b.getInt(k));
        return out;
    }

    public static int getLevel(ServerPlayer p, String id) {
        return store(p).getCompound(NBT_KEY).getInt(id);
    }

    public static void setLevel(ServerPlayer p, String id, int level) {
        CompoundTag data = store(p);
        CompoundTag benedictions = data.getCompound(NBT_KEY);
        if (level > 0) benedictions.putInt(id, level);
        else benedictions.remove(id);
        data.put(NBT_KEY, benedictions);
    }

    public static int getLastChosenWave(ServerPlayer p) {
        return store(p).getInt(NBT_LAST_WAVE_KEY);
    }

    public static void setLastChosenWave(ServerPlayer p, int wave) {
        store(p).putInt(NBT_LAST_WAVE_KEY, wave);
    }

    // ================================================================
    // Application des modifiers
    // ================================================================

    /** Ajoute +1 au level de l'upgrade, réapplique tous les modifiers, applique le heal. */
    public static void addUpgrade(ServerPlayer p, String id) {
        RogueUpgrade upg = RogueUpgradeRegistry.get(id);
        if (upg == null) {
            WaveSurvivorMod.LOGGER.warn("[Benediction] addUpgrade '{}' inconnu", id);
            return;
        }
        if (upg.maxLevel() > 0 && getLevel(p, id) >= upg.maxLevel()) return; // plafond atteint
        int newLevel = getLevel(p, id) + 1;
        setLevel(p, id, newLevel);
        BlessingStats.chosen(p.getServer(), id);
        reapplyAll(p);

        if (upg.healOnApply() > 0) {
            p.heal((float) (upg.healOnApply() * difficultyMult()));
        }

        WaveSurvivorMod.LOGGER.info("[Benediction] '{}' -> upgrade '{}' lvl {}",
                p.getName().getString(), id, newLevel);
    }

    /** 2.2 — Retire un niveau d'une bénédiction (Oracle de la Conquête) : ses modificateurs sont retirés puis recalculés. */
    public static void removeOneLevel(ServerPlayer p, String id) {
        int lvl = getLevel(p, id);
        if (lvl <= 0) return;
        RogueUpgrade upg = RogueUpgradeRegistry.get(id);
        if (upg != null) for (RogueUpgrade.AttributeMod mod : upg.modifiers()) {
            AttributeInstance instance = p.getAttribute(mod.attribute());
            if (instance != null) instance.removeModifier(makeModifierUuid(id, mod));
        }
        setLevel(p, id, lvl - 1);
        reapplyAll(p);
    }

    /**
     * Recalcule tous les modifiers d'attribut pour ce joueur en fonction de son NBT.
     * Retire d'abord chaque modifier existant (par UUID), puis en ajoute un nouveau avec amount * level.
     */
    public static void reapplyAll(ServerPlayer p) {
        BlessingSynergy.apply(p); // synergies de famille (1.8)
        CompoundTag benedictions = store(p).getCompound(NBT_KEY);
        if (benedictions.isEmpty()) return;

        for (String id : new ArrayList<>(benedictions.getAllKeys())) {
            int lvl = benedictions.getInt(id);
            if (lvl <= 0) continue;
            RogueUpgrade upg = RogueUpgradeRegistry.get(id);
            if (upg == null) continue;

            for (RogueUpgrade.AttributeMod mod : upg.modifiers()) {
                AttributeInstance instance = p.getAttribute(mod.attribute());
                if (instance == null) continue;
                UUID modUuid = makeModifierUuid(id, mod);
                if (instance.getModifier(modUuid) != null) {
                    instance.removeModifier(modUuid);
                }
                double totalAmount = mod.amount() * lvl * difficultyMult() * (1.0 + com.wavesurvivor.horde.renaissance.Heritage.blessingPower(p)); // Héritage : Seigneur 1 / 3 / 5
                String name = "rogue_" + id + "_" + safeAttrName(mod);
                AttributeModifier newMod = new AttributeModifier(modUuid, name, totalAmount, mod.operation());
                instance.addTransientModifier(newMod);
            }
        }
    }

    /**
     * Retire tous les modifiers de bénédiction + purge le NBT du joueur.
     * Appelé à la fin de la horde (via clearAllPlayers) ou par un admin.
     */
    public static void clearAll(ServerPlayer p) {
        CompoundTag data = store(p);
        CompoundTag benedictions = data.getCompound(NBT_KEY);

        for (String id : new ArrayList<>(benedictions.getAllKeys())) {
            RogueUpgrade upg = RogueUpgradeRegistry.get(id);
            if (upg == null) continue;
            for (RogueUpgrade.AttributeMod mod : upg.modifiers()) {
                AttributeInstance instance = p.getAttribute(mod.attribute());
                if (instance == null) continue;
                UUID modUuid = makeModifierUuid(id, mod);
                if (instance.getModifier(modUuid) != null) {
                    instance.removeModifier(modUuid);
                }
            }
        }
        data.remove(NBT_KEY);
        data.remove(NBT_LAST_WAVE_KEY);
        data.remove(NBT_STATE);
        BlessingSynergy.apply(p); // plus aucune bénédiction : retire les bonus de synergie
        PENDING.remove(p.getUUID());
        // Plus de message au joueur (il réapparaissait à chaque connexion) : on nettoie en silence et on le note dans le journal
        if (!benedictions.isEmpty()) WaveSurvivorMod.LOGGER.info("[Benediction] '{}' benedictions clear (horde terminee)", p.getName().getString());
    }

    /** Clear tous les joueurs connectés (appelé à la fin de la horde). */
    /**
     * Une partie sauvegardée attend sa reprise (horde, Kingdom ou Faille) : les bénédictions du joueur (et le « déjà choisi
     * pour cette vague / ce Calme ») doivent survivre à la reconnexion. Effacées à l'abandon de la sauvegarde.
     */
    /** Partie en cours pour ce joueur : horde (Kingdom, Faille…) ou Conquête dont il fait partie (2.2 : la Conquête n'est pas une horde). */
    public static boolean inRun(ServerPlayer p) {
        return com.wavesurvivor.horde.HordeManager.get().isRunning()
                || com.wavesurvivor.horde.conquest.ConquestManager.active() && com.wavesurvivor.horde.conquest.ConquestManager.member(p.getUUID());
    }

    public static boolean keptForResume(MinecraftServer server) {
        if (server == null) return false;
        try {
            return com.wavesurvivor.horde.HordeSession.get(server).present()
                    || com.wavesurvivor.horde.rift.RiftSession.get(server).present()
                    || com.wavesurvivor.horde.conquest.ConquestSession.get(server).present();   // Conquête à reprendre
        } catch (Exception e) {
            return false;
        }
    }

    public static void clearAllPlayers(MinecraftServer server) {
        if (server == null) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            clearAll(p);
        }
    }

    // ================================================================
    // Menu de sélection (envoie packet -> GUI client)
    // ================================================================

    // ───────── Relances, bannissements, menus en attente (1.8) ─────────

    private static final String NBT_STATE = "wave_survivor_bless_state";

    /** Menu en attente de choix d'un joueur : cartes proposées et vague. */
    private record Pending(List<String> ids, int wave) {}
    private static final java.util.Map<UUID, Pending> PENDING = new java.util.concurrent.ConcurrentHashMap<>();

    private static com.google.gson.JsonObject settings() { return BlessingCatalog.settings(); }

    private static int cfgInt(String section, String key, int def) {
        com.google.gson.JsonObject o = section.isEmpty() ? settings()
                : settings().has(section) && settings().get(section).isJsonObject() ? settings().getAsJsonObject(section) : new com.google.gson.JsonObject();
        return com.wavesurvivor.horde.editor.HordeJson.num(o, key, def);
    }

    /** État du joueur pour la partie (relances, bannissements, catégories bannies) : créé au premier menu, effacé en fin de horde. */
    private static CompoundTag blessState(ServerPlayer p, int wave) {
        CompoundTag root = store(p);
        CompoundTag st = root.getCompound(NBT_STATE);
        if (!st.contains("init")) {
            st.putBoolean("init", true);
            st.putInt("rerolls", Math.max(0, cfgInt("rerolls", "start", 2)) + (com.wavesurvivor.horde.renaissance.Heritage.has(p, com.wavesurvivor.horde.renaissance.Heritage.Branch.SURVIVOR, 8) ? 1 : 0)); // Survivant 8 : +1 relance
            st.putInt("bans", Math.max(0, cfgInt("bans", "start", 1)));
            // 2.0 — Dé de la Faille : relances (et bannissement au niveau III) en plus au début de la horde
            int dr = com.wavesurvivor.item.RiftRelics.bonusRerolls(p), db = com.wavesurvivor.item.RiftRelics.bonusBans(p);
            if (dr > 0 || db > 0) {
                st.putInt("rerolls", st.getInt("rerolls") + dr);
                st.putInt("bans", st.getInt("bans") + db);
                p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("relic.de_faille.granted", dr, db)), false);
            }
            // pas de cadeau rétroactif si le joueur arrive en cours de partie
            st.putInt("rerollStep", wave / Math.max(1, cfgInt("rerolls", "every", 5)));
            st.putInt("banStep", wave / Math.max(1, cfgInt("bans", "every", 5)));
        }
        root.put(NBT_STATE, st);
        return st;
    }

    /** +1 relance / +1 bannissement toutes les N vagues (réglable). */
    private static void grant(ServerPlayer p, int wave) {
        CompoundTag st = blessState(p, wave);
        int rs = wave / Math.max(1, cfgInt("rerolls", "every", 5)), bs = wave / Math.max(1, cfgInt("bans", "every", 5));
        int addR = Math.max(0, rs - st.getInt("rerollStep")) * Math.max(0, cfgInt("rerolls", "grant", 1));
        int addB = Math.max(0, bs - st.getInt("banStep")) * Math.max(0, cfgInt("bans", "grant", 1));
        st.putInt("rerollStep", Math.max(rs, st.getInt("rerollStep")));
        st.putInt("banStep", Math.max(bs, st.getInt("banStep")));
        if (addR > 0 || addB > 0) {
            st.putInt("rerolls", st.getInt("rerolls") + addR);
            st.putInt("bans", st.getInt("bans") + addB);
            p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.granted", addR, addB)), false);
        }
    }

    /** 2.1 — Relance de bénédiction (Marchand du Néant) : relances en plus. */
    public static void addRerolls(ServerPlayer p, int n) {
        CompoundTag st = blessState(p, com.wavesurvivor.horde.HordeManager.get().getCurrentWave());
        st.putInt("rerolls", st.getInt("rerolls") + Math.max(0, n));
        store(p).put(NBT_STATE, st);
    }

    public static int rerollsLeft(ServerPlayer p) { return blessState(p, com.wavesurvivor.horde.HordeManager.get().getCurrentWave()).getInt("rerolls"); }

    public static int bansLeft(ServerPlayer p) { return blessState(p, com.wavesurvivor.horde.HordeManager.get().getCurrentWave()).getInt("bans"); }

    /** Catégories bannies par ce joueur pour la partie. */
    public static java.util.Set<String> banned(ServerPlayer p) {
        java.util.Set<String> out = new java.util.HashSet<>();
        net.minecraft.nbt.ListTag l = store(p).getCompound(NBT_STATE).getList("banned", 8);
        for (int i = 0; i < l.size(); i++) out.add(l.getString(i));
        return out;
    }

    /** Peut-il choisir cette bénédiction ? Seulement parmi les cartes proposées ; les opérateurs peuvent tout choisir (commande). */
    public static boolean canChoose(ServerPlayer p, String id) {
        Pending pe = PENDING.get(p.getUUID());
        if (pe != null) return pe.ids().contains(id);
        return p.hasPermissions(2);
    }

    /** Choix fait : le menu en attente disparaît. */
    public static void onChosen(ServerPlayer p) { PENDING.remove(p.getUUID()); FORCED.remove(p.getUUID()); }

    /** 2.2 — Rareté imposée au menu en cours (Autel corrompu) : gardée quand on relance. */
    private static final java.util.Map<UUID, Integer> FORCED = new java.util.HashMap<>();

    /** Menu dont TOUTES les cartes sont de rareté {@code rarity} au moins (3 = légendaire), sans malédiction ; même après une relance. */
    public static void openMenu(ServerPlayer p, int wave, int rarity) {
        grant(p, wave);
        List<String> choices = BlessingDraw.draw(p, menuSize(p), wave, java.util.List.of(), "");
        if (choices.isEmpty()) return;
        BlessingDraw.forceRarity(p, choices, rarity);
        FORCED.put(p.getUUID(), rarity);
        sendMenu(p, choices, wave);
        p.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    /** Un choix de bénédiction est en attente pour ce joueur. */
    public static boolean choosing(UUID id) { return PENDING.containsKey(id); }

    public static void dropPending(UUID id) { PENDING.remove(id); }

    /** 2.2 — /ws benediction reopen : rouvre le menu en attente (fermé par Échap) avec les mêmes cartes. Faux s'il n'y en a pas. */
    public static boolean reopen(ServerPlayer p) {
        Pending pe = PENDING.get(p.getUUID());
        if (pe == null) return false;
        sendMenu(p, pe.ids(), pe.wave());
        return true;
    }

    private static int menuSize(ServerPlayer p) {
        // Héritage — Seigneur 3 : +1 choix de bénédiction
        // Seigneur 3 : +1 choix ; Renaissance rang 3 et plus : +1 choix (1.9)
        return Math.max(1, cfgInt("", "choices", MENU_CHOICES)) + (com.wavesurvivor.horde.renaissance.Heritage.has(p,
                com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 3) ? 1 : 0) + (com.wavesurvivor.horde.renaissance.Heritage.rank(p) >= 3 ? 1 : 0)
                + com.wavesurvivor.horde.conquest.ConquestStandards.extraBlessingChoices(p);   // 2.2 : Tacticien (Vétéran, Conquête)
    }

    private static void sendMenu(ServerPlayer p, List<String> ids, int wave) {
        Pending old = PENDING.get(p.getUUID());
        List<String> fresh = new ArrayList<>();
        for (String id : ids) if (old == null || !old.ids().contains(id)) fresh.add(id);
        BlessingStats.offered(p.getServer(), fresh); // statistiques : seulement les cartes réellement nouvelles
        PENDING.put(p.getUUID(), new Pending(new ArrayList<>(ids), wave));
        NetworkHandler.CHANNEL.send(
                PacketDistributor.PLAYER.with(() -> p),
                new OpenBenedictionScreenPacket(ids, wave, (float) difficultyMult(), rerollsLeft(p), bansLeft(p), levels(p), extraLeft(p)));
        // Multijoueur : le jeu ne se met pas en pause, le joueur est donc protégé pendant son choix (solo : pause côté client)
        if (BenedictionProtection.needed(p.getServer())) BenedictionProtection.protect(p);
    }

    /**
     * Envoie un menu de sélection au joueur : des catégories distinctes, chacune à une rareté tirée au poids (vague, Chance), hors catégories
     * bannies. Le client reçoit un OpenBenedictionScreenPacket et affiche BenedictionSelectionScreen. Peut être ré-appelé via /ws benediction menu.
     */
    public static void openMenu(ServerPlayer p) {
        openMenu(p, com.wavesurvivor.horde.HordeManager.get().getCurrentWave());
    }

    /** 2.2 — Menu pour une « vague » donnée (Conquête : pas de horde en cours, la vague équivalente vient de la forteresse et de l'étage). */
    public static void openMenu(ServerPlayer p, int wave) {
        FORCED.remove(p.getUUID());
        grant(p, wave);
        List<String> choices = BlessingDraw.draw(p, menuSize(p), wave, java.util.List.of(), "");
        if (choices.isEmpty()) return;
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) all.add(i);
        BlessingDraw.maybeCurse(p, choices, all, wave);
        // 2.0 — Sceau du Titan : carte Épique / Légendaire garantie dans les premiers choix de la horde
        CompoundTag st = blessState(p, wave);
        int menuN = st.getInt("menuN");
        st.putInt("menuN", menuN + 1);
        int sealed = com.wavesurvivor.item.RiftRelics.sealRarity(com.wavesurvivor.item.RiftRelics.seal(p), menuN);
        if (sealed >= 0 && BlessingDraw.guarantee(p, choices, sealed, wave)) {
            p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("relic.sceau_titan.used", com.wavesurvivor.i18n.WSLang.t(sealed >= 3 ? "relic.rarity.legendary" : "relic.rarity.epic"))), false);
        }
        sendMenu(p, choices, wave);
        // Petit son pour attirer l'attention
        p.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    /** Relance : retire les cartes et en tire de nouvelles (dans la famille demandée, "" = au hasard). */
    public static void reroll(ServerPlayer p, String arg) {
        Pending pe = PENDING.get(p.getUUID());
        if (pe == null) return;
        // arg = « famille|carte1,carte2 » : les cartes gardées (parmi celles du menu) restent à leur place
        String family = arg == null ? "" : arg;
        java.util.Set<String> kept = new java.util.HashSet<>();
        int bar = family.indexOf('|');
        if (bar >= 0) {
            for (String k : family.substring(bar + 1).split(",")) if (pe.ids().contains(k.trim())) kept.add(k.trim());
            family = family.substring(0, bar);
        }
        if (kept.size() >= pe.ids().size()) kept.clear(); // tout garder n'a pas de sens : on relance tout
        CompoundTag st = blessState(p, pe.wave());
        if (st.getInt("rerolls") <= 0) {
            p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.no_reroll")), true);
            return;
        }
        st.putInt("rerolls", st.getInt("rerolls") - 1);
        List<String> present = new ArrayList<>();
        for (String id : kept) {
            RogueUpgrade u = RogueUpgradeRegistry.get(id);
            if (u != null) present.add(u.category());
        }
        List<String> fresh = BlessingDraw.draw(p, Math.max(1, menuSize(p) - kept.size()), pe.wave(), present, family);
        if (fresh.isEmpty()) { st.putInt("rerolls", st.getInt("rerolls") + 1); return; }
        // Famille demandée sans aucune carte à proposer : on le dit (au lieu de tirer au hasard sans prévenir)
        if (!family.isEmpty()) {
            boolean any = false;
            for (String id : fresh) {
                RogueUpgrade fu = RogueUpgradeRegistry.get(id);
                if (fu != null && family.equals(fu.family())) { any = true; break; }
            }
            if (!any) p.sendSystemMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.family_empty", com.wavesurvivor.i18n.WSLang.t("blessed.family." + family))));
        }
        // Les cartes gardées gardent leur emplacement, les autres sont remplacées dans l'ordre
        List<String> choices = new ArrayList<>();
        int fi = 0;
        for (String id : pe.ids()) {
            if (kept.contains(id)) choices.add(id);
            else if (fi < fresh.size()) choices.add(fresh.get(fi++));
        }
        while (fi < fresh.size() && choices.size() < menuSize(p)) choices.add(fresh.get(fi++));
        List<Integer> free = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) if (!kept.contains(choices.get(i))) free.add(i);
        Integer forced = FORCED.get(p.getUUID());
        if (forced != null) BlessingDraw.forceRarity(p, choices, forced);   // Autel corrompu : la relance reste légendaire
        else BlessingDraw.maybeCurse(p, choices, free, pe.wave());
        sendMenu(p, choices, pe.wave());
        p.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.6f, 1.2f);
    }

    /** 2.0 — Destin de la Faille : cartes « en plus » encore possibles pour cette horde. */
    public static int extraLeft(ServerPlayer p) {
        int uses = com.wavesurvivor.item.RiftRelics.destinyUses(com.wavesurvivor.item.RiftRelics.destiny(p));
        if (uses <= 0) return 0;
        return Math.max(0, uses - blessState(p, com.wavesurvivor.horde.HordeManager.get().getCurrentWave()).getInt("destinyUsed"));
    }

    /** 2.0 — Destin de la Faille : le joueur prend cette carte EN PLUS ; le menu reste ouvert avec les autres cartes, pour son choix normal. */
    public static void takeExtra(ServerPlayer p, String id) {
        Pending pe = PENDING.get(p.getUUID());
        if (pe == null || id == null || !pe.ids().contains(id) || pe.ids().size() < 2) return;
        RogueUpgrade u = RogueUpgradeRegistry.get(id);
        if (u == null || extraLeft(p) <= 0) return;
        CompoundTag st = blessState(p, pe.wave());
        st.putInt("destinyUsed", st.getInt("destinyUsed") + 1);
        addUpgrade(p, id);
        com.wavesurvivor.horde.stats.PlayerStats.add(p, "blessings_picked", 1);
        com.wavesurvivor.network.EventFeedPacket.toPlayer(p, Component.literal(com.wavesurvivor.i18n.WSLang.t("relic.destin_faille.taken", u.name())),
                "wavesurvivor:destin_faille", com.wavesurvivor.network.EventFeedPacket.BLESSING, false);
        List<String> rest = new ArrayList<>(pe.ids());
        rest.remove(id);
        sendMenu(p, rest, pe.wave());
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.2f);
    }

    /** Bannissement : la catégorie de la carte ne sera plus proposée à ce joueur pendant la partie ; la carte est remplacée. */
    public static void ban(ServerPlayer p, String category) {
        Pending pe = PENDING.get(p.getUUID());
        if (pe == null || category == null || category.isBlank()) return;
        int idx = -1;
        for (int i = 0; i < pe.ids().size(); i++) {
            RogueUpgrade u = RogueUpgradeRegistry.get(pe.ids().get(i));
            if (u != null && u.category().equals(category)) idx = i;
        }
        if (idx < 0) return;
        CompoundTag st = blessState(p, pe.wave());
        if (st.getInt("bans") <= 0) {
            p.displayClientMessage(Component.literal(com.wavesurvivor.i18n.WSLang.t("bless.no_ban")), true);
            return;
        }
        st.putInt("bans", st.getInt("bans") - 1);
        BlessingStats.banned(p.getServer(), category);
        net.minecraft.nbt.ListTag l = st.getList("banned", 8);
        l.add(net.minecraft.nbt.StringTag.valueOf(category));
        st.put("banned", l);
        // La carte bannie est remplacée par une catégorie qui n'est pas déjà sur la table
        List<String> next = new ArrayList<>(pe.ids());
        next.remove(idx);
        List<String> present = new ArrayList<>();
        for (String id : next) {
            RogueUpgrade u = RogueUpgradeRegistry.get(id);
            if (u != null) present.add(u.category());
        }
        List<String> fresh = BlessingDraw.draw(p, 1, pe.wave(), present, "");
        if (!fresh.isEmpty()) next.add(idx, fresh.get(0));
        if (next.isEmpty()) return;
        sendMenu(p, next, pe.wave());
        p.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.6f, 0.8f);
    }

    /** Ouvre le menu pour tous les joueurs connectés (appelé à la fin de chaque vague). */
    public static void openMenuForAll(MinecraftServer server, int currentWave) {
        if (server == null) return;
        int n = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            // Anti-farm : skip si déjà choisi pour cette vague
            if (currentWave > 0 && getLastChosenWave(p) == currentWave) continue;
            openMenu(p);
            n++;
        }
        WaveSurvivorMod.LOGGER.info("[Benediction] Menu ouvert pour {} joueur(s) (vague {})", n, currentWave);
    }

    // ================================================================
    // Helpers
    // ================================================================

    /**
     * Multiplicateur des bonus de bénédiction selon la difficulté de la partie (les monstres montent avec elle) :
     * Facile et Normal ×1, Difficile ×1,25, Cauchemar ×1,5. Vaut pour tous les modes (hordes, Kingdom, Boss Rush, Défi du jour, sans fin).
     */
    public static double difficultyMult() {
        var d = com.wavesurvivor.horde.difficulty.HordeDifficulty.active();
        if (d == null) return 1.0;
        return switch (d.id) {
            case "hard" -> 1.25;
            case "nightmare" -> 1.5;
            default -> 1.0;
        };
    }

    private static UUID makeModifierUuid(String upgradeId, RogueUpgrade.AttributeMod mod) {
        String key = "rogue_up_" + upgradeId + "_" + safeAttrName(mod);
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static String safeAttrName(RogueUpgrade.AttributeMod mod) {
        return mod.attribute().getDescriptionId() + "_" + mod.operation().name();
    }
}
