package com.wavesurvivor.horde.kingdom;

import com.wavesurvivor.altar.AltarDefense;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.horde.spawn.MobRegistry;
import com.wavesurvivor.horde.kingdom.vocation.Voc;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * MODE KINGDOM — étape 4a : comportement des DÉFENSES.
 *  - TOUR D'ARCHERS : 1 flèche/s sur le monstre de horde le plus proche (24 blocs) ; niv.2 flèches enflammées ; niv.3 tir double.
 *  - TOUR DE MAGE : toutes les 2 s, Lenteur II sur les monstres (10 blocs) ; niv.2 rayon 14 ; niv.3 + Faiblesse.
 *  - SANCTUAIRE : soigne le Monolithe de 2 PV/s ; niv.2 4 PV/s ; niv.3 + Régénération aux joueurs proches (8 blocs).
 * Achat : boutique du Monolithe (monnaie de la horde). Amélioration : clic droit sur la défense avec la monnaie.
 * Les défenses ne visent QUE les monstres de la horde.
 */
public final class KingdomDefenses {

    private static final class Def {
        final BlockPos pos;
        final DefenseBlock.Kind kind;
        int level = 1;
        /** Spécialisation choisie au niveau 3 (« » tant qu'il n'y en a pas). */
        String variant = "";
        /** Baraquement : soldats en vie, prochaine apparition, remplissage initial terminé. */
        final List<UUID> soldiers = new ArrayList<>();
        /** Blocs de collision invisibles (corps physique de la défense). */
        final List<BlockPos> colliders = new ArrayList<>();
        long nextSpawn = 0;
        boolean filled = false;
        /** Fondations ou accès perdus : tick du début de l'instabilité (−1 = stable). */
        long unstableAt = -1;
        /** Baraquement : ordre des soldats (« hold » tenir la position, « monolith », « patrol », « follow » Commandant). */
        String order = "hold";
        /** Ordre « Suivez-moi » : le Commandant à escorter. */
        UUID follow = null;
        /** Ressources dépensées pour cette défense (achat + améliorations), pour le remboursement au démontage. */
        final java.util.EnumMap<KingdomTreasury.Res, Integer> spent = new java.util.EnumMap<>(KingdomTreasury.Res.class);
        /** 2.3 — Propriétaire (royaume ou Foyer) et dimension : la fin du Kingdom ne retire que les siennes. */
        final com.wavesurvivor.horde.build.BuildingOwner owner;
        final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim;

        Def(BlockPos pos, DefenseBlock.Kind kind) {
            this(pos, kind, com.wavesurvivor.horde.build.BuildingOwner.KINGDOM, KingdomDefenses.level == null ? null : KingdomDefenses.level.dimension());
        }

        Def(BlockPos pos, DefenseBlock.Kind kind, com.wavesurvivor.horde.build.BuildingOwner owner,
            net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim) {
            this.pos = pos;
            this.kind = kind;
            this.owner = owner == null ? com.wavesurvivor.horde.build.BuildingOwner.KINGDOM : owner;
            this.dim = dim;
        }

        DefKey key() { return new DefKey(dim, pos); }
    }

    /** 2.3 — Clé d'une défense : dimension + position (deux Foyers peuvent avoir une tour aux mêmes coordonnées dans deux mondes). */
    private record DefKey(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim, BlockPos pos) {}

    /** Clé d'une position dans le monde du royaume (tous les appels historiques du Kingdom). */
    private static DefKey key(BlockPos pos) {
        return new DefKey(level == null ? null : level.dimension(), pos);
    }

    /**
     * Défenses du royaume uniquement (les bâtiments des Foyers ont leur propre vie). Pendant le tour des défenses d'un foyer
     * ({@link #CTX} posé), ce sont les défenses de CE foyer dans ce monde : tous les comportements (soins du sanctuaire, tri
     * des Glaneurs…) restent ainsi limités au foyer, sans toucher au code du Kingdom.
     */
    private static java.util.Collection<Def> kdefs() {
        if (CTX != null) {
            final var dim = level == null ? null : level.dimension();
            return DEFS.values().stream().filter(o -> CTX.equals(o.owner) && java.util.Objects.equals(o.dim, dim)).toList();
        }
        for (Def d : DEFS.values()) {
            if (!d.owner.isKingdom()) return DEFS.values().stream().filter(o -> o.owner.isKingdom()).toList();
        }
        return DEFS.values();
    }

    // 2.3 — Tous les prix viennent du catalogue des bâtiments (buildings.json) : voir KingdomCosts.
    /** Prix d'achat d'une défense, par indice de {@link DefenseBlock.Kind} (ARCHER, MAGE, SHRINE, BARRACKS, COLLECTOR, WORKSHOP). */
    public static int buyPrice(int i) { return KingdomCosts.buyPrice(DefenseBlock.Kind.values()[i]); }
    /** Brasier des Offrandes : 40 ◆ + 20 Bois + 20 Pierre du trésor (valeurs livrées). */
    public static int brazierCost() { return KingdomCosts.price("offering_brazier"); }
    public static int brazierWood() { return KingdomCosts.amount("offering_brazier", KingdomTreasury.Res.WOOD); }
    public static int brazierStone() { return KingdomCosts.amount("offering_brazier", KingdomTreasury.Res.STONE); }
    private static final int[] UPGRADE = {0, 48, 64};

    private static final Map<DefKey, Def> DEFS = new HashMap<>();
    /** « Tout réparer » : tick du 1er clic (devis annoncé), par joueur. */
    private static final Map<UUID, Long> REPAIR_CONFIRM = new HashMap<>();

    // ─── Fondations et accès : pas de tour sur le vide, sur un pilier ou hors d'atteinte ───

    /**
     * Problème de terrain pour une défense posée en {@code pos}, ou null si tout va bien :
     *  - « instable » : un bloc sous l'emprise n'est pas solide (vide, liquide, feuillage…) ;
     *  - « inaccessible » : moins de {@code minAccess} cases autour de l'emprise où un monstre peut se tenir
     *    (sol solide au même niveau à ±1 bloc, 2 blocs d'air au-dessus).
     */
    public static String foundationProblem(net.minecraft.world.level.BlockGetter lvl, DefenseBlock.Kind kind, BlockPos pos, int minAccess) {
        java.util.Set<BlockPos> foot = new java.util.HashSet<>();
        foot.add(pos);
        for (BlockPos c : colliderPositions(kind, pos)) if (c.getY() == pos.getY()) foot.add(c);
        for (BlockPos f : foot) {
            BlockPos b = f.below();
            var s = lvl.getBlockState(b);
            if (s.getCollisionShape(lvl, b).isEmpty() || !s.getFluidState().isEmpty() || s.is(net.minecraft.tags.BlockTags.LEAVES)
                    || s.getBlock() instanceof DefenseBlock || s.getBlock() instanceof ColliderBlock) {
                return "kingdom.tower.unstable";
            }
        }
        java.util.Set<Long> access = new java.util.HashSet<>();
        for (BlockPos f : foot) {
            for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                BlockPos n = f.relative(dir);
                if (foot.contains(n)) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    if (standable(lvl, n.above(dy))) { access.add(BlockPos.asLong(n.getX(), 0, n.getZ())); break; }
                }
            }
        }
        return access.size() < minAccess ? "kingdom.tower.unreachable" : null;
    }

    /** Un monstre peut-il se tenir debout ici (sol solide, 2 blocs libres) ? */
    private static boolean standable(net.minecraft.world.level.BlockGetter lvl, BlockPos s) {
        BlockPos b = s.below();
        var bs = lvl.getBlockState(b);
        return !bs.getCollisionShape(lvl, b).isEmpty() && bs.getFluidState().isEmpty()
                && lvl.getBlockState(s).getCollisionShape(lvl, s).isEmpty() && lvl.getFluidState(s).isEmpty()
                && lvl.getBlockState(s.above()).getCollisionShape(lvl, s.above()).isEmpty();
    }

    /**
     * Surveillance (toutes les 2 s, chaque seconde une fois instable) : fondations creusées ou plus aucun accès →
     * la tour tremble 5 s (poussière, craquements, avertissement), puis s'effondre si rien n'est réparé.
     * @return vrai si la défense s'est effondrée
     */
    private static boolean checkStability(Def d, long now) {
        String why = foundationProblem(level, d.kind, d.pos, 1);
        if (why == null) {
            d.unstableAt = -1;
            return false;
        }
        double cx = d.pos.getX() + 0.5, cz = d.pos.getZ() + 0.5;
        if (d.unstableAt < 0) {
            d.unstableAt = now;
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(d.pos).inflate(32))) {
                p.displayClientMessage(WSLang.c("kingdom.tower.collapsing"), true);
            }
        }
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.FALLING_DUST,
                net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState()), cx, d.pos.getY() + 3, cz, 20, 1.0, 2.0, 1.0, 0);
        level.playSound(null, d.pos, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.9f, 0.5f);
        if (now - d.unstableAt < 100) return false;
        // Effondrement : la défense tombe comme détruite par un monstre
        level.sendParticles(ParticleTypes.EXPLOSION, cx, d.pos.getY() + 1, cz, 3, 0.8, 0.8, 0.8, 0);
        level.playSound(null, d.pos, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 0.8f, 0.7f);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(d.pos).inflate(32))) {
            p.displayClientMessage(WSLang.c("kingdom.tower.collapsed"), true);
        }
        level.destroyBlock(d.pos, false);
        return true;
    }

    /** Sanctuaire « Rempart » à 16 blocs ou moins : les défenses et murs proches subissent −20 % de dégâts. */
    public static boolean bulwarkNear(BlockPos p) {
        for (Def d : kdefs()) {
            if (d.kind == DefenseBlock.Kind.SHRINE && "bulwark".equals(d.variant) && d.pos.distSqr(p) <= 16 * 16) return true;
        }
        return false;
    }

    /** Carte du royaume : chaque défense posée (position, type). */
    public static void forEachDefense(java.util.function.BiConsumer<BlockPos, DefenseBlock.Kind> out) {
        for (Def d : kdefs()) out.accept(d.pos, d.kind);
    }

    /** Carte du royaume : positions des pièges posés. */
    public static java.util.List<BlockPos> trapPositions() {
        return new java.util.ArrayList<>(TRAPS);
    }
    private static ServerLevel level;

    private KingdomDefenses() {}

    /** Nombre maximum de tours d'archers : 4 au niveau 1 de la Mairie, +2 par niveau. */
    public static int archerLimit() {
        return 4 + 2 * Math.max(0, KingdomTownHall.tier() - 1) + (Voc.has(KingdomRoles.Role.BUILDER, "builder.ult.grand_works") ? 1 : 0); // ultime Grand chantier
    }

    /**
     * Monde des défenses = TOUJOURS le monde du royaume. Une construction posée ailleurs (ex : dans l'arène du boss final,
     * une autre dimension) ne doit jamais remplacer ce monde, sinon le nettoyage de fin de partie chercherait les tours
     * au mauvais endroit et les laisserait en place.
     */
    private static boolean bind(ServerLevel l) {
        ServerLevel home = KingdomManager.level();
        if (home != null && l != home) return false;
        level = l;
        return true;
    }

    static void register(ServerLevel l, BlockPos pos, DefenseBlock.Kind kind, net.minecraft.world.entity.LivingEntity placer) {
        if (!KingdomManager.isActive() || !bind(l)) return;
        // Limite de tours d'archers : 4 au niveau 1 de la Mairie (Monolithe), +2 par niveau (poses des joueurs uniquement, jamais à la reprise)
        if (hearthOnly(kind) && placer != null) {   // 6c : bâtiments réservés aux foyers
            if (placer instanceof ServerPlayer sp) sp.displayClientMessage(WSLang.c("build.lock.hearth_only"), true);
            l.destroyBlock(pos, true);
            return;
        }
        if (kind == DefenseBlock.Kind.ARCHER && placer != null) {
            int max = archerLimit();
            long have = kdefs().stream().filter(o -> o.kind == DefenseBlock.Kind.ARCHER).count();
            if (have >= max) {
                if (placer instanceof ServerPlayer sp) sp.displayClientMessage(WSLang.c("kingdom.archer_limit", max), true);
                l.destroyBlock(pos, true); // limite atteinte : la tour est rendue
                return;
            }
        }
        // Corps physique : il faut de la place (au-dessus de la tour, ou 3×3×3 pour le baraquement)
        List<BlockPos> cols = colliderPositions(kind, pos);
        for (BlockPos c : cols) {
            net.minecraft.world.level.block.state.BlockState s = l.getBlockState(c);
            if (!s.isAir() && !s.canBeReplaced()) {
                if (placer instanceof ServerPlayer sp) {
                    sp.displayClientMessage(WSLang.c(kind == DefenseBlock.Kind.BARRACKS ? "kingdom.barracks_space" : "kingdom.defense_space"), true);
                }
                l.destroyBlock(pos, true); // pas de place : la défense est rendue
                return;
            }
        }
        Def d = new Def(pos.immutable(), kind);
        DEFS.put(d.key(), d);
        for (BlockPos c : cols) {
            l.setBlock(c, com.wavesurvivor.registry.ModBlocks.KINGDOM_COLLIDER.get().defaultBlockState(), 3);
            COLLIDERS.put(c.immutable(), d.pos);
            d.colliders.add(c.immutable());
        }
        // Registre sauvegardé : retirés au prochain démarrage si la partie est interrompue
        KingdomLeftovers.track(l, d.pos);
        KingdomLeftovers.track(l, d.colliders);
        l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 25, 0.4, 0.5, 0.4, 0.2);
        l.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.6f, 1.3f);
    }

    // ─── 2.3 — FOYERS : défenses rattachées à un foyer (même moteur, contexte basculé pendant leur tour) ───

    /** Propriétaire dont on fait tourner les défenses (null = royaume). Le serveur n'a qu'un fil : bascule sûre. */
    private static com.wavesurvivor.horde.build.BuildingOwner CTX = null;
    /** Foyer en cours : son Cœur, son rayon, sa garnison maximale (soldats de toutes ses casernes). */
    private static BlockPos CTX_CENTER = null;
    private static int CTX_RADIUS = 16, CTX_SOLDIER_CAP = 0;

    private static BlockPos ctxCenter() { return CTX != null ? CTX_CENTER : KingdomManager.center(); }

    private static int ctxRadius() { return CTX != null ? CTX_RADIUS : KingdomClaim.radius(); }

    private static int ctxSoldiers() {
        int n = 0;
        for (Def d : kdefs()) n += d.soldiers.size();
        return n;
    }
    /** Blocs de collision des défenses de foyer : « dimension|position » → socle. */
    private static final Map<String, BlockPos> HEARTH_COLLIDERS = new HashMap<>();

    private static String ck(net.minecraft.world.level.Level l, BlockPos p) { return l.dimension().location() + "|" + p.asLong(); }

    /** Une défense de foyer telle qu'on la sauvegarde / l'affiche. */
    public record HearthDef(BlockPos pos, DefenseBlock.Kind kind, int level, String variant, String order) {}

    private static Def hearthDef(net.minecraft.world.level.Level l, BlockPos pos) {
        if (l == null) return null;
        Def d = DEFS.get(new DefKey(l.dimension(), pos));
        return d != null && !d.owner.isKingdom() ? d : null;
    }

    /** Exécute {@code r} dans le contexte d'un foyer (monde + propriétaire), puis rétablit celui du royaume. */
    private static void withCtx(ServerLevel l, com.wavesurvivor.horde.build.BuildingOwner o, Runnable r) {
        ServerLevel prevL = level;
        var prevO = CTX;
        level = l;
        CTX = o;
        try { r.run(); } finally { level = prevL; CTX = prevO; }
    }

    /** Défenses d'un foyer (tous mondes). */
    public static List<HearthDef> hearthDefs(com.wavesurvivor.horde.build.BuildingOwner owner) {
        List<HearthDef> out = new ArrayList<>();
        for (Def d : DEFS.values()) if (owner.equals(d.owner)) out.add(new HearthDef(d.pos, d.kind, d.level, d.variant, d.order));
        return out;
    }

    /** Défense de foyer à cette position (null sinon) : propriétaire. */
    public static com.wavesurvivor.horde.build.BuildingOwner hearthOwnerAt(net.minecraft.world.level.Level l, BlockPos pos) {
        Def d = hearthDef(l, pos);
        return d == null ? null : d.owner;
    }

    /** Pose d'une défense dans la zone d'un foyer : corps physique, rattachement. Faux si refusée (objet rendu). */
    public static boolean registerHearth(ServerLevel l, BlockPos pos, DefenseBlock.Kind kind, com.wavesurvivor.horde.build.BuildingOwner owner,
                                         net.minecraft.world.entity.LivingEntity placer) {
        List<BlockPos> cols = colliderPositions(kind, pos);
        for (BlockPos c : cols) {
            var s = l.getBlockState(c);
            if (!s.isAir() && !s.canBeReplaced()) {
                if (placer instanceof ServerPlayer sp) sp.displayClientMessage(WSLang.c("kingdom.defense_space"), true);
                l.destroyBlock(pos, true);
                return false;
            }
        }
        Def d = new Def(pos.immutable(), kind, owner, l.dimension());
        DEFS.put(d.key(), d);
        for (BlockPos c : cols) {
            l.setBlock(c, com.wavesurvivor.registry.ModBlocks.KINGDOM_COLLIDER.get().defaultBlockState(), 3);
            HEARTH_COLLIDERS.put(ck(l, c), d.pos);
            d.colliders.add(c.immutable());
        }
        l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 25, 0.4, 0.5, 0.4, 0.2);
        l.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.6f, 1.3f);
        return true;
    }

    /** Démarrage : remet en mémoire une défense de foyer sauvegardée (ses blocs sont déjà dans le monde). */
    public static void adoptHearth(ServerLevel l, HearthDef r, com.wavesurvivor.horde.build.BuildingOwner owner) {
        Def d = new Def(r.pos().immutable(), r.kind(), owner, l.dimension());
        d.level = Math.max(1, Math.min(3, r.level()));
        d.variant = r.variant() == null ? "" : r.variant();
        d.order = r.order() == null || r.order().isEmpty() ? "hold" : r.order();
        DEFS.put(d.key(), d);
        for (BlockPos c : colliderPositions(r.kind(), r.pos())) {
            HEARTH_COLLIDERS.put(ck(l, c), d.pos);
            d.colliders.add(c.immutable());
            // bâtiment posé avant un agrandissement de son emprise (infirmerie 3 × 3…) : les blocs de collision manquants sont complétés
            var s = l.getBlockState(c);
            if (!(s.getBlock() instanceof ColliderBlock) && (s.isAir() || s.canBeReplaced()))
                l.setBlock(c, com.wavesurvivor.registry.ModBlocks.KINGDOM_COLLIDER.get().defaultBlockState(), 3);
        }
    }

    /** Oublie (sans toucher au monde) toutes les défenses des foyers : arrêt du serveur. */
    public static void forgetAllHearths() {
        DEFS.values().removeIf(d -> !d.owner.isKingdom());
        HEARTH_COLLIDERS.clear();
    }

    /** Défense de foyer retirée (bloc cassé, démontée, effondrée) : corps physique retiré. */
    private static void unregisterHearth(net.minecraft.world.level.Level l, Def d) {
        DEFS.remove(d.key());
        removeCaster(l, d);
        for (UUID id : d.soldiers) {   // soldiers de la caserne renvoyés
            Entity e = l instanceof ServerLevel sl ? sl.getEntity(id) : null;
            if (e != null) e.discard();
        }
        d.soldiers.clear();
        for (BlockPos c : d.colliders) {
            HEARTH_COLLIDERS.remove(ck(l, c));
            if (l.getBlockState(c).getBlock() instanceof ColliderBlock) l.removeBlock(c, false);
        }
        if (l instanceof ServerLevel sl) com.wavesurvivor.horde.hearth.HearthService.defsChanged(sl.getServer(), d.owner);
    }

    /** Cœur retiré : toutes les défenses du foyer sont démontées (les objets ne tombent pas : remboursées par l'appelant). */
    public static void dismantleHearth(ServerLevel l, com.wavesurvivor.horde.build.BuildingOwner owner) {
        for (Def d : new ArrayList<>(DEFS.values())) {
            if (!owner.equals(d.owner) || !java.util.Objects.equals(d.dim, l.dimension())) continue;
            demolishing = true;
            try {
                if (l.getBlockState(d.pos).getBlock() instanceof DefenseBlock) l.removeBlock(d.pos, false);
            } finally { demolishing = false; }
            if (DEFS.containsKey(d.key())) unregisterHearth(l, d);
        }
    }

    /** Part du coût d'une défense de foyer (achat + améliorations, prix du foyer) : remboursement. */
    public static java.util.EnumMap<KingdomTreasury.Res, Integer> hearthRefund(DefenseBlock.Kind kind, int lvl, String variant, double share) {
        double m = com.wavesurvivor.horde.build.BuildingCatalog.hearthMultiplier();
        java.util.EnumMap<KingdomTreasury.Res, Integer> r = new java.util.EnumMap<>(KingdomTreasury.Res.class);
        String id = KingdomCosts.id(kind);
        for (KingdomCosts.Cost c : KingdomCosts.cost(id, m)) r.merge(c.res(), c.count(), Integer::sum);
        if (lvl >= 2) for (KingdomCosts.Cost c : KingdomCosts.upgrade(id, 0, m)) r.merge(c.res(), c.count(), Integer::sum);
        if (lvl >= 3 && variant != null && !variant.isEmpty()) for (KingdomCosts.Cost c : KingdomCosts.variantCost(kind, variant, m)) r.merge(c.res(), c.count(), Integer::sum);
        r.replaceAll((k, v) -> (int) (v * share));
        return r;
    }

    private static void setOrder(Def d, String arg, ServerPlayer p) {
        if (d.kind != DefenseBlock.Kind.BARRACKS || arg == null) return;
        switch (arg) {
            case "hold", "monolith", "patrol" -> { d.order = arg; d.follow = null; }
            case "follow" -> { d.order = "follow"; d.follow = p.getUUID(); }
            default -> { return; }
        }
        p.displayClientMessage(WSLang.c("hearth.order_set", WSLang.t("hearth.order." + d.order)), true);
    }

    /** Casernes d'un foyer (onglet Garnison) : position, niveau, spécialisation, ordre, soldats en vie. */
    public record HearthBarracks(BlockPos pos, int level, String variant, String order, int soldiers) {}

    public static List<HearthBarracks> hearthBarracks(com.wavesurvivor.horde.build.BuildingOwner owner) {
        List<HearthBarracks> out = new ArrayList<>();
        for (Def d : DEFS.values())
            if (owner.equals(d.owner) && d.kind == DefenseBlock.Kind.BARRACKS) out.add(new HearthBarracks(d.pos, d.level, d.variant, d.order, d.soldiers.size()));
        return out;
    }

    /** Onglet Garnison : ordre d'une caserne du foyer (membre, revalidé par l'appelant). */
    public static void hearthOrder(ServerPlayer p, com.wavesurvivor.horde.build.BuildingOwner owner, BlockPos pos, String order) {
        Def d = hearthDef(p.level(), pos);
        if (d != null && owner.equals(d.owner)) setOrder(d, order, p);
    }

    // ─── 2.3 (6b) — NOUVELLES DÉFENSES ───

    /** Bonus de portée d'une Tour de guet à 16 blocs ou moins : +10 / +15 / +20 % selon son niveau (la meilleure compte). */
    private static double rangeMult(Def d) {
        double best = 0;
        for (Def o : kdefs()) {
            if (o == d || o.kind != DefenseBlock.Kind.WATCHTOWER || o.pos.distSqr(d.pos) > 16 * 16) continue;
            best = Math.max(best, "hawkeye".equals(o.variant) ? 0.30 : o.level >= 3 ? 0.20 : o.level == 2 ? 0.15 : 0.10);   // Œil de faucon : +30 %
        }
        return 1.0 + best;
    }

    private static int byLevel(Def d, int a, int b, int c) { return d.level >= 3 ? c : d.level == 2 ? b : a; }

    /** Baliste : un carreau lourd qui TRAVERSE 3 / 4 / 6 ennemis ; dégâts 18 / 24 / 32 ; portée 40 / 44 / 48 ; toutes les 3 / 2,5 / 2 s. */
    private static void ballista(Def d, long now) {
        if (now < d.nextSpawn) return;
        double cx = d.pos.getX() + 1.0, cz = d.pos.getZ() + 1.0, top = d.pos.getY() + 2.2;
        List<Mob> ts = towerTargets(d.pos, cx, top, cz, byLevel(d, 40, 44, 48) * rangeMult(d), 1);
        if (ts.isEmpty()) return;
        d.nextSpawn = now + byLevel(d, 60, 50, 40);
        Mob t = ts.get(0);
        int dmg = byLevel(d, 18, 24, 32);
        Arrow a = new Arrow(level, cx, top, cz);
        double dx = t.getX() - cx, dy = t.getY(0.5) - top, dz = t.getZ() - cz;
        a.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.04, dz, 3.0f, 0.5f);
        a.setBaseDamage(dmg / 3.0);
        a.setPierceLevel((byte) byLevel(d, 3, 4, 6));
        a.pickup = AbstractArrow.Pickup.DISALLOWED;
        a.getPersistentData().putBoolean("ws_tower_arrow", true);
        if (!d.variant.isEmpty()) a.getPersistentData().putString("ws_tower_variant", d.variant);
        if ("flaming".equals(d.variant)) a.setSecondsOnFire(100);
        if ("chain".equals(d.variant)) a.getPersistentData().putFloat("ws_chain_dmg", dmg * 0.6f);
        if ("pierce".equals(d.variant)) a.getPersistentData().putFloat("ws_pierce_dmg", dmg * 0.5f);   // Perce-armure : +50 % sur boss / siège
        level.addFreshEntity(a);
        level.playSound(null, d.pos, SoundEvents.CROSSBOW_SHOOT, SoundSource.BLOCKS, 1.2f, 0.6f);
    }

    /**
     * Mortier : tir en cloche sur le groupe le plus dense, entre 12 et 36 blocs ; marque au sol 1 s avant l'impact ; dégâts de zone
     * 14 / 20 / 28 (rayon 3 / 3,5 / 4), toutes les 6 / 5 / 4 s ; aucun bloc cassé. Incendiaire : feu 4 s ; Mitraille : Lenteur II 3 s.
     */
    private static void mortar(Def d, long now) {
        if (now < d.nextSpawn) return;
        double max = 36 * rangeMult(d), min = 12;
        Vec3 c = new Vec3(d.pos.getX() + 1.0, d.pos.getY() + 1.0, d.pos.getZ() + 1.0);
        List<Mob> near = hordeMobsNear(d.pos, max);
        Mob best = null;
        int bestN = -1;
        for (Mob m : near) {
            double dd = m.position().subtract(c).horizontalDistance();
            if (dd < min) continue;
            int n = 0;
            for (Mob o : near) if (o.distanceToSqr(m) <= 9) n++;
            if (n > bestN) { bestN = n; best = m; }
        }
        if (best == null) return;
        d.nextSpawn = now + byLevel(d, 120, 100, 80);
        final ServerLevel l = level;
        final Vec3 at = best.position();
        final double rad = d.level >= 3 ? 4.0 : d.level == 2 ? 3.5 : 3.0;
        final float dmg = byLevel(d, 14, 20, 28);
        final String v = d.variant;
        var mark = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1f, 0.25f, 0.15f), 1.5f);
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            l.sendParticles(mark, at.x + Math.cos(a) * rad, at.y + 0.15, at.z + Math.sin(a) * rad, 1, 0, 0, 0, 0);
        }
        l.playSound(null, d.pos, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.BLOCKS, 1.2f, 0.5f);
        com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(l.getServer(), 20, () -> {
            l.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 3, rad / 3, 0.3, rad / 3, 0);
            if ("incendiary".equals(v)) l.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.2, at.z, 40, rad / 2, 0.1, rad / 2, 0.02);
            l.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.2f, 0.9f);
            for (Mob m : l.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(rad, 3, rad), TrapBlock::isHostile)) {
                if (m.position().distanceToSqr(at) > rad * rad) continue;
                m.invulnerableTime = 0;
                m.hurt(l.damageSources().explosion(null, null), dmg);
                if ("incendiary".equals(v)) m.setSecondsOnFire(4);
                if ("shrapnel".equals(v)) m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, true));
                if ("seismic".equals(v)) {   // Sismique : projeté en l'air, puis immobilisé 1 s
                    m.setDeltaMovement(m.getDeltaMovement().x, 0.55, m.getDeltaMovement().z);
                    m.hurtMarked = true;
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 9, false, true));
                }
            }
            if ("seismic".equals(v)) l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                    net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()), at.x, at.y + 0.2, at.z, 50, rad / 2, 0.2, rad / 2, 0.1);
        }, "mortar shell");
    }

    /**
     * Tour de flammes : cône de feu de 60°, portée 8 / 9 / 10, 3 dégâts toutes les 0,5 s + feu. Flamme bleue : dégâts magiques (les
     * monstres immunisés au feu en prennent la moitié) ; Fumée : Cécité 3 s.
     */
    /** Napalm : flaques de feu au sol laissées par chaque Tour de flammes {x, y, z, fin (ticks)}. */
    private static final Map<Def, List<double[]>> NAPALM = new java.util.WeakHashMap<>();

    private static void flame(Def d) {
        boolean lance = "lance".equals(d.variant), napalm = "napalm".equals(d.variant);
        double r = (7 + d.level + (lance ? 4 : 0)) * rangeMult(d);
        Vec3 c = new Vec3(d.pos.getX() + 1.0, d.pos.getY() + 2.4, d.pos.getZ() + 1.0);
        long gtN = level.getGameTime();
        List<double[]> pools = napalm ? NAPALM.computeIfAbsent(d, k -> new ArrayList<>()) : null;
        if (pools != null) {   // les flaques brûlent 3 s : 2 dégâts toutes les 0,5 s à 1,5 bloc
            pools.removeIf(z -> z[3] < gtN);
            for (double[] z : pools) {
                level.sendParticles(ParticleTypes.FLAME, z[0], z[1] + 0.1, z[2], 4, 0.6, 0.05, 0.6, 0.005);
                for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(z[0] - 1.5, z[1] - 1, z[2] - 1.5, z[0] + 1.5, z[1] + 2, z[2] + 1.5), TrapBlock::isHostile)) {
                    m.invulnerableTime = 0;
                    m.hurt(level.damageSources().inFire(), 2f);
                    m.setSecondsOnFire(3);
                }
            }
        }
        List<Mob> near = hordeMobsNear(d.pos, r);
        if (near.isEmpty()) return;
        if (pools != null && pools.size() < 4) {
            Mob f0 = near.get(0);
            boolean close = false;
            for (double[] z : pools) if (f0.distanceToSqr(z[0], z[1], z[2]) < 4) close = true;
            if (!close) pools.add(new double[]{f0.getX(), f0.getY(), f0.getZ(), gtN + 60});
        }
        Mob first = near.get(0);
        Vec3 dir = first.position().subtract(c).multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = new Vec3(1, 0, 0);
        dir = dir.normalize();
        boolean blue = "blue".equals(d.variant);
        double cos = Math.cos(Math.toRadians(lance ? 12 : 30));   // Lance-flammes : jet étroit
        for (Mob m : near) {
            Vec3 to = m.position().subtract(c).multiply(1, 0, 1);
            double len = to.length();
            if (len > r || (len > 0.8 && to.normalize().dot(dir) < cos)) continue;
            m.invulnerableTime = 0;
            if (blue) m.hurt(level.damageSources().magic(), m.fireImmune() ? 1.5f : 3f);
            else {
                m.hurt(level.damageSources().inFire(), lance ? 4.5f : 3f);
                m.setSecondsOnFire(3);
            }
        }
        var p = blue ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME;
        for (double i = 1; i <= r; i += 1.0) {
            Vec3 q = c.add(dir.scale(i)).add(0, -i * 0.12, 0);
            double sp = lance ? 0.06 : 0.18;
            level.sendParticles(p, q.x, q.y, q.z, 3, i * sp, 0.15, i * sp, 0.01);
        }
        if (level.random.nextInt(4) == 0) level.playSound(null, d.pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.4f, 0.7f);
    }

    /** Tour de guet : ne tire pas ; au niveau 2, les monstres à 32 blocs ou moins sont en surbrillance. */
    private static void watchtower(Def d) {
        if (d.level < 2) return;
        for (Mob m : hordeMobsNear(d.pos, 32 * rangeMult(d))) m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false));
    }

    /** Tour de guet du royaume ou d'un foyer (niveau, 0 = aucune). */
    public static int watchtowerLevel(com.wavesurvivor.horde.build.BuildingOwner owner) {
        int best = 0;
        for (Def d : DEFS.values()) if (owner.equals(d.owner) && d.kind == DefenseBlock.Kind.WATCHTOWER) best = Math.max(best, d.level);
        return best;
    }

    private static final Map<String, UUID> CASTERS = new HashMap<>();

    private static String ironsId(String v) {
        return switch (v == null ? "" : v) {
            case "lightning" -> "irons_spellbooks:lightning_bolt";
            case "icicle" -> "irons_spellbooks:icicle";
            default -> "irons_spellbooks:fireball";
        };
    }

    /** Lanceur invisible et intouchable au sommet d'une Tour arcanique (Iron's Spells a besoin d'une créature pour lancer). */
    private static net.minecraft.world.entity.LivingEntity arcaneCaster(Def d, double x, double y, double z) {
        String k = level.dimension().location() + "|" + d.pos.asLong();
        UUID id = CASTERS.get(k);
        if (id != null && level.getEntity(id) instanceof net.minecraft.world.entity.decoration.ArmorStand a && a.isAlive()) {
            if (a.distanceToSqr(x, y, z) > 0.01) a.moveTo(x, y, z);   // anciens lanceurs (dans la tour) : remontés
            return a;
        }
        for (net.minecraft.world.entity.decoration.ArmorStand a : level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new AABB(x - 1.5, y - 3.5, z - 1.5, x + 1.5, y + 1.5, z + 1.5), s -> s.getTags().contains("ws_arcane_caster"))) {
            CASTERS.put(k, a.getUUID());
            a.moveTo(x, y, z);
            return a;
        }
        net.minecraft.world.entity.decoration.ArmorStand a = new net.minecraft.world.entity.decoration.ArmorStand(level, x, y, z);
        net.minecraft.nbt.CompoundTag tag = a.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        tag.putBoolean("Invisible", true);
        tag.putBoolean("NoGravity", true);
        tag.putBoolean("Invulnerable", true);
        tag.putBoolean("Marker", true);
        tag.putBoolean("Silent", true);
        a.load(tag);
        a.addTag("ws_arcane_caster");
        level.addFreshEntity(a);
        CASTERS.put(k, a.getUUID());
        return a;
    }

    /** Défense retirée : son lanceur arcanique disparaît aussi. */
    private static void removeCaster(net.minecraft.world.level.Level l, Def d) {
        if (d.kind != DefenseBlock.Kind.ARCANE || !(l instanceof ServerLevel sl)) return;
        CASTERS.remove(sl.dimension().location() + "|" + d.pos.asLong());
        double x = d.pos.getX() + 1.0, y = d.pos.getY() + 3.6, z = d.pos.getZ() + 1.0;
        for (net.minecraft.world.entity.decoration.ArmorStand a : sl.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class,
                new AABB(x - 2, y - 3, z - 2, x + 2, y + 2, z + 2), s -> s.getTags().contains("ws_arcane_caster"))) a.discard();
    }

    /**
     * Tour arcanique : un sort d'Iron's Spells (sa spécialisation : boule de feu, éclair, stalactite), niveau 3 / 5 / 7, portée 28,
     * toutes les 4 / 3,5 / 3 s. Sans Iron's (ou si le sort échoue) : rayon magique du mod, 16 / 22 / 30 dégâts.
     */
    private static void arcane(Def d, long now) {
        // 2.3 : la tour n'a plus que 3 blocs de collision ; l'ancien 4e étage bloquerait les sorts → retiré
        for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) {
            BlockPos c = d.pos.offset(dx, 3, dz);
            if (level.getBlockState(c).getBlock() instanceof ColliderBlock && !COLLIDERS.containsKey(c) && !HEARTH_COLLIDERS.containsKey(ck(level, c)))
                level.removeBlock(c, false);
        }
        if (now < d.nextSpawn) return;
        double cx = d.pos.getX() + 1.0, cz = d.pos.getZ() + 1.0, top = d.pos.getY() + 3.6;   // au-dessus des blocs de collision (3 de haut)
        List<Mob> ts = towerTargets(d.pos, cx, top, cz, 28 * rangeMult(d), 1);
        if (ts.isEmpty()) return;
        d.nextSpawn = now + byLevel(d, 80, 70, 60);
        Mob t = ts.get(0);
        String spell = d.variant.isEmpty() ? "fireball" : d.variant;
        boolean cast = false;
        if (com.wavesurvivor.compat.IronsSpells.available()) {
            var caster = arcaneCaster(d, cx, top, cz);
            if (caster != null) cast = com.wavesurvivor.compat.IronsSpells.cast(caster, t, ironsId(spell), byLevel(d, 3, 5, 7));
        }
        if (cast) return;
        t.invulnerableTime = 0;
        t.hurt(level.damageSources().magic(), byLevel(d, 16, 22, 30));
        switch (spell) {
            case "lightning" -> {
                var bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) { bolt.moveTo(t.getX(), t.getY(), t.getZ()); bolt.setVisualOnly(true); level.addFreshEntity(bolt); }
            }
            case "icicle" -> t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, true));
            default -> t.setSecondsOnFire(4);
        }
        Vec3 a0 = new Vec3(cx, top, cz), a1 = t.position().add(0, t.getBbHeight() * 0.5, 0);
        var p = "icicle".equals(spell) ? ParticleTypes.SNOWFLAKE : "lightning".equals(spell) ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.FLAME;
        int steps = (int) Math.max(4, a0.distanceTo(a1) * 2);
        for (int i = 0; i <= steps; i++) {
            Vec3 q = a0.lerp(a1, i / (double) steps);
            level.sendParticles(p, q.x, q.y, q.z, 1, 0.02, 0.02, 0.02, 0);
        }
        level.playSound(null, d.pos, SoundEvents.EVOKER_CAST_SPELL, SoundSource.BLOCKS, 0.8f, 1.3f);
    }

    // ─── 2.3 (6c) — SOUTIEN ET UTILITAIRES ───

    /** Nombre de bâtiments de ce type d'un propriétaire, et somme de leurs niveaux. */
    public static int[] countAndLevels(com.wavesurvivor.horde.build.BuildingOwner owner, DefenseBlock.Kind k) {
        int n = 0, lv = 0;
        for (Def d : DEFS.values()) if (owner.equals(d.owner) && d.kind == k) { n++; lv += d.level; }
        return new int[]{n, lv};
    }

    /** Position et niveau du premier bâtiment de ce type d'un propriétaire (null s'il n'y en a pas). */
    public static HearthDef firstOf(com.wavesurvivor.horde.build.BuildingOwner owner, DefenseBlock.Kind k) {
        for (Def d : DEFS.values()) if (owner.equals(d.owner) && d.kind == k) return new HearthDef(d.pos, d.kind, d.level, d.variant, d.order);
        return null;
    }

    /** Infirmerie : Régénération I (II au niveau 2+) aux joueurs et soldats à 6 blocs (Hôpital : 12) ; Triage : répare les défenses à 12 blocs. */
    private static void infirmary(Def d) {
        Vec3 c = new Vec3(d.pos.getX() + 1.5, d.pos.getY() + 1, d.pos.getZ() + 1.5);
        int rad = "hospital".equals(d.variant) ? 12 : 6;
        for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(BlockPos.containing(c)).inflate(rad),
                x -> x.isAlive() && (x instanceof net.minecraft.world.entity.player.Player || x instanceof com.wavesurvivor.entity.KingdomSoldier) && x.distanceToSqr(c) <= rad * rad)) {
            e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, d.level >= 2 ? 1 : 0, true, false));
        }
        if ("triage".equals(d.variant)) {
            for (Def o : kdefs()) {
                if (o == d || o.pos.distSqr(d.pos) > 12 * 12) continue;
                float[] hp = KingdomClaim.hpOf(o.pos);
                if (hp == null || hp[0] >= hp[1] - 0.5f) continue;
                KingdomClaim.heal(o.pos, 3);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, o.pos.getX() + 0.5, o.pos.getY() + 1.4, o.pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0);
            }
        }
        level.sendParticles(ParticleTypes.HEART, c.x, c.y + 1.4, c.z, 1, 0.5, 0.2, 0.5, 0);
    }

    private static final UUID BANNER_ARMOR = UUID.fromString("6c1b8a7e-3d2f-4a10-9b55-0a1b2c3d4e51");
    private static final UUID BANNER_DMG = UUID.fromString("6c1b8a7e-3d2f-4a10-9b55-0a1b2c3d4e52");
    /** Porteurs de l'aura de la Bannière : entité → fin de l'aura (ticks de jeu). */
    private static final Map<UUID, Long> BANNER_AURA = new HashMap<>();

    /** Bannière de garnison : aura de 12 blocs, +2 / +3 / +4 armure et +10 / +15 / +20 % dégâts ; niveau 3 : Résistance I aux soldats. */
    private static void banner(Def d) {
        Vec3 c = Vec3.atCenterOf(d.pos);
        long gt = level.getGameTime();
        boolean fury = "fury".equals(d.variant);
        double armor = fury ? 0 : byLevel(d, 2, 3, 4), dmg = fury ? 0.30 : d.level >= 3 ? 0.20 : d.level == 2 ? 0.15 : 0.10;   // Furie : +30 % sans armure
        boolean players = "bastion".equals(d.variant);   // la Bannière sert la garnison ; Bastion l'étend aux joueurs
        for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(d.pos).inflate(12),
                x -> x.isAlive() && ((players && x instanceof net.minecraft.world.entity.player.Player) || x instanceof com.wavesurvivor.entity.KingdomSoldier) && x.distanceToSqr(c) <= 144)) {
            if (armor > 0) setMod(e, net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, BANNER_ARMOR, armor, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION);
            setMod(e, net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, BANNER_DMG, dmg, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL);
            if (d.level >= 3) e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 40, 0, true, false));
            if (e instanceof com.wavesurvivor.entity.KingdomSoldier) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 0, true, false));
            if ("healing_banner".equals(d.variant)) e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false));
            BANNER_AURA.put(e.getUUID(), gt + 40);
        }
        if (gt % 40 == 0) level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.9f, 0.15f, 0.15f), 1.2f),
                c.x, c.y + 2.2, c.z, 6, 0.3, 0.4, 0.3, 0);
    }

    /** Bannière de garnison à 16 blocs d'un Baraquement : ses soldats reviennent 20 / 30 / 40 % plus vite (la meilleure compte). */
    private static double bannerRespawn(Def barracks) {
        double best = 0;
        for (Def o : kdefs())
            if (o.kind == DefenseBlock.Kind.GARRISON_BANNER && o.pos.distSqr(barracks.pos) <= 16 * 16) best = Math.max(best, o.level >= 3 ? 0.4 : o.level == 2 ? 0.3 : 0.2);
        return best;
    }

    private static void setMod(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.entity.ai.attributes.Attribute a, UUID id, double v,
                               net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation op) {
        var inst = e.getAttribute(a);
        if (inst == null) return;
        var cur = inst.getModifier(id);
        if (cur != null && cur.getAmount() >= v) return;
        if (cur != null) inst.removeModifier(id);
        inst.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, "ws_garrison_banner", v, op));
    }

    /** Aura de la Bannière : retirée à ceux qui en sont sortis (appelé chaque seconde). */
    public static void sweepBannerAura(net.minecraft.server.MinecraftServer srv) {
        if (BANNER_AURA.isEmpty()) return;
        long gt = srv.overworld().getGameTime();
        var it = BANNER_AURA.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            if (en.getValue() > gt) continue;
            it.remove();
            net.minecraft.world.entity.Entity e = srv.getPlayerList().getPlayer(en.getKey());
            if (e == null) for (ServerLevel l : srv.getAllLevels()) { e = l.getEntity(en.getKey()); if (e != null) break; }
            if (e instanceof net.minecraft.world.entity.LivingEntity le) {
                var a = le.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
                if (a != null) a.removeModifier(BANNER_ARMOR);
                var b = le.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                if (b != null) b.removeModifier(BANNER_DMG);
            }
        }
    }

    /** Petites lueurs des bâtiments de soutien et utilitaires. */
    private static void ambient(Def d) {
        if (level.getGameTime() % 40 != 0) return;
        var p = d.kind == DefenseBlock.Kind.RECALL_BEACON ? ParticleTypes.END_ROD : d.kind == DefenseBlock.Kind.BLESSING_ALTAR ? ParticleTypes.ENCHANT : ParticleTypes.WAX_ON;
        level.sendParticles(p, d.pos.getX() + 0.5, d.pos.getY() + 1.8, d.pos.getZ() + 0.5, 6, 0.3, 0.4, 0.3, 0.02);
    }

    /** Dernier rappel de chaque Cloche d'alarme (ticks de jeu) : 60 s de recharge. */
    private static final Map<String, Long> BELL_RECALL = new HashMap<>();

    /** Cloche d'alarme › clic : la garnison accourt à la cloche (recharge 60 s). */
    private static void recallGarrison(ServerPlayer p, Def bell) {
        String k = level.dimension().location() + "|" + bell.pos.asLong();
        long gt = level.getGameTime();
        Long last = BELL_RECALL.get(k);
        boolean quick = "quick_recall".equals(bell.variant);
        int cd = quick ? 400 : 1200;   // Rappel rapide : 20 s au lieu de 60
        if (last != null && gt - last < cd) { p.displayClientMessage(WSLang.c("hearth.bell.wait", (cd - (gt - last)) / 20), true); return; }
        BELL_RECALL.put(k, gt);
        if ("tocsin".equals(bell.variant)) tocsin(level, bell.pos);
        int n = 0;
        for (Def d : kdefs()) {
            if (d.kind != DefenseBlock.Kind.BARRACKS) continue;
            for (UUID id : d.soldiers) {
                if (level.getEntity(id) instanceof Mob s && s.isAlive()) {
                    s.setTarget(null);
                    if (quick || s.distanceToSqr(Vec3.atCenterOf(bell.pos)) > 64 * 64) s.teleportTo(bell.pos.getX() + 0.5, bell.pos.getY() + 1, bell.pos.getZ() + 0.5);
                    else s.getNavigation().moveTo(bell.pos.getX() + 0.5, bell.pos.getY(), bell.pos.getZ() + 0.5, 1.3);
                    n++;
                }
            }
        }
        level.playSound(null, bell.pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 1.2f);
        p.displayClientMessage(WSLang.c("hearth.bell.recalled", n), true);
    }

    /**
     * 6c — ALERTE (début d'un Assaut du Kingdom ou d'un assaut de foyer) : s'il y a une Cloche d'alarme, la garnison court au
     * Cœur / Monolithe, les villageois proches se cachent, les joueurs de la zone ont Célérité I 30 s.
     */
    public static void onAlert(ServerLevel l, com.wavesurvivor.horde.build.BuildingOwner owner, BlockPos core, int radius) {
        if (core == null) return;
        Def bell = null;
        boolean signal = false;
        for (Def d : DEFS.values()) {
            boolean mine = owner == null ? d.owner.isKingdom() && java.util.Objects.equals(d.dim, l.dimension()) : owner.equals(d.owner);
            if (mine && d.kind == DefenseBlock.Kind.ALARM_BELL && bell == null) bell = d;
            if (mine && d.kind == DefenseBlock.Kind.WATCHTOWER && "signal".equals(d.variant)) signal = true;
        }
        double r2a = (double) (radius + 8) * (radius + 8);
        if (signal) {   // Tour de guet › Signal : Force I + Célérité I 30 s aux défenseurs (joueurs de la zone et soldats)
            for (ServerPlayer p : l.players()) if (p.blockPosition().distSqr(core) <= r2a) {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 0, false, true));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0, false, true));
            }
            for (com.wavesurvivor.entity.KingdomSoldier s : l.getEntitiesOfClass(com.wavesurvivor.entity.KingdomSoldier.class, new AABB(core).inflate(radius + 8)))
                s.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 0, false, true));
            l.sendParticles(ParticleTypes.FIREWORK, core.getX() + 0.5, core.getY() + 6, core.getZ() + 0.5, 40, 1, 1, 1, 0.1);
        }
        if (bell == null) return;
        if ("tocsin".equals(bell.variant)) {   // Tocsin : la cloche sonne maintenant, puis 10 s et 30 s plus tard (monstres arrivés entre-temps)
            final BlockPos bp = bell.pos;
            tocsin(l, bp);
            com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(l.getServer(), 200, () -> tocsin(l, bp), "tocsin");
            com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(l.getServer(), 600, () -> tocsin(l, bp), "tocsin");
        }
        if ("rally".equals(bell.variant)) {   // Ralliement : +8 PV max aux soldats pour 10 min, soignés à fond
            for (Def d : DEFS.values()) {
                boolean mine = owner == null ? d.owner.isKingdom() && java.util.Objects.equals(d.dim, l.dimension()) : owner.equals(d.owner);
                if (!mine || d.kind != DefenseBlock.Kind.BARRACKS) continue;
                for (UUID id : d.soldiers) if (l.getEntity(id) instanceof Mob s && s.isAlive()) {
                    s.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, 12000, 1, false, true));
                    s.setHealth(s.getMaxHealth());
                }
            }
        }
        l.playSound(null, bell.pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3f, 0.9f);
        for (Def d : DEFS.values()) {
            boolean mine = owner == null ? d.owner.isKingdom() && java.util.Objects.equals(d.dim, l.dimension()) : owner.equals(d.owner);
            if (!mine || d.kind != DefenseBlock.Kind.BARRACKS) continue;
            for (UUID id : d.soldiers)
                if (l.getEntity(id) instanceof Mob s && s.isAlive()) s.getNavigation().moveTo(core.getX() + 0.5, core.getY(), core.getZ() + 0.5, 1.3);
        }
        double r2 = (double) (radius + 8) * (radius + 8);
        for (ServerPlayer p : l.players())
            if (p.blockPosition().distSqr(core) <= r2) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0, false, true));
        long t = l.getGameTime();
        for (net.minecraft.world.entity.npc.Villager v : l.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new AABB(bell.pos).inflate(64), net.minecraft.world.entity.LivingEntity::isAlive))
            v.getBrain().setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HEARD_BELL_TIME, t);
    }

    /** Cloche › Tocsin : les monstres à 24 blocs de la cloche sont ralentis (Lenteur II) et mis en surbrillance 5 s. */
    private static void tocsin(ServerLevel l, BlockPos bell) {
        if (!l.isLoaded(bell)) return;
        for (Mob m : l.getEntitiesOfClass(Mob.class, new AABB(bell).inflate(24), TrapBlock::isHostile)) {
            if (m.distanceToSqr(Vec3.atCenterOf(bell)) > 24 * 24) continue;
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1, false, true));
            m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false));
        }
        l.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3f, 0.6f);
        l.sendParticles(ParticleTypes.NOTE, bell.getX() + 0.5, bell.getY() + 2.5, bell.getZ() + 0.5, 12, 1.2, 0.5, 1.2, 1);
    }

    /** Bâtiment d'un propriétaire avec cette spécialisation. */
    public static boolean hasVariant(com.wavesurvivor.horde.build.BuildingOwner owner, DefenseBlock.Kind k, String v) {
        for (Def d : DEFS.values()) if (owner.equals(d.owner) && d.kind == k && v.equals(d.variant)) return true;
        return false;
    }

    /** Tour des défenses d'un foyer (chunks chargés seulement) : exactement le code du Kingdom, dans le contexte du foyer. */
    public static void tickHearth(ServerLevel l, com.wavesurvivor.horde.build.BuildingOwner owner, long now, BlockPos core, int radius, int garrison) {
        withCtx(l, owner, () -> {
            CTX_CENTER = core;
            CTX_RADIUS = radius;
            CTX_SOLDIER_CAP = garrison;
            boolean second = now % 20 == 0, twoSeconds = now % 40 == 0;
            List<Def> mine = new ArrayList<>(kdefs());
            if (mine.isEmpty()) return;
            if (now % 20 == 10) {
                for (Def d : mine) {
                    if (d.kind == DefenseBlock.Kind.ARCHER && "fire".equals(d.variant) && l.isLoaded(d.pos)
                            && l.getBlockState(d.pos).getBlock() instanceof DefenseBlock
                            && !com.wavesurvivor.horde.hearth.HearthService.broken(l, d.owner, d.pos)) archer(d);
                    if (d.kind == DefenseBlock.Kind.FLAME && l.isLoaded(d.pos) && l.getBlockState(d.pos).getBlock() instanceof DefenseBlock
                            && !com.wavesurvivor.horde.hearth.HearthService.broken(l, d.owner, d.pos)) flame(d);
                }
            }
            if (!second) return;
            for (Def d : mine) {
                if (!l.isLoaded(d.pos)) continue;   // chunk non chargé : la défense dort
                if (!(l.getBlockState(d.pos).getBlock() instanceof DefenseBlock)) { unregisterHearth(l, d); continue; }
                if (com.wavesurvivor.horde.hearth.HearthService.broken(l, d.owner, d.pos)) {   // 0 PV : hors service jusqu'à réparation
                    if (twoSeconds) l.sendParticles(ParticleTypes.LARGE_SMOKE, d.pos.getX() + 0.5, d.pos.getY() + 1.5, d.pos.getZ() + 0.5, 3, 0.3, 0.4, 0.3, 0.01);
                    continue;
                }
                switch (d.kind) {
                    case ARCHER -> archer(d);
                    case MAGE -> { if (twoSeconds) mage(d); }
                    case SHRINE -> shrine(d);
                    case COLLECTOR -> collector(d);
                    case WORKSHOP -> KingdomWorkshop.tick(l, d.pos, d.level, d.variant, now);
                    case BALLISTA -> ballista(d, now);
                    case MORTAR -> mortar(d, now);
                    case FLAME -> flame(d);
                    case WATCHTOWER -> watchtower(d);
                    case ARCANE -> arcane(d, now);
                    case INFIRMARY -> infirmary(d);
                    case GARRISON_BANNER -> banner(d);
                    case ALARM_BELL, RECALL_BEACON, BLESSING_ALTAR -> ambient(d);
                    default -> { }   // économie : production une fois par jour (HearthService)
                    case BARRACKS -> barracks(d, now);   // 5c : garnison du foyer
                }
                if (twoSeconds || d.unstableAt >= 0) {
                    if (checkStability(d, now)) continue;
                }
                if (twoSeconds) l.sendParticles(ParticleTypes.END_ROD, d.pos.getX() + 0.5, d.pos.getY() + 1.3, d.pos.getZ() + 0.5, d.level, 0.25, 0.2, 0.25, 0.01);
            }
        });
    }

    private static List<com.wavesurvivor.network.DefenseSheetPackets.Cost> sheetCostsFrom(com.wavesurvivor.horde.economy.Treasury t, List<KingdomCosts.Cost> l) {
        List<com.wavesurvivor.network.DefenseSheetPackets.Cost> out = new ArrayList<>();
        for (KingdomCosts.Cost c : l) out.add(new com.wavesurvivor.network.DefenseSheetPackets.Cost(c.res().ordinal(), c.count(), t.get(c.res())));
        return out;
    }

    /** Fiche d'une défense de foyer : coûts au prix du foyer, payés avec sa réserve ; conditions = niveau du foyer. */
    private static void hearthSheet(ServerPlayer p, Def d) {
        var h = com.wavesurvivor.horde.hearth.HearthService.byOwner(p.getServer(), d.owner);
        if (h == null) return;
        if (!h.isMember(p.getUUID())) { p.displayClientMessage(WSLang.c("hearth.not_member"), true); return; }
        double m = com.wavesurvivor.horde.build.BuildingCatalog.hearthMultiplier();
        String id = KingdomCosts.id(d.kind);
        List<com.wavesurvivor.network.DefenseSheetPackets.Cost> next = d.level == 1 ? sheetCostsFrom(h.reserve, KingdomCosts.upgrade(id, 0, m)) : List.of();
        List<com.wavesurvivor.network.DefenseSheetPackets.Variant> vs = new ArrayList<>();
        if (d.level == 2) for (String v : KingdomCosts.variants(d.kind))
            vs.add(new com.wavesurvivor.network.DefenseSheetPackets.Variant(v, sheetCostsFrom(h.reserve, KingdomCosts.variantCost(d.kind, v, m))));
        int refund = hearthRefund(d.kind, d.level, d.variant, com.wavesurvivor.horde.hearth.HearthConfig.get().dismantleRefundPct / 100.0)
                .values().stream().mapToInt(Integer::intValue).sum();
        float max = com.wavesurvivor.horde.hearth.HearthService.defenseMaxHp(d.kind, d.level);
        float hp = com.wavesurvivor.horde.hearth.HearthService.defenseHp(h, d.pos, d.kind, d.level);
        int smax = d.kind == DefenseBlock.Kind.BARRACKS ? 2 + d.level + ("paladins".equals(d.variant) ? 1 : 0) : 0;
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.DefenseSheetPackets.Sheet(d.pos, d.kind.ordinal(), d.level, d.variant, hp, max, h.level,
                        com.wavesurvivor.horde.hearth.HearthService.repairChunkCost(h), refund,
                        next, vs, d.order, d.soldiers.size(), smax, true)
                        .withInfo(com.wavesurvivor.horde.hearth.HearthService.sheetInfo(h, new HearthDef(d.pos, d.kind, d.level, d.variant, d.order))));
    }

    /** Action de la fiche d'une défense de foyer (revalidée ici). */
    private static void hearthAction(ServerPlayer p, Def d, String action, String arg) {
        if (!(p.level() instanceof ServerLevel l) || p.distanceToSqr(Vec3.atCenterOf(d.pos)) > 12 * 12) return;
        var h = com.wavesurvivor.horde.hearth.HearthService.byOwner(p.getServer(), d.owner);
        if (h == null || !h.isMember(p.getUUID())) return;
        double m = com.wavesurvivor.horde.build.BuildingCatalog.hearthMultiplier();
        String id = KingdomCosts.id(d.kind);
        switch (action) {
            case "upgrade" -> {
                if (d.level != 1) break;
                if (h.level < 2) { p.displayClientMessage(WSLang.c("hearth.need_level", 2), true); break; }
                List<KingdomCosts.Cost> cost = KingdomCosts.upgrade(id, 0, m);
                if (!com.wavesurvivor.horde.hearth.HearthService.pay(p, h, cost)) break;
                withCtx(l, d.owner, () -> applyLevel(d, 2, ""));
                p.displayClientMessage(WSLang.c("kingdom.defense_upgraded", d.level), true);
            }
            case "variant" -> {
                if (d.level != 2 || arg == null || !java.util.Arrays.asList(KingdomCosts.variants(d.kind)).contains(arg)) break;
                if (h.level < 3) { p.displayClientMessage(WSLang.c("hearth.need_level", 3), true); break; }
                if (!com.wavesurvivor.horde.hearth.HearthService.pay(p, h, KingdomCosts.variantCost(d.kind, arg, m))) break;
                withCtx(l, d.owner, () -> applyLevel(d, 3, arg));
            }
            case "open" -> { DefenseBlock.openStorage(p, d.pos); return; }
            case "repair" -> com.wavesurvivor.horde.hearth.HearthService.repairOne(p, h, d.pos, d.kind, d.level);
            case "special" -> {   // 6c : Cloche (rappel), Phare (Pierre de rappel), Autel (bénédiction), Marché (écran d'échange)
                if (d.kind == DefenseBlock.Kind.ALARM_BELL) withCtx(l, d.owner, () -> recallGarrison(p, d));
                else com.wavesurvivor.horde.hearth.HearthService.special(p, h, d.kind);
                if (d.kind == DefenseBlock.Kind.MARKET) return;   // l'écran du Marché remplace la fiche : ne pas la renvoyer
            }
            case "order" -> setOrder(d, arg, p);
            case "demolish" -> {
                var refund = hearthRefund(d.kind, d.level, d.variant, com.wavesurvivor.horde.hearth.HearthConfig.get().dismantleRefundPct / 100.0);
                refund.forEach((res, n) -> { if (n > 0) h.reserve.add(res, n); });
                com.wavesurvivor.horde.hearth.HearthService.changed(p.getServer(), h);
                int total = refund.values().stream().mapToInt(Integer::intValue).sum();
                l.sendParticles(ParticleTypes.CLOUD, d.pos.getX() + 0.5, d.pos.getY() + 1, d.pos.getZ() + 0.5, 20, 0.8, 0.8, 0.8, 0.02);
                demolishing = true;
                try {
                    l.removeBlock(d.pos, false);
                } finally { demolishing = false; }
                p.displayClientMessage(WSLang.c("kingdom.demolished", total), true);
                p.closeContainer();
                return;
            }
            default -> { }
        }
        hearthSheet(p, d);
    }

    // ─── Corps physique (blocs de collision invisibles) ───

    /** Bloc de collision → défense propriétaire. */
    private static final Map<BlockPos, BlockPos> COLLIDERS = new HashMap<>();

    /** Volume solide de chaque défense (en plus du socle). */
    public static List<BlockPos> colliderPositions(DefenseBlock.Kind k, BlockPos p) {
        List<BlockPos> out = new ArrayList<>();
        switch (k) {
            case ARCHER -> { // tour 2×2 (empreinte +x/+z), 8 blocs de haut
                for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int dy = 0; dy <= 7; dy++) {
                    if (dx != 0 || dz != 0 || dy != 0) out.add(p.offset(dx, dy, dz));
                }
            }
            case MAGE -> { for (int y = 1; y <= 3; y++) out.add(p.above(y)); }
            case SHRINE, COLLECTOR -> { for (int y = 1; y <= 2; y++) out.add(p.above(y)); }
            case WORKSHOP -> out.add(p.east()); // atelier : 2 blocs de long (vers l'est), 1 de haut
            case SAWMILL, MINE, MARKET -> box2(p, 2, out);   // 6c : 2×2, 2 de haut
            case INFIRMARY -> {   // 3×3, 3 de haut
                for (int dx = 0; dx <= 2; dx++) for (int dz = 0; dz <= 2; dz++) for (int dy = 0; dy <= 2; dy++)
                    if (dx != 0 || dz != 0 || dy != 0) out.add(p.offset(dx, dy, dz));
            }
            case WAREHOUSE -> box2(p, 3, out);
            case QUARRY -> box2(p, 1, out);
            case ALARM_BELL, GARRISON_BANNER, BLESSING_ALTAR -> out.add(p.above());
            case RECALL_BEACON -> { out.add(p.above()); out.add(p.above(2)); }
            case BALLISTA, MORTAR, FLAME, WATCHTOWER, ARCANE -> {   // 6b : emprise 2×2 (+x/+z)
                int h = switch (k) { case BALLISTA, MORTAR -> 2; case FLAME, ARCANE -> 3; default -> 7; };   // dessin posé au sol (2.3)
                for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int dy = 0; dy < h; dy++) {
                    if (dx != 0 || dz != 0 || dy != 0) out.add(p.offset(dx, dy, dz));
                }
            }
            case BARRACKS -> { // bâtiment 4×3 (x de -1 à +2, z de -1 à +1), 4 blocs de haut
                for (int dx = -1; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 3; dy++) {
                    if (dx != 0 || dz != 0 || dy != 0) out.add(p.offset(dx, dy, dz));
                }
            }
        }
        return out;
    }

    /** Emprise 2×2 (+x/+z) sur {@code h} blocs de haut, sans le socle. */
    private static void box2(BlockPos p, int h, List<BlockPos> out) {
        for (int dx = 0; dx <= 1; dx++) for (int dz = 0; dz <= 1; dz++) for (int dy = 0; dy < h; dy++) {
            if (dx != 0 || dz != 0 || dy != 0) out.add(p.offset(dx, dy, dz));
        }
    }

    /** Défense propriétaire d'un bloc de collision (null sinon). */
    public static BlockPos parentOf(BlockPos pos) {
        return COLLIDERS.get(pos);
    }

    /** 2.3 — Idem en tenant compte des défenses des foyers (dans n'importe quel monde). */
    public static BlockPos parentOf(net.minecraft.world.level.Level l, BlockPos pos) {
        BlockPos h = l != null ? HEARTH_COLLIDERS.get(ck(l, pos)) : null;
        return h != null ? h : COLLIDERS.get(pos);
    }

    /** 2.3 — Bloc de collision disparu, dans un monde donné (défense d'un foyer, sinon le Kingdom). */
    static void colliderBroken(net.minecraft.world.level.Level l, BlockPos pos) {
        BlockPos parent = l != null ? HEARTH_COLLIDERS.remove(ck(l, pos)) : null;
        if (parent != null) {
            if (l.getBlockState(parent).getBlock() instanceof DefenseBlock) l.destroyBlock(parent, true);
            return;
        }
        colliderBroken(pos);
    }

    /** Blocs de collision d'une défense (vide si aucun). */
    static List<BlockPos> collidersOf(BlockPos parent) {
        Def d = DEFS.get(key(parent));
        return d == null ? List.of() : d.colliders;
    }

    /** Un bloc de collision a disparu (détruit par un monstre, un sapeur…) : toute la défense tombe. */
    static void colliderBroken(BlockPos pos) {
        BlockPos parent = COLLIDERS.remove(pos);
        if (parent == null || level == null) return;
        if (level.getBlockState(parent).getBlock() instanceof DefenseBlock) level.destroyBlock(parent, true);
    }

    /** Vrai si une défense active est enregistrée à cette position. */
    static boolean isDefense(BlockPos pos) { return DEFS.containsKey(key(pos)); }

    /** Vrai si cette position appartient à une porte de rempart active. */
    static boolean isGatePart(BlockPos pos) {
        for (Gate g : GATES) if (g.parts.contains(pos)) return true;
        return false;
    }

    /** Vrai si un piège actif est enregistré à cette position. */
    static boolean isTrap(BlockPos pos) { return TRAPS.contains(pos); }

    /**
     * Socle de défense retiré. Défense ORPHELINE (partie interrompue, plus rien en mémoire) : ses blocs invisibles
     * sont retrouvés par leur forme (toujours la même autour du socle) et retirés aussi.
     */
    static void unregister(net.minecraft.world.level.Level l, BlockPos pos, DefenseBlock.Kind kind) {
        if (l != null) {   // 2.3 — défense d'un foyer
            Def hd = DEFS.get(new DefKey(l.dimension(), pos));
            if (hd != null && !hd.owner.isKingdom()) { unregisterHearth(l, hd); return; }
        }
        RUINS.remove(pos);   // un vestige démonté à la pioche n'est plus réparable (une nouvelle ruine est recréée si c'est une défense détruite)
        if (!DEFS.containsKey(key(pos)) && l != null) {
            for (BlockPos c : colliderPositions(kind, pos)) {
                if (COLLIDERS.containsKey(c) || HEARTH_COLLIDERS.containsKey(ck(l, c))) continue; // appartient à une autre défense active
                if (l.getBlockState(c).getBlock() instanceof ColliderBlock) l.removeBlock(c, false);
            }
        }
        unregister(pos);
    }

    /** Vrai pendant un démontage volontaire (pas une ruine). */
    private static boolean demolishing = false;

    static void unregister(BlockPos pos) {
        Def d = DEFS.remove(key(pos));
        if (d != null && !demolishing && KingdomTreasury.active() && KingdomManager.isActive()) {
            double ruin = Voc.pct(KingdomRoles.Role.BUILDER, "builder.restorer.ruin_refund"); // talent Restaurateur : une ruine rend une part de son coût
            if (ruin > 0) refundOf(d, ruin).forEach((res, n) -> { if (n > 0) KingdomTreasury.refund(res, n); });
        }
        if (d != null && !demolishing && level != null && com.wavesurvivor.horde.rift.RiftManager.kingdomSiege()) {
            Long t = PLAYER_BREAK.remove(pos);
            if (t == null || level.getGameTime() - t > 60) leaveRuin(pos.immutable(), d); // détruite (pas démontée par un joueur) : vestiges
        }
        if (d != null) {
            discardSoldiers(d);
            if (level != null) removeCaster(level, d);   // 6b : lanceur de la Tour arcanique
            for (BlockPos c : d.colliders) {
                COLLIDERS.remove(c);   // retiré avant : pas de réaction en chaîne
                KingdomClaim.untrack(c);
                if (level != null && level.getBlockState(c).getBlock() instanceof ColliderBlock) level.removeBlock(c, false);
            }
        }
        KingdomClaim.untrack(pos);
    }

    /**
     * SAUVEGARDE DE PARTIE (Kingdom) : photographie des défenses (position, type, niveau, spécialisation, ordre,
     * part de PV), des pièges (position, bloc) et du nombre de portes de rempart.
     */
    static net.minecraft.nbt.CompoundTag saveState() {
        net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
        net.minecraft.nbt.ListTag defs = new net.minecraft.nbt.ListTag();
        for (Def d : kdefs()) {
            net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
            e.putLong("pos", d.pos.asLong());
            e.putString("kind", d.kind.name());
            e.putInt("level", d.level);
            e.putString("variant", d.variant);
            e.putString("order", d.order);
            e.putString("owner", d.owner.id());
            if (d.dim != null) e.putString("dim", d.dim.location().toString());
            float[] hp = KingdomClaim.hpOf(d.pos);
            e.putFloat("hp", hp == null || hp[1] <= 0 ? 1f : Math.max(0.05f, hp[0] / hp[1]));
            defs.add(e);
        }
        t.put("defenses", defs);
        net.minecraft.nbt.ListTag traps = new net.minecraft.nbt.ListTag();
        if (level != null) {
            for (BlockPos p : TRAPS) {
                var st = level.getBlockState(p);
                if (!(st.getBlock() instanceof TrapBlock)) continue;
                net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
                e.putLong("pos", p.asLong());
                e.putString("block", net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(st.getBlock()).toString());
                traps.add(e);
            }
        }
        t.put("traps", traps);
        t.putInt("gates", GATES.size());
        net.minecraft.nbt.ListTag ruins = new net.minecraft.nbt.ListTag();
        for (var en : RUINS.entrySet()) {
            net.minecraft.nbt.CompoundTag e = new net.minecraft.nbt.CompoundTag();
            Ruin r = en.getValue();
            e.putLong("pos", en.getKey().asLong());
            e.putString("kind", r.kind().name());
            e.putInt("level", r.level());
            e.putString("variant", r.variant() == null ? "" : r.variant());
            e.putString("order", r.order() == null ? "" : r.order());
            net.minecraft.nbt.CompoundTag sp = new net.minecraft.nbt.CompoundTag();
            r.spent().forEach((res, n) -> sp.putInt(res.name(), n));
            e.put("spent", sp);
            ruins.add(e);
        }
        t.put("ruins", ruins);
        return t;
    }

    /**
     * REPRISE DE PARTIE (Kingdom) : repose les défenses (bloc, corps, niveau, spécialisation, ordre, PV) et les pièges.
     * Les portes de rempart ne sont pas reconstruites : leur prix est rendu au trésor.
     */
    static void restoreState(ServerLevel l, net.minecraft.nbt.CompoundTag t) {
        level = l;
        net.minecraft.nbt.ListTag defs = t.getList("defenses", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < defs.size(); i++) {
            net.minecraft.nbt.CompoundTag e = defs.getCompound(i);
            // 2.3 — la reprise du Kingdom ne repose que les défenses du royaume (absent = sauvegarde d'avant : royaume)
            if (!com.wavesurvivor.horde.build.BuildingOwner.parse(e.getString("owner")).isKingdom()) continue;
            BlockPos pos = BlockPos.of(e.getLong("pos"));
            DefenseBlock.Kind kind;
            try { kind = DefenseBlock.Kind.valueOf(e.getString("kind")); } catch (IllegalArgumentException ex) { continue; }
            net.minecraft.world.level.block.Block block = switch (kind) {
                case ARCHER -> com.wavesurvivor.registry.ModBlocks.KINGDOM_ARCHER_TOWER.get();
                case MAGE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MAGE_TOWER.get();
                case SHRINE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_REPAIR_SHRINE.get();
                case BARRACKS -> com.wavesurvivor.registry.ModBlocks.KINGDOM_BARRACKS.get();
                case COLLECTOR -> com.wavesurvivor.registry.ModBlocks.KINGDOM_COLLECTOR.get();
                case WORKSHOP -> com.wavesurvivor.registry.ModBlocks.KINGDOM_WORKSHOP.get();
                case BALLISTA -> com.wavesurvivor.registry.ModBlocks.KINGDOM_BALLISTA.get();
                case MORTAR -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MORTAR.get();
                case FLAME -> com.wavesurvivor.registry.ModBlocks.KINGDOM_FLAME.get();
                case WATCHTOWER -> com.wavesurvivor.registry.ModBlocks.KINGDOM_WATCHTOWER.get();
                case ARCANE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_ARCANE.get();
                case INFIRMARY -> com.wavesurvivor.registry.ModBlocks.KINGDOM_INFIRMARY.get();
                case ALARM_BELL -> com.wavesurvivor.registry.ModBlocks.KINGDOM_ALARM_BELL.get();
                case GARRISON_BANNER -> com.wavesurvivor.registry.ModBlocks.KINGDOM_GARRISON_BANNER.get();
                case SAWMILL -> com.wavesurvivor.registry.ModBlocks.KINGDOM_SAWMILL.get();
                case QUARRY -> com.wavesurvivor.registry.ModBlocks.KINGDOM_QUARRY.get();
                case MINE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MINE.get();
                case WAREHOUSE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_WAREHOUSE.get();
                case MARKET -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MARKET.get();
                case RECALL_BEACON -> com.wavesurvivor.registry.ModBlocks.KINGDOM_RECALL_BEACON.get();
                case BLESSING_ALTAR -> com.wavesurvivor.registry.ModBlocks.KINGDOM_BLESSING_ALTAR.get();
            };
            // Bloc déjà occupé par autre chose : on n'écrase pas (défense perdue, signalée dans le journal)
            var cur = l.getBlockState(pos);
            if (!cur.isAir() && !cur.canBeReplaced() && !(cur.getBlock() instanceof DefenseBlock)) {
                com.wavesurvivor.WaveSurvivorMod.LOGGER.warn("[Reprise] Défense {} non reposée en {} (emplacement occupé).", kind, pos);
                continue;
            }
            l.setBlock(pos, block.defaultBlockState(), 3);
            register(l, pos, kind, null);
            Def d = DEFS.get(key(pos));
            if (d == null) continue;
            int lvl = Math.max(1, Math.min(3, e.getInt("level")));
            KingdomClaim.track(pos, l.getBlockState(pos));
            if (lvl > 1) applyLevel(d, lvl, lvl >= 3 ? e.getString("variant") : "");
            d.order = e.getString("order").isEmpty() ? "hold" : e.getString("order");
            float[] hp = KingdomClaim.hpOf(pos);
            if (hp != null) hp[0] = Math.max(1f, hp[1] * Math.min(1f, e.getFloat("hp")));
        }
        net.minecraft.nbt.ListTag traps = t.getList("traps", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < traps.size(); i++) {
            net.minecraft.nbt.CompoundTag e = traps.getCompound(i);
            BlockPos pos = BlockPos.of(e.getLong("pos"));
            var block = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getValue(new net.minecraft.resources.ResourceLocation(e.getString("block")));
            if (!(block instanceof TrapBlock) || !l.getBlockState(pos).canBeReplaced()) continue;
            l.setBlock(pos, block.defaultBlockState(), 3);
            registerTrap(l, pos);
        }
        net.minecraft.nbt.ListTag ruins = t.getList("ruins", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < ruins.size(); i++) {
            net.minecraft.nbt.CompoundTag e = ruins.getCompound(i);
            BlockPos pos = BlockPos.of(e.getLong("pos"));
            DefenseBlock.Kind kind;
            try { kind = DefenseBlock.Kind.valueOf(e.getString("kind")); } catch (IllegalArgumentException ex) { continue; }
            var cur = l.getBlockState(pos);
            if (!cur.isAir() && !cur.canBeReplaced()) continue;
            java.util.EnumMap<KingdomTreasury.Res, Integer> spent = new java.util.EnumMap<>(KingdomTreasury.Res.class);
            net.minecraft.nbt.CompoundTag sp = e.getCompound("spent");
            for (KingdomTreasury.Res res : KingdomTreasury.Res.values()) if (sp.contains(res.name())) spent.put(res, sp.getInt(res.name()));
            Ruin r = new Ruin(kind, Math.max(1, Math.min(3, e.getInt("level"))), e.getString("variant"), e.getString("order"), spent);
            RUINS.put(pos, r);
            placeRuin(l, pos, r);
        }
        int gates = t.getInt("gates");
        if (gates > 0 && KingdomTreasury.active()) KingdomTreasury.refund(KingdomTreasury.Res.MONEY, gates * gateCost());
    }

    // ─── Faille (2.0) : ruines réparables ───

    /** Une ruine garde tout du bâtiment détruit : type, niveau, spécialisation, ordre et ressources dépensées. */
    private record Ruin(DefenseBlock.Kind kind, int level, String variant, String order, java.util.EnumMap<KingdomTreasury.Res, Integer> spent) {}

    private static final Map<BlockPos, Ruin> RUINS = new HashMap<>();
    /** Démontages volontaires par un joueur (pas des ruines) : position → tick du coup de pioche. */
    private static final Map<BlockPos, Long> PLAYER_BREAK = new HashMap<>();

    static void markPlayerBreak(ServerLevel l, BlockPos pos) { PLAYER_BREAK.put(pos.immutable(), l.getGameTime()); }

    public static boolean isRuin(BlockPos pos) { return RUINS.containsKey(pos); }

    private static net.minecraft.world.level.block.Block blockFor(DefenseBlock.Kind kind) {
        return switch (kind) {
            case ARCHER -> com.wavesurvivor.registry.ModBlocks.KINGDOM_ARCHER_TOWER.get();
            case MAGE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MAGE_TOWER.get();
            case SHRINE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_REPAIR_SHRINE.get();
            case BARRACKS -> com.wavesurvivor.registry.ModBlocks.KINGDOM_BARRACKS.get();
            case COLLECTOR -> com.wavesurvivor.registry.ModBlocks.KINGDOM_COLLECTOR.get();
            case WORKSHOP -> com.wavesurvivor.registry.ModBlocks.KINGDOM_WORKSHOP.get();
            case BALLISTA -> com.wavesurvivor.registry.ModBlocks.KINGDOM_BALLISTA.get();
            case MORTAR -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MORTAR.get();
            case FLAME -> com.wavesurvivor.registry.ModBlocks.KINGDOM_FLAME.get();
            case WATCHTOWER -> com.wavesurvivor.registry.ModBlocks.KINGDOM_WATCHTOWER.get();
            case ARCANE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_ARCANE.get();
            case INFIRMARY -> com.wavesurvivor.registry.ModBlocks.KINGDOM_INFIRMARY.get();
            case ALARM_BELL -> com.wavesurvivor.registry.ModBlocks.KINGDOM_ALARM_BELL.get();
            case GARRISON_BANNER -> com.wavesurvivor.registry.ModBlocks.KINGDOM_GARRISON_BANNER.get();
            case SAWMILL -> com.wavesurvivor.registry.ModBlocks.KINGDOM_SAWMILL.get();
            case QUARRY -> com.wavesurvivor.registry.ModBlocks.KINGDOM_QUARRY.get();
            case MINE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MINE.get();
            case WAREHOUSE -> com.wavesurvivor.registry.ModBlocks.KINGDOM_WAREHOUSE.get();
            case MARKET -> com.wavesurvivor.registry.ModBlocks.KINGDOM_MARKET.get();
            case RECALL_BEACON -> com.wavesurvivor.registry.ModBlocks.KINGDOM_RECALL_BEACON.get();
            case BLESSING_ALTAR -> com.wavesurvivor.registry.ModBlocks.KINGDOM_BLESSING_ALTAR.get();
        };
    }

    /** Pose le bloc du bâtiment dans son état « ruiné » (même type, même niveau, même spécialisation) : rendu abîmé côté client, aucun tir. */
    private static void placeRuin(ServerLevel l, BlockPos pos, Ruin r) {
        l.setBlock(pos, blockFor(r.kind()).defaultBlockState(), 3);
        if (l.getBlockEntity(pos) instanceof DefenseBlockEntity be) {
            be.setDefLevel(r.level());
            be.setVariant(r.variant());
            be.setRuined(true);
        }
        l.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 20, 0.3, 0.4, 0.3, 0.02);
    }

    /** Un bâtiment détruit laisse SA PROPRE RUINE : son bloc reste en place, ruiné, avec son niveau et sa variante ; rebâti au clic droit. */
    private static void leaveRuin(BlockPos pos, Def d) {
        final ServerLevel l = level;
        final Ruin r = new Ruin(d.kind, d.level, d.variant, d.order, refundOf(d, 1.0));
        RUINS.put(pos, r);
        l.getServer().execute(() -> { // après la fin du retrait du bloc d'origine
            if (!RUINS.containsKey(pos) || !l.getBlockState(pos).isAir()) return;
            placeRuin(l, pos, r);
            // pas d'objet « tour » gratuit : le bloc détruit a pu lâcher son objet, on le retire
            net.minecraft.world.item.Item it = itemFor(r.kind()).getItem();
            for (net.minecraft.world.entity.item.ItemEntity ie : l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new AABB(pos).inflate(2.5), i -> i.getItem().is(it) && i.tickCount < 40)) ie.discard();
        });
    }

    /**
     * Clic droit sur des vestiges : le bâtiment est rebâti AU MÊME NIVEAU ET AVEC LA MÊME SPÉCIALISATION, pour un pourcentage
     * (50 % par défaut, réglable) de tout ce qui y avait été investi (achat et améliorations).
     */
    public static void rebuild(ServerPlayer p, BlockPos pos) {
        Ruin r = RUINS.get(pos);
        if (r == null || level == null || !(p.level() instanceof ServerLevel l) || l != level) return;
        int pct = Math.max(0, com.wavesurvivor.horde.rift.RiftManager.ruinRepairPercent());
        java.util.EnumMap<KingdomTreasury.Res, Integer> cost = new java.util.EnumMap<>(KingdomTreasury.Res.class);
        r.spent().forEach((res, n) -> { int c = (int) Math.ceil(n * pct / 100.0); if (c > 0) cost.put(res, c); });
        if (!p.isCreative()) {
            StringBuilder missing = new StringBuilder();
            for (var en : cost.entrySet()) if (!KingdomTreasury.has(en.getKey(), en.getValue())) {
                missing.append(missing.length() > 0 ? ", " : "").append(en.getValue()).append(' ').append(en.getKey().name().toLowerCase());
            }
            if (missing.length() > 0) {
                p.displayClientMessage(WSLang.c("rift.ruin.need", missing.toString()), true);
                p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 1f, 1f);
                return;
            }
            cost.forEach(KingdomTreasury::spend);
            KingdomTreasury.sync(p.getServer());
        }
        RUINS.remove(pos);
        if (l.getBlockEntity(pos) instanceof DefenseBlockEntity be) be.setRuined(false);
        else l.setBlock(pos, blockFor(r.kind()).defaultBlockState(), 3);
        register(l, pos, r.kind(), null);
        Def d = DEFS.get(key(pos));
        if (d == null) return;   // pas de place : register() a déjà rendu la défense
        KingdomClaim.track(pos, l.getBlockState(pos));
        if (r.level() > 1) applyLevel(d, r.level(), r.level() >= 3 ? r.variant() : "");
        d.order = r.order() == null || r.order().isEmpty() ? "hold" : r.order();
        l.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 30, 0.8, 1.0, 0.8, 0);
        l.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.8f, 1.2f);
        int total = cost.values().stream().mapToInt(Integer::intValue).sum();
        p.displayClientMessage(WSLang.c("rift.ruin.rebuilt", total), true);
    }

    private static void tickRuins(long now) {
        if (RUINS.isEmpty() || now % 40 != 0) return;
        for (BlockPos r : RUINS.keySet())
            level.sendParticles(ParticleTypes.SMOKE, r.getX() + 0.5, r.getY() + 1.0, r.getZ() + 0.5, 4, 0.25, 0.3, 0.25, 0.01);
    }

    static void clear() {
        // Fin de partie : soldats renvoyés et défenses retirées du monde (rien ne reste après la horde)
        // Toujours dans le monde du royaume, même si les joueurs sont ailleurs (arène du boss final…)
        if (KingdomManager.level() != null) level = KingdomManager.level();
        if (level != null) {
            for (Def d : new ArrayList<>(kdefs())) {
                discardSoldiers(d);
                if (level.getBlockState(d.pos).getBlock() instanceof DefenseBlock) {
                    level.sendParticles(ParticleTypes.POOF, d.pos.getX() + 0.5, d.pos.getY() + 0.5, d.pos.getZ() + 0.5, 15, 0.4, 0.4, 0.4, 0.02);
                    level.removeBlock(d.pos, false);
                }
            }
            // Portes de rempart et pièges non utilisés : retirés aussi
            for (Gate g : new ArrayList<>(GATES)) {
                for (BlockPos q : g.parts) if (level.getBlockState(q).getBlock() instanceof GatePartBlock) level.removeBlock(q, false);
            }
            for (BlockPos t : new ArrayList<>(TRAPS)) {
                if (level.getBlockState(t).getBlock() instanceof TrapBlock) level.removeBlock(t, false);
            }
        }
        if (level != null) for (BlockPos r : RUINS.keySet()) {   // vestiges effacés avec le royaume
            if (level.getBlockState(r).getBlock() instanceof DefenseBlock) level.removeBlock(r, false);
        }
        RUINS.clear();
        PLAYER_BREAK.clear();
        KingdomLeftovers.forgetAll(level);
        GATES.clear();
        TRAPS.clear();
        COLLIDERS.clear();
        DEFS.values().removeIf(d -> d.owner.isKingdom());
        level = null;
    }

    private static void discardSoldiers(Def d) {
        if (level == null) return;
        for (UUID id : d.soldiers) {
            Entity e = level.getEntity(id);
            if (e != null) {
                level.sendParticles(ParticleTypes.POOF, e.getX(), e.getY() + 1, e.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
                e.discard();
            }
        }
        d.soldiers.clear();
    }

    // ─── Place au sol du baraquement (bâtiment 3×3×3) ───

    /** Le baraquement exige un espace 3×3 (sur 3 de haut) dégagé autour de lui. */
    static boolean barracksAreaClear(ServerLevel l, BlockPos pos) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy <= 2; dy++) {
            if (dx == 0 && dz == 0 && dy == 0) continue; // le socle lui-même
            net.minecraft.world.level.block.state.BlockState s = l.getBlockState(pos.offset(dx, dy, dz));
            if (!s.isAir() && !s.canBeReplaced()) return false;
        }
        return true;
    }

    /** Vrai si cette position est dans l'emprise (3×3×3) d'un baraquement déjà posé. */
    static boolean insideBarracks(BlockPos pos) {
        for (Def d : kdefs()) {
            if (d.kind != DefenseBlock.Kind.BARRACKS || d.pos.equals(pos)) continue;
            int dx = pos.getX() - d.pos.getX(), dy = pos.getY() - d.pos.getY(), dz = pos.getZ() - d.pos.getZ();
            if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && dy >= 0 && dy <= 2) return true;
        }
        return false;
    }

    private static ItemStack itemFor(DefenseBlock.Kind k) {
        return switch (k) {
            case ARCHER -> new ItemStack(ModItems.KINGDOM_ARCHER_TOWER_ITEM.get());
            case MAGE -> new ItemStack(ModItems.KINGDOM_MAGE_TOWER_ITEM.get());
            case SHRINE -> new ItemStack(ModItems.KINGDOM_REPAIR_SHRINE_ITEM.get());
            case BARRACKS -> new ItemStack(ModItems.KINGDOM_BARRACKS_ITEM.get());
            case COLLECTOR -> new ItemStack(ModItems.KINGDOM_COLLECTOR_ITEM.get());
            case WORKSHOP -> new ItemStack(ModItems.KINGDOM_WORKSHOP_ITEM.get());
            default -> new ItemStack(blockFor(k).asItem());
        };
    }

    // ─── Achat (boutique du Monolithe) ───

    /** 2.3 — Prix réel d'une défense pour ce joueur (Bâtisseur, Héritage) : le même que la boutique. */
    public static int defensePriceFor(ServerPlayer p, DefenseBlock.Kind k) {
        int cost = KingdomRoles.builderPrice(buyPrice(k.ordinal()), KingdomRoles.present(KingdomRoles.Role.BUILDER));
        if (com.wavesurvivor.horde.renaissance.Heritage.anyone(p.server, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 2))
            cost = Math.max(1, (int) Math.round(cost * 0.85));
        return cost;
    }

    /** 2.3 — Prix réel d'un objet de la boutique (remparts, porte, pièges, Brasier, charge, boussole, engins), remises comprises. */
    public static int itemPriceFor(ServerPlayer p, int type) {
        int cost;
        if (type >= 10 && type <= 15) cost = buyPrice(type - 10);
        else if (type == 20) cost = rampartCost();
        else if (type == 21) cost = gateCost();
        else if (type >= 30 && type <= 34) cost = trapCost(type - 30);
        else if (type == 25 || type == 26) cost = engineCost(type - 25);
        else if (type == 22) cost = chargeCost();
        else if (type == 23) cost = compassCost();
        else if (type == 24) cost = brazierCost();
        else return 0;
        if (type != 22 && type != 23) cost = KingdomRoles.builderPrice(cost, KingdomRoles.present(KingdomRoles.Role.BUILDER));
        if ((type == 20 || type == 21) && KingdomRoles.present(KingdomRoles.Role.BUILDER))
            cost = Math.max(1, (int) Math.round(cost * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.BUILDER, "builder.architect.wall_stone")))));
        if (type != 22 && type != 23 && com.wavesurvivor.horde.renaissance.Heritage.anyone(p.server, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 2))
            cost = Math.max(1, (int) Math.round(cost * 0.85));
        return cost;
    }

    /** 2.3 — Écran Construire : réparer une défense du royaume ; devis de « Tout réparer » {défenses, coût}. */
    public static void repairFromBuild(ServerPlayer p, BlockPos pos) { repair(p, pos); }

    public static int[] kingdomRepairQuote(ServerPlayer p) { return repairQuote(p); }

    public static int repairUnitFor(ServerPlayer p) { return repairCostFor(p); }

    /** 2.3 (6b) — Verrou d'une défense au Kingdom (null = libre) : archers limités, une Tour de guet, Tour arcanique à la Mairie 4. */
    public static String kingdomLock(DefenseBlock.Kind k) {
        if (k == DefenseBlock.Kind.ARCHER && kingdomCount(k) >= archerLimit()) return "build.lock.max";
        if (k == DefenseBlock.Kind.WATCHTOWER && kingdomCount(k) >= 1) return "build.lock.max";
        if (k == DefenseBlock.Kind.ARCANE && KingdomTownHall.tier() < 4) return "build.lock.town";
        if (k == DefenseBlock.Kind.ALARM_BELL && kingdomCount(k) >= 1) return "build.lock.max";
        if (k == DefenseBlock.Kind.GARRISON_BANNER && kingdomCount(k) >= 2) return "build.lock.max";
        if (hearthOnly(k)) return "build.lock.hearth_only";
        return null;
    }

    /** 6c — Bâtiments réservés aux foyers (économie, infirmerie, phare, autel). */
    public static boolean hearthOnly(DefenseBlock.Kind k) {
        return switch (k) {
            case INFIRMARY, SAWMILL, QUARRY, MINE, WAREHOUSE, MARKET, RECALL_BEACON, BLESSING_ALTAR -> true;
            default -> false;
        };
    }

    /** 2.3 (6b) — Prix au Kingdom : Monnaie seule (défenses historiques) ou catalogue complet (nouvelles), remises sur la Monnaie. */
    public static List<KingdomCosts.Cost> kingdomCosts(ServerPlayer p, DefenseBlock.Kind k) {
        if (k.ordinal() < DefenseBlock.Kind.BALLISTA.ordinal()) return List.of(new KingdomCosts.Cost(KingdomTreasury.Res.MONEY, defensePriceFor(p, k)));
        List<KingdomCosts.Cost> out = new ArrayList<>();
        for (KingdomCosts.Cost c : KingdomCosts.cost(KingdomCosts.id(k))) {
            if (c.res() == KingdomTreasury.Res.MONEY) {
                int m = KingdomRoles.builderPrice(c.count(), KingdomRoles.present(KingdomRoles.Role.BUILDER));
                if (com.wavesurvivor.horde.renaissance.Heritage.anyone(p.server, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 2)) m = Math.max(1, (int) Math.round(m * 0.85));
                out.add(new KingdomCosts.Cost(c.res(), m));
            } else out.add(c);
        }
        return out;
    }

    /** 2.3 — Nombre de défenses de ce type dans le royaume. */
    public static int kingdomCount(DefenseBlock.Kind k) {
        int n = 0;
        for (Def d : kdefs()) if (d.kind == k) n++;
        return n;
    }

    /** 2.3 — Une défense posée (écran Construire, liste « Déjà construits »). */
    public record Built(BlockPos pos, DefenseBlock.Kind kind, int level, String variant, float hp, float max) {}

    public static List<Built> kingdomBuilt() {
        List<Built> out = new ArrayList<>();
        for (Def d : kdefs()) {
            float[] hp = KingdomClaim.hpOf(d.pos);
            out.add(new Built(d.pos, d.kind, d.level, d.variant, hp == null ? 1 : hp[0], hp == null ? 1 : hp[1]));
        }
        return out;
    }

    /** 2.3 — Défense « en main » (Déplacer) : on la repose avec son niveau, sa spécialisation et son ordre. */
    public record Carried(DefenseBlock.Kind kind, int level, String variant, String order, BlockPos from) {}

    /** Bloc d'une défense. */
    public static net.minecraft.world.level.block.Block defenseBlock(DefenseBlock.Kind kind) { return blockFor(kind); }

    /**
     * 2.3 — ÉCRAN CONSTRUIRE (Kingdom) : pose une défense à cette position, payée maintenant (ou reposée si {@code carried}).
     * Mêmes règles que la pose à la main : claim, fondations, place libre, limite d'archers. Renvoie null ou la clé du refus.
     */
    public static String kingdomPlace(ServerPlayer p, DefenseBlock.Kind kind, BlockPos pos, Carried carried) {
        if (!KingdomManager.isActive() || KingdomManager.level() == null || p.level() != KingdomManager.level()) return "kingdom.defense_only_kingdom";
        ServerLevel l = KingdomManager.level();
        if (!KingdomClaim.canBuild(p, pos)) return "kingdom.claim_outside";
        String why = footprintProblem(l, kind, pos);
        if (why != null) return why;
        if (carried == null && kingdomLock(kind) != null) return kingdomLock(kind);
        if (carried == null) {
            if (kind.ordinal() < DefenseBlock.Kind.BALLISTA.ordinal()) {
                if (!AltarDefense.trySpend(p, defensePriceFor(p, kind))) return "build.err.money";
            } else {   // 6b : plusieurs ressources du trésor
                List<KingdomCosts.Cost> cost = kingdomCosts(p, kind);
                net.minecraft.world.item.Item cur = AltarDefense.currencyItem();
                if (!KingdomCosts.canAfford(p, cost, cur)) {
                    p.sendSystemMessage(WSLang.c("kingdom.need").copy().append(KingdomCosts.missing(p, cost, cur)));
                    return "";
                }
                KingdomCosts.take(p, cost, cur);
            }
        }
        l.setBlock(pos, blockFor(kind).defaultBlockState(), 3);
        register(l, pos, kind, p);
        Def d = DEFS.get(key(pos));
        if (d == null) return "kingdom.defense_space";
        KingdomClaim.track(pos, l.getBlockState(pos));
        if (carried != null) {
            if (carried.level() > 1) applyLevel(d, carried.level(), carried.level() >= 3 ? carried.variant() : "");
            d.order = carried.order() == null || carried.order().isEmpty() ? "hold" : carried.order();
        } else {
            com.wavesurvivor.horde.kingdom.vocation.VocationXp.award(p, KingdomRoles.Role.BUILDER, "build");
        }
        return null;
    }

    /** Emprise libre, fondations et accès (pose depuis l'écran Construire). */
    public static String footprintProblem(net.minecraft.world.level.Level l, DefenseBlock.Kind kind, BlockPos pos) {
        if (!l.getBlockState(pos).canBeReplaced()) return "build.err.blocked";
        for (BlockPos c : colliderPositions(kind, pos)) if (!l.getBlockState(c).canBeReplaced()) return kind == DefenseBlock.Kind.BARRACKS ? "kingdom.barracks_space" : "kingdom.defense_space";
        return foundationProblem(l, kind, pos, 2);
    }

    /** 2.3 — Déplacer (Kingdom, hors Assaut) : la défense est retirée sans remboursement et passe « en main ». */
    public static Carried kingdomPickUp(ServerPlayer p, BlockPos pos) {
        if (!KingdomManager.isActive() || KingdomManager.phase() == KingdomManager.Phase.ASSAULT) return null;
        Def d = DEFS.get(key(pos));
        if (d == null || level == null || p.level() != level) return null;
        Carried c = new Carried(d.kind, d.level, d.variant, d.order, d.pos);
        demolishing = true;
        try {
            level.removeBlock(d.pos, false);
        } finally { demolishing = false; }
        return c;
    }

    /** 2.3 — Déplacer (foyer, hors assaut) : idem pour une défense de foyer (son stockage tombe au sol). */
    public static Carried hearthPickUp(ServerLevel l, BlockPos pos, com.wavesurvivor.horde.build.BuildingOwner owner) {
        Def d = hearthDef(l, pos);
        if (d == null || !owner.equals(d.owner)) return null;
        Carried c = new Carried(d.kind, d.level, d.variant, d.order, d.pos);
        demolishing = true;
        try {
            l.removeBlock(d.pos, false);
        } finally { demolishing = false; }
        if (DEFS.containsKey(d.key())) unregisterHearth(l, d);
        return c;
    }

    /** 2.3 — Après {@link #registerHearth} : la défense reposée retrouve son niveau, sa spécialisation et son ordre. */
    public static void hearthRestoreCarried(ServerLevel l, BlockPos pos, Carried c) {
        Def d = hearthDef(l, pos);
        if (d == null || c == null) return;
        if (c.level() > 1) withCtx(l, d.owner, () -> applyLevel(d, c.level(), c.level() >= 3 ? c.variant() : ""));
        d.order = c.order() == null || c.order().isEmpty() ? "hold" : c.order();
    }

    public static void buy(ServerPlayer p, int type) {
        if (!KingdomManager.isActive()) {
            p.displayClientMessage(WSLang.c("kingdom.defense_only_kingdom"), true);
            return;
        }
        if (type == 40 || type == 41) {   // 2.3 (6b) : Herse (×3) et Pieux, au prix du catalogue
            String id = type == 40 ? "portcullis" : "stakes";
            List<KingdomCosts.Cost> cost = KingdomCosts.cost(id);
            net.minecraft.world.item.Item cur = AltarDefense.currencyItem();
            if (!KingdomCosts.canAfford(p, cost, cur)) { p.sendSystemMessage(WSLang.c("kingdom.need").copy().append(KingdomCosts.missing(p, cost, cur))); return; }
            KingdomCosts.take(p, cost, cur);
            ItemStack it = new ItemStack(type == 40 ? ModItems.KINGDOM_PORTCULLIS_ITEM.get() : ModItems.KINGDOM_STAKES_ITEM.get(), KingdomCosts.count(id));
            String name = it.getHoverName().getString();
            if (!p.getInventory().add(it)) p.drop(it, false);
            p.displayClientMessage(WSLang.c("kingdom.defense_bought", name), true);
            return;
        }
        int cost;
        ItemStack item;
        if (type >= 10 && type <= 15) {                       // défenses (15 = Atelier de Réparation)
            cost = buyPrice(type - 10);
            item = itemFor(DefenseBlock.Kind.values()[type - 10]);
        } else if (type == 20) {                              // blocs de rempart
            cost = rampartCost();
            item = new ItemStack(ModItems.KINGDOM_RAMPART_ITEM.get(), rampartCount());
        } else if (type == 21) {                              // porte de rempart
            cost = gateCost();
            item = new ItemStack(ModItems.KINGDOM_GATE_ITEM.get());
        } else if (type >= 30 && type <= 34) {                // pièges
            cost = trapCost(type - 30);
            item = new ItemStack(trapItem(type - 30));
        } else if (type == 25 || type == 26) {                // engins de siège de la Faille (catapulte / baliste céleste)
            if (!com.wavesurvivor.horde.rift.RiftManager.isActive()) {
                p.displayClientMessage(WSLang.c("rift.engine.only_rift"), true);
                return;
            }
            cost = engineCost(type - 25);
            item = new ItemStack(type == 25 ? ModItems.SIEGE_CATAPULT_ITEM.get() : ModItems.SIEGE_BALLISTA_ITEM.get());
        } else if (type == 22) {                              // charge de démolition (Bâtisseur, 1 par vague)
            if (!KingdomRoles.has(p, KingdomRoles.Role.BUILDER)) {
                p.displayClientMessage(WSLang.c("kingdom.charge.builder_only"), true);
                return;
            }
            if (KingdomDemolition.boughtThisWave()) {
                p.displayClientMessage(WSLang.c("kingdom.charge.one_per_wave"), true);
                return;
            }
            cost = chargeCost();
            item = new ItemStack(ModItems.DEMOLITION_CHARGE.get());
        } else if (type == 23) {                              // Boussole du Royaume (réglable depuis la carte)
            cost = compassCost();
            item = new ItemStack(ModItems.KINGDOM_COMPASS.get());
        } else if (type == 24) {                              // Brasier des Offrandes (+ bois et pierre du trésor)
            cost = brazierCost();
            item = new ItemStack(ModItems.OFFERING_BRAZIER_ITEM.get());
        } else {
            return;
        }
        // Bâtisseur présent : défenses, remparts, portes et pièges -20 %
        if (type != 22 && type != 23) cost = KingdomRoles.builderPrice(cost, KingdomRoles.present(KingdomRoles.Role.BUILDER));
        if ((type == 20 || type == 21) && KingdomRoles.present(KingdomRoles.Role.BUILDER)) { // talent Architecte : murs et portes moins chers
            cost = Math.max(1, (int) Math.round(cost * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.BUILDER, "builder.architect.wall_stone")))));
        }
        // Héritage — Seigneur 2 : défenses et remparts −15 %
        if (type != 22 && type != 23 && com.wavesurvivor.horde.renaissance.Heritage.anyone(p.server, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 2)) {
            cost = Math.max(1, (int) Math.round(cost * 0.85));
        }
        if (type == 24 && KingdomTreasury.active() && (!KingdomTreasury.has(KingdomTreasury.Res.WOOD, brazierWood())
                || !KingdomTreasury.has(KingdomTreasury.Res.STONE, brazierStone()))) {
            p.displayClientMessage(WSLang.c("kingdom.brazier.need_res", brazierWood(), brazierStone()), true);
            return;
        }
        if (!AltarDefense.trySpend(p, cost)) return;
        if (type == 24 && KingdomTreasury.active()) {
            KingdomTreasury.spend(KingdomTreasury.Res.WOOD, brazierWood());
            KingdomTreasury.spend(KingdomTreasury.Res.STONE, brazierStone());
        }
        if (type == 22) KingdomDemolition.markBought();
        String name = item.getHoverName().getString();
        if (!p.getInventory().add(item)) p.drop(item, false);
        if (type != 22 && type != 23 && type != 24) com.wavesurvivor.horde.kingdom.vocation.VocationXp.award(p, KingdomRoles.Role.BUILDER, "build");
        p.displayClientMessage(WSLang.c("kingdom.defense_bought", name), true);
        p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 1f, 1f);
    }

    /** Prix : 16 blocs de rempart, une porte de rempart, les 5 pièges (PICS, FEU, GIVRE, EXPLOSIF, COLLET). */
    /** Rempart : 8 segments (3 blocs de haut chacun) pour 10 — peu cher, on en pose beaucoup (valeurs livrées). */
    public static int rampartCost() { return KingdomCosts.price("rampart"); }
    public static int rampartCount() { return KingdomCosts.count("rampart"); }
    public static int gateCost() { return KingdomCosts.price("gate"); }
    /** Charge de démolition du Bâtisseur (20). */
    public static int chargeCost() { return KingdomCosts.price("demolition_charge"); }
    /** Boussole du Royaume (64). */
    public static int compassCost() { return KingdomCosts.price("kingdom_compass"); }
    /** Pièges (10, 12, 14, 16, 12). */
    public static int trapCost(int i) { return KingdomCosts.price(KingdomCosts.TRAP_IDS[i]); }
    /** Faille : catapulte (90) et baliste céleste (70). */
    public static int engineCost(int i) { return KingdomCosts.price(KingdomCosts.ENGINE_IDS[i]); }
    private static final float GATE_HP = 500f;

    private static net.minecraft.world.item.Item trapItem(int i) {
        return switch (i) {
            case 0 -> ModItems.KINGDOM_TRAP_SPIKES_ITEM.get();
            case 1 -> ModItems.KINGDOM_TRAP_FIRE_ITEM.get();
            case 2 -> ModItems.KINGDOM_TRAP_FROST_ITEM.get();
            case 3 -> ModItems.KINGDOM_TRAP_EXPLOSIVE_ITEM.get();
            default -> ModItems.KINGDOM_TRAP_SNARE_ITEM.get();
        };
    }

    // ─── Portes de rempart ───

    private static final class Gate {
        final List<BlockPos> parts;
        final BlockPos base;
        boolean open;

        Gate(BlockPos base, List<BlockPos> parts) {
            this.base = base;
            this.parts = parts;
        }
    }

    private static final List<Gate> GATES = new ArrayList<>();
    private static final java.util.Set<BlockPos> TRAPS = new java.util.HashSet<>();

    static void registerGate(ServerLevel l, BlockPos base, List<BlockPos> parts) {
        if (!bind(l)) return;
        List<BlockPos> copy = new ArrayList<>();
        for (BlockPos q : parts) copy.add(q.immutable());
        GATES.add(new Gate(base.immutable(), copy));
        KingdomClaim.trackGroup(copy, GATE_HP);
        KingdomLeftovers.track(l, copy);
    }

    /** Une partie de porte a disparu (cassée, détruite) : toute la porte s'effondre. */
    static void gateBroken(BlockPos pos) {
        Gate g = null;
        for (Gate x : GATES) if (x.parts.contains(pos)) { g = x; break; }
        if (g == null || level == null) return;
        GATES.remove(g);
        for (BlockPos q : g.parts) {
            KingdomClaim.untrack(q);
            if (level.getBlockState(q).getBlock() instanceof GatePartBlock) level.removeBlock(q, false);
        }
        level.sendParticles(ParticleTypes.POOF, g.base.getX() + 0.5, g.base.getY() + 1.5, g.base.getZ() + 0.5, 30, 1, 1, 1, 0.02);
        level.playSound(null, g.base, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.2f, 0.8f);
    }

    /** Fermeture de sécurité : dès qu'un monstre approche (4 blocs) d'une porte ouverte, elle se referme. */
    private static void tickGates() {
        for (Gate g : new ArrayList<>(GATES)) {
            if (g.open && foeNear(g, 4)) setGate(g, false);
        }
    }

    private static boolean foeNear(Gate g, double r) {
        Vec3 c = Vec3.atCenterOf(g.base.above());
        return !level.getEntitiesOfClass(Mob.class, new AABB(c, c).inflate(r, 2, r), TrapBlock::isHostile).isEmpty();
    }

    /** Ouvre / ferme : seule la colonne centrale s'ouvre (passage de 1 × 3), les montants latéraux restent en place. */
    private static void setGate(Gate g, boolean open) {
        g.open = open;
        for (BlockPos q : g.parts) {
            if (q.getX() != g.base.getX() || q.getZ() != g.base.getZ()) continue; // montants : toujours fermés
            var st = level.getBlockState(q);
            if (st.getBlock() instanceof GatePartBlock) level.setBlock(q, st.setValue(GatePartBlock.OPEN, open), 3);
        }
        level.playSound(null, g.base, open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 1.2f, 0.7f);
        level.sendParticles(ParticleTypes.CLOUD, g.base.getX() + 0.5, g.base.getY() + 1.5, g.base.getZ() + 0.5, 8, 0.2, 0.8, 0.2, 0.01);
    }

    /** Clic droit sur la porte : ouvrir / fermer (ouverture refusée si un monstre est à moins de 5 blocs). */
    static void toggleGate(ServerPlayer p, BlockPos pos) {
        Gate g = null;
        for (Gate x : GATES) if (x.parts.contains(pos)) { g = x; break; }
        if (g == null || level == null) return;
        if (!g.open && foeNear(g, 5)) {
            p.displayClientMessage(WSLang.c("kingdom.gate_blocked"), true);
            return;
        }
        setGate(g, !g.open);
        p.displayClientMessage(WSLang.c(g.open ? "kingdom.gate_opened" : "kingdom.gate_closed"), true);
    }

    // ─── Pièges ───

    static void registerTrap(ServerLevel l, BlockPos pos) {
        if (!KingdomManager.isActive() || !bind(l)) return;
        TRAPS.add(pos.immutable());
        KingdomLeftovers.track(l, pos.immutable());
    }

    static void unregisterTrap(BlockPos pos) {
        TRAPS.remove(pos);
    }

    // ─── Réparation (Maj + clic droit) ───

    /** Coût d'une réparation (25 % des PV max ; 4 livré). */
    public static int repairBase() { return KingdomCosts.price("repair"); }

    static void repair(ServerPlayer p, BlockPos pos) {
        Def hrep = hearthDef(p.level(), pos);
        if (hrep != null) { hearthAction(p, hrep, "repair", ""); return; }
        float[] hp = KingdomClaim.hpOf(pos);
        if (hp == null || !DEFS.containsKey(key(pos))) {
            p.displayClientMessage(WSLang.c("kingdom.defense_inactive"), true);
            return;
        }
        if (hp[0] >= hp[1] - 0.5f) {
            p.displayClientMessage(WSLang.c("kingdom.defense_full"), true);
            return;
        }
        // Contrepartie du Bâtisseur : réparations +25 %
        int repairCost = KingdomRoles.present(KingdomRoles.Role.BUILDER) ? (int) Math.ceil(repairBase() * 1.25 * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.BUILDER, "builder.restorer.repair_discount")))) : repairBase();
        // Pierre de Fondation (relique) : réparations −25 % (−37 / −50 % aux niveaux II / III)
        int fondation = com.wavesurvivor.item.RelicEffects.bestLevel(p.server, com.wavesurvivor.registry.ModItems.PIERRE_FONDATION.get());
        if (fondation > 0) {
            repairCost = Math.max(1, (int) Math.round(repairCost * (1.0 - 0.25 * com.wavesurvivor.item.RelicEffects.mult(fondation))));
        }
        repairCost = Math.max(1, (int) Math.round(repairCost * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.QUARTERMASTER, "quartermaster.stewardship.supplies")))));
        if (com.wavesurvivor.horde.renaissance.Heritage.has(p, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 8)) repairCost = Math.max(1, (int) Math.round(repairCost * 0.75)); // Seigneur 8 : réparations −25 %
        if (!AltarDefense.trySpend(p, repairCost)) return;
        KingdomClaim.heal(pos, hp[1] * 0.25f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 15, 0.5, 0.6, 0.5, 0);
        level.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6f, 1.4f);
        com.wavesurvivor.horde.kingdom.vocation.VocationXp.award(p, KingdomRoles.Role.BUILDER, "repair");
        p.displayClientMessage(WSLang.c("kingdom.defense_repaired", Math.round(hp[0]), Math.round(hp[1])), true);
    }

    // ─── Amélioration (clic droit) ───

    // ─── Fiche de défense (clic droit) ───

    /**
     * Mairie › « Tout réparer » : répare toutes les défenses abîmées par tranches de 25 % (même prix qu'une réparation
     * à la main), les plus endommagées d'abord ; s'arrête si le trésor ne suffit plus.
     */
    public static void repairAll(ServerPlayer p) {
        if (level == null) return;
        List<Def> hurt = new ArrayList<>();
        for (Def d : kdefs()) {
            float[] hp = KingdomClaim.hpOf(d.pos);
            if (hp != null && hp[0] < hp[1] - 0.5f) hurt.add(d);
        }
        if (hurt.isEmpty()) {
            p.displayClientMessage(WSLang.c("kingdom.repair_all_none"), true);
            return;
        }
        // 1er clic : annonce du coût total ; 2e clic dans les 10 s : réparation
        long now = level.getGameTime();
        Long asked = REPAIR_CONFIRM.get(p.getUUID());
        if (asked == null || now - asked > 200) {
            int chunks = 0;
            for (Def d : hurt) {
                float[] hp = KingdomClaim.hpOf(d.pos);
                chunks += Math.min(4, (int) Math.ceil((hp[1] - hp[0]) / Math.max(1f, hp[1] * 0.25f)));
            }
            REPAIR_CONFIRM.put(p.getUUID(), now);
            p.sendSystemMessage(WSLang.c("kingdom.repair_all_quote", hurt.size(), chunks * repairCostFor(p)));
            return;
        }
        REPAIR_CONFIRM.remove(p.getUUID());
        hurt.sort((a, b) -> {
            float[] ha = KingdomClaim.hpOf(a.pos), hb = KingdomClaim.hpOf(b.pos);
            return Float.compare(ha[0] / Math.max(1f, ha[1]), hb[0] / Math.max(1f, hb[1]));
        });
        int unit = repairCostFor(p), spent = 0, fixed = 0;
        boolean broke = false;
        for (Def d : hurt) {
            float[] hp = KingdomClaim.hpOf(d.pos);
            boolean touched = false;
            int chunks = 0;
            while (hp != null && hp[0] < hp[1] - 0.5f && chunks++ < 4) {
                if (!AltarDefense.trySpend(p, unit)) { broke = true; break; }
                spent += unit;
                KingdomClaim.heal(d.pos, hp[1] * 0.25f);
                touched = true;
                hp = KingdomClaim.hpOf(d.pos);
            }
            if (touched) {
                fixed++;
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, d.pos.getX() + 0.5, d.pos.getY() + 1.2, d.pos.getZ() + 0.5, 15, 0.5, 0.6, 0.5, 0);
            }
            if (broke) break;
        }
        if (fixed > 0) level.playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7f, 1.3f);
        p.sendSystemMessage(WSLang.c(broke ? "kingdom.repair_all_partial" : "kingdom.repair_all_done", fixed, hurt.size(), spent));
    }

    /** 2.1 — Tuto : devis de « Tout réparer » sans rien faire : {défenses abîmées, coût total}. */
    static int[] repairQuote(ServerPlayer p) {
        int n = 0, chunks = 0;
        for (Def d : kdefs()) {
            float[] hp = KingdomClaim.hpOf(d.pos);
            if (hp == null || hp[0] >= hp[1] - 0.5f) continue;
            n++;
            chunks += Math.min(4, (int) Math.ceil((hp[1] - hp[0]) / Math.max(1f, hp[1] * 0.25f)));
        }
        return new int[]{n, n == 0 ? 0 : chunks * repairCostFor(p)};
    }

    /** 2.1 — Tuto : prix de la défense la moins chère. */
    static int cheapestBuy() {
        int m = Integer.MAX_VALUE;
        for (DefenseBlock.Kind k : DefenseBlock.Kind.values()) m = Math.min(m, KingdomCosts.buyPrice(k));
        return m;
    }

    /** Coût d'une réparation de 25 % pour ce joueur (Bâtisseur, Pierre de Fondation). */
    static int repairCostFor(ServerPlayer p) {
        int c = KingdomRoles.present(KingdomRoles.Role.BUILDER) ? (int) Math.ceil(repairBase() * 1.25 * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.BUILDER, "builder.restorer.repair_discount")))) : repairBase();
        int f = com.wavesurvivor.item.RelicEffects.bestLevel(p.server, com.wavesurvivor.registry.ModItems.PIERRE_FONDATION.get());
        if (f > 0) c = Math.max(1, (int) Math.round(c * (1.0 - 0.25 * com.wavesurvivor.item.RelicEffects.mult(f))));
        c = Math.max(1, (int) Math.round(c * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.QUARTERMASTER, "quartermaster.stewardship.supplies")))));
        return com.wavesurvivor.horde.renaissance.Heritage.has(p, com.wavesurvivor.horde.renaissance.Heritage.Branch.LORD, 8) ? Math.max(1, (int) Math.round(c * 0.75)) : c; // Seigneur 8 : réparations −25 %
    }

    /** Un soldat de baraquement au hasard (ultime Garde d'élite) ; null s'il n'y en a aucun. */
    public static Mob randomSoldier() {
        List<Mob> all = new ArrayList<>();
        for (Def d : kdefs()) for (UUID id : d.soldiers) if (level != null && level.getEntity(id) instanceof Mob m && m.isAlive()) all.add(m);
        return all.isEmpty() ? null : all.get(level.random.nextInt(all.size()));
    }

    /** Ultime Dernier carré : tous les baraquements reproduisent leurs soldats tombés sans attendre. */
    public static void reviveSoldiers() {
        for (Def d : kdefs()) {
            if (d.kind != DefenseBlock.Kind.BARRACKS) continue;
            d.filled = false;
            d.nextSpawn = 0;
        }
    }

    /** Coût du niveau 2, avec la remise du Bâtisseur (talent Architecte) quand il est là. */
    private static List<KingdomCosts.Cost> upgradeCosts(Def d) {
        List<KingdomCosts.Cost> base = KingdomCosts.upgradeToLevel2(d.kind);
        double off = KingdomRoles.present(KingdomRoles.Role.BUILDER) ? Math.min(0.9, Voc.pct(KingdomRoles.Role.BUILDER, "builder.architect.upgrade_discount")) : 0;
        if (off <= 0) return base;
        List<KingdomCosts.Cost> out = new ArrayList<>();
        for (KingdomCosts.Cost c : base) out.add(new KingdomCosts.Cost(c.res(), Math.max(1, (int) Math.round(c.count() * (1.0 - off)))));
        return out;
    }

    /** Remboursement au démontage : 50 % de l'achat et des améliorations, par ressource. */
    private static java.util.EnumMap<KingdomTreasury.Res, Integer> refundOf(Def d) {
        return refundOf(d, Math.max(0.5, Voc.pct(KingdomRoles.Role.BUILDER, "builder.restorer.dismantle_refund")));
    }

    /** Remboursement d'un bâtiment : {@code share} = part du coût rendue (0,5 au démontage ; talent Restaurateur : plus). */
    private static java.util.EnumMap<KingdomTreasury.Res, Integer> refundOf(Def d, double share) {
        java.util.EnumMap<KingdomTreasury.Res, Integer> r = new java.util.EnumMap<>(KingdomTreasury.Res.class);
        for (KingdomCosts.Cost c : KingdomCosts.cost(KingdomCosts.id(d.kind))) r.merge(c.res(), c.count(), Integer::sum);
        if (d.level >= 2) for (KingdomCosts.Cost c : KingdomCosts.upgradeToLevel2(d.kind)) r.merge(c.res(), c.count(), Integer::sum);
        if (d.level >= 3 && !d.variant.isEmpty()) for (KingdomCosts.Cost c : KingdomCosts.variantCost(d.kind, d.variant)) r.merge(c.res(), c.count(), Integer::sum);
        r.replaceAll((k, v) -> (int) (v * share));
        return r;
    }

    private static List<com.wavesurvivor.network.DefenseSheetPackets.Cost> sheetCosts(ServerPlayer p, List<KingdomCosts.Cost> l) {
        net.minecraft.world.item.Item cur = AltarDefense.currencyItem();
        List<com.wavesurvivor.network.DefenseSheetPackets.Cost> out = new ArrayList<>();
        for (KingdomCosts.Cost c : l) out.add(new com.wavesurvivor.network.DefenseSheetPackets.Cost(c.res().ordinal(), c.count(), KingdomCosts.have(p, c, cur)));
        return out;
    }

    /** Ouvre (ou rafraîchit) la fiche de la défense pour ce joueur. */
    public static void sendSheet(ServerPlayer p, BlockPos pos) {
        Def hd = hearthDef(p.level(), pos);
        if (hd != null) { hearthSheet(p, hd); return; }
        Def d = DEFS.get(key(pos));
        if (d == null || level == null) {
            p.displayClientMessage(WSLang.c("kingdom.defense_inactive"), true);
            return;
        }
        float[] hp = KingdomClaim.hpOf(pos);
        List<com.wavesurvivor.network.DefenseSheetPackets.Cost> next = d.level == 1 ? sheetCosts(p, upgradeCosts(d)) : List.of();
        List<com.wavesurvivor.network.DefenseSheetPackets.Variant> vs = new ArrayList<>();
        if (d.level == 2) {
            for (String v : KingdomCosts.variants(d.kind)) {
                vs.add(new com.wavesurvivor.network.DefenseSheetPackets.Variant(v, sheetCosts(p, KingdomCosts.variantCost(d.kind, v))));
            }
        }
        int refund = refundOf(d).values().stream().mapToInt(Integer::intValue).sum();
        int max = 2 + d.level + ("paladins".equals(d.variant) ? 1 : 0) + commanderSoldiers(d);
        com.wavesurvivor.network.NetworkHandler.CHANNEL.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> p),
                new com.wavesurvivor.network.DefenseSheetPackets.Sheet(pos, d.kind.ordinal(), d.level, d.variant,
                        hp == null ? 0 : hp[0], hp == null ? 0 : hp[1], KingdomTownHall.tier(), repairCostFor(p), refund,
                        next, vs, d.order, d.soldiers.size(), d.kind == DefenseBlock.Kind.BARRACKS ? max : 0));
    }

    /** Action choisie dans la fiche (revalidée côté serveur), puis fiche rafraîchie. */
    public static void sheetAction(ServerPlayer p, BlockPos pos, String action, String arg) {
        Def hd = hearthDef(p.level(), pos);
        if (hd != null) { hearthAction(p, hd, action, arg); return; }
        Def d = DEFS.get(key(pos));
        if (d == null || level == null || p.level() != level || p.distanceToSqr(Vec3.atCenterOf(pos)) > 12 * 12) return;
        switch (action) {
            case "upgrade" -> upgrade(p, pos);
            case "variant" -> chooseVariant(p, pos, arg);
            case "repair" -> repair(p, pos);
            case "order" -> {
                if (d.kind == DefenseBlock.Kind.BARRACKS && "follow".equals(arg)) {
                    // Ordre réservé au Commandant : les soldats l'escortent
                    if (!KingdomRoles.has(p, KingdomRoles.Role.COMMANDER)) {
                        p.displayClientMessage(WSLang.c("kingdom.order_commander_only"), true);
                    } else {
                        d.order = "follow";
                        d.follow = p.getUUID();
                        p.displayClientMessage(WSLang.c("kingdom.order_set", WSLang.t("kingdom.order.follow")), true);
                    }
                } else if (d.kind == DefenseBlock.Kind.BARRACKS && ("hold".equals(arg) || "monolith".equals(arg) || "patrol".equals(arg))) {
                    d.order = arg;
                    d.follow = null;
                    p.displayClientMessage(WSLang.c("kingdom.order_set", WSLang.t("kingdom.order." + arg)), true);
                }
            }
            case "open" -> { DefenseBlock.openStorage(p, pos); return; }
            case "special" -> { if (d.kind == DefenseBlock.Kind.ALARM_BELL) recallGarrison(p, d); }
            case "demolish" -> {
                var refund = refundOf(d);
                if (KingdomTreasury.active()) refund.forEach((res, n) -> { if (n > 0) KingdomTreasury.refund(res, n); });
                int total = refund.values().stream().mapToInt(Integer::intValue).sum();
                level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 20, 0.8, 0.8, 0.8, 0.02);
                demolishing = true;
                level.destroyBlock(pos, false);
                demolishing = false;
                p.displayClientMessage(WSLang.c("kingdom.demolished", total), true);
                p.closeContainer();
                return;
            }
            default -> { return; }
        }
        sendSheet(p, pos);
    }

    // ─── Amélioration (clic droit) ───

    static void upgrade(ServerPlayer p, BlockPos pos) {
        Def d = DEFS.get(key(pos));
        if (d == null) {
            p.displayClientMessage(WSLang.c("kingdom.defense_inactive"), true);
            return;
        }
        if (d.level >= 3) {
            p.displayClientMessage(WSLang.c("kingdom.defense_max"), true);
            return;
        }
        net.minecraft.world.item.Item cur = AltarDefense.currencyItem();
        if (d.level == 1) {
            // Niveau 2 : ressources cohérentes avec la défense ; Mairie niveau 2 requise
            if (KingdomTownHall.tier() < 2) {
                p.displayClientMessage(WSLang.c("kingdom.need_town", 2), true);
                return;
            }
            List<KingdomCosts.Cost> cost = upgradeCosts(d);
            if (!KingdomCosts.canAfford(p, cost, cur)) {
                p.sendSystemMessage(WSLang.c("kingdom.need").copy().append(KingdomCosts.missing(p, cost, cur)));
                return;
            }
            KingdomCosts.take(p, cost, cur);
            applyLevel(d, 2, "");
            com.wavesurvivor.horde.kingdom.vocation.VocationXp.award(p, KingdomRoles.Role.BUILDER, "upgrade");
            p.displayClientMessage(WSLang.c("kingdom.defense_upgraded", d.level), true);
            return;
        }
        // Niveau 3 : choix d'une spécialisation (Mairie niveau 3 requise) — depuis la fiche de la défense
        if (KingdomTownHall.tier() < 3) {
            p.displayClientMessage(WSLang.c("kingdom.need_town", 3), true);
            return;
        }
        sendSheet(p, pos);
    }

    /** Propose les spécialisations dans le chat : boutons cliquables (survol = effet + coût). */
    private static void offerVariants(ServerPlayer p, Def d, net.minecraft.world.item.Item cur) {
        p.sendSystemMessage(WSLang.c("kingdom.variant_choose"));
        net.minecraft.network.chat.MutableComponent line = net.minecraft.network.chat.Component.literal("  ");
        for (String v : KingdomCosts.variants(d.kind)) {
            net.minecraft.network.chat.MutableComponent hover = WSLang.c("kingdom.variant.desc." + v).copy()
                    .append(net.minecraft.network.chat.Component.literal("\n\n")).append(WSLang.c("kingdom.cost"));
            for (KingdomCosts.Cost c : KingdomCosts.variantCost(d.kind, v)) {
                int have = KingdomCosts.have(p, c, cur);
                hover.append(net.minecraft.network.chat.Component.literal("\n " + (have >= c.count() ? "§a" : "§c") + c.count() + "× §f"))
                        .append(c.isCurrency() ? new ItemStack(cur).getHoverName() : c.label());
            }
            String cmd = "/wavesurvivor kvariant " + d.pos.getX() + " " + d.pos.getY() + " " + d.pos.getZ() + " " + v;
            line.append(net.minecraft.network.chat.Component.literal("§e§l[" + WSLang.t("kingdom.variant." + v) + "]").withStyle(st -> st
                    .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, cmd))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, hover))));
            line.append(net.minecraft.network.chat.Component.literal("  "));
        }
        p.sendSystemMessage(line);
    }

    /** Clic sur une spécialisation (commande /wavesurvivor kvariant x y z v). */
    public static void chooseVariant(ServerPlayer p, BlockPos pos, String v) {
        Def hd = hearthDef(p.level(), pos);
        if (hd != null) { hearthAction(p, hd, "variant", v); return; }
        Def d = DEFS.get(key(pos));
        if (d == null || level == null || p.distanceToSqr(Vec3.atCenterOf(pos)) > 12 * 12) {
            p.displayClientMessage(WSLang.c("kingdom.defense_inactive"), true);
            return;
        }
        if (d.level != 2 || !java.util.Arrays.asList(KingdomCosts.variants(d.kind)).contains(v)) return;
        if (KingdomTownHall.tier() < 3) {
            p.displayClientMessage(WSLang.c("kingdom.need_town", 3), true);
            return;
        }
        net.minecraft.world.item.Item cur = AltarDefense.currencyItem();
        List<KingdomCosts.Cost> cost = KingdomCosts.variantCost(d.kind, v);
        if (KingdomRoles.present(KingdomRoles.Role.BUILDER) && Voc.has(KingdomRoles.Role.BUILDER, "builder.architect.free_last_level")) cost = List.of(); // talent Architecte : dernier niveau offert
        if (!KingdomCosts.canAfford(p, cost, cur)) {
            p.sendSystemMessage(WSLang.c("kingdom.need").copy().append(KingdomCosts.missing(p, cost, cur)));
            return;
        }
        KingdomCosts.take(p, cost, cur);
        applyLevel(d, 3, v);
        com.wavesurvivor.network.EventFeedPacket.toPlayer(p, net.minecraft.network.chat.Component.literal(WSLang.t("kingdom.variant_done", WSLang.t("kingdom.variant." + v)).replaceAll("§.", "")),
                "minecraft:nether_star", com.wavesurvivor.network.EventFeedPacket.KINGDOM, false);
    }

    /** Passe une défense au niveau donné (et sa spécialisation) : rendu, soldats, effets visuels. */
    private static void applyLevel(Def d, int lvl, String variant) {
        BlockPos pos = d.pos;
        int gained = lvl - d.level;
        d.level = lvl;
        d.variant = variant == null ? "" : variant;
        // +100 PV max par niveau gagné (et soignée d'autant)
        if (gained > 0) KingdomClaim.addDefenseMaxHp(pos, 100f * gained);
        if (level.getBlockEntity(pos) instanceof DefenseBlockEntity be) {
            be.setDefLevel(d.level);   // rendu 3D mis à jour
            be.setVariant(d.variant);
        }
        // Baraquement : les soldats déjà présents passent aussitôt aux stats du nouveau niveau (et sont soignés)
        if (d.kind == DefenseBlock.Kind.BARRACKS) {
            for (UUID id : d.soldiers) {
                if (!(level.getEntity(id) instanceof com.wavesurvivor.entity.KingdomSoldier s)) continue;
                applySoldierStats(s, d);
                s.setHealth(s.getMaxHealth());
            }
        }
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 30, 0.4, 0.6, 0.4, 0.2);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8f, 1.2f);
    }

    /** Soldats en plus d'un baraquement grâce au Commandant : à partir du niveau réglé dans vocations.json (talent : dès le niveau 1). */
    private static int commanderSoldiers(Def d) {
        if (!KingdomRoles.present(KingdomRoles.Role.COMMANDER)) return 0;
        int minLevel = (int) Voc.base(KingdomRoles.Role.COMMANDER, "soldierMinBarracksLevel", 2);
        if (d.level < minLevel && !Voc.has(KingdomRoles.Role.COMMANDER, "commander.discipline.early_soldier")) return 0;
        return (int) Voc.base(KingdomRoles.Role.COMMANDER, "soldiersPerBarracks", 1);
    }

    /** Stats d'un soldat selon le niveau et la spécialisation du baraquement. */
    private static void applySoldierStats(com.wavesurvivor.entity.KingdomSoldier s, Def d) {
        double hp = 16 + 8 * d.level, atk = 4 + d.level, armor = 0, speed = 0.32;
        hp *= 1.0 + Voc.pct(KingdomRoles.Role.COMMANDER, "commander.discipline.soldier_hp");   // talents Discipline
        atk *= 1.0 + Voc.pct(KingdomRoles.Role.COMMANDER, "commander.discipline.soldier_damage");
        if (Voc.has(KingdomRoles.Role.COMMANDER, "commander.battlefield.no_knockback")) {   // talent Champ de bataille
            var kb = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null) kb.setBaseValue(1.0);
        }
        switch (d.variant) {
            case "guards" -> { hp *= 2.0; armor = 8; }
            case "berserkers" -> { atk *= 1.5; speed = 0.38; }
            default -> { }
        }
        var a = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (a != null) a.setBaseValue(hp);
        a = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        if (a != null) a.setBaseValue(atk);
        a = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
        if (a != null) a.setBaseValue(armor);
        a = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (a != null) a.setBaseValue(speed);
    }

    private static void upgradeLegacyUnused(ServerPlayer p, BlockPos pos) {
        Def d = DEFS.get(key(pos));
        if (d == null) return;
        int cost = UPGRADE[d.level];
        if (!AltarDefense.trySpend(p, cost)) return;
        d.level++;
        if (level.getBlockEntity(pos) instanceof DefenseBlockEntity be) be.setDefLevel(d.level); // rendu 3D mis à jour
        // Baraquement : les soldats déjà présents passent aussitôt aux stats du nouveau niveau (et sont soignés)
        if (d.kind == DefenseBlock.Kind.BARRACKS) {
            for (UUID id : d.soldiers) {
                if (!(level.getEntity(id) instanceof com.wavesurvivor.entity.KingdomSoldier s)) continue;
                var maxHp = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                if (maxHp != null) maxHp.setBaseValue(16 + 8 * d.level);
                var atk = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
                if (atk != null) atk.setBaseValue(4 + d.level);
                s.setHealth(s.getMaxHealth());
            }
        }
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5, 30, 0.4, 0.6, 0.4, 0.2);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8f, 1.2f);
        p.displayClientMessage(WSLang.c("kingdom.defense_upgraded", d.level), true);
    }

    // ─── Tick (appelé par KingdomManager) ───

    static void tick(long now) {
        if (level == null) return;
        tickRuins(now);
        if (now % 5 == 0 && !GATES.isEmpty()) tickGates();
        if (kdefs().isEmpty()) return;
        boolean second = now % 20 == 0, twoSeconds = now % 40 == 0;
        // Archers de Feu : une 2e salve à chaque demi-seconde (2 salves de 3 flèches par seconde)
        if (now % 20 == 10) {
            for (Def d : new ArrayList<>(kdefs())) {
                if (d.kind == DefenseBlock.Kind.ARCHER && "fire".equals(d.variant)
                        && level.getBlockState(d.pos).getBlock() instanceof DefenseBlock) archer(d);
                if (d.kind == DefenseBlock.Kind.FLAME && level.getBlockState(d.pos).getBlock() instanceof DefenseBlock) flame(d);   // 6b : 2 jets par seconde
            }
        }
        if (!second) return;
        for (Def d : new ArrayList<>(kdefs())) {
            if (!(level.getBlockState(d.pos).getBlock() instanceof DefenseBlock)) { unregister(d.pos); continue; }
            switch (d.kind) {
                case ARCHER -> archer(d);
                case MAGE -> { if (twoSeconds) mage(d); }
                case SHRINE -> shrine(d);
                case BARRACKS -> barracks(d, now);
                case COLLECTOR -> collector(d);
                case WORKSHOP -> KingdomWorkshop.tick(level, d.pos, d.level, d.variant, now);
                case BALLISTA -> ballista(d, now);
                case MORTAR -> mortar(d, now);
                case FLAME -> flame(d);
                case WATCHTOWER -> watchtower(d);
                case ARCANE -> arcane(d, now);
                case INFIRMARY -> infirmary(d);
                case GARRISON_BANNER -> banner(d);
                case ALARM_BELL, RECALL_BEACON, BLESSING_ALTAR -> ambient(d);
                default -> { }   // économie : production une fois par jour (HearthService)
            }
            // Fondations creusées ou accès supprimé : la tour tremble 5 s puis s'effondre
            if (twoSeconds || d.unstableAt >= 0) {
                if (checkStability(d, now)) continue;
            }
            if (twoSeconds) {
                // Petite lueur : une particule par niveau
                level.sendParticles(ParticleTypes.END_ROD, d.pos.getX() + 0.5, d.pos.getY() + 1.3, d.pos.getZ() + 0.5, d.level, 0.25, 0.2, 0.25, 0.01);
            }
        }
    }

    /**
     * Monstres hostiles vivants à moins de {@code r} blocs, du plus proche au plus lointain.
     * Inclut les boss, les Gardiens et l'escorte du Catalyseur (qui ne comptent pas dans la vague).
     */
    /**
     * Cibles d'une tour : monstres à portée et VISIBLES depuis son sommet (ligne de tir dégagée, ni mur ni rempart),
     * classés par menace (score le plus bas d'abord) :
     *   Porte-étendard −40 · autres unités de siège (bélier, sapeur, grimpeur) −30 · au pied de la tour −25
     *   · élite / boss −10 · presque mort (< 30 % PV) −8 · vise un joueur −5 · puis la distance au Monolithe.
     */
    private static List<Mob> towerTargets(BlockPos pos, double cx, double top, double cz, double r, int n) {
        BlockPos mono = KingdomManager.center();
        Vec3 c = Vec3.atCenterOf(pos);
        List<Mob> visible = new ArrayList<>();
        for (Mob m : hordeMobsNear(pos, r)) {
            // Point de tir : au sommet, un bloc vers la cible (les créneaux)
            double hx = m.getX() - cx, hz = m.getZ() - cz, hl = Math.max(0.001, Math.sqrt(hx * hx + hz * hz));
            Vec3 from = new Vec3(cx + hx / hl * 1.2, top, cz + hz / hl * 1.2);
            if (clearShot(from, m.getEyePosition(), m) || clearShot(from, m.position().add(0, m.getBbHeight() * 0.5, 0), m)) visible.add(m);
        }
        visible.sort((a, b) -> Double.compare(threat(a, c, mono), threat(b, c, mono)));
        return visible.size() > n ? new ArrayList<>(visible.subList(0, n)) : visible;
    }

    /** Ligne de tir dégagée (aucun bloc solide entre les deux points). */
    private static boolean clearShot(Vec3 from, Vec3 to, net.minecraft.world.entity.Entity ref) {
        var hit = level.clip(new net.minecraft.world.level.ClipContext(from, to,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, ref));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Score de menace d'un monstre pour une tour (plus bas = plus prioritaire). */
    private static double threat(Mob m, Vec3 tower, BlockPos mono) {
        double s = mono != null ? Math.sqrt(m.distanceToSqr(Vec3.atCenterOf(mono))) : Math.sqrt(m.distanceToSqr(tower));
        String role = KingdomSiege.roleOf(m);
        if ("banner".equals(role)) s -= 40;
        else if (role != null && !role.isEmpty()) s -= 30;
        double dx = m.getX() - tower.x, dz = m.getZ() - tower.z;
        if (dx * dx + dz * dz <= 16) s -= 25;                                  // au pied de la tour : elle se défend
        if (com.wavesurvivor.item.RelicEffects.isEliteTarget(m)) s -= 10;
        if (m.getHealth() < m.getMaxHealth() * 0.3f) s -= 8;                    // l'achever
        if (m.getTarget() instanceof net.minecraft.world.entity.player.Player) s -= 5;
        return s;
    }

    private static List<Mob> hordeMobsNear(BlockPos pos, double r) {
        Vec3 c = Vec3.atCenterOf(pos);
        List<Mob> out = new ArrayList<>(level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(r, 8, r),
                m -> TrapBlock.isHostile(m) && m.distanceToSqr(c) <= r * r));
        out.sort((a, b) -> Double.compare(a.distanceToSqr(c), b.distanceToSqr(c)));
        return out;
    }

    private static void archer(Def d) {
        double cx = d.pos.getX() + 1.0, cz = d.pos.getZ() + 1.0; // centre de la tour 2×2
        double top = d.pos.getY() + 8.3;                            // sommet de la tour (8 blocs)
        int shots = "fire".equals(d.variant) ? 3 : d.level >= 3 ? 2 : 1;
        // Cibles VISIBLES depuis les créneaux, classées par menace (réévalué à chaque tir : jamais bloquée derrière un mur)
        List<Mob> targets = towerTargets(d.pos, cx, top, cz, 24 * rangeMult(d), shots);
        if (targets.isEmpty()) return;
        int volley = "fire".equals(d.variant) ? shots : targets.size(); // Feu : 3 flèches, réparties sur les cibles visibles
        for (int i = 0; i < volley; i++) {
            Mob t = targets.get(i % targets.size());
            // Tir depuis la plateforme (au-dessus du corps invisible), décalé d'un bloc vers la cible : la flèche part des créneaux
            double hx = t.getX() - cx, hz = t.getZ() - cz, hl = Math.max(0.001, Math.sqrt(hx * hx + hz * hz));
            double sx = cx + hx / hl * 1.0, sy = top, sz = cz + hz / hl * 1.0;
            Arrow arrow = new Arrow(level, sx, sy, sz);
            double dx = t.getX() - sx, dy = t.getY(0.5) - sy, dz = t.getZ() - sz;
            arrow.shoot(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.12, dz, 2.0f, 2f);
            arrow.setBaseDamage(4.0);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            if (d.level >= 2) arrow.setSecondsOnFire(100);
            arrow.getPersistentData().putBoolean("ws_tower_arrow", true);
            // Spécialisations : Feu (+25 % de dégâts, la cible brûle 5 s à l'impact) ; Givre / Explosif gérés à l'impact (ArrowEvents)
            if ("fire".equals(d.variant)) { arrow.setBaseDamage(5.0); arrow.setSecondsOnFire(100); }
            if (!d.variant.isEmpty()) arrow.getPersistentData().putString("ws_tower_variant", d.variant);
            level.addFreshEntity(arrow);
        }
        level.playSound(null, d.pos, SoundEvents.ARROW_SHOOT, SoundSource.BLOCKS, 0.7f, 1.1f);
    }

    private static void mage(Def d) {
        double r = ((d.level >= 2 ? 14 : 10) + ("glacier".equals(d.variant) ? 2 : 0)) * rangeMult(d);
        List<Mob> near = hordeMobsNear(d.pos, r);
        long gt = level.getGameTime();
        boolean nova = "glacier".equals(d.variant) && gt % 80 < 40;      // Glacier : nova de givre toutes les 4 s
        for (Mob m : near) {
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, "glacier".equals(d.variant) ? 3 : 1, false, true));
            if (d.level >= 3) m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, "curse".equals(d.variant) ? 1 : 0, false, true));
            if ("glacier".equals(d.variant)) m.setTicksFrozen(Math.max(m.getTicksFrozen(), 150));
            if (nova) m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 9, false, true)); // immobilisé 1 s
            if ("curse".equals(d.variant)) {
                m.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 2, false, true));
                m.getPersistentData().putLong("ws_cursed_until", gt + 60);   // +20 % de dégâts subis
            }
        }
        if (nova && !near.isEmpty()) {
            level.sendParticles(ParticleTypes.SNOWFLAKE, d.pos.getX() + 0.5, d.pos.getY() + 1.5, d.pos.getZ() + 0.5, 80, r / 2, 0.5, r / 2, 0.05);
            level.playSound(null, d.pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.8f, 0.6f);
        }
        // Tempête : 3 éclairs (visuels) sur des monstres au hasard, 10 dégâts magiques, chacun rebondit (5) sur un voisin
        if ("storm".equals(d.variant) && !near.isEmpty()) {
            for (int i = 0; i < Math.min(3, near.size()); i++) {
                Mob m = near.get(level.random.nextInt(near.size()));
                net.minecraft.world.entity.LightningBolt bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
                if (bolt != null) {
                    bolt.moveTo(m.getX(), m.getY(), m.getZ());
                    bolt.setVisualOnly(true);
                    level.addFreshEntity(bolt);
                }
                m.hurt(level.damageSources().magic(), 10f);
                Mob chain = null;
                double bd = 25;
                for (Mob o : near) {
                    if (o == m || !o.isAlive()) continue;
                    double dd = o.distanceToSqr(m);
                    if (dd < bd) { bd = dd; chain = o; }
                }
                if (chain != null) {
                    chain.hurt(level.damageSources().magic(), 5f);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, chain.getX(), chain.getY() + 1, chain.getZ(), 10, 0.3, 0.5, 0.3, 0.1);
                }
            }
        }
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            level.sendParticles("glacier".equals(d.variant) ? ParticleTypes.SNOWFLAKE : ParticleTypes.WITCH,
                    d.pos.getX() + 0.5 + Math.cos(a) * r, d.pos.getY() + 0.3, d.pos.getZ() + 0.5 + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
        level.playSound(null, d.pos, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.BLOCKS, 0.4f, 1.4f);
    }

    /**
     * Baraquement : maintient 3 / 4 / 5 soldats (selon le niveau). Remplissage initial rapide (1 par seconde),
     * puis remplacement des morts toutes les 30 / 25 / 20 s. Stats : 30/40/50 PV, 5/6/7 dégâts.
     */
    private static void barracks(Def d, long now) {
        d.soldiers.removeIf(id -> {
            Entity e = level.getEntity(id);
            return e == null || !e.isAlive();
        });
        // Retour à la base : sans cible et sorti du royaume → il rentre (téléporté s'il est beaucoup trop loin)
        // Commandant : tant que sa bannière de ralliement est plantée, les soldats sans cible s'y rendent
        BlockPos rally = CTX != null ? null : KingdomRoleExtras.rallyPoint();   // foyer : pas de bannière du Commandant
        int home = Math.max(8, ctxRadius()) + 4;
        // Talent Champ de bataille : les soldats visent d'abord les unités de siège proches
        if (now % 10 == 0 && Voc.has(KingdomRoles.Role.COMMANDER, "commander.battlefield.siege_priority")) {
            for (UUID id : d.soldiers) {
                if (!(level.getEntity(id) instanceof Mob sm) || !sm.isAlive()) continue;
                Mob best = null;
                double bd = 18 * 18;
                for (Mob m : level.getEntitiesOfClass(Mob.class, sm.getBoundingBox().inflate(18), x -> x.isAlive() && !KingdomSiege.roleOf(x).isEmpty())) {
                    double dd = m.distanceToSqr(sm);
                    if (dd < bd) { bd = dd; best = m; }
                }
                if (best != null && sm.getTarget() != best) sm.setTarget(best);
            }
        }
        // Talents Ralliement / Champ de bataille : soldats ralliés plus rapides, et Force I
        if (rally != null) {
            boolean spd = com.wavesurvivor.horde.kingdom.vocation.Voc.has(KingdomRoles.Role.COMMANDER, "commander.rally.rally_speed"), str = com.wavesurvivor.horde.kingdom.vocation.Voc.has(KingdomRoles.Role.COMMANDER, "commander.battlefield.horn_strength");
            for (UUID id : d.soldiers) {
                if (!(level.getEntity(id) instanceof Mob sm) || !sm.isAlive()) continue;
                if (spd) sm.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 40, 0, true, false));
                if (str) sm.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST, 40, 0, true, false));
            }
        }
        for (UUID id : d.soldiers) {
            if (!(level.getEntity(id) instanceof Mob s) || s.getTarget() != null) continue;
            // Commandant — « Suivez-moi » : les soldats l'escortent partout (prioritaire sur la bannière et les autres ordres)
            if ("follow".equals(d.order) && d.follow != null) {
                ServerPlayer lead = level.getServer().getPlayerList().getPlayer(d.follow);
                if (lead != null && lead.isAlive() && !lead.isSpectator() && lead.level() == level) {
                    double dl = Math.sqrt(s.distanceToSqr(lead));
                    if (dl > 48) s.teleportTo(lead.getX() + level.random.nextInt(5) - 2, lead.getY(), lead.getZ() + level.random.nextInt(5) - 2);
                    else if (dl > 4) s.getNavigation().moveTo(lead, 1.3);
                    continue;
                }
            }
            if (rally != null) {
                // Pas de chemin direct au-delà de la portée de suivi du soldat : il avance par étapes de 12 blocs
                Vec3 tgt = Vec3.atBottomCenterOf(KingdomRoleExtras.nearestRally(s.blockPosition()));
                double dr = Math.sqrt(s.distanceToSqr(tgt));
                if (dr > 64) {
                    s.teleportTo(tgt.x, tgt.y + 0.5, tgt.z);
                } else if (dr > 4) {
                    Vec3 dir = tgt.subtract(s.position()).normalize();
                    Vec3 wp = dr > 14 ? s.position().add(dir.scale(12)) : tgt;
                    BlockPos wpp = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            BlockPos.containing(wp));
                    s.getNavigation().moveTo(wpp.getX() + 0.5, wpp.getY(), wpp.getZ() + 0.5, 1.3);
                }
                continue;
            }
            double dist = Math.sqrt(s.distanceToSqr(Vec3.atCenterOf(d.pos)));
            // Ordres du Baraquement (fiche de la défense) : Défendre le Monolithe / Patrouille / Tenir la position
            BlockPos mono = ctxCenter();
            if ("monolith".equals(d.order) && mono != null) {
                double dm = Math.sqrt(s.distanceToSqr(Vec3.atCenterOf(mono)));
                if (dm > 64) s.teleportTo(mono.getX() + 0.5, mono.getY() + 1, mono.getZ() + 0.5);
                else if (dm > 6) s.getNavigation().moveTo(mono.getX() + 0.5 + level.random.nextInt(7) - 3, mono.getY(),
                        mono.getZ() + 0.5 + level.random.nextInt(7) - 3, 1.1);
                continue;
            }
            if ("patrol".equals(d.order) && mono != null) {
                if (s.getNavigation().isDone() && level.random.nextInt(3) == 0) {
                    int r = Math.max(6, ctxRadius() - 2);
                    double a = level.random.nextDouble() * Math.PI * 2;
                    int px = mono.getX() + (int) Math.round(Math.cos(a) * r), pz = mono.getZ() + (int) Math.round(Math.sin(a) * r);
                    int py = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, px, pz);
                    s.getNavigation().moveTo(px + 0.5, py, pz + 0.5, 1.0);
                }
                continue;
            }
            if (dist > home + 32) s.teleportTo(d.pos.getX() + 0.5, d.pos.getY() + 1, d.pos.getZ() + 0.5);
            else if (dist > home) s.getNavigation().moveTo(d.pos.getX() + 0.5, d.pos.getY(), d.pos.getZ() + 0.5, 1.0);
        }
        int max = 2 + d.level;
        if ("paladins".equals(d.variant)) max++;                          // Paladins : un soldat de plus
        // Commandant : +1 soldat par baraquement
        max += commanderSoldiers(d);
        // Paladins : Régénération II, et soignent les joueurs proches (1 PV / 2 s)
        if ("paladins".equals(d.variant)) {
            boolean heal = level.getGameTime() % 40 < 20;
            for (UUID id : d.soldiers) {
                if (!(level.getEntity(id) instanceof Mob s)) continue;
                s.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, false, true));
                if (heal) {
                    for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, s.getBoundingBox().inflate(6))) {
                        if (p.getHealth() < p.getMaxHealth()) {
                            p.heal(1f);
                            level.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 2.0, p.getZ(), 1, 0.2, 0.1, 0.2, 0);
                        }
                    }
                }
            }
        }
        // Gardes : provocation — les monstres à 6 blocs d'un garde le prennent pour cible
        if ("guards".equals(d.variant)) {
            for (UUID id : d.soldiers) {
                if (!(level.getEntity(id) instanceof Mob s) || !s.isAlive()) continue;
                for (Mob m : level.getEntitiesOfClass(Mob.class, s.getBoundingBox().inflate(6), TrapBlock::isHostile)) {
                    if (m.getTarget() != s) m.setTarget(s);
                }
            }
        }
        // Berserkers : sous 50 % de PV, ils entrent en rage (+50 % de dégâts, +25 % de vitesse, particules de colère)
        if ("berserkers".equals(d.variant)) {
            for (UUID id : d.soldiers) {
                if (level.getEntity(id) instanceof Mob s && s.isAlive()) berserkRage(s);
            }
        }
        // Commandant — Cri de guerre : soldats à 12 blocs d'un Commandant +20 % de dégâts et de vitesse
        for (UUID id : d.soldiers) {
            if (level.getEntity(id) instanceof Mob s && s.isAlive()) warCry(s);
        }
        if (d.soldiers.size() >= max) { d.filled = true; return; }
        if (now < d.nextSpawn) return;
        if (CTX != null && ctxSoldiers() >= CTX_SOLDIER_CAP) return;   // foyer : garnison pleine (selon son niveau)

        com.wavesurvivor.entity.KingdomSoldier s = com.wavesurvivor.registry.ModEntities.KINGDOM_SOLDIER.get().create(level);
        if (s == null) return;
        com.wavesurvivor.horde.kingdom.vocation.VocationXp.awardHolder(level.getServer(), KingdomRoles.Role.COMMANDER, "soldier_produced");
        BlockPos at = com.wavesurvivor.horde.spawn.SpawnZone.pick(level, d.pos, 6, s.getType()); // autour du bâtiment 6×4
        s.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360f, 0f);
        double hp = 16 + 8 * d.level; // 24 / 32 / 40 PV (avant spécialisation)
        applySoldierStats(s, d);
        s.setHealth(s.getMaxHealth());
        s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(net.minecraft.world.item.Items.SHIELD));
        s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        s.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) s.setDropChance(slot, 0f);
        s.setCustomName(net.minecraft.network.chat.Component.literal(WSLang.t("kingdom.soldier_name")));
        s.setCustomNameVisible(true);
        s.getPersistentData().putBoolean("ws_kingdom_soldier", true);
        if (level.addFreshEntity(s)) {
            d.soldiers.add(s.getUUID());
            level.sendParticles(ParticleTypes.CLOUD, s.getX(), s.getY() + 1, s.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
            level.playSound(null, d.pos, SoundEvents.ARMOR_EQUIP_IRON, SoundSource.BLOCKS, 1f, 1f);
        }
        d.nextSpawn = now + (d.filled ? Math.round((35 - 5L * d.level) * 20L * (1.0 - Math.min(0.9, Voc.pct(KingdomRoles.Role.COMMANDER, "commander.discipline.fast_respawn")))
                * (1.0 - bannerRespawn(d))) : 20L);
    }

    /**
     * Les flèches des tours TRAVERSENT les soldats du royaume et les joueurs (l'impact est ignoré,
     * la flèche continue sa course vers sa vraie cible). Enregistré au démarrage du mod.
     */
    public static class ArrowEvents {

        /** Cible gelée (Givre) : +50 % de dégâts subis ; maudite (Malédiction) : +20 %. */
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public void onVulnerable(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
            if (level == null || e.getEntity().level().isClientSide) return;
            var pd = e.getEntity().getPersistentData();
            long gt = level.getGameTime();
            if (pd.getLong("ws_frozen_until") > gt) e.setAmount(e.getAmount() * 1.6f);
            if (pd.getLong("ws_cursed_until") > gt) e.setAmount(e.getAmount() * 1.2f);
        }
        /**
         * Les coups des MONSTRES sur les soldats du royaume doivent passer : ce dernier écouteur (priorité la plus basse,
         * voit aussi les événements annulés) rétablit le coup si un autre écouteur — d'un autre mod par exemple — l'a annulé.
         * (Les coups des joueurs et les flèches des tours restent bloqués par KingdomSoldier.hurt.)
         */
        private static boolean hostileHitOnSoldier(net.minecraft.world.entity.LivingEntity victim, net.minecraft.world.damagesource.DamageSource src) {
            return victim instanceof com.wavesurvivor.entity.KingdomSoldier
                    && src.getEntity() instanceof Mob atk && TrapBlock.isHostile(atk);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
        public void onSoldierAttacked(net.minecraftforge.event.entity.living.LivingAttackEvent e) {
            if (e.isCanceled() && hostileHitOnSoldier(e.getEntity(), e.getSource())) e.setCanceled(false);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
        public void onSoldierHurt(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
            if (e.isCanceled() && hostileHitOnSoldier(e.getEntity(), e.getSource())) e.setCanceled(false);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
        public void onSoldierDamaged(net.minecraftforge.event.entity.living.LivingDamageEvent e) {
            if (e.isCanceled() && hostileHitOnSoldier(e.getEntity(), e.getSource())) e.setCanceled(false);
        }

        /**
         * Maj + clic droit sur une défense = réparation. Intercepté ici car Minecraft ne déclenche PAS l'action
         * du bloc quand on est accroupi avec un objet en main (les émeraudes).
         */
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public void onRightClick(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
            if (e.getLevel().isClientSide || e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) return;
            if (!(e.getEntity() instanceof ServerPlayer sp) || !sp.isShiftKeyDown()) return;
            BlockPos target = e.getPos();
            var clicked = e.getLevel().getBlockState(target).getBlock();
            if (clicked instanceof ColliderBlock) {
                target = parentOf(target);          // clic sur le corps invisible → la défense
                if (target == null) return;
            } else if (!(clicked instanceof DefenseBlock)) {
                return;
            }
            repair(sp, target);
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public void onImpact(net.minecraftforge.event.entity.ProjectileImpactEvent e) {
            if (!e.getProjectile().getPersistentData().getBoolean("ws_tower_arrow")) return;
            if (e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit
                    && (hit.getEntity() instanceof com.wavesurvivor.entity.KingdomSoldier
                        || hit.getEntity() instanceof net.minecraft.world.entity.player.Player)) {
                e.setCanceled(true);
                return;
            }
            // Spécialisations des flèches de tour : Givre (ralentit + gèle) et Explosif (souffle sur les monstres seulement)
            String variant = e.getProjectile().getPersistentData().getString("ws_tower_variant");
            if (variant.isEmpty() || !(e.getProjectile().level() instanceof ServerLevel level)) return;   // monde de la flèche (Kingdom ou foyer)
            Vec3 at = e.getRayTraceResult().getLocation();
            // 6b — Baliste : carreaux enflammés (feu 4 s) ou à chaîne (rebond sur 3 cibles à 8 blocs, 60 % des dégâts)
            if ("flaming".equals(variant) && e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult bh
                    && bh.getEntity() instanceof Mob bm && TrapBlock.isHostile(bm)) bm.setSecondsOnFire(4);
            if ("chain".equals(variant) && e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult ch
                    && ch.getEntity() instanceof Mob cm && TrapBlock.isHostile(cm)) {
                float dmg = e.getProjectile().getPersistentData().getFloat("ws_chain_dmg");
                int n = 0;
                for (Mob o : level.getEntitiesOfClass(Mob.class, cm.getBoundingBox().inflate(8), TrapBlock::isHostile)) {
                    if (o == cm || n >= 3) continue;
                    n++;
                    o.invulnerableTime = 0;
                    o.hurt(level.damageSources().magic(), dmg);
                    Vec3 a0 = cm.position().add(0, 1, 0), a1 = o.position().add(0, 1, 0);
                    for (int i = 0; i <= 8; i++) {
                        Vec3 q = a0.lerp(a1, i / 8.0);
                        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                    }
                }
            }
            // 6b — Baliste perce-armure : +50 % de dégâts (magiques, ignorent l'armure) sur les boss et les unités de siège
            if ("pierce".equals(variant) && e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult ph
                    && ph.getEntity() instanceof Mob pm && TrapBlock.isHostile(pm)
                    && (com.wavesurvivor.item.RiftRelics.isBossOrTitan(pm) || !pm.getPersistentData().getString("ws_siege_role").isEmpty() || pm.getMaxHealth() >= 150)) {
                final float extra = e.getProjectile().getPersistentData().getFloat("ws_pierce_dmg");
                final ServerLevel pl = level;
                // au tick suivant : sinon l'invulnérabilité de ce coup absorberait les dégâts du carreau lui-même
                com.wavesurvivor.horde.skill.DelayedActionScheduler.schedule(level.getServer(), 1, () -> {
                    if (!pm.isAlive()) return;
                    pm.invulnerableTime = 0;
                    pm.hurt(pl.damageSources().magic(), extra);
                }, "ballista pierce");
                level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, 0.2, 0.2, 0.2, 0.2);
            }
            // Feu : la cible touchée brûle 5 s
            if ("fire".equals(variant) && e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult fi
                    && fi.getEntity() instanceof Mob fm2 && TrapBlock.isHostile(fm2)) {
                fm2.setSecondsOnFire(5);
            }
            if ("frost".equals(variant) && e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult fh
                    && fh.getEntity() instanceof Mob fm && TrapBlock.isHostile(fm)) {
                fm.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, true));
                fm.setTicksFrozen(Math.max(fm.getTicksFrozen(), 140));
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 12, 0.3, 0.3, 0.3, 0.02);
                // Marques de givre : au 2e coup en moins de 4 s, la cible gèle (immobile 3 s, +60 % de dégâts subis)
                var pd = fm.getPersistentData();
                long gt = level.getGameTime();
                int marks = gt - pd.getLong("ws_frost_t") <= 80 ? pd.getInt("ws_frost_marks") + 1 : 1;
                pd.putLong("ws_frost_t", gt);
                if (marks >= 2) {
                    marks = 0;
                    pd.putLong("ws_frozen_until", gt + 60);
                    fm.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 9, false, true));
                    fm.setTicksFrozen(Math.max(fm.getTicksFrozen(), 300));
                    level.sendParticles(ParticleTypes.ITEM_SNOWBALL, fm.getX(), fm.getY() + 1, fm.getZ(), 30, 0.4, 0.6, 0.4, 0.1);
                    level.playSound(null, fm.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.7f, 1.6f);
                    for (Mob o : level.getEntitiesOfClass(Mob.class, fm.getBoundingBox().inflate(3), TrapBlock::isHostile)) {
                        if (o != fm) o.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, true));
                    }
                }
                pd.putInt("ws_frost_marks", marks);
            }
            if ("explosive".equals(variant) && !e.getProjectile().getPersistentData().getBoolean("ws_exploded")) {
                e.getProjectile().getPersistentData().putBoolean("ws_exploded", true);
                for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(2.5), TrapBlock::isHostile)) {
                    m.hurt(level.damageSources().explosion(null, null), 6f);
                }
                level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 0.6f, 1.4f);
            }
        }
    }

    /** Tour du Glaneur : rayon de ramassage selon le niveau. */
    private static final int[] COLLECT_RADIUS = {16, 32, 48};

    /** Rayon de ramassage du Glaneur pour un niveau (1 à 3). */
    public static int collectRadius(int lvl) {
        return COLLECT_RADIUS[Math.min(2, Math.max(0, lvl - 1))];
    }

    /** Rangées de stockage du Glaneur : 3 (coffre) → 4 → 6 (double coffre). */
    public static int storageRows(int lvl) {
        return lvl >= 3 ? 6 : lvl == 2 ? 4 : 3;
    }

    /** Range un objet dans les {@code cap} premières cases (empile d'abord, puis cases vides). @return le reste. */
    private static ItemStack insert(net.minecraft.world.SimpleContainer c, ItemStack st, int cap) {
        ItemStack rest = st.copy();
        for (int i = 0; i < cap && !rest.isEmpty(); i++) {
            ItemStack slot = c.getItem(i);
            if (slot.isEmpty() || !ItemStack.isSameItemSameTags(slot, rest)) continue;
            int move = Math.min(rest.getCount(), Math.min(c.getMaxStackSize(), slot.getMaxStackSize()) - slot.getCount());
            if (move > 0) {
                slot.grow(move);
                rest.shrink(move);
            }
        }
        for (int i = 0; i < cap && !rest.isEmpty(); i++) {
            if (c.getItem(i).isEmpty()) {
                c.setItem(i, rest.copy());
                rest = ItemStack.EMPTY;
            }
        }
        c.setChanged();
        return rest;
    }

    /** Ramasse les objets AU SOL dans le rayon et les range dans le stockage (27 cases). */
    /** Cri de guerre du Commandant : bonus (transitoires) tant qu'un Commandant est à 12 blocs du soldat. */
    private static final UUID CRY_DMG = UUID.fromString("3b9e6c1a-2f4d-4a8e-9c7b-5d1e2f3a4b03");
    private static final UUID CRY_SPD = UUID.fromString("3b9e6c1a-2f4d-4a8e-9c7b-5d1e2f3a4b04");

    private static void warCry(Mob s) {
        boolean near = false;
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, s.getBoundingBox().inflate(12))) {
            if (!p.isSpectator() && KingdomRoles.has(p, KingdomRoles.Role.COMMANDER)) { near = true; break; }
        }
        var atk = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        var spd = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (atk != null) {
            boolean has = atk.getModifier(CRY_DMG) != null;
            if (near && !has) atk.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(CRY_DMG, "ws_war_cry", 0.2 + Voc.pct(KingdomRoles.Role.COMMANDER, "commander.battlefield.near_damage"),
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
            else if (!near && has) atk.removeModifier(CRY_DMG);
        }
        if (spd != null) {
            boolean has = spd.getModifier(CRY_SPD) != null;
            if (near && !has) spd.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(CRY_SPD, "ws_war_cry_speed", 0.2,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
            else if (!near && has) spd.removeModifier(CRY_SPD);
        }
        if (near && level.getGameTime() % 60 < 20) {
            level.sendParticles(ParticleTypes.NOTE, s.getX(), s.getY() + s.getBbHeight() + 0.4, s.getZ(), 1, 0.2, 0.1, 0.2, 0.5);
        }
    }

    /** Rage du Berserker : bonus (transitoires) appliqués sous 50 % de PV, retirés au-dessus. */
    private static final UUID RAGE_DMG = UUID.fromString("3b9e6c1a-2f4d-4a8e-9c7b-5d1e2f3a4b01");
    private static final UUID RAGE_SPD = UUID.fromString("3b9e6c1a-2f4d-4a8e-9c7b-5d1e2f3a4b02");

    private static void berserkRage(Mob s) {
        boolean rage = s.getHealth() < s.getMaxHealth() * 0.5f;
        var atk = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        var spd = s.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        if (atk != null) {
            boolean has = atk.getModifier(RAGE_DMG) != null;
            if (rage && !has) atk.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(RAGE_DMG, "ws_berserk_rage", 0.5,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
            else if (!rage && has) atk.removeModifier(RAGE_DMG);
        }
        if (spd != null) {
            boolean has = spd.getModifier(RAGE_SPD) != null;
            if (rage && !has) spd.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(RAGE_SPD, "ws_berserk_rage_speed", 0.25,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.MULTIPLY_TOTAL));
            else if (!rage && has) spd.removeModifier(RAGE_SPD);
        }
        if (rage) {
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, s.getX(), s.getY() + s.getBbHeight() + 0.2, s.getZ(), 2, 0.3, 0.2, 0.3, 0);
            level.sendParticles(ParticleTypes.CRIMSON_SPORE, s.getX(), s.getY() + 1, s.getZ(), 6, 0.3, 0.5, 0.3, 0.02);
        }
    }

    private static void collector(Def d) {
        if (!(level.getBlockEntity(d.pos) instanceof DefenseBlockEntity be)) return;
        int cap = storageRows(d.level) * 9;
        // Trésorerie : 2 pièces de monnaie toutes les 10 s
        if ("treasury".equals(d.variant) && level.getGameTime() % 200 < 20) {
            // Partie Kingdom : les pièces vont directement dans le trésor commun
            if (KingdomTreasury.active()) KingdomTreasury.add(KingdomTreasury.Res.MONEY, 2);
            else insert(be.getStorage(), new ItemStack(AltarDefense.currencyItem(), 2), cap);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, d.pos.getX() + 0.5, d.pos.getY() + 2.5, d.pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0);
        }
        double r = "magnet".equals(d.variant) ? 96 : COLLECT_RADIUS[Math.min(2, Math.max(0, d.level - 1))];
        // Aimant : aspire aussi l'expérience, rendue au joueur le plus proche de la tour
        if ("magnet".equals(d.variant)) {
            for (net.minecraft.world.entity.ExperienceOrb orb : level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class,
                    new AABB(d.pos).inflate(r, 16, r), o -> o.isAlive())) {
                net.minecraft.world.entity.player.Player near = level.getNearestPlayer(d.pos.getX() + 0.5, d.pos.getY(), d.pos.getZ() + 0.5, 128, false);
                if (near == null) break;
                near.giveExperiencePoints(orb.getValue());
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, orb.getX(), orb.getY() + 0.2, orb.getZ(), 4, 0.1, 0.1, 0.1, 0.02);
                orb.discard();
            }
        }
        AABB box = new AABB(d.pos).inflate(r, Math.min(r, 12), r);
        int taken = 0;
        for (net.minecraft.world.entity.item.ItemEntity ie : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box,
                it -> it.isAlive() && !it.hasPickUpDelay())) {
            ItemStack before = ie.getItem();
            // Monnaie ramassée par le Glaneur : créditée au trésor commun
            if (KingdomTreasury.active() && AltarDefense.isCurrency(before)) {
                KingdomTreasury.add(KingdomTreasury.Res.MONEY, before.getCount());
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, ie.getX(), ie.getY() + 0.3, ie.getZ(), 6, 0.1, 0.1, 0.1, 0.02);
                ie.discard();
                if (++taken >= 16) break;
                continue;
            }
            // Tri : ce Glaneur ne prend que les catégories cochées ; sans filtre, il laisse aux Glaneurs filtrés ce qu'ils acceptent
            int filter = be.getFilter();
            if (!GleanerSort.accepts(filter, before)) continue;
            if (filter == 0 && claimedByFiltered(d, ie, before)) continue;
            // Fonderie : ce qui se fond (minerais, nourriture…) est rangé déjà cuit
            ItemStack toStore = "smelter".equals(d.variant) ? smelted(before) : before;
            // Fonderie : 50 % de chance de doubler ce qui a été fondu
            if ("smelter".equals(d.variant) && toStore != before && !ItemStack.isSameItem(toStore, before) && level.random.nextBoolean()) {
                toStore = toStore.copy();
                toStore.setCount(Math.min(toStore.getMaxStackSize(), toStore.getCount() * 2));
            }
            ItemStack rest = insert(be.getStorage(), toStore, cap);
            if (rest.getCount() == toStore.getCount()) continue; // stockage plein pour cet objet
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, ie.getX(), ie.getY() + 0.3, ie.getZ(), 6, 0.1, 0.1, 0.1, 0.02);
            if (rest.isEmpty()) ie.discard();
            else ie.setItem(rest);
            if (++taken >= 16) break;
        }
        if (taken > 0) level.playSound(null, d.pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 0.8f);
    }

    /**
     * Un Glaneur FILTRÉ qui accepte cet objet peut-il l'atteindre ? (Alors un Glaneur sans filtre le lui laisse.)
     */
    private static boolean claimedByFiltered(Def self, net.minecraft.world.entity.item.ItemEntity ie, ItemStack s) {
        for (Def o : kdefs()) {
            if (o == self || o.kind != DefenseBlock.Kind.COLLECTOR) continue;
            if (!(level.getBlockEntity(o.pos) instanceof DefenseBlockEntity obe) || obe.getFilter() == 0) continue;
            if (!GleanerSort.accepts(obe.getFilter(), s)) continue;
            double r = "magnet".equals(o.variant) ? 96 : COLLECT_RADIUS[Math.min(2, Math.max(0, o.level - 1))];
            if (new AABB(o.pos).inflate(r, Math.min(r, 12), r).contains(ie.position())) return true;
        }
        return false;
    }

    /** Onglets des Glaneurs : ce Glaneur et les autres à moins de r blocs (8 au plus), dans un ordre stable. */
    public static List<BlockPos> nearbyCollectors(BlockPos from, int r) {
        List<BlockPos> l = new ArrayList<>();
        kdefs().stream()
                .filter(o -> o.kind == DefenseBlock.Kind.COLLECTOR && !o.pos.equals(from) && o.pos.distSqr(from) <= (double) r * r)
                .sorted(java.util.Comparator.comparingDouble(o -> o.pos.distSqr(from)))
                .limit(7)
                .forEach(o -> l.add(o.pos));
        l.add(from);
        l.sort(java.util.Comparator.<BlockPos>comparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getY));
        return l;
    }

    /** Fonderie du Glaneur : résultat de cuisson au four (ou l'objet tel quel s'il ne se cuit pas). */
    private static ItemStack smelted(ItemStack st) {
        var rec = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING,
                new net.minecraft.world.SimpleContainer(st.copyWithCount(1)), level);
        if (rec.isEmpty()) return st;
        ItemStack out = rec.get().getResultItem(level.registryAccess()).copy();
        out.setCount(Math.min(out.getMaxStackSize(), out.getCount() * st.getCount()));
        return out;
    }

    private static void shrine(Def d) {
        if (CTX != null) com.wavesurvivor.horde.hearth.HearthService.healCore(level.getServer(), CTX, d.level >= 2 ? 4f : 2f);   // 6c : le Cœur du foyer
        else AltarDefense.healMonolith(d.level >= 2 ? 4f : 2f);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, d.pos.getX() + 0.5, d.pos.getY() + 1.2, d.pos.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0);
        // Répare aussi les défenses proches (16 blocs) : +1 / +2 / +3 PV par seconde selon le niveau
        Vec3 c = Vec3.atCenterOf(d.pos);
        for (Def o : kdefs()) {
            if (o == d || o.pos.distSqr(d.pos) > 16 * 16) continue;
            float[] hp = KingdomClaim.hpOf(o.pos);
            if (hp == null || hp[0] >= hp[1] - 0.5f) continue;
            KingdomClaim.heal(o.pos, "bulwark".equals(d.variant) ? d.level * 4 : d.level);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, o.pos.getX() + 0.5, o.pos.getY() + 1.4, o.pos.getZ() + 0.5, 2, 0.3, 0.3, 0.3, 0);
        }
        // Régénération pour les soldats du royaume proches (niveau II au niv. 3)
        for (com.wavesurvivor.entity.KingdomSoldier s : level.getEntitiesOfClass(com.wavesurvivor.entity.KingdomSoldier.class,
                new AABB(d.pos).inflate(16), sol -> sol.distanceToSqr(c) <= 16 * 16)) {
            s.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, "life".equals(d.variant) ? 2 : d.level >= 3 ? 1 : 0, false, true));
            if ("blessing".equals(d.variant)) {
                s.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, false, true));
                s.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, false, true));
            }
        }
        // Spécialisations du sanctuaire
        if ("life".equals(d.variant)) {
            boolean shield = level.getGameTime() % 200 < 20;                    // toutes les 10 s : 4 cœurs d'Absorption
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(d.pos).inflate(12))) {
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, false, true));
                if (shield) com.wavesurvivor.horde.benediction.AbsorptionLayers.give(p, com.wavesurvivor.horde.benediction.AbsorptionLayers.SANCTUARY, 8f, 200);   // couche d'absorption (plus l'effet vanilla)
            }
        }
        if ("bulwark".equals(d.variant)) KingdomClaim.healArea(d.pos, 12, 4f);   // répare aussi les murs
        if ("blessing".equals(d.variant)) {
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(d.pos).inflate(20))) {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 60, 0, false, true));
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, false, true));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, false, true));
            }
        }
        if (d.level >= 3) {
            for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(d.pos).inflate(8))) {
                p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, false, true));
            }
        }
    }
}
