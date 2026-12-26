package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.BossWave;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMobGriefingEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — LA CONQUÊTE, étape 3 : la partie jouable dans une forteresse.
 * <ul>
 *   <li>Étages (§3.2) : on n'en monte un qu'après avoir rempli l'objectif du précédent (une grille en barreaux ferme l'escalier).
 *       Les monstres d'un étage apparaissent quand un joueur y entre, achetés avec le budget de menace (§3.4).</li>
 *   <li>Objectifs (§3.3) : Nettoyer, Tenir l'autel, Libérer le prisonnier, Chasse à l'élite, Salle piégée, Course contre la montre.</li>
 *   <li>Fin d'étage : choix de bénédiction pour toute l'équipe ; l'escalier s'ouvre.</li>
 *   <li>Sommet : le boss (de la horde, sinon un monstre « promu »), puis le Monolithe, le coffre du gardien et sa clé.</li>
 *   <li>La forteresse est incassable (sauf les blocs posés par les joueurs) ; les monstres lâchent des Sceaux de conquête.</li>
 *   <li>Barre en haut de l'écran (par joueur) : forteresse, étage, objectif, vies, valeur du butin en PR.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestRun {

    /** Vagues ajoutées au niveau des bénédictions de fin d'étage selon le type de forteresse (Sanctuaire : +10, meilleure rareté). */
    public static int blessBoost(ConquestMap.Type t) { return t == ConquestMap.Type.SANCTUARY ? 10 : 0; }

    private ConquestRun() {}

    private static final Random RNG = new Random();

    private static ConquestFortress fort;
    /** Étage actif : -1 = pas encore entré, 0..F-1 = étages, F = sommet. */
    private static int floor = -1;
    /** 2.2 — Carte de l'étage : salles découvertes et grilles ouvertes de l'étage en cours. */
    private static final Set<FortressGen.Room> SEEN = new HashSet<>();
    private static final Set<FortressGen.Gate> OPENED = new HashSet<>();
    private static boolean objDone;
    /** Monstres de l'étage actif, et de toute la forteresse (sceaux). */
    private static final Set<UUID> UNITS = new HashSet<>(), ALL = new HashSet<>();
    private static int unitsAtStart;
    private static UUID elite, captive;
    private static boolean captiveFreed;
    // Tenir l'autel
    private static boolean altarStarted;
    private static int altarWave;
    private static final Set<UUID> ALTAR = new HashSet<>();
    private static long altarNextAt = -1;
    // Course contre la montre
    private static long timerEnd = -1;
    private static boolean timerLost;
    // Salle piégée
    private static final Set<BlockPos> TRAP_TILES = new HashSet<>();
    private static final Map<BlockPos, Long> CRUMBLING = new HashMap<>();
    /** Murs fissurés où une Charge de brèche est en train de grésiller (une seule charge à la fois). */
    private static final Set<BlockPos> BREACHING = new HashSet<>();
    /** Pierres de gué tombées : elles se reforment (sinon l'estrade deviendrait inaccessible). */
    private static final Map<BlockPos, Long> REFORM = new HashMap<>();
    /** Salle piégée : début du maintien sur l'estrade (−1 = personne dessus). */
    private static long trapHold = -1;
    private static final int TRAP_HOLD_TICKS = 60;
    // Sommet
    private static long bossAt = -1;
    private static boolean bossSpawned, bossDead;
    /**
     * 2.2 — Arène de boss : le boss est tiré à l'avance (pour savoir s'il se bat dans une arène), l'arène est posée à l'avant-dernier
     * étage ; au sommet, un portail y mène ; le boss apparaît 10 s après l'arrivée du premier joueur (ou dès que l'équipe est là).
     */
    private static BossWave pickedBoss;
    private static boolean bossPicked, arenaPrepared, arenaMode;
    private static long arenaFirstAt = -1;
    /** 2.2 — Joueurs entrés dans l'arène du sommet pendant le combat (ramenés s'ils en sont projetés). */
    private static final Set<UUID> ARENA = new HashSet<>();
    /** Seigneur de guerre : phases déjà déclenchées (1 = renforts à 75 %, 2 = rage à 50 %, 3 = renforts + fureur à 25 %). */
    private static int warPhase;
    private static final Set<UUID> BOSS = new HashSet<>();
    private static Vec3 bossLast;
    private static ServerBossEvent promotedBar;
    private static BlockPos monolith, guardianChest;
    private static boolean guardianOpen;
    /** Blocs que les joueurs ont le droit de casser (posés par eux, stèles, bannière). */
    private static final Set<BlockPos> PLACED = new HashSet<>();
    /** Barres d'état par joueur. */
    private static final Map<UUID, ServerBossEvent> BARS = new HashMap<>();
    /** Menace de la forteresse (type de l'île × pont coupé). */
    private static double threatMult = 1.0;
    /** Mutateur de forteresse maudite posé par la Conquête (retiré à la conquête). */
    private static boolean mutatorSet;
    /** Alliés présents (Soldat blessé, Mercenaire), marchand de la forteresse. */
    private static final Set<UUID> ALLY_IDS = new HashSet<>();
    private static UUID merchant;
    /** Combat d'événement (embuscade, gardes du colporteur, gardien sous le pont) et sa récompense. */
    private static final Set<UUID> FIGHT = new HashSet<>();
    private static Runnable fightReward;

    public static ConquestFortress fortress() { return fort; }

    /** Étage actif (−1 avant le premier, F = sommet). */
    public static int currentFloor() { return floor; }

    /** Identifiant de l'étage en cours (forteresse × 100 + étage), pour les effets « une fois par étage ». */
    public static int floorKey() { return fort == null ? -1 : fort.n * 100 + floor; }

    /** Ce monstre est-il le boss du sommet ? */
    public static boolean isBoss(UUID id) { return BOSS.contains(id); }

    /** Clé d'étage pour les effets « une fois par vague » (Talisman) : forteresse × 10 + étage, ou -1 hors Conquête. */
    public static int runKey() { return fort == null || floor < 0 ? -1 : 1000 + fort.n * 10 + floor; }

    /** Objet posé au sol (récompenses des étendards). */
    static void dropAt(Vec3 at, ItemStack st) {
        ServerLevel l = level(net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer());
        if (l != null) drop(l, at, st);
    }

    /** Coffres et murs fissurés d'un étage (Flair du Pillard), en coordonnées du monde. */
    private static List<BlockPos> secrets(int k) {
        List<BlockPos> out = new ArrayList<>();
        int y0 = FortressGen.G + k * FortressGen.FH;
        for (int[] c : fort.gen.chests) if (c[1] > y0 && c[1] <= y0 + FortressGen.INNER) out.add(fort.world(c[0], c[1], c[2]));
        for (int[] c : fort.gen.crackedWalls) if (c[1] == y0 + 1) out.add(fort.world(c[0], c[1], c[2]));
        int[] nk = fort.gen.nook;   // 2.2 : le mur discret du Colporteur (Flair du Pillard, Éclaireur)
        if (nk != null && nk[6] == k) out.add(fort.world(nk[0], nk[1], nk[2]));
        int[] vt = fort.gen.vault;   // 2.2 : la porte de la salle forte
        if (vt != null && vt[6] == k) out.add(fort.world(vt[0], vt[1], vt[2]));
        return out;
    }

    public static boolean summitCleared() { return bossDead; }

    /** Combat du Boss en cours. */
    static boolean bossFight() { return fort != null && bossSpawned && !bossDead; }

    // ─── Début / fin ───

    /** L'équipe arrive sur la forteresse {@code f} : coffres remplis, étage 0 en attente de la première entrée. */
    public static void begin(MinecraftServer server, ConquestFortress f) {
        clearFortressState(server);
        fort = f;
        ServerLevel l = level(server);
        if (l == null) return;
        ConquestNemesis.onFortress(server, f);   // 2.2 : naissance ou retour du Némésis, étage d'apparition
        ConquestNook.onFortress(l, f);           // 2.2 : le Colporteur des ombres s'installe dans son recoin caché
        ConquestVault.onFortress(l, f);          // 2.2 : salle forte (porte de fer, coffre-fort)
        ConquestPrisoner.onArrive(server, f);     // 2.2 : rôle du prisonnier libéré (marchand, éclaireur, instructeur, rebouteux)
        ConquestPacts.onFortress(server, f);      // 2.2 : le pacte scellé au camp s'applique à cette forteresse
        ConquestChronicle.isle(ConquestMap.curId(), f.type, f.gen.theme.id, f.n);   // 2.2 : frise de la chronique
        // Coffres : ordinaires, salle secrète (meilleurs)
        for (int[] c : f.gen.chests) {
            BlockPos p = f.world(c[0], c[1], c[2]);
            if (l.getBlockEntity(p) instanceof Container ct) {
                FortressGen.Room rm = roomAt(c[0], c[1], c[2]);
                ConquestLoot.Chest kind = rm != null && rm.kind == FortressGen.Kind.SECRET ? ConquestLoot.Chest.SECRET
                        : f.type == ConquestMap.Type.TREASURE ? ConquestLoot.Chest.BONUS : ConquestLoot.Chest.NORMAL;   // Trésor : palier au-dessus
                ConquestLoot.fill(ct, f.n, kind, RNG);
                ConquestChests.track(ct, p, kind, f.n, false);   // butin par joueur (tirage personnel)
            }
        }
        // Coffres cachés du jardin : butin de salle secrète
        for (int[] c : f.gen.gardenChests) {
            BlockPos cp = f.world(c[0], c[1], c[2]);
            if (l.getBlockEntity(cp) instanceof Container ct) {
                ConquestLoot.fill(ct, f.n, ConquestLoot.Chest.SECRET, RNG);
                ConquestChests.track(ct, cp, ConquestLoot.Chest.SECRET, f.n, false);
            }
            allowBreak(cp.above());       // ce qui cache le coffre (terre, estrade, tapis) se casse
            allowBreak(cp.above(2));
        }
        ConquestGarden.begin(l, f);   // événement du jardin (esprit, gardiens, fontaine aux vœux)
        ConquestLair.begin(f);        // 2.3 : Repaire (passage secret, mini-boss)
        // Blocs utilitaires du mod (statuettes du Séraphin, Forge de guerre) et tonneau de lapis de la salle d'enchantement
        for (int[] u : f.gen.utilities) {
            BlockPos p = f.world(u[0], u[1], u[2]);
            Direction dir = Direction.from2DDataValue((u[4] + 2) & 3);   // 0 nord, 1 est, 2 sud, 3 ouest
            switch (u[3]) {
                case FortressGen.U_SHRINE_GRACE, FortressGen.U_SHRINE_TAINT -> l.setBlock(p, (u[3] == FortressGen.U_SHRINE_GRACE
                        ? com.wavesurvivor.registry.ModBlocks.MINI_SHRINE_GRACE : com.wavesurvivor.registry.ModBlocks.MINI_SHRINE_TAINT).get().defaultBlockState()
                        .setValue(com.wavesurvivor.shrine.MiniShrineBlock.FACING, dir), 3);
                case FortressGen.U_WARFORGE -> l.setBlock(p, com.wavesurvivor.registry.ModBlocks.WAR_FORGE.get().defaultBlockState()
                        .setValue(com.wavesurvivor.warforge.WarForgeBlock.FACING, dir), 3);
                case FortressGen.U_IRONS_INSCRIPTION -> ConquestCamp.placeOne(l, p, "irons_spellbooks:inscription_table", dir);
                case FortressGen.U_IRONS_SCROLL_FORGE -> ConquestCamp.placeOne(l, p, "irons_spellbooks:scroll_forge", dir);
                case FortressGen.U_IRONS_ANVIL -> ConquestCamp.placeOne(l, p, "irons_spellbooks:arcane_anvil", dir);
                case FortressGen.U_IRONS_CAULDRON -> ConquestCamp.placeOne(l, p, "irons_spellbooks:alchemist_cauldron", dir);
                case FortressGen.U_LAPIS -> {
                    if (l.getBlockEntity(p) instanceof Container ct) {
                        ct.clearContent();
                        ct.setItem(13, new ItemStack(net.minecraft.world.item.Items.LAPIS_LAZULI, 12 + RNG.nextInt(13)));
                        int scrolls = RNG.nextInt(100) < 60 ? 1 + (RNG.nextInt(100) < 30 ? 1 : 0) : 0;   // parchemins d'Iron's (si installé)
                        for (int k = 0; k < scrolls; k++) ct.setItem(10 + k * 6, ConquestIrons.randomScroll(RNG));
                        ct.setChanged();
                    }
                }
                default -> { }
            }
        }
        // Tonneaux du décor : un peu plus d'un sur trois contient quelque chose (vivres, consommables, rarement de l'équipement)
        List<int[]> barrels = new ArrayList<>();
        Set<Long> lapis = new HashSet<>();
        for (int[] u : f.gen.utilities) if (u[3] == FortressGen.U_LAPIS) lapis.add(BlockPos.asLong(u[0], u[1], u[2]));
        f.gen.forEach((x, y, z, s) -> { if (s.is(Blocks.BARREL) && !lapis.contains(BlockPos.asLong(x, y, z))) barrels.add(new int[]{x, y, z}); });
        for (int[] c : barrels)
            if (RNG.nextInt(100) < 40 && l.getBlockEntity(f.world(c[0], c[1], c[2])) instanceof Container ct)
                ConquestLoot.fill(ct, f.n, ConquestLoot.Chest.BARREL, RNG);
        for (int[] t : f.gen.trapTiles) TRAP_TILES.add(f.world(t[0], t[1], t[2]));
        threatMult = ConquestMap.typeThreat(f.type) * ConquestBonus.takeThreat() * ConquestPacts.threatMult();   // 2.2 : pacte Garnison
        // Maudite : mutateur imposé pendant toute la forteresse ; 2.2 : plus celui du pacte du camp
        java.util.EnumSet<com.wavesurvivor.horde.mutator.Mutator> imposed = java.util.EnumSet.noneOf(com.wavesurvivor.horde.mutator.Mutator.class);
        if (f.curse != null) imposed.add(f.curse);
        if (ConquestPacts.mutator() != null) imposed.add(ConquestPacts.mutator());
        if (!imposed.isEmpty()) {
            com.wavesurvivor.horde.mutator.HordeMutators.restoreQuiet(server, imposed);
            mutatorSet = true;
            if (f.curse != null) for (ServerPlayer p : l.players()) p.sendSystemMessage(WSLang.c("conquest.cursed", f.curse.icon + " " + WSLang.t("mutator." + f.curse.id)));
        }
        if (f.type == ConquestMap.Type.MERCHANT) spawnMerchant(l, f);
        spawnAllies(l, f.arrivalPoint());
        ConquestTaunt.arm(server, f);   // 2.4 : le Boss provoque l'équipe du haut de son balcon
        for (ServerPlayer p : ConquestEvents.team(server)) ConquestBonus.apply(p);
        for (ServerPlayer p : l.players()) p.sendSystemMessage(WSLang.c("conquest.type_intro." + f.type.key()));
        WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {} : objectifs {}.", f.n, f.gen.floors.stream().map(x -> x.objective.name()).toList());
    }

    /** Remise à zéro de l'état de la forteresse (pas des vies). */
    private static void clearFortressState(MinecraftServer server) {
        ConquestTaunt.clear(server);
        arenaPrepared = false;
        pickedBoss = null;   // 2.2 : arène de boss
        bossPicked = false;
        arenaMode = false;
        arenaFirstAt = -1;
        ConquestArenas.releaseGame();
        ConquestGarden.clear();
        ConquestLair.clear();
        ConquestChests.clear();
        ConquestStandards.clearCrusaderBanners();
        fort = null;
        floor = -1;
        objDone = false;
        UNITS.clear();
        ALL.clear();
        unitsAtStart = 0;
        elite = null;
        captive = null;
        captiveFreed = false;
        altarStarted = false;
        altarWave = 0;
        ALTAR.clear();
        altarNextAt = -1;
        timerEnd = -1;
        timerLost = false;
        TRAP_TILES.clear();
        CRUMBLING.clear();
        BREACHING.clear();
        REFORM.clear();
        trapHold = -1;
        bossAt = -1;
        bossCineAt = -1;
        cineFreed = false;
        CINE_SKIP.clear();
        bossSpawned = false;
        ARENA.clear();
        bossDead = false;
        warPhase = 0;
        BOSS.clear();
        bossLast = null;
        if (promotedBar != null) promotedBar.removeAllPlayers();
        promotedBar = null;
        monolith = null;
        guardianChest = null;
        guardianOpen = false;
        PLACED.clear();
        threatMult = 1.0;
        clearMutator();
        ALLY_IDS.clear();
        merchant = null;
        FIGHT.clear();
        fightReward = null;
    }

    private static void clearMutator() {
        if (!mutatorSet) return;
        mutatorSet = false;
        com.wavesurvivor.horde.mutator.HordeMutators.clear();
    }

    /** Fin de la Conquête : tout est oublié, barres retirées. */
    public static void reset(MinecraftServer server) {
        clearFortressState(server);
        for (ServerBossEvent b : BARS.values()) b.removeAllPlayers();
        BARS.clear();
    }

    private static ServerLevel level(MinecraftServer server) { return server == null ? null : server.getLevel(ConquestManager.DIM); }

    // ─── Géométrie ───

    private static int floors() { return fort == null ? 0 : fort.gen.floorsCount; }

    /** Étage d'une position du monde (−1 hors de la forteresse ou sous l'étage 0, F = sommet). */
    public static int floorAt(BlockPos p) {
        if (fort == null || !fort.box().contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5)) return -1;
        int ly = p.getY() - fort.origin.getY();
        if (ly < FortressGen.G) return -1;
        return Math.min(floors(), (ly - FortressGen.G) / FortressGen.FH);
    }

    public static boolean inCurrentFortress(BlockPos p) { return fort != null && fort.box().contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    // ─── 2.2 — Musique : où se trouve le joueur ? ───

    private static int[] bldg;
    private static ConquestFortress bldgFor;

    /** Dans le bâtiment de la forteresse (emprise des salles, du sol de l'étage 0 jusqu'au sommet) — pas sur l'île devant. */
    private static boolean inBuilding(BlockPos p) {
        if (fort == null) return false;
        if (bldgFor != fort) {
            int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
            for (FortressGen.Room r : fort.gen.rooms) { x0 = Math.min(x0, r.a0()); x1 = Math.max(x1, r.a1()); z0 = Math.min(z0, r.b0()); z1 = Math.max(z1, r.b1()); }
            bldg = new int[]{x0, x1, z0, z1};
            bldgFor = fort;
        }
        int lx = p.getX() - fort.origin.getX(), ly = p.getY() - fort.origin.getY(), lz = p.getZ() - fort.origin.getZ();
        return lx >= bldg[0] - 2 && lx <= bldg[1] + 2 && lz >= bldg[2] - 2 && lz <= bldg[3] + 2 && ly >= FortressGen.G;
    }

    /**
     * Contexte musical du joueur : « boss » / « warlord_boss » (combat au sommet), « garden », « trap », « altar » (salle de l'autel
     * en défense), « warlord » (forteresse du Seigneur) ou « fortress_<thème> » dans le bâtiment ; null ailleurs (camp, île, ponts).
     */
    public static String musicContext(ServerPlayer p) {
        if (fort != null && arenaMode && bossSpawned && !bossDead && ConquestArenas.game() != null
                && ConquestArenas.game().contains(p.getX(), p.getY(), p.getZ(), 8))   // 2.2 : combat dans l'arène
            return fort.type == ConquestMap.Type.BOSS ? "warlord_boss" : "boss";
        if (fort == null || !fort.box().contains(p.getX(), p.getY(), p.getZ())) return null;
        boolean war = fort.type == ConquestMap.Type.BOSS;
        if (bossSpawned && !bossDead && floorAt(p.blockPosition()) >= floors()) return war ? "warlord_boss" : "boss";
        if (ConquestGarden.inGarden(p)) return "garden";
        if (!inBuilding(p.blockPosition())) return null;
        if (floor >= 0 && floor < floors())
            for (FortressGen.Room r : fort.gen.floors.get(floor).rooms) {
                if (r.kind == FortressGen.Kind.TRAP && inRoom(p, r, 0)) return "trap";
                if (r.kind == FortressGen.Kind.ALTAR && altarStarted && inRoom(p, r, 0)) return "altar";
            }
        return war ? "warlord" : "fortress_" + fort.gen.theme.id;
    }

    /** L'étage de cette position est-il terminé ? (Bannière de ralliement) */
    public static boolean floorFinishedAt(BlockPos p) {
        int k = floorAt(p);
        if (k < 0 || k >= floors()) return false;
        return k < floor || (k == floor && objDone);
    }

    private static FortressGen.Room roomAt(int x, int y, int z) {
        if (fort == null) return null;
        for (FortressGen.Room r : fort.gen.rooms)
            if (y > r.y0 && y < r.y0 + FortressGen.FH && x >= r.a0() && x <= r.a1() && z >= r.b0() && z <= r.b1()) return r;
        return null;
    }

    /** Joueur dans cette salle (coordonnées du monde) ? */
    private static boolean inRoom(Entity e, FortressGen.Room r, int margin) {
        if (fort == null || r == null) return false;
        int x = e.getBlockX() - fort.origin.getX(), y = e.getBlockY() - fort.origin.getY(), z = e.getBlockZ() - fort.origin.getZ();
        return y > r.y0 - 1 && y <= r.y0 + FortressGen.INNER && x >= r.a0() - margin && x <= r.a1() + margin && z >= r.b0() - margin && z <= r.b1() + margin;
    }

    private static AABB roomBox(FortressGen.Room r, int margin) {
        BlockPos a = fort.world(r.a0() - margin, r.y0, r.b0() - margin), b = fort.world(r.a1() + margin, r.y0 + FortressGen.FH, r.b1() + margin);
        return new AABB(a.getX(), a.getY(), a.getZ(), b.getX() + 1, b.getY() + 1, b.getZ() + 1);
    }

    /** Case libre au sol dans une salle (2 blocs d'air au-dessus d'un sol plein), en coordonnées du monde ; null si rien trouvé. */
    static BlockPos spot(FortressGen.Room r, boolean nearCenter) {
        FortressGen g = fort.gen;
        int y0 = r.y0;
        for (int i = 0; i < 40; i++) {
            int x, z;
            if (nearCenter) {
                int rad = 1 + i / 4;
                x = r.cx + RNG.nextInt(2 * rad + 1) - rad;
                z = r.cz + RNG.nextInt(2 * rad + 1) - rad;
                if (i == 0) { x = r.cx; z = r.cz; }
            } else {
                x = r.a0() + 1 + RNG.nextInt(Math.max(1, r.a1() - r.a0() - 1));
                z = r.b0() + 1 + RNG.nextInt(Math.max(1, r.b1() - r.b0() - 1));
            }
            if (x < r.a0() || x > r.a1() || z < r.b0() || z > r.b1()) continue;
            if (r.kind == FortressGen.Kind.PRISONER && !nearCenter && Math.abs(x - r.cx) <= 2 && Math.abs(z - r.cz) <= 2) continue;   // pas dans la cage
            BlockState fl = g.get(x, y0, z);
            if (fl == null || fl.is(Blocks.LAVA) || !fl.isSolid()) continue;
            if (g.get(x, y0 + 1, z) != null || g.get(x, y0 + 2, z) != null) continue;
            return fort.world(x, y0 + 1, z);
        }
        return null;
    }

    /** Point de réapparition de l'étage en cours : au milieu de sa salle d'entrée (le sommet : au bord de l'arène). */
    public static BlockPos entrancePoint() {
        if (EventIsle.arrival() != null) return EventIsle.arrival();   // île d'événement
        if (fort == null) return null;
        int k = Math.max(0, floor);
        if (k >= floors()) return fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ + 6);
        FortressGen.Room r = fort.gen.floors.get(k).room(FortressGen.Kind.ENTRANCE);
        if (r == null) return fort.arrivalPoint();
        BlockPos s = spot(r, true);
        return s != null ? s : fort.world(r.cx, r.y0 + 1, r.cz);
    }

    /** Pierre de rappel : le Monolithe s'il est là, sinon l'entrée de l'étage. */
    public static BlockPos recallPoint() {
        if (monolith != null) return monolith.offset(0, 0, -3);
        return entrancePoint();
    }

    // ─── Tick ───

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || fort == null || ConquestManager.phase() != ConquestManager.Phase.RUN || !fort.built) return;
        MinecraftServer server = e.getServer();
        ServerLevel l = level(server);
        if (l == null) return;
        long now = server.getTickCount();
        if (now % 5 == 0) traps(l, now);
        if (now % 10 != 0) return;
        if (!FIGHT.isEmpty() && prune(l, FIGHT) == 0) {
            Runnable r = fightReward;
            fightReward = null;
            for (ServerPlayer p : l.players()) p.sendSystemMessage(WSLang.c("conquest.fight_won"));
            if (r != null) r.run();
        }
        List<ServerPlayer> team = team(server);
        // Entrée dans l'étage suivant (ou au sommet) une fois l'objectif rempli
        int next = floor < 0 ? 0 : objDone ? floor + 1 : -99;
        if (next >= 0 && next <= floors()) {
            for (ServerPlayer p : team) {
                if (next < floors() ? enteredFloor(p, next) : onSummit(p)) {
                    startFloor(l, next);
                    break;
                }
            }
        }
        if (floor >= 0 && floor < floors() && !objDone) objective(l, team, now);
        if (floor >= 0 && floor < floors() && now % 20 == 0) leash(l);
        if (floor == floors()) summit(l, team, now);
        ConquestGarden.tick(l, team);
        ConquestLair.tick(l, team);
        if (now % 20 == 0) hud(server, l);
        minimap(l, team);
    }

    /**
     * 2.3 — Laisse : avec la montagne, l'extérieur se parcourt à pied (cour, pentes, éboulis, toits en terrasse). Un monstre de
     * l'étage en cours qui en sort (au-dessus de son plafond, sous son sol, hors de son emprise ; au rez-de-chaussée, la cour
     * devant la porte reste permise) revient dans une salle de son étage. Couvre aussi un monstre apparu au mauvais endroit.
     */
    private static void leash(ServerLevel l) {
        FortressGen.Floor fl = fort.gen.floors.get(floor);
        if (fl.rooms.isEmpty()) return;
        int[] fp = fort.gen.floorFootprint(floor);
        int y0 = FortressGen.G + floor * FortressGen.FH, m = floor == 0 ? 12 : 1;
        List<UUID> ids = new ArrayList<>(UNITS);
        ids.addAll(ALTAR);
        for (UUID id : ids) {
            if (BOSS.contains(id) || !(l.getEntity(id) instanceof LivingEntity e) || !e.isAlive() || e.isPassenger()) continue;
            int x = e.getBlockX() - fort.origin.getX(), y = e.getBlockY() - fort.origin.getY(), z = e.getBlockZ() - fort.origin.getZ();
            boolean out = y > y0 + FortressGen.FH + 1 || y < y0 - 4 || x < fp[0] - m || x > fp[1] + m || z < fp[2] - m || z > fp[3] + m;
            if (!out) continue;
            BlockPos to = null;
            for (int i = 0; i < 4 && to == null; i++) {
                FortressGen.Room r = fl.rooms.get(RNG.nextInt(fl.rooms.size()));
                if (r.kind != FortressGen.Kind.TRAP) to = spot(r, false);
            }
            if (to == null) continue;
            l.sendParticles(ParticleTypes.PORTAL, e.getX(), e.getY() + 1, e.getZ(), 20, 0.3, 0.6, 0.3, 0.2);
            e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            e.fallDistance = 0;
            e.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
            e.hurtMarked = true;
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, to.getX() + 0.5, to.getY() + 1, to.getZ() + 0.5, 20, 0.3, 0.6, 0.3, 0.05);
        }
    }

    private static List<ServerPlayer> team(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level(server).players())
            if (ConquestManager.member(p.getUUID()) && p.isAlive() && !p.isSpectator()) out.add(p);
        return out;
    }

    private static boolean enteredFloor(ServerPlayer p, int k) {
        if (floorAt(p.blockPosition()) != k) return false;
        for (FortressGen.Room r : fort.gen.floors.get(k).rooms) if (inRoom(p, r, 0)) return true;
        return false;
    }

    private static boolean onSummit(ServerPlayer p) {
        if (floorAt(p.blockPosition()) != floors()) return false;
        BlockPos c = fort.summit();
        return Math.hypot(p.getX() - c.getX() - 0.5, p.getZ() - c.getZ() - 0.5) <= fort.gen.summitR + 1;
    }

    // ─── Étages ───

    private static void startFloor(ServerLevel l, int k) {
        floor = k;
        SEEN.clear();
        OPENED.clear();
        if (fort != null && k < floors()) {
            FortressGen.Room en = fort.gen.floors.get(k).room(FortressGen.Kind.ENTRANCE);
            if (en != null) SEEN.add(en);
        }
        objDone = false;
        UNITS.clear();
        unitsAtStart = 0;
        elite = null;
        captive = null;
        captiveFreed = false;
        altarStarted = false;
        altarWave = 0;
        ALTAR.clear();
        timerEnd = -1;
        timerLost = false;
        int players = Math.max(1, team(l.getServer()).size());
        if (k >= floors() - 2) prepareArena(l);   // 2.2 : arène du boss posée en tâche de fond dès l'avant-dernier étage
        if (k >= floors()) {   // sommet
            ConquestArenas.Job aj = ConquestArenas.game();
            if (aj != null && !aj.failed) {   // 2.2 : le combat se fait dans l'arène, par le portail du sommet
                arenaMode = true;
                boolean war = fort.type == ConquestMap.Type.BOSS;
                for (ServerPlayer p : l.players()) {
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(WSLang.c(war ? "conquest.arena.title_warlord" : "conquest.arena.title_guardian")));
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c("conquest.arena.sub")));
                }
                l.playSound(null, fort.summit(), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 1f, 0.8f);
                return;
            }
            bossAt = l.getServer().getTickCount() + 60;
            for (ServerPlayer p : l.players()) {
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(WSLang.c("conquest.summit_title")));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c("conquest.summit_sub")));
            }
            l.playSound(null, fort.summit(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.2f, 0.7f);
            return;
        }
        FortressGen.Floor fl = fort.gen.floors.get(k);
        double budget = ConquestRules.budget(fort.n, k, players) * threatMult;
        moveAllies(l);
        int vw = ConquestRules.virtualWave(fort.n, k);
        switch (fl.objective) {
            case CLEAR -> spawnFloor(l, fl, budget, null, 0);
            case TIMED -> {
                spawnFloor(l, fl, budget, null, 0);
                var c = ConquestRules.cfg();
                timerEnd = l.getServer().getTickCount() + (long) (c.timedBaseSeconds + c.timedPerRoomSeconds * fl.rooms.size()) * 20L;
            }
            case ELITE -> {
                spawnFloor(l, fl, budget * 0.7, null, 0);
                spawnHunt(l, fl, budget, vw);
            }
            case ALTAR -> spawnFloor(l, fl, budget * 0.6, null, 0);
            case PRISONER -> {
                spawnFloor(l, fl, budget * 0.8, fl.room(FortressGen.Kind.PRISONER), 0.3);
                spawnCaptive(l, fl);
            }
            case TRAP -> spawnFloor(l, fl, budget * 0.6, null, 0);
        }
        UUID nemesis = ConquestNemesis.onFloorStart(l, fort, k);   // 2.2 : le Némésis compte dans l'objectif (sa fuite aussi)
        if (nemesis != null) UNITS.add(nemesis);
        unitsAtStart = UNITS.size();
        ConquestStandards.onFloorStart(l.getServer(), secrets(k));
        if (ConquestPrisoner.scout()) ConquestStandards.scoutFlair(l.getServer(), secrets(k));   // 2.2 : l'Éclaireur montre les secrets à tous
        com.wavesurvivor.item.RiftRelics.onWaveStart(l.getServer());   // ensemble Faille 4 : bouclier à chaque étage
        Component obj = WSLang.c("conquest.obj." + fl.objective.name().toLowerCase(java.util.Locale.ROOT) + ".long");
        for (ServerPlayer p : l.players()) {
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(WSLang.c("conquest.floor_title", k + 1, floors())));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(obj));
        }
        EventFeedPacket.toAll(l.getServer(), WSLang.c("conquest.floor_feed", k + 1, obj.getString()), "minecraft:iron_sword", EventFeedPacket.KINGDOM, false);
        WaveSurvivorMod.LOGGER.info("[Conquête] Forteresse {}, étage {} : {} ({} monstres, budget {}).", fort.n, k + 1, fl.objective, UNITS.size(), (int) budget);
    }

    /**
     * Achète les monstres de l'étage avec le budget et les répartit dans les salles (pas dans l'entrée, le coffre, la salle secrète
     * ni les salles d'objectif ; {@code focus} reçoit {@code focusShare} du budget, ex. les gardes du prisonnier).
     */
    private static void spawnFloor(ServerLevel l, FortressGen.Floor fl, double budget, FortressGen.Room focus, double focusShare) {
        // Salles qui reçoivent des monstres : part réglable par type (éditeur : Conquête › Salles › Plan), sinon combat, galerie, escalier
        List<FortressGen.Room> rooms = new ArrayList<>();
        for (FortressGen.Room r : fl.rooms)
            switch (r.kind) {
                case ALTAR, PRISONER, ELITE, TRAP -> { }
                default -> { if (ConquestRooms.monsterShare(r.kind) > 0) rooms.add(r); }
            }
        if (rooms.isEmpty() && focus == null) return;
        int vw = ConquestRules.virtualWave(fort.n, fl.k);
        List<HordeEntity> pool = ConquestRules.pool(vw);
        int cap = Math.max(1, ConquestRules.cfg().maxUnitsPerFloor);
        double eliteCh = ConquestRules.eliteChance(fort.n) * ConquestPacts.eliteMult();   // 2.2 : pacte Élites partout
        double left = budget;
        double focusLeft = focus != null ? budget * focusShare : 0;
        left -= focusLeft;
        List<LivingEntity> spawned = new ArrayList<>();
        double spent = 0;
        int guard = 0;
        while (spawned.size() < cap && guard++ < 400) {
            boolean inFocus = focusLeft >= 1;
            double b = inFocus ? focusLeft : left;
            if (b < 1 || (!inFocus && rooms.isEmpty())) break;
            List<HordeEntity> ok = new ArrayList<>();
            for (HordeEntity t : pool) if (ConquestRules.cost(t) <= b) ok.add(t);
            if (ok.isEmpty()) {
                if (inFocus) { focusLeft = 0; continue; }
                break;
            }
            HordeEntity t = ok.get(RNG.nextInt(ok.size()));
            int cost = ConquestRules.cost(t);
            if (inFocus) focusLeft -= cost; else left -= cost;
            spent += cost;
            FortressGen.Room r = inFocus ? focus : pickRoom(rooms);
            BlockPos at = spot(r, false);
            if (at == null) continue;
            boolean isElite = RNG.nextDouble() < eliteCh;
            LivingEntity le = spawnUnit(l, t, at, isElite ? eliteHp() : 1, isElite ? eliteDmg() : 1, isElite);
            if (le != null) {
                spawned.add(le);
                UNITS.add(le.getUUID());
            }
        }
        // Plafond atteint : le budget restant renforce les monstres déjà posés
        double rest = Math.max(0, left) + Math.max(0, focusLeft);
        if (spawned.size() >= cap && spent > 0 && rest > 0) {
            double bonus = 1 + rest / spent;
            for (LivingEntity le : spawned) ConquestRules.scale(le, 1, bonus, 1);
        }
    }

    private static FortressGen.Room pickRoom(List<FortressGen.Room> rooms) {
        double total = 0;
        for (FortressGen.Room r : rooms) total += r.sx * r.sz * ConquestRooms.monsterShare(r.kind);
        double x = RNG.nextDouble() * Math.max(1e-9, total);
        for (FortressGen.Room r : rooms) {
            x -= r.sx * r.sz * ConquestRooms.monsterShare(r.kind);
            if (x < 0) return r;
        }
        return rooms.get(rooms.size() - 1);
    }

    /** Un monstre de la Conquête : modèle de la horde, montée avec N, élite éventuelle, marqué comme unité de partie. */
    static LivingEntity spawnUnit(ServerLevel l, HordeEntity t, BlockPos at, double hp, double dmg, boolean isElite) {
        int players = Math.max(1, team(l.getServer()).size());
        Entity e = com.wavesurvivor.horde.spawn.HordeSpawner.spawnOne(l, t, at, players);
        if (!(e instanceof LivingEntity le)) {
            if (e != null) e.discard();
            return null;
        }
        ConquestRules.scale(le, fort.n, hp * (fort.curse != null ? ConquestRules.cfg().cursedHp : 1), dmg);
        le.getPersistentData().putBoolean("ws_horde_unit", true);
        le.getPersistentData().putBoolean("ws_conquest_unit", true);
        if (isElite) {
            giveSkills(le, ConquestRules.cfg().eliteSkills, eliteSkillCount());
            le.getPersistentData().putBoolean("ws_elite", true);
            le.setCustomName(Component.literal("★ ").append(le.getName()).withStyle(net.minecraft.ChatFormatting.GOLD));
            le.setCustomNameVisible(true);
        }
        ALL.add(le.getUUID());
        return le;
    }

    /** Chasse à l'élite : la cible, signalée (contour lumineux, nom), au centre de sa salle. */
    private static void spawnHunt(ServerLevel l, FortressGen.Floor fl, double budget, int vw) {
        FortressGen.Room r = fl.room(FortressGen.Kind.ELITE);
        if (r == null) return;
        List<HordeEntity> pool = ConquestRules.pool(vw);
        HordeEntity best = null;
        for (HordeEntity t : pool) if (best == null || ConquestRules.cost(t) > ConquestRules.cost(best)) best = t;
        BlockPos at = spot(r, true);
        if (best == null || at == null) return;
        var c = ConquestRules.cfg();
        LivingEntity le = spawnUnit(l, best, at, c.huntHpMult, c.huntDamageMult, false);
        if (le == null) return;
        le.setCustomName(WSLang.c("conquest.hunt_name", le.getType().getDescription().getString()).copy().withStyle(net.minecraft.ChatFormatting.RED));
        le.setCustomNameVisible(true);
        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
        le.getPersistentData().putBoolean("ws_elite", true);
        giveSkills(le, c.eliteSkills, eliteSkillCount() + 1);
        elite = le.getUUID();
    }

    /** {@code count} compétences tirées sans remise dans {@code pool}, en plus de celles que le monstre a déjà (introuvables : ignorées). */
    static void giveSkills(LivingEntity le, List<String> pool, int count) {
        if (pool == null || pool.isEmpty() || count <= 0) return;
        List<String> p = new ArrayList<>(pool);
        java.util.Collections.shuffle(p, RNG);
        com.wavesurvivor.horde.skill.SkillManager.registerUnitSkills(le.getUUID(), le.getName().getString(), p.subList(0, Math.min(count, p.size())), null);
    }

    private static int guardianSkillCount() {
        var c = ConquestRules.cfg();
        return Math.max(0, c.guardianSkillBase) + (fort.n >= c.guardianSkillUp1 ? 1 : 0) + (fort.n >= c.guardianSkillUp2 ? 1 : 0);
    }

    /** Compétences d'un élite : un nombre, puis un autre à partir d'une forteresse (éditeur : Monstres › Élites). */
    static int eliteSkillCount() {
        var c = ConquestRules.cfg();
        return Math.max(0, fort.n >= c.eliteSkillLateFrom ? c.eliteSkillCountLate : c.eliteSkillCount);
    }

    /** Élites ordinaires (salles) : PV et dégâts ×. */
    private static double eliteHp() { return ConquestRules.cfg().eliteHpMult; }

    private static double eliteDmg() { return ConquestRules.cfg().eliteDamageMult; }

    /** Libérer un prisonnier : un villageois enfermé dans la cage, immobile et invulnérable. */
    private static void spawnCaptive(ServerLevel l, FortressGen.Floor fl) {
        FortressGen.Room r = fl.room(FortressGen.Kind.PRISONER);
        if (r == null) return;
        Villager v = EntityType.VILLAGER.create(l);
        if (v == null) return;
        BlockPos at = fort.world(r.cx, r.y0 + 1, r.cz);
        v.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, RNG.nextFloat() * 360, 0);
        v.setNoAi(true);
        v.setInvulnerable(true);
        v.setPersistenceRequired();
        v.setCustomName(WSLang.c("conquest.captive_name"));
        v.setCustomNameVisible(true);
        v.getPersistentData().putBoolean("ws_conquest_captive", true);
        v.getPersistentData().putBoolean("ws_horde_unit", true);   // retiré avec les restes de partie
        Entity placed = com.wavesurvivor.horde.merchant.WsVillagers.summon(l, v);   // 2.2 : type « invoqué »
        captive = placed != null ? placed.getUUID() : v.getUUID();
    }

    private static boolean dead(ServerLevel l, UUID id) {
        Entity e = com.wavesurvivor.horde.merchant.WsVillagers.find(l, id);   // 2.2 : suit aussi un villageois remplacé par un autre mod
        return e == null || !e.isAlive();
    }

    private static int prune(ServerLevel l, Set<UUID> s) {
        s.removeIf(id -> dead(l, id));
        return s.size();
    }

    /** Suivi de l'objectif de l'étage actif. */
    private static void objective(ServerLevel l, List<ServerPlayer> team, long now) {
        FortressGen.Floor fl = fort.gen.floors.get(floor);
        int left = prune(l, UNITS);
        switch (fl.objective) {
            case CLEAR -> { if (left == 0) completeFloor(l); }
            case TIMED -> {
                if (!timerLost && timerEnd > 0 && now > timerEnd) {
                    timerLost = true;
                    for (ServerPlayer p : l.players()) p.sendSystemMessage(WSLang.c("conquest.timed_lost"));
                    l.playSound(null, entrancePoint(), SoundEvents.BELL_BLOCK, SoundSource.MASTER, 1f, 0.5f);
                }
                if (left == 0) {
                    if (!timerLost) bonusChest(l, fl);
                    completeFloor(l);
                }
            }
            case ELITE -> { if (elite == null || dead(l, elite)) completeFloor(l); }
            case TRAP -> {
                FortressGen.Room r = fl.room(FortressGen.Kind.TRAP);
                if (r == null) { completeFloor(l); return; }
                // Estrade (dessus à y0 + 2) : y tenir 3 s ; on la quitte, le compte repart à zéro
                BlockPos c = fort.world(r.cx, r.y0 + 2, r.cz);
                if (now % 20 == 0) l.sendParticles(ParticleTypes.END_ROD, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 6, 0.6, 1.2, 0.6, 0.01);
                ServerPlayer on = null;
                for (ServerPlayer p : team)
                    if (Math.abs(p.getX() - c.getX() - 0.5) < 1.6 && Math.abs(p.getZ() - c.getZ() - 0.5) < 1.6 && p.getY() >= c.getY() - 0.2 && p.getY() < c.getY() + 2) { on = p; break; }
                if (on == null) {
                    if (trapHold >= 0) for (ServerPlayer p : team) p.displayClientMessage(WSLang.c("conquest.trap.hold_lost"), true);
                    trapHold = -1;
                } else {
                    if (trapHold < 0) trapHold = now;
                    long held = now - trapHold;
                    int secs = (int) Math.ceil((TRAP_HOLD_TICKS - held) / 20.0);
                    for (ServerPlayer p : team) p.displayClientMessage(WSLang.c("conquest.trap.hold", Math.max(0, secs)), true);
                    if (now % 10 == 0) l.sendParticles(ParticleTypes.ENCHANT, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 20, 0.8, 0.8, 0.8, 0.4);
                    if (held >= TRAP_HOLD_TICKS) {
                        trapHold = -1;
                        completeFloor(l);
                        return;
                    }
                }
            }
            case ALTAR -> altar(l, fl, team, now);
            case PRISONER -> {
                if (captive == null || captiveFreed) completeFloor(l);
                else if (now % 20 == 0) {
                    Entity v = l.getEntity(captive);
                    if (v != null) l.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY() + 2.2, v.getZ(), 2, 0.3, 0.2, 0.3, 0);
                }
            }
        }
        // Derniers monstres de l'étage : visibles à travers les murs (objectifs « nettoyer »)
        if (!objDone && now % 40 == 0 && (fl.objective == FortressGen.Objective.CLEAR || fl.objective == FortressGen.Objective.TIMED) && left > 0 && left <= 3) {
            for (UUID id : UNITS) if (l.getEntity(id) instanceof LivingEntity le) le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
        }
    }

    /** Cristal de l'autel : il pulse, de plus en plus vite et fort à chaque vague (anneau qui s'élargit, étincelles, son grave). */
    private static void altarPulse(ServerLevel l, FortressGen.Room r, long now) {
        int w = Math.max(1, altarWave);
        int period = Math.max(5, 22 - w * 4);
        if (now % period != 0) return;
        BlockPos c = fort.world(r.cx, r.y0 + 4, r.cz);
        double x = c.getX() + 0.5, y = c.getY() + 0.5, z = c.getZ() + 0.5;
        net.minecraft.core.particles.DustParticleOptions glow = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.75f, 0.35f, 1f), 1.2f + w * 0.2f);
        double rad = 0.8 + w * 0.35;
        for (int i = 0; i < 12 + w * 4; i++) {
            double a = Math.PI * 2 * i / (12 + w * 4);
            l.sendParticles(glow, x + Math.cos(a) * rad, y, z + Math.sin(a) * rad, 1, 0, 0, 0, 0);
        }
        l.sendParticles(ParticleTypes.ENCHANT, x, y + 0.5, z, 6 + w * 6, 0.5, 0.5, 0.5, 0.5 + w * 0.2);
        if (now % (period * 3) == 0) l.playSound(null, c, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.6f + w * 0.2f, 0.6f + w * 0.1f);
    }

    /** Tenir l'autel : un joueur entre dans la salle → mini-vagues aux 4 coins, l'une après l'autre. */
    private static void altar(ServerLevel l, FortressGen.Floor fl, List<ServerPlayer> team, long now) {
        FortressGen.Room r = fl.room(FortressGen.Kind.ALTAR);
        if (r == null) { completeFloor(l); return; }
        var c = ConquestRules.cfg();
        int waves = Math.max(1, c.altarWaves);
        if (!altarStarted) {
            BlockPos rune = fort.world(r.cx, r.y0 + 4, r.cz);
            if (now % 20 == 0) l.sendParticles(ParticleTypes.ENCHANT, rune.getX() + 0.5, rune.getY() + 1, rune.getZ() + 0.5, 20, 0.5, 0.5, 0.5, 0.5);
            for (ServerPlayer p : team) if (inRoom(p, r, 0)) { altarStarted = true; altarNextAt = now; break; }
            if (altarStarted) for (ServerPlayer p : l.players()) p.sendSystemMessage(WSLang.c("conquest.altar_start", waves));
            return;
        }
        altarPulse(l, r, now);
        if (prune(l, ALTAR) > 0) return;
        if (altarWave >= waves) { completeFloor(l); return; }
        if (altarNextAt < 0) { altarNextAt = now + 60; return; }
        if (now < altarNextAt) return;
        altarNextAt = -1;
        altarWave++;
        double budget = ConquestRules.budget(fort.n, floor, Math.max(1, team.size())) * c.altarWaveBudget;
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(fort.n, floor));
        int[][] corners = {{r.a0() + 1, r.b0() + 1}, {r.a1() - 1, r.b0() + 1}, {r.a0() + 1, r.b1() - 1}, {r.a1() - 1, r.b1() - 1}};
        int i = 0, guard = 0;
        while (budget >= 1 && guard++ < 100) {
            List<HordeEntity> ok = new ArrayList<>();
            for (HordeEntity t : pool) if (ConquestRules.cost(t) <= budget) ok.add(t);
            if (ok.isEmpty()) break;
            HordeEntity t = ok.get(RNG.nextInt(ok.size()));
            budget -= ConquestRules.cost(t);
            int[] cn = corners[i++ % 4];
            BlockPos at = fort.world(cn[0], r.y0 + 1, cn[1]);
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 20, 0.3, 0.8, 0.3, 0.05);
            LivingEntity le = spawnUnit(l, t, at, 1, 1, false);
            if (le != null) {
                ALTAR.add(le.getUUID());
                ConquestFx.rise(l, le, 20);   // il sort du sol
            }
        }
        l.playSound(null, fort.world(r.cx, r.y0 + 1, r.cz), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.2f, 0.8f);
        BlockPos rune = fort.world(r.cx, r.y0 + 4, r.cz);   // nouvelle vague : onde de lumière depuis le cristal
        l.sendParticles(ParticleTypes.END_ROD, rune.getX() + 0.5, rune.getY() + 0.5, rune.getZ() + 0.5, 30 + altarWave * 15, 0.3, 0.3, 0.3, 0.15 + altarWave * 0.05);
        l.playSound(null, rune, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.5f, 0.6f + altarWave * 0.1f);
        for (ServerPlayer p : l.players()) p.displayClientMessage(WSLang.c("conquest.altar_wave", altarWave, waves), true);
    }

    /** Course gagnée : un coffre bonus apparaît dans la salle de l'escalier. */
    private static void bonusChest(ServerLevel l, FortressGen.Floor fl) {
        FortressGen.Room r = fl.room(FortressGen.Kind.STAIRS);
        if (r == null) return;
        BlockPos at = spot(r, true);
        if (at == null) return;
        l.setBlock(at, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH), 3);
        if (l.getBlockEntity(at) instanceof Container ct) {
            ConquestLoot.fill(ct, fort.n, ConquestLoot.Chest.BONUS, RNG);
            ConquestChests.track(ct, at, ConquestLoot.Chest.BONUS, fort.n, false);
        }
        l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 30, 0.4, 0.5, 0.4, 0.2);
        for (ServerPlayer p : l.players()) p.sendSystemMessage(WSLang.c("conquest.timed_won"));
    }

    /** Objectif rempli : l'escalier s'ouvre, bénédiction pour toute l'équipe. */
    private static void completeFloor(ServerLevel l) {
        if (objDone || floor < 0 || floor >= floors()) return;
        objDone = true;
        FortressGen.Floor fl = fort.gen.floors.get(floor);
        for (FortressGen.Gate g : fl.gates) openGate(l, g);
        List<BlockPos> lockGone = new ArrayList<>();
        for (int[] b : fl.lock) {
            BlockPos p = fort.world(b[0], b[1], b[2]);
            if (l.getBlockState(p).is(Blocks.IRON_BARS)) { l.setBlock(p, Blocks.AIR.defaultBlockState(), 3); lockGone.add(p); }
        }
        if (!lockGone.isEmpty()) {   // les barreaux du verrou remontent dans le plafond, un par un
            BlockPos p = lockGone.get(lockGone.size() / 2);
            l.playSound(null, p, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.5f, 0.6f);
            ConquestFx.lockLift(l, lockGone);
        }
        boolean last = floor == floors() - 1;
        for (ServerPlayer p : l.players()) {
            p.sendSystemMessage(WSLang.c(last ? "conquest.floor_done_last" : "conquest.floor_done", floor + 1));
            p.playNotifySound(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), SoundSource.MASTER, 0.7f, 1.0f);   // le cor sonne
        }
        // Bénédiction de fin d'étage : toute l'équipe (les tombés aussi, ils reviennent à la forteresse suivante)
        int vw = ConquestRules.virtualWave(fort.n, floor) + ConquestRules.blessInt("floorBonus", 0);
        vw += blessBoost(fort.type);   // Sanctuaire : bénédictions de meilleure rareté
        if (ConquestRules.blessBool("floorBlessing", true) && !ConquestPacts.noFloorBlessing())   // 2.2 : pacte Sans répit
            for (ServerPlayer p : l.players()) if (ConquestManager.member(p.getUUID())) com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, vw);
    }

    // ─── Pièges ───

    /** Salle piégée : flèches tirées par les lanceurs sur les joueurs présents, dalles fissurées qui cèdent sous les pieds. */
    private static void traps(ServerLevel l, long now) {
        if (fort == null) return;
        // Dalles qui cèdent
        if (!CRUMBLING.isEmpty()) {
            var it = CRUMBLING.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                if (now < en.getValue()) continue;
                it.remove();
                l.setBlock(en.getKey(), Blocks.AIR.defaultBlockState(), 3);
                REFORM.put(en.getKey(), now + 100);   // se reforme 5 s plus tard
                l.playSound(null, en.getKey(), SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
                l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, fort.gen.theme.block("cracked")),
                        en.getKey().getX() + 0.5, en.getKey().getY() + 0.8, en.getKey().getZ() + 0.5, 20, 0.3, 0.1, 0.3, 0.05);
            }
        }
        if (!REFORM.isEmpty()) {
            var it = REFORM.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next();
                if (now < en.getValue()) continue;
                it.remove();
                l.setBlock(en.getKey(), fort.gen.theme.block("cracked"), 3);
                l.sendParticles(ParticleTypes.CLOUD, en.getKey().getX() + 0.5, en.getKey().getY() + 1, en.getKey().getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.01);
            }
        }
        for (ServerPlayer p : l.players()) {
            if (!ConquestManager.member(p.getUUID()) || p.isSpectator()) continue;
            BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
            if (TRAP_TILES.contains(under) && !CRUMBLING.containsKey(under)) {
                CRUMBLING.put(under, now + 12);
                l.playSound(null, under, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 1f, 0.5f);
                ConquestFx.tileShake(l, under, l.getBlockState(under), 12);   // elle tremble, puis tombe
            }
            if (now % (trapHold >= 0 ? 15 : 30) != 0 || fort.gen.dispensers.isEmpty()) continue;   // estrade occupée : tirs deux fois plus rapides
            // Lanceurs de la salle piégée où se trouve le joueur
            for (FortressGen.Room r : fort.gen.rooms) {
                if (r.kind != FortressGen.Kind.TRAP || !inRoom(p, r, 0)) continue;
                List<int[]> mine = new ArrayList<>();
                for (int[] d : fort.gen.dispensers) if (d[1] == r.y0 + 2 && d[2] >= r.b0() && d[2] <= r.b1() && (d[0] == r.a0() - 1 || d[0] == r.a1() + 1)) mine.add(d);
                for (int i = 0; i < Math.min(2, mine.size()); i++) {
                    int[] d = mine.get(RNG.nextInt(mine.size()));
                    BlockPos dp = fort.world(d[0], d[1], d[2]);
                    double dir = d[0] == r.a0() - 1 ? 1 : -1;
                    ConquestFx.dispenserWarn(l, dp, dir > 0 ? Direction.EAST : Direction.WEST, 10);
                    ConquestFortress f0 = fort;
                    ConquestFx.later(10, () -> {   // tir une demi-seconde plus tard, vers où se trouve le joueur à ce moment
                        if (fort != f0 || !p.isAlive() || p.isSpectator()) return;
                        Arrow a = new Arrow(l, dp.getX() + 0.5 + dir * 0.7, dp.getY() + 0.5, dp.getZ() + 0.5);
                        a.pickup = AbstractArrow.Pickup.DISALLOWED;
                        Vec3 to = p.getEyePosition().subtract(a.position());
                        a.shoot(to.x, to.y + to.horizontalDistance() * 0.05, to.z, 1.6f, 6f);
                        l.addFreshEntity(a);
                        l.playSound(null, dp, SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1f, 1f);
                    });
                }
            }
        }
    }

    // ─── Sommet ───

    /**
     * 2.2 — Garde-fou de l'arène du sommet pendant le combat : un boss / gardien sorti de l'arène (compétence de saut, recul,
     * téléportation…) y revient ; un joueur entré dans l'arène qui en est projeté (hors de l'emprise du dernier étage, ou dans le vide)
     * y revient aussi. Descendre par l'escalier (à l'intérieur de la forteresse) n'est pas concerné.
     */
    private static void arenaGuard(ServerLevel l, List<ServerPlayer> team) {
        BlockPos c = fort.summit();
        double r = fort.gen.summitR;
        int fy = c.getY();
        for (UUID id : BOSS) {
            Entity e = l.getEntity(id);
            if (e == null || !e.isAlive()) continue;
            double d = Math.hypot(e.getX() - c.getX() - 0.5, e.getZ() - c.getZ() - 0.5);
            if (d > r + 1.5 || e.getY() < fy - 1.5 || e.getY() > fy + 30) backToArena(l, e, c, r);
        }
        int[] tp = fort.gen.topFootprint();
        BlockPos a = fort.world(tp[0], 0, tp[2]), b = fort.world(tp[1], 0, tp[3]);
        for (ServerPlayer p : team) {
            if (onSummit(p)) { ARENA.add(p.getUUID()); continue; }
            if (!ARENA.contains(p.getUUID())) continue;
            boolean outside = p.getX() < a.getX() - 0.5 || p.getX() > b.getX() + 1.5 || p.getZ() < a.getZ() - 0.5 || p.getZ() > b.getZ() + 1.5;
            boolean void_ = p.getY() < fort.origin.getY() + FortressGen.G - 8;
            if (outside || void_) {
                backToArena(l, p, c, r);
                p.displayClientMessage(WSLang.c("conquest.arena_back"), true);
            }
        }
    }

    /** Ramène une entité au centre de l'arène (un peu à l'écart du milieu), sans chute ni élan. */
    private static void backToArena(ServerLevel l, Entity e, BlockPos c, double r) {
        double ang = RNG.nextDouble() * Math.PI * 2, rr = r * 0.45;
        double x = c.getX() + 0.5 + Math.cos(ang) * rr, z = c.getZ() + 0.5 + Math.sin(ang) * rr, y = c.getY() + 1;
        l.sendParticles(ParticleTypes.PORTAL, e.getX(), e.getY() + 1, e.getZ(), 30, 0.4, 0.8, 0.4, 0.2);
        e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        e.fallDistance = 0;
        if (e instanceof ServerPlayer sp) sp.teleportTo(l, x, y, z, sp.getYRot(), sp.getXRot());
        else e.teleportTo(x, y, z);
        e.hurtMarked = true;
        l.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1, z, 30, 0.4, 0.8, 0.4, 0.05);
        l.playSound(null, BlockPos.containing(x, y, z), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8f, 0.8f);
    }

    private static void summit(ServerLevel l, List<ServerPlayer> team, long now) {
        if (arenaMode) { arenaTick(l, team, now); return; }   // 2.2 : combat dans l'arène du boss
        if (bossCineAt >= 0) bossCineTick(l, now);
        if (bossDead) return;
        if (!bossSpawned) {
            if (bossAt > 0 && now >= bossAt && bossCineAt < 0) startBossCine(l, now);
            return;
        }
        arenaGuard(l, team);
        boolean alive = false;
        for (UUID id : BOSS) {
            Entity e = l.getEntity(id);
            if (e != null && e.isAlive()) {
                if (!alive && fort.type == ConquestMap.Type.BOSS && e instanceof LivingEntity w) warlordPhases(l, w, team);
                alive = true;
                bossLast = e.position();
                if (promotedBar != null && e instanceof LivingEntity le) promotedBar.setProgress(Math.max(0, le.getHealth() / le.getMaxHealth()));
            }
        }
        if (promotedBar != null) for (ServerPlayer p : l.players()) promotedBar.addPlayer(p);
        if (!alive) {
            // 2.3 — Garde-fou : un gardien introuvable sans être mort (chunk déchargé, despawn…) valide quand même le sommet
            for (UUID id : BOSS)
                if (l.getEntity(id) == null && !com.wavesurvivor.horde.watchdog.PhaseWatchdog.diedRecently(id)) {
                    com.wavesurvivor.horde.watchdog.PhaseWatchdog.record("conquest", "summit " + fort.n, "boss_absent " + id, "validated");
                    break;
                }
            bossKilled(l);
        }
    }

    // ─── 2.2 — Arène de boss (structure d'un mod, posée à part et reliée par un portail) ───

    /** Tire le boss de la forteresse (une seule fois : dès l'arrivée si le Boss provoque l'équipe, sinon à l'avant-dernier étage). */
    private static void pickBossOnce() {
        if (bossPicked || fort == null) return;
        bossPicked = true;
        List<BossWave> bosses = ConquestRules.bosses(fort.n, fort.type == ConquestMap.Type.BOSS);
        pickedBoss = bosses.isEmpty() ? null : ConquestRules.pickBoss(bosses, RNG);
    }

    /** Copie du boss pour la provocation : entité pas encore ajoutée au monde, taille, nom affiché. */
    record Actor(LivingEntity entity, double scale, Component name) {}

    /** 2.4 — Le boss que l'équipe affrontera vraiment (ou le monstre « promu boss »), en figurant ; null si impossible. */
    static Actor tauntActor(ServerLevel l) {
        pickBossOnce();
        if (pickedBoss != null) {
            LivingEntity e = com.wavesurvivor.horde.boss.BossManager.figurant(l, pickedBoss);
            return e == null ? null : new Actor(e, 1, e.getDisplayName());
        }
        HordeEntity best = promoted();
        if (best == null || !(com.wavesurvivor.horde.spawn.HordeSpawner.figurant(l, best) instanceof LivingEntity e)) return null;
        boolean war = fort.type == ConquestMap.Type.BOSS;
        return new Actor(e, war ? dbl(warlordCfg(), "scale", 2.2) : 1.6, WSLang.c(war ? "conquest.warlord_name" : "conquest.guardian_name",
                e.getType().getDescription().getString()).copy().withStyle(war ? net.minecraft.ChatFormatting.DARK_PURPLE : net.minecraft.ChatFormatting.DARK_RED));
    }

    /** Horde sans boss : son monstre le plus fort est « promu boss ». */
    private static HordeEntity promoted() {
        HordeEntity best = null;
        for (HordeEntity t : ConquestRules.pool(ConquestRules.virtualWave(fort.n, floors()))) if (best == null || ConquestRules.cost(t) > ConquestRules.cost(best)) best = t;
        return best;
    }

    /** Si le boss tiré a une arène utilisable (mod présent), la pose commence en tâche de fond. */
    private static void prepareArena(ServerLevel l) {
        if (arenaPrepared || fort == null) return;
        arenaPrepared = true;
        pickBossOnce();
        if (pickedBoss == null || pickedBoss.arena == null || pickedBoss.arena.isBlank()) return;
        com.google.gson.JsonObject a = ConquestArenas.find(pickedBoss.arena);
        if (!ConquestArenas.usable(a)) return;   // arène inconnue ou mod absent : combat au sommet, sans erreur
        ConquestArenas.prepareGame(l, a);
    }

    private static void portalFx(ServerLevel l, BlockPos c, boolean back) {
        double x = c.getX() + 0.5, y = c.getY(), z = c.getZ() + 0.5;
        for (int k = 0; k < 12; k++) {
            double a = RNG.nextDouble() * Math.PI * 2;
            l.sendParticles(back ? ParticleTypes.END_ROD : ParticleTypes.REVERSE_PORTAL, x + Math.cos(a) * 1.2, y + RNG.nextDouble() * 2.5, z + Math.sin(a) * 1.2, 1, 0, 0.02, 0, 0.01);
        }
        l.sendParticles(back ? ParticleTypes.GLOW : ParticleTypes.PORTAL, x, y + 1, z, 10, 0.3, 0.8, 0.3, 0.4);
    }

    private static boolean onPortal(ServerPlayer p, BlockPos c) {
        return Math.hypot(p.getX() - c.getX() - 0.5, p.getZ() - c.getZ() - 0.5) <= 1.4 && Math.abs(p.getY() - c.getY()) <= 2.5;
    }

    private static void sendTo(ServerLevel l, ServerPlayer p, BlockPos at, BlockPos face) {
        float yaw = face == null ? p.getYRot() : (float) Math.toDegrees(Math.atan2(-(face.getX() - at.getX()), face.getZ() - at.getZ()));
        p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0f);
        p.fallDistance = 0;
        l.playSound(null, at, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    /** Portail du sommet, compte à rebours, combat dans l'arène (boss ramené s'il en sort), portail de retour après la victoire. */
    private static void arenaTick(ServerLevel l, List<ServerPlayer> team, long now) {
        ConquestArenas.Job j = ConquestArenas.game();
        if (j == null || j.failed) {   // pose ratée : retour au combat du sommet
            arenaMode = false;
            if (!bossSpawned && !bossDead) bossAt = now + 60;
            return;
        }
        BlockPos portal = summitCenter();
        boolean war = fort.type == ConquestMap.Type.BOSS;
        if (!bossDead) {   // aller : portail au centre du sommet
            portalFx(l, portal, false);
            for (ServerPlayer p : team) {
                if (!onPortal(p, portal)) continue;
                if (!j.ready()) { p.displayClientMessage(WSLang.c("conquest.arena.preparing"), true); continue; }
                sendTo(l, p, j.playerSpawn, j.bossSpawn);
                if (arenaFirstAt < 0) arenaFirstAt = now;
            }
        }
        if (!j.ready()) return;
        if (!bossSpawned && !bossDead) {
            if (arenaFirstAt < 0) return;
            boolean all = !team.isEmpty();
            for (ServerPlayer p : team) if (!j.contains(p.getX(), p.getY(), p.getZ(), 8)) { all = false; break; }
            long left = arenaFirstAt + 200 - now;
            if (all || left <= 0) {
                spawnBoss(l);
                Component name = null;
                for (UUID id : BOSS) if (l.getEntity(id) instanceof LivingEntity e) { name = e.getDisplayName(); break; }
                for (ServerPlayer p : team) {
                    if (!j.contains(p.getX(), p.getY(), p.getZ(), 8)) continue;
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(name != null ? name : Component.literal(" ")));
                    p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c(war ? "conquest.cine.warlord" : "conquest.cine.guardian")));
                }
            } else for (ServerPlayer p : team)
                if (j.contains(p.getX(), p.getY(), p.getZ(), 8)) p.displayClientMessage(WSLang.c("conquest.arena.countdown", (left + 19) / 20), true);
            return;
        }
        if (bossSpawned && !bossDead) {
            boolean alive = false;
            for (UUID id : BOSS) {
                Entity e = l.getEntity(id);
                if (e == null || !e.isAlive()) continue;
                if (!alive && war && e instanceof LivingEntity w) warlordPhases(l, w, team);
                alive = true;
                bossLast = e.position();
                if (promotedBar != null && e instanceof LivingEntity le) promotedBar.setProgress(Math.max(0, le.getHealth() / le.getMaxHealth()));
                if (!j.contains(e.getX(), e.getY(), e.getZ(), 16) && j.bossSpawn != null) {   // sorti de l'arène : ramené
                    e.setDeltaMovement(Vec3.ZERO);
                    e.teleportTo(j.bossSpawn.getX() + 0.5, j.bossSpawn.getY(), j.bossSpawn.getZ() + 0.5);
                }
            }
            if (promotedBar != null) for (ServerPlayer p : l.players()) promotedBar.addPlayer(p);
            for (ServerPlayer p : team)   // tombé sous l'arène : ramené au point d'arrivée
                if (j.contains(p.getX(), p.getY() + 40, p.getZ(), 24) && p.getY() < j.box.minY() - 8) sendTo(l, p, j.playerSpawn, j.bossSpawn);
            if (!alive) bossKilled(l);
            return;
        }
        // Après la victoire : portail de retour (au point d'apparition du boss) vers le sommet
        BlockPos back = j.bossSpawn != null ? j.bossSpawn : j.playerSpawn;
        portalFx(l, back, true);
        for (ServerPlayer p : team) {
            if (!onPortal(p, back)) continue;
            sendTo(l, p, portal.offset(2, 0, 2), portal);
            p.displayClientMessage(WSLang.c("conquest.arena.returned"), true);
        }
    }

    // ─── Cinématique d'apparition du boss (comme celle du Titan de la Faille) ───

    /** Début de la cinématique (−1 = aucune), joueurs qui l'ont passée. */
    private static long bossCineAt = -1;
    private static final Set<UUID> CINE_SKIP = new HashSet<>();
    /** Apparition du boss, puis fin de la cinématique (ticks depuis le début). */
    private static final int CINE_SPAWN = 60, CINE_END = 110, CINE_WAKE = CINE_END + 40;   // le boss s'éveille 2 s après la fin
    private static boolean cineFreed;

    private static BlockPos summitCenter() { return fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ); }

    /** Bandes noires, caméra tournée vers le centre de l'arène, joueurs figés et protégés ; des flammes convergent vers le centre. */
    private static void startBossCine(ServerLevel l, long now) {
        bossCineAt = now;
        CINE_SKIP.clear();
        BlockPos c = summitCenter();
        int fog = fort.type == ConquestMap.Type.BOSS ? 0x5A0F1E : 0x4A2E14;
        for (ServerPlayer p : l.players()) {
            if (p.isSpectator() || !ConquestManager.member(p.getUUID())) continue;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CINE_END + 20, 9, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, CINE_END + 20, 128, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, CINE_END + 20, 4, false, false));
            com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                    new com.wavesurvivor.network.TitanCinePackets.Cine(true, CINE_END, c.getX() + 0.5, c.getY() + 2.5, c.getZ() + 0.5, true, fog));
        }
        l.playSound(null, c, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2f, 0.5f);
    }

    private static void bossCineTick(ServerLevel l, long now) {
        long t = now - bossCineAt;
        BlockPos c = summitCenter();
        double cx = c.getX() + 0.5, cy = c.getY(), cz = c.getZ() + 0.5;
        boolean war = fort.type == ConquestMap.Type.BOSS;
        if (t < CINE_SPAWN) {
            if (t % 2 == 0) {   // les flammes convergent vers le centre (count 0 : la vitesse donne la direction)
                double r = 9 - t * 0.12;
                for (int k = 0; k < 10; k++) {
                    double a = RNG.nextDouble() * Math.PI * 2, h = RNG.nextDouble() * 3.5;
                    double x = cx + r * Math.cos(a), z = cz + r * Math.sin(a), y = cy + h;
                    l.sendParticles(war ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, x, y, z, 0, cx - x, cy + 1.5 - y, cz - z, 0.07);
                }
                l.sendParticles(ParticleTypes.LARGE_SMOKE, cx, cy + 0.5, cz, 3, 0.4, 0.3, 0.4, 0.01);
            }
            if (t % 20 == 0) {
                l.playSound(null, c, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.5f, 0.7f);
                com.wavesurvivor.network.ScreenFxPacket.shakeNear(l, c, 48, 0.25f, 8);
            }
        } else if (t == CINE_SPAWN) {
            spawnBoss(l);
            if (BOSS.isEmpty()) { endBossCine(l); return; }
            Component name = null;
            for (UUID id : BOSS) if (l.getEntity(id) instanceof LivingEntity e) {
                if (e instanceof net.minecraft.world.entity.Mob m) m.setNoAi(true);   // figé jusqu'à la fin de la cinématique
                e.setInvulnerable(true);
                if (name == null) name = e.getDisplayName();
            }
            // Il apparaît au centre : les joueurs trop proches sont repoussés (plus de boss qui tombe sur quelqu'un)
            for (ServerPlayer p : l.players()) {
                double dx = p.getX() - cx, dz = p.getZ() - cz, d = Math.sqrt(dx * dx + dz * dz);
                if (d > 4.5 || p.isSpectator()) continue;
                if (d < 0.1) { dx = 1; dz = 0; d = 1; }
                p.setDeltaMovement(dx / d * 1.1, 0.45, dz / d * 1.1);
                p.hurtMarked = true;
            }
            l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, cx, cy + 1, cz, 1, 0, 0, 0, 0);
            l.sendParticles(war ? ParticleTypes.SOUL : ParticleTypes.LAVA, cx, cy + 1, cz, 40, 1.5, 1, 1.5, 0.05);
            com.wavesurvivor.network.ScreenFxPacket.shakeNear(l, c, 48, 1.1f, 16);
            for (ServerPlayer p : l.players()) {
                if (!ConquestManager.member(p.getUUID())) continue;
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 40, 10));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(name != null ? name : Component.literal(" ")));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c(war ? "conquest.cine.warlord" : "conquest.cine.guardian")));
            }
        } else if (t >= CINE_END && !cineFreed) {   // fin de la cinématique : les joueurs reprennent la main, le boss reste figé
            cineFreed = true;
            for (ServerPlayer p : l.players()) {
                if (!ConquestManager.member(p.getUUID()) || CINE_SKIP.contains(p.getUUID())) continue;
                freeFromCine(p);
                p.displayClientMessage(WSLang.c("conquest.cine.waking"), true);
            }
        } else if (t >= CINE_WAKE) endBossCine(l);
        if (t > CINE_SPAWN && t < CINE_WAKE && t % 5 == 0)   // figé : aura qui pulse jusqu'à l'éveil
            for (UUID id : BOSS) if (l.getEntity(id) instanceof LivingEntity e)
                l.sendParticles(ParticleTypes.ENCHANT, e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 8, 0.6, 0.8, 0.6, 0.6);
    }

    /** Fin : le boss s'anime, les joueurs reprennent la main. */
    private static void endBossCine(ServerLevel l) {
        bossCineAt = -1;
        boolean playersFreed = cineFreed;
        cineFreed = false;
        for (UUID id : BOSS) if (l.getEntity(id) instanceof LivingEntity e) {
            if (e instanceof net.minecraft.world.entity.Mob m) m.setNoAi(false);
            e.setInvulnerable(false);
        }
        if (!playersFreed) for (ServerPlayer p : l.players()) {
            if (!ConquestManager.member(p.getUUID()) || CINE_SKIP.contains(p.getUUID())) continue;
            freeFromCine(p);
        }
        CINE_SKIP.clear();
        l.playSound(null, summitCenter(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 0.7f);   // il s'éveille
    }

    private static void freeFromCine(ServerPlayer p) {
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.JUMP);
        p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.TitanCinePackets.Cine(false, 0, 0, 0, 0, false));
    }

    /** Un joueur passe la cinématique (Maj maintenue) : il reprend la main, le boss reste figé jusqu'à la fin prévue. */
    public static void cineSkip(ServerPlayer p) {
        ConquestTaunt.skip(p);
        if (bossCineAt < 0 || !CINE_SKIP.add(p.getUUID())) return;
        freeFromCine(p);
    }

    /**
     * Seigneur de guerre (forteresse Boss) : 3 phases selon ses PV.
     * 75 % → renforts d'élites ; 50 % → rage (vitesse, force, résistance) ; 25 % → nouveaux renforts et fureur (force et vitesse II).
     */
    private static void warlordPhases(ServerLevel l, LivingEntity w, List<ServerPlayer> team) {
        float ratio = w.getHealth() / Math.max(1, w.getMaxHealth());
        com.google.gson.JsonArray phases = warlordPhaseList();
        int target = 0;
        for (int i = 0; i < phases.size(); i++) if (ratio * 100 <= num(phases.get(i).getAsJsonObject(), "at", 0)) target = i + 1;
        while (warPhase < target) {
            warPhase++;
            com.google.gson.JsonObject ph = phases.get(warPhase - 1).getAsJsonObject();
            // Effets permanents (vitesse, force, résistance…) : niveau = amp + 1
            if (ph.has("effects") && ph.get("effects").isJsonArray()) for (var el : ph.getAsJsonArray("effects")) {
                if (!el.isJsonObject()) continue;
                var eo = el.getAsJsonObject();
                net.minecraft.resources.ResourceLocation rl = net.minecraft.resources.ResourceLocation.tryParse(eo.has("id") ? eo.get("id").getAsString() : "");
                var eff = rl == null ? null : net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(rl);
                if (eff != null) w.addEffect(new MobEffectInstance(eff, Integer.MAX_VALUE, Math.max(0, num(eo, "amp", 0)), false, true));
            }
            // Compétences gagnées à cette phase
            if (ph.has("skills") && ph.get("skills").isJsonArray()) {
                List<String> sk = new ArrayList<>();
                for (var el : ph.getAsJsonArray("skills")) sk.add(el.getAsString());
                if (!sk.isEmpty()) giveSkills(w, sk, 99);
            }
            int reinforce = num(ph, "reinforce", 0) + num(ph, "perPlayer", 0) * Math.max(1, team.size());
            ConquestFx.shockwave(l, w.position());   // le sol se soulève en anneaux autour de lui
            for (ServerPlayer p : team) com.wavesurvivor.network.ScreenFxPacket.send(p, 0x70FF1010, 0.8f, 14);   // flash rouge + secousse
            if (reinforce > 0) warlordReinforcements(l, reinforce);
            if (warPhase >= phases.size() && phases.size() > 1) {   // dernière phase : fureur
                l.playSound(null, w.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.5f, 0.8f);
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, w.getX(), w.getY() + 1, w.getZ(), 80, 1.5, 1.5, 1.5, 0.05);
            } else if (ph.has("effects") && ph.getAsJsonArray("effects").size() > 0) {
                l.playSound(null, w.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2f, 0.6f);
                l.sendParticles(ParticleTypes.ANGRY_VILLAGER, w.getX(), w.getY() + 2, w.getZ(), 20, 1, 1, 1, 0);
            }
            for (ServerPlayer p : l.players()) {
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(" ")));
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c("conquest.warlord.phase" + Math.min(3, warPhase))));
            }
        }
    }

    private static int num(com.google.gson.JsonObject o, String k, int def) { return o != null && o.has(k) ? o.get(k).getAsInt() : def; }

    private static double dbl(com.google.gson.JsonObject o, String k, double def) { return o != null && o.has(k) ? o.get(k).getAsDouble() : def; }

    /** Phases du Seigneur de guerre (éditeur), sinon celles d'origine : 75 % renforts, 50 % rage, 25 % renforts + fureur. */
    private static com.google.gson.JsonArray warlordPhaseList() {
        var w = ConquestRules.cfg().warlord;
        com.google.gson.JsonArray src = w != null && w.has("phases") && w.get("phases").isJsonArray() ? w.getAsJsonArray("phases") : warlordDefaults().getAsJsonArray("phases");
        // Triées du seuil le plus haut au plus bas (l'éditeur peut les donner dans n'importe quel ordre)
        List<com.google.gson.JsonObject> l = new ArrayList<>();
        for (var el : src) if (el.isJsonObject()) l.add(el.getAsJsonObject());
        l.sort((x, y) -> Integer.compare(num(y, "at", 0), num(x, "at", 0)));
        com.google.gson.JsonArray out = new com.google.gson.JsonArray();
        for (var o : l) out.add(o);
        return out;
    }

    /** Réglages d'origine du Seigneur de guerre (aussi chargés par le bouton « Personnaliser » de l'éditeur). */
    public static com.google.gson.JsonObject warlordDefaults() {
        com.google.gson.JsonObject w = new com.google.gson.JsonObject();
        w.addProperty("scale", 2.2);
        w.addProperty("knockback", 0.8);
        w.addProperty("guardianSkills", 4);
        w.addProperty("reinforceHp", 2.5);
        w.addProperty("reinforceDamage", 1.4);
        com.google.gson.JsonArray ph = new com.google.gson.JsonArray();
        ph.add(phase(75, 2, 1));
        com.google.gson.JsonObject p2 = phase(50, 0, 0);
        p2.add("effects", effects("minecraft:speed", 0, "minecraft:strength", 0, "minecraft:resistance", 0));
        ph.add(p2);
        com.google.gson.JsonObject p3 = phase(25, 3, 1);
        p3.add("effects", effects("minecraft:speed", 1, "minecraft:strength", 1));
        ph.add(p3);
        w.add("phases", ph);
        return w;
    }

    private static com.google.gson.JsonObject phase(int at, int reinforce, int perPlayer) {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("at", at);
        o.addProperty("reinforce", reinforce);
        o.addProperty("perPlayer", perPlayer);
        o.add("effects", new com.google.gson.JsonArray());
        o.add("skills", new com.google.gson.JsonArray());
        return o;
    }

    private static com.google.gson.JsonArray effects(Object... idAmp) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        for (int i = 0; i + 1 < idAmp.length; i += 2) {
            com.google.gson.JsonObject e = new com.google.gson.JsonObject();
            e.addProperty("id", (String) idAmp[i]);
            e.addProperty("amp", (Integer) idAmp[i + 1]);
            a.add(e);
        }
        return a;
    }

    private static com.google.gson.JsonObject warlordCfg() {
        var w = ConquestRules.cfg().warlord;
        return w != null ? w : warlordDefaults();
    }

    /** Renforts du Seigneur de guerre : élites du thème, au bord de l'arène. */
    private static void warlordReinforcements(ServerLevel l, int count) {
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(fort.n, floors()));
        if (pool.isEmpty()) return;
        ConquestArenas.Job aj = arenaMode ? ConquestArenas.game() : null;   // 2.2 : en arène, autour du point du boss
        double r = aj != null ? 6 : fort.gen.summitR - 4;
        for (int i = 0; i < count; i++) {
            double a = RNG.nextDouble() * Math.PI * 2;
            BlockPos at = aj != null && aj.bossSpawn != null
                    ? aj.bossSpawn.offset((int) Math.round(r * Math.cos(a)), 0, (int) Math.round(r * Math.sin(a)))
                    : fort.world((int) Math.round(fort.gen.summitX + r * Math.cos(a)), fort.gen.summitY + 1, (int) Math.round(fort.gen.summitZ + r * Math.sin(a)));
            LivingEntity le = spawnUnit(l, pool.get(RNG.nextInt(pool.size())), at, dbl(warlordCfg(), "reinforceHp", 2.5), dbl(warlordCfg(), "reinforceDamage", 1.4), true);
            if (le != null) ConquestFx.rise(l, le, 24);   // il sort du sol
        }
    }

    private static void spawnBoss(ServerLevel l) {
        bossSpawned = true;
        ConquestArenas.Job aj = arenaMode ? ConquestArenas.game() : null;
        BlockPos at = aj != null && aj.bossSpawn != null ? aj.bossSpawn : fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ);
        List<BossWave> bosses = ConquestRules.bosses(fort.n, fort.type == ConquestMap.Type.BOSS);
        if (!bosses.isEmpty() || pickedBoss != null) {
            BossWave bw = pickedBoss != null ? pickedBoss : ConquestRules.pickBoss(bosses, RNG);   // tirage au poids (éditeur : Monstres › Gardiens), fait à l'avance en 2.2
            Set<UUID> before = new HashSet<>();
            AABB zone = new AABB(at).inflate(16);
            for (Entity e : l.getEntitiesOfClass(LivingEntity.class, zone)) before.add(e.getUUID());
            if (com.wavesurvivor.horde.boss.BossManager.spawnBoss(l, bw, at, 2, l.getServer())) {
                for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, zone, x -> !(x instanceof Player) && !before.contains(x.getUUID()))) {
                    if (!com.wavesurvivor.horde.boss.BossManager.isBoss(e.getUUID())) continue;
                    ConquestRules.scale(e, fort.n, fort.type == ConquestMap.Type.BOSS ? ConquestRules.cfg().bossFortressHp : 1, 1);
                    e.getPersistentData().putBoolean("ws_conquest_unit", true);
                    if (bw.conquestSkills != null && !bw.conquestSkills.isEmpty()) giveSkills(e, bw.conquestSkills, 99);   // ses compétences à lui
                    else {
                        if (!com.wavesurvivor.horde.skill.SkillManager.snapshot().containsKey(e.getUUID())) giveSkills(e, ConquestRules.cfg().guardianSkills, guardianSkillCount());
                        if (fort.type == ConquestMap.Type.BOSS) giveSkills(e, ConquestRules.cfg().warlordSkills, 99);
                    }
                    BOSS.add(e.getUUID());
                }
            }
        }
        if (BOSS.isEmpty()) {   // pas de boss dans la horde : le monstre le plus fort, « promu boss »
            HordeEntity best = promoted();
            if (best != null) {
                LivingEntity le = spawnUnit(l, best, at, ConquestRules.cfg().promotedBossHpMult * (fort.type == ConquestMap.Type.BOSS ? ConquestRules.cfg().bossFortressHp : 1), 1.5, false);
                if (le != null) {
                    boolean war = fort.type == ConquestMap.Type.BOSS;
                    Component name = WSLang.c(war ? "conquest.warlord_name" : "conquest.guardian_name", le.getType().getDescription().getString());
                    le.setCustomName(name.copy().withStyle(war ? net.minecraft.ChatFormatting.DARK_PURPLE : net.minecraft.ChatFormatting.DARK_RED));
                    le.setCustomNameVisible(true);
                    com.wavesurvivor.compat.PehkuiCompat.setScale(le, war ? dbl(warlordCfg(), "scale", 2.2) : 1.6);
                    le.getPersistentData().putBoolean("ws_boss_scaled", true);
                    if (war) {   // Seigneur de guerre : compétences propres + 4 de gardien, insensible au feu, difficile à repousser
                        giveSkills(le, ConquestRules.cfg().warlordSkills, 99);
                        List<String> rest = new ArrayList<>(ConquestRules.cfg().guardianSkills);
                        rest.removeAll(ConquestRules.cfg().warlordSkills);
                        giveSkills(le, rest, num(warlordCfg(), "guardianSkills", 4));
                        le.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, Integer.MAX_VALUE, 0, false, false));
                        var kb = le.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
                        if (kb != null) kb.setBaseValue(Math.max(0, Math.min(1, dbl(warlordCfg(), "knockback", 0.8))));
                    } else giveSkills(le, ConquestRules.cfg().guardianSkills, guardianSkillCount());
                    BOSS.add(le.getUUID());
                    promotedBar = new ServerBossEvent(name, war ? BossEvent.BossBarColor.PURPLE : BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
                    promotedBar.setDarkenScreen(true);
                }
            }
        }
        if (BOSS.isEmpty()) {   // rien à faire apparaître : le Monolithe tout de suite
            WaveSurvivorMod.LOGGER.warn("[Conquête] Aucun boss n'a pu apparaître au sommet de la forteresse {}.", fort.n);
            bossKilled(l);
            return;
        }
        l.playSound(null, at, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 1.5f, 0.8f);
        l.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 60, 1, 1.5, 1, 0.05);
    }

    /** Boss vaincu : clé du gardien, Monolithe et coffre du gardien au centre de l'arène. */
    private static void bossKilled(ServerLevel l) {
        if (bossDead) return;
        bossDead = true;
        clearMutator();
        if (promotedBar != null) promotedBar.removeAllPlayers();
        promotedBar = null;
        BlockPos c = fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ);
        Vec3 drop = bossLast != null ? bossLast : Vec3.atCenterOf(c.above());
        drop(l, drop, ConquestLoot.stack("wavesurvivor:conquest_guardian_key", 1));
        if (RNG.nextInt(100) < 25) drop(l, drop, ConquestLoot.stack("wavesurvivor:conquest_vial", 1));
        drop(l, drop, ConquestLoot.stack("wavesurvivor:conquest_seal", 5 + RNG.nextInt(6) + fort.n / 2));
        boolean razzia = ConquestStandards.razzia(l.getServer());   // maîtrise du Pillard : Charge de brèche, coffre du gardien doublé
        if (razzia) drop(l, drop, ConquestLoot.stack("wavesurvivor:conquest_breach_charge", 1));
        monolith = c;
        l.setBlock(c, com.wavesurvivor.registry.ModBlocks.ALTAR_CRYSTAL.get().defaultBlockState(), 3);
        ConquestPacts.onConquered(l, fort);   // 2.2 : récompense du pacte du camp (au pied du Monolithe, une fois posé)
        guardianChest = c.offset(0, 0, 3);
        l.setBlock(guardianChest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH), 3);
        if (l.getBlockEntity(guardianChest) instanceof Container ct) {
            ConquestLoot.fill(ct, fort.n, ConquestLoot.Chest.GUARDIAN, RNG);
            if (razzia) {
                List<ItemStack> keep = new ArrayList<>();
                for (int i = 0; i < ct.getContainerSize(); i++) if (!ct.getItem(i).isEmpty()) keep.add(ct.getItem(i).copy());
                ConquestLoot.fill(ct, fort.n, ConquestLoot.Chest.GUARDIAN, RNG);
                for (ItemStack st : keep) for (int i = 0; i < ct.getContainerSize(); i++) if (ct.getItem(i).isEmpty()) { ct.setItem(i, st); break; }
                if (ConquestStandards.razziaTriple(l.getServer())) {   // 2.2 — Pilleur III : coffre du gardien triplé
                    List<ItemStack> keep2 = new ArrayList<>();
                    for (int i = 0; i < ct.getContainerSize(); i++) if (!ct.getItem(i).isEmpty()) keep2.add(ct.getItem(i).copy());
                    ConquestLoot.fill(ct, fort.n, ConquestLoot.Chest.GUARDIAN, RNG);
                    for (ItemStack st : keep2) for (int i = 0; i < ct.getContainerSize(); i++) if (ct.getItem(i).isEmpty()) { ct.setItem(i, st); break; }
                }
            }
            ConquestChests.track(ct, guardianChest, ConquestLoot.Chest.GUARDIAN, fort.n, razzia);   // chacun sa part du coffre du gardien (la clé l'ouvre pour toute l'équipe)
        }
        l.sendParticles(ParticleTypes.END_ROD, c.getX() + 0.5, c.getY() + 1, c.getZ() + 0.5, 80, 0.5, 3, 0.5, 0.05);
        l.playSound(null, c, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2f, 0.7f);
        ConquestManager.fortressConquered(l.getServer(), fort);
        for (ServerPlayer p : l.players()) {
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(WSLang.c("conquest.conquered_title")));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(WSLang.c("conquest.conquered_sub", fort.n)));
            p.sendSystemMessage(WSLang.c("conquest.monolith_help"));
        }
    }

    private static void drop(ServerLevel l, Vec3 at, ItemStack st) {
        if (st.isEmpty()) return;
        ItemEntity ie = new ItemEntity(l, at.x, at.y + 0.5, at.z, st);
        ie.setDefaultPickUpDelay();
        ie.setUnlimitedLifetime();
        l.addFreshEntity(ie);
    }

    // ─── Étape 4 : marchand, alliés, combats d'événement ───

    /** Marchand de la forteresse Marchand : un colporteur immobile dans l'entrée, qui vend contre des Sceaux de conquête. */
    /**
     * Forteresse Marchand : 3 marchands dans l'entrée (prix en Sceaux, remise des trophées comprise ; les remises propres au joueur
     * — Langue d'argent, Fortune 2, Pillard — s'appliquent à l'ouverture de l'échange).
     * Intendant (vivres, potions, flèches), Armurier (armes et armures du palier), Mystique (objets de Conquête, reliquaire, fragments).
     */
    private static void spawnMerchant(ServerLevel l, ConquestFortress f) {
        FortressGen.Room r = f.gen.floors.get(0).room(FortressGen.Kind.ENTRANCE);
        if (r == null) return;
        int disc = ConquestBonus.discount();
        int tier = Math.min(3, ConquestLoot.tier(f.n) + 1);
        int[][] at = {{-3, -3}, {3, -3}, {0, 3}};
        String[] roles = {"quartermaster", "armorer", "mystic"};
        net.minecraft.world.entity.npc.VillagerProfession[] jobs = {net.minecraft.world.entity.npc.VillagerProfession.BUTCHER,
                net.minecraft.world.entity.npc.VillagerProfession.ARMORER, net.minecraft.world.entity.npc.VillagerProfession.CLERIC};
        for (int i = 0; i < 3; i++) {
            BlockPos p = freeAt(r, at[i][0], at[i][1]);
            if (p == null) p = spot(r, true);
            if (p == null) continue;
            net.minecraft.world.entity.npc.Villager v = EntityType.VILLAGER.create(l);
            if (v == null) continue;
            float yaw = (float) Math.toDegrees(Math.atan2(-(r.cx - (p.getX() - f.origin.getX())), r.cz - (p.getZ() - f.origin.getZ())));
            v.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0);
            v.setYHeadRot(yaw);
            v.setVillagerData(v.getVillagerData().setProfession(jobs[i]).setLevel(5).setType(net.minecraft.world.entity.npc.VillagerType.PLAINS));
            v.setVillagerXp(0);
            v.setNoAi(true);
            v.setInvulnerable(true);
            v.setPersistenceRequired();
            v.setCustomName(WSLang.c("conquest.merchant." + roles[i]));
            v.setCustomNameVisible(true);
            v.getPersistentData().putBoolean("ws_horde_unit", true);   // retiré avec les restes de partie
            v.getPersistentData().putBoolean("ws_conquest_merchant", true);
            net.minecraft.world.item.trading.MerchantOffers offers = new net.minecraft.world.item.trading.MerchantOffers();
            fillShop(offers, roles[i], tier, disc);
            v.setOffers(offers);
            Entity placed = com.wavesurvivor.horde.merchant.WsVillagers.summon(l, v);   // 2.2 : type « invoqué »
            if (merchant == null && placed != null) merchant = placed.getUUID();
        }
    }

    /** 2.2 — Le prisonnier devenu marchand : un seul marchand (rôle au hasard) dans l'entrée de la forteresse. */
    static void spawnPrisonerMerchant(ServerLevel l, ConquestFortress f) {
        if (f.type == ConquestMap.Type.MERCHANT) return;   // l'île Marchand a déjà ses 3 boutiques
        FortressGen.Room r = f.gen.floors.get(0).room(FortressGen.Kind.ENTRANCE);
        if (r == null) return;
        String[] roles = {"quartermaster", "armorer", "mystic"};
        net.minecraft.world.entity.npc.VillagerProfession[] jobs = {net.minecraft.world.entity.npc.VillagerProfession.BUTCHER,
                net.minecraft.world.entity.npc.VillagerProfession.ARMORER, net.minecraft.world.entity.npc.VillagerProfession.CLERIC};
        int i = RNG.nextInt(3);
        BlockPos p = freeAt(r, 3, -3);
        if (p == null) p = freeAt(r, -3, -3);
        if (p == null) p = spot(r, true);
        if (p == null) return;
        net.minecraft.world.entity.npc.Villager v = EntityType.VILLAGER.create(l);
        if (v == null) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-(r.cx - (p.getX() - f.origin.getX())), r.cz - (p.getZ() - f.origin.getZ())));
        v.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0);
        v.setYHeadRot(yaw);
        v.setVillagerData(v.getVillagerData().setProfession(jobs[i]).setLevel(5).setType(net.minecraft.world.entity.npc.VillagerType.PLAINS));
        v.setVillagerXp(0);
        v.setNoAi(true);
        v.setInvulnerable(true);
        v.setPersistenceRequired();
        v.setCustomName(WSLang.c("conquest.prisoner.merchant_name", WSLang.t("conquest.merchant." + roles[i])));
        v.setCustomNameVisible(true);
        v.getPersistentData().putBoolean("ws_horde_unit", true);
        v.getPersistentData().putBoolean("ws_conquest_merchant", true);
        net.minecraft.world.item.trading.MerchantOffers offers = new net.minecraft.world.item.trading.MerchantOffers();
        fillShop(offers, roles[i], Math.min(3, ConquestLoot.tier(f.n) + 1), ConquestBonus.discount());
        v.setOffers(offers);
        Entity placed = com.wavesurvivor.horde.merchant.WsVillagers.summon(l, v);   // 2.2 : type « invoqué »
        if (merchant == null && placed != null) merchant = placed.getUUID();
    }

    /** Case libre (2 de haut, sol plein) à (cx + dx, cz + dz) dans la salle, ou null. */
    private static BlockPos freeAt(FortressGen.Room r, int dx, int dz) {
        FortressGen g = fort.gen;
        int x = r.cx + dx, z = r.cz + dz;
        BlockState fl = g.get(x, r.y0, z);
        if (fl == null || !fl.isSolid() || g.get(x, r.y0 + 1, z) != null || g.get(x, r.y0 + 2, z) != null) return null;
        return fort.world(x, r.y0 + 1, z);
    }

    private static void fillShop(net.minecraft.world.item.trading.MerchantOffers offers, String role, int tier, int disc) {
        net.minecraft.world.item.Item seal = ConquestLoot.stack("wavesurvivor:conquest_seal", 1).getItem();
        java.util.function.BiConsumer<ItemStack, Integer> sell = (st, price) -> {
            if (st.isEmpty()) return;
            int pr = Math.max(1, Math.min(64, (int) Math.round(price * (100 - disc) / 100.0)));
            offers.add(new net.minecraft.world.item.trading.MerchantOffer(new ItemStack(seal, pr), st, 4, 0, 0f));
        };
        // Articles de la boutique (éditeur : Conquête › Butin › Boutiques, sinon d'origine), selon le palier
        com.google.gson.JsonObject shop = ConquestLoot.shop(role);
        if (shop.has("items") && shop.get("items").isJsonArray()) for (var el : shop.getAsJsonArray("items")) {
            if (!el.isJsonObject()) continue;
            var o = el.getAsJsonObject();
            int min = o.has("minTier") ? o.get("minTier").getAsInt() : 1, max = o.has("maxTier") ? o.get("maxTier").getAsInt() : 0;
            if (tier + 1 < min || (max > 0 && tier + 1 > max)) continue;
            sell.accept(ConquestLoot.stack(o.has("item") ? o.get("item").getAsString() : "", o.has("count") ? o.get("count").getAsInt() : 1),
                    o.has("price") ? o.get("price").getAsInt() : 1);
        }
        if ("armorer".equals(role) && (!shop.has("autoGear") || shop.get("autoGear").getAsBoolean())) {
            // Panoplie complète du palier (casque, plastron, jambières, bottes) + armes, prix selon la valeur en PR
            double mult = shop.has("gearPrice") ? shop.get("gearPrice").getAsDouble() : 2.5;
            for (String part : new String[]{"helmet", "chestplate", "leggings", "boots", "sword", "axe", "bow", "crossbow"}) {
                ItemStack st = ConquestLoot.gearOf(tier, part, RNG);
                if (!st.isEmpty()) sell.accept(st, Math.max(4, (int) Math.round(ConquestLoot.value(st) * mult)));
            }
        }
        if ("mystic".equals(role)) {
            int n = shop.has("scrolls") ? shop.get("scrolls").getAsInt() : 3;
            for (int k = 0; k < n; k++) {   // parchemins d'Iron's (si installé) : prix selon la rareté
                ItemStack sc = ConquestIrons.randomScroll(RNG);
                if (!sc.isEmpty()) sell.accept(sc, new int[]{8, 14, 22, 35, 60}[ConquestIrons.scrollRarity(sc)]);
            }
        }
    }

    /** Alliés de l'équipe (golems nommés, ils attaquent les monstres) posés au début de la forteresse. */
    private static void spawnAllies(ServerLevel l, BlockPos at) {
        ALLY_IDS.clear();
        for (ConquestBonus.Ally a : ConquestBonus.ALLIES) {
            var g = EntityType.IRON_GOLEM.create(l);
            if (g == null) continue;
            g.moveTo(at.getX() + 0.5 + RNG.nextInt(3) - 1, at.getY(), at.getZ() + 0.5 + RNG.nextInt(3) - 1, 180, 0);
            g.setPlayerCreated(true);
            g.setPersistenceRequired();
            g.setCustomName(WSLang.c(a.name()));
            g.setCustomNameVisible(true);
            var hp = g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (hp != null) hp.setBaseValue(a.elite() ? 220 : 120);
            var dmg = g.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
            if (dmg != null) dmg.setBaseValue(a.elite() ? 22 : 14);
            g.setHealth(g.getMaxHealth());
            g.getPersistentData().putBoolean("ws_conquest_ally", true);
            l.addFreshEntity(g);
            ALLY_IDS.add(g.getUUID());
        }
    }

    /** Nouvel étage : les alliés rejoignent l'entrée de l'étage. */
    private static void moveAllies(ServerLevel l) {
        BlockPos at = entrancePoint();
        if (at == null) return;
        for (UUID id : ALLY_IDS) {
            Entity g = l.getEntity(id);
            if (g != null && g.isAlive()) g.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        }
    }

    /** Récompense d'équipe au pied du Monolithe (événements). */
    static void dropAtMonolith(ItemStack st) {
        if (st.isEmpty() || fort == null) return;
        ServerLevel l = level(net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer());
        if (l == null) return;
        BlockPos m = monolith != null ? monolith : entrancePoint();
        if (m == null) return;
        drop(l, Vec3.atCenterOf(m.offset(0, 0, -2)), st);
    }

    /**
     * Combat d'événement au sommet : {@code count} monstres (−1 = une vague selon le budget), PV × {@code hp}, élites ou non.
     * {@code reward} est lancé quand ils sont tous tombés. @return vrai si au moins un monstre est apparu.
     */
    /** 2.2 — Alarme de la salle forte : {@code count} gardes d'élite devant la porte. */
    static List<java.util.UUID> vaultGuards(ServerLevel l, BlockPos at, int count) {
        List<java.util.UUID> out = new ArrayList<>();
        if (fort == null) return out;
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(fort.n, floors()));
        if (pool.isEmpty()) return out;
        for (int i = 0; i < count; i++) {
            BlockPos q = at.offset(RNG.nextInt(3) - 1, 0, RNG.nextInt(3) - 1);
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, q.getX() + 0.5, q.getY() + 1, q.getZ() + 0.5, 20, 0.3, 0.8, 0.3, 0.05);
            LivingEntity le = spawnUnit(l, pool.get(RNG.nextInt(pool.size())), q, eliteHp(), eliteDmg(), true);
            if (le != null) out.add(le.getUUID());
        }
        return out;
    }

    static boolean eventFight(MinecraftServer server, int count, double hp, boolean elite, Runnable reward) {
        ServerLevel l = level(server);
        if (l == null || fort == null) return false;
        BlockPos c = EventIsle.center() != null ? EventIsle.center().above() : fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ);
        int players = Math.max(1, ConquestEvents.team(server).size());
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(fort.n, floors()));
        if (pool.isEmpty()) return false;
        List<HordeEntity> picks = new ArrayList<>();
        if (count < 0) {
            double budget = ConquestRules.budget(fort.n, 0, players) * 0.6;
            int guard = 0;
            while (budget >= 1 && guard++ < 60) {
                HordeEntity t = pool.get(RNG.nextInt(pool.size()));
                if (ConquestRules.cost(t) > budget) continue;
                budget -= ConquestRules.cost(t);
                picks.add(t);
            }
        } else {
            HordeEntity best = null;
            for (HordeEntity t : pool) if (best == null || ConquestRules.cost(t) > ConquestRules.cost(best)) best = t;
            for (int i = 0; i < count; i++) picks.add(best);
        }
        FIGHT.clear();
        for (int i = 0; i < picks.size(); i++) {
            double a = Math.PI * 2 * i / Math.max(1, picks.size());
            int rad = EventIsle.center() != null ? 4 : 6;
            BlockPos at = c.offset((int) Math.round(Math.cos(a) * rad), 0, (int) Math.round(Math.sin(a) * rad));
            l.sendParticles(ParticleTypes.REVERSE_PORTAL, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 20, 0.3, 0.8, 0.3, 0.05);
            LivingEntity le = spawnUnit(l, picks.get(i), at, hp, elite ? 1.4 : 1, elite);
            if (le != null) FIGHT.add(le.getUUID());
        }
        if (FIGHT.isEmpty()) {
            if (reward != null) reward.run();
            return false;
        }
        fightReward = reward;
        l.playSound(null, c, SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 1.5f, 0.7f);
        return true;
    }

    /** L'équipe arrive sur l'île d'événement : téléportée face au Monolithe de l'île (carte, récompenses, combats). */
    static void atEventIsle(MinecraftServer server) {
        ServerLevel l = level(server);
        BlockPos a = EventIsle.arrival();
        if (l == null || a == null) return;
        monolith = EventIsle.monolith();
        for (ServerPlayer p : team(server)) {
            p.teleportTo(l, a.getX() + 0.5, a.getY(), a.getZ() + 0.5, 180f, 0f);
            p.fallDistance = 0;
        }
    }

    /** Plus aucun monstre de combat d'événement debout ? */
    static boolean eventFightOver() { return FIGHT.isEmpty(); }

    // ─── Reprise après redémarrage ───

    /**
     * Reprise d'une forteresse déjà conquise : le boss n'est plus là, le Monolithe attend au sommet (le coffre du gardien a déjà été ouvert
     * avant l'arrêt). L'équipe est envoyée à côté du Monolithe.
     */
    static void resumeConquered(MinecraftServer server) {
        ServerLevel l = level(server);
        if (l == null || fort == null) return;
        ConquestTaunt.clear(server);   // déjà conquise : plus de Boss pour provoquer
        floor = floors();
        objDone = false;
        bossSpawned = true;
        bossDead = true;
        BlockPos c = fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ);
        monolith = c;
        l.setBlock(c, com.wavesurvivor.registry.ModBlocks.ALTAR_CRYSTAL.get().defaultBlockState(), 3);
        BlockPos at = c.offset(0, 0, -3);
        for (ServerPlayer p : team(server)) {
            p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
            p.fallDistance = 0;
            p.sendSystemMessage(WSLang.c("conquest.monolith_help"));
        }
    }

    // ─── Commande de test ───

    /** /ws conquest skip : objectif de l'étage rempli (ou boss vaincu). @return faux si rien à passer. */
    public static boolean skip(MinecraftServer server) {
        ServerLevel l = level(server);
        if (l == null || fort == null) return false;
        if (floor >= 0 && floor < floors() && !objDone) {
            for (UUID id : UNITS) { Entity e = l.getEntity(id); if (e != null) e.discard(); }
            completeFloor(l);
            return true;
        }
        if (floor == floors() && !bossDead) {
            for (UUID id : BOSS) { Entity e = l.getEntity(id); if (e != null) e.discard(); }
            if (!bossSpawned) bossSpawned = true;
            bossKilled(l);
            return true;
        }
        return false;
    }

    // ─── Commandes de test (/ws conquest …) ───

    /** Étage en cours (−1 = porte, floors() = sommet). */
    public static int floorIndex() { return floor; }

    /** Test : force l'événement du jardin de la forteresse en cours (spirit, ambush, fountain). */
    public static boolean testGarden(MinecraftServer server, String ev) {
        ServerLevel l = level(server);
        return fort != null && l != null && ConquestGarden.force(l, fort, ev);
    }

    public static int floorCount() { return floors(); }

    /** Tue les monstres de l'étage en cours sans valider l'objectif (tester les grilles, les salles vides). */
    public static int testKill(MinecraftServer server) {
        ServerLevel l = level(server);
        if (l == null) return 0;
        int n = 0;
        for (UUID id : new ArrayList<>(UNITS)) { Entity e = l.getEntity(id); if (e != null) { e.discard(); n++; } }
        UNITS.clear();
        return n;
    }

    /** Ouvre toutes les grilles de l'étage en cours. */
    public static int testGates(MinecraftServer server) {
        ServerLevel l = level(server);
        if (l == null || fort == null || floor < 0 || floor >= floors()) return 0;
        for (FortressGen.Gate g : fort.gen.floors.get(floor).gates) openGate(l, g);
        return fort.gen.floors.get(floor).gates.size();
    }

    /**
     * Va directement à l'étage {@code target} (0 … floors() ; floors() = sommet) : les monstres de l'étage en cours disparaissent,
     * les verrous et les grilles des étages précédents s'ouvrent (sans bénédiction de fin d'étage), l'équipe est téléportée dans
     * l'entrée de l'étage visé, qui démarre normalement.
     */
    public static boolean testGoto(MinecraftServer server, int target) {
        ServerLevel l = level(server);
        if (l == null || fort == null || target < 0 || target > floors() || target <= floor) return false;
        testKill(server);
        for (int k = Math.max(0, floor); k < target; k++) {
            FortressGen.Floor fl = fort.gen.floors.get(k);
            for (int[] b : fl.lock) {
                BlockPos p = fort.world(b[0], b[1], b[2]);
                if (l.getBlockState(p).is(Blocks.IRON_BARS)) l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
            }
            for (FortressGen.Gate g : fl.gates) openGate(l, g);
        }
        floor = target - 1;
        objDone = true;
        timerEnd = -1;
        BlockPos at;
        if (target == floors()) at = fort.world(fort.gen.summitX, fort.gen.summitY + 1, fort.gen.summitZ + 6);
        else {
            FortressGen.Room r = fort.gen.floors.get(target).room(FortressGen.Kind.ENTRANCE);
            at = r == null ? null : spot(r, true);
        }
        if (at == null) return false;
        for (ServerPlayer p : team(server)) {
            p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p.getYRot(), 0f);
            p.fallDistance = 0;
        }
        return true;
    }

    /** Téléporte le joueur au centre d'une salle de ce type (étage en cours d'abord, sinon le premier étage qui en a une). */
    public static boolean testTp(ServerPlayer p, FortressGen.Kind kind) {
        ServerLevel l = level(p.getServer());
        if (l == null || fort == null) return false;
        List<FortressGen.Floor> order = new ArrayList<>();
        if (floor >= 0 && floor < floors()) order.add(fort.gen.floors.get(floor));
        order.addAll(fort.gen.floors);
        for (FortressGen.Floor fl : order) {
            FortressGen.Room r = fl.room(kind);
            if (r == null) continue;
            BlockPos at = spot(r, true);
            if (at == null) at = fort.world(r.cx, r.y0 + 1, r.cz);
            p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p.getYRot(), 0f);
            p.fallDistance = 0;
            return true;
        }
        return false;
    }

    // ─── Carte de l'étage (2.2) ───

    /**
     * Carte envoyée à chaque joueur de la dimension : salles découvertes (présence d'un joueur, grille ouverte, entrée), leurs voisines
     * par une grille sous forme de « ? » (jamais la salle secrète), couloirs, joueurs. Retirée au sommet, sur une île et à la porte.
     */
    private static void minimap(ServerLevel l, List<ServerPlayer> team) {
        boolean off = fort == null || floor < 0 || floor >= floors() || EventIsle.center() != null;
        if (off) {
            for (ServerPlayer p : l.players())
                com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                        com.wavesurvivor.network.ConquestMinimapPacket.hide());
            return;
        }
        FortressGen.Floor fl = fort.gen.floors.get(floor);
        for (ServerPlayer p : team) for (FortressGen.Room r : fl.rooms) if (inRoom(p, r, 0)) SEEN.add(r);
        // Monstres encore debout par salle (salle « nettoyée » sinon)
        Map<FortressGen.Room, Integer> alive = new HashMap<>();
        for (UUID id : UNITS) {
            Entity e = l.getEntity(id);
            if (e == null || !e.isAlive()) continue;
            for (FortressGen.Room r : fl.rooms) if (roomBox(r, 0).contains(e.position())) { alive.merge(r, 1, Integer::sum); break; }
        }
        List<FortressGen.Room> shown = new ArrayList<>();
        for (FortressGen.Room r : fl.rooms) if (SEEN.contains(r)) shown.add(r);
        for (FortressGen.Gate g : fl.gates) {
            if (SEEN.contains(g.a) && !shown.contains(g.b)) shown.add(g.b);
            if (SEEN.contains(g.b) && !shown.contains(g.a)) shown.add(g.a);
        }
        Map<FortressGen.Room, Integer> idx = new HashMap<>();
        List<com.wavesurvivor.network.ConquestMinimapPacket.Room> rooms = new ArrayList<>();
        float c = FortressGen.CELL;
        for (FortressGen.Room r : shown) {
            idx.put(r, rooms.size());
            boolean known = SEEN.contains(r);
            rooms.add(new com.wavesurvivor.network.ConquestMinimapPacket.Room((r.cx - FortressGen.MARGIN) / c - fl.ox, (r.cz - FortressGen.MARGIN) / c - fl.oz,
                    r.sx / c, r.sz / c, known ? r.kind.ordinal() : -1, known && alive.getOrDefault(r, 0) == 0));
        }
        List<com.wavesurvivor.network.ConquestMinimapPacket.Link> links = new ArrayList<>();
        for (FortressGen.Gate g : fl.gates) {
            Integer a = idx.get(g.a), b = idx.get(g.b);
            if (a != null && b != null) links.add(new com.wavesurvivor.network.ConquestMinimapPacket.Link(a, b, OPENED.contains(g) || objDone));
        }
        for (ServerPlayer to : l.players()) {
            List<com.wavesurvivor.network.ConquestMinimapPacket.Dot> dots = new ArrayList<>();
            for (ServerPlayer p : team) {
                if (floorAt(p.blockPosition()) != floor) continue;
                dots.add(new com.wavesurvivor.network.ConquestMinimapPacket.Dot((float) ((p.getX() - fort.origin.getX() - FortressGen.MARGIN) / c - fl.ox),
                        (float) ((p.getZ() - fort.origin.getZ() - FortressGen.MARGIN) / c - fl.oz), p == to));
            }
            com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> to),
                    new com.wavesurvivor.network.ConquestMinimapPacket(true, floor, floors(), fl.w, fl.h, rooms, links, dots));
        }
    }

    // ─── Barre d'état ───

    /** 2.2 — Encart permanent à gauche (à la place de la barre du haut) : où, objectif + jauge, vies, butin. */
    private static void hud(MinecraftServer server, ServerLevel l) {
        boolean elite = fort != null && floor >= 0 && floor < floors() && fort.gen.floors.get(floor).objective == FortressGen.Objective.ELITE;
        int state = objDone || bossDead ? 1 : floor == floors() || elite ? 2 : 0;
        int[] count = counter();
        String title = hudTitle(), obj = hudObjective(l);
        for (ServerPlayer p : l.players()) {
            UUID id = p.getUUID();
            com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                    new com.wavesurvivor.network.ConquestHudPacket(true, title, obj, state, count[0], count[1],
                            ConquestLives.lives(id), ConquestLives.maxLives(id), ConquestLives.down(id), ConquestStandards.relief(p),
                            ConquestLoot.worth(p)));
        }
        for (ServerBossEvent b : BARS.values()) b.removeAllPlayers();   // ancienne barre du haut (parties en cours)
        BARS.clear();
    }

    private static String hudTitle() {
        String where = EventIsle.center() != null ? WSLang.t("conquest.hud2.isle")
                : floor < 0 ? WSLang.t("conquest.hud.gate") : floor >= floors() ? WSLang.t("conquest.hud.summit") : WSLang.t("conquest.hud.floor", floor + 1, floors());
        return WSLang.t("conquest.hud3.title", fort != null ? fort.n : 1, where);
    }

    /** Joueur sorti de la dimension : sa barre disparaît. */
    public static void dropBar(ServerPlayer p) {
        ServerBossEvent b = BARS.remove(p.getUUID());
        if (b != null) b.removeAllPlayers();
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                com.wavesurvivor.network.ConquestHudPacket.hide());
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                com.wavesurvivor.network.ConquestMinimapPacket.hide());
        if (promotedBar != null) promotedBar.removePlayer(p);
    }

    /** Compteur de l'objectif {fait, total} pour la jauge de l'encart (total 0 = pas de compteur). */
    private static int[] counter() {
        if (fort == null || floor < 0 || EventIsle.center() != null) return new int[]{0, 0};
        if (floor >= floors()) return new int[]{bossDead ? 1 : 0, 1};
        FortressGen.Objective o = fort.gen.floors.get(floor).objective;
        if ((o == FortressGen.Objective.CLEAR || o == FortressGen.Objective.TIMED) && unitsAtStart > 0)
            return new int[]{objDone ? unitsAtStart : Math.max(0, unitsAtStart - UNITS.size()), unitsAtStart};
        if (o == FortressGen.Objective.ALTAR) {
            int waves = Math.max(1, ConquestRules.cfg().altarWaves);
            return new int[]{objDone ? waves : altarStarted ? Math.max(0, altarWave - 1) : 0, waves};
        }
        return new int[]{objDone ? 1 : 0, 1};
    }

    private static String hudObjective(ServerLevel l) {
        if (EventIsle.center() != null) return WSLang.t("conquest.hud2.isle_obj");
        String obj;
        if (floor < 0) obj = WSLang.t("conquest.hud.enter");
        else if (floor >= floors()) obj = bossDead ? WSLang.t("conquest.hud.monolith") : WSLang.t("conquest.hud.boss");
        else if (objDone) obj = WSLang.t("conquest.hud.stairs_open");
        else {
            FortressGen.Objective o = fort.gen.floors.get(floor).objective;
            obj = switch (o) {
                case CLEAR -> WSLang.t("conquest.hud.clear", UNITS.size());
                case TIMED -> {
                    long s = Math.max(0, (timerEnd - l.getServer().getTickCount()) / 20);
                    yield timerLost ? WSLang.t("conquest.hud.clear", UNITS.size()) : WSLang.t("conquest.hud.timed", UNITS.size(), s / 60, String.format("%02d", s % 60));
                }
                case ELITE -> WSLang.t("conquest.hud.elite");
                case ALTAR -> altarStarted ? WSLang.t("conquest.hud.altar_wave", Math.max(1, altarWave), Math.max(1, ConquestRules.cfg().altarWaves), ALTAR.size())
                        : WSLang.t("conquest.hud.altar");
                case PRISONER -> WSLang.t("conquest.hud.prisoner");
                case TRAP -> WSLang.t("conquest.hud.trap");
            };
        }
        return obj;
    }

    // ─── Événements ───

    /** Prisonnier libéré : plus aucun garde dans sa salle → la cage s'ouvre, récompense (bénédiction ou objet). */
    @SubscribeEvent
    public static void onInteractEntity(PlayerInteractEvent.EntityInteract e) {
        if (e.getEntity() instanceof ServerPlayer gp && ConquestGarden.interact(gp, e.getTarget())) {   // esprit égaré du jardin
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }
        if (e.getEntity() instanceof ServerPlayer np && e.getTarget().getPersistentData().getBoolean(ConquestNook.TAG)) {   // 2.2 : offrandes au Colporteur
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            if (e.getHand() == InteractionHand.MAIN_HAND) ConquestNook.open(np);
            return;
        }
        if (!(e.getEntity() instanceof ServerPlayer p) || captive == null || !e.getTarget().getUUID().equals(captive)) return;
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        tryFree(p, e.getTarget());
    }

    // ─── Grilles entre les salles ───

    /**
     * Clic droit sur une grille de couloir de l'étage en cours : elle s'ouvre si la salle du côté du joueur est nettoyée
     * (aucun monstre de l'étage vivant dedans). Étage « Contre la montre » ou objectif rempli : toujours ouvrable.
     * Sinon, message avec le nombre de monstres restants, qui brillent 5 s.
     */
    private static boolean gateClick(ServerPlayer p, BlockPos pos) {
        if (floor < 0 || floor >= floors()) return false;
        FortressGen.Floor fl = fort.gen.floors.get(floor);
        BlockPos lp = pos.subtract(fort.origin);
        FortressGen.Gate gate = null;
        for (FortressGen.Gate g : fl.gates) if (g.contains(lp.getX(), lp.getY(), lp.getZ())) { gate = g; break; }
        if (gate == null) return false;
        ServerLevel l = p.serverLevel();
        if (!objDone && fl.objective != FortressGen.Objective.TIMED) {
            // côté du joueur : la salle du même côté de la grille que lui (et non « le centre le plus proche », faux entre une grande et une petite salle)
            FortressGen.Room side = gate.sideOf(p.getX() - fort.origin.getX(), p.getZ() - fort.origin.getZ());
            AABB box = roomBox(side, 0);
            int left = 0;
            for (UUID id : UNITS) {
                Entity m = l.getEntity(id);
                if (m != null && m.isAlive() && box.contains(m.position())) {
                    left++;
                    if (m instanceof LivingEntity le) le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
                }
            }
            if (left > 0) {
                p.displayClientMessage(WSLang.c("conquest.gate_locked", left), true);
                l.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 0.6f);
                return true;
            }
        }
        openGate(l, gate);
        SEEN.add(gate.a);   // on découvre la salle derrière la grille
        SEEN.add(gate.b);
        return true;
    }

    private static void openGate(ServerLevel l, FortressGen.Gate g) {
        OPENED.add(g);
        List<BlockPos> removed = new ArrayList<>();
        for (int[] b : g.bars) {
            BlockPos q = fort.world(b[0], b[1], b[2]);
            if (l.getBlockState(q).is(Blocks.IRON_BARS)) { l.setBlock(q, Blocks.AIR.defaultBlockState(), 3); removed.add(q); }
        }
        if (removed.isEmpty()) return;
        ConquestFx.gate(l, removed);   // barreaux tordus qui tombent à plat, éclats de pierre, secousse
        int[] m = g.bars.get(g.bars.size() / 2);
        BlockPos c = fort.world(m[0], m[1], m[2]);
        // La grille saute : petite explosion (son et effets, sans dégâts), éclats de fer
        l.playSound(null, c, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 0.9f, 1.25f);
        l.playSound(null, c, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.5f, 0.6f);
        l.sendParticles(ParticleTypes.EXPLOSION, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 2, 0.4, 0.6, 0.4, 0);
        l.sendParticles(ParticleTypes.LARGE_SMOKE, c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 20, 0.6, 1, 0.6, 0.03);
        l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_BARS.defaultBlockState()),
                c.getX() + 0.5, c.getY() + 0.5, c.getZ() + 0.5, 40, 0.6, 1, 0.6, 0.15);
    }

    /** Barreaux de la cage du prisonnier : clic droit = parler au captif (les barreaux bloquent souvent le clic sur lui). */
    private static boolean cageClick(ServerPlayer p, BlockPos pos) {
        if (captive == null || captiveFreed || floor < 0 || floor >= floors()) return false;
        FortressGen.Room r = fort.gen.floors.get(floor).room(FortressGen.Kind.PRISONER);
        if (r == null) return false;
        BlockPos c = fort.world(r.cx, r.y0, r.cz);
        if (Math.abs(pos.getX() - c.getX()) > 2 || Math.abs(pos.getZ() - c.getZ()) > 2 || pos.getY() <= c.getY() || pos.getY() > c.getY() + 3) return false;
        Entity v = p.serverLevel().getEntity(captive);
        if (v != null) tryFree(p, v);
        return true;
    }

    /** Libération : plus aucun garde dans la salle (sinon ils brillent quelques secondes pour qu'on les trouve). */
    private static void tryFree(ServerPlayer p, Entity target) {
        if (captiveFreed || fort == null || floor < 0 || floor >= floors()) return;
        ServerLevel l = p.serverLevel();
        FortressGen.Room r = fort.gen.floors.get(floor).room(FortressGen.Kind.PRISONER);
        if (r == null) return;
        AABB box = roomBox(r, 2);
        int guards = 0;
        for (UUID id : UNITS) {
            Entity m = l.getEntity(id);
            if (m != null && m.isAlive() && box.contains(m.position())) {
                guards++;
                if (m instanceof LivingEntity le) le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
            }
        }
        if (guards > 0) {
            p.displayClientMessage(WSLang.c("conquest.captive_guarded_n", guards), true);
            return;
        }
        captiveFreed = true;
        // Cage ouverte : chaque côté tombe comme une grille (barreaux fantômes)
        List<List<BlockPos>> sides = new ArrayList<>();
        for (int s = 0; s < 4; s++) sides.add(new ArrayList<>());
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int y = 1; y <= 3; y++) {
                    BlockPos q = fort.world(r.cx + dx, r.y0 + y, r.cz + dz);
                    if (!l.getBlockState(q).is(Blocks.IRON_BARS)) continue;
                    l.setBlock(q, Blocks.AIR.defaultBlockState(), 3);
                    sides.get(dz == -2 ? 0 : dz == 2 ? 1 : dx == -2 ? 2 : 3).add(q);
                }
        for (List<BlockPos> s : sides) if (!s.isEmpty()) ConquestFx.gate(l, s);
        Entity v = target;
        ConquestFx.chainsBreak(l, v.position());
        // Il court vers une porte de la salle, puis disparaît dans un nuage
        if (v instanceof Villager vil && !r.doors.isEmpty()) {
            int[] d = r.doors.get(RNG.nextInt(r.doors.size()));
            int tx = d[0] < 0 ? r.a0() - 2 : d[0] > 0 ? r.a1() + 2 : r.cx, tz = d[1] < 0 ? r.b0() - 2 : d[1] > 0 ? r.b1() + 2 : r.cz;
            BlockPos exit = fort.world(tx, r.y0 + 1, tz);
            ConquestFx.later(25, () -> vil.setNoAi(false));
            for (int k = 0; k < 6; k++)
                ConquestFx.later(26 + k * 10, () -> vil.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET,
                        new net.minecraft.world.entity.ai.memory.WalkTarget(exit, 0.75f, 1)));
        }
        l.playSound(null, v.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.2f, 1f);
        l.sendParticles(ParticleTypes.HAPPY_VILLAGER, v.getX(), v.getY() + 1, v.getZ(), 30, 0.5, 0.8, 0.5, 0);
        if (RNG.nextInt(100) < ConquestRules.blessInt("captiveChance", 50)) {
            p.sendSystemMessage(WSLang.c("conquest.captive_blessing"));
            com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, ConquestRules.virtualWave(fort.n, floor) + 3);
        } else {
            p.sendSystemMessage(WSLang.c("conquest.captive_item"));
            drop(l, v.position(), RNG.nextInt(100) < 25 ? ConquestLoot.stack("wavesurvivor:conquest_ankh", 1)
                    : ConquestLoot.roll(Math.min(3, ConquestLoot.tier(fort.n) + 1), RNG));
        }
        ConquestPrisoner.onFreed(l, p);   // 2.2 : en plus, il devient quelqu'un au round suivant
        UUID vid = v.getUUID();
        com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(l.getServer(), 90, () -> {
            Entity x = l.getEntity(vid);
            if (x != null) {
                l.sendParticles(ParticleTypes.POOF, x.getX(), x.getY() + 1, x.getZ(), 20, 0.3, 0.6, 0.3, 0.02);
                l.sendParticles(ParticleTypes.CLOUD, x.getX(), x.getY() + 0.6, x.getZ(), 30, 0.5, 0.6, 0.5, 0.03);
                l.playSound(null, x.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.NEUTRAL, 1f, 1.2f);
                x.discard();
            }
        }, "conquest captive");
    }

    /** Monolithe (clic : carte de la Conquête) et coffre du gardien (clé). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !ConquestManager.inDim(p) || fort == null) return;
        BlockPos pos = e.getPos();
        if (e.getHand() == InteractionHand.MAIN_HAND && ConquestGarden.useBlock(p, pos)) {   // fontaine aux vœux du jardin
            e.setCanceled(true);
            return;
        }
        Integer post = EventIsle.choiceAt(pos);   // poteau de choix d'une île d'événement
        if (post != null && e.getHand() == InteractionHand.MAIN_HAND) {
            e.setCanceled(true);
            if (!ConquestMap.postVote(p, post)) p.displayClientMessage(WSLang.c("conquest.isle.no_vote"), true);
            return;
        }
        if (e.getLevel().getBlockState(pos).is(Blocks.IRON_BARS) && (cageClick(p, pos) || gateClick(p, pos))) {
            e.setCanceled(true);
            return;
        }
        if (pos.equals(EventIsle.oathStone())) {   // 2.2 : Pierre des serments de l'île Camp
            e.setCanceled(true);
            if (e.getHand() != InteractionHand.MAIN_HAND || !ConquestManager.member(p.getUUID())) return;
            if (ConquestPacts.pending()) ConquestMap.monolith(p);
            else p.displayClientMessage(WSLang.c("conquest.pact.stone_done"), true);
            return;
        }
        if (e.getHand() == InteractionHand.MAIN_HAND && ConquestVault.click(p, fort, pos)) {   // 2.2 : porte de la salle forte (crochetage)
            e.setCanceled(true);
            return;
        }
        if (e.getHand() == InteractionHand.MAIN_HAND && ConquestNook.click(p, fort, pos)) {   // 2.2 : mur discret du recoin
            e.setCanceled(true);
            return;
        }
        if (pos.equals(monolith)) {
            e.setCanceled(true);
            if (e.getHand() != InteractionHand.MAIN_HAND || !ConquestManager.member(p.getUUID())) return;
            if (ConquestManager.moving()) p.displayClientMessage(WSLang.c("conquest.cmd_next_busy"), true);
            else ConquestMap.monolith(p);
            return;
        }
        if (pos.equals(guardianChest) && !guardianOpen) {
            ItemStack held = p.getItemInHand(e.getHand());
            if (held.getItem() instanceof ConquestItem ci && ci.kind == ConquestItem.Kind.KEY) {
                guardianOpen = true;
                if (!p.isCreative()) held.shrink(1);
                p.serverLevel().playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1f, 1.4f);
                p.sendSystemMessage(WSLang.c("conquest.guardian_open"));
            } else {
                e.setCanceled(true);
                if (e.getHand() == InteractionHand.MAIN_HAND) {
                    p.displayClientMessage(WSLang.c("conquest.guardian_locked"), true);
                    p.serverLevel().playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1f, 1f);
                }
            }
        }
    }

    /** Charge de brèche sur un mur fissuré : le mur saute, la salle secrète s'ouvre. */
    public static boolean breach(ServerPlayer p, BlockPos pos) {
        ServerLevel l = p.serverLevel();
        if (fort == null || !ConquestManager.inDim(p)) {
            p.displayClientMessage(WSLang.c("conquest.only_here"), true);
            return false;
        }
        BlockState cracked = fort.gen.theme.block("cracked");
        for (int[] c : fort.gen.crackedWalls) {
            BlockPos w = fort.world(c[0], c[1], c[2]);
            if (Math.abs(w.getX() - pos.getX()) > 2 || Math.abs(w.getZ() - pos.getZ()) > 2 || pos.getY() < w.getY() - 1 || pos.getY() > w.getY() + 4) continue;
            List<BlockPos> wall = new ArrayList<>();
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    for (int dy = 0; dy <= 3; dy++) {
                        BlockPos q = w.offset(dx, dy, dz);
                        if (l.getBlockState(q) == cracked) wall.add(q.immutable());
                    }
            if (wall.isEmpty()) continue;
            if (!BREACHING.add(w.immutable())) {
                p.displayClientMessage(WSLang.c("conquest.breach_busy"), true);
                return false;
            }
            // Face du mur tournée vers le poseur : la charge s'y colle
            boolean planeX = true;   // tous les blocs sur le même x → mur dans le plan Y-Z, il fait face à l'est ou à l'ouest
            for (BlockPos q : wall) if (q.getX() != wall.get(0).getX()) { planeX = false; break; }
            double cx = 0, cy = 0, cz = 0;
            for (BlockPos q : wall) { cx += q.getX() + 0.5; cy += q.getY(); cz += q.getZ() + 0.5; }
            cx /= wall.size(); cy /= wall.size(); cz /= wall.size();
            int nx = planeX ? (p.getX() > cx ? 1 : -1) : 0, nz = planeX ? 0 : (p.getZ() > cz ? 1 : -1);
            Vec3 face = new Vec3(cx + nx * 0.51, Math.max(w.getY() + 1.1, Math.min(cy + 0.3, w.getY() + 2.0)), cz + nz * 0.51);
            int fuse = 40;
            ConquestFx.breachCharge(l, face, nx, nz, fuse);
            ConquestFortress f0 = fort;
            BlockPos key = w.immutable();
            ConquestFx.later(fuse, () -> {
                BREACHING.remove(key);
                if (fort != f0) return;
                List<BlockPos> gone = new ArrayList<>();
                for (BlockPos q : wall) if (l.getBlockState(q) == cracked) { l.setBlock(q, Blocks.AIR.defaultBlockState(), 3); gone.add(q); }
                l.playSound(null, key, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.4f, 0.9f);
                l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, face.x, face.y, face.z, 1, 0, 0, 0, 0);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, face.x, face.y, face.z, 30, 0.8, 1, 0.8, 0.05);
                l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, cracked), face.x, face.y, face.z, 60, 0.8, 1, 0.8, 0.2);
                ConquestFx.wallDebris(l, gone, cracked, nx, nz);
                p.sendSystemMessage(WSLang.c("conquest.breach_done"));
            });
            p.displayClientMessage(WSLang.c("conquest.breach_lit"), true);
            return true;
        }
        p.displayClientMessage(WSLang.c("conquest.breach_none"), true);
        return false;
    }

    /** Monstre de la Conquête tué : Sceaux de conquête (monnaie de la partie). */
    @SubscribeEvent
    public static void onUnitDeath(LivingDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (le.level().isClientSide || fort == null || !ALL.contains(le.getUUID())) return;
        if (RNG.nextInt(100) >= ConquestRules.cfg().sealChance && !le.getPersistentData().getBoolean("ws_elite")) return;
        int n = 1 + RNG.nextInt(2) + fort.n / 5 + (le.getPersistentData().getBoolean("ws_elite") ? 3 : 0);
        drop((ServerLevel) le.level(), le.position(), ConquestLoot.stack("wavesurvivor:conquest_seal", n));
    }

    // ─── Protection de la forteresse ───

    /** Bloc que les joueurs ont le droit de casser (stèle, bannière). */
    public static void allowBreak(BlockPos p) { PLACED.add(p.immutable()); }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel l && l.dimension() == ConquestManager.DIM) PLACED.add(e.getPos().immutable());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.dimension() != ConquestManager.DIM) return;
        Player p = e.getPlayer();
        if (PLACED.remove(e.getPos())) {
            ConquestLives.rallyBroken(e.getPos());
            return;
        }
        if (p != null && p.isCreative()) return;
        e.setCanceled(true);
        if (l.getBlockState(e.getPos()).is(Blocks.DECORATED_POT)) { breakJar(l, e.getPos()); return; }   // 2.2 : les jarres se cassent
        if (p != null) p.displayClientMessage(WSLang.c("conquest.unbreakable"), true);
    }

    /** 2.2 — Jarre cassée : elle vole en éclats (sans lâcher la jarre ni ses tessons) et a une chance de contenir des Sceaux. */
    private static void breakJar(ServerLevel l, BlockPos pos) {
        l.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        l.playSound(null, pos, SoundEvents.DECORATED_POT_SHATTER, SoundSource.BLOCKS, 1f, 0.9f + RNG.nextFloat() * 0.2f);
        l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, Blocks.DECORATED_POT.defaultBlockState()),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 25, 0.25, 0.3, 0.25, 0.1);
        if (RNG.nextInt(100) >= ConquestRules.cfg().jarSealChance) return;
        int n = 1 + RNG.nextInt(2) + (fort != null ? fort.n / 6 : 0);
        drop(l, Vec3.atCenterOf(pos), ConquestLoot.stack("wavesurvivor:conquest_seal", n));
        l.sendParticles(ParticleTypes.WAX_ON, pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.05);
    }

    @SubscribeEvent
    public static void onExplode(ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel l && l.dimension() == ConquestManager.DIM) e.getAffectedBlocks().removeIf(b -> !PLACED.contains(b));
    }

    @SubscribeEvent
    public static void onGrief(EntityMobGriefingEvent e) {
        if (e.getEntity() != null && !e.getEntity().level().isClientSide && e.getEntity().level().dimension() == ConquestManager.DIM) e.setResult(Event.Result.DENY);
    }
}
