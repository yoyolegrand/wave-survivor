package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.conquest.gen.FortressGen;
import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import com.wavesurvivor.network.ScreenFxPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — LA CRYPTE : donjon facultatif sous l'île (plan et décor : {@code gen/CryptPass}, {@code gen/CryptDecor}). Chaque salle réveille ses
 * morts au premier visiteur ; un sceau attend au bout de chacune des deux ailes, l'équipe les partage. Les deux sceaux lèvent la grille de la
 * rotonde. En bas, la grande salle se referme sur l'équipe et le gardien de la crypte se dresse ; ses gardes sortent des sarcophages aux deux
 * tiers puis au tiers de sa vie. Victoire : un coffre de gardien par joueur, une bénédiction, et un cercle qui ramène à l'entrée. Trente
 * secondes sans personne dans la salle : le gardien se rendort. Rien de tout cela ne compte dans l'objectif des étages.
 */
public final class ConquestCrypt {

    private ConquestCrypt() { }

    private enum St { IDLE, FIGHT, DONE }

    private static final String TAG = "ws_crypt_seal";
    private static final Item[] SEALS = {Items.HEART_OF_THE_SEA, Items.ECHO_SHARD};
    private static final Random RNG = new Random();

    private static ConquestFortress fort;
    private static FortressGen.Crypt crypt;
    private static St st = St.IDLE;
    private static long ticks;
    private static boolean open;
    /** Sceaux encore sur leur socle : salle, puis objet montré. */
    private static final Map<Integer, Integer> SEALED = new HashMap<>();
    private static final Map<Integer, UUID> SHOWN = new HashMap<>();
    private static final Set<Integer> AWAKE = new HashSet<>();
    /** Morts réveillés : salle qu'ils gardent. */
    private static final Map<UUID, Integer> MOBS = new HashMap<>();
    private static final Set<UUID> TOLD = new HashSet<>();
    private static UUID keeper;
    private static final Set<UUID> GUARDS = new HashSet<>();
    private static int away, waves;
    private static ServerBossEvent bar;
    /** Joueurs sur le cercle de retour : tours d'attente. */
    private static final Map<UUID, Integer> RISING = new HashMap<>();

    static void clear(ServerLevel l) {
        if (l != null) for (UUID id : SHOWN.values()) { Entity e = l.getEntity(id); if (e != null) e.discard(); }
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        fort = null;
        crypt = null;
        st = St.IDLE;
        open = false;
        keeper = null;
        away = waves = 0;
        SEALED.clear();
        SHOWN.clear();
        AWAKE.clear();
        MOBS.clear();
        TOLD.clear();
        GUARDS.clear();
        RISING.clear();
    }

    /** Début d'une forteresse : coffre et tonneaux du premier niveau garnis. */
    static void begin(ServerLevel l, ConquestFortress f) {
        clear(l);
        if (f.gen.crypt == null) return;
        fort = f;
        crypt = f.gen.crypt;
        for (int i = 0; i < crypt.rooms().size(); i++) if (crypt.rooms().get(i).seal() != null) SEALED.put(i, SEALED.size() % SEALS.length);
        if (crypt.chest() != null) fill(l, at(crypt.chest()), ConquestLoot.Chest.NORMAL);
        for (int[] b : crypt.barrels()) fill(l, at(b), ConquestLoot.Chest.BARREL);
    }

    private static void fill(ServerLevel l, BlockPos p, ConquestLoot.Chest kind) {
        if (!(l.getBlockEntity(p) instanceof Container ct)) return;
        ConquestLoot.fill(ct, fort.n, kind, RNG);
        ConquestChests.track(ct, p, kind, fort.n, false);
    }

    private static BlockPos at(int[] c) { return fort.world(c[0], c[1], c[2]); }

    /** Pas de la porte du mausolée (commande de test), ou null. */
    public static BlockPos doorPos() { return crypt == null ? null : at(crypt.door()); }

    /** Entrée à trouver (Boussole des profondeurs) : null sans crypte ou une fois son gardien vaincu. */
    static BlockPos toFind() { return st == St.DONE ? null : doorPos(); }

    private static long cell(Entity e) {
        BlockPos o = fort.origin, p = e.blockPosition();
        return BlockPos.asLong(p.getX() - o.getX(), p.getY() - o.getY(), p.getZ() - o.getZ());
    }

    /** Dans la grande salle, derrière sa grille. */
    private static boolean inHall(Entity e, int below) {
        BlockPos o = fort.origin, p = e.blockPosition();
        int y = p.getY() - o.getY(), low = crypt.heart()[1];
        return y >= low - below && y <= low + crypt.height() && crypt.hall().contains(FortressGen.xz(p.getX() - o.getX(), p.getZ() - o.getZ()));
    }

    /** Appelé toutes les 10 ticks par ConquestRun. */
    static void tick(ServerLevel l, List<ServerPlayer> team) {
        if (fort == null) return;
        ticks++;
        breath(l, team);
        for (ServerPlayer p : team) {
            long c = cell(p);
            if (!crypt.cells().contains(c)) continue;
            if (BlockPos.getY(c) < crypt.door()[1] - 4 && TOLD.add(p.getUUID())) {
                title(p, "conquest.crypt.title", st == St.DONE ? "conquest.crypt.sub_done" : "conquest.crypt.sub");
                p.playNotifySound(SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1f, 0.6f);
            }
            for (int i = 0; i < crypt.rooms().size(); i++) {
                FortressGen.CryptRoom r = crypt.rooms().get(i);
                if (!r.cells().contains(c)) continue;
                if (AWAKE.add(i)) wake(l, i, r);
                if (ticks % 3 == 0 && armed(i)) shoot(l, r, p);
                break;
            }
        }
        seals(l, team);
        if (ticks % 4 == 0) leash(l);
        switch (st) {
            case IDLE -> {
                if (!open) break;
                BlockPos h = at(crypt.heart());
                for (ServerPlayer p : team) if (inHall(p, 0) && p.distanceToSqr(Vec3.atCenterOf(h)) < 11 * 11) { rise(l, team); break; }
            }
            case FIGHT -> fight(l, team);
            default -> circle(l, team);
        }
    }

    /** Un souffle froid sort du mausolée tant que la crypte garde son maître. */
    private static void breath(ServerLevel l, List<ServerPlayer> team) {
        if (st == St.DONE) return;
        BlockPos d = at(crypt.door());
        boolean near = false;
        for (ServerPlayer p : team) near |= p.distanceToSqr(Vec3.atCenterOf(d)) < 36 * 36;
        if (!near) return;
        l.sendParticles(ParticleTypes.SOUL, d.getX() + 0.5, d.getY() + 0.4, d.getZ() + 0.5, 1, 0.6, 0.3, 0.6, 0.01);
        l.sendParticles(ParticleTypes.WHITE_ASH, d.getX() + 0.5, d.getY() + 1, d.getZ() + 0.5, 4, 0.7, 0.6, 0.7, 0.02);
        if (ticks % 10 == 0) l.playSound(null, d, SoundEvents.SOUL_ESCAPE, SoundSource.AMBIENT, 0.8f, 0.6f);
    }

    private static void title(ServerPlayer p, String title, String sub) {
        p.connection.send(new ClientboundSetTitleTextPacket(WSLang.c(title)));
        p.connection.send(new ClientboundSetSubtitleTextPacket(WSLang.c(sub)));
    }

    // ─── Salles ───

    /** Premier visiteur d'une salle : deux à quatre morts se lèvent. */
    private static void wake(ServerLevel l, int i, FortressGen.CryptRoom r) {
        List<int[]> spots = new ArrayList<>(r.spots());
        Collections.shuffle(spots, RNG);
        int n = Math.min(spots.size(), 2 + RNG.nextInt(fort.n >= 4 ? 3 : 2));
        for (int k = 0; k < n; k++) {
            LivingEntity le = small(l, at(spots.get(k)));
            if (le != null) MOBS.put(le.getUUID(), i);
        }
        l.playSound(null, at(r.spots().isEmpty() ? crypt.heart() : r.spots().get(0)), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 1.4f, 0.7f);
    }

    /** Un monstre assez petit pour tenir ici (sinon on passe au suivant du tirage). */
    private static LivingEntity small(ServerLevel l, BlockPos p) {
        List<HordeEntity> pool = new ArrayList<>(ConquestRules.pool(ConquestRules.virtualWave(fort.n, 1)));
        Collections.shuffle(pool, RNG);
        for (HordeEntity t : pool) {
            LivingEntity le = ConquestRun.spawnUnit(l, t, p, 1, 1, false);
            if (le == null) continue;
            le.setPos(le.getX(), le.getY() + 0.1, le.getZ());
            if (le.getBbWidth() > 1.4 || le.getBbHeight() > 3.4 || !l.noCollision(le)) {
                le.discard();
                continue;
            }
            l.sendParticles(ParticleTypes.SOUL, le.getX(), le.getY() + 0.6, le.getZ(), 12, 0.35, 0.6, 0.35, 0.03);
            return le;
        }
        return null;
    }

    /** Les fentes tirent tant que la salle n'est pas vaincue (ou que son sceau est en place). */
    private static boolean armed(int room) { return SEALED.containsKey(room) || MOBS.containsValue(room); }

    private static void shoot(ServerLevel l, FortressGen.CryptRoom r, ServerPlayer p) {
        if (r.slits().isEmpty()) return;
        List<int[]> all = new ArrayList<>(r.slits());
        Collections.shuffle(all, RNG);
        for (int i = 0; i < Math.min(2, all.size()); i++) {
            int[] d = all.get(i);
            BlockPos dp = at(d);
            ConquestFx.dispenserWarn(l, dp, Direction.fromDelta(d[3], 0, d[4]), 10);
            ConquestFortress f0 = fort;
            ConquestFx.later(10, () -> {   // le tir part une demi-seconde plus tard, vers la place du joueur à ce moment
                if (fort != f0 || !p.isAlive() || p.isSpectator() || !r.cells().contains(cell(p))) return;
                Arrow a = new Arrow(l, dp.getX() + 0.5 + d[3] * 0.7, dp.getY() + 0.5, dp.getZ() + 0.5 + d[4] * 0.7);
                a.pickup = AbstractArrow.Pickup.DISALLOWED;
                Vec3 to = p.getEyePosition().subtract(a.position());
                a.shoot(to.x, to.y + to.horizontalDistance() * 0.05, to.z, 1.4f, 7f);
                l.addFreshEntity(a);
                l.playSound(null, dp, SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1f, 1f);
            });
        }
    }

    /** Un mort sorti de la crypte ou tombé sous l'île revient dans sa salle. */
    private static void leash(ServerLevel l) {
        MOBS.keySet().removeIf(id -> !(l.getEntity(id) instanceof LivingEntity e) || !e.isAlive());
        for (var en : MOBS.entrySet()) {
            FortressGen.CryptRoom r = crypt.rooms().get(en.getValue());
            if (!(l.getEntity(en.getKey()) instanceof LivingEntity e) || r.spots().isEmpty()) continue;
            BlockPos home = at(r.spots().get(0));
            if (Math.abs(e.getY() - home.getY()) < 10 && e.distanceToSqr(Vec3.atCenterOf(home)) < 44 * 44) continue;
            back(e, home);
        }
    }

    private static void back(Entity e, BlockPos to) {
        e.setDeltaMovement(Vec3.ZERO);
        e.fallDistance = 0;
        e.teleportTo(to.getX() + 0.5, to.getY() + 0.1, to.getZ() + 0.5);
    }

    // ─── Sceaux et grille ───

    private static void seals(ServerLevel l, List<ServerPlayer> team) {
        for (int i : List.copyOf(SEALED.keySet())) {
            BlockPos p = at(crypt.rooms().get(i).seal());
            double near = 1e9;
            ServerPlayer who = null;
            for (ServerPlayer o : team) {
                double d = o.distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
                if (Math.abs(o.getY() - p.getY()) < 3 && d < near) { near = d; who = o; }
            }
            if (near > 32 * 32) continue;
            show(l, i, p);
            if (near < 1.9 * 1.9) { take(l, i, who); continue; }
            l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + 0.5, p.getY() + 0.9, p.getZ() + 0.5, 2, 0.25, 0.25, 0.25, 0.005);
        }
    }

    private static void show(ServerLevel l, int i, BlockPos p) {
        UUID id = SHOWN.get(i);
        if (id != null && l.getEntity(id) != null) return;
        for (ItemEntity e : l.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(0.8), x -> x.getPersistentData().getBoolean(TAG))) e.discard();   // jamais deux au même endroit
        ItemEntity e = new ItemEntity(l, p.getX() + 0.5, p.getY() + 0.6, p.getZ() + 0.5, new ItemStack(SEALS[SEALED.get(i)]), 0, 0, 0);
        e.setNeverPickUp();
        e.setUnlimitedLifetime();
        e.setNoGravity(true);
        e.setInvulnerable(true);
        e.setGlowingTag(true);
        e.getPersistentData().putBoolean(TAG, true);
        l.addFreshEntity(e);
        SHOWN.put(i, e.getUUID());
    }

    private static void take(ServerLevel l, int i, ServerPlayer who) {
        Entity e = SHOWN.containsKey(i) ? l.getEntity(SHOWN.remove(i)) : null;
        if (e != null) e.discard();
        BlockPos p = at(crypt.rooms().get(i).seal());
        int kind = SEALED.remove(i), left = SEALED.size();
        String icon = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(SEALS[kind]).toString();
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX() + 0.5, p.getY() + 0.8, p.getZ() + 0.5, 30, 0.3, 0.4, 0.3, 0.06);
        l.playSound(null, p, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.2f, 0.9f);
        int total = crypt.sockets().size();
        for (ServerPlayer o : members(l))
            EventFeedPacket.toPlayer(o, WSLang.c("conquest.crypt.seal", who.getGameProfile().getName(), total - left, total), icon, EventFeedPacket.HORDE, false);
        BlockPos s = at(crypt.sockets().get(Math.min(kind, total - 1)));   // son socle s'allume près de la grille
        l.setBlock(s, crypt.lit(), 3);
        l.playSound(null, s, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.2f, 0.8f);
        if (left > 0 || open) return;
        open = true;
        bars(l, crypt.gate(), false);
        ScreenFxPacket.shakeNear(l, at(crypt.gate().get(0)), 40, 0.35f, 20);
        for (ServerPlayer o : members(l)) o.sendSystemMessage(WSLang.c("conquest.crypt.gate_open"));
    }

    private static List<ServerPlayer> members(ServerLevel l) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : l.players()) if (ConquestManager.member(p.getUUID())) out.add(p);
        return out;
    }

    /** Clic droit sur une des deux grilles : ce qu'il manque, ou rejoindre le combat. @return vrai si le clic est pris */
    static boolean click(ServerPlayer p, BlockPos pos, InteractionHand hand) {
        if (fort == null || !ConquestManager.member(p.getUUID()) || !p.level().getBlockState(pos).is(Blocks.IRON_BARS)) return false;
        boolean up = holds(crypt.gate(), pos), down = holds(crypt.hallGate(), pos);
        if (!up && !down) return false;
        if (hand != InteractionHand.MAIN_HAND) return true;
        if (up) p.displayClientMessage(WSLang.c(SEALED.size() > 1 ? "conquest.crypt.locked2" : "conquest.crypt.locked1"), true);
        else if (st == St.FIGHT && !inHall(p, 1)) {
            back(p, at(crypt.circle()));
            p.serverLevel().playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1f, 0.7f);
        }
        return true;
    }

    private static boolean holds(List<int[]> set, BlockPos pos) {
        for (int[] c : set) if (at(c).equals(pos)) return true;
        return false;
    }

    /** Grille posée (fermée) ou retirée (ouverte). */
    private static void bars(ServerLevel l, List<int[]> gate, boolean close) {
        if (gate.isEmpty()) return;
        for (int[] c : gate) {
            BlockPos p = at(c);
            BlockState s = l.getBlockState(p);
            if (close && s.isAir()) l.setBlock(p, Blocks.IRON_BARS.defaultBlockState(), 3);
            else if (!close && s.is(Blocks.IRON_BARS)) {
                l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                l.sendParticles(ParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 3, 0.2, 0.3, 0.2, 0.01);
            }
        }
        if (close) for (int[] c : gate) {
            BlockPos p = at(c);
            BlockState s = l.getBlockState(p), up = Block.updateFromNeighbourShapes(s, l, p);
            if (up != s) l.setBlock(p, up, 3);
        }
        l.playSound(null, at(gate.get(0)), close ? SoundEvents.IRON_DOOR_CLOSE : SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.6f, 0.5f);
    }

    // ─── Gardien ───

    private static void rise(ServerLevel l, List<ServerPlayer> team) {
        HordeEntity best = null;
        for (HordeEntity t : ConquestRules.pool(ConquestRules.virtualWave(fort.n, fort.gen.floorsCount))) if (best == null || ConquestRules.cost(t) > ConquestRules.cost(best)) best = t;
        BlockPos h = at(crypt.heart());
        var c = ConquestRules.cfg();
        LivingEntity le = best == null ? null : ConquestRun.spawnUnit(l, best, h, c.huntHpMult * 2.2, c.huntDamageMult * 1.6, false);
        if (le == null) { reward(l); return; }   // aucun monstre possible : l'équipe n'y est pour rien
        le.setCustomName(WSLang.c("conquest.crypt.boss_name", le.getType().getDescription().getString()).copy().withStyle(ChatFormatting.DARK_AQUA));
        le.setCustomNameVisible(true);
        le.addEffect(new MobEffectInstance(MobEffects.GLOWING, Integer.MAX_VALUE, 0, false, false));
        le.getPersistentData().putBoolean("ws_elite", true);
        ConquestRun.giveSkills(le, c.eliteSkills, ConquestRun.eliteSkillCount() + 3);
        keeper = le.getUUID();
        st = St.FIGHT;
        away = waves = 0;
        bar = new ServerBossEvent(le.getDisplayName(), BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.NOTCHED_6);
        bars(l, crypt.hallGate(), true);
        l.sendParticles(ParticleTypes.SCULK_SOUL, h.getX() + 0.5, h.getY() + 0.6, h.getZ() + 0.5, 70, 1.6, 0.6, 1.6, 0.05);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, h.getX() + 0.5, h.getY() + 1, h.getZ() + 0.5, 50, 0.7, 1.2, 0.7, 0.05);
        l.playSound(null, h, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.4f, 0.8f);
        ScreenFxPacket.shakeNear(l, h, 40, 0.5f, 30);
        for (ServerPlayer p : team) if (inHall(p, 1)) title(p, "conquest.crypt.wake", "conquest.crypt.wake_sub");
            else p.displayClientMessage(WSLang.c("conquest.crypt.join"), false);
    }

    private static void fight(ServerLevel l, List<ServerPlayer> team) {
        Entity e = keeper != null ? l.getEntity(keeper) : null;
        BlockPos h = at(crypt.heart());
        if (e == null && !l.isPositionEntityTicking(h)) return;   // salle déchargée : le combat attend
        if (!(e instanceof LivingEntity le) || !le.isAlive()) { win(l); return; }
        if (!inHall(le, 1)) back(le, h);   // le gardien et ses gardes restent dans leur salle
        for (UUID id : GUARDS) if (l.getEntity(id) instanceof LivingEntity g && g.isAlive() && !inHall(g, 1)) back(g, h);
        float part = le.getHealth() / le.getMaxHealth();
        bar.setProgress(Math.max(0, Math.min(1, part)));
        if (waves == 0 && part < 0.66f || waves == 1 && part < 0.33f) guards(l);
        boolean any = false;
        for (ServerPlayer p : team) {
            boolean in = inHall(p, 1);
            any |= in;
            if (in) bar.addPlayer(p); else bar.removePlayer(p);
        }
        if (any) { away = 0; return; }
        if (++away < 60) return;   // 30 s sans personne dans la salle : il se rendort
        le.discard();
        calm(l);
        st = St.IDLE;
        for (ServerPlayer p : team) p.displayClientMessage(WSLang.c("conquest.crypt.reset"), true);
    }

    /** Deux gardes sortent de leurs sarcophages (un de plus à partir de trois joueurs). */
    private static void guards(ServerLevel l) {
        List<int[]> spots = new ArrayList<>(crypt.guards());
        if (waves++ > 0) Collections.reverse(spots);
        int n = Math.min(spots.size(), members(l).size() >= 3 ? 3 : 2);
        for (int i = 0; i < n; i++) {
            LivingEntity le = small(l, at(spots.get(i)));
            if (le != null) GUARDS.add(le.getUUID());
        }
        l.playSound(null, at(crypt.heart()), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 2f, 0.6f);
        for (ServerPlayer p : members(l)) if (inHall(p, 1)) p.displayClientMessage(WSLang.c("conquest.crypt.guards"), true);
    }

    /** Fin du combat : gardes retirés, barre éteinte, grille levée. */
    private static void calm(ServerLevel l) {
        for (UUID id : GUARDS) if (l.getEntity(id) instanceof LivingEntity g) {
            l.sendParticles(ParticleTypes.SOUL, g.getX(), g.getY() + 0.8, g.getZ(), 10, 0.3, 0.6, 0.3, 0.03);
            g.discard();
        }
        GUARDS.clear();
        keeper = null;
        away = waves = 0;
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        bars(l, crypt.hallGate(), false);
    }

    private static void win(ServerLevel l) {
        calm(l);
        reward(l);
    }

    private static void reward(ServerLevel l) {
        st = St.DONE;
        BlockPos h = at(crypt.heart());
        l.setBlock(h, Blocks.CHEST.defaultBlockState(), 3);
        fill(l, h, ConquestLoot.Chest.GUARDIAN);
        l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, h.getX() + 0.5, h.getY() + 1, h.getZ() + 0.5, 80, 0.8, 1.2, 0.8, 0.3);
        l.playSound(null, h, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 1f, 0.9f);
        l.playSound(null, at(crypt.circle()), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1.6f, 0.8f);
        int vw = ConquestRules.virtualWave(fort.n, fort.gen.floorsCount - 1) + 12;
        for (ServerPlayer p : members(l)) {
            p.sendSystemMessage(WSLang.c("conquest.crypt.won"));
            com.wavesurvivor.horde.benediction.RogueUpgradeManager.openMenu(p, vw, ConquestRules.blessInt("cryptRarity", 2));
        }
    }

    // ─── Cercle de retour ───

    /** Deux secondes sur le cercle : retour devant le mausolée. */
    private static void circle(ServerLevel l, List<ServerPlayer> team) {
        BlockPos c = at(crypt.circle());
        boolean seen = false;
        for (ServerPlayer p : team) {
            double d = p.distanceToSqr(c.getX() + 0.5, c.getY(), c.getZ() + 0.5);
            seen |= d < 40 * 40;
            if (d > 1.6 * 1.6) { RISING.remove(p.getUUID()); continue; }
            int n = RISING.merge(p.getUUID(), 1, Integer::sum);
            l.sendParticles(ParticleTypes.PORTAL, p.getX(), p.getY() + 1, p.getZ(), 20, 0.4, 0.8, 0.4, 0.3);
            if (n == 1) p.playNotifySound(SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1f, 1.4f);
            if (n < 4) continue;
            RISING.remove(p.getUUID());
            BlockPos to = at(crypt.door());
            p.fallDistance = 0;
            p.teleportTo(l, to.getX() + 0.5, to.getY() + 0.1, to.getZ() + 0.5, p.getYRot(), 0);
            l.playSound(null, to, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1.1f);
        }
        if (!seen) return;
        for (int k = 0; k < 8; k++) {
            double a = (k + ticks * 0.35) * Math.PI / 4;
            l.sendParticles(ParticleTypes.END_ROD, c.getX() + 0.5 + Math.cos(a) * 1.5, c.getY() + 0.1, c.getZ() + 0.5 + Math.sin(a) * 1.5, 0, 0, 0.08, 0, 1);
        }
    }
}
