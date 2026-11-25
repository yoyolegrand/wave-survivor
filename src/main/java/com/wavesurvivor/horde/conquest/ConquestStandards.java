package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.skill.DelayedActionScheduler;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.ConquestBannerPackets;
import com.wavesurvivor.network.NetworkHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.ArrowLooseEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — Étendards en jeu (§2 ter) : bonus passif (3 paliers), traits choisis (niveaux 3, 6, 9), maîtrise (niveau 10, passive ou par la
 * touche d'étendard), expérience gagnée et déblocages. L'état de chaque joueur pour la partie est figé au début de la partie
 * ({@link #activate}) et retiré à la sortie ({@link #deactivate}). Tous les effets ne valent que dans la dimension de la Conquête.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestStandards {

    private ConquestStandards() {}

    private static final Random RNG = new Random();

    /** État d'un joueur pour la partie en cours. */
    static final class Run {
        final ConquestBanner banner;
        final int level;
        /** Trait choisi à chaque palier (−1 = pas encore débloqué). */
        final int[] traits = {-1, -1, -1};
        int floorBreath = -1, floorMastery = -1, fortressMastery = -1, fortressLastStand = -1;
        boolean survivorUsed, ancientGiven, grandWork, volley, thrifty;
        int livesLost, relief, conquests;
        /** 2.2 — Larcin (Pillard) : étage et objets déjà lâchés ; Riposte / Carnage (Guerrier) ; Vétéran des campagnes ; cor du Héraut. */
        int larcinFloor = -99, larcinCount, campaign;
        boolean lostThisFortress;
        long riposteUntil, lastCarnage;
        final long[] hornReady = new long[3];
        /** Expérience de l'étendard au début de la partie (animation de fin de partie). */
        int xpStart;
        long shieldDone;
        /** 2.2 — Doctrine figée au début de la partie : voie (−1 = aucune), palier, renfort du passif ; Bastion (1 fois par étage). */
        int path = -1, prank, boost, floorBastion = -1;
        /** 2.2 — Partition de guerre : la prochaine sonnerie dure 2 fois plus longtemps et ne lance pas de recharge. */
        boolean scoreReady;
        /** 2.2 — Doctrine des autres étendards : Dernier rempart (×2), Fureur, tir chargé, Archimage, Sursis (×2), Briscard, maîtrise ×2, coffres. */
        int lastStands, furyStacks, mageStacks, mageGen, reprieves, vetStacks, vetFloor = -99, masteryUses, floorMana = -1;
        long furyUntil;
        boolean chargedShot;
        final Set<BlockPos> chests = new HashSet<>();
        final List<BlockPos> flair = new ArrayList<>();
        long flairUntil;
        Map<MobEffect, Integer> before;

        Run(ConquestBanner banner, int level) {
            this.banner = banner;
            this.level = level;
        }
    }

    private static final Map<UUID, Run> RUNS = new HashMap<>();

    static Run run(Player p) { return p == null ? null : RUNS.get(p.getUUID()); }

    /** Trait {@code choice} du palier {@code tier} de l'étendard {@code b} actif chez ce joueur ? */
    static boolean has(Player p, ConquestBanner b, int tier, int choice) {
        Run r = run(p);
        return r != null && r.banner == b && r.traits[tier] == choice && p.level().dimension() == ConquestManager.DIM;
    }

    /** 2.2 — Voies de la Doctrine (Croisé : Lumière, Bastion, Zèle). */
    static final int LIGHT = 0, BASTION = 1, ZEAL = 2;

    /** La voie {@code path} de l'étendard {@code b} est-elle active chez ce joueur, au moins au palier {@code rank} ? */
    static boolean voie(Player p, ConquestBanner b, int path, int rank) {
        Run r = run(p);
        return r != null && r.banner == b && r.path == path && r.prank >= rank && p.level().dimension() == ConquestManager.DIM;
    }

    /** Voie du Croisé. */
    static boolean voie(Player p, int path, int rank) { return voie(p, ConquestBanner.CRUSADER, path, rank); }

    private static final ConquestBanner WAR = ConquestBanner.WARRIOR, ARC = ConquestBanner.ARCHER, MAG = ConquestBanner.MAGE, RAI = ConquestBanner.RAIDER,
            ALC = ConquestBanner.ALCHEMIST, VET = ConquestBanner.VETERAN, HER = ConquestBanner.HERALD;

    /** Valeur du passif avec le renfort de la Doctrine (+50 % par point). */
    static double passiveOf(Player p, ConquestBanner b, int tier, int idx) {
        Run r = run(p);
        return ConquestRules.passive(b, tier, idx) * (1 + 0.5 * (r != null && r.banner == b ? r.boost : 0));
    }

    static boolean mastery(Player p, ConquestBanner b) {
        Run r = run(p);
        return r != null && r.banner == b && r.level >= 10 && p.level().dimension() == ConquestManager.DIM;
    }

    /** Butin gras (Pillard, trait du niveau 9) : un objet de plus dans chaque coffre (dans SA part pour les coffres par joueur). */
    static boolean fatLoot(Player p) { return has(p, ConquestBanner.RAIDER, 2, 1); }

    static int tier(Player p, ConquestBanner b) {
        Run r = run(p);
        return r != null && r.banner == b ? ConquestProfile.passiveTier(r.level) : -1;
    }

    /** 2.2 — Savoir-faire : ce joueur porte-t-il cet étendard, au moins à ce niveau, dans la Conquête ? */
    public static boolean knows(ServerPlayer p, ConquestBanner b, int lv) {
        Run r = run(p);
        return r != null && r.banner == b && r.level + (ConquestPrisoner.instructor() ? 1 : 0) >= lv && inDim(p);   // 2.2 : Instructeur = +1 niveau
    }

    // ─── 2.2 — Étendard du Croisé (bannière rouge plantée comme une compétence) ───

    private static final Map<UUID, BlockPos> CRUSADER_BANNERS = new HashMap<>();

    static void plantCrusaderBanner(ServerLevel l, ServerPlayer p, BlockPos at) {
        BlockPos old = CRUSADER_BANNERS.put(p.getUUID(), at.immutable());
        if (old != null && StandardBannerBlockEntity.is(l.getBlockState(old))) {
            l.setBlock(old, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            l.sendParticles(ParticleTypes.POOF, old.getX() + 0.5, old.getY() + 1, old.getZ() + 0.5, 8, 0.2, 0.5, 0.2, 0.01);
        }
    }

    /** Forteresse suivante : les étendards plantés disparaissent avec l'île. */
    public static void clearCrusaderBanners() { CRUSADER_BANNERS.clear(); }

    /** Point d'appui du Croisé : son Étendard planté, sinon sa Bannière de ralliement. */
    private static BlockPos ownBanner(UUID id) {
        BlockPos b = CRUSADER_BANNERS.get(id);
        return b != null ? b : ConquestLives.rallyOf(id);
    }

    public static ConquestBanner bannerOf(Player p) {
        Run r = run(p);
        return r == null ? null : r.banner;
    }

    public static void reset() {
        ConquestConsumableItem.reset();   // 2.2 : boussoles en cours
        RUNS.clear();
        RESUME.clear();
    }

    /** Reprise : vies de relève et Survivant déjà utilisé, remis à l'activation. */
    private static final Map<UUID, int[]> RESUME = new HashMap<>();

    static void resumeState(UUID id, int relief, boolean survivorUsed, int campaign) { RESUME.put(id, new int[]{relief, survivorUsed ? 1 : 0, campaign}); }

    /** Sauvegarde : vies de relève, Sursis utilisé, bonus du Vétéran des campagnes. */
    static int[] state(UUID id) {
        Run r = RUNS.get(id);
        return r == null ? new int[]{0, 0, 0} : new int[]{r.relief, r.survivorUsed ? 1 : 0, r.campaign};
    }

    // ─── Modificateurs d'attribut ───

    private static final UUID M_ARMOR = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e01");
    private static final UUID M_BRUTE_DMG = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e02");
    private static final UUID M_BRUTE_ARMOR = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e03");
    private static final UUID M_STEADY = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e04");
    private static final UUID M_HEARTS = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e05");
    private static final UUID M_ASPEED = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e06");
    private static final UUID M_SCARS = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e07");
    private static final UUID M_MANA = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e08");
    private static final UUID M_REGEN = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e09");
    private static final UUID M_MAGE3 = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e0a");
    private static final UUID M_MAGE9 = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e0b");
    private static final UUID M_ARCANE = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e0c");
    private static final UUID M_SEASONED = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e0d");
    private static final UUID M_CAMPAIGN = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e0e");
    private static final UUID M_HYMN = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e0f");
    /** 2.2 — Doctrine : Rôdeur I (vitesse), Briscard III (vitesse d'attaque), Archimage II (puissance des sorts). */
    private static final UUID M_ROAM = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e10");
    private static final UUID M_VETSPD = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e11");
    private static final UUID M_MAGEFURY = UUID.fromString("7a1c0e52-4f1b-4e0b-8c5e-1a2b3c4d5e12");
    private static final UUID[] ALL_MODS = {M_ARMOR, M_BRUTE_DMG, M_BRUTE_ARMOR, M_STEADY, M_HEARTS, M_ASPEED, M_SCARS, M_MANA, M_REGEN, M_MAGE3, M_MAGE9, M_ARCANE,
            M_SEASONED, M_CAMPAIGN, M_HYMN, M_ROAM, M_VETSPD, M_MAGEFURY};

    private static void mod(Player p, Attribute a, UUID id, double v, AttributeModifier.Operation op) {
        if (a == null) return;
        AttributeInstance i = p.getAttribute(a);
        if (i == null) return;
        i.removeModifier(id);
        if (v != 0) i.addTransientModifier(new AttributeModifier(id, "ws_conquest_banner", v, op));
    }

    private static void stripMods(Player p) {
        for (Attribute a : BuiltInRegistries.ATTRIBUTE) {
            AttributeInstance i = p.getAttribute(a);
            if (i == null) continue;
            for (UUID id : ALL_MODS) i.removeModifier(id);
            for (UUID id : LEVEL_MODS) i.removeModifier(id);
        }
    }

    /** 2.2 — Bonus d'attributs de la fiche de kit du niveau (éditeur) : un identifiant fixe par ligne (16 au plus). */
    private static final UUID[] LEVEL_MODS = new UUID[16];
    static {
        for (int i = 0; i < LEVEL_MODS.length; i++)
            LEVEL_MODS[i] = UUID.nameUUIDFromBytes(("ws_conquest_level_mod_" + i).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static void levelAttributes(Player p, ConquestBanner b, int lv) {
        com.google.gson.JsonObject e = ConquestRules.levelKit(b, lv);
        if (e == null || !e.has("attributes") || !e.get("attributes").isJsonArray()) return;
        int n = 0;
        for (var el : e.getAsJsonArray("attributes")) {
            if (n >= LEVEL_MODS.length || !el.isJsonObject()) continue;
            var o = el.getAsJsonObject();
            ResourceLocation rl = ResourceLocation.tryParse(o.has("attr") ? o.get("attr").getAsString().trim() : "");
            Attribute a = rl == null ? null : BuiltInRegistries.ATTRIBUTE.get(rl);
            double v = o.has("amount") ? o.get("amount").getAsDouble() : 0;
            String op = o.has("op") ? o.get("op").getAsString() : "add";
            AttributeModifier.Operation operation = "multiply_base".equals(op) ? AttributeModifier.Operation.MULTIPLY_BASE
                    : "multiply_total".equals(op) ? AttributeModifier.Operation.MULTIPLY_TOTAL : AttributeModifier.Operation.ADDITION;
            mod(p, a, LEVEL_MODS[n++], v, operation);
        }
    }

    // ─── Début / fin de partie ───

    /** Début de la partie (ou arrivée d'un joueur en attente) : étendard figé, bonus passif et traits appliqués. */
    public static void activate(ServerPlayer p) {
        ConquestBanner b = ConquestProfile.chosen(p);
        int lv = ConquestProfile.level(p, b);
        Run r = new Run(b, lv);
        r.xpStart = ConquestProfile.xp(p, b);
        int[] req = {3, 6, 9};
        for (int t = 0; t < 3; t++) if (lv >= req[t]) r.traits[t] = ConquestProfile.trait(p, b, t);
        if (ConquestDoctrine.available(b)) {
            r.path = ConquestDoctrine.path(p, b);
            r.prank = r.path < 0 ? 0 : ConquestDoctrine.pathRank(p, b);
            r.boost = ConquestDoctrine.boost(p, b);
        }
        RUNS.put(p.getUUID(), r);
        stripMods(p);
        levelAttributes(p, b, lv);   // bonus du niveau définis dans l'éditeur
        int tier = ConquestProfile.passiveTier(lv);
        switch (b) {
            case WARRIOR -> {
                mod(p, Attributes.ARMOR, M_ARMOR, passiveOf(p, b, tier, 0), AttributeModifier.Operation.ADDITION);
                if (r.traits[0] == 1) {
                    mod(p, Attributes.ATTACK_DAMAGE, M_BRUTE_DMG, 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
                    if (!voie(p, WAR, 1, 1)) mod(p, Attributes.ARMOR, M_BRUTE_ARMOR, -1, AttributeModifier.Operation.ADDITION);   // Fureur I : sans malus
                }
                if (r.traits[2] == 1) mod(p, Attributes.KNOCKBACK_RESISTANCE, M_STEADY, 1.0, AttributeModifier.Operation.ADDITION);
            }
            case VETERAN -> {   // 2.2 : Aguerri (armure par forteresse conquise) ; le Vétéran des campagnes est appliqué plus bas
                if (r.traits[0] == 1) mod(p, Attributes.ATTACK_SPEED, M_ASPEED, voie(p, VET, 0, 1) ? 0.20 : 0.10, AttributeModifier.Operation.MULTIPLY_TOTAL);
            }
            case MAGE -> {
                mod(p, ConquestIrons.attribute("max_mana"), M_MANA, passiveOf(p, b, tier, 1), AttributeModifier.Operation.ADDITION);
                mod(p, ConquestIrons.attribute("mana_regen"), M_REGEN, passiveOf(p, b, tier, 0) / 100.0, AttributeModifier.Operation.MULTIPLY_BASE);
                if (r.traits[0] == 0) mod(p, ConquestIrons.attribute("spell_power"), M_MAGE3, voie(p, MAG, 0, 1) ? 0.25 : 0.15, AttributeModifier.Operation.MULTIPLY_BASE);
                if (r.traits[0] == 1) mod(p, ConquestIrons.attribute("cooldown_reduction"), M_MAGE3, voie(p, MAG, 1, 1) ? 0.25 : 0.15, AttributeModifier.Operation.MULTIPLY_BASE);
                if (r.traits[2] == 0) mod(p, ConquestIrons.attribute("cast_time_reduction"), M_MAGE9, voie(p, MAG, 1, 2) ? 0.20 : 0.10, AttributeModifier.Operation.MULTIPLY_BASE);
                if (r.traits[2] == 1) mod(p, ConquestIrons.attribute("spell_resist"), M_MAGE9, voie(p, MAG, 2, 2) ? 0.20 : 0.10, AttributeModifier.Operation.MULTIPLY_BASE);
            }
            case CRUSADER -> { if (r.traits[1] == 0) r.relief = Math.max(0, ConquestRules.cfg().reliefStart) + (r.path == LIGHT && r.prank >= 3 ? 1 : 0); }
            default -> { }
        }
        int[] res = RESUME.remove(p.getUUID());
        if (res != null) {
            r.relief = res[0];
            r.survivorUsed = res[1] == 1;
            r.campaign = res.length > 2 ? res[2] : 0;
            r.ancientGiven = true;   // vies déjà comptées dans la sauvegarde
        }
        if (b == ConquestBanner.VETERAN) veteranMods(p, r);
        if (b == ConquestBanner.CRUSADER && !p.getInventory().hasAnyMatching(s -> s.is(com.wavesurvivor.registry.ModItems.CRUSADER_STANDARD.get()))) {
            ItemStack std = new ItemStack(com.wavesurvivor.registry.ModItems.CRUSADER_STANDARD.get());
            ConquestBanner.mark(std);   // objet de kit : retiré en sortie, sans valeur en PR
            give(p, std);
        }
        p.sendSystemMessage(WSLang.c("conquest.banner.active", WSLang.t("conquest.banner." + b.id), lv));
    }

    /** Sortie : bonus de l'étendard retirés. */
    public static void deactivate(ServerPlayer p) {
        Run done = RUNS.get(p.getUUID());
        if (done != null) {   // fin de partie : l'expérience gagnée s'anime à l'écran
            int now = ConquestProfile.xp(p, done.banner);
            if (now > done.xpStart)
                NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new com.wavesurvivor.network.BannerXpPacket(done.banner.ordinal(), done.xpStart, now, ConquestProfile.design(p, done.banner)));
        }
        RUNS.remove(p.getUUID());
        ConquestDoctrine.forget(p.getUUID());
        CRUSADER_BANNERS.remove(p.getUUID());
        var inv = p.getInventory();   // l'Étendard du Croisé ne sort pas de la Conquête
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(com.wavesurvivor.registry.ModItems.CRUSADER_STANDARD.get())) inv.setItem(i, ItemStack.EMPTY);
        stripMods(p);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    // ─── Expérience et déblocages ───

    /** Forteresse conquise : expérience (+10 + 2 × N, +25 pour un Seigneur de guerre), déblocages, vies de relève. */
    static void onConquered(MinecraftServer server, ConquestFortress f) {
        for (ServerPlayer p : ConquestEvents.team(server)) {
            Run r = run(p);
            if (r == null) continue;
            var c = ConquestRules.cfg();
            ConquestProfile.addXp(p, r.banner, c.xpFortress + c.xpPerFortress * f.n + (f.type == ConquestMap.Type.BOSS ? c.xpWarlord : 0));
            com.wavesurvivor.horde.stats.PlayerStats.add(p, "conquest_fortresses", 1);
            if (f.type == ConquestMap.Type.BOSS) com.wavesurvivor.horde.stats.PlayerStats.add(p, "conquest_warlords", 1);
            if (f.type == ConquestMap.Type.CURSED) com.wavesurvivor.horde.stats.PlayerStats.add(p, "conquest_cursed", 1);
            if (f.type == ConquestMap.Type.BOSS) ConquestProfile.achieve(p, "warlord");
            if (f.type == ConquestMap.Type.CURSED) ConquestProfile.achieve(p, "cursed");
            r.conquests++;
            ConquestDoctrine.count(p, "fortresses", 1);   // défis Mage / Vétéran
            if (r.banner == ConquestBanner.VETERAN) {   // 2.2 : Vétéran des campagnes (sans perdre de vie : +1 cœur max, 5 au plus)
                if (r.level >= 10 && !r.lostThisFortress && r.campaign < 5) {
                    r.campaign++;
                    p.sendSystemMessage(WSLang.c("conquest.mastery.campaign_up", r.campaign));
                }
                r.lostThisFortress = false;
                DelayedActionScheduler.schedule(server, 1, () -> veteranMods(p, r), "conquest seasoned");   // Aguerri : après le décompte
            }
            if (r.banner == ConquestBanner.CRUSADER && r.traits[1] == 0 && r.conquests % Math.max(1, c.reliefEvery) == 0
                    && r.relief < c.reliefMax + (r.path == LIGHT && r.prank >= 3 ? 1 : 0)) {
                r.relief++;
                p.sendSystemMessage(WSLang.c("conquest.relief.gained", r.relief));
            }
        }
    }

    /** Arrivée sur la forteresse n : déblocages « atteindre la forteresse 5 / 15 ». */
    static void onReached(MinecraftServer server, int n) {
        for (ServerPlayer p : ConquestEvents.team(server)) {
            for (int m : new int[]{5, 10, 15, 25}) if (n >= m) ConquestProfile.achieve(p, "fortress" + m);
            com.wavesurvivor.horde.stats.PlayerStats.max(p, "conquest_best_fortress", n);
            if (voie(p, RAI, 2, 3)) give(p, ConquestLoot.stack("wavesurvivor:conquest_breach_charge", 1));   // Contrebandier III
            if (voie(p, VET, 2, 3)) give(p, ConquestLoot.stack("wavesurvivor:relance_benediction", 1));       // Stratège III
        }
    }

    /** Étape sans combat : +5. */
    static void onStop(MinecraftServer server) {
        for (ServerPlayer p : ConquestEvents.team(server)) {
            Run r = run(p);
            if (r != null) ConquestProfile.addXp(p, r.banner, ConquestRules.cfg().xpStop);
        }
    }

    // ─── Écran de choix ───

    /** Ouvre (ou rafraîchit) l'écran des étendards. {@code locked} : la partie a commencé, le choix vaudra pour la prochaine. */
    public static void openScreen(ServerPlayer p) {
        List<ConquestBannerPackets.BannerView> views = new ArrayList<>();
        for (ConquestBanner b : ConquestBanner.values()) {
            int xp = ConquestProfile.xp(p, b), lv = ConquestProfile.levelFor(xp);
            int cur = ConquestProfile.XP[lv - 1], next = lv >= 10 ? cur : ConquestProfile.XP[lv];
            int[] tr = {ConquestProfile.trait(p, b, 0), ConquestProfile.trait(p, b, 1), ConquestProfile.trait(p, b, 2)};
            boolean un = ConquestProfile.unlocked(p, b);
            List<ItemStack> kit = un ? b.kit(lv, ConquestProfile.school(p, 1), ConquestProfile.school(p, 2)).all() : List.of();
            String cond = !ConquestRules.bannerEnabled(b) ? "disabled" : b == ConquestBanner.MAGE && !ConquestIrons.available() ? "irons"
                    : ConquestRules.bannerUnlock(b) == null ? "none" : ConquestRules.bannerUnlock(b);
            int pt = ConquestProfile.passiveTier(lv);
            double[] pv = {ConquestRules.passive(b, pt, 0), ConquestRules.passive(b, pt, 1)};
            List<String> bonus = new ArrayList<>();   // bonus d'attributs du kit de ce niveau (éditeur), affichés sous le passif
            var kitSheet = ConquestRules.levelKit(b, lv);
            if (kitSheet != null && kitSheet.has("attributes")) for (var el : kitSheet.getAsJsonArray("attributes")) {
                var o = el.getAsJsonObject();
                bonus.add((o.has("attr") ? o.get("attr").getAsString().trim() : "") + "|" + (o.has("amount") ? o.get("amount").getAsDouble() : 0)
                        + "|" + (o.has("op") ? o.get("op").getAsString() : "add"));
            }
            // Savoir-faire : recettes de cet étendard (objet, niveau, ingrédients regroupés)
            List<ConquestBannerPackets.Knowledge> know = new ArrayList<>();
            for (var rcp : p.serverLevel().getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
                if (!(rcp instanceof KnowledgeRecipe kr) || kr.banner != b) continue;
                List<ItemStack> ings = new ArrayList<>();
                for (var ing : kr.getIngredients()) {
                    ItemStack[] opts = ing.getItems();
                    if (opts.length == 0) continue;
                    ItemStack one = opts[0];
                    ItemStack same = null;
                    for (ItemStack s : ings) if (ItemStack.isSameItemSameTags(s, one)) { same = s; break; }
                    if (same != null) same.grow(1); else ings.add(one.copyWithCount(1));
                }
                know.add(new ConquestBannerPackets.Knowledge(kr.result(), kr.level, ings));
            }
            know.sort((x, y) -> Integer.compare(x.level(), y.level()));
            // 2.2 — Doctrine : rang (10 + étoiles), points, défis, voie
            ConquestDoctrine.Challenge[] cs = ConquestDoctrine.challenges(b);
            int[] chal = new int[6];
            for (int i = 0; i < cs.length && i < 3; i++) { chal[i] = ConquestDoctrine.progress(p, b, i); chal[3 + i] = cs[i].goal(); }
            int[] doc = {ConquestProfile.rankFor(xp), ConquestDoctrine.points(p, b), ConquestDoctrine.path(p, b), ConquestDoctrine.pathRank(p, b),
                    ConquestDoctrine.boost(p, b), ConquestDoctrine.available(b) ? 1 : 0, ConquestDoctrine.challengeMask(p, b)};
            views.add(new ConquestBannerPackets.BannerView(b.ordinal(), un, cond, lv, xp, cur, next, tr, kit, pv, bonus, know, ConquestProfile.design(p, b), chal, doc));
        }
        boolean locked = ConquestManager.member(p.getUUID()) && (ConquestManager.phase() == ConquestManager.Phase.RUN || ConquestManager.resuming());
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new ConquestBannerPackets.Open(views, ConquestProfile.chosen(p).ordinal(),
                ConquestIrons.available() ? ConquestIrons.schools() : List.of(), ConquestProfile.school(p, 1), ConquestProfile.school(p, 2), locked,
                com.wavesurvivor.horde.renaissance.PlayerTitles.unlocked(p), com.wavesurvivor.horde.renaissance.PlayerTitles.chosen(p)));
    }

    /** Choix reçu de l'écran : enregistré ; dans la salle d'attente (ou en attente de la forteresse suivante), le kit est changé tout de suite. */
    public static void choose(ServerPlayer p, int banner, int[] traits, String s1, String s2) {
        ConquestManager.picked(p.getUUID());   // écran validé ou fermé (−1) : la salle d'attente n'attend plus ce joueur
        if (banner < 0 || banner >= ConquestBanner.values().length) return;
        ConquestBanner b = ConquestBanner.values()[banner];
        if (!ConquestProfile.unlocked(p, b)) return;
        int lv = ConquestProfile.level(p, b);
        int[] req = {3, 6, 9};
        for (int t = 0; t < 3 && t < traits.length; t++) if (lv >= req[t] && traits[t] >= 0) ConquestProfile.setTrait(p, b, t, traits[t]);
        if (ConquestIrons.SCHOOLS.containsKey(s1)) ConquestProfile.setSchool(p, 1, s1);
        if (ConquestIrons.SCHOOLS.containsKey(s2)) ConquestProfile.setSchool(p, 2, s2);
        ConquestProfile.choose(p, b);
        boolean canKit = ConquestManager.inDim(p) && ConquestStash.flagged(p) && !ConquestManager.resuming()
                && (ConquestManager.phase() == ConquestManager.Phase.LOBBY || !ConquestManager.member(p.getUUID()));
        if (canKit) {
            ConquestStash.wipe(p);
            b.giveKit(p);
            p.sendSystemMessage(WSLang.c("conquest.banner.chosen", WSLang.t("conquest.banner." + b.id)));
        } else p.sendSystemMessage(WSLang.c("conquest.banner.next_run", WSLang.t("conquest.banner." + b.id)));
        p.playNotifySound(SoundEvents.ARMOR_EQUIP_IRON, SoundSource.MASTER, 1f, 1f);
    }

    /** 2.2 — Étendard personnalisé enregistré (vérifié au niveau réel : ce qui est verrouillé reprend sa valeur par défaut). */
    public static void saveDesign(ServerPlayer p, int banner, BannerDesign d) {
        if (banner < 0 || banner >= ConquestBanner.values().length || d == null) return;
        ConquestBanner b = ConquestBanner.values()[banner];
        if (!ConquestProfile.unlocked(p, b)) return;
        ConquestProfile.setDesign(p, b, d.sanitize(b, ConquestProfile.rank(p, b), ConquestDoctrine.challengeMask(p, b)));
        p.displayClientMessage(WSLang.c("banner.ui.saved"), true);
        openScreen(p);
    }

    // ─── Touche d'étendard ───

    /** Touche d'étendard : écran de choix avant la partie, maîtrise active pendant. */
    public static void key(ServerPlayer p) {
        if (!ConquestManager.inDim(p)) return;
        if (ConquestManager.phase() != ConquestManager.Phase.RUN || !ConquestManager.member(p.getUUID())) {
            openScreen(p);
            return;
        }
        Run r = run(p);
        if (r == null || p.isSpectator()) return;
        if (!r.banner.activeMastery || r.level < 10) {
            p.displayClientMessage(WSLang.c(r.level < 10 ? "conquest.mastery.locked" : "conquest.mastery.passive"), true);
            return;
        }
        ConquestFortress f = ConquestRun.fortress();
        int fortN = f != null ? f.n : 0, floor = ConquestRun.floorKey();
        boolean perFloor = r.banner == ConquestBanner.ARCHER || r.banner == ConquestBanner.MAGE || voie(p, ZEAL, 3);   // Zèle III : à chaque étage
        int uses = voie(p, ALC, 0, 3) ? 2 : 1;   // Distillateur III : Grand œuvre 2 fois par forteresse
        boolean same = perFloor ? r.floorMastery == floor : r.fortressMastery == fortN;
        if (same && r.masteryUses >= uses) {
            p.displayClientMessage(WSLang.c(perFloor ? "conquest.mastery.used_floor" : "conquest.mastery.used_fortress"), true);
            return;
        }
        if (!same) r.masteryUses = 0;
        r.masteryUses++;
        if (perFloor) r.floorMastery = floor;
        else r.fortressMastery = fortN;
        ServerLevel l = p.serverLevel();
        switch (r.banner) {
            case ARCHER -> arrowRain(p);
            case MAGE -> {
                ConquestIrons.addMana(p, 1000);
                mod(p, ConquestIrons.attribute("spell_power"), M_ARCANE, voie(p, MAG, 0, 3) ? 1.0 : 0.5, AttributeModifier.Operation.MULTIPLY_BASE);   // Archimage III
                if (voie(p, MAG, 1, 3)) ConquestIrons.clearCooldowns(p);   // Tisseur III
                UUID id = p.getUUID();
                DelayedActionScheduler.schedule(p.getServer(), 200, () -> {
                    ServerPlayer q = p.getServer().getPlayerList().getPlayer(id);
                    if (q != null) mod(q, ConquestIrons.attribute("spell_power"), M_ARCANE, 0, AttributeModifier.Operation.MULTIPLY_BASE);
                }, "conquest arcane");
                l.sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.5, p.getZ(), 80, 0.6, 1, 0.6, 1);
            }
            case CRUSADER -> {
                for (ServerPlayer o : l.getEntitiesOfClass(ServerPlayer.class, new AABB(p.blockPosition()).inflate(12), x -> !x.isSpectator())) {
                    o.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 1));
                    o.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 160, 0));
                    o.sendSystemMessage(WSLang.c("conquest.mastery.rally_cry", p.getGameProfile().getName()));
                    o.playNotifySound(SoundEvents.RAID_HORN.value(), SoundSource.MASTER, 1f, 1.2f);   // 2.2 : entendu par chaque joueur touché
                }
                // 2.2 : cri de guerre bien audible autour (rugissement + cor + cloche)
                l.playSound(null, p.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.6f, 1.25f);
                l.playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 4f, 1.2f);
                l.playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.5f, 1f);
                l.sendParticles(ParticleTypes.SONIC_BOOM, p.getX(), p.getY() + 1.2, p.getZ(), 1, 0, 0, 0, 0);
                l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 60, 3, 1, 3, 0.05);
            }
            case HERALD -> heroicRally(p);
            case ALCHEMIST -> {
                r.grandWork = true;
                p.sendSystemMessage(WSLang.c("conquest.mastery.grand_work"));
                l.playSound(null, p.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1f, 1f);
            }
            default -> { }
        }
    }

    /** Pluie de flèches : 4 s de flèches sur 6 blocs autour du point visé. */
    private static void arrowRain(ServerPlayer p) {
        HitResult hit = p.pick(40, 1f, false);
        Vec3 c = hit.getLocation();
        ServerLevel l = p.serverLevel();
        l.playSound(null, BlockPos.containing(c), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 2f, 0.6f);
        int waves = voie(p, ARC, 1, 3) ? 40 : 20;   // Mitrailleur III : 8 s
        for (int i = 0; i < waves; i++) {
            DelayedActionScheduler.schedule(p.getServer(), i * 4, () -> {
                for (int k = 0; k < 4; k++) {
                    double a = RNG.nextDouble() * Math.PI * 2, d = Math.sqrt(RNG.nextDouble()) * 6;
                    Arrow ar = new Arrow(l, c.x + Math.cos(a) * d, c.y + 14, c.z + Math.sin(a) * d);
                    ar.setOwner(p);
                    ar.setBaseDamage(4);
                    ar.pickup = AbstractArrow.Pickup.DISALLOWED;
                    ar.setDeltaMovement(0, -2.2, 0);
                    ar.getPersistentData().putBoolean("ws_volley", true);
                    l.addFreshEntity(ar);
                }
            }, "conquest arrow rain");
        }
    }

    // ─── Outils ───

    static boolean elite(Entity e) {
        return e != null && (e.getPersistentData().getBoolean("ws_elite") || com.wavesurvivor.horde.boss.BossManager.isBoss(e.getUUID())
                || ConquestRun.isBoss(e.getUUID()));
    }

    private static boolean allyNear(ServerPlayer p, double r) {
        for (ServerPlayer o : p.serverLevel().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(r), x -> x != p && !x.isSpectator()))
            if (ConquestManager.member(o.getUUID())) return true;
        return !p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r), x -> x.getPersistentData().getBoolean("ws_conquest_ally")).isEmpty();
    }

    private static boolean inDim(Entity e) { return e != null && e.level().dimension() == ConquestManager.DIM && !e.level().isClientSide; }

    private static int countArrows(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(Items.ARROW)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    private static void give(ServerPlayer p, ItemStack st) {
        if (st.isEmpty()) return;
        if (!p.getInventory().add(st)) p.drop(st, false);
    }

    // ─── Dégâts infligés et reçus ───

    private static boolean splashing;

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent e) {
        LivingEntity victim = e.getEntity();
        if (!inDim(victim) || RUNS.isEmpty()) return;
        float amount = e.getAmount();
        Entity src = e.getSource().getEntity(), direct = e.getSource().getDirectEntity();
        boolean ranged = direct instanceof Projectile && direct != src;
        // Attaquant joueur
        if (src instanceof ServerPlayer a && victim != a && !(victim instanceof Player)) {
            int t;
            if (ranged && (t = tier(a, ConquestBanner.ARCHER)) >= 0) {
                amount *= 1f + (float) passiveOf(a, ARC, t, 0) / 100f;
                if (has(a, ConquestBanner.ARCHER, 2, 1) && elite(victim)) amount *= voie(a, ARC, 0, 1) ? 1.45f : 1.30f;   // Chasseur I
                ConquestDoctrine.count(a, "hits", 1);
                if (direct.getPersistentData().getBoolean("ws_charged")) {   // tir pleinement chargé
                    if (voie(a, ARC, 0, 2)) victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0, false, false));   // Chasseur II
                    if (voie(a, ARC, 2, 2)) {   // Rôdeur II : gros recul
                        Vec3 d = victim.position().subtract(a.position()).multiply(1, 0, 1);
                        if (d.lengthSqr() > 1e-4) { d = d.normalize().scale(1.4); victim.push(d.x, 0.3, d.z); victim.hurtMarked = true; }
                    }
                }
            }
            // Chasseur III : +20 % contre une cible en surbrillance (cumulable avec la famille de reliques Traque, qui a son propre bonus)
            if (voie(a, ARC, 0, 3) && (victim.hasEffect(MobEffects.GLOWING) || victim.isCurrentlyGlowing())) amount *= 1.20f;
            if (!ranged) {
                if (a.hasEffect(com.wavesurvivor.registry.ModEffects.WHETTED.get())) amount *= 1.20f;   // Pierre à aiguiser
                if (a.hasEffect(com.wavesurvivor.registry.ModEffects.HOLY_OIL.get()) && ConquestConsumableItem.holyTarget(victim)) amount *= 1.30f;   // Huile bénite
                int wt = tier(a, ConquestBanner.WARRIOR);   // 2.2 : passif du Guerrier, % de dégâts en mêlée
                if (wt >= 0) amount *= 1f + (float) passiveOf(a, WAR, wt, 1) / 100f;
                Run ar = run(a);
                long now0 = a.serverLevel().getGameTime();
                if (ar != null && voie(a, WAR, 1, 2) && now0 < ar.furyUntil) amount *= 1f + 0.05f * ar.furyStacks;   // Fureur II
                if (voie(a, WAR, 2, 1) && RNG.nextInt(100) < 20) victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));   // Gladiateur I
                if (!splashing && voie(a, WAR, 2, 3) && CHARGED_HIT.getOrDefault(a.getUUID(), -1L) == now0) {   // Gladiateur III : coup chargé
                    splashing = true;
                    try {
                        float sp = amount * 0.5f;
                        for (LivingEntity o : victim.level().getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(2.5),
                                x -> x != victim && x instanceof Enemy && x.isAlive())) o.hurt(a.damageSources().playerAttack(a), sp);
                    } finally {
                        splashing = false;
                    }
                }
                if (voie(a, RAI, 1, 2) && a.getMainHandItem().getItem() instanceof AxeItem && a.getHealth() < a.getMaxHealth() * 0.5f) amount *= 1.20f;   // Berserker II
                if (ar != null && has(a, ConquestBanner.WARRIOR, 0, 0) && a.serverLevel().getGameTime() < ar.riposteUntil) {   // Riposte : frappe suivante
                    amount *= 1.30f;
                    ar.riposteUntil = 0;
                }
                if (has(a, ConquestBanner.WARRIOR, 2, 0) && elite(victim)) amount *= voie(a, WAR, 1, 3) ? 1.30f : 1.15f;   // Fureur III
                if (has(a, ConquestBanner.CRUSADER, 0, 1) && (allyNear(a, 8) || (voie(a, ZEAL, 1) && (nearOwnRally(a) || !allyNear(a, 32))))) amount *= 1.10f;
                if (has(a, ConquestBanner.RAIDER, 1, 1) && victim.isUsingItem() && victim.getUseItem().is(Items.SHIELD)) victim.stopUsingItem();
                if (!splashing && has(a, ConquestBanner.RAIDER, 1, 0) && a.getMainHandItem().getItem() instanceof AxeItem) {
                    splashing = true;
                    try {
                        for (LivingEntity o : victim.level().getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(2.5),
                                x -> x != victim && x instanceof Enemy && x.isAlive())) o.hurt(a.damageSources().playerAttack(a), amount * (voie(a, RAI, 1, 1) ? 0.75f : 0.5f));   // Berserker I
                    } finally {
                        splashing = false;
                    }
                }
            }
            if (has(a, ConquestBanner.CRUSADER, 2, 1) && victim instanceof Mob m && m.getTarget() instanceof Player tp && (tp != a || voie(a, ZEAL, 1))) amount *= 1.25f;
            long gt = a.serverLevel().getGameTime();
            MobEffectInstance chg = a.getEffect(com.wavesurvivor.registry.ModEffects.HERALD_CHARGE.get());   // Charge (Héraut ; II = Chef de guerre III)
            if (chg != null) amount *= chg.getAmplifier() >= 1 ? 1.25f : 1.15f;
            if (MARKED.getOrDefault(victim.getUUID(), 0L) > gt) amount *= MARK_STRONG.contains(victim.getUUID()) ? 1.30f : 1.20f;   // Marque (Clairon II)
        }
        // Victime joueur
        if (victim instanceof ServerPlayer v) {
            int t = tier(v, ConquestBanner.CRUSADER);
            if (t >= 0 && (allyNear(v, 8) || nearOwnRally(v) || voie(v, BASTION, 1)))   // Bastion I : même seul
                amount *= Math.max(0.4f, 1f - (float) passiveOf(v, ConquestBanner.CRUSADER, t, 0) / 100f);
            // Bastion II : 20 % des dégâts de mêlée subis renvoyés à l'attaquant
            if (!splashing && !ranged && voie(v, BASTION, 2) && src instanceof LivingEntity att && !(att instanceof Player) && att.isAlive()) {
                splashing = true;
                try { att.hurt(v.damageSources().thorns(v), amount * 0.2f); } finally { splashing = false; }
            }
            if (ranged && has(v, ConquestBanner.VETERAN, 0, 0)) amount *= voie(v, VET, 1, 2) ? 0.75f : 0.85f;   // Survivant II
            // Garde : un Croisé proche encaisse 25 % des dégâts d'un allié
            if (!splashing && ConquestManager.member(v.getUUID())) {
                for (ServerPlayer c : v.serverLevel().getEntitiesOfClass(ServerPlayer.class, v.getBoundingBox().inflate(6), x -> x != v && !x.isSpectator())) {
                    if (!has(c, ConquestBanner.CRUSADER, 2, 0)) continue;
                    float share = amount * 0.25f;
                    amount -= share;
                    splashing = true;
                    try { c.hurt(c.damageSources().generic(), share); } finally { splashing = false; }
                    break;
                }
            }
        }
        e.setAmount(amount);
    }

    private static boolean nearOwnRally(ServerPlayer p) {
        BlockPos r = ConquestLives.rallyOf(p.getUUID()), c = CRUSADER_BANNERS.get(p.getUUID());
        return (r != null && r.closerToCenterThan(p.position(), 8)) || (c != null && c.closerToCenterThan(p.position(), 8));
    }

    /**
     * Pas de combat entre joueurs dans la Conquête : un coup venant d'un autre joueur (mêlée, flèche, sort, explosion qu'il a causée)
     * est annulé. Les dégâts qu'on se fait soi-même restent.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerAttack(net.minecraftforge.event.entity.living.LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p)) return;
        net.minecraft.world.entity.Entity src = e.getSource().getEntity();
        if (src instanceof Player other && other != p) e.setCanceled(true);
    }

    /** Second souffle (Guerrier) : une fois par étage, sous 20 % de vie, 4 cœurs rendus. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || !has(p, ConquestBanner.WARRIOR, 1, 0)) return;
        Run r = run(p);
        if (p.getHealth() - e.getAmount() > p.getMaxHealth() * 0.2f || p.getHealth() - e.getAmount() <= 0 || r.floorBreath == ConquestRun.floorKey()) return;
        r.floorBreath = ConquestRun.floorKey();
        UUID id = p.getUUID();
        DelayedActionScheduler.schedule(p.getServer(), 1, () -> {
            ServerPlayer q = p.getServer().getPlayerList().getPlayer(id);
            if (q == null || !q.isAlive()) return;
            boolean wall = voie(q, WAR, 0, 2);   // Rempart II : 6 cœurs et Résistance I 5 s
            q.heal(wall ? 12 : 8);
            if (wall) q.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0));
            q.serverLevel().sendParticles(ParticleTypes.HEART, q.getX(), q.getY() + 1.8, q.getZ(), 6, 0.4, 0.3, 0.4, 0);
            q.displayClientMessage(WSLang.c("conquest.trait.second_wind"), true);
        }, "conquest second wind");
    }

    /** 2.2 — Bastion III : passer sous 30 % de vie donne 6 s d'Absorption III (une fois par étage). */
    @SubscribeEvent
    public static void onBastion(LivingDamageEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || !voie(p, BASTION, 3)) return;
        Run r = run(p);
        float after = p.getHealth() - e.getAmount();
        if (after <= 0 || after > p.getMaxHealth() * 0.3f || r.floorBastion == ConquestRun.floorKey()) return;
        r.floorBastion = ConquestRun.floorKey();
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 120, 2));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 1.6f);
        p.serverLevel().sendParticles(ParticleTypes.WAX_ON, p.getX(), p.getY() + 1, p.getZ(), 20, 0.5, 0.8, 0.5, 0.1);
        p.displayClientMessage(WSLang.c("conquest.doctrine.bastion"), true);
    }

    /** 2.2 — Gardien III (Mage) : passer sous 30 % de vie convertit 50 de mana en 3 cœurs (une fois par étage). */
    @SubscribeEvent
    public static void onMageGuard(LivingDamageEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || !voie(p, MAG, 2, 3)) return;
        Run r = run(p);
        float after = p.getHealth() - e.getAmount();
        if (after <= 0 || after > p.getMaxHealth() * 0.3f || r.floorMana == ConquestRun.floorKey() || ConquestIrons.mana(p) < 50) return;
        r.floorMana = ConquestRun.floorKey();
        ConquestIrons.addMana(p, -50);
        p.heal(6);
        p.serverLevel().sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1, p.getZ(), 30, 0.5, 0.8, 0.5, 0.5);
        p.displayClientMessage(WSLang.c("conquest.doctrine.mage_guard"), true);
    }

    /** 2.2 — Gladiateur III : coup d'épée pleinement chargé (noté à l'attaque, utilisé par onHurt le même tick). */
    private static final Map<UUID, Long> CHARGED_HIT = new HashMap<>();

    @SubscribeEvent
    public static void onAttack(net.minecraftforge.event.entity.player.AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && inDim(p) && voie(p, WAR, 2, 3) && p.getAttackStrengthScale(0.5f) >= 0.95f)
            CHARGED_HIT.put(p.getUUID(), p.serverLevel().getGameTime());
    }

    /** 2.2 — Zèle II : chaque monstre vaincu rend 1 cœur. */
    static void onDoctrineKill(ServerPlayer p) {
        if (voie(p, ZEAL, 2)) p.heal(2);
    }

    /** Dernier rempart (maîtrise du Guerrier) : une fois par forteresse, au lieu de mourir, 1 cœur et 3 s d'invulnérabilité. */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPlayerDeath(LivingDeathEvent e) {
        if (!e.isCanceled() && e.getEntity() instanceof ServerPlayer v && inDim(v) && has(v, ConquestBanner.VETERAN, 2, 1) && !run(v).survivorUsed) {
            // 2.2 — Sursis (Vétéran) : une fois par partie (deux avec Survivant I), le coup mortel laisse à 1 cœur avec 3 s d'invulnérabilité
            Run rv = run(v);
            rv.reprieves++;
            if (rv.reprieves >= (voie(v, VET, 1, 1) ? 2 : 1)) rv.survivorUsed = true;
            e.setCanceled(true);
            v.setHealth(2f);
            v.invulnerableTime = 60;
            v.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, true));
            v.serverLevel().playSound(null, v.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1f, 1.1f);
            v.sendSystemMessage(WSLang.c("conquest.trait.reprieve"));
            return;
        }
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || !mastery(p, ConquestBanner.WARRIOR)) return;
        Run r = run(p);
        ConquestFortress f = ConquestRun.fortress();
        int n = f != null ? f.n : 0;
        if (r.fortressLastStand != n) { r.fortressLastStand = n; r.lastStands = 0; }
        if (r.lastStands >= (voie(p, WAR, 0, 3) ? 2 : 1)) return;   // Rempart III : 2 fois par forteresse
        r.lastStands++;
        e.setCanceled(true);
        p.setHealth(2f);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, true));
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1f, 0.8f);
        p.serverLevel().sendParticles(ParticleTypes.CRIT, p.getX(), p.getY() + 1, p.getZ(), 40, 0.5, 1, 0.5, 0.2);
        p.sendSystemMessage(WSLang.c("conquest.mastery.last_stand"));
    }

    /** Monstre tué par un joueur : Récupération, Larcin, Récolte d'essences, Réparations de fortune, Siphon. */
    @SubscribeEvent
    public static void onKill(LivingDeathEvent e) {
        LivingEntity dead = e.getEntity();
        if (!inDim(dead) || dead instanceof Player || !(e.getSource().getEntity() instanceof ServerPlayer k) || run(k) == null) return;
        boolean ranged = e.getSource().getDirectEntity() instanceof Projectile;
        ConquestFortress f = ConquestRun.fortress();
        int n = f != null ? f.n : 1;
        if (ranged && has(k, ConquestBanner.ARCHER, 2, 0)) give(k, new ItemStack(Items.ARROW, 2));
        Run rk0 = run(k);
        long gt0 = k.serverLevel().getGameTime();
        // 2.2 — Défis de maîtrise
        if (ranged) { ConquestDoctrine.count(k, "kills_ranged", 1); if (elite(dead)) ConquestDoctrine.count(k, "elites_ranged", 1); }
        if (elite(dead)) ConquestDoctrine.count(k, "elites", 1);
        if (!ranged && k.getMainHandItem().getItem() instanceof AxeItem) ConquestDoctrine.count(k, "axe", 1);
        // 2.2 — Doctrine
        if (ranged && voie(k, ARC, 2, 3)) k.heal(2);   // Rôdeur III
        if (!ranged && voie(k, WAR, 1, 2)) {   // Fureur II : +5 % 5 s, 5 fois au plus
            if (gt0 >= rk0.furyUntil) rk0.furyStacks = 0;
            rk0.furyStacks = Math.min(5, rk0.furyStacks + 1);
            rk0.furyUntil = gt0 + 100;
        }
        if (voie(k, RAI, 1, 3)) k.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 0));   // Berserker III
        if (voie(k, VET, 0, 3)) {   // Briscard III : +2 % de vitesse d'attaque par kill (10 fois), remis à zéro à chaque étage
            int fk = ConquestRun.floorKey();
            if (rk0.vetFloor != fk) { rk0.vetFloor = fk; rk0.vetStacks = 0; }
            rk0.vetStacks = Math.min(10, rk0.vetStacks + 1);
            mod(k, Attributes.ATTACK_SPEED, M_VETSPD, 0.02 * rk0.vetStacks, AttributeModifier.Operation.MULTIPLY_TOTAL);
        }
        if (voie(k, MAG, 0, 2)) {   // Archimage II : +5 % de puissance des sorts 6 s, 3 fois au plus
            rk0.mageStacks = Math.min(3, rk0.mageStacks + 1);
            int gen = ++rk0.mageGen;
            mod(k, ConquestIrons.attribute("spell_power"), M_MAGEFURY, 0.05 * rk0.mageStacks, AttributeModifier.Operation.MULTIPLY_BASE);
            UUID kid = k.getUUID();
            DelayedActionScheduler.schedule(k.getServer(), 120, () -> {
                ServerPlayer q = k.getServer().getPlayerList().getPlayer(kid);
                Run rq = run(q);
                if (q != null && rq != null && rq.mageGen == gen) {
                    rq.mageStacks = 0;
                    mod(q, ConquestIrons.attribute("spell_power"), M_MAGEFURY, 0, AttributeModifier.Operation.MULTIPLY_BASE);
                }
            }, "conquest archmage");
        }
        if (has(k, ConquestBanner.RAIDER, 0, 1) && RNG.nextInt(100) < (voie(k, RAI, 0, 2) ? 10 : 5)) {   // Larcin : 2 objets par étage (4 : Pilleur II)
            Run rk = run(k);
            int fk = ConquestRun.floorKey();
            if (rk.larcinFloor != fk) { rk.larcinFloor = fk; rk.larcinCount = 0; }
            if (rk.larcinCount < (voie(k, RAI, 0, 2) ? 4 : 2)) {
                rk.larcinCount++;
                ConquestRun.dropAt(dead.position(), ConquestLoot.roll(ConquestLoot.tier(n), RNG));
            }
        }
        if (!ranged && has(k, ConquestBanner.WARRIOR, 1, 1)) {   // 2.2 — Carnage : 1 cœur par monstre tué en mêlée (1 fois par seconde au plus)
            Run rk = run(k);
            long gt = k.serverLevel().getGameTime();
            if (gt - rk.lastCarnage >= 20) {
                rk.lastCarnage = gt;
                k.heal(2);
            }
        }
        if (has(k, ConquestBanner.ALCHEMIST, 2, 0) && RNG.nextInt(100) < (elite(dead) ? 50 : 5)) {
            ConquestRun.dropAt(dead.position(), flask(k));
            ConquestDoctrine.count(k, "flasks", 1);
        }
        if (has(k, ConquestBanner.VETERAN, 1, 1))
            for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack a = k.getItemBySlot(s);
                if (a.isDamageableItem() && a.isDamaged()) a.setDamageValue(Math.max(0, a.getDamageValue() - Math.max(1, a.getMaxDamage() / (voie(k, VET, 2, 2) ? 50 : 100))));   // Stratège II
            }
        if (has(k, ConquestBanner.MAGE, 1, 0)) {
            ConquestIrons.addMana(k, 15);
            k.heal(1);
        }
    }

    // ─── Arcs ───

    private static final Map<UUID, Long> NO_PICKUP = new HashMap<>();

    @SubscribeEvent
    public static void onLoose(ArrowLooseEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || run(p) == null) return;
        Run r = run(p);
        if (has(p, ConquestBanner.ARCHER, 1, 0) && e.getCharge() >= 20) r.volley = true;
        r.chargedShot = e.getCharge() >= 20;   // 2.2 : Chasseur II, Rôdeur II
        if (has(p, ConquestBanner.ARCHER, 0, 1) && RNG.nextInt(100) < 40 && !p.isCreative()) {
            ItemStack ammo = p.getProjectile(e.getBow());
            if (!ammo.isEmpty()) {
                ItemStack back = ammo.copyWithCount(1);
                NO_PICKUP.put(p.getUUID(), p.level().getGameTime());
                DelayedActionScheduler.schedule(p.getServer(), 1, () -> give(p, back), "conquest thrifty arrow");
            }
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntity() instanceof AbstractArrow ar) || !(ar.getOwner() instanceof ServerPlayer p)
                || ar.getPersistentData().getBoolean("ws_volley") || run(p) == null || !inDim(p)) return;
        Long t = NO_PICKUP.remove(p.getUUID());
        if (t != null && p.level().getGameTime() - t < 3) ar.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        if (has(p, ConquestBanner.ARCHER, 1, 1)) ar.setPierceLevel((byte) Math.max(1, ar.getPierceLevel()));
        Run r = run(p);
        if (r.chargedShot) { r.chargedShot = false; ar.getPersistentData().putBoolean("ws_charged", true); }
        if (r.volley) {   // Volée : 2 flèches de plus en éventail
            r.volley = false;
            Vec3 v = ar.getDeltaMovement();
            for (double ang : voie(p, ARC, 1, 1) ? new double[]{-20, -10, 10, 20} : new double[]{-10, 10}) {   // Mitrailleur I : 5 flèches
                double rad = Math.toRadians(ang), cos = Math.cos(rad), sin = Math.sin(rad);
                Arrow x = new Arrow(e.getLevel(), p);
                x.setPos(ar.getX(), ar.getY(), ar.getZ());
                x.setDeltaMovement(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos);
                x.setBaseDamage(ar.getBaseDamage());
                x.setCritArrow(ar.isCritArrow());
                x.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
                x.getPersistentData().putBoolean("ws_volley", true);
                e.getLevel().addFreshEntity(x);
            }
        }
    }

    // ─── Potions (Alchimiste) ───

    private static boolean drinkable(ItemStack st) {
        return (st.getItem() instanceof PotionItem && !(st.getItem() instanceof ThrowablePotionItem)) || st.getItem() instanceof com.wavesurvivor.item.VoidMerchantItem;
    }

    @SubscribeEvent
    public static void onUseStart(LivingEntityUseItemEvent.Start e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || run(p) == null || !drinkable(e.getItem())) return;
        Map<MobEffect, Integer> snap = new HashMap<>();
        for (MobEffectInstance m : p.getActiveEffects()) snap.put(m.getEffect(), m.getDuration());
        run(p).before = snap;
    }

    @SubscribeEvent
    public static void onUseFinish(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || run(p) == null || !drinkable(e.getItem())) return;
        Run r = run(p);
        if (r.banner != ConquestBanner.ALCHEMIST) return;
        Map<MobEffect, Integer> before = r.before == null ? Map.of() : r.before;
        r.before = null;
        List<MobEffectInstance> fresh = new ArrayList<>();
        for (MobEffectInstance m : p.getActiveEffects())
            if (m.getEffect().getCategory() != MobEffectCategory.HARMFUL && m.getDuration() > before.getOrDefault(m.getEffect(), 0) + 5) fresh.add(m);
        double ext = passiveOf(p, ALC, ConquestProfile.passiveTier(r.level), 0) / 100.0;
        ConquestDoctrine.count(p, "potions", 1);
        if (voie(p, ALC, 2, 3))   // Herboriste III : 2 cœurs aux alliés à 6 blocs
            for (ServerPlayer o : p.serverLevel().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(6), q -> q != p && !q.isSpectator() && q.isAlive())) o.heal(4);
        boolean grand = r.grandWork;
        if (grand) {
            r.grandWork = false;
            ext = (1 + ext) * 2 - 1;
        }
        for (MobEffectInstance m : fresh) {
            if (m.getEffect().isInstantenous()) continue;
            MobEffectInstance x = new MobEffectInstance(m.getEffect(), (int) (m.getDuration() * (1 + ext)), m.getAmplifier(), m.isAmbient(), m.isVisible());
            p.addEffect(x);
            if (grand) for (ServerPlayer o : p.serverLevel().getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(8), q -> q != p && !q.isSpectator()))
                o.addEffect(new MobEffectInstance(x));
        }
        if (grand) p.sendSystemMessage(WSLang.c("conquest.mastery.grand_work_done"));
        if (has(p, ConquestBanner.ALCHEMIST, 1, 1)) {   // Panacée (Herboriste I : 4 cœurs)
            p.heal(voie(p, ALC, 2, 1) ? 8 : 4);
            for (MobEffectInstance m : new ArrayList<>(p.getActiveEffects()))
                if (m.getEffect().getCategory() == MobEffectCategory.HARMFUL) { p.removeEffect(m.getEffect()); break; }
        }
        if (has(p, ConquestBanner.ALCHEMIST, 0, 1) && RNG.nextInt(100) < (voie(p, ALC, 2, 2) ? 45 : 30)) {   // Économe : rien n'est consommé (Herboriste II : 45 %)
            give(p, e.getItem().copyWithCount(1));
            if (e.getResultStack().is(Items.GLASS_BOTTLE)) e.setResultStack(ItemStack.EMPTY);
            p.displayClientMessage(WSLang.c("conquest.trait.thrifty"), true);
        }
    }

    /** Économe (Alchimiste) : une potion lancée sur 3 revient (30 %). */
    @SubscribeEvent
    public static void onThrow(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || !(e.getItemStack().getItem() instanceof ThrowablePotionItem)) return;
        ConquestDoctrine.count(p, "potions", 1);
        if (!has(p, ConquestBanner.ALCHEMIST, 0, 1) || RNG.nextInt(100) >= (voie(p, ALC, 2, 2) ? 45 : 30) || p.isCreative()) return;
        ItemStack back = e.getItemStack().copyWithCount(1);
        DelayedActionScheduler.schedule(p.getServer(), 1, () -> {
            give(p, back);
            p.displayClientMessage(WSLang.c("conquest.trait.thrifty"), true);
        }, "conquest thrifty potion");
    }

    /** Mixture explosive : rayon des potions lancées agrandi, petite brûlure. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPotionImpact(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof ThrownPotion tp) || !(tp.getOwner() instanceof ServerPlayer p) || !inDim(p) || !has(p, ConquestBanner.ALCHEMIST, 1, 0)) return;
        List<MobEffectInstance> fx = PotionUtils.getMobEffects(tp.getItem());
        double rad = voie(p, ALC, 1, 1) ? 8 : 6;   // Grenadier I : +100 % de rayon
        for (LivingEntity le : tp.level().getEntitiesOfClass(LivingEntity.class, tp.getBoundingBox().inflate(rad, 3, rad), x -> x.isAlive() && !(x instanceof Player))) {
            if (le instanceof Enemy) le.setSecondsOnFire(2);
            double d = le.distanceTo(tp);
            if (d > 4) for (MobEffectInstance m : fx) {
                if (m.getEffect().isInstantenous()) m.getEffect().applyInstantenousEffect(tp, p, le, m.getAmplifier(), 0.5);
                else le.addEffect(new MobEffectInstance(m.getEffect(), m.getDuration() / 2, m.getAmplifier()));
            }
        }
        ((ServerLevel) tp.level()).sendParticles(ParticleTypes.FLAME, tp.getX(), tp.getY(), tp.getZ(), 30, 2.5, 0.3, 2.5, 0.02);
    }

    // ─── Pillard ───

    @SubscribeEvent
    public static void onPickup(EntityItemPickupEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p)) return;
        int t = tier(p, ConquestBanner.RAIDER);
        ItemEntity ie = e.getItem();
        if (t < 0 || ie.getPersistentData().getBoolean("ws_raided")) return;
        ItemStack st = ie.getItem();
        if (!"wavesurvivor:conquest_seal".equals(BuiltInRegistries.ITEM.getKey(st.getItem()).toString())) return;
        ie.getPersistentData().putBoolean("ws_raided", true);
        double extra = st.getCount() * passiveOf(p, RAI, t, 0) / 100.0;
        int add = (int) extra + (RNG.nextDouble() < extra - (int) extra ? 1 : 0);
        if (add > 0) st.grow(add);
        ConquestDoctrine.count(p, "seals", st.getCount());
    }

    private static final Set<BlockPos> OPENED = new HashSet<>();

    /** Butin gras (Pillard) : +1 objet dans chaque coffre ouvert. Relève (Croisé) : sur une stèle, accroupi, main vide. */
    @SubscribeEvent
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        BlockPos pos = e.getPos();
        ServerLevel l = p.serverLevel();
        if (has(p, ConquestBanner.RAIDER, 2, 1) && !ConquestChests.tracked(pos) && l.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity ch && OPENED.add(pos.immutable())) {
            ConquestFortress f = ConquestRun.fortress();
            for (int k = 0; k < (voie(p, RAI, 0, 1) ? 2 : 1); k++) {   // Pilleur I : +2 objets
                ItemStack st = ConquestLoot.roll(ConquestLoot.tier(f != null ? f.n : 1), RNG);
                for (int i = 0; i < ch.getContainerSize() && !st.isEmpty(); i++) if (ch.getItem(i).isEmpty()) { ch.setItem(i, st); st = ItemStack.EMPTY; }
            }
        }
        Run r = run(p);
        if (r != null && l.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity && r.chests.add(pos.immutable()))
            ConquestDoctrine.count(p, "chests", 1);   // défi du Pillard
        if (r != null && r.relief > 0 && p.isShiftKeyDown() && p.getMainHandItem().isEmpty() && ConquestLives.isStele(pos)) {
            UUID downId = ConquestLives.steleOwner(pos);
            if (ConquestLives.reviveStele(p, pos)) {
                r.relief--;
                if (voie(p, LIGHT, 3) && downId != null) {   // Lumière III : le relevé est protégé un moment
                    ServerPlayer t = p.getServer().getPlayerList().getPlayer(downId);
                    if (t != null) blessRaised(t);
                }
                p.sendSystemMessage(WSLang.c("conquest.relief.used", r.relief));
                e.setCanceled(true);
            }
        }
    }

    /** 2.2 — Lumière III : 10 s de Résistance I et de Régénération II pour le joueur relevé. */
    private static void blessRaised(ServerPlayer t) {
        t.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 0));
        t.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
    }

    /** Relève (Croisé) : accroupi, main vide, sur un coéquipier → il reçoit une vraie vie. Marchandage (Pillard) : −25 % chez le marchand. */
    @SubscribeEvent
    public static void onInteractEntity(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        if (e.getTarget() instanceof net.minecraft.world.entity.npc.AbstractVillager t && t.getPersistentData().getBoolean("ws_horde_unit")) {
            boolean deal = has(p, ConquestBanner.RAIDER, 2, 0);
            double cut = voie(p, RAI, 2, 1) ? 0.4 : 0.25;   // Contrebandier I : −40 %
            for (var o : t.getOffers()) o.setSpecialPriceDiff(deal ? -Math.max(1, (int) (o.getBaseCostA().getCount() * cut)) : 0);
            return;
        }
        Run r = run(p);
        if (r == null || r.relief <= 0 || !p.isShiftKeyDown() || !p.getMainHandItem().isEmpty() || !(e.getTarget() instanceof ServerPlayer mate)
                || !ConquestManager.member(mate.getUUID())) return;
        r.relief--;
        ConquestLives.addLife(mate.getUUID());
        if (voie(p, LIGHT, 3)) blessRaised(mate);
        mate.sendSystemMessage(WSLang.c("conquest.relief.received", p.getGameProfile().getName(), ConquestLives.lives(mate.getUUID())));
        p.sendSystemMessage(WSLang.c("conquest.relief.used", r.relief));
        p.serverLevel().sendParticles(ParticleTypes.HEART, mate.getX(), mate.getY() + 2, mate.getZ(), 8, 0.4, 0.3, 0.4, 0);
        e.setCanceled(true);
    }

    /** Marchandage (Pillard) : −25 % sur les coûts en sceaux des événements (colporteur, mercenaire…). */
    static double eventCostMult(MinecraftServer server) {
        double m = 1.0;
        for (ServerPlayer p : ConquestEvents.team(server)) if (has(p, ConquestBanner.RAIDER, 2, 0)) m = Math.min(m, voie(p, RAI, 2, 1) ? 0.6 : 0.75);
        return m;
    }

    /** Razzia (maîtrise du Pillard) : un membre de l'équipe l'a. */
    static boolean razzia(MinecraftServer server) {
        for (ServerPlayer p : ConquestEvents.team(server)) if (mastery(p, ConquestBanner.RAIDER)) return true;
        return false;
    }

    /** 2.2 — Pilleur III : Razzia triple le coffre du gardien. */
    static boolean razziaTriple(MinecraftServer server) {
        for (ServerPlayer p : ConquestEvents.team(server)) if (mastery(p, ConquestBanner.RAIDER) && voie(p, RAI, 0, 3)) return true;
        return false;
    }

    /** 2.2 — Éclaireur (prisonnier) : le Flair du Pillard pour toute l'équipe, à chaque étage de la forteresse. */
    static void scoutFlair(MinecraftServer server, List<BlockPos> secrets) {
        long now = server.getTickCount();
        for (ServerPlayer p : ConquestEvents.team(server)) {
            Run r = run(p);
            if (r == null) continue;
            for (BlockPos b : secrets) if (!r.flair.contains(b)) r.flair.add(b);
            r.flairUntil = Math.max(r.flairUntil, now + 600);
            if (!secrets.isEmpty()) p.sendSystemMessage(WSLang.c("conquest.prisoner.scout_floor", secrets.size()));
        }
    }

    /** Flair (Pillard) : en entrant dans un étage, coffres et murs fissurés signalés pendant 30 s. */
    static void onFloorStart(MinecraftServer server, List<BlockPos> secrets) {
        long now = server.getTickCount();
        for (ServerPlayer p : ConquestEvents.team(server)) {
            Run rv = run(p);   // Briscard III : remis à zéro à chaque étage
            if (rv != null && rv.vetStacks > 0) { rv.vetStacks = 0; mod(p, Attributes.ATTACK_SPEED, M_VETSPD, 0, AttributeModifier.Operation.MULTIPLY_TOTAL); }
        }
        for (ServerPlayer p : ConquestEvents.team(server)) {
            if (!has(p, ConquestBanner.RAIDER, 0, 0)) continue;
            Run r = run(p);
            r.flair.clear();
            r.flair.addAll(secrets);
            r.flairUntil = now + (voie(p, RAI, 2, 2) ? 1200 : 600);   // Contrebandier II : 60 s
            if (!secrets.isEmpty()) p.sendSystemMessage(WSLang.c("conquest.trait.flair", secrets.size()));
        }
    }

    // ─── Vétéran, Croisé : hooks des vies ───

    /** Survivant (Vétéran) : une fois par partie, la dernière vie perdue revient. */
    static boolean survivor(ServerPlayer p) { return false; }   // 2.2 : remplacé par Sursis (voir onPlayerDeath)

    /** Une vie perdue : Cicatrices (Vétéran) +1 d'armure (5 au plus). */
    static void onLifeLost(ServerPlayer p) {
        Run r = run(p);
        if (r == null) return;
        r.livesLost++;
        if (r.banner == ConquestBanner.VETERAN) {   // 2.2 : Vétéran des campagnes remis à 0
            r.lostThisFortress = true;
            if (r.campaign > 0) {
                r.campaign = voie(p, VET, 1, 3) ? Math.max(0, r.campaign - 2) : 0;   // Survivant III : seulement 2 cœurs perdus
                veteranMods(p, r);
            }
        }
        if (has(p, ConquestBanner.VETERAN, 1, 0)) mod(p, Attributes.ARMOR, M_SCARS, Math.min(5, r.livesLost), AttributeModifier.Operation.ADDITION);
    }

    /** Tacticien (Vétéran) : une carte de bénédiction de plus. */
    public static int extraBlessingChoices(ServerPlayer p) { return has(p, ConquestBanner.VETERAN, 2, 0) ? (voie(p, VET, 2, 1) ? 2 : 1) : 0; }

    /** Vies de relève du Croisé (barre d'état). */
    public static int relief(ServerPlayer p) {
        Run r = run(p);
        return r == null ? 0 : r.relief;
    }

    // ─── Tick ───

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || RUNS.isEmpty()) return;
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        if (now % 5 != 0) return;
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (l == null) return;
        if (now % 20 == 0) ConquestConsumableItem.tick(server);   // 2.2 : Boussole de butin (une fois par seconde)
        for (ServerPlayer p : l.players()) {
            Run r = run(p);
            if (r == null || p.isSpectator()) continue;
            // Flair : colonnes lumineuses sur les coffres et murs fissurés de l'étage (vues par le Pillard seul)
            if (!r.flair.isEmpty() && now % 20 == 0) {
                if (now > r.flairUntil) r.flair.clear();
                else for (BlockPos b : r.flair) l.sendParticles(p, ParticleTypes.END_ROD, true, b.getX() + 0.5, b.getY() + 1.5, b.getZ() + 0.5, 6, 0.1, 1.2, 0.1, 0.01);
            }
            if (now % 40 == 0) {
                // Étendard renforcé (Croisé) : Régénération I autour de ta Bannière de ralliement
                if (has(p, ConquestBanner.CRUSADER, 1, 1)) {
                    for (BlockPos rb : new BlockPos[]{ConquestLives.rallyOf(p.getUUID()), CRUSADER_BANNERS.get(p.getUUID())})
                        if (rb != null) for (ServerPlayer o : l.getEntitiesOfClass(ServerPlayer.class, new AABB(rb).inflate(6), x -> !x.isSpectator()))
                            o.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, true));
                }
            }
            // Carquois inépuisable (Archer) : 1 flèche toutes les 4 s, jusqu'à 32
            boolean mg = voie(p, ARC, 1, 2);   // Mitrailleur II : 1 flèche / 2 s, jusqu'à 64
            if (now % (mg ? 40 : 80) == 0 && has(p, ConquestBanner.ARCHER, 0, 0) && countArrows(p) < (mg ? 64 : 32)) give(p, new ItemStack(Items.ARROW));
            // Rôdeur I : +15 % de vitesse sans monstre à 6 blocs
            if (now % 20 == 0 && r.banner == ARC) {
                boolean free = voie(p, ARC, 2, 1) && l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6), x -> x instanceof Enemy && x.isAlive()).isEmpty();
                mod(p, Attributes.MOVEMENT_SPEED, M_ROAM, free ? 0.15 : 0, AttributeModifier.Operation.MULTIPLY_TOTAL);
            }
            // Aura de soin (Croisé) : lui et ses alliés à 6 blocs, +1 cœur toutes les 6 s ; aussi autour de l'Étendard du Croisé planté
            // (un joueur proche des deux n'est soigné qu'une fois)
            if (now % 120 == 0 && has(p, ConquestBanner.CRUSADER, 0, 0)) {
                double rad = voie(p, LIGHT, 1) ? 9 : 6;   // Lumière I : +50 % de portée
                Set<ServerPlayer> healed = new HashSet<>(l.getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(rad), x -> !x.isSpectator() && x.isAlive()));
                BlockPos std = CRUSADER_BANNERS.get(p.getUUID());
                if (std != null) healed.addAll(l.getEntitiesOfClass(ServerPlayer.class, new AABB(std).inflate(rad), x -> !x.isSpectator() && x.isAlive()));
                healed.add(p);
                float total = 0;
                boolean cleanse = voie(p, LIGHT, 2);
                for (ServerPlayer o : healed) {
                    total += Math.max(0f, Math.min(2f, o.getMaxHealth() - o.getHealth()));
                    o.heal(2);
                    if (cleanse) {   // Lumière II : retire un effet négatif
                        for (MobEffectInstance fx : new ArrayList<>(o.getActiveEffects()))
                            if (fx.getEffect().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL) { o.removeEffect(fx.getEffect()); break; }
                    }
                }
                ConquestDoctrine.healed(p, total);   // défi « Lumière »
                if (std != null) l.sendParticles(ParticleTypes.HEART, std.getX() + 0.5, std.getY() + 2.2, std.getZ() + 0.5, 3, 0.6, 0.3, 0.6, 0);
            }
            // Transmutation (Alchimiste) : 2 potions identiques → 1 de niveau II
            if (now % 200 == 0 && has(p, ConquestBanner.ALCHEMIST, 2, 1)) transmute(p);
            // Bouclier arcanique (Mage) : 4 cœurs d'absorption toutes les 30 s
            int shield = voie(p, MAG, 2, 1) ? 400 : 600;   // Gardien I : toutes les 20 s
            if (now % shield == 0 && has(p, ConquestBanner.MAGE, 1, 1)) p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, shield, 1, true, true));
            // Distillation (Alchimiste) : une fiole toutes les 45 s, 5 au plus (2.2)
            boolean dist = voie(p, ALC, 0, 1);   // Distillateur I : toutes les 30 s, 7 au plus
            if (now % (dist ? 600 : 900) == 0 && has(p, ConquestBanner.ALCHEMIST, 0, 0) && flasks(p) < (dist ? 7 : 5)) {
                give(p, flask(p));
                ConquestDoctrine.count(p, "flasks", 1);
            }
        }
    }

    /** Fiole d'alchimie aléatoire (Distillateur II : 25 % de niveau 2). */
    private static ItemStack flask(ServerPlayer p) {
        if (RNG.nextInt(100) < 20) return new ItemStack(com.wavesurvivor.registry.ModItems.ACID_GRENADE.get());   // 2.2 : parfois une Grenade d'acide
        return com.wavesurvivor.horde.kingdom.KingdomAlchemy.conquestFlask(RNG.nextInt(5), voie(p, ALC, 0, 2) && RNG.nextInt(100) < 25 ? 2 : 1);
    }

    private static int flasks(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (p.getInventory().getItem(i).getItem() instanceof com.wavesurvivor.horde.kingdom.AlchemyFlaskItem) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    /** 2.2 — Camp : la Distillation de l'Alchimiste remplit son stock (5 fioles). */
    static void campRefill(MinecraftServer server) {
        for (ServerPlayer p : ConquestEvents.team(server)) {
            if (!has(p, ConquestBanner.ALCHEMIST, 0, 0)) continue;
            int give = (voie(p, ALC, 0, 1) ? 7 : 5) - flasks(p);
            for (int i = 0; i < give; i++) give(p, flask(p));
            if (give > 0) p.sendSystemMessage(WSLang.c("conquest.trait.distill_camp", give));
        }
    }

    /** 2.2 — Vétéran : Aguerri (+1 d'armure par forteresse conquise dans la partie, plafond du palier) et Vétéran des campagnes (cœurs max). */
    private static void veteranMods(ServerPlayer p, Run r) {
        int cap = (int) passiveOf(p, VET, ConquestProfile.passiveTier(r.level), 0) + (voie(p, VET, 0, 2) ? 3 : 0);   // Briscard II : +3
        mod(p, Attributes.ARMOR, M_SEASONED, Math.min(cap, ConquestManager.conquered()), AttributeModifier.Operation.ADDITION);
        mod(p, Attributes.MAX_HEALTH, M_CAMPAIGN, r.level >= 10 ? 2.0 * r.campaign : 0, AttributeModifier.Operation.ADDITION);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    // ─── 2.2 — Riposte (Guerrier) ───

    /** Bloquer un coup de mêlée au bouclier : 50 % des dégâts renvoyés, frappe suivante +30 % pendant 2 s. */
    @SubscribeEvent
    public static void onShieldBlock(net.minecraftforge.event.entity.living.ShieldBlockEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !inDim(p) || run(p) == null) return;
        ConquestDoctrine.count(p, "block", 1);   // défi du Guerrier
        if (voie(p, WAR, 0, 1)) p.heal(1);   // Rempart I : ½ cœur par coup bloqué
        if (!has(p, ConquestBanner.WARRIOR, 0, 0)) return;
        Entity src = e.getDamageSource().getEntity();
        if (!(src instanceof LivingEntity att) || src != e.getDamageSource().getDirectEntity() || att instanceof Player) return;
        float back = e.getBlockedDamage() * (voie(p, WAR, 2, 2) ? 0.75f : 0.5f);   // Gladiateur II
        if (back > 0) att.hurt(p.damageSources().thorns(p), back);
        run(p).riposteUntil = p.serverLevel().getGameTime() + 40;
        p.serverLevel().sendParticles(ParticleTypes.CRIT, att.getX(), att.getY() + att.getBbHeight() * 0.6, att.getZ(), 10, 0.3, 0.3, 0.3, 0.2);
    }

    // ─── 2.2 — Alchimiste : potions lancées acides ───

    @SubscribeEvent
    public static void onAcidImpact(ProjectileImpactEvent e) {
        if (!(e.getProjectile() instanceof ThrownPotion tp) || !(tp.getOwner() instanceof ServerPlayer p) || !inDim(p)) return;
        Run r = run(p);
        boolean grenade = tp.getItem().getItem() instanceof AcidGrenadeItem;   // 2.2 : Grenade d'acide (tout étendard)
        if (!grenade && (r == null || r.banner != ConquestBanner.ALCHEMIST)) return;
        if (grenade) ((ServerLevel) tp.level()).sendParticles(ParticleTypes.ITEM_SLIME, tp.getX(), tp.getY(), tp.getZ(), 40, 2, 0.4, 2, 0.05);
        for (LivingEntity le : tp.level().getEntitiesOfClass(LivingEntity.class, tp.getBoundingBox().inflate(4, 2, 4), x -> x.isAlive() && x instanceof Enemy))
            if (le.distanceToSqr(tp) <= 16) {
                float acid = grenade ? 8f + (voie(p, ALC, 1, 2) ? 3f : 0f) : voie(p, ALC, 1, 2) ? 6f : 3f;   // Grenadier II
                le.hurt(p.damageSources().indirectMagic(tp, p), acid);
                ConquestDoctrine.count(p, "acid", acid);
                if (grenade || voie(p, ALC, 1, 3)) le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));   // Grenadier III / grenade
            }
    }

    // ─── 2.2 — Consommables ───

    /** Flèche explosive : explosion sans casse à l'impact. */
    @SubscribeEvent
    public static void onArrowImpact(ProjectileImpactEvent e) {
        if (e.getProjectile() instanceof AbstractArrow a && !a.level().isClientSide && a.getPersistentData().getBoolean("ws_explosive")
                && e.getRayTraceResult().getType() != net.minecraft.world.phys.HitResult.Type.MISS)
            ExplosiveArrowItem.blast(a, e.getRayTraceResult().getLocation());
    }

    /** Bombe fumigène : un monstre enfumé ne reprend pas de cible tant que la fumée dure. */
    @SubscribeEvent
    public static void onSmokedTarget(net.minecraftforge.event.entity.living.LivingChangeTargetEvent e) {
        if (e.getEntity() instanceof Mob m && e.getNewTarget() != null && ConquestConsumableItem.smoked(m)) e.setCanceled(true);
    }

    /** Partition de guerre : réservée au Héraut en partie. */
    static boolean warScore(ServerPlayer p) {
        Run r = run(p);
        if (r == null || r.banner != ConquestBanner.HERALD || !inDim(p) || r.scoreReady) return false;
        r.scoreReady = true;
        return true;
    }

    // ─── 2.2 — Héraut : le cor ───

    /** Charge active (fin, en ticks de jeu) par joueur ; Marque du héraut par monstre. */
    private static final Map<UUID, Long> CHARGE = new HashMap<>(), MARKED = new HashMap<>();
    private static final Map<UUID, Integer> HYMN_GEN = new HashMap<>();
    /** 2.2 — Charge renforcée (Chef de guerre III) et Marque renforcée (Clairon II). */
    private static final Set<UUID> CHARGE_STRONG = new HashSet<>(), MARK_STRONG = new HashSet<>();

    /** Cor du Héraut : sonner la sonnerie choisie, ou (accroupi) passer à la suivante. */
    static void horn(ServerPlayer p, ItemStack st, boolean cycle) {
        Run r = run(p);
        if (r == null || r.banner != ConquestBanner.HERALD || !inDim(p)) {
            p.displayClientMessage(WSLang.c("herald.horn.only"), true);
            return;
        }
        int calls = r.level >= 4 ? 3 : 2;   // Élan au niveau 4
        long now = p.serverLevel().getGameTime();
        boolean dbl = has(p, ConquestBanner.HERALD, 2, 0);
        if (cycle) {
            int c = (HeraldHornItem.call(st) + 1) % calls;
            st.getOrCreateTag().putInt(HeraldHornItem.CALL, c);
            p.displayClientMessage(WSLang.c("herald.horn.selected", WSLang.t("herald.call." + c)), true);
            p.playNotifySound(SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.5f, 1.4f);
            return;
        }
        int c = Math.min(HeraldHornItem.call(st), calls - 1);
        long ready = dbl ? r.hornReady[c] : Math.max(r.hornReady[0], Math.max(r.hornReady[1], r.hornReady[2]));
        if (now < ready) {
            p.displayClientMessage(WSLang.c("herald.horn.cooldown", (ready - now + 19) / 20), true);
            return;
        }
        boolean score = r.scoreReady;   // Partition de guerre : durée doublée, pas de recharge
        r.scoreReady = false;
        int cd = (int) Math.round(480 * (1 - passiveOf(p, HER, ConquestProfile.passiveTier(r.level), 0) / 100.0));
        if (score) cd = 0;
        if (dbl && voie(p, HER, 2, 2)) cd = cd * 3 / 4;   // Chef de guerre II : recharges −25 %
        ConquestDoctrine.count(p, "calls", 1);
        if (dbl) r.hornReady[c] = now + cd;   // Double cor : une recharge par sonnerie
        else {
            java.util.Arrays.fill(r.hornReady, now + cd);
            p.getCooldowns().addCooldown(st.getItem(), cd);
        }
        double radius = passiveOf(p, HER, ConquestProfile.passiveTier(r.level), 1);
        sound(p, c, score ? 320 : 160, radius);
    }

    /** Une sonnerie : effet de 8 s (ou {@code ticks}) sur le Héraut et l'équipe dans le rayon, traits compris. */
    private static void sound(ServerPlayer p, int c, int ticks, double radius) {
        ServerLevel l = p.serverLevel();
        long now = l.getGameTime();
        List<ServerPlayer> hit = new ArrayList<>();
        hit.add(p);
        for (ServerPlayer o : l.getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(radius), x -> x != p && !x.isSpectator() && x.isAlive()))
            if (ConquestManager.member(o.getUUID()) && o.distanceTo(p) <= radius) hit.add(o);
        int[] horn = {2, 4, 1};   // corne de chèvre : Seek, Admire, Sing
        float[][] col = {{0.9f, 0.2f, 0.2f}, {0.25f, 0.45f, 1f}, {0.3f, 0.9f, 0.35f}};
        l.playSound(null, p.blockPosition(), SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(horn[c]).value(), SoundSource.PLAYERS, 3f, 1f);
        l.sendParticles(ParticleTypes.NOTE, p.getX(), p.getY() + 2.2, p.getZ(), 8, 0.6, 0.3, 0.6, 1);
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(col[c][0], col[c][1], col[c][2]), 1.3f);
        int hymn = Math.max(voie(p, HER, 2, 1) ? 3 : 2, Math.min(5, hit.size()));   // Chef de guerre I : +3 en solo
        ConquestDoctrine.count(p, "touched", hit.size());
        boolean strong = voie(p, HER, 2, 3);
        for (ServerPlayer t : hit) {
            switch (c) {
                case 0 -> {   // Charge : effet visible (icône, durée restante) qui porte le bonus de dégâts
                    t.addEffect(new MobEffectInstance(com.wavesurvivor.registry.ModEffects.HERALD_CHARGE.get(), ticks, strong ? 1 : 0, false, true, true));
                    t.displayClientMessage(WSLang.c("herald.charge.got", strong ? 25 : 15, ticks / 20), true);
                }
                case 1 -> {
                    t.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, ticks, 0, false, true));
                    t.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, ticks, 0, false, true));
                    if (has(p, ConquestBanner.HERALD, 1, 1)) {   // Contre-chant : un effet négatif retiré (Ménestrel II : deux)
                        int left = voie(p, HER, 0, 2) ? 2 : 1;
                        for (MobEffectInstance m : new ArrayList<>(t.getActiveEffects()))
                            if (left > 0 && m.getEffect().getCategory() == MobEffectCategory.HARMFUL) { t.removeEffect(m.getEffect()); left--; }
                    }
                }
                default -> {
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1, false, true));
                    t.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, 0, false, true));
                }
            }
            if (has(p, ConquestBanner.HERALD, 0, 0)) t.heal(voie(p, HER, 0, 1) ? 6 : 4);   // Fanfare (Ménestrel I : 3 cœurs)
            if (has(p, ConquestBanner.HERALD, 1, 0)) {   // Hymne : armure le temps de la sonnerie
                int gen = HYMN_GEN.merge(t.getUUID(), 1, Integer::sum);
                mod(t, Attributes.ARMOR, M_HYMN, hymn, AttributeModifier.Operation.ADDITION);
                UUID id = t.getUUID();
                DelayedActionScheduler.schedule(l.getServer(), ticks, () -> {
                    ServerPlayer q = l.getServer().getPlayerList().getPlayer(id);
                    if (q != null && HYMN_GEN.getOrDefault(id, 0) == gen) mod(q, Attributes.ARMOR, M_HYMN, 0, AttributeModifier.Operation.ADDITION);
                }, "herald hymn");
            }
            l.sendParticles(dust, t.getX(), t.getY() + 1, t.getZ(), 14, 0.4, 0.6, 0.4, 0);
        }
        boolean clarion = voie(p, HER, 1, 1);   // Clairon I : 6 blocs, Lenteur III 3 s
        if (voie(p, HER, 1, 3))   // Clairon III : 15 % de chance d'étourdir 1 s
            for (LivingEntity m : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), x -> x instanceof Enemy && x.isAlive()))
                if (RNG.nextInt(100) < 15) {
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 9));
                    m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20, 4));
                    l.sendParticles(ParticleTypes.CRIT, m.getX(), m.getY() + m.getBbHeight() + 0.3, m.getZ(), 6, 0.2, 0.1, 0.2, 0.05);
                }
        if (has(p, ConquestBanner.HERALD, 0, 1))   // Son perçant : monstres repoussés et ralentis
            for (LivingEntity m : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(clarion ? 12 : 8), x -> x instanceof Enemy && x.isAlive())) {   // portées du Héraut doublées
                Vec3 d = m.position().subtract(p.position()).multiply(1, 0, 1);
                if (d.lengthSqr() < 1e-4) d = new Vec3(1, 0, 0);
                d = d.normalize().scale(1.2);
                m.push(d.x, 0.35, d.z);
                m.hurtMarked = true;
                m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, clarion ? 60 : 40, clarion ? 2 : 1));
            }
        if (c == 0 && has(p, ConquestBanner.HERALD, 2, 1))   // Marque du héraut : élites et boss à 12 blocs
            for (LivingEntity m : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24), x -> x.isAlive() && elite(x))) {
                MARKED.put(m.getUUID(), now + ticks);
                if (voie(p, HER, 1, 2)) MARK_STRONG.add(m.getUUID()); else MARK_STRONG.remove(m.getUUID());
                m.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false));
            }
    }

    /** Ralliement héroïque (maîtrise du Héraut) : les 3 sonneries 12 s à 16 blocs, la moitié des PV rendue, un allié tombé ranimé. */
    private static void heroicRally(ServerPlayer p) {
        for (int c = 0; c < 3; c++) sound(p, c, 240, 32);
        ServerLevel l = p.serverLevel();
        for (ServerPlayer o : l.getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(32), x -> !x.isSpectator() && x.isAlive()))
            if (o == p || ConquestManager.member(o.getUUID())) {
                o.heal(o.getMaxHealth() * (voie(p, HER, 0, 3) ? 1f : 0.5f));   // Ménestrel III : tous les PV
                o.sendSystemMessage(WSLang.c("conquest.mastery.heroic_rally", p.getGameProfile().getName()));
            }
        BlockPos stele = ConquestLives.steleNear(p.blockPosition(), 32);
        if (stele != null) ConquestLives.reviveStele(p, stele);
        l.playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 2f, 1.4f);
    }

    private static void transmute(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack a = inv.getItem(i);
            if (!(a.getItem() instanceof PotionItem)) continue;
            Potion pot = PotionUtils.getPotion(a);
            ResourceLocation id = BuiltInRegistries.POTION.getKey(pot);
            if (id == null || id.getPath().startsWith("strong_")) continue;
            Potion strong = BuiltInRegistries.POTION.get(new ResourceLocation(id.getNamespace(), "strong_" + id.getPath()));
            if (strong == null || BuiltInRegistries.POTION.getKey(strong).getPath().equals("empty")) continue;
            for (int j = i + 1; j < inv.getContainerSize(); j++) {
                ItemStack b = inv.getItem(j);
                if (b.getItem() == a.getItem() && PotionUtils.getPotion(b) == pot) {
                    inv.removeItem(j, 1);
                    ItemStack up = PotionUtils.setPotion(new ItemStack(a.getItem()), strong);
                    if (a.hasTag() && a.getTag().getBoolean(ConquestBanner.KIT_TAG)) ConquestBanner.mark(up);
                    inv.setItem(i, up);
                    p.displayClientMessage(WSLang.c("conquest.trait.transmute"), true);
                    return;
                }
            }
        }
    }

    /** Message de démarrage dans le journal. */
    static void log(ServerPlayer p) {
        Run r = run(p);
        if (r != null) WaveSurvivorMod.LOGGER.info("[Conquête] {} : {} niv. {} (traits {}/{}/{}).", p.getGameProfile().getName(), r.banner, r.level, r.traits[0], r.traits[1], r.traits[2]);
    }
}
