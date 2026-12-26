package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.horde.skill.DelayedActionScheduler;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 2.2 — Vies de la Conquête (§6) : chaque joueur a sa propre réserve (2 par défaut). Une mort avec une vie en réserve = réapparition
 * à l'entrée de l'étage en cours (ou à la Bannière de ralliement) après quelques secondes, rien n'est perdu. Sans vie : spectateur
 * jusqu'à la forteresse suivante, une stèle (sa tête) reste à l'endroit de sa mort — un coéquipier peut l'y ressusciter avec une Plume du Phénix.
 * Game over quand tous les joueurs de l'équipe sont tombés sans vie.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestLives {

    private ConquestLives() {}

    private static final Map<UUID, Integer> LIVES = new HashMap<>();
    /** Plus haut nombre de vies atteint par chaque joueur (affiché « vies / max » sur la carte). */
    private static final Map<UUID, Integer> PEAK = new HashMap<>();
    /** Tombés sans vie (spectateurs jusqu'à la forteresse suivante) et en cours de réapparition. */
    private static final Set<UUID> DOWN = new HashSet<>(), REVIVING = new HashSet<>();
    /** Stèles : position → joueur tombé. */
    private static final Map<BlockPos, UUID> STELES = new HashMap<>();
    /** Bannière de ralliement posée (point de réapparition jusqu'à la fin de la forteresse). */
    private static BlockPos rally;
    /** Joueur qui a planté la Bannière (Étendard renforcé, résistance du Croisé). */
    private static UUID rallyOwner;

    public static void reset() {
        LIVES.clear();
        PEAK.clear();
        DOWN.clear();
        REVIVING.clear();
        STELES.clear();
        rally = null;
    }

    /** Nouveau membre de l'équipe : réserve pleine (une seule fois par partie). */
    public static void join(ServerPlayer p) {
        LIVES.putIfAbsent(p.getUUID(), Math.max(0, ConquestRules.cfg().lives));
        peak(p.getUUID());
    }

    public static int lives(UUID id) { return LIVES.getOrDefault(id, 0); }

    /** Maximum de vies du joueur : vies de départ et vies gagnées en route (au moins ses vies actuelles). */
    public static int maxLives(UUID id) { return Math.max(PEAK.getOrDefault(id, Math.max(0, ConquestRules.cfg().lives)), lives(id)); }

    private static void peak(UUID id) { PEAK.merge(id, lives(id), Math::max); }

    /** Reprise : vies sauvegardées. */
    public static void setLives(UUID id, int n) {
        LIVES.put(id, Math.max(0, n));
        peak(id);
    }

    /** +1 vie en réserve (bonus de conquête, événements). */
    public static void addLife(UUID id) {
        LIVES.merge(id, 1, Integer::sum);
        peak(id);
    }

    /** −1 vie en réserve. @return faux s'il n'en avait plus. */
    public static boolean takeLife(UUID id) {
        int l = lives(id);
        if (l <= 0) return false;
        LIVES.put(id, l - 1);
        return true;
    }

    public static boolean down(UUID id) { return DOWN.contains(id); }

    public static boolean reviving(UUID id) { return REVIVING.contains(id); }

    public static void forget(UUID id) {
        DOWN.remove(id);
        REVIVING.remove(id);
    }

    /** Forteresse suivante : les tombés reviennent (sans vie en réserve), stèles et bannière oubliées. */
    public static void newFortress(MinecraftServer server) {
        DOWN.addAll(REVIVING);   // en pleine réapparition : il arrive avec l'équipe, sans attendre
        REVIVING.clear();
        for (UUID id : DOWN) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) continue;
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.sendSystemMessage(WSLang.c("conquest.back_next"));
        }
        DOWN.clear();
        STELES.clear();
        rally = null;
    }

    /** Point de réapparition : la Bannière de ralliement, sinon l'entrée de l'étage en cours. */
    public static BlockPos respawnPoint() {
        if (rally != null) return rally;
        return ConquestRun.entrancePoint();
    }

    // ─── Mort ───

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent e) {
        if (e.isCanceled() || !(e.getEntity() instanceof ServerPlayer p) || !ConquestManager.inDim(p) || !ConquestManager.member(p.getUUID())) return;
        e.setCanceled(true);
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.setRemainingFireTicks(0);
        p.removeAllEffects();
        p.fallDistance = 0;
        p.getFoodData().setFoodLevel(Math.max(p.getFoodData().getFoodLevel(), 14));
        ServerLevel l = p.serverLevel();
        l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
        l.playSound(null, p.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.4f, 1.6f);
        if (ConquestManager.phase() != ConquestManager.Phase.RUN) {   // salle d'attente : retour sur la plateforme
            BlockPos a = ConquestManager.arrivalPos();
            p.teleportTo(l, a.getX() + 0.5, a.getY() + 1, a.getZ() + 0.5, 180f, 0f);
            return;
        }
        UUID id = p.getUUID();
        ConquestBonus.deathsHere++;
        ConquestHermit.onDeath(p);   // 2.4 : quête « personne ne tombe »
        int left = lives(id);
        ConquestStandards.onLifeLost(p);
        boolean survivor = false;   // 2.2 : Survivant (Vétéran) remplacé par Sursis (le coup mortel est évité, aucune vie ne revient)
        if (left > 0 || survivor) {
            LIVES.put(id, Math.max(0, left - 1));
            REVIVING.add(id);
            p.setGameMode(GameType.SPECTATOR);
            int sec = Math.max(1, ConquestRules.cfg().reviveSeconds);
            p.sendSystemMessage(WSLang.c("conquest.life_lost", Math.max(0, left - 1), sec));
            MinecraftServer server = p.getServer();
            DelayedActionScheduler.schedule(server, sec * 20, () -> {
                ServerPlayer q = server.getPlayerList().getPlayer(id);
                if (q == null || !REVIVING.remove(id) || !ConquestManager.member(id) || !ConquestManager.inDim(q)) return;
                reviveAt(q, respawnPoint());
            }, "conquest revive");
        } else if (lastStanding(p) && takeAnkh(p)) {
            // 2.2 — Plus personne pour le ranimer : sa propre Plume du Phénix s'embrase et le relève (elle est consommée)
            BlockPos at = safeSpot(l, p);
            l.sendParticles(ParticleTypes.FLAME, p.getX(), p.getY() + 1, p.getZ(), 40, 0.4, 0.8, 0.4, 0.05);
            p.sendSystemMessage(WSLang.c("conquest.ankh_self"));
            reviveAt(p, at);
            ConquestFx.phoenix(l, p);
        } else {
            DOWN.add(id);
            p.setGameMode(GameType.SPECTATOR);
            BlockPos st = placeStele(l, p);
            p.sendSystemMessage(WSLang.c(st != null ? "conquest.down" : "conquest.down_nostele"));
            for (ServerPlayer o : l.players()) if (o != p) o.sendSystemMessage(WSLang.c("conquest.mate_down", p.getGameProfile().getName()));
            ConquestManager.checkGameOver(p.getServer());
        }
    }

    /** Réapparition (vie dépensée, Plume du Phénix) : mode Survie, soigné, courte protection. */
    static void reviveAt(ServerPlayer p, BlockPos at) {
        ServerLevel l = p.serverLevel();
        if (at == null) at = ConquestManager.arrivalPos().above();
        p.teleportTo(l, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p.getYRot(), 0f);
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.fallDistance = 0;
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 4, false, false));
        l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 40, 0.5, 1, 0.5, 0.3);
        l.playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.6f, 1.2f);
    }

    /** Aucun autre membre de l'équipe debout ici (solo, ou tous les autres tombés / en réapparition / absents). */
    private static boolean lastStanding(ServerPlayer p) {
        for (ServerPlayer o : p.serverLevel().players())
            if (o != p && ConquestManager.member(o.getUUID()) && !o.isSpectator() && !DOWN.contains(o.getUUID()) && !REVIVING.contains(o.getUUID())) return false;
        return true;
    }

    /** Consomme une Plume du Phénix de l'inventaire (main secondaire comprise). */
    private static boolean takeAnkh(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var st = inv.getItem(i);
            if (st.is(com.wavesurvivor.registry.ModItems.CONQUEST_ANKH.get())) {
                st.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** Sol sûr à l'endroit de la mort (comme la stèle), sinon l'entrée de l'étage. */
    private static BlockPos safeSpot(ServerLevel l, ServerPlayer p) {
        BlockPos base = p.blockPosition();
        for (int dy = 0; dy >= -6; dy--) {
            BlockPos q = base.offset(0, dy, 0);
            if (l.getBlockState(q).isAir() && l.getBlockState(q.below()).isFaceSturdy(l, q.below(), Direction.UP) && ConquestRun.inCurrentFortress(q)) return q;
        }
        return respawnPoint();
    }

    /** Stèle : la tête du joueur posée au sol à l'endroit de sa mort (rien si on ne trouve pas de sol sûr). */
    private static BlockPos placeStele(ServerLevel l, ServerPlayer p) {
        BlockPos at = null;
        BlockPos base = p.blockPosition();
        for (int dy = 0; dy >= -6 && at == null; dy--) {
            BlockPos q = base.offset(0, dy, 0);
            if (l.getBlockState(q).isAir() && l.getBlockState(q.below()).isFaceSturdy(l, q.below(), Direction.UP)) at = q;
        }
        if (at == null || !ConquestRun.inCurrentFortress(at)) {
            at = ConquestRun.entrancePoint();   // tombé dans le vide ou la lave : stèle à l'entrée de l'étage
            if (at == null || !l.getBlockState(at).isAir()) return null;
        }
        STELES.put(at.immutable(), p.getUUID());   // incassable comme le reste de la forteresse
        // 2.2 — La stèle sort du sol : sa tête remonte en tournant, puis le vrai bloc est posé
        final BlockPos spot = at.immutable();
        var profile = p.getGameProfile();
        UUID owner = p.getUUID();
        net.minecraft.world.item.ItemStack head = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
        head.getOrCreateTag().put("SkullOwner", net.minecraft.nbt.NbtUtils.writeGameProfile(new net.minecraft.nbt.CompoundTag(), profile));
        float yaw = (float) Math.toRadians(180 - p.getYRot());
        var d = com.wavesurvivor.fx.ShowFx.item(l, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, head, 1f, 18);
        com.wavesurvivor.fx.ShowFx.animate(d, com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(0, -0.55f, 0), new org.joml.Quaternionf().rotateY(yaw + 3.1416f), 1f), 0);
        com.wavesurvivor.fx.ShowFx.later(1, () -> com.wavesurvivor.fx.ShowFx.animate(d,
                com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(0, 0.25f, 0), new org.joml.Quaternionf().rotateY(yaw), 1f), 14));
        net.minecraft.world.level.block.state.BlockState ground = l.getBlockState(spot.below());
        l.playSound(null, spot, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
        for (int k = 0; k < 5; k++)
            com.wavesurvivor.fx.ShowFx.later(1 + k * 3, () -> {
                if (!ground.isAir()) l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, ground), spot.getX() + 0.5, spot.getY() + 0.05, spot.getZ() + 0.5, 6, 0.3, 0.02, 0.3, 0.05);
                l.sendParticles(ParticleTypes.SOUL, spot.getX() + 0.5, spot.getY() + 0.3, spot.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.02);
            });
        com.wavesurvivor.fx.ShowFx.later(15, () -> {
            com.wavesurvivor.fx.ShowFx.remove(d);
            if (!owner.equals(STELES.get(spot)) || !l.getBlockState(spot).isAir()) return;   // déjà ranimé entre-temps
            l.setBlock(spot, Blocks.PLAYER_HEAD.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION,
                    net.minecraft.world.level.block.state.properties.RotationSegment.convertToSegment(p.getYRot() + 180)), 3);
            if (l.getBlockEntity(spot) instanceof SkullBlockEntity sk) sk.setOwner(profile);
            l.playSound(null, spot, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1f, 0.7f);
        });
        return at;
    }

    // ─── Objets ───

    /** Plume du Phénix sur une stèle : le joueur tombé revient sur place. */
    public static boolean ankh(ServerPlayer user, BlockPos pos) { return reviveStele(user, pos); }

    public static boolean isStele(BlockPos pos) { return STELES.containsKey(pos); }

    /** 2.2 — Stèle d'un allié tombé à {@code r} blocs ou moins (la plus proche), ou null. */
    public static BlockPos steleNear(BlockPos at, double r) {
        BlockPos best = null;
        for (var en : STELES.entrySet())
            if (DOWN.contains(en.getValue()) && en.getKey().closerThan(at, r) && (best == null || en.getKey().distSqr(at) < best.distSqr(at))) best = en.getKey();
        return best;
    }

    /** Ranime le joueur tombé de cette stèle (Plume du Phénix, vie de relève du Croisé). */
    /** 2.2 — Joueur à terre de cette stèle (null sinon). */
    public static UUID steleOwner(BlockPos pos) { return STELES.get(pos); }

    public static boolean reviveStele(ServerPlayer user, BlockPos pos) {
        UUID id = STELES.get(pos);
        if (id == null) {
            user.displayClientMessage(WSLang.c("conquest.ankh_no_stele"), true);
            return false;
        }
        ServerPlayer t = user.getServer().getPlayerList().getPlayer(id);
        if (t == null || !DOWN.contains(id)) {
            user.displayClientMessage(WSLang.c("conquest.ankh_absent"), true);
            return false;
        }
        STELES.remove(pos);
        user.serverLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        DOWN.remove(id);
        reviveAt(t, pos);
        ConquestFx.phoenix(user.serverLevel(), t);   // colonne de flammes et ailes de feu
        for (ServerPlayer o : user.serverLevel().players()) o.sendSystemMessage(WSLang.c("conquest.ankh_used", user.getGameProfile().getName(), t.getGameProfile().getName()));
        return true;
    }

    /** Fiole de vie : +1 vie dans la réserve de {@code target} (soi-même ou un coéquipier). */
    public static boolean vial(ServerPlayer user, ServerPlayer target) {
        if (!ConquestManager.inDim(user) || !ConquestManager.member(target.getUUID())) {
            user.displayClientMessage(WSLang.c("conquest.only_here"), true);
            return false;
        }
        LIVES.merge(target.getUUID(), 1, Integer::sum);
        peak(target.getUUID());
        target.serverLevel().playSound(null, target.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 1.4f);
        target.serverLevel().sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 2, target.getZ(), 6, 0.4, 0.3, 0.4, 0);
        com.wavesurvivor.network.ScreenFxPacket.heart(target);   // un cœur monte rejoindre les vies du HUD
        target.sendSystemMessage(WSLang.c("conquest.vial_gained", lives(target.getUUID())));
        if (user != target) user.sendSystemMessage(WSLang.c("conquest.vial_given", target.getGameProfile().getName()));
        return true;
    }

    /** Bannière de ralliement posée sur le sol d'un étage terminé : point de réapparition jusqu'à la fin de la forteresse. */
    public static boolean rally(ServerPlayer p, BlockPos clicked, Direction face) {
        ServerLevel l = p.serverLevel();
        BlockPos at = clicked.relative(face);
        if (!ConquestManager.inDim(p) || ConquestManager.phase() != ConquestManager.Phase.RUN) {
            p.displayClientMessage(WSLang.c("conquest.only_here"), true);
            return false;
        }
        if (face != Direction.UP || !l.getBlockState(at).isAir() || !l.getBlockState(at.above()).isAir()) {
            p.displayClientMessage(WSLang.c("conquest.rally_floor"), true);
            return false;
        }
        if (!ConquestRun.floorFinishedAt(at)) {
            p.displayClientMessage(WSLang.c("conquest.rally_not_done"), true);
            return false;
        }
        if (rally != null && StandardBannerBlockEntity.is(l.getBlockState(rally))) l.setBlock(rally, Blocks.AIR.defaultBlockState(), 3);
        StandardBannerBlockEntity.place(l, at, p);   // 2.2 : aux couleurs de l'étendard personnalisé
        rally = at.immutable();
        rallyOwner = p.getUUID();
        ConquestRun.allowBreak(at);
        l.playSound(null, at, SoundEvents.RAID_HORN.value(), SoundSource.PLAYERS, 0.5f, 1.5f);
        for (ServerPlayer o : l.players()) o.sendSystemMessage(WSLang.c("conquest.rally_set", p.getGameProfile().getName()));
        return true;
    }

    /** Bannière de ralliement plantée par ce joueur (null sinon). */
    public static BlockPos rallyOf(UUID id) { return rally != null && id.equals(rallyOwner) ? rally : null; }

    /** La bannière a été cassée : on revient à l'entrée de l'étage. */
    static void rallyBroken(BlockPos pos) {
        if (pos.equals(rally)) { rally = null; rallyOwner = null; }
        STELES.remove(pos);
    }
}
