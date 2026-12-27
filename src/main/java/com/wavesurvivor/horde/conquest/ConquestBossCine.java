package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.compat.PehkuiCompat;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.ScreenFxPacket;
import com.wavesurvivor.network.TauntCinePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — Arrivée du Boss au sommet, dans la continuité de la provocation ({@link ConquestTaunt}) : la caméra quitte les joueurs et se
 * place face au centre de l'arène, le Boss tombe du ciel devant elle, rugit, lance une réplique à l'équipe (vue par-dessus son
 * épaule), puis chacun reprend la main. Le Boss reste figé et invulnérable jusqu'à l'éveil. Sert aussi aux arènes de boss des mods.
 */
final class ConquestBossCine {

    /** Instants (ticks) : caméra en place, apparition dans le ciel, atterrissage, gros plan, rugissement, épaule, retour, fin, éveil. */
    private static final int SKY = 30, SPAWN = 42, LAND = 52, CLOSE = 66, ROAR = 74, OVER = 100, BACK = 134, END = 158, WAKE = END + 36;
    private static final int QUOTES = 4, WAR_QUOTES = 2;
    private static final Random RNG = new Random();

    private static int t = -1;
    private static Vec3 spot, land;
    private static float yaw;
    private static double height, drop;
    private static boolean war;
    private static UUID main;
    private static final Set<UUID> WATCH = new HashSet<>(), NO_AI = new HashSet<>(), SAFE = new HashSet<>();

    /** Vrai pendant la création du Boss ; {@code LIFTED} : ce qui a été placé directement dans le ciel, et où il serait apparu. */
    private static boolean placing;
    private static final Map<UUID, Vec3> LIFTED = new HashMap<>();

    private ConquestBossCine() {}

    /**
     * Une entité va rejoindre le monde : si c'est le Boss de la scène (ou sa monture), elle y entre directement à son point de départ dans
     * le ciel. Sinon les joueurs la voient un instant au sol, là où le jeu l'a d'abord posée, avant sa chute.
     */
    static void joining(Entity e) {
        if (!placing || !(e instanceof Mob) || Math.abs(e.getY() - spot.y) > 6 || Math.hypot(e.getX() - spot.x, e.getZ() - spot.z) > 5) return;
        LIFTED.put(e.getUUID(), e.position());
        e.moveTo(spot.x, e.getY() + drop, spot.z, yaw, 0);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    static boolean active() { return t >= 0; }

    /** Oublie la scène en cours et rend la vue aux joueurs (fin de partie, forteresse quittée). */
    static void clear(ServerLevel l) {
        if (t >= 0 && l != null) {
            wake(l);
            for (ServerPlayer p : l.players()) if (WATCH.contains(p.getUUID())) free(p, true);
        }
        t = -1;
        WATCH.clear();
        NO_AI.clear();
        SAFE.clear();
        main = null;
    }

    /** Un joueur passe la scène : il reprend la main, le Boss reste figé jusqu'à l'heure prévue. */
    static void skip(ServerPlayer p) { if (WATCH.remove(p.getUUID())) free(p, false); }

    private static void free(ServerPlayer p, boolean stop) {
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.JUMP);
        p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        if (stop) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), TauntCinePacket.stop());
    }

    /**
     * Lance la scène : {@code at} = case où le Boss atterrit, {@code from} = d'où vient l'équipe si elle est au centre,
     * {@code see} = joueurs qui la regardent.
     */
    static void start(ServerLevel l, ConquestFortress fort, BlockPos at, BlockPos from, List<ServerPlayer> see) {
        clear(l);
        t = 0;
        war = fort.type == ConquestMap.Type.BOSS;
        spot = new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        land = spot;
        // Il fait face à l'équipe
        double dx = 0, dz = 0;
        for (ServerPlayer p : see) { dx += p.getX() - spot.x; dz += p.getZ() - spot.z; }
        if (!see.isEmpty()) { dx /= see.size(); dz /= see.size(); }
        if (Math.hypot(dx, dz) < 2) { dx = from.getX() - at.getX(); dz = from.getZ() - at.getZ(); }
        double d = Math.hypot(dx, dz);
        Vec3 dir = d < 0.1 ? new Vec3(0, 0, 1) : new Vec3(dx / d, 0, dz / d);
        yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        // Mesures du Boss (copie jamais ajoutée au monde)
        double w = 1;
        height = 2.6;
        Component name = Component.literal(" ");
        try {
            ConquestRun.Actor a = ConquestRun.tauntActor(l);
            if (a != null) {
                double s = PehkuiCompat.isLoaded() ? a.scale() : 1;
                height = a.entity().getType().getHeight() * s;
                w = a.entity().getType().getWidth() * s;
                name = a.name();
                a.entity().discard();
            }
        } catch (RuntimeException e) { WaveSurvivorMod.LOGGER.warn("[Conquête] Boss impossible à mesurer pour sa cinématique.", e); }
        // Hauteur de chute : le ciel libre au-dessus de lui (nulle sous un plafond bas)
        Vec3 top = spot.add(0, height, 0), sky = top.add(0, 15, 0);
        HitResult r = l.clip(new ClipContext(top, sky, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        drop = (r.getType() == HitResult.Type.MISS ? 15 : r.getLocation().distanceTo(top)) - 1;
        if (drop < 5) drop = 0;
        TauntCinePacket pkt = new TauntCinePacket(END, CLOSE - 4, OVER, shots(l, dir, w, see), name,
                WSLang.c(war ? "conquest.cine.warlord" : "conquest.cine.guardian"),
                Component.literal("« ").append(WSLang.c(war ? "conquest.taunt.final_war." + RNG.nextInt(WAR_QUOTES) : "conquest.taunt.final." + RNG.nextInt(QUOTES)))
                        .append(" »").withStyle(ChatFormatting.ITALIC));
        for (ServerPlayer p : see) {
            WATCH.add(p.getUUID());
            // Zone d'atterrissage dégagée (plus de boss qui tombe sur quelqu'un)
            double px = p.getX() - spot.x, pz = p.getZ() - spot.z, pd = Math.hypot(px, pz), min = 4.5 + w / 2;
            if (pd < min) {
                Vec3 out = pd < 0.3 ? dir : new Vec3(px / pd, 0, pz / pd);
                p.setDeltaMovement(out.x * (0.35 + (min - pd) * 0.2), 0.3, out.z * (0.35 + (min - pd) * 0.2));
                p.hurtMarked = true;
            }
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, END + 20, 9, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, END + 20, 128, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, END + 20, 4, false, false));
            NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), pkt);
        }
        l.playSound(null, at, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2f, 0.5f);
    }

    /** Plans : de face (le ciel, puis la chute), gros plan de trois quarts, par-dessus son épaule vers l'équipe, et de face pour finir. */
    private static List<TauntCinePacket.Key> shots(ServerLevel l, Vec3 dir, double w, List<ServerPlayer> see) {
        double s = Math.max(1, height / 2.4), far = Math.min(11, 7.5 * s), near = Math.min(7.5, Math.max(3.6 * s, w + 2.2));
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        Vec3 head = spot.add(0, height * 0.85, 0), chest = spot.add(0, height * 0.6, 0);
        Vec3 view = openAxis(dir, far + 1.5, see);   // axe des plans de face : personne entre la caméra et lui
        Vec3 front = ConquestTaunt.seen(l, null, head, spot.add(view.scale(far)).add(0, 1.3, 0));
        Vec3 up = drop > 0 ? spot.add(0, height + drop * 0.55, 0) : chest;
        Vec3 close = openAxis(dir.yRot((float) Math.toRadians(-28)), near, see);
        Vec3 low = ConquestTaunt.seen(l, null, head, spot.add(close.scale(near)).add(0, Math.max(0.7, height * 0.3), 0));
        Vec3 low2 = ConquestTaunt.seen(l, null, head, spot.add(close.scale(near * 0.82)).add(0, Math.max(0.9, height * 0.4), 0));
        Vec3 team = see.isEmpty() ? spot.add(dir.scale(8)) : Vec3.ZERO;
        for (ServerPlayer p : see) team = team.add(p.position().scale(1.0 / see.size()));
        team = team.add(0, 1, 0);
        Vec3 back = ConquestTaunt.seen(l, null, head, spot.add(side.scale(Math.min(3, w / 2 + 0.9))).add(dir.scale(-Math.min(6, Math.max(2 * s, w + 1.1))))
                .add(0, height + (w > 1.3 ? 1.3 : 0.5), 0));
        Vec3 end = ConquestTaunt.seen(l, null, head, spot.add(view.scale(Math.min(12, far + 1.5))).add(0, 2.2, 0));
        return List.of(
                new TauntCinePacket.Key(SKY, front, up, false),
                new TauntCinePacket.Key(SPAWN, front, up, false),
                new TauntCinePacket.Key(LAND, front, chest, false),
                new TauntCinePacket.Key(CLOSE - 1, front.add(view.scale(-0.5)), chest, false),
                new TauntCinePacket.Key(CLOSE, low, head, true),
                new TauntCinePacket.Key(OVER - 1, low2, head, false),
                new TauntCinePacket.Key(OVER, back, team, true),
                new TauntCinePacket.Key(BACK - 1, back.add(dir.scale(0.6)), team, false),
                new TauntCinePacket.Key(BACK, end, chest, true));
    }

    /** Direction la plus proche de {@code dir} où aucun joueur ne se trouve entre la caméra (à {@code dist}) et le Boss. */
    private static Vec3 openAxis(Vec3 dir, double dist, List<ServerPlayer> see) {
        for (int a : new int[]{0, 25, -25, 40, -40, 55, -55, 75, -75}) {
            Vec3 v = dir.yRot((float) Math.toRadians(a));
            boolean ok = true;
            for (ServerPlayer p : see) {
                double x = p.getX() - spot.x, z = p.getZ() - spot.z, along = x * v.x + z * v.z, off = Math.abs(x * v.z - z * v.x);
                if (along > 0 && along < dist + 1 && off < 0.9 + along * 0.32) { ok = false; break; }   // le cadre s'élargit vers le Boss
            }
            if (ok) return v;
        }
        return dir;
    }

    /** Un tick de la scène (appelé à chaque tick du serveur). */
    static void tick(ServerLevel l) {
        if (t < 0) return;
        try { play(l, ++t); } catch (RuntimeException e) {   // un Boss d'un autre mod ne doit jamais bloquer le combat
            WaveSurvivorMod.LOGGER.warn("[Conquête] Cinématique du Boss interrompue.", e);
            if (!ConquestRun.bossOut()) ConquestRun.spawnBoss(l);
            clear(l);
        }
    }

    private static void play(ServerLevel l, int now) {
        BlockPos c = BlockPos.containing(spot);
        if (now < LAND && now % 2 == 0) {   // les flammes convergent vers le point d'impact (count 0 : la vitesse donne la direction)
            double r = 8 - now * 0.1;
            for (int k = 0; k < 8; k++) {
                double a = RNG.nextDouble() * Math.PI * 2, h = RNG.nextDouble() * 2.5, x = spot.x + r * Math.cos(a), z = spot.z + r * Math.sin(a);
                l.sendParticles(war ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, x, spot.y + h, z, 0, spot.x - x, 0.4 - h, spot.z - z, 0.08);
            }
            l.sendParticles(ParticleTypes.LARGE_SMOKE, spot.x, spot.y + 0.3, spot.z, 2, 0.5, 0.1, 0.5, 0.01);
        }
        if (now < SPAWN && now % 14 == 0) {
            l.playSound(null, c, SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 3f, 0.7f);
            shake(l, 0.25f, 8);
        }
        if (now == SPAWN) {
            LIFTED.clear();
            placing = true;
            try { ConquestRun.spawnBoss(l); } finally { placing = false; }
            for (UUID id : ConquestRun.bossIds()) if (l.getEntity(id) instanceof LivingEntity e) {
                if (e instanceof Mob m && !m.isNoAi()) { m.setNoAi(true); NO_AI.add(id); }   // figé jusqu'à l'éveil
                if (!e.isInvulnerable()) { e.setInvulnerable(true); SAFE.add(id); }
                if (main == null) {   // pile au centre du cadre
                    main = id;
                    Vec3 g = LIFTED.get(id);
                    land = new Vec3(spot.x, g != null ? g.y : e.getY(), spot.z);
                    if (e.getRootVehicle() instanceof Mob m && m != e) {   // sa monture tombe et reste figée avec lui
                        if (!m.isNoAi()) { m.setNoAi(true); NO_AI.add(m.getUUID()); }
                        if (!m.isInvulnerable()) { m.setInvulnerable(true); SAFE.add(m.getUUID()); }
                    }
                }
            }
            for (Map.Entry<UUID, Vec3> en : LIFTED.entrySet()) {   // un sbire venu avec lui : à sa place, au sol
                Entity o = l.getEntity(en.getKey());
                if (o != null && !SAFE.contains(en.getKey()) && !en.getKey().equals(main)) o.teleportTo(en.getValue().x, en.getValue().y, en.getValue().z);
            }
            LIFTED.clear();
            if (main == null) { clear(l); return; }
            if (drop > 0) l.playSound(null, c, SoundEvents.ELYTRA_FLYING, SoundSource.HOSTILE, 0.7f, 1.6f);
        }
        if (now >= SPAWN && main != null && l.getEntity(main) instanceof LivingEntity e) {
            double k = Math.min(1, (now - SPAWN) / (double) (LAND - SPAWN));
            Entity root = e.getRootVehicle();   // lui-même, ou sa monture
            if (now <= LAND) root.teleportTo(land.x, land.y + drop * (1 - k * k), land.z);   // il tombe de plus en plus vite
            root.setDeltaMovement(Vec3.ZERO);
            root.fallDistance = 0;
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0;
            if (root instanceof LivingEntity mount && mount != e) pose(mount, 0);
            pose(e, now >= CLOSE && now < OVER ? (float) Math.sin(now * 0.12) * 8 : 0);
            if (now < LAND) l.sendParticles(war ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, e.getX(), e.getY() + height / 2, e.getZ(), 6, 0.4, height / 4, 0.4, 0.02);
            if (now > LAND && now % 5 == 0) l.sendParticles(ParticleTypes.ENCHANT, e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ(), 8, 0.6, 0.8, 0.6, 0.6);
            if (now == ROAR) {
                e.swing(InteractionHand.MAIN_HAND, true);
                l.playSound(null, c, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 4f, war ? 0.55f : 0.75f);
                l.playSound(null, c, SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.5f, war ? 0.6f : 0.9f);
                l.sendParticles(war ? ParticleTypes.SOUL : ParticleTypes.LARGE_SMOKE, land.x, land.y + 0.1, land.z, 14, 1.2, 0.05, 1.2, 0.02);
                shake(l, war ? 1.2f : 0.8f, 18);
            }
        }
        if (now == LAND) {
            l.sendParticles(ParticleTypes.EXPLOSION, spot.x, spot.y + 0.4, spot.z, 5, 1.6, 0.1, 1.6, 0);
            l.sendParticles(ParticleTypes.CLOUD, spot.x, spot.y + 0.2, spot.z, 40, 0.6, 0.05, 0.6, 0.22);
            l.sendParticles(war ? ParticleTypes.SOUL : ParticleTypes.LAVA, spot.x, spot.y + 0.6, spot.z, 40, 1.5, 0.4, 1.5, 0.05);
            ConquestFx.shockwave(l, spot);
            shake(l, 1.3f, 18);
        }
        if (now == END) {   // les joueurs reprennent la main, le Boss s'éveille un peu plus tard
            for (ServerPlayer p : l.players()) if (WATCH.contains(p.getUUID())) free(p, false);
            WATCH.clear();
            for (ServerPlayer p : l.players()) if (ConquestManager.member(p.getUUID())) p.displayClientMessage(WSLang.c("conquest.cine.waking"), true);
        }
        if (now < WAKE) return;
        l.playSound(null, c, SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 0.7f);
        clear(l);
    }

    private static void wake(ServerLevel l) {
        for (UUID id : NO_AI) if (l.getEntity(id) instanceof Mob m) m.setNoAi(false);
        for (UUID id : SAFE) { Entity e = l.getEntity(id); if (e != null) e.setInvulnerable(false); }
        if (main != null && t < LAND && l.getEntity(main) != null) l.getEntity(main).getRootVehicle().teleportTo(land.x, land.y, land.z);
    }

    private static void pose(LivingEntity e, float turn) {
        e.setYRot(yaw);
        e.setXRot(0);
        e.setYHeadRot(yaw + turn);
        e.setYBodyRot(yaw);
    }

    private static void shake(ServerLevel l, float power, int ticks) {
        for (ServerPlayer p : l.players()) if (WATCH.contains(p.getUUID())) ScreenFxPacket.send(p, 0, power, ticks);
    }
}
