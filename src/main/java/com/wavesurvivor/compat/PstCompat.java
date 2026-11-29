package com.wavesurvivor.compat;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.config.model.HordeConfigMultiData;
import com.wavesurvivor.horde.conquest.ConquestManager;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 2.2 — COMPAT FACULTATIVE PASSIVE SKILL TREE (PST, modid « skilltree », testé sur 0.7.6e) : les bonus des arbres choisis sont SCELLÉS
 * pendant la Conquête (réglage {@code conquest.passiveSkillTree}, désactivé par défaut). Rien n'est jamais retiré pour de bon : les
 * compétences apprises restent apprises, seuls leurs effets sont suspendus puis rétablis.
 * <p>
 * Deux couches :
 * <ol>
 *   <li><b>Bonus à événement et dynamiques</b> : PST les lit tous via {@code SkillBonusProvider.getSkillBonuses} (≈ 37 gestionnaires :
 *   critiques, dégâts, soins, bonus « ticking », attributs dynamiques…). Le mixin {@code PstSkillBonusProviderMixin} y retire les
 *   compétences scellées ({@link #treeBonuses}) et, si demandé, les bonus d'objets ({@link #itemsSealed}).</li>
 *   <li><b>Bonus d'attributs fixes</b> : retirés avec {@code PassiveSkill.remove(joueur)} à l'entrée, remis avec
 *   {@code PassiveSkill.learn(joueur, false)} à la sortie (le mécanisme de PST lui-même ; idempotent). PST les remet à CHAQUE entrée dans un
 *   monde (EntityJoinLevelEvent) : on repasse après lui (priorité la plus basse).</li>
 * </ol>
 * État persistant : {@code PlayerPersisted.wavesurvivor_pst_seal} (arbres scellés à l'entrée, bonus d'objets) → on rétablit exactement ce
 * qui a été scellé, même si la config change entre-temps ; réconciliation à la connexion, à la réapparition, au changement de dimension,
 * à l'entrée dans un monde et toutes les 10 ticks. Aucune dépendance de compilation : réflexion seulement.
 * <p>
 * Limite : les bonus d'attributs posés directement sur les objets (améliorations / gemmes PST, appliqués à l'équipement) ne passent pas
 * par l'agrégateur : « bonus d'objets » ne couvre que les bonus d'objets à événement.
 */
public final class PstCompat {

    private PstCompat() {}

    public static final String MODID = "skilltree";
    private static final String TAG = "wavesurvivor_pst_seal";
    private static final String ALL = "*";

    private static Boolean present;
    private static boolean broken;
    private static Method provGet, getPlayerSkills, skillGetId, skillGetBonuses, skillLearn, skillRemove, getSkillTrees, treeGetSkillIds;

    /** Sceau en cours d'un joueur : arbres scellés (« * » = tous), bonus d'objets, nombre de compétences apprises (détection). */
    private static final class Seal {
        final Set<String> trees;
        final boolean items;
        int learned = -1;
        Set<ResourceLocation> skills = Set.of();   // compétences des arbres scellés (recalculé à chaque réconciliation)

        Seal(Set<String> trees, boolean items) { this.trees = trees; this.items = items; }

        boolean all() { return trees.contains(ALL); }

        boolean sealed(ResourceLocation skill) { return all() || skills.contains(skill); }
    }

    private static final Map<UUID, Seal> SEALS = new ConcurrentHashMap<>();

    public static boolean present() {
        if (present == null) present = ModList.get().isLoaded(MODID);
        return present;
    }

    private static boolean init() {
        if (broken || !present()) return false;
        if (provGet != null) return true;
        try {
            Class<?> prov = Class.forName("daripher.skilltree.capability.skill.PlayerSkillsProvider");
            Class<?> ips = Class.forName("daripher.skilltree.capability.skill.IPlayerSkills");
            Class<?> skill = Class.forName("daripher.skilltree.skill.PassiveSkill");
            Class<?> trees = Class.forName("daripher.skilltree.data.reloader.SkillTreesReloader");
            Class<?> tree = Class.forName("daripher.skilltree.skill.PassiveSkillTree");
            provGet = prov.getMethod("get", Player.class);
            getPlayerSkills = ips.getMethod("getPlayerSkills");
            skillGetId = skill.getMethod("getId");
            skillGetBonuses = skill.getMethod("getBonuses");
            skillLearn = skill.getMethod("learn", ServerPlayer.class, boolean.class);
            skillRemove = skill.getMethod("remove", ServerPlayer.class);
            getSkillTrees = trees.getMethod("getSkillTrees");
            treeGetSkillIds = tree.getMethod("getSkillIds");
            return true;
        } catch (Throwable t) {
            broken = true;
            WaveSurvivorMod.LOGGER.warn("[Conquête] Passive Skill Tree : version non reconnue, sceau désactivé ({}).", t.toString());
            return false;
        }
    }

    private static HordeConfigMultiData.PstSettings cfg() {
        try {
            var s = com.wavesurvivor.horde.conquest.ConquestRules.cfg().passiveSkillTree;
            return s != null ? s : new HordeConfigMultiData.PstSettings();
        } catch (Exception e) {
            return new HordeConfigMultiData.PstSettings();
        }
    }

    // ─── Lecture PST (réflexion) ───

    private static List<?> learned(Player p) throws Exception {
        Object skills = provGet.invoke(null, p);
        return skills == null ? List.of() : (List<?>) getPlayerSkills.invoke(skills);
    }

    /** Identifiants des arbres chargés (serveur, ou client après synchronisation). Vide si PST absent. */
    public static List<String> treeIds() {
        List<String> out = new ArrayList<>();
        if (!init()) return out;
        try {
            for (Object k : ((Map<?, ?>) getSkillTrees.invoke(null)).keySet()) out.add(k.toString());
        } catch (Throwable ignored) { }
        out.sort(String::compareTo);
        return out;
    }

    /** Compétences des arbres donnés (une compétence présente dans plusieurs arbres est scellée dès qu'un de ses arbres l'est). */
    private static Set<ResourceLocation> skillsOf(Set<String> trees) {
        Set<ResourceLocation> out = new HashSet<>();
        try {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) getSkillTrees.invoke(null)).entrySet()) {
                if (!trees.contains(e.getKey().toString())) continue;
                for (Object id : (Collection<?>) treeGetSkillIds.invoke(e.getValue())) out.add((ResourceLocation) id);
            }
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Passive Skill Tree : lecture des arbres impossible ({}).", t.toString());
        }
        return out;
    }

    // ─── Appelé par le mixin (chaque événement de PST : doit rester rapide) ───

    /** Bonus des compétences NON scellées de ce type, ou null si le joueur n'est pas sous sceau (PST fait son calcul normal). */
    public static List<Object> treeBonuses(Player p, Class<?> type) {
        if (!(p instanceof ServerPlayer)) return null;
        Seal s = SEALS.get(p.getUUID());
        if (s == null || !init()) return null;
        List<Object> out = new ArrayList<>();
        try {
            for (Object skill : learned(p)) {
                if (s.sealed((ResourceLocation) skillGetId.invoke(skill))) continue;
                for (Object b : (List<?>) skillGetBonuses.invoke(skill)) if (type.isInstance(b)) out.add(b);
            }
        } catch (Throwable t) {
            return null;   // en cas de souci : comportement normal de PST plutôt qu'aucun bonus
        }
        return out;
    }

    /** Bonus d'objets PST suspendus pour ce joueur ? */
    public static boolean itemsSealed(Player p) {
        if (!(p instanceof ServerPlayer)) return false;
        Seal s = SEALS.get(p.getUUID());
        return s != null && s.items;
    }

    // ─── Sceau / levée ───

    private static CompoundTag persisted(ServerPlayer p) {
        CompoundTag root = p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** Sceau du joueur : en mémoire, sinon relu dans ses données persistantes (après une reconnexion ou une mort). */
    private static Seal current(ServerPlayer p) {
        Seal s = SEALS.get(p.getUUID());
        if (s != null) return s;
        CompoundTag pp = persisted(p);
        if (!pp.contains(TAG, Tag.TAG_COMPOUND)) return null;
        CompoundTag t = pp.getCompound(TAG);
        Set<String> trees = new LinkedHashSet<>();
        for (Tag x : t.getList("trees", Tag.TAG_STRING)) trees.add(x.getAsString());
        s = new Seal(trees, t.getBoolean("items"));
        SEALS.put(p.getUUID(), s);
        return s;
    }

    private static void save(ServerPlayer p, Seal s) {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (String tr : s.trees) l.add(StringTag.valueOf(tr));
        t.put("trees", l);
        t.putBoolean("items", s.items);
        persisted(p).put(TAG, t);
    }

    /** Retire les bonus d'attributs des compétences scellées (idempotent) ; ramène les PV au nouveau maximum. */
    private static void strip(ServerPlayer p, Seal s) throws Exception {
        s.skills = s.all() ? Set.of() : skillsOf(s.trees);
        List<?> l = learned(p);
        s.learned = l.size();
        for (Object skill : List.copyOf(l))
            if (s.sealed((ResourceLocation) skillGetId.invoke(skill))) skillRemove.invoke(skill, p);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void seal(ServerPlayer p, HordeConfigMultiData.PstSettings c) throws Exception {
        Set<String> trees = new LinkedHashSet<>();
        if (c.suspendedTrees != null) for (String t : c.suspendedTrees) if (t != null && !t.isBlank()) trees.add(t.trim());
        if (trees.isEmpty()) trees.add(ALL);
        Seal s = new Seal(trees, c.suspendItemBonuses);
        SEALS.put(p.getUUID(), s);
        save(p, s);
        strip(p, s);
        if (c.notifyPlayer) p.sendSystemMessage(WSLang.c("conquest.pst.sealed", names(trees)));
        WaveSurvivorMod.LOGGER.info("[Conquête] Passive Skill Tree scellé pour {} ({}).", p.getGameProfile().getName(), String.join(", ", trees));
    }

    /** Rétablit exactement ce qui a été scellé (arbres du sceau, pas ceux de la config actuelle). Ne soigne pas le joueur. */
    private static void unseal(ServerPlayer p, Seal s, boolean notify) throws Exception {
        s.skills = s.all() ? Set.of() : skillsOf(s.trees);
        float hp = p.getHealth();
        for (Object skill : List.copyOf(learned(p)))
            if (s.sealed((ResourceLocation) skillGetId.invoke(skill))) skillLearn.invoke(skill, p, false);
        SEALS.remove(p.getUUID());
        persisted(p).remove(TAG);
        p.setHealth(Math.min(hp, p.getMaxHealth()));
        if (notify) p.sendSystemMessage(WSLang.c("conquest.pst.restored"));
        WaveSurvivorMod.LOGGER.info("[Conquête] Passive Skill Tree rétabli pour {}.", p.getGameProfile().getName());
    }

    /** Nom lisible des arbres : skilltree:main_tree → Main. */
    private static String names(Set<String> trees) {
        if (trees.contains(ALL)) return WSLang.t("conquest.pst.all");
        List<String> out = new ArrayList<>();
        for (String t : trees) {
            String n = t.contains(":") ? t.substring(t.indexOf(':') + 1) : t;
            if (n.endsWith("_tree")) n = n.substring(0, n.length() - 5);
            n = n.replace('_', ' ');
            out.add(n.isEmpty() ? t : Character.toUpperCase(n.charAt(0)) + n.substring(1));
        }
        return String.join(", ", out);
    }

    /**
     * Met l'état du joueur en accord avec sa dimension et la config.
     * @param force repasse sur les attributs même sans changement (PST vient peut-être de les remettre)
     */
    public static void reconcile(ServerPlayer p, boolean force) {
        if (!init()) return;
        try {
            HordeConfigMultiData.PstSettings c = cfg();
            boolean want = c.suspendInConquest && p.level().dimension() == ConquestManager.DIM;
            Seal s = current(p);
            if (want && s == null) seal(p, c);
            else if (!want && s != null) unseal(p, s, c.notifyPlayer);
            else if (s != null) {
                int n = learned(p).size();
                if (n > s.learned && s.learned >= 0 && c.notifyPlayer) {   // compétence apprise à l'intérieur : sans effet jusqu'à la sortie
                    List<?> l = learned(p);
                    Object last = l.get(l.size() - 1);
                    s.skills = s.all() ? Set.of() : skillsOf(s.trees);
                    if (s.sealed((ResourceLocation) skillGetId.invoke(last))) p.sendSystemMessage(WSLang.c("conquest.pst.learned_sealed"));
                }
                if (force || n != s.learned) strip(p, s);
            }
        } catch (Throwable t) {
            WaveSurvivorMod.LOGGER.warn("[Conquête] Passive Skill Tree : réconciliation impossible pour {} ({}).", p.getGameProfile().getName(), t.toString());
        }
    }

    /** Événements (bus Forge), enregistrés seulement si PST est présent (WaveSurvivorMod). */
    public static final class PstEvents {

        @SubscribeEvent
        public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) reconcile(p, true);
        }

        @SubscribeEvent
        public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
            SEALS.remove(e.getEntity().getUUID());   // le sceau reste dans ses données persistantes
        }

        @SubscribeEvent
        public void onRespawn(PlayerEvent.PlayerRespawnEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) {
                SEALS.remove(p.getUUID());   // nouvelle entité : on relit l'état persistant
                reconcile(p, true);
            }
        }

        @SubscribeEvent
        public void onDimension(PlayerEvent.PlayerChangedDimensionEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) reconcile(p, true);
        }

        /** PST remet tous les bonus d'attributs à chaque entrée dans un monde : on repasse après lui. */
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onJoin(EntityJoinLevelEvent e) {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof ServerPlayer p) reconcile(p, true);
        }

        /** Filet de sécurité + compétences apprises à l'intérieur (toutes les 10 ticks). */
        @SubscribeEvent
        public void onTick(TickEvent.ServerTickEvent e) {
            if (e.phase != TickEvent.Phase.END || e.getServer().getTickCount() % 10 != 0) return;
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) reconcile(p, false);
        }
    }
}
