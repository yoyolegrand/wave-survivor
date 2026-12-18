package com.wavesurvivor.horde.hearth;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.build.BuildingCatalog;
import com.wavesurvivor.horde.build.BuildingOwner;
import com.wavesurvivor.horde.invasion.InvasionManager;
import com.wavesurvivor.horde.hearth.HearthData.Hearth;
import com.wavesurvivor.horde.kingdom.DefenseBlock;
import com.wavesurvivor.horde.kingdom.KingdomCosts;
import com.wavesurvivor.horde.kingdom.KingdomDefenses;
import com.wavesurvivor.horde.kingdom.KingdomTreasury.Res;
import com.wavesurvivor.horde.threat.ThreatData;
import com.wavesurvivor.horde.threat.ThreatService;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 2.3 — FOYERS (Lot 5a : le foyer qui vit, sans assaut).
 *  - FOYER ÉTABLI : le Cœur du foyer posé crée une zone (rayon selon le niveau), une réserve (ressources du Kingdom), des
 *    emplacements de défense, une menace suivie ; le casser rend tout (réserve en objets, défenses remboursées).
 *  - FOYER LÉGER : le lit (point de réapparition) d'un joueur, menace ×0,5 ; remplacé par un foyer établi proche.
 *  - VILLAGE PROTÉGÉ : Cœur près d'une cloche ; une part des émeraudes dépensées chez ses villageois va dans la réserve.
 * Les défenses du foyer sont celles du Kingdom (moteur commun, voir {@link KingdomDefenses#tickHearth}).
 */
public final class HearthService {

    private HearthService() {}

    /** Défenses remises en mémoire depuis la sauvegarde (sinon on garde la liste sauvegardée telle quelle). */
    private static boolean adopted = false;
    /** Écran du Cœur ouvert : joueur → foyer (rafraîchi après chaque action). */
    private static final Map<UUID, UUID> OPEN = new HashMap<>();
    private static final DustParticleOptions ZONE = new DustParticleOptions(new Vector3f(1f, 0.75f, 0.3f), 1.4f);

    public static HearthConfig cfg() { return HearthConfig.get(); }

    public static HearthData data(MinecraftServer srv) { return HearthData.get(srv); }

    // ─── Recherche ───

    public static Hearth byId(MinecraftServer srv, UUID id) { return id == null ? null : data(srv).hearths.get(id); }

    public static Hearth byOwner(MinecraftServer srv, BuildingOwner o) { return o == null ? null : byId(srv, o.hearthId()); }

    public static String dimOf(Level l) { return l.dimension().location().toString(); }

    public static int radius(Hearth h) { return cfg().level(h.level).radius; }

    public static boolean inZone(Hearth h, String dim, BlockPos p) {
        if (!h.dim.equals(dim)) return false;
        double dx = p.getX() + 0.5 - (h.core.getX() + 0.5), dz = p.getZ() + 0.5 - (h.core.getZ() + 0.5);
        int r = radius(h);
        return dx * dx + dz * dz <= (double) r * r;
    }

    /** Foyer dont la zone contient cette position (null sinon). */
    public static Hearth at(Level l, BlockPos p) {
        if (l.getServer() == null) return null;
        String dim = dimOf(l);
        for (Hearth h : data(l.getServer()).hearths.values()) if (inZone(h, dim, p)) return h;
        return null;
    }

    public static Hearth coreAt(Level l, BlockPos p) {
        if (l.getServer() == null) return null;
        String dim = dimOf(l);
        for (Hearth h : data(l.getServer()).hearths.values()) if (h.dim.equals(dim) && h.core.equals(p)) return h;
        return null;
    }

    public static ServerLevel level(MinecraftServer srv, Hearth h) {
        try {
            return srv.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(h.dim)));
        } catch (Exception e) {
            return null;
        }
    }

    /** PV d'une défense de foyer (mêmes bases que le Kingdom, +100 par niveau). */
    public static float defenseMaxHp(DefenseBlock.Kind k, int lvl) {
        float[] base = {350f, 350f, 300f, 450f, 350f, 250f, 300f, 350f, 350f, 250f, 320f, 300f, 200f, 200f, 300f, 300f, 300f, 400f, 300f, 250f, 250f};
        return base[k.ordinal()] + 100f * (Math.max(1, lvl) - 1);
    }

    public static float coreMaxHp(Hearth h) {
        return cfg().coreBaseHp + cfg().coreHpPerLevel * h.level + (has(h, DefenseBlock.Kind.QUARRY, "masonry") ? 100 : 0);   // Carrière › Maçonnerie
    }

    /** Le foyer a un bâtiment de ce type avec cette spécialisation. */
    public static boolean has(Hearth h, DefenseBlock.Kind k, String variant) {
        return KingdomDefenses.hasVariant(h.buildingOwner(), k, variant);
    }

    /** Part de la réserve perdue au pillage (Entrepôt › Coffre-fort : 10 % au plus). */
    public static double pillagePct(Hearth h) {
        return has(h, DefenseBlock.Kind.WAREHOUSE, "vault") ? Math.min(cfg().pillagePct, 10) : cfg().pillagePct;
    }

    /** Perte au retrait (Entrepôt › Logistique : aucune). */
    public static double withdrawLoss(Hearth h) {
        return has(h, DefenseBlock.Kind.WAREHOUSE, "logistics") ? 0 : Math.max(0, Math.min(100, cfg().withdrawLossPct));
    }

    /** Prix d'une réparation de 25 % pour ce foyer (Scierie › Charpenterie : −25 %). */
    public static int repairChunkCost(Hearth h) {
        int c = repairChunkCost();
        return has(h, DefenseBlock.Kind.SAWMILL, "carpentry") ? (int) Math.ceil(c * 0.75) : c;
    }

    /** PV actuels d'une défense du foyer (pleins si jamais touchée). */
    public static float defenseHp(Hearth h, BlockPos pos, DefenseBlock.Kind k, int lvl) {
        Float v = h.defHp.get(pos.asLong());
        float max = defenseMaxHp(k, lvl);
        return v == null ? max : Math.min(max, v);
    }

    /** Défense de foyer hors service (0 PV) : elle ne tire plus jusqu'à réparation. */
    public static boolean broken(Level l, BuildingOwner o, BlockPos pos) {
        if (l.getServer() == null) return false;
        Hearth h = byOwner(l.getServer(), o);
        if (h == null) return false;
        Float v = h.defHp.get(pos.asLong());
        return v != null && v <= 0;
    }

    /** Prix d'une réparation de 25 % (catalogue « repair », prix du foyer), en Monnaie. */
    public static int repairChunkCost() {
        int c = 0;
        for (KingdomCosts.Cost x : KingdomCosts.cost("repair", BuildingCatalog.hearthMultiplier())) if (x.res() == Res.MONEY) c += x.count();
        return Math.max(0, c);
    }

    /** Fiche › Réparer : +25 % des PV d'une défense, payé avec la réserve. */
    public static void repairOne(ServerPlayer p, Hearth h, BlockPos pos, DefenseBlock.Kind k, int lvl) {
        float max = defenseMaxHp(k, lvl), hp = defenseHp(h, pos, k, lvl);
        if (hp >= max - 0.5f) { p.displayClientMessage(Component.literal(WSLang.t("kingdom.defense_full").replaceAll("§.", "")), true); return; }
        int cost = repairChunkCost(h);
        if (!pay(p, h, cost > 0 ? List.of(new KingdomCosts.Cost(Res.MONEY, cost)) : List.of())) return;
        h.defHp.put(pos.asLong(), Math.min(max, hp + max * 0.25f));
        if (p.level() instanceof ServerLevel sl) sl.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 15, 0.5, 0.6, 0.5, 0);
        changed(p.getServer(), h);
    }

    /** « Tout réparer » : défenses et Cœur à pleins PV (par tranches de 25 %), fin du pillage. Devis refusé si la réserve ne suffit pas. */
    private static void repairAll(ServerPlayer p, Hearth h) {
        if (InvasionManager.activeHearth() != null && InvasionManager.activeHearth().equals(h.id)) {
            p.displayClientMessage(Component.literal(WSLang.t("hearth.repair_during_assault")), true);
            return;
        }
        int chunks = 0;
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            float max = defenseMaxHp(d.kind(), d.level()), hp = defenseHp(h, d.pos(), d.kind(), d.level());
            if (hp < max - 0.5f) chunks += (int) Math.ceil((max - hp) / (max * 0.25f));
        }
        float cm = coreMaxHp(h);
        if (h.coreHp >= 0 && h.coreHp < cm - 0.5f) chunks += (int) Math.ceil((cm - h.coreHp) / (cm * 0.25f));
        int cost = chunks * repairChunkCost(h);
        if (chunks > 0 && !pay(p, h, cost > 0 ? List.of(new KingdomCosts.Cost(Res.MONEY, cost)) : List.of())) return;
        h.defHp.clear();
        h.coreHp = cm;
        h.pillaged = false;
        p.displayClientMessage(Component.literal(chunks > 0 ? WSLang.t("hearth.repaired_cost", cost) : WSLang.t("hearth.repaired")), true);
    }

    // ─── 5b : assauts (délégués, appelés par InvasionManager) ───

    public static float assaultHits(ServerLevel l, UUID hearthId, List<net.minecraft.world.entity.Mob> mobs, float coreHp) {
        float hp = HearthAssault.hits(l, hearthId, mobs, coreHp);
        Hearth h = byId(l.getServer(), hearthId);
        if (h != null && l.getServer().getTickCount() % 100 == 0) refresh(l.getServer(), h);
        return hp;
    }

    public static void onAssaultEnd(ServerLevel l, UUID hearthId, String siteId, boolean won, int waves, String horde, float coreHp, double diff) {
        HearthAssault.end(l, hearthId, siteId, won, waves, horde, coreHp, diff);
    }

    public static void onLightEnd(MinecraftServer srv, UUID player, String siteId, boolean won, int killed) {
        HearthAssault.endLight(srv, player, siteId, won, killed);
    }

    public static void onSuspend(MinecraftServer srv, String siteId) { HearthAssault.suspend(srv, siteId); }

    /** Lettre de défi sur le Cœur : fiche « Le mode » de l'invasion tirée pour ce foyer, avec Confirmer. */
    public static void offerLetter(ServerPlayer p, BlockPos core) {
        Hearth h = coreAt(p.level(), core);
        InvasionGlobalRef g = InvasionGlobalRef.get();
        if (h == null) return;
        if (!h.isMember(p.getUUID())) { p.displayClientMessage(Component.literal(WSLang.t("hearth.not_member")), true); return; }
        if (!g.letterOn()) { p.displayClientMessage(Component.literal(WSLang.t("threat.letter.off")), true); return; }
        ThreatData.Site s = ThreatService.site(p.getServer(), h.siteId());
        if (s == null) return;
        long day = ThreatService.day(p.getServer());
        if (s.pending) { p.displayClientMessage(Component.literal(WSLang.t("threat.letter.pending", h.name)), true); return; }
        if (day - s.lastLetterDay < g.cooldown()) { p.displayClientMessage(Component.literal(WSLang.t("threat.letter.cooldown", h.name)), true); return; }
        var horde = com.wavesurvivor.horde.invasion.InvasionBiomes.pick(p.serverLevel(), h.core);
        if (horde == null) { p.displayClientMessage(Component.literal(WSLang.t("invasion.err.no_horde")), true); return; }
        closed(p);
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.ChallengePackets.Offer(s.id, horde.hordeName, com.wavesurvivor.horde.stats.ModeRecords.encode(p, horde.hordeName)));
    }

    /** Petits accès aux réglages des invasions (Lettre). */
    private record InvasionGlobalRef(boolean letterOn, int cooldown) {
        static InvasionGlobalRef get() {
            var g = com.wavesurvivor.horde.invasion.InvasionGlobal.get();
            return new InvasionGlobalRef(g.enabled && g.challengeLetter.enabled, Math.max(0, g.challengeLetter.villageCooldownDays));
        }
    }

    /** 6c — Plafond de la réserve : base + niveau du foyer + niveaux d'Entrepôt. */
    public static int reserveCap(Hearth h) {
        HearthConfig c = cfg();
        double wh = 0;
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner()))
            if (d.kind() == DefenseBlock.Kind.WAREHOUSE) wh += d.level() * ("silo".equals(d.variant()) ? 1.5 : 1.0);   // Silo : +50 %
        return Math.max(0, c.reserveBase + c.reservePerLevel * h.level + (int) Math.round(c.warehousePerLevel * wh));
    }

    private static void applyCaps(Hearth h) {
        int cap = reserveCap(h);
        for (Res r : Res.values()) h.reserve.setCap(r, cap);
    }

    // ─── Cœur du foyer ───

    /** Cœur posé : crée le foyer (ou refuse et rend l'objet). */
    public static void placeCore(ServerLevel l, BlockPos pos, LivingEntity placer, ItemStack stack) {
        HearthConfig c = cfg();
        if (!(placer instanceof ServerPlayer sp)) { l.removeBlock(pos, false); return; }
        String err = null;
        HearthData d = data(l.getServer());
        String dim = dimOf(l);
        int r1 = c.level(1).radius;
        if (!c.enabled) err = "hearth.err.disabled";
        else {
            int mine = 0;
            for (Hearth h : d.hearths.values()) {
                if (h.owner.equals(sp.getUUID())) mine++;
                if (h.dim.equals(dim) && Math.sqrt(h.core.distSqr(pos)) < radius(h) + r1) err = "hearth.err.overlap";
            }
            if (err == null && mine >= Math.max(1, c.maxPerTeam)) err = "hearth.err.max";
        }
        if (err != null) {
            l.removeBlock(pos, false);
            sp.displayClientMessage(Component.literal(WSLang.t(err, c.maxPerTeam)), true);
            if (!sp.isCreative()) {
                ItemStack back = stack.copy();
                back.setCount(1);
                if (!sp.getInventory().add(back)) sp.drop(back, false);
            }
            return;
        }
        Hearth h = new Hearth();
        h.id = UUID.randomUUID();
        h.owner = sp.getUUID();
        h.ownerName = sp.getGameProfile().getName();
        h.name = WSLang.t("hearth.default_name", h.ownerName);
        h.dim = dim;
        h.core = pos.immutable();
        h.coreHp = coreMaxHp(h);
        applyCaps(h);
        // Village protégé : une cloche à portée
        BlockPos bell = l.getPoiManager().findClosest(t -> t.is(PoiTypes.MEETING), pos, Math.max(1, c.protectedVillageRadius), PoiManager.Occupancy.ANY).orElse(null);
        if (bell != null) h.villageBell = bell.immutable();
        d.hearths.put(h.id, h);
        d.setDirty();
        ThreatService.upsert(l.getServer(), h.siteId(), "hearth", dim, pos, h.name);
        removeLight(l.getServer(), sp.getUUID());   // le foyer établi remplace le foyer léger (s'il est proche ; sinon il revient)
        l.sendParticles(net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 40, 0.5, 0.6, 0.5, 0.3);
        l.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 1.5f, 1.0f);
        sp.sendSystemMessage(Component.literal(WSLang.t(bell != null ? "hearth.created_village" : "hearth.created", h.name, radius(h))));
        com.wavesurvivor.horde.stats.PlayerStats.add(sp, "hearths_founded", 1);
        WaveSurvivorMod.LOGGER.info("[Foyers] Foyer « {} » créé par {} en {} ({}).", h.name, h.ownerName, pos.toShortString(), dim);
    }

    /** Cœur retiré (cassé par un membre, ou autre) : défenses démontées et remboursées, réserve rendue en objets, foyer effacé. */
    public static void removeCore(ServerLevel l, BlockPos pos) {
        Hearth h = coreAt(l, pos);
        if (h == null) return;
        HearthData d = data(l.getServer());
        double share = cfg().dismantleRefundPct / 100.0;
        for (Res r : Res.values()) h.reserve.setCap(r, 0);   // tout est rendu, même au-delà du plafond
        for (KingdomDefenses.HearthDef def : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            KingdomDefenses.hearthRefund(def.kind(), def.level(), def.variant(), share).forEach((res, n) -> { if (n > 0) h.reserve.add(res, n); });
        }
        // Remboursement sans plafond : on vide la réserve en objets
        KingdomDefenses.dismantleHearth(l, h.buildingOwner());
        for (Res r : Res.values()) {
            int n = h.reserve.get(r);
            Item it = withdrawItem(r);
            while (n > 0 && it != null) {
                int k = Math.min(it.getMaxStackSize(), n);
                net.minecraft.world.Containers.dropItemStack(l, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, new ItemStack(it, k));
                n -= k;
            }
        }
        d.hearths.remove(h.id);
        d.setDirty();
        ThreatService.remove(l.getServer(), h.siteId());
        for (ServerPlayer p : l.getServer().getPlayerList().getPlayers())
            if (h.isMember(p.getUUID())) p.sendSystemMessage(Component.literal(WSLang.t("hearth.removed", h.name)));
        WaveSurvivorMod.LOGGER.info("[Foyers] Foyer « {} » retiré ({}).", h.name, pos.toShortString());
    }

    // ─── Défenses ───

    private static ItemStack itemFor(DefenseBlock.Kind k) {
        return switch (k) {
            case ARCHER -> new ItemStack(ModItems.KINGDOM_ARCHER_TOWER_ITEM.get());
            case MAGE -> new ItemStack(ModItems.KINGDOM_MAGE_TOWER_ITEM.get());
            case SHRINE -> new ItemStack(ModItems.KINGDOM_REPAIR_SHRINE_ITEM.get());
            case BARRACKS -> new ItemStack(ModItems.KINGDOM_BARRACKS_ITEM.get());
            case COLLECTOR -> new ItemStack(ModItems.KINGDOM_COLLECTOR_ITEM.get());
            case WORKSHOP -> new ItemStack(ModItems.KINGDOM_WORKSHOP_ITEM.get());
            default -> new ItemStack(KingdomDefenses.defenseBlock(k).asItem());
        };
    }

    /** Emplacements : {défenses posées, maximum, Glaneurs posés, maximum}. */
    public static int[] slots(Hearth h) {
        int def = 0, glean = 0;
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            if (d.kind() == DefenseBlock.Kind.COLLECTOR) glean++;
            else if (takesSlot(d.kind())) def++;
        }
        return new int[]{def, cfg().level(h.level).defenses, glean, Math.max(0, cfg().gleanersMax)};
    }

    /** 6c — Prend un emplacement de défense ? (soutien 6c, économie et utilitaires ont leur propre maximum) */
    public static boolean takesSlot(DefenseBlock.Kind k) {
        return switch (k) {
            case ARCHER, MAGE, SHRINE, BARRACKS, WORKSHOP, BALLISTA, MORTAR, FLAME, WATCHTOWER, ARCANE -> true;
            default -> false;
        };
    }

    /** 6c — Maximum par foyer des bâtiments hors emplacements (0 = pas de maximum propre). */
    public static int ownMax(DefenseBlock.Kind k) {
        return switch (k) {
            case INFIRMARY, ALARM_BELL, MARKET, RECALL_BEACON, BLESSING_ALTAR -> 1;
            case GARRISON_BANNER -> 2;
            case SAWMILL, QUARRY, MINE, WAREHOUSE -> Math.max(1, cfg().economyMax);
            default -> 0;
        };
    }

    /** Pourquoi cette défense ne peut pas rejoindre ce foyer (null = possible). */
    private static String defenseRefusal(Hearth h, DefenseBlock.Kind k) {
        int own = ownMax(k);
        if (own > 0) return KingdomDefenses.countAndLevels(h.buildingOwner(), k)[0] >= own ? "hearth.err.own_max" : null;
        if (k == DefenseBlock.Kind.BARRACKS && h.level < 2) return "hearth.err.barracks";   // 5c : caserne dès le niveau 2
        if (k == DefenseBlock.Kind.ARCANE && h.level < 4) return "hearth.err.arcane";          // 6b : Tour arcanique au niveau 4
        if (k == DefenseBlock.Kind.WATCHTOWER) {                                                // 6b : une seule Tour de guet
            for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) if (d.kind() == k) return "hearth.err.watch_one";
        }
        int[] s = slots(h);
        if (k == DefenseBlock.Kind.COLLECTOR) return s[2] >= s[3] ? "hearth.err.gleaners" : null;
        return s[0] >= s[1] ? "hearth.err.slots" : null;
    }

    /**
     * Défense posée : si elle est dans la zone d'un foyer (et pas dans le claim d'une partie Kingdom en cours), elle lui
     * appartient. Vrai si le foyer s'en est occupé (posée ou refusée), faux = comportement habituel.
     */
    public static boolean placeDefense(ServerLevel l, BlockPos pos, DefenseBlock.Kind kind, LivingEntity placer, ItemStack stack) {
        if (com.wavesurvivor.horde.kingdom.KingdomManager.isActive() && com.wavesurvivor.horde.kingdom.KingdomManager.level() == l
                && com.wavesurvivor.horde.kingdom.KingdomClaim.isActive() && com.wavesurvivor.horde.kingdom.KingdomClaim.inside(pos)) return false;
        if (!cfg().enabled) return false;
        Hearth h = at(l, pos);
        if (h == null) return false;
        String err = !(placer instanceof ServerPlayer sp) || !h.isMember(sp.getUUID()) ? "hearth.not_member" : defenseRefusal(h, kind);
        if (err != null) {
            l.removeBlock(pos, false);
            if (placer instanceof ServerPlayer sp) {
                int[] s = slots(h);
                sp.displayClientMessage(Component.literal(WSLang.t(err, s[1], s[3])), true);
                if (!sp.isCreative()) {
                    ItemStack back = stack.copy();
                    back.setCount(1);
                    if (!sp.getInventory().add(back)) sp.drop(back, false);
                }
            }
            return true;
        }
        if (KingdomDefenses.registerHearth(l, pos, kind, h.buildingOwner(), placer)) {
            data(l.getServer()).setDirty();
            refresh(l.getServer(), h);
        }
        return true;
    }

    /** Une défense du foyer a été ajoutée / retirée : sauvegarde et écrans à jour. */
    public static void defsChanged(MinecraftServer srv, BuildingOwner o) {
        Hearth h = byOwner(srv, o);
        if (h == null) return;
        data(srv).setDirty();
        refresh(srv, h);
    }

    /** Sauvegarde : défenses telles qu'elles sont en mémoire (si elles y ont été remises). */
    static void snapshotDefs(HearthData d) {
        if (!adopted) return;
        for (Hearth h : d.hearths.values()) {
            h.defs.clear();
            for (KingdomDefenses.HearthDef r : KingdomDefenses.hearthDefs(h.buildingOwner()))
                h.defs.add(new HearthData.DefRec(r.pos(), r.kind().name(), r.level(), r.variant(), r.order()));
        }
    }

    /** Démarrage : défenses des foyers remises en mémoire (les blocs sont déjà dans le monde). */
    public static void adoptAll(MinecraftServer srv) {
        KingdomDefenses.forgetAllHearths();
        for (Hearth h : data(srv).hearths.values()) {
            applyCaps(h);
            ServerLevel l = level(srv, h);
            if (l == null) continue;
            for (HearthData.DefRec r : h.defs) {
                DefenseBlock.Kind k;
                try { k = DefenseBlock.Kind.valueOf(r.kind()); } catch (IllegalArgumentException e) { continue; }
                KingdomDefenses.adoptHearth(l, new KingdomDefenses.HearthDef(r.pos(), k, r.level(), r.variant(), r.order()), h.buildingOwner());
            }
            ThreatService.upsert(srv, h.siteId(), "hearth", h.dim, h.core, h.name);
        }
        adopted = true;
    }

    /** Arrêt du serveur : rien ne reste en mémoire pour le monde suivant. */
    public static void shutdown() {
        KingdomDefenses.forgetAllHearths();
        adopted = false;
        OPEN.clear();
    }

    // ─── Réserve ───

    public static Item withdrawItem(Res r) {
        String id = cfg().withdraw.get(r.key);
        if (id == null) return null;
        Item it = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
        return it == null || it == net.minecraft.world.item.Items.AIR ? null : it;
    }

    /** Règle de dépôt qui s'applique à cet objet (null = non déposable). */
    public static HearthConfig.Deposit rule(ItemStack st) {
        if (st.isEmpty()) return null;
        for (HearthConfig.Deposit dep : cfg().deposit) {
            if (dep.item == null || BuildingCatalog.res(dep.res == null ? "" : dep.res) == null || dep.amount <= 0) continue;
            try {
                if (dep.item.startsWith("#")) {
                    if (st.is(TagKey.create(Registries.ITEM, new ResourceLocation(dep.item.substring(1))))) return dep;
                } else if (new ResourceLocation(dep.item).equals(ForgeRegistries.ITEMS.getKey(st.getItem()))) return dep;
            } catch (Exception ignored) { }
        }
        return null;
    }

    /** Dépose dans la réserve tous les objets {@code itemId} (« * » = tout ce qui est déposable) de l'inventaire. */
    private static void deposit(ServerPlayer p, Hearth h, String itemId) {
        var inv = p.getInventory();
        int added = 0;
        boolean full = false;
        for (int i = 0; i < inv.items.size(); i++) {
            ItemStack st = inv.items.get(i);
            HearthConfig.Deposit dep = rule(st);
            if (dep == null) continue;
            if (!"*".equals(itemId) && !itemId.equals(String.valueOf(ForgeRegistries.ITEMS.getKey(st.getItem())))) continue;
            Res r = BuildingCatalog.res(dep.res);
            int per = Math.max(1, dep.per);
            int units = st.getCount() / per;
            int cap = h.reserve.cap(r);
            if (cap > 0) units = Math.min(units, Math.max(0, cap - h.reserve.get(r)) / dep.amount);
            if (units <= 0) { if (st.getCount() >= per) full = true; continue; }
            st.shrink(units * per);
            added += h.reserve.add(r, units * dep.amount);
        }
        if (added > 0) p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6f, 0.9f);
        p.displayClientMessage(Component.literal(WSLang.t(added > 0 ? "hearth.deposited" : full ? "hearth.reserve_full" : "hearth.nothing_to_deposit", added)), true);
    }

    private static void withdraw(ServerPlayer p, Hearth h, Res r, int n) {
        n = Math.min(n, h.reserve.get(r));
        Item it = withdrawItem(r);
        if (n <= 0 || it == null) return;
        int give = (int) Math.floor(n * (1.0 - withdrawLoss(h) / 100.0));
        h.reserve.spend(r, n);
        while (give > 0) {
            int k = Math.min(it.getMaxStackSize(), give);
            ItemStack st = new ItemStack(it, k);
            if (!p.getInventory().add(st)) p.drop(st, false);
            give -= k;
        }
    }

    /** Paie un coût avec la réserve (créatif : gratuit). Faux (avec message) si elle ne suffit pas. */
    public static boolean pay(ServerPlayer p, Hearth h, List<KingdomCosts.Cost> cost) {
        if (!p.isCreative()) {
            StringBuilder miss = new StringBuilder();
            for (KingdomCosts.Cost c : cost) {
                int m = c.count() - h.reserve.get(c.res());
                if (m > 0) miss.append(miss.length() > 0 ? ", " : "").append(m).append("× ").append(WSLang.t("kingdom.res.short." + c.res().key));
            }
            if (miss.length() > 0) {
                p.displayClientMessage(Component.literal(WSLang.t("hearth.need", miss.toString())), true);
                p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1f, 1f);
                return false;
            }
            h.reserve.spendAll(cost);
        }
        changed(p.getServer(), h);
        return true;
    }

    public static void changed(MinecraftServer srv, Hearth h) {
        data(srv).setDirty();
        refresh(srv, h);
    }

    // ─── 6a : écran Construire (pose, objets, pièges réarmables) ───

    /** Pourquoi cette défense ne peut pas rejoindre ce foyer (null = possible) — écran Construire. */
    public static String refusal(Hearth h, DefenseBlock.Kind k) { return defenseRefusal(h, k); }

    /** Pose depuis l'écran Construire (paiement maintenant, ou défense déplacée). Renvoie null ou la clé du refus. */
    public static String place(ServerPlayer p, Hearth h, DefenseBlock.Kind kind, BlockPos pos, KingdomDefenses.Carried carried) {
        if (!(p.level() instanceof ServerLevel l) || !h.dim.equals(dimOf(l)) || !h.isMember(p.getUUID())) return "hearth.not_member";
        if (!inZone(h, h.dim, pos)) return "build.err.zone";
        if (InvasionManager.activeHearth() != null && InvasionManager.activeHearth().equals(h.id)) return "hearth.repair_during_assault";
        String why = carried == null ? defenseRefusal(h, kind) : null;
        if (why != null) return why;
        why = KingdomDefenses.footprintProblem(l, kind, pos);
        if (why != null) return why;
        if (carried == null && !pay(p, h, KingdomCosts.cost(KingdomCosts.id(kind), BuildingCatalog.hearthMultiplier()))) return "";
        l.setBlock(pos, KingdomDefenses.defenseBlock(kind).defaultBlockState(), 3);
        if (!KingdomDefenses.registerHearth(l, pos, kind, h.buildingOwner(), p)) return "kingdom.defense_space";
        if (carried != null) KingdomDefenses.hearthRestoreCarried(l, pos, carried);
        changed(p.getServer(), h);
        return null;
    }

    /** Achat d'objets du foyer (écran Construire) : remparts (×N) et pièges, payés avec la réserve. */
    public static void buyItem(ServerPlayer p, Hearth h, int code) {
        String id;
        ItemStack it;
        double m = BuildingCatalog.hearthMultiplier();
        if (code == 20) {
            id = "rampart";
            it = new ItemStack(ModItems.KINGDOM_RAMPART_ITEM.get(), KingdomCosts.count("rampart"));
        } else if (code >= 30 && code <= 34) {
            id = KingdomCosts.TRAP_IDS[code - 30];
            it = new ItemStack(trapItem(code - 30));
        } else if (code == 40 || code == 41) {   // 6b : Herse, Pieux
            id = code == 40 ? "portcullis" : "stakes";
            it = new ItemStack(code == 40 ? ModItems.KINGDOM_PORTCULLIS_ITEM.get() : ModItems.KINGDOM_STAKES_ITEM.get(), KingdomCosts.count(id));
        } else return;
        if (!pay(p, h, KingdomCosts.cost(id, m))) return;
        String name = it.getHoverName().getString();
        if (!p.getInventory().add(it)) p.drop(it, false);
        p.displayClientMessage(Component.literal(WSLang.t("hearth.bought", name)), true);
    }

    public static Item trapItem(int i) {
        return switch (i) {
            case 0 -> ModItems.KINGDOM_TRAP_SPIKES_ITEM.get();
            case 1 -> ModItems.KINGDOM_TRAP_FIRE_ITEM.get();
            case 2 -> ModItems.KINGDOM_TRAP_FROST_ITEM.get();
            case 3 -> ModItems.KINGDOM_TRAP_EXPLOSIVE_ITEM.get();
            default -> ModItems.KINGDOM_TRAP_SNARE_ITEM.get();
        };
    }

    /** Un piège s'est déclenché dans la zone d'un foyer : noté, à réarmer. */
    public static void trapSpent(ServerLevel l, BlockPos pos, int kind) {
        Hearth h = at(l, pos);
        if (h == null) return;
        h.spentTraps.add(new long[]{pos.asLong(), kind});
        data(l.getServer()).setDirty();
    }

    /** Coût du réarmement de tous les pièges déclenchés : 25 % de leur prix, en Pierre. */
    public static int rearmCost(Hearth h) {
        double m = BuildingCatalog.hearthMultiplier();
        int stone = 0;
        for (long[] s : h.spentTraps) {
            int price = KingdomCosts.price(KingdomCosts.TRAP_IDS[(int) Math.max(0, Math.min(4, s[1]))]);
            stone += (int) Math.ceil(BuildingCatalog.scale(price, m) * 0.25);
        }
        return stone;
    }

    /** Réarme les pièges déclenchés (ceux dont la place est encore libre). Faux si la réserve ne suffit pas. */
    public static boolean rearm(MinecraftServer srv, Hearth h, ServerPlayer payer) {
        if (h.spentTraps.isEmpty()) return true;
        int cost = rearmCost(h);
        if (payer != null) {
            if (!pay(payer, h, cost > 0 ? List.of(new KingdomCosts.Cost(Res.STONE, cost)) : List.of())) return false;
        } else {
            if (!h.reserve.has(Res.STONE, cost)) return false;
            h.reserve.spend(Res.STONE, cost);
        }
        ServerLevel l = level(srv, h);
        if (l == null) return false;
        int n = 0;
        for (long[] s : h.spentTraps) {
            BlockPos pos = BlockPos.of(s[0]);
            if (!l.isLoaded(pos) || !l.getBlockState(pos).canBeReplaced()) continue;
            Item it = trapItem((int) s[1]);
            if (it instanceof net.minecraft.world.item.BlockItem bi) {
                l.setBlock(pos, bi.getBlock().defaultBlockState(), 3);
                n++;
            }
        }
        h.spentTraps.clear();
        for (ServerPlayer p : srv.getPlayerList().getPlayers())
            if (h.isMember(p.getUUID())) p.displayClientMessage(Component.literal(WSLang.t("hearth.rearmed", n)), true);
        changed(srv, h);
        return true;
    }

    /** « Tout réparer » (écran Construire) et son devis. */
    public static void repairAllFrom(ServerPlayer p, Hearth h) { repairAll(p, h); }

    public static int repairAllQuote(Hearth h) {
        int chunks = 0;
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            float max = defenseMaxHp(d.kind(), d.level()), hp = defenseHp(h, d.pos(), d.kind(), d.level());
            if (hp < max - 0.5f) chunks += (int) Math.ceil((max - hp) / (max * 0.25f));
        }
        float cm = coreMaxHp(h);
        if (h.coreHp >= 0 && h.coreHp < cm - 0.5f) chunks += (int) Math.ceil((cm - h.coreHp) / (cm * 0.25f));
        return chunks * repairChunkCost(h);
    }

    // ─── 6c : économie, Marché, Infirmerie, Phare, Autel, Sanctuaire ───

    /** Production d'une journée : {ressource, quantité, type de bâtiment}. Rien si le foyer est pillé. */
    public static List<int[]> production(Hearth h) {
        List<int[]> out = new ArrayList<>();
        if (h.pillaged) return out;
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) defProduction(h, d, out);
        return out;
    }

    /** Production d'une journée d'UN bâtiment : {ressource, quantité, type}. */
    public static void defProduction(Hearth h, KingdomDefenses.HearthDef d, List<int[]> out) {
        HearthConfig c = cfg();
        {
            switch (d.kind()) {
                case SAWMILL, QUARRY -> {
                    int base = c.prod(d.kind() == DefenseBlock.Kind.SAWMILL ? c.sawmill : c.quarry, d.level());
                    if ("yield".equals(d.variant())) base = (int) Math.round(base * 1.3);   // Rendement : +30 %
                    out.add(new int[]{(d.kind() == DefenseBlock.Kind.SAWMILL ? Res.WOOD : Res.STONE).ordinal(), base, d.kind().ordinal()});
                    if ("sap".equals(d.variant()) || "geode".equals(d.variant()))         // Sève / Géode : +1 Essence
                        out.add(new int[]{Res.ESSENCE.ordinal(), c.veinEssence, d.kind().ordinal()});
                }
                case MINE -> {
                    int iron = c.prod(c.mine, d.level());
                    if ("deep".equals(d.variant())) iron = (int) Math.round(iron * 1.3);   // Galeries profondes : +30 % de Fer
                    out.add(new int[]{Res.IRON.ordinal(), iron, d.kind().ordinal()});
                    if ("vein".equals(d.variant())) out.add(new int[]{Res.ESSENCE.ordinal(), c.veinEssence, d.kind().ordinal()});
                    if ("smeltery".equals(d.variant())) out.add(new int[]{Res.MONEY.ordinal(), 8, d.kind().ordinal()});   // Fonderie
                }
                case MARKET -> {
                    if (h.villageBell != null) out.add(new int[]{Res.MONEY.ordinal(), c.prod(c.market, d.level()), d.kind().ordinal()});
                    if ("caravan".equals(d.variant())) out.add(new int[]{Res.MONEY.ordinal(), 15, d.kind().ordinal()});   // Caravane : même sans village
                }
                default -> { }
            }
        }
    }

    /** Lignes d'informations de la fiche d'un bâtiment du foyer (production du jour, bénédiction donnée, taux et offres du Marché). */
    public static String sheetInfo(Hearth h, KingdomDefenses.HearthDef d) {
        StringBuilder sb = new StringBuilder();
        List<int[]> prod = new ArrayList<>();
        defProduction(h, d, prod);
        if (!prod.isEmpty()) {
            StringBuilder p = new StringBuilder();
            for (int[] pr : prod) p.append(p.length() > 0 ? ", " : "").append("+").append(pr[1]).append(" ").append(WSLang.t("kingdom.res.short." + Res.values()[pr[0]].key));
            sb.append("§a").append(WSLang.t(h.pillaged ? "sheet.info.prod_stopped" : "sheet.info.prod", p.toString()));
        } else if (d.kind() == DefenseBlock.Kind.MARKET && h.villageBell == null) sb.append("§7").append(WSLang.t("sheet.info.no_village"));
        if (d.kind() == DefenseBlock.Kind.MARKET) {
            double r = marketRate(h);
            sb.append(sb.length() > 0 ? "\n" : "").append("§6").append(WSLang.t("sheet.info.market", (r == Math.floor(r) ? String.valueOf((int) r) : String.valueOf(r)) + ":1", offerCount(h)));
        }
        if (d.kind() == DefenseBlock.Kind.BLESSING_ALTAR) {
            String id = h.altarBlessing.isEmpty() ? null : altarIdFor(h, h.altarBlessing);
            var u = id == null ? null : com.wavesurvivor.horde.benediction.RogueUpgradeRegistry.get(id);
            sb.append(sb.length() > 0 ? "\n" : "").append("§d").append(u == null ? WSLang.t("sheet.info.altar_none") : WSLang.t("sheet.info.altar", u.name()));
        }
        return sb.toString();
    }

    /** Une fois par jour de jeu (jours manqués rattrapés au retour), hors assaut : la production entre dans la réserve. */
    private static void produce(MinecraftServer srv, Hearth h) {
        long day = ThreatService.day(srv);
        if (h.lastProdDay < 0 || day < h.lastProdDay) { h.lastProdDay = day; data(srv).setDirty(); return; }
        if (day == h.lastProdDay || h.id.equals(InvasionManager.activeHearth())) return;
        int days = (int) Math.min(Math.max(1, cfg().maxCatchUpDays), day - h.lastProdDay);
        h.lastProdDay = day;
        data(srv).setDirty();
        List<int[]> prod = production(h);
        if (prod.isEmpty()) return;
        int[] got = new int[Res.values().length];
        int overflow = 0;
        for (int[] pr : prod) {
            int a = h.reserve.add(Res.values()[pr[0]], pr[1] * days);
            got[pr[0]] += a;
            if (pr[0] != Res.MONEY.ordinal()) overflow += pr[1] * days - a;
        }
        if (overflow >= 4 && has(h, DefenseBlock.Kind.MARKET, "broker")) got[Res.MONEY.ordinal()] += h.reserve.add(Res.MONEY, overflow / 4);   // Négoce : 4 en trop = 1 Monnaie
        StringBuilder sb = new StringBuilder();
        for (Res r : Res.values()) if (got[r.ordinal()] > 0) sb.append(sb.length() > 0 ? ", " : "").append("+").append(got[r.ordinal()]).append(" ").append(WSLang.t("kingdom.res.short." + r.key));
        if (sb.length() > 0) for (ServerPlayer p : srv.getPlayerList().getPlayers())
            if (h.isMember(p.getUUID())) p.sendSystemMessage(Component.literal(WSLang.t("hearth.produced", h.name, sb.toString())));
        refresh(srv, h);
    }

    /** Marché : échange de ressources (niveau 1 : 3 pour 1 ; niveau 2 : 5 pour 2 ; niveau 3 : 2 pour 1). arg = « de,vers », n = quantité reçue. */
    private static void trade(ServerPlayer p, Hearth h, String arg, int n) {
        int lv = KingdomDefenses.countAndLevels(h.buildingOwner(), DefenseBlock.Kind.MARKET)[1];
        if (lv <= 0 || arg == null) return;
        Res from, to;
        try {
            String[] ft = arg.split(",");
            from = Res.values()[Integer.parseInt(ft[0])];
            to = Res.values()[Integer.parseInt(ft[1])];
        } catch (Exception e) { return; }
        if (from == to || n <= 0) return;
        double rate = marketRate(h);
        int cost = (int) Math.ceil(n * rate);
        if (!pay(p, h, List.of(new KingdomCosts.Cost(from, cost)))) return;
        h.reserve.add(to, n);
        p.displayClientMessage(Component.literal(WSLang.t("hearth.traded", cost, WSLang.t("kingdom.res.short." + from.key), n, WSLang.t("kingdom.res.short." + to.key))), true);
    }

    /** Taux du Marché : ressources données pour 1 reçue (0 = pas de Marché). Niveau 1 : 3 ; 2 : 2,5 ; 3 : 2 ; Comptoir : 1,5. */
    public static double marketRate(Hearth h) {
        int lv = KingdomDefenses.countAndLevels(h.buildingOwner(), DefenseBlock.Kind.MARKET)[1];
        if (lv <= 0) return 0;
        if (has(h, DefenseBlock.Kind.MARKET, "counter")) return 1.5;
        return lv >= 3 ? 2.0 : lv == 2 ? 2.5 : 3.0;
    }

    // ─── 6d : offres du jour du Marché (tables d'échange des villageois, mods et datapacks compris) ───

    /** Offres déjà tirées : foyer → {jour, offres}. Recalculées à l'identique après un redémarrage (graine = jour + foyer). */
    private static final Map<UUID, Object[]> OFFERS = new HashMap<>();

    /** Nombre d'offres par jour : 1 / 2 / 3 selon le niveau du Marché (+1 avec Comptoir). */
    public static int offerCount(Hearth h) {
        KingdomDefenses.HearthDef m = KingdomDefenses.firstOf(h.buildingOwner(), DefenseBlock.Kind.MARKET);
        if (m == null) return 0;
        return Math.min(3, m.level()) + ("counter".equals(m.variant()) ? 1 : 0);
    }

    /**
     * Offres du jour : tirées dans {@code VillagerTrades.TRADES} (tous les métiers et niveaux, y compris ceux ajoutés par d'autres
     * mods via l'événement de Forge) et dans les offres du Marchand ambulant. Les cartes au trésor sont exclues (recherche de
     * structure trop lourde). Même tirage pour tous les membres du foyer, nouveau tirage chaque jour de jeu.
     */
    @SuppressWarnings("unchecked")
    public static List<net.minecraft.world.item.trading.MerchantOffer> dailyOffers(MinecraftServer srv, Hearth h) {
        long day = ThreatService.day(srv);
        int want = offerCount(h);
        Object[] cached = OFFERS.get(h.id);
        if (cached != null && (long) cached[0] == day && ((List<?>) cached[1]).size() == want) return (List<net.minecraft.world.item.trading.MerchantOffer>) cached[1];
        List<net.minecraft.world.item.trading.MerchantOffer> out = new ArrayList<>();
        ServerLevel l = level(srv, h);
        if (want > 0 && l != null) {
            List<net.minecraft.world.entity.npc.VillagerTrades.ItemListing> pool = new ArrayList<>();
            List<net.minecraft.world.entity.npc.VillagerProfession> profs = new ArrayList<>(net.minecraft.world.entity.npc.VillagerTrades.TRADES.keySet());
            profs.sort(java.util.Comparator.comparing(pr -> String.valueOf(net.minecraftforge.registries.ForgeRegistries.VILLAGER_PROFESSIONS.getKey(pr))));
            for (var pr : profs) {
                var byLevel = net.minecraft.world.entity.npc.VillagerTrades.TRADES.get(pr);
                if (byLevel == null) continue;
                List<Integer> lv = new ArrayList<>(byLevel.keySet());
                java.util.Collections.sort(lv);
                for (int k : lv) addListings(pool, byLevel.get(k));
            }
            List<Integer> wl = new ArrayList<>(net.minecraft.world.entity.npc.VillagerTrades.WANDERING_TRADER_TRADES.keySet());
            java.util.Collections.sort(wl);
            for (int k : wl) addListings(pool, net.minecraft.world.entity.npc.VillagerTrades.WANDERING_TRADER_TRADES.get(k));
            if (!pool.isEmpty()) {
                net.minecraft.util.RandomSource r = net.minecraft.util.RandomSource.create(day * 341873128712L ^ h.id.getMostSignificantBits() ^ h.id.getLeastSignificantBits());
                net.minecraft.world.entity.npc.Villager dummy = new net.minecraft.world.entity.npc.Villager(net.minecraft.world.entity.EntityType.VILLAGER, l);
                dummy.setPos(h.core.getX() + 0.5, h.core.getY(), h.core.getZ() + 0.5);
                for (int tries = 0; tries < 60 && out.size() < want; tries++) {
                    var li = pool.get(r.nextInt(pool.size()));
                    net.minecraft.world.item.trading.MerchantOffer o;
                    try { o = li.getOffer(dummy, r); } catch (Throwable ex) { continue; }
                    if (o == null || o.getResult().isEmpty() || o.getCostA().isEmpty()) continue;
                    boolean dup = false;
                    for (var e : out) if (ItemStack.isSameItem(e.getResult(), o.getResult())) dup = true;
                    if (!dup) out.add(o);
                }
                dummy.discard();
            }
        }
        OFFERS.put(h.id, new Object[]{day, out});
        if (h.marketDay != day) { h.marketDay = day; h.marketUses = new int[4]; data(srv).setDirty(); }
        return out;
    }

    private static void addListings(List<net.minecraft.world.entity.npc.VillagerTrades.ItemListing> pool, net.minecraft.world.entity.npc.VillagerTrades.ItemListing[] arr) {
        if (arr == null) return;
        for (var li : arr) if (li != null && !li.getClass().getName().contains("TreasureMap")) pool.add(li);
    }

    private static int usesLeft(Hearth h, int i, net.minecraft.world.item.trading.MerchantOffer o) {
        int used = h.marketUses != null && i < h.marketUses.length ? h.marketUses[i] : 0;
        return Math.max(0, o.getMaxUses() - used);
    }

    private static ListTag offersTag(MinecraftServer srv, Hearth h) {
        ListTag out = new ListTag();
        var offers = dailyOffers(srv, h);
        for (int i = 0; i < offers.size(); i++) {
            var o = offers.get(i);
            CompoundTag e = new CompoundTag();
            e.put("a", o.getCostA().save(new CompoundTag()));
            if (!o.getCostB().isEmpty()) e.put("b", o.getCostB().save(new CompoundTag()));
            e.put("r", o.getResult().save(new CompoundTag()));
            e.putInt("left", usesLeft(h, i, o));
            out.add(e);
        }
        return out;
    }

    /** Coût d'une offre : les émeraudes sont prises dans la Monnaie de la réserve, le reste dans l'inventaire du joueur. */
    private static boolean canPay(ServerPlayer p, Hearth h, ItemStack cost) {
        if (cost.isEmpty()) return true;
        if (cost.is(net.minecraft.world.item.Items.EMERALD)) return p.isCreative() || h.reserve.has(Res.MONEY, cost.getCount());
        return p.isCreative() || countItem(p, cost) >= cost.getCount();
    }

    private static int countItem(ServerPlayer p, ItemStack like) {
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (ItemStack.isSameItem(s, like)) n += s.getCount();
        return n;
    }

    private static void payCost(ServerPlayer p, Hearth h, ItemStack cost) {
        if (cost.isEmpty() || p.isCreative()) return;
        if (cost.is(net.minecraft.world.item.Items.EMERALD)) { h.reserve.spend(Res.MONEY, cost.getCount()); return; }
        int left = cost.getCount();
        for (ItemStack s : p.getInventory().items) {
            if (left <= 0) break;
            if (!ItemStack.isSameItem(s, cost)) continue;
            int k = Math.min(left, s.getCount());
            s.shrink(k);
            left -= k;
        }
    }

    /** Marché › offre du jour n° i : payée (émeraudes = Monnaie de la réserve), objet reçu (émeraudes reçues = Monnaie). */
    private static void villagerTrade(ServerPlayer p, Hearth h, int i) {
        var offers = dailyOffers(p.getServer(), h);
        if (i < 0 || i >= offers.size()) return;
        var o = offers.get(i);
        if (usesLeft(h, i, o) <= 0) { p.displayClientMessage(Component.literal(WSLang.t("market.offer.out")), true); return; }
        ItemStack a = o.getCostA(), b = o.getCostB();
        int emeralds = (a.is(net.minecraft.world.item.Items.EMERALD) ? a.getCount() : 0) + (b.is(net.minecraft.world.item.Items.EMERALD) ? b.getCount() : 0);
        boolean ok = canPay(p, h, a) && canPay(p, h, b) && (p.isCreative() || h.reserve.has(Res.MONEY, emeralds));
        if (!ok) { p.displayClientMessage(Component.literal(WSLang.t("market.offer.cant")), true); return; }
        payCost(p, h, a);
        payCost(p, h, b);
        ItemStack res = o.getResult().copy();
        if (res.is(net.minecraft.world.item.Items.EMERALD)) {
            int added = h.reserve.add(Res.MONEY, res.getCount());
            res.shrink(added);
        }
        if (!res.isEmpty() && !p.getInventory().add(res)) p.drop(res, false);
        if (h.marketUses == null || h.marketUses.length < 4) h.marketUses = new int[4];
        h.marketUses[i]++;
        p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.8f, 1f);
        p.displayClientMessage(Component.literal(WSLang.t("market.offer.done", o.getResult().getHoverName().getString())), true);
    }

    /** Sanctuaire d'un foyer : soigne le Cœur (pendant un assaut, par le moteur de l'assaut). */
    public static void healCore(MinecraftServer srv, BuildingOwner o, float amount) {
        Hearth h = byOwner(srv, o);
        if (h == null) return;
        if (h.id.equals(InvasionManager.activeHearth())) { HearthAssault.addCoreHeal(amount); return; }
        float max = coreMaxHp(h);
        if (h.coreHp >= 0 && h.coreHp < max) { h.coreHp = Math.min(max, h.coreHp + amount); data(srv).setDirty(); }
    }

    /** Action spéciale de la fiche : Phare (nouvelle Pierre de rappel), Autel (changer de bénédiction). */
    public static void special(ServerPlayer p, Hearth h, DefenseBlock.Kind k) {
        if (k == DefenseBlock.Kind.RECALL_BEACON) {
            ItemStack st = RecallStoneItem.bound(h.id);
            if (!p.getInventory().add(st)) p.drop(st, false);
            p.displayClientMessage(Component.literal(WSLang.t("hearth.recall.given")), true);
        } else if (k == DefenseBlock.Kind.BLESSING_ALTAR) {
            cycleAltar(p, h);
        } else if (k == DefenseBlock.Kind.MARKET) {
            OPEN.put(p.getUUID(), h.id);
            CompoundTag t = snapshot(p, h);
            t.putBoolean("openMarket", true);
            com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                    new com.wavesurvivor.network.HearthPackets.Sync(t, true));
        }
    }

    /** Catégories de bénédictions proposées par l'Autel (celles qui ont une rareté « RARE », sinon « COMMON »). */
    private static List<String> altarChoices() {
        List<String> out = new ArrayList<>();
        for (var e : com.wavesurvivor.horde.benediction.BlessingCatalog.categories()) {
            if (!e.isJsonObject() || !e.getAsJsonObject().has("id")) continue;
            String cid = e.getAsJsonObject().get("id").getAsString();
            if (altarId(cid) != null) out.add(cid);
        }
        return out;
    }

    /** Bénédiction donnée par l'Autel pour une catégorie (null si elle n'existe pas). */
    public static String altarId(String cid) { return altarId(cid, 2); }

    /** Bénédiction effectivement donnée par l'Autel de ce foyer (selon son niveau et sa spécialisation). */
    public static String altarIdFor(Hearth h, String cid) {
        KingdomDefenses.HearthDef a = KingdomDefenses.firstOf(h.buildingOwner(), DefenseBlock.Kind.BLESSING_ALTAR);
        int tier = a == null ? 1 : "fervor".equals(a.variant()) ? 3 : a.level() >= 2 ? 2 : 1;
        return altarId(cid, tier);
    }

    /** Bénédiction de l'Autel : tier 1 = Commune, 2 = Rare, 3 = Épique (Ferveur) ; à défaut, la rareté disponible juste en dessous. */
    public static String altarId(String cid, int tier) {
        String[] order = tier >= 3 ? new String[]{"EPIC", "RARE", "COMMON"} : tier == 2 ? new String[]{"RARE", "COMMON"} : new String[]{"COMMON", "RARE"};
        for (String r : order) {
            String id = com.wavesurvivor.horde.benediction.BlessingCatalog.idOf(cid, r);
            if (com.wavesurvivor.horde.benediction.RogueUpgradeRegistry.get(id) != null) return id;
        }
        return null;
    }

    private static void cycleAltar(ServerPlayer p, Hearth h) {
        List<String> ch = altarChoices();
        if (ch.isEmpty()) return;
        int i = h.altarBlessing.isEmpty() ? 0 : (ch.indexOf(h.altarBlessing) + 1) % ch.size();
        if (!h.altarBlessing.isEmpty()) {
            int cost = Math.max(0, cfg().altarChangeEssence);
            if (!pay(p, h, cost > 0 ? List.of(new KingdomCosts.Cost(Res.ESSENCE, cost)) : List.of())) return;
        }
        h.altarBlessing = ch.get(i);
        var u = com.wavesurvivor.horde.benediction.RogueUpgradeRegistry.get(altarIdFor(h, h.altarBlessing));
        p.displayClientMessage(Component.literal(WSLang.t("hearth.altar.set", u == null ? h.altarBlessing : u.name())), true);
        changed(p.getServer(), h);
    }

    /** Joueurs bénis par l'Autel pendant l'assaut en cours : joueur → bénédiction. */
    private static final Map<UUID, List<String>> BLESSED = new HashMap<>();
    /** Autel › Persistance : la bénédiction reste 5 min après la fin de l'assaut. */
    private static boolean blessPersist = false;

    /** Début d'assaut : alerte (Cloche), bénédiction de l'Autel aux membres présents. */
    public static void onAssaultStart(ServerLevel l, Hearth h) {
        KingdomDefenses.onAlert(l, h.buildingOwner(), h.core, radius(h));
        if (h.altarBlessing.isEmpty() || KingdomDefenses.countAndLevels(h.buildingOwner(), DefenseBlock.Kind.BLESSING_ALTAR)[0] == 0) return;
        String id = altarIdFor(h, h.altarBlessing);   // niveau 1 : Commune, 2+ : Rare, Ferveur : Épique
        if (id == null) return;
        List<String> ids = new ArrayList<>(List.of(id));
        if (has(h, DefenseBlock.Kind.BLESSING_ALTAR, "double_grace")) {   // Double grâce : la bénédiction suivante de la liste en plus
            List<String> ch = altarChoices();
            int i = ch.indexOf(h.altarBlessing);
            if (ch.size() > 1 && i >= 0) { String id2 = altarIdFor(h, ch.get((i + 1) % ch.size())); if (id2 != null && !id2.equals(id)) ids.add(id2); }
        }
        blessPersist = has(h, DefenseBlock.Kind.BLESSING_ALTAR, "persistence");
        for (ServerPlayer p : l.players()) {
            if (!h.isMember(p.getUUID()) || !inZone(h, h.dim, p.blockPosition())) continue;
            for (String b : ids) com.wavesurvivor.horde.benediction.RogueUpgradeManager.addUpgrade(p, b);
            BLESSED.put(p.getUUID(), ids);
            p.displayClientMessage(Component.literal(WSLang.t("hearth.altar.blessed")), true);
        }
    }

    /** Fin d'assaut : la bénédiction de l'Autel se retire. */
    public static void onAssaultEnd(MinecraftServer srv) {
        Map<UUID, List<String>> done = new HashMap<>(BLESSED);
        BLESSED.clear();
        Runnable remove = () -> {
            for (var e : done.entrySet()) {
                ServerPlayer p = srv.getPlayerList().getPlayer(e.getKey());
                if (p != null) for (String b : e.getValue()) com.wavesurvivor.horde.benediction.RogueUpgradeManager.removeOneLevel(p, b);
            }
        };
        if (blessPersist && !done.isEmpty()) {
            for (UUID u : done.keySet()) {
                ServerPlayer p = srv.getPlayerList().getPlayer(u);
                if (p != null) p.displayClientMessage(Component.literal(WSLang.t("hearth.altar.persist")), true);
            }
            com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(srv, 6000, remove, "altar persistence");
        } else remove.run();
        blessPersist = false;
    }

    /** Morts récentes des membres : joueur → {dimension, position} (Infirmerie). */
    private static final Map<UUID, Object[]> DEATHS = new HashMap<>();

    public static void onDeath(ServerPlayer p) { DEATHS.put(p.getUUID(), new Object[]{dimOf(p.level()), p.blockPosition()}); }

    /** Réapparition : mort dans la zone d'un foyer dont on est membre et qui a une Infirmerie → on revient à l'infirmerie. */
    public static void onRespawn(ServerPlayer p) {
        Object[] d = DEATHS.remove(p.getUUID());
        if (d == null) return;
        for (Hearth h : data(p.getServer()).hearths.values()) {
            if (!h.isMember(p.getUUID()) || !inZone(h, (String) d[0], (BlockPos) d[1])) continue;
            KingdomDefenses.HearthDef inf = KingdomDefenses.firstOf(h.buildingOwner(), DefenseBlock.Kind.INFIRMARY);
            ServerLevel l = level(p.getServer(), h);
            if (inf == null || l == null) return;
            p.teleportTo(l, inf.pos().getX() + 1.5, inf.pos().getY(), inf.pos().getZ() - 0.6, p.getYRot(), p.getXRot());
            if (inf.level() >= 3) p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.ABSORPTION, 2400, 1, false, true));
            if ("apothecary".equals(inf.variant())) {   // Apothicaire : Force I + Célérité I 30 s
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 600, 0, false, true));
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 600, 0, false, true));
            }
            p.displayClientMessage(Component.literal(WSLang.t("hearth.infirmary.respawn", h.name)), true);
            return;
        }
    }

    /** Pierre de rappel : pourquoi on ne peut pas s'en servir (null = possible). */
    public static String recallProblem(ServerPlayer p, ItemStack st) {
        if (!st.hasTag() || !st.getTag().hasUUID(RecallStoneItem.TAG)) return "hearth.recall.unbound";
        Hearth h = byId(p.getServer(), st.getTag().getUUID(RecallStoneItem.TAG));
        if (h == null || !h.isMember(p.getUUID())) return "hearth.recall.unbound";
        if (KingdomDefenses.firstOf(h.buildingOwner(), DefenseBlock.Kind.RECALL_BEACON) == null) return "hearth.recall.no_beacon";
        if (com.wavesurvivor.horde.HordeManager.get().isRunning() || com.wavesurvivor.horde.rift.RiftManager.isActive()
                || com.wavesurvivor.horde.conquest.ConquestManager.active() || InvasionManager.active()) return "hearth.recall.busy";
        if (p.getCooldowns().isOnCooldown(st.getItem())) return "hearth.recall.cooldown";
        int cost = has(h, DefenseBlock.Kind.RECALL_BEACON, "portal") ? 0 : Math.max(0, cfg().recallEssence);   // Portail : gratuit
        if (!p.isCreative() && !h.reserve.has(Res.ESSENCE, cost)) return "hearth.recall.essence";
        return null;
    }

    /** Pierre de rappel tenue 5 s : téléportation au Phare, 2 Essence, recharge. */
    public static void recall(ServerPlayer p, ItemStack st) {
        String why = recallProblem(p, st);
        if (why != null) { p.displayClientMessage(Component.literal(WSLang.t(why)), true); return; }
        Hearth h = byId(p.getServer(), st.getTag().getUUID(RecallStoneItem.TAG));
        KingdomDefenses.HearthDef b = KingdomDefenses.firstOf(h.buildingOwner(), DefenseBlock.Kind.RECALL_BEACON);
        ServerLevel l = level(p.getServer(), h);
        if (b == null || l == null) return;
        if (!p.isCreative() && !has(h, DefenseBlock.Kind.RECALL_BEACON, "portal")) h.reserve.spend(Res.ESSENCE, Math.max(0, cfg().recallEssence));
        if (has(h, DefenseBlock.Kind.RECALL_BEACON, "escort") && p.level() instanceof ServerLevel from)   // Escorte : les membres à 8 blocs suivent
            for (ServerPlayer o : from.getEntitiesOfClass(ServerPlayer.class, p.getBoundingBox().inflate(8), o -> o != p && h.isMember(o.getUUID()) && o.isAlive()))
                o.teleportTo(l, b.pos().getX() + 0.5, b.pos().getY() + 3.0, b.pos().getZ() + 2.5, o.getYRot(), o.getXRot());
        p.teleportTo(l, b.pos().getX() + 0.5, b.pos().getY() + 3.0, b.pos().getZ() + 1.5, p.getYRot(), p.getXRot());
        int cd = Math.max(0, cfg().recallCooldownSeconds);
        if (has(h, DefenseBlock.Kind.RECALL_BEACON, "swift")) cd = Math.min(cd, 300);   // Balise : 5 min
        p.getCooldowns().addCooldown(st.getItem(), cd * 20);
        l.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1f);
        changed(p.getServer(), h);
    }

    /** Pierre de rappel : un coup reçu interrompt la téléportation. */
    public static void onHurt(ServerPlayer p) {
        if (p.isUsingItem() && p.getUseItem().getItem() instanceof RecallStoneItem) {
            p.stopUsingItem();
            p.displayClientMessage(Component.literal(WSLang.t("hearth.recall.interrupted")), true);
        }
    }

    // ─── 6b : Tour de guet, herses ───

    /** Tour de guet d'un foyer : la rumeur tombe à 65 % au lieu de 75 % (−10). */
    public static double rumorEarly(MinecraftServer srv, ThreatData.Site s) {
        if (!"hearth".equals(s.type)) return 0;
        Hearth h = byId(srv, idOf(s));
        return h != null && KingdomDefenses.watchtowerLevel(h.buildingOwner()) > 0 ? 10 : 0;
    }

    /** Rumeur sur un foyer avec Tour de guet : l'invasion est choisie tout de suite (révélée) ; au niveau 3, ses entrées aussi. */
    public static void onRumor(MinecraftServer srv, ThreatData.Site s) {
        if (!"hearth".equals(s.type)) return;
        Hearth h = byId(srv, idOf(s));
        if (h == null) return;
        int watch = KingdomDefenses.watchtowerLevel(h.buildingOwner());
        if (watch <= 0) return;
        ServerLevel l = level(srv, h);
        if (l == null) return;
        if (s.pendingHorde.isEmpty()) {
            var horde = com.wavesurvivor.horde.invasion.InvasionBiomes.pick(l, h.core);
            if (horde != null) s.pendingHorde = horde.hordeName;
        }
        h.plannedEntries.clear();
        if (watch >= 3 && has(h, DefenseBlock.Kind.WATCHTOWER, "beacon")) for (BlockPos p : HearthAssault.entries(l, h)) h.plannedEntries.add(p.asLong());
        data(srv).setDirty();
    }

    /** Herses du foyer : fermées à l'alerte, rouvertes à la fin. */
    public static void portcullis(MinecraftServer srv, Hearth h, boolean open) {
        ServerLevel l = level(srv, h);
        if (l == null) return;
        List<BlockPos> ps = new ArrayList<>();
        for (long v : h.placed) ps.add(BlockPos.of(v));
        com.wavesurvivor.horde.kingdom.PortcullisBlock.setMany(l, ps, open);
    }

    // ─── Menace (appelé par ThreatService) ───

    /** Gain de menace du jour d'un lieu, ajusté pour les foyers (défenses actives, trêve, foyer léger). */
    public static double adjustDailyGain(MinecraftServer srv, ThreatData.Site s, double gain, long day) {
        if ("hearth_light".equals(s.type)) return gain * Math.max(0, cfg().lightThreatMult);
        if (!"hearth".equals(s.type)) return gain;
        Hearth h = byId(srv, idOf(s));
        if (h == null) return gain;
        if (h.truceUntil >= day) return 0;
        int active = slots(h)[0];
        double red = Math.min(cfg().defenseThreatMaxPerDay, cfg().defenseThreatPerDay * active);
        // 6c : plus le foyer produit, plus il attire (+0,5 % par bâtiment d'économie et par jour)
        int eco = 0;
        for (DefenseBlock.Kind k : new DefenseBlock.Kind[]{DefenseBlock.Kind.SAWMILL, DefenseBlock.Kind.QUARRY, DefenseBlock.Kind.MINE,
                DefenseBlock.Kind.MARKET}) eco += KingdomDefenses.countAndLevels(h.buildingOwner(), k)[0];
        return Math.max(0, gain - red + eco * cfg().economyThreatPerDay);
    }

    private static UUID idOf(ThreatData.Site s) {
        try { return UUID.fromString(s.id.substring(s.id.indexOf(':') + 1)); } catch (Exception e) { return null; }
    }

    /** Membres connectés concernés par un lieu (foyer établi : membres ; foyer léger : le joueur du lit). */
    public static List<ServerPlayer> membersOnline(MinecraftServer srv, ThreatData.Site s) {
        List<ServerPlayer> out = new ArrayList<>();
        UUID id = idOf(s);
        if ("hearth_light".equals(s.type)) {
            ServerPlayer p = id == null ? null : srv.getPlayerList().getPlayer(id);
            if (p != null) out.add(p);
            return out;
        }
        Hearth h = byId(srv, id);
        if (h == null) return out;
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) if (h.isMember(p.getUUID())) out.add(p);
        return out;
    }

    /** Ce lieu (foyer) concerne-t-il ce joueur (Carnet) ? */
    public static boolean concerns(ServerPlayer p, ThreatData.Site s) {
        UUID id = idOf(s);
        if ("hearth_light".equals(s.type)) return p.getUUID().equals(id);
        Hearth h = byId(p.getServer(), id);
        return h != null && h.isMember(p.getUUID());
    }

    // ─── Foyer léger (le lit) ───

    private static String lightId(UUID player) { return "bed:" + player; }

    private static void removeLight(MinecraftServer srv, UUID player) { ThreatService.remove(srv, lightId(player)); }

    /** Une fois par seconde et par joueur : le foyer léger suit son point de réapparition. */
    private static void watchLight(ServerPlayer p) {
        MinecraftServer srv = p.getServer();
        BlockPos bed = p.getRespawnPosition();
        if (!cfg().enabled || !cfg().lightHearths || bed == null || !ThreatService.enabled()) { removeLight(srv, p.getUUID()); return; }
        String dim = p.getRespawnDimension().location().toString();
        int rr = cfg().lightReplaceRadius;
        for (Hearth h : data(srv).hearths.values()) {
            if (h.isMember(p.getUUID()) && h.dim.equals(dim) && h.core.distSqr(bed) <= (double) rr * rr) { removeLight(srv, p.getUUID()); return; }
        }
        ThreatData.Site s = ThreatService.site(srv, lightId(p.getUUID()));
        if (s == null) {
            ThreatService.upsert(srv, lightId(p.getUUID()), "hearth_light", dim, bed, p.getGameProfile().getName());
        } else if (!s.dim.equals(dim) || s.pos.distSqr(bed) > 16) {
            // Nouveau lit : le foyer léger déménage, sa menace est gardée à moitié
            s.threat *= 0.5;
            s.rumorDay = -1;
            s.windowEnd = -1;
            s.pending = false;
            ThreatService.upsert(srv, s.id, "hearth_light", dim, bed, p.getGameProfile().getName());
        }
    }

    // ─── Boucle ───

    public static void tick(MinecraftServer srv) {
        if (!cfg().enabled || srv.getPlayerList().getPlayerCount() == 0) return;
        long now = srv.getTickCount();
        HearthData d = data(srv);
        if (!adopted) adoptAll(srv);
        UUID assault = InvasionManager.activeHearth();
        for (Hearth h : d.hearths.values()) {
            ServerLevel l = level(srv, h);
            if (l == null) continue;
            boolean fight = h.id.equals(assault);
            if (!fight && h.villageBell != null) {   // village protégé : ses défenses tirent sur les envahisseurs du village
                BlockPos vc = InvasionManager.activeVillageCenter(l);
                fight = vc != null && vc.distSqr(h.villageBell) <= 96 * 96;
            }
            if (fight || cfg().defensesOutsideAssault)
                KingdomDefenses.tickHearth(l, h.buildingOwner(), now, h.core, radius(h), cfg().level(h.level).garrison);
        }
        if (now % 20 != 0) return;
        KingdomDefenses.sweepBannerAura(srv);   // 6c : aura de la Bannière de garnison
        if (now % 100 == 0) for (Hearth h : d.hearths.values()) { applyCaps(h); produce(srv, h); }   // 6c : production du jour
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            watchLight(p);
            // 2.3 — panneau de la réserve quand un membre est dans la zone de son foyer
            if (com.wavesurvivor.horde.kingdom.KingdomTreasury.active()) continue;
            Hearth here = at(p.level(), p.blockPosition());
            if (here != null && here.isMember(p.getUUID()))
                com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                        new com.wavesurvivor.network.HearthHudPacket(here.name, here.reserve.toArray(), reserveCap(here)));
        }
        for (Hearth h : d.hearths.values()) if (h.showZone) drawZone(srv, h);
    }

    /** Contour de la zone en particules (pour les membres proches). */
    private static void drawZone(MinecraftServer srv, Hearth h) {
        ServerLevel l = level(srv, h);
        if (l == null) return;
        int r = radius(h);
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer p : l.players()) if (h.isMember(p.getUUID()) && p.blockPosition().distSqr(h.core) <= (double) (r + 48) * (r + 48)) viewers.add(p);
        if (viewers.isEmpty()) return;
        int n = Math.max(32, r * 3);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            int x = h.core.getX() + (int) Math.round(Math.cos(a) * r), z = h.core.getZ() + (int) Math.round(Math.sin(a) * r);
            int y = l.isLoaded(new BlockPos(x, 0, z)) ? l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) : h.core.getY();
            for (ServerPlayer p : viewers) l.sendParticles(p, ZONE, true, x + 0.5, y + 0.3, z + 0.5, 1, 0, 0.2, 0, 0);
        }
    }

    // ─── Village protégé : part des échanges ───

    public static void onTrade(ServerPlayer p, net.minecraft.world.entity.npc.AbstractVillager v, net.minecraft.world.item.trading.MerchantOffer offer) {
        if (!cfg().enabled || p.getServer() == null) return;
        int em = 0;
        if (offer.getCostA().is(net.minecraft.world.item.Items.EMERALD)) em += offer.getCostA().getCount();
        if (offer.getCostB().is(net.minecraft.world.item.Items.EMERALD)) em += offer.getCostB().getCount();
        if (em <= 0) return;
        String dim = dimOf(v.level());
        for (Hearth h : data(p.getServer()).hearths.values()) {
            if (h.villageBell == null || !h.dim.equals(dim) || h.villageBell.distSqr(v.blockPosition()) > 64 * 64) continue;
            h.tradeFrac += em * cfg().villageTradeSharePct / 100.0;
            int whole = (int) Math.floor(h.tradeFrac);
            if (whole > 0) {
                h.tradeFrac -= whole;
                h.reserve.add(Res.MONEY, whole);
                refresh(p.getServer(), h);
            }
            data(p.getServer()).setDirty();
            return;
        }
    }

    // ─── Écran du Cœur ───

    /** Clic droit sur le Cœur. */
    public static void open(ServerPlayer p, BlockPos core) {
        Hearth h = coreAt(p.level(), core);
        if (h == null) return;
        if (!h.isMember(p.getUUID())) { p.displayClientMessage(Component.literal(WSLang.t("hearth.not_member")), true); return; }
        OPEN.put(p.getUUID(), h.id);
        send(p, h, true);
    }

    public static void closed(ServerPlayer p) { OPEN.remove(p.getUUID()); }

    /** Écrans ouverts sur ce foyer : rafraîchis. */
    public static void refresh(MinecraftServer srv, Hearth h) {
        for (var e : new ArrayList<>(OPEN.entrySet())) {
            if (!e.getValue().equals(h.id)) continue;
            ServerPlayer p = srv.getPlayerList().getPlayer(e.getKey());
            if (p == null) { OPEN.remove(e.getKey()); continue; }
            send(p, h, false);
        }
    }

    private static void send(ServerPlayer p, Hearth h, boolean open) {
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.HearthPackets.Sync(snapshot(p, h), open));
    }

    private static ListTag costTag(List<KingdomCosts.Cost> l, Hearth h) {
        ListTag out = new ListTag();
        for (KingdomCosts.Cost c : l) {
            CompoundTag t = new CompoundTag();
            t.putInt("r", c.res().ordinal());
            t.putInt("n", c.count());
            t.putInt("have", h.reserve.get(c.res()));
            out.add(t);
        }
        return out;
    }

    /** Tout ce que l'écran affiche. */
    private static CompoundTag snapshot(ServerPlayer p, Hearth h) {
        MinecraftServer srv = p.getServer();
        HearthConfig c = cfg();
        long day = ThreatService.day(srv);
        CompoundTag t = new CompoundTag();
        t.putUUID("id", h.id);
        t.putString("name", h.name);
        t.putString("owner", h.ownerName);
        t.putBoolean("isOwner", p.getUUID().equals(h.owner));
        ListTag gs = new ListTag();
        h.guests.forEach((u, n) -> {
            CompoundTag g = new CompoundTag();
            g.putUUID("id", u);
            g.putString("name", n);
            gs.add(g);
        });
        t.put("guests", gs);
        t.putInt("level", h.level);
        t.putInt("maxLevel", c.maxLevel());
        t.putInt("xp", h.xp);
        t.putInt("radius", radius(h));
        t.putLong("core", h.core.asLong());
        t.putFloat("coreHp", h.coreHp < 0 ? coreMaxHp(h) : h.coreHp);
        t.putFloat("coreMax", coreMaxHp(h));
        int[] s = slots(h);
        t.putIntArray("slots", s);
        t.putInt("garrison", c.level(h.level).garrison);
        t.putIntArray("reserve", h.reserve.toArray());
        t.putInt("cap", reserveCap(h));
        // 6c : production par jour, Marché
        ListTag prod = new ListTag();
        for (int[] pr : production(h)) {
            CompoundTag e = new CompoundTag();
            e.putIntArray("v", pr);   // ressource, quantité, type de bâtiment
            prod.add(e);
        }
        t.put("production", prod);
        int[] mk = KingdomDefenses.countAndLevels(h.buildingOwner(), DefenseBlock.Kind.MARKET);
        if (mk[0] > 0) {
            t.putInt("market", mk[1]);
            t.putDouble("marketRate", marketRate(h));
            var mdef = KingdomDefenses.firstOf(h.buildingOwner(), DefenseBlock.Kind.MARKET);
            if (mdef != null) t.putString("marketVar", mdef.variant());
            t.put("offers", offersTag(srv, h));
        }
        if (!h.altarBlessing.isEmpty()) t.putString("altar", h.altarBlessing);
        if (h.level < c.maxLevel()) {
            HearthConfig.Level nx = c.level(h.level + 1);
            t.putInt("nextXp", nx.xp);
            t.put("nextCost", costTag(HearthConfig.costOf(nx), h));
            t.putIntArray("next", new int[]{nx.radius, nx.defenses, nx.garrison});
        }
        // Menace
        ThreatData.Site site = ThreatService.site(srv, h.siteId());
        if (site != null) {
            t.putInt("threat", (int) Math.round(site.threat));
            double[] g = ThreatService.dailyGain(srv, site);
            t.putDouble("gainBase", g[0]);
            t.putDouble("gain", g[1]);
            t.putInt("rumor", site.rumorDay >= 0 ? (int) Math.max(0, site.windowEnd - day) : -1);
            t.putBoolean("pending", site.pending);
        }
        t.putInt("truceLeft", h.truceUntil >= day ? (int) (h.truceUntil - day + 1) : 0);
        t.putInt("truceReadyIn", h.truceReady > day ? (int) (h.truceReady - day) : 0);
        t.putBoolean("onlyIfOnline", h.onlyIfOnline);
        t.putBoolean("nightOnly", h.nightOnly);
        t.putBoolean("showZone", h.showZone);
        t.putBoolean("autoRearm", h.autoRearm);
        t.putBoolean("pillaged", h.pillaged);
        t.putInt("difficulty", h.difficulty);
        // 6b — Tour de guet : composition révélée, entrées exactes (niveau 3)
        int watch = KingdomDefenses.watchtowerLevel(h.buildingOwner());
        t.putInt("watch", watch);
        if (watch > 0 && site != null && !site.pendingHorde.isEmpty()) t.putString("reveal", site.pendingHorde);
        ListTag pe = new ListTag();
        for (long v : h.plannedEntries) {
            CompoundTag e = new CompoundTag();
            BlockPos ep = BlockPos.of(v);
            e.putInt("x", ep.getX() - h.core.getX());
            e.putInt("z", ep.getZ() - h.core.getZ());
            pe.add(e);
        }
        t.put("entries", pe);
        t.putInt("waves", cfg().wavesFor(h.level));
        t.putBoolean("assault", h.id.equals(InvasionManager.activeHearth()));
        t.putInt("repairCost", repairChunkCost(h));
        if (h.villageBell != null) {
            ThreatData.Site v = ThreatService.villageNear(ThreatService.data(srv), h.dim, h.villageBell, 64);
            t.putString("village", v != null ? ThreatService.name(v) : WSLang.t("hearth.village_unknown"));
        }
        // Défenses (plan) et boutique
        ListTag ds = new ListTag();
        for (KingdomDefenses.HearthDef d : KingdomDefenses.hearthDefs(h.buildingOwner())) {
            CompoundTag e = new CompoundTag();
            e.putInt("x", d.pos().getX() - h.core.getX());
            e.putInt("z", d.pos().getZ() - h.core.getZ());
            e.putInt("kind", d.kind().ordinal());
            e.putInt("level", d.level());
            e.putString("variant", d.variant());
            e.putFloat("hp", defenseHp(h, d.pos(), d.kind(), d.level()));
            e.putFloat("max", defenseMaxHp(d.kind(), d.level()));
            ds.add(e);
        }
        t.put("defs", ds);
        ListTag gl = new ListTag();
        int alive = 0;
        for (KingdomDefenses.HearthBarracks b : KingdomDefenses.hearthBarracks(h.buildingOwner())) {
            CompoundTag e = new CompoundTag();
            e.putInt("x", b.pos().getX());
            e.putInt("y", b.pos().getY());
            e.putInt("z", b.pos().getZ());
            e.putInt("level", b.level());
            e.putString("variant", b.variant());
            e.putString("order", b.order());
            e.putInt("soldiers", b.soldiers());
            alive += b.soldiers();
            gl.add(e);
        }
        t.put("barracks", gl);
        t.putInt("soldiers", alive);
        t.putInt("journal", h.journal.size());
        t.putString("damageMode", cfg().damageMode == null ? "restore" : cfg().damageMode);
        t.putBoolean("ftb", HearthData.TEAM != null);
        double m = BuildingCatalog.hearthMultiplier();
        ListTag shop = new ListTag();
        for (DefenseBlock.Kind k : DefenseBlock.Kind.values()) {
            CompoundTag e = new CompoundTag();
            e.putInt("kind", k.ordinal());
            e.put("cost", costTag(KingdomCosts.cost(KingdomCosts.id(k), m), h));
            String why = defenseRefusal(h, k);
            if (why != null) e.putString("locked", why);
            shop.add(e);
        }
        t.put("shop", shop);
        // Dépôts possibles depuis l'inventaire du joueur
        Map<String, int[]> dep = new LinkedHashMap<>();
        for (ItemStack st : p.getInventory().items) {
            HearthConfig.Deposit r = rule(st);
            if (r == null) continue;
            String id = String.valueOf(ForgeRegistries.ITEMS.getKey(st.getItem()));
            int[] v = dep.computeIfAbsent(id, k -> new int[]{0, BuildingCatalog.res(r.res).ordinal(), r.amount, Math.max(1, r.per)});
            v[0] += st.getCount();
        }
        ListTag dl = new ListTag();
        dep.forEach((id, v) -> {
            CompoundTag e = new CompoundTag();
            e.putString("item", id);
            e.putIntArray("v", v);
            dl.add(e);
        });
        t.put("deposit", dl);
        t.putDouble("withdrawLoss", withdrawLoss(h));
        ListTag hs = new ListTag();
        for (HearthData.Assault a : h.history) {
            CompoundTag e = new CompoundTag();
            e.putBoolean("won", a.won());
            e.putString("invasion", a.invasion());
            e.putInt("waves", a.waves());
            e.putString("result", a.result());
            hs.add(e);
        }
        t.put("history", hs);
        return t;
    }

    // ─── Actions de l'écran ───

    public static void action(ServerPlayer p, UUID id, String action, String arg, int n) {
        MinecraftServer srv = p.getServer();
        Hearth h = byId(srv, id);
        if (h == null || !h.isMember(p.getUUID()) || !h.dim.equals(dimOf(p.level()))) return;
        int r = radius(h) + 16;
        if (p.blockPosition().distSqr(h.core) > (double) r * r) return;
        boolean owner = p.getUUID().equals(h.owner);
        long day = ThreatService.day(srv);
        HearthConfig c = cfg();
        switch (action) {
            case "deposit" -> deposit(p, h, arg == null || arg.isEmpty() ? "*" : arg);
            case "withdraw" -> {
                try { withdraw(p, h, Res.values()[Integer.parseInt(arg)], Math.max(1, n)); } catch (Exception ignored) { }
            }
            case "buy" -> {
                DefenseBlock.Kind k;
                try { k = DefenseBlock.Kind.values()[Integer.parseInt(arg)]; } catch (Exception e) { return; }
                String why = defenseRefusal(h, k);
                if (why != null) {
                    int[] s = slots(h);
                    p.displayClientMessage(Component.literal(WSLang.t(why, s[1], s[3])), true);
                    break;
                }
                if (!pay(p, h, KingdomCosts.cost(KingdomCosts.id(k), BuildingCatalog.hearthMultiplier()))) break;
                ItemStack it = itemFor(k);
                String name = it.getHoverName().getString();
                if (!p.getInventory().add(it)) p.drop(it, false);
                p.displayClientMessage(Component.literal(WSLang.t("hearth.bought", name)), true);
            }
            case "upgrade" -> {
                if (h.level >= c.maxLevel()) break;
                HearthConfig.Level nx = c.level(h.level + 1);
                if (h.xp < nx.xp && !p.isCreative()) { p.displayClientMessage(Component.literal(WSLang.t("hearth.need_xp", nx.xp)), true); break; }
                for (Hearth o : data(srv).hearths.values()) {
                    if (o != h && o.dim.equals(h.dim) && Math.sqrt(o.core.distSqr(h.core)) < radius(o) + nx.radius) {
                        p.displayClientMessage(Component.literal(WSLang.t("hearth.err.overlap")), true);
                        return;
                    }
                }
                if (!pay(p, h, HearthConfig.costOf(nx))) break;
                h.level++;
                h.coreHp = coreMaxHp(h);
                if (p.level() instanceof ServerLevel sl) {
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING, h.core.getX() + 0.5, h.core.getY() + 1.2, h.core.getZ() + 0.5, 40, 0.5, 0.6, 0.5, 0.3);
                    sl.playSound(null, h.core, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 1f, 1f);
                }
                for (ServerPlayer m : srv.getPlayerList().getPlayers())
                    if (h.isMember(m.getUUID())) m.sendSystemMessage(Component.literal(WSLang.t("hearth.leveled", h.name, h.level, radius(h))));
            }
            case "truce" -> {
                if (h.truceUntil >= day) break;
                if (h.truceReady > day) { p.displayClientMessage(Component.literal(WSLang.t("hearth.truce_wait", h.truceReady - day)), true); break; }
                h.truceUntil = day + Math.max(1, c.truceDays) - 1;
                h.truceReady = day + Math.max(c.truceDays, c.truceCooldownDays);
                for (ServerPlayer m : srv.getPlayerList().getPlayers())
                    if (h.isMember(m.getUUID())) m.sendSystemMessage(Component.literal(WSLang.t("hearth.truce_on", h.name, c.truceDays)));
            }
            case "repair_all" -> repairAll(p, h);
            case "difficulty" -> {
                if (InvasionManager.activeHearth() != null && InvasionManager.activeHearth().equals(h.id)) break;
                h.difficulty = (h.difficulty + 1) % 3;
            }
            case "letter" -> { offerLetter(p, h.core); return; }
            case "trade" -> trade(p, h, arg, n);   // 6c : Marché
            case "vtrade" -> villagerTrade(p, h, n);   // 6d : offre du jour (tables d'échange des villageois)
            case "order" -> {   // onglet Garnison : « x,y,z » + n = ordre (0 tenir, 1 Cœur, 2 patrouille, 3 suivre)
                try {
                    String[] xyz = arg.split(",");
                    BlockPos bp = new BlockPos(Integer.parseInt(xyz[0]), Integer.parseInt(xyz[1]), Integer.parseInt(xyz[2]));
                    String[] orders = {"hold", "monolith", "patrol", "follow"};
                    KingdomDefenses.hearthOrder(p, h.buildingOwner(), bp, orders[Math.max(0, Math.min(3, n))]);
                } catch (Exception ignored) { }
            }
            case "rename" -> {
                if (!owner || arg == null) break;
                String nm = arg.strip();
                if (nm.isEmpty() || nm.length() > 32) break;
                h.name = nm;
                ThreatService.upsert(srv, h.siteId(), "hearth", h.dim, h.core, h.name);
            }
            case "guest_add" -> {
                if (!owner || arg == null || arg.isBlank()) break;
                ServerPlayer on = srv.getPlayerList().getPlayerByName(arg.strip());
                UUID gid = null;
                String gname = arg.strip();
                if (on != null) { gid = on.getUUID(); gname = on.getGameProfile().getName(); }
                else if (srv.getProfileCache() != null) {
                    var prof = srv.getProfileCache().get(gname);
                    if (prof.isPresent()) { gid = prof.get().getId(); gname = prof.get().getName(); }
                }
                if (gid == null) { p.displayClientMessage(Component.literal(WSLang.t("hearth.guest_unknown", arg.strip())), true); break; }
                if (gid.equals(h.owner)) break;
                h.guests.put(gid, gname);
                if (on != null) on.sendSystemMessage(Component.literal(WSLang.t("hearth.guest_added_you", h.name, h.ownerName)));
            }
            case "guest_remove" -> {
                if (!owner) break;
                try { h.guests.remove(UUID.fromString(arg)); } catch (Exception ignored) { }
            }
            case "toggle" -> {
                switch (arg == null ? "" : arg) {
                    case "onlyIfOnline" -> h.onlyIfOnline = !h.onlyIfOnline;
                    case "nightOnly" -> h.nightOnly = !h.nightOnly;
                    case "showZone" -> h.showZone = !h.showZone;
                    case "autoRearm" -> h.autoRearm = !h.autoRearm;
                    default -> { }
                }
            }
            case "close" -> { closed(p); return; }
            default -> { return; }
        }
        changed(srv, h);
    }

    // ─── Commandes (tests) ───

    /** Foyer le plus proche du joueur (dans son monde). */
    public static Hearth nearest(ServerPlayer p) {
        Hearth best = null;
        double bd = Double.MAX_VALUE;
        String dim = dimOf(p.level());
        for (Hearth h : data(p.getServer()).hearths.values()) {
            if (!h.dim.equals(dim)) continue;
            double d = h.core.distSqr(p.blockPosition());
            if (d < bd) { bd = d; best = h; }
        }
        return best;
    }

    public static List<String> describe(MinecraftServer srv) {
        List<String> out = new ArrayList<>();
        for (Hearth h : data(srv).hearths.values()) {
            ThreatData.Site s = ThreatService.site(srv, h.siteId());
            int[] sl = slots(h);
            out.add(WSLang.t("hearth.cmd.line", h.name, h.ownerName, h.core.toShortString(), h.dim, h.level, h.xp,
                    s == null ? 0 : Math.round(s.threat), sl[0], sl[1], h.guests.size()));
        }
        return out;
    }

    public static void addXp(MinecraftServer srv, Hearth h, int xp) {
        h.xp = Math.max(0, h.xp + xp);
        changed(srv, h);
    }
}
