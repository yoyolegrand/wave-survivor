package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.NetworkHandler;
import com.wavesurvivor.network.ScreenFxPacket;
import com.wavesurvivor.network.TauntCinePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — Provocation du Boss : à l'arrivée sur une île, l'équipe voit au balcon de la forteresse le Boss qu'elle affrontera au sommet.
 * Il la toise, rugit, lance une réplique, puis se retourne et rentre tranquillement. La caméra quitte le joueur
 * ({@link TauntCinePacket}) ; chacun peut passer la scène. Le figurant est une copie sans IA, invulnérable, retirée à la fin.
 */
@Mod.EventBusSubscriber(modid = WaveSurvivorMod.MODID)
public final class ConquestTaunt {

    private static final String TAG = "ws_taunt";
    private static final int QUOTES = 6, WAR_QUOTES = 3;
    private static final Random RNG = new Random();
    /** Instants de la scène (ticks), étirés pour le Seigneur de guerre. */
    private static final int FRONT = 40, ROAR = 54, OVER = 76, TURN = 100, WALK = 110, BACK = 142, END = 164;

    private static ConquestFortress fort;
    /** Prochain départ possible, début de la scène (−1 = pas commencée). */
    private static long due = -1, startAt = -1;
    private static UUID actor;
    private static String lastQuote = "";
    private static Vec3 spot;
    private static double exitZ;
    private static float k = 1;
    private static boolean walks;
    private static final Set<UUID> WATCH = new HashSet<>();

    private ConquestTaunt() {}

    /** L'équipe vient d'arriver : la scène part dès que l'île est affichée. */
    static void arm(MinecraftServer server, ConquestFortress f) {
        clear(server);
        if (!ConquestRules.cfg().bossTaunt || f.gen.balcony == null) return;
        fort = f;
        due = server.getTickCount() + 40;
    }

    /** Commande de test : rejoue la scène de la forteresse en cours. */
    public static boolean replay(MinecraftServer server) {
        ConquestFortress f = ConquestRun.fortress();
        if (f == null || !f.built || f.gen.balcony == null) return false;
        clear(server);
        fort = f;
        due = server.getTickCount() + 5;
        return true;
    }

    static void clear(MinecraftServer server) {
        ServerLevel l = server == null ? null : server.getLevel(ConquestManager.DIM);
        if (l != null) {
            if (actor != null && l.getEntity(actor) != null) l.getEntity(actor).discard();
            if (startAt >= 0) for (ServerPlayer p : l.players()) if (WATCH.contains(p.getUUID())) free(p, true);
        }
        fort = null;
        due = startAt = -1;
        actor = null;
        WATCH.clear();
    }

    /** Un joueur passe la scène (ou l'a coupée dans ses options) : il reprend la main tout de suite. */
    static void skip(ServerPlayer p) { if (WATCH.remove(p.getUUID())) free(p, false); }

    private static void free(ServerPlayer p, boolean stop) {
        p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        p.removeEffect(MobEffects.JUMP);
        p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        if (stop) NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), TauntCinePacket.stop());
    }

    private static int at(int t) { return Math.round(t * k); }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || fort == null) return;
        MinecraftServer server = ev.getServer();
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (l == null || ConquestManager.phase() != ConquestManager.Phase.RUN || ConquestRun.fortress() != fort) { clear(server); return; }
        long now = server.getTickCount();
        try {
            if (startAt >= 0) play(l, (int) (now - startAt));
            else if (now >= due && fort.built && !ConquestManager.loading()) start(l, now);
        } catch (RuntimeException e) {   // un Boss d'un autre mod ne doit jamais bloquer la partie
            WaveSurvivorMod.LOGGER.warn("[Conquête] Provocation du Boss interrompue.", e);
            clear(server);
        }
    }

    private static void start(ServerLevel l, long now) {
        List<ServerPlayer> team = l.players().stream().filter(p -> ConquestManager.member(p.getUUID()) && p.isAlive() && !p.isSpectator()).toList();
        ConquestRun.Actor a = team.isEmpty() ? null : ConquestRun.tauntActor(l);
        if (a == null) { clear(l.getServer()); return; }
        boolean war = fort.type == ConquestMap.Type.BOSS;
        k = war ? 1.45f : 1f;
        int[] b = fort.gen.balcony;
        BlockPos o = fort.world(b[0], b[1], b[2]);
        spot = new Vec3(o.getX() + 0.5, o.getY(), o.getZ() + 0.5);
        exitZ = fort.world(b[0], b[1], b[4]).getZ() + 0.5;
        LivingEntity e = a.entity();
        e.addTag(TAG);
        e.setInvulnerable(true);
        e.setCustomNameVisible(false);
        if (e instanceof Mob m) m.setNoAi(true);
        pose(e, 0, 30);
        if (!l.addFreshEntity(e)) { clear(l.getServer()); return; }
        if (a.scale() != 1) com.wavesurvivor.compat.PehkuiCompat.setScale(e, a.scale());
        actor = e.getUUID();
        double size = com.wavesurvivor.compat.PehkuiCompat.isLoaded() ? a.scale() : 1, h = e.getType().getHeight() * size;
        walks = e.getType().getWidth() * size <= 3.4 && !e.isNoGravity();   // trop large pour l'arche ou volant : il part en fumée
        startAt = now;
        String q;
        do q = war ? "conquest.taunt.war." + RNG.nextInt(WAR_QUOTES) : "conquest.taunt.quote." + RNG.nextInt(QUOTES); while (q.equals(lastQuote));
        lastQuote = q;   // jamais deux fois de suite la même réplique
        TauntCinePacket pkt = new TauntCinePacket(at(END), at(FRONT) + 4, at(OVER), shots(l, e, h), a.name(),
                WSLang.c(war ? "conquest.cine.warlord" : "conquest.cine.guardian"), Component.literal("« ").append(WSLang.c(q)).append(" »").withStyle(ChatFormatting.ITALIC));
        for (ServerPlayer p : team) {
            WATCH.add(p.getUUID());
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, at(END) + 10, 9, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.JUMP, at(END) + 10, 128, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, at(END) + 10, 4, false, false));
            NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), pkt);
        }
    }

    /** Plans : de face en s'approchant, par-dessus son épaule (il toise les joueurs), puis de face pendant qu'il rentre. */
    private static List<TauntCinePacket.Key> shots(ServerLevel l, LivingEntity e, double h) {
        double s = Math.max(1, h / 2.4);
        Vec3 head = spot.add(0, h * 0.85, 0), chest = spot.add(0, h * 0.62, 0);
        BlockPos ap = fort.arrivalPoint();
        Vec3 players = new Vec3(ap.getX() + 0.5, ap.getY() + 1, ap.getZ() + 0.5);
        // Épaule : à côté de lui et un peu au-dessus ; plus haut s'il est large (bête à quatre pattes, colosse), sans sortir du passage (5 × 7)
        double w = e.getType().getWidth() * (h / e.getType().getHeight());
        Vec3 behind = spot.add(Math.min(2, w / 2 + 0.85), Math.min(6.4, h + (w > 1.3 ? 1.3 : 0.55)), -Math.min(3.8, Math.max(1.9 * s, w + 0.9)));
        return List.of(
                new TauntCinePacket.Key(at(FRONT), seen(l, e, head, spot.add(4 * s, 0.9, 9 * s)), chest, false),
                new TauntCinePacket.Key(at(OVER) - 1, seen(l, e, head, spot.add(1.2, 1.0, 5.2 * s)), head, false),
                new TauntCinePacket.Key(at(OVER), behind, players, true),
                new TauntCinePacket.Key(at(TURN) - 1, behind.add(-0.25, 0.1, 0.5), players, false),
                new TauntCinePacket.Key(at(TURN), seen(l, e, head, spot.add(-3 * s, 1.5, 8 * s)), chest, true),
                new TauntCinePacket.Key(at(BACK), seen(l, e, head, spot.add(-1, 1.9, 6.5 * s)), chest.add(0, 0, -4), false));
    }

    /** La caméra ne traverse aucun bloc : elle se rapproche de la tête du Boss s'il y a un obstacle entre les deux. */
    static Vec3 seen(ServerLevel l, Entity e, Vec3 head, Vec3 want) {
        HitResult r = l.clip(new ClipContext(head, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
        if (r.getType() == HitResult.Type.MISS) return want;
        Vec3 d = r.getLocation().subtract(head);
        return head.add(d.scale(Math.max(0.3, 1 - 0.6 / Math.max(0.6, d.length()))));
    }

    private static void pose(LivingEntity e, float yaw, float pitch) {
        if (e.tickCount == 0) e.moveTo(spot.x, spot.y, spot.z, yaw, pitch);
        e.setYRot(yaw);
        e.setXRot(pitch);
        e.setYHeadRot(yaw);
        e.setYBodyRot(yaw);
    }

    private static void play(ServerLevel l, int t) {
        if (t == at(END)) {   // la vue est revenue au joueur : il reprend la main (le Boss finit de rentrer)
            for (ServerPlayer p : l.players()) if (WATCH.contains(p.getUUID())) free(p, false);
            WATCH.clear();
        }
        if (!(l.getEntity(actor) instanceof LivingEntity e)) {
            if (t > at(END)) clear(l.getServer());
            return;
        }
        e.clearFire();
        boolean war = fort.type == ConquestMap.Type.BOSS;
        if (t < at(TURN)) {   // il toise l'équipe, d'un côté puis de l'autre
            pose(e, 0, 28);
            e.setYHeadRot((float) Math.sin(t * 0.07) * 14);
            if (t % 3 == 0) l.sendParticles(war ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.SMOKE, spot.x, spot.y + 0.2, spot.z, 2, 0.6, 0.1, 0.6, 0.01);
        }
        if (t == at(20)) l.playSound(null, BlockPos.containing(spot), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 4f, 0.7f);
        if (t == at(ROAR)) {
            e.swing(InteractionHand.MAIN_HAND, true);
            l.playSound(null, BlockPos.containing(spot), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 5f, war ? 0.55f : 0.75f);
            l.playSound(null, BlockPos.containing(spot), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 3f, war ? 0.6f : 0.9f);
            l.sendParticles(war ? ParticleTypes.SOUL : ParticleTypes.LARGE_SMOKE, spot.x, spot.y + 0.3, spot.z, 40, 1.6, 0.2, 1.6, 0.03);
            for (ServerPlayer p : l.players()) if (WATCH.contains(p.getUUID())) ScreenFxPacket.send(p, 0, war ? 1.2f : 0.8f, 18);
        }
        if (t >= at(TURN) && t < at(WALK)) pose(e, 180f * (t - at(TURN)) / Math.max(1, at(WALK) - at(TURN)), 0);
        if (t < at(WALK)) return;
        if (walks) {   // il rentre d'un pas tranquille
            pose(e, 180, 0);
            e.setPos(spot.x, spot.y, Math.max(exitZ, e.getZ() - 0.14));
            if (t % 8 == 0) l.playSound(null, e.blockPosition(), SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 1.5f, 0.6f);
        }
        if (!walks && t >= at(WALK) + 6 || e.getZ() <= exitZ + 0.01 || t > at(END) + 60) {
            l.sendParticles(ParticleTypes.LARGE_SMOKE, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 60, 0.7, e.getBbHeight() / 3, 0.7, 0.02);
            e.discard();
            actor = null;
            if (t > at(END)) clear(l.getServer());
            else actor = new UUID(0, 0);   // parti avant la fin de la scène : les joueurs sont libérés à l'heure prévue
        }
    }

    /** Figurant resté dans une sauvegarde (jeu coupé pendant la scène) : jamais rechargé. Boss du sommet : placé avant d'entrer dans le monde. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent ev) {
        if (!ev.getLevel().isClientSide && ev.loadedFromDisk() && ev.getEntity().getTags().contains(TAG)) ev.setCanceled(true);
        else if (!ev.getLevel().isClientSide && !ev.loadedFromDisk()) ConquestBossCine.joining(ev.getEntity());
    }
}
