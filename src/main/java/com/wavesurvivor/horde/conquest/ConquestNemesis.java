package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.boss.BossDirector;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/**
 * 2.2 — Le Némésis de la Conquête (docs/conquete/nemesis/FICHE_NEMESIS.md) : un lieutenant nommé qui naît dans une forteresse,
 * fuit sous 30 % de PV (2 fois), revient plus fort avec un affixe qui contre ce qui l'a blessé, nargue le dernier joueur qui l'a
 * touché, et se bat jusqu'à la mort au rang 3. Son repaire est marqué d'un crâne sur la carte dès sa fuite.
 * État de la partie : sauvegardé avec la session de Conquête (reprise après redémarrage).
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestNemesis {

    private ConquestNemesis() {}

    public static final String TAG = "ws_nemesis";
    /** Rang du combat final (2 fuites avant). */
    public static final int FINAL_RANK = 3;
    private static final int FIRSTS = 12, EPITHETS = 10;
    private static final Random RNG = new Random();

    /** Ce qui l'a blessé (et l'affixe qu'il en tire à son retour). */
    enum Hurt {
        PROJECTILE(BossDirector.Affix.REFLECTOR), MELEE(BossDirector.Affix.ARMORED), FIRE(BossDirector.Affix.INFERNAL),
        MAGIC(BossDirector.Affix.BLINKING), EXPLOSION(BossDirector.Affix.VOLATILE), FROST(BossDirector.Affix.GLACIAL);

        final BossDirector.Affix affix;

        Hurt(BossDirector.Affix a) { affix = a; }

        String key() { return name().toLowerCase(Locale.ROOT); }
    }

    // ─── État de la partie (sauvegardé) ───

    private static boolean alive;
    private static String entityType = "", entityName = "";
    private static int first, epithet, rank;
    /** Affixe dont il tire son surnom actuel (vide = surnom de naissance). */
    private static String epithetAffix = "";
    private static final List<BossDirector.Affix> AFFIXES = new ArrayList<>();
    private static final EnumMap<Hurt, Float> DMG = new EnumMap<>(Hurt.class);
    private static String lastHitName = "", lastHurt = "";
    private static UUID lastHit;
    private static int kills;
    /** Repaire : îles marquées d'un crâne, rangée visée, nombre d'esquives (au bout de 2 : toute la rangée). */
    private static final Set<Integer> LAIRS = new HashSet<>();
    private static int lairRow = -1, dodges;
    /** Forteresse (numéro) où il apparaît, et à quel étage ; −1 = nulle part. */
    private static int dueN = -1, dueFloor = -1;
    /** Némésis revenu d'une partie précédente : forteresse où il aurait dû reparaître (−1 = aucun) ; identifiant durable. */
    private static int returnN = -1;
    private static String nemId = "";
    /** Dernière île traitée à l'arrivée, dernière forteresse où sa naissance a été tirée. */
    private static int processedNode = -1, rolledN = -1;
    /** Némésis abattus pendant la partie : trophées donnés en fin de run. */
    private static final List<CompoundTag> TROPHIES = new ArrayList<>();

    // ─── En jeu (non sauvegardé) ───

    private static UUID entity;
    private static ServerBossEvent bar;
    private static long fleeAt = -1;

    // ─── Réglages ───

    private static int from() { return Math.max(1, ConquestRules.cfg().nemesisFrom); }

    private static int chance() { return Math.max(0, ConquestRules.cfg().nemesisChance); }

    // ─── Nom ───

    /** Nom affiché (« Vrask l'Écorcheur »), dans la langue du serveur. */
    public static String name() {
        String ep = epithetAffix.isEmpty() ? WSLang.t("conquest.nemesis.epithet." + epithet) : WSLang.t("conquest.nemesis.epithet.affix." + epithetAffix);
        return WSLang.t("conquest.nemesis.name", WSLang.t("conquest.nemesis.first." + first), ep);
    }

    private static Component nameC() { return Component.literal(name()).withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD); }

    // ─── Carte ───

    /** Un crâne sur cette île (repaire du Némésis) ? */
    public static boolean lurks(int nodeId) { return alive && LAIRS.contains(nodeId); }

    /** Drapeaux de carte d'une île : bit 0 = il rôde ici, bit 1 = ce sera le combat final. */
    public static int mapFlags(int nodeId) { return !lurks(nodeId) ? 0 : 1 | (rank >= FINAL_RANK ? 2 : 0); }

    /** Marque le repaire à partir de la rangée {@code row} : une île de forteresse au hasard, ou toutes (après 2 esquives). */
    private static void mark(int row, boolean all) {
        LAIRS.clear();
        for (int r = row; r < row + 6; r++) {
            List<Integer> c = ConquestMap.lairCandidates(r);
            if (c.isEmpty()) continue;
            if (all) LAIRS.addAll(c);
            else LAIRS.add(c.get(RNG.nextInt(c.size())));
            lairRow = r;
            return;
        }
        lairRow = -1;
    }

    /** L'équipe arrive sur une île (forteresse ou étape) : repaire atteint, ou esquivé (il se déplace plus loin). */
    static void onArrive(int nodeId, int row) {
        if (!alive || nodeId == processedNode) return;
        processedNode = nodeId;
        if (dueN >= 0 || returnN > 0) return;
        if (LAIRS.isEmpty() || lairRow < 0) {   // aucun repaire (rien trouvé plus loin) : il en cherche un à partir d'ici
            mark(row + 1, dodges >= 2);
            return;
        }
        if (LAIRS.contains(nodeId)) {
            LAIRS.clear();
            dueN = 0;   // fixé au début de la forteresse (numéro réel)
            return;
        }
        if (row >= lairRow) {   // esquivé : il rôde un peu plus loin ; à la 3e fois, toute la rangée
            dodges++;
            mark(row + 1, dodges >= 2);
        }
    }

    // ─── Forteresse ───

    /** Début d'une forteresse (après la remise à zéro de la précédente) : naissance éventuelle, étage d'apparition. */
    static void onFortress(MinecraftServer server, ConquestFortress f) {
        removeBar();
        entity = null;
        fleeAt = -1;
        if (f == null || chance() <= 0 && !alive) return;
        boolean boss = f.type == ConquestMap.Type.BOSS;
        // Revenu d'une partie précédente : il se montre (crâne) deux forteresses avant celle où il aurait dû reparaître
        if (alive && returnN > 0 && f.n >= returnN - 2) {
            returnN = -1;
            processedNode = ConquestMap.curId();
            mark(ConquestMap.curRow() + 2, false);
            EventFeedPacket.toAll(server, WSLang.c("conquest.nemesis.feed_gone", name()), "minecraft:wither_skeleton_skull", EventFeedPacket.DANGER, true);
        }
        onArrive(ConquestMap.curId(), ConquestMap.curRow());
        if (alive && dueN == 0) dueN = boss ? -1 : f.n;
        if (!alive && !boss && f.n >= from() && rolledN != f.n) {
            rolledN = f.n;
            if (RNG.nextInt(100) < chance()) birth();
            if (alive) dueN = f.n;
        }
        if (dueN == f.n) {
            if (dueFloor < 0 || dueFloor >= f.gen.floorsCount) dueFloor = pickFloor(f);
            if (dueFloor < 0) {   // aucun étage où il compte (tous des objectifs sans « tout tuer ») : il attendra plus loin
                dueN = -1;
                mark(ConquestMap.curRow() + 1, dodges >= 2);
            }
        }
    }

    /** Étage d'apparition : pas le premier si possible, et un étage où il faut tout abattre (Nettoyer, Contre la montre). */
    private static int pickFloor(ConquestFortress f) {
        List<Integer> ok = new ArrayList<>();
        for (FortressGen.Floor fl : f.gen.floors)
            if (fl.objective == FortressGen.Objective.CLEAR || fl.objective == FortressGen.Objective.TIMED) ok.add(fl.k);
        if (ok.size() > 1) ok.remove(Integer.valueOf(0));
        return ok.isEmpty() ? -1 : ok.get(RNG.nextInt(ok.size()));
    }

    private static void birth() {
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(Math.max(1, ConquestRun.fortress() == null ? 1 : ConquestRun.fortress().n), 1));
        HordeEntity best = null;
        for (HordeEntity t : pool) if (best == null || ConquestRules.cost(t) > ConquestRules.cost(best)) best = t;
        if (best == null) return;
        alive = true;
        nemId = UUID.randomUUID().toString();
        returnN = -1;
        entityType = best.entityType;
        entityName = best.customName == null ? "" : best.customName;
        first = RNG.nextInt(FIRSTS);
        epithet = RNG.nextInt(EPITHETS);
        epithetAffix = "";
        rank = 1;
        AFFIXES.clear();
        List<BossDirector.Affix> pool2 = new ArrayList<>(List.of(BossDirector.Affix.values()));
        pool2.remove(BossDirector.Affix.VAMPIRIC);
        pool2.remove(BossDirector.Affix.REGENERATING);
        AFFIXES.add(pool2.get(RNG.nextInt(pool2.size())));
        DMG.clear();
        lastHit = null;
        lastHitName = "";
        lastHurt = "";
        kills = 0;
        LAIRS.clear();
        lairRow = -1;
        dodges = 0;
        dueFloor = -1;
        WaveSurvivorMod.LOGGER.info("[Conquête] Un Némésis est né : {} ({}).", name(), entityType);
    }

    /** Début d'un étage : il sort du sol dans la plus grande salle de combat. Rend son UUID (compte dans l'objectif) ou null. */
    static UUID onFloorStart(ServerLevel l, ConquestFortress f, int k) {
        if (!alive || f == null || dueN != f.n || dueFloor != k || k >= f.gen.floorsCount) return null;
        FortressGen.Room room = null;
        for (FortressGen.Room r : f.gen.floors.get(k).rooms)
            if ((r.kind == FortressGen.Kind.COMBAT || r.kind == FortressGen.Kind.GALLERY) && (room == null || r.sx * r.sz > room.sx * room.sz)) room = r;
        if (room == null) return null;
        BlockPos at = ConquestRun.spot(room, true);
        if (at == null) return null;
        var c = ConquestRules.cfg();
        double hp = c.nemesisHpMult * (1 + 0.4 * (rank - 1)), dmg = c.nemesisDamageMult * (1 + 0.15 * (rank - 1));
        LivingEntity le = ConquestRun.spawnUnit(l, ConquestRules.findEntity(entityType, entityName), at, hp, dmg, false);
        if (le == null) return null;
        le.setCustomName(nameC());
        le.setCustomNameVisible(true);
        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
        le.getPersistentData().putBoolean(TAG, true);
        le.getPersistentData().putBoolean("ws_elite", true);
        le.getPersistentData().putBoolean("ws_revenant", true);   // jamais ressuscité
        if (le instanceof Mob m) m.setPersistenceRequired();
        if (c.eliteSkills != null && !c.eliteSkills.isEmpty()) {
            List<String> p = new ArrayList<>(c.eliteSkills);
            Collections.shuffle(p, RNG);
            com.wavesurvivor.horde.skill.SkillManager.registerUnitSkills(le.getUUID(), le.getName().getString(), p.subList(0, Math.min(1 + rank, p.size())), null);
        }
        BossDirector.registerAffixes(le, AFFIXES);
        entity = le.getUUID();
        fleeAt = -1;
        DMG.clear();
        bar = new ServerBossEvent(nameC().copy().append(Component.literal(affixLine())), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        for (ServerPlayer p : l.players()) bar.addPlayer(p);
        ConquestFx.rise(l, le, 40);
        // Entrée : titre (son nom) et réplique (première rencontre, retour qui vise le dernier frappeur, ou combat final)
        String line;
        if (rank == 1) line = WSLang.t("conquest.nemesis.intro." + RNG.nextInt(3));
        else if (rank >= FINAL_RANK) line = WSLang.t("conquest.nemesis.final", who());
        else if (kills > 0 && RNG.nextBoolean()) line = WSLang.t("conquest.nemesis.taunt.kill", who());
        else line = WSLang.t("conquest.nemesis.taunt." + (lastHurt.isEmpty() ? "melee" : lastHurt), who());
        for (ServerPlayer p : l.players()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(nameC()));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("« " + line + " »").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC)));
        }
        l.playSound(null, at, SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.6f, 0.6f);
        if (rank == 1) ConquestChronicle.event("nemesis", "chronicle.ev.nem_born", name(), f.n);
        else ConquestChronicle.event("nemesis", rank >= FINAL_RANK ? "chronicle.ev.nem_final" : "chronicle.ev.nem_back", name(), f.n, rank);
        EventFeedPacket.toAll(l.getServer(), WSLang.c(rank >= FINAL_RANK ? "conquest.nemesis.feed_final" : rank == 1 ? "conquest.nemesis.feed_birth" : "conquest.nemesis.feed_back",
                name(), rank), "minecraft:wither_skeleton_skull", EventFeedPacket.DANGER, true);
        WaveSurvivorMod.LOGGER.info("[Conquête] Némésis {} (rang {}, affixes {}) à l'étage {}.", name(), rank, AFFIXES, k + 1);
        return entity;
    }

    private static String who() { return lastHitName.isEmpty() ? WSLang.t("conquest.nemesis.you") : lastHitName; }

    private static String affixLine() {
        if (AFFIXES.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(" [");
        for (int i = 0; i < AFFIXES.size(); i++) sb.append(i > 0 ? " · " : "").append(AFFIXES.get(i).label());
        return sb.append("] ").append(WSLang.t("conquest.nemesis.rank", rank)).toString();
    }

    // ─── Combat ───

    private static Hurt classify(DamageSource src) {
        String path = src.typeHolder().unwrapKey().map(k -> k.location().toString()).orElse("");
        if (path.startsWith("irons_spellbooks:")) {
            if (path.contains("fire")) return Hurt.FIRE;
            if (path.contains("ice") || path.contains("frost")) return Hurt.FROST;
            return Hurt.MAGIC;
        }
        if (src.is(DamageTypeTags.IS_FIRE)) return Hurt.FIRE;
        if (src.is(DamageTypeTags.IS_EXPLOSION)) return Hurt.EXPLOSION;
        if (src.is(DamageTypeTags.IS_FREEZING)) return Hurt.FROST;
        if (src.is(DamageTypeTags.IS_PROJECTILE) || src.getDirectEntity() instanceof Projectile) return Hurt.PROJECTILE;
        if (src.is(DamageTypeTags.WITCH_RESISTANT_TO) || path.endsWith("magic")) return Hurt.MAGIC;
        return Hurt.MELEE;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent e) {
        LivingEntity le = e.getEntity();
        if (!le.getPersistentData().getBoolean(TAG) || entity == null || !le.getUUID().equals(entity)) return;
        if (fleeAt > 0) { e.setCanceled(true); return; }
        Entity who = com.wavesurvivor.horde.rewards.KillTracker.creditedKiller(le, e.getSource());
        if (who instanceof ServerPlayer p) {
            lastHit = p.getUUID();
            lastHitName = p.getGameProfile().getName();
        }
        Hurt h = classify(e.getSource());
        DMG.merge(h, e.getAmount(), Float::sum);
        if (rank < FINAL_RANK) {
            float floor = le.getMaxHealth() * 0.3f;
            if (le.getHealth() - e.getAmount() <= floor) {
                e.setAmount(Math.max(0, le.getHealth() - floor));
                startFlee(le);
            }
        }
    }

    private static void startFlee(LivingEntity le) {
        if (!(le.level() instanceof ServerLevel l)) return;
        fleeAt = l.getServer().getTickCount() + 30;
        le.setInvulnerable(true);
        if (le instanceof Mob m) m.setNoAi(true);
        Hurt h = dominant();
        lastHurt = h.key();
        String line = WSLang.t("conquest.nemesis.flee." + h.key(), who());
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.nemesis.feed_flee", name(), line), "minecraft:wither_skeleton_skull", EventFeedPacket.DANGER, true);
        ServerPlayer target = lastHit == null ? null : l.getServer().getPlayerList().getPlayer(lastHit);
        if (target != null) {
            target.connection.send(new ClientboundSetTitlesAnimationPacket(5, 50, 15));
            target.connection.send(new ClientboundSetTitleTextPacket(Component.literal(" ")));
            target.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("« " + line + " »").withStyle(ChatFormatting.RED, ChatFormatting.ITALIC)));
        }
        l.playSound(null, le.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.6f, 0.7f);
        ConquestChronicle.event("nemesis", "chronicle.ev.nem_flee", name(), who());
    }

    private static Hurt dominant() {
        Hurt best = Hurt.MELEE;
        float bv = -1;
        for (var en : DMG.entrySet()) if (en.getValue() > bv) { bv = en.getValue(); best = en.getKey(); }
        return best;
    }

    /** Fin de la fuite : fumée, il disparaît, laisse un lambeau ; rang +1, affixe qui contre ce qui l'a blessé, crâne sur la carte. */
    private static void vanish(ServerLevel l, LivingEntity le) {
        double x = le.getX(), y = le.getY() + le.getBbHeight() * 0.5, z = le.getZ();
        l.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 60, 0.6, 0.8, 0.6, 0.05);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, y, z, 20, 0.4, 0.6, 0.4, 0.02);
        l.playSound(null, le.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.HOSTILE, 1.6f, 0.6f);
        ItemStack scrap = com.wavesurvivor.horde.conquest.NemesisItem.scrap(name());
        if (!scrap.isEmpty()) {
            ItemEntity it = new ItemEntity(l, x, le.getY() + 0.5, z, scrap);
            it.setUnlimitedLifetime();
            l.addFreshEntity(it);
        }
        le.discard();
        removeBar();
        entity = null;
        fleeAt = -1;
        Hurt h = Hurt.valueOf(lastHurt.toUpperCase(Locale.ROOT));
        BossDirector.Affix gain = h.affix;
        if (AFFIXES.contains(gain)) gain = !AFFIXES.contains(BossDirector.Affix.BERSERKER) ? BossDirector.Affix.BERSERKER
                : !AFFIXES.contains(BossDirector.Affix.SWIFT) ? BossDirector.Affix.SWIFT : null;
        if (gain != null) {
            AFFIXES.add(gain);
            epithetAffix = gain.id;
        }
        rank++;
        DMG.clear();
        dueN = -1;
        dueFloor = -1;
        dodges = 0;
        mark(ConquestMap.curRow() + 2, false);   // jamais la forteresse suivante : on souffle
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.nemesis.feed_gone", name()), "minecraft:wither_skeleton_skull", EventFeedPacket.DANGER, false);
        WaveSurvivorMod.LOGGER.info("[Conquête] Némésis en fuite : {} (rang {}, affixes {}), repaire rangée {}.", name(), rank, AFFIXES, lairRow);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (le instanceof ServerPlayer && ConquestManager.member(le.getUUID())) {   // il note ses victimes (réplique moqueuse au retour)
            Entity src = e.getSource().getEntity();
            if (src != null && src.getPersistentData().getBoolean(TAG)) kills++;
            return;
        }
        if (!le.getPersistentData().getBoolean(TAG) || entity == null || !le.getUUID().equals(entity) || !(le.level() instanceof ServerLevel l)) return;
        slain(l, le);
    }

    /** Abattu : annonce, PR pour l'équipe, trophée de fin de run. Un nouveau Némésis pourra naître plus tard. */
    private static void slain(ServerLevel l, LivingEntity le) {
        String nm = name();
        removeBar();
        entity = null;
        CompoundTag t = new CompoundTag();
        t.putString("name", nm);
        t.putInt("rank", rank);
        t.putInt("n", ConquestRun.fortress() == null ? 0 : ConquestRun.fortress().n);
        ListTag af = new ListTag();
        for (BossDirector.Affix a : AFFIXES) af.add(StringTag.valueOf(a.id));
        t.put("affixes", af);
        TROPHIES.add(t);
        int pr = Math.max(0, ConquestRules.cfg().nemesisKillPr) * Math.max(1, rank) / FINAL_RANK;
        for (ServerPlayer p : l.players()) {
            if (!ConquestManager.member(p.getUUID())) continue;
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(WSLang.c("conquest.nemesis.slain_title").copy().withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(nm).withStyle(ChatFormatting.DARK_RED)));
            if (pr > 0) { com.wavesurvivor.horde.renaissance.RenaissanceStore.addPoints(p, pr); ConquestChronicle.pr(p, pr); }
        }
        l.playSound(null, le.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1.2f, 1f);
        ConquestChronicle.nemesisSlainBy(lastHitName);
        ConquestChronicle.event("nemesis", "chronicle.ev.nem_slain", nm, rank, who());
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.nemesis.feed_slain", nm, pr), "minecraft:wither_skeleton_skull", EventFeedPacket.BLESSING, true);
        alive = false;
        LAIRS.clear();
        lairRow = -1;
        dueN = -1;
        dueFloor = -1;
        AFFIXES.clear();
        WaveSurvivorMod.LOGGER.info("[Conquête] Némésis abattu : {} (rang {}).", nm, rank);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || entity == null) return;
        MinecraftServer server = e.getServer();
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (l == null) return;
        Entity ent = l.getEntity(entity);
        if (!(ent instanceof LivingEntity le) || !le.isAlive()) {
            if (ent == null || ent.isRemoved()) { removeBar(); entity = null; fleeAt = -1; }
            return;
        }
        long now = server.getTickCount();
        if (fleeAt > 0) {
            if (now % 3 == 0) l.sendParticles(ParticleTypes.SMOKE, le.getX(), le.getY() + 1, le.getZ(), 6, 0.4, 0.6, 0.4, 0.02);
            if (now >= fleeAt) vanish(l, le);
            return;
        }
        if (bar != null) {
            bar.setProgress(Math.max(0, Math.min(1, le.getHealth() / Math.max(1f, le.getMaxHealth()))));
            if (now % 20 == 0) for (ServerPlayer p : l.players()) if (!bar.getPlayers().contains(p)) bar.addPlayer(p);
        }
        // Il s'acharne sur le dernier joueur qui l'a touché
        if (now % 20 == 0 && lastHit != null && le instanceof Mob m) {
            ServerPlayer p = server.getPlayerList().getPlayer(lastHit);
            if (p != null && p.level() == l && p.isAlive() && !p.isSpectator() && p.distanceToSqr(le) < 24 * 24 && m.getTarget() != p) m.setTarget(p);
        }
    }

    private static void removeBar() {
        if (bar != null) bar.removeAllPlayers();
        bar = null;
    }

    // ─── Fin de partie ───

    /** Trophées de la partie (un par Némésis abattu), donnés à chaque joueur en fin de run. */
    static List<ItemStack> endItems() {
        List<ItemStack> out = new ArrayList<>();
        for (CompoundTag t : TROPHIES) {
            ItemStack st = NemesisItem.trophy(t);
            if (!st.isEmpty()) out.add(st);
        }
        return out;
    }

    /** Fin de partie : tout s'efface. */
    static void reset() {
        removeBar();
        entity = null;
        fleeAt = -1;
        alive = false;
        entityType = "";
        entityName = "";
        rank = 0;
        epithetAffix = "";
        AFFIXES.clear();
        DMG.clear();
        lastHit = null;
        lastHitName = "";
        lastHurt = "";
        kills = 0;
        LAIRS.clear();
        lairRow = -1;
        dodges = 0;
        dueN = -1;
        dueFloor = -1;
        processedNode = -1;
        rolledN = -1;
        returnN = -1;
        nemId = "";
        TROPHIES.clear();
    }

    // ─── Sauvegarde ───

    static CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("alive", alive);
        t.putString("type", entityType);
        t.putString("ename", entityName);
        t.putInt("first", first);
        t.putInt("epithet", epithet);
        t.putString("epAffix", epithetAffix);
        t.putInt("rank", rank);
        ListTag af = new ListTag();
        for (BossDirector.Affix a : AFFIXES) af.add(StringTag.valueOf(a.name()));
        t.put("affixes", af);
        t.putString("lastHitName", lastHitName);
        if (lastHit != null) t.putUUID("lastHit", lastHit);
        t.putString("lastHurt", lastHurt);
        t.putInt("kills", kills);
        t.putIntArray("lairs", LAIRS.stream().mapToInt(Integer::intValue).toArray());
        t.putInt("lairRow", lairRow);
        t.putInt("dodges", dodges);
        t.putInt("dueN", dueN);
        t.putInt("dueFloor", dueFloor);
        t.putInt("processed", processedNode);
        t.putInt("rolled", rolledN);
        t.putInt("returnN", returnN);
        t.putString("id", nemId);
        ListTag tr = new ListTag();
        tr.addAll(TROPHIES);
        t.put("trophies", tr);
        return t;
    }

    static void load(CompoundTag t) {
        reset();
        if (t == null || t.isEmpty()) return;
        alive = t.getBoolean("alive");
        entityType = t.getString("type");
        entityName = t.getString("ename");
        first = Math.floorMod(t.getInt("first"), FIRSTS);
        epithet = Math.floorMod(t.getInt("epithet"), EPITHETS);
        epithetAffix = t.getString("epAffix");
        rank = t.getInt("rank");
        for (Tag a : t.getList("affixes", Tag.TAG_STRING))
            try { AFFIXES.add(BossDirector.Affix.valueOf(a.getAsString())); } catch (IllegalArgumentException ignored) { }
        lastHitName = t.getString("lastHitName");
        lastHit = t.hasUUID("lastHit") ? t.getUUID("lastHit") : null;
        lastHurt = t.getString("lastHurt");
        kills = t.getInt("kills");
        for (int id : t.getIntArray("lairs")) LAIRS.add(id);
        lairRow = t.getInt("lairRow");
        dodges = t.getInt("dodges");
        dueN = t.getInt("dueN");
        dueFloor = t.getInt("dueFloor");
        processedNode = t.getInt("processed");
        rolledN = t.getInt("rolled");
        returnN = t.contains("returnN") ? t.getInt("returnN") : -1;
        nemId = t.getString("id");
        for (Tag x : t.getList("trophies", Tag.TAG_COMPOUND)) TROPHIES.add((CompoundTag) x);
    }

    // ─── Mémoire entre les parties ───

    /** Fiche durable d'un Némésis encore vivant (pour une prochaine partie). */
    private static CompoundTag memoryTag(int backAt) {
        CompoundTag t = new CompoundTag();
        t.putString("id", nemId.isEmpty() ? UUID.randomUUID().toString() : nemId);
        t.putString("type", entityType);
        t.putString("ename", entityName);
        t.putInt("first", first);
        t.putInt("epithet", epithet);
        t.putString("epAffix", epithetAffix);
        t.putInt("rank", Math.max(1, rank));
        ListTag af = new ListTag();
        for (BossDirector.Affix a : AFFIXES) af.add(StringTag.valueOf(a.name()));
        t.put("affixes", af);
        t.putString("lastHitName", lastHitName);
        t.putString("lastHurt", lastHurt);
        t.putInt("kills", kills);
        t.putInt("returnN", Math.max(1, backAt));
        return t;
    }

    /**
     * Fin de partie (encaisser ou game over) : un Némésis pas abattu est gardé pour chaque joueur de l'équipe, avec la forteresse
     * où il aurait dû reparaître (la prochaine rencontre prévue).
     */
    static void remember(MinecraftServer server, java.util.Collection<UUID> team) {
        if (!alive || team.isEmpty()) return;
        ConquestFortress f = ConquestRun.fortress();
        int n = f == null ? 1 : f.n;
        int backAt = dueN > 0 ? dueN : lairRow >= 0 ? n + Math.max(1, lairRow - ConquestMap.curRow()) : returnN > 0 ? returnN : n + 2;
        CompoundTag t = memoryTag(backAt);
        Memory mem = Memory.get(server);
        for (UUID id : team) mem.put(id, t);
        WaveSurvivorMod.LOGGER.info("[Conquête] Némésis {} gardé pour une prochaine partie (forteresse {}).", name(), backAt);
    }

    /**
     * Début d'une nouvelle partie : parmi les Némésis laissés en vie par les joueurs présents, l'un revient (au hasard). Il reprend
     * son rang et ses affixes, et reparaîtra vers la forteresse où il aurait dû reparaître (crâne sur la carte deux forteresses avant).
     */
    static void recall(MinecraftServer server, java.util.Collection<UUID> team) {
        if (alive || team.isEmpty()) return;
        Memory mem = Memory.get(server);
        Map<String, CompoundTag> pool = new LinkedHashMap<>();
        for (UUID id : team) for (CompoundTag t : mem.of(id)) pool.putIfAbsent(t.getString("id"), t);
        if (pool.isEmpty()) return;
        List<CompoundTag> l = new ArrayList<>(pool.values());
        CompoundTag t = l.get(RNG.nextInt(l.size()));
        mem.removeEverywhere(t.getString("id"));   // il est de cette partie : s'il survit encore, il sera regardé à la fin
        alive = true;
        nemId = t.getString("id");
        entityType = t.getString("type");
        entityName = t.getString("ename");
        first = Math.floorMod(t.getInt("first"), FIRSTS);
        epithet = Math.floorMod(t.getInt("epithet"), EPITHETS);
        epithetAffix = t.getString("epAffix");
        rank = Math.max(1, Math.min(FINAL_RANK, t.getInt("rank")));
        AFFIXES.clear();
        for (Tag a : t.getList("affixes", Tag.TAG_STRING))
            try { AFFIXES.add(BossDirector.Affix.valueOf(a.getAsString())); } catch (IllegalArgumentException ignored) { }
        lastHitName = t.getString("lastHitName");
        lastHurt = t.getString("lastHurt");
        kills = t.getInt("kills");
        returnN = Math.max(1, t.getInt("returnN"));
        dueN = -1;
        dueFloor = -1;
        LAIRS.clear();
        lairRow = -1;
        dodges = 0;
        EventFeedPacket.toAll(server, WSLang.c("conquest.nemesis.feed_recall", name(), returnN), "minecraft:wither_skeleton_skull", EventFeedPacket.DANGER, true);
        ConquestChronicle.event("nemesis", "chronicle.ev.nem_recall", name(), returnN);
        WaveSurvivorMod.LOGGER.info("[Conquête] Le Némésis {} revient d'une partie précédente (rang {}, forteresse {}).", name(), rank, returnN);
    }

    /** Némésis gardés par joueur (5 au plus chacun). */
    static final class Memory extends net.minecraft.world.level.saveddata.SavedData {
        private final CompoundTag data;

        private Memory(CompoundTag d) { data = d; }

        static Memory get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(t -> new Memory(t.getCompound("players")), () -> new Memory(new CompoundTag()),
                    "wavesurvivor_conquest_nemeses");
        }

        List<CompoundTag> of(UUID id) {
            List<CompoundTag> out = new ArrayList<>();
            for (Tag x : data.getList(id.toString(), Tag.TAG_COMPOUND)) out.add((CompoundTag) x);
            return out;
        }

        void put(UUID id, CompoundTag t) {
            ListTag l = data.getList(id.toString(), Tag.TAG_COMPOUND);
            for (int i = l.size() - 1; i >= 0; i--) if (l.getCompound(i).getString("id").equals(t.getString("id"))) l.remove(i);
            l.add(0, t.copy());
            while (l.size() > 5) l.remove(l.size() - 1);
            data.put(id.toString(), l);
            setDirty();
        }

        void removeEverywhere(String nid) {
            for (String k : data.getAllKeys()) {
                ListTag l = data.getList(k, Tag.TAG_COMPOUND);
                for (int i = l.size() - 1; i >= 0; i--) if (l.getCompound(i).getString("id").equals(nid)) l.remove(i);
                data.put(k, l);
            }
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag t) {
            t.put("players", data);
            return t;
        }
    }

    // ─── Test ───

    /** /ws conquest nemesis : fait naître un Némésis tout de suite (il apparaîtra au prochain étage « tout abattre » de cette forteresse). */
    public static boolean forceHere() {
        ConquestFortress f = ConquestRun.fortress();
        if (f == null) return false;
        if (!alive) birth();
        if (!alive) return false;
        LAIRS.clear();
        dueN = f.n;
        dueFloor = -1;
        int cur = Math.max(0, ConquestRun.currentFloor() + 1);
        for (FortressGen.Floor fl : f.gen.floors)
            if (fl.k >= cur && (fl.objective == FortressGen.Objective.CLEAR || fl.objective == FortressGen.Objective.TIMED)) { dueFloor = fl.k; break; }
        return dueFloor >= 0;
    }

    /** /ws conquest nemesis rank : passe directement au rang suivant (test des retours et du combat final). */
    public static void forceRank(int r) {
        if (!alive) return;
        rank = Math.max(1, Math.min(FINAL_RANK, r));
    }
}
