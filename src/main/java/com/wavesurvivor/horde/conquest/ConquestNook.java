package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.WaveSurvivorMod;
import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.network.EventFeedPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 2.2 — Le Colporteur des ombres : un marchand ambulant caché dans un recoin de chaque forteresse (mur discret à ouvrir au clic droit).
 * On lui dépose n'importe quel butin (seule la quantité compte : 1 objet = 1 point) ; chaque jauge pleine donne un tirage
 * (surtout des sceaux, parfois une Plume du Phénix, une Fiole de vie ou une Relance de bénédiction, très rarement un Reliquaire scellé).
 * Progression personnelle, remise à zéro à chaque partie : jauge de 128 objets au niveau 1, 96 au niveau 2, 64 au niveau 3.
 * Refusés : objets du mod (reliques, sceaux, clés…) et objets du kit. Sans marchand (tirage de la forteresse), le recoin cache un tonneau.
 */
public final class ConquestNook {

    private ConquestNook() {}

    public static final String TAG = "ws_conquest_nook";
    private static final Random RNG = new Random();

    /** Par joueur : {total sacrifié dans la partie, jauge en cours}. */
    private static final Map<UUID, int[]> PROGRESS = new HashMap<>();
    /** Recoin de la forteresse en cours ouvert ? */
    private static boolean opened;

    // ─── Forteresse ───

    /** Début de forteresse : le recoin est fermé ; le Colporteur s'y installe (ou un tonneau garni). */
    static void onFortress(ServerLevel l, ConquestFortress f) {
        opened = false;
        int[] nk = f.gen.nook;
        if (nk == null) return;
        BlockPos at = f.world(nk[3], nk[4], nk[5]);
        if (RNG.nextInt(100) < Math.max(0, ConquestRules.cfg().nookMerchantChance)) spawnPeddler(l, f);
        else {
            l.setBlock(at, Blocks.BARREL.defaultBlockState(), 3);
            if (l.getBlockEntity(at) instanceof Container ct) ConquestLoot.fill(ct, f.n, ConquestLoot.Chest.SECRET, RNG);
        }
    }

    /** Le Colporteur à sa place dans le recoin. */
    private static boolean spawnPeddler(ServerLevel l, ConquestFortress f) {
        int[] nk = f.gen.nook;
        if (nk == null) return false;
        BlockPos at = f.world(nk[3], nk[4], nk[5]);
        {
            WanderingTrader v = EntityType.WANDERING_TRADER.create(l);
            if (v == null) return false;
            BlockPos out = f.world(nk[7], nk[4], nk[8]);
            float yaw = (float) Math.toDegrees(Math.atan2(-(out.getX() - at.getX()), out.getZ() - at.getZ()));
            v.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
            v.setYHeadRot(yaw);
            v.setNoAi(true);
            v.setInvulnerable(true);
            v.setPersistenceRequired();
            v.setDespawnDelay(0);
            v.setCustomName(WSLang.c("conquest.nook.name"));
            v.setCustomNameVisible(false);   // nom seulement en le visant : sinon il se voit à travers le mur et trahit le recoin
            v.getPersistentData().putBoolean(TAG, true);
            v.getPersistentData().putBoolean("ws_horde_unit", true);   // retiré avec les restes de partie
            com.wavesurvivor.horde.merchant.WsVillagers.summon(l, v);   // 2.2 : type « invoqué »
        }
        return true;
    }

    /**
     * /ws conquest nook (test) : le Colporteur dans le recoin de la forteresse en cours (le tonneau éventuel est retiré, un Colporteur
     * déjà là n'est pas doublé), mur discret ouvert. Rend {étage, x, y, z} du recoin, ou null.
     */
    public static int[] force(net.minecraft.server.MinecraftServer server) {
        ConquestFortress f = ConquestRun.fortress();
        ServerLevel l = server.getLevel(ConquestManager.DIM);
        if (f == null || l == null || f.gen.nook == null) return null;
        int[] nk = f.gen.nook;
        BlockPos at = f.world(nk[3], nk[4], nk[5]);
        if (l.getBlockState(at).is(Blocks.BARREL)) {
            if (l.getBlockEntity(at) instanceof Container ct) ct.clearContent();
            l.setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        }
        boolean here = !l.getEntitiesOfClass(WanderingTrader.class, new net.minecraft.world.phys.AABB(at).inflate(2), e -> e.getPersistentData().getBoolean(TAG)).isEmpty();
        if (!here) spawnPeddler(l, f);
        BlockPos d0 = f.world(nk[0], nk[1], nk[2]);
        l.setBlock(d0, Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(d0.above(), Blocks.AIR.defaultBlockState(), 3);
        opened = true;
        return new int[]{nk[6] + 1, d0.getX(), d0.getY(), d0.getZ()};
    }

    /** Clic droit sur un bloc : le mur discret du recoin s'ouvre (il pivote dans le massif). */
    static boolean click(ServerPlayer p, ConquestFortress f, BlockPos pos) {
        int[] nk = f == null ? null : f.gen.nook;
        if (nk == null || opened) return false;
        BlockPos d0 = f.world(nk[0], nk[1], nk[2]), d1 = d0.above();
        if (!pos.equals(d0) && !pos.equals(d1)) return false;
        ServerLevel l = p.serverLevel();
        opened = true;
        l.setBlock(d0, Blocks.AIR.defaultBlockState(), 3);
        l.setBlock(d1, Blocks.AIR.defaultBlockState(), 3);
        l.playSound(null, d0, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 1f, 0.6f);
        l.playSound(null, d0, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.8f, 0.5f);
        l.sendParticles(ParticleTypes.POOF, d0.getX() + 0.5, d0.getY() + 1, d0.getZ() + 0.5, 20, 0.3, 0.6, 0.3, 0.01);
        p.displayClientMessage(WSLang.c("conquest.nook.opened"), true);
        ConquestChronicle.event("merchant", "chronicle.ev.nook", p.getGameProfile().getName(), f.n);
        return true;
    }

    // ─── Offrandes ───

    private static int[] prog(UUID id) { return PROGRESS.computeIfAbsent(id, k -> new int[2]); }

    static int level(int total) {
        var c = ConquestRules.cfg();
        return total >= c.nookLevel3 ? 3 : total >= c.nookLevel2 ? 2 : 1;
    }

    static int gaugeSize(int level) { return 128 - 32 * (level - 1); }

    /** Clic droit sur le Colporteur : écran d'offrandes (jauge, niveau, aperçu) ; le dépôt est sacrifié à la fermeture. */
    static void open(ServerPlayer p) {
        int[] pr = prog(p.getUUID());
        int lv = level(pr[0]);
        var c = ConquestRules.cfg();
        net.minecraft.world.inventory.SimpleContainerData data = new net.minecraft.world.inventory.SimpleContainerData(5);
        data.set(ConquestNookMenu.D_GAUGE, pr[1]);
        data.set(ConquestNookMenu.D_SIZE, gaugeSize(lv));
        data.set(ConquestNookMenu.D_LEVEL, lv);
        data.set(ConquestNookMenu.D_TOTAL, pr[0]);
        data.set(ConquestNookMenu.D_NEXT, lv == 1 ? c.nookLevel2 : lv == 2 ? c.nookLevel3 : 0);
        net.minecraftforge.network.NetworkHooks.openScreen(p, new SimpleMenuProvider(
                (id, inv, pl) -> new ConquestNookMenu(id, inv, new SimpleContainer(ConquestNookMenu.SLOTS), data), WSLang.c("conquest.nook.name")));
        p.level().playSound(null, p.blockPosition(), SoundEvents.WANDERING_TRADER_TRADE, SoundSource.NEUTRAL, 1f, 1f);
    }

    /** Objets acceptés : tout sauf les objets du mod et ceux du kit. */
    private static boolean accepted(ItemStack st) {
        if (st.isEmpty()) return false;
        if (st.hasTag() && st.getTag().getBoolean(ConquestBanner.KIT_TAG)) return false;
        return !"wavesurvivor".equals(BuiltInRegistries.ITEM.getKey(st.getItem()).getNamespace());
    }

    static void sacrifice(ServerPlayer p, SimpleContainer box) {
        int count = 0;
        boolean refused = false;
        for (int i = 0; i < box.getContainerSize(); i++) {
            ItemStack st = box.removeItemNoUpdate(i);
            if (st.isEmpty()) continue;
            if (!accepted(st)) {
                refused = true;
                if (!p.getInventory().add(st)) p.drop(st, false);
                continue;
            }
            count += st.getCount();
        }
        if (refused) p.sendSystemMessage(WSLang.c("conquest.nook.refused"));
        if (count <= 0) return;
        int[] pr = prog(p.getUUID());
        int before = level(pr[0]);
        pr[0] += count;
        pr[1] += count;
        ServerLevel l = p.serverLevel();
        l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 12, 0.4, 0.5, 0.4, 0.02);
        l.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1f, 0.8f);
        int draws = 0, lv = before;
        while (pr[1] >= gaugeSize(lv) && draws < 40) {
            pr[1] -= gaugeSize(lv);
            draw(p, lv);
            draws++;
            lv = level(pr[0]);
        }
        int after = level(pr[0]);
        if (after > before) {
            p.sendSystemMessage(WSLang.c("conquest.nook.level_up", after, gaugeSize(after)).copy().withStyle(ChatFormatting.GOLD));
            l.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1f, 1.2f);
        }
        p.displayClientMessage(WSLang.c("conquest.nook.gauge", count, pr[1], gaugeSize(after), after), true);
    }

    /** Un tirage : sceaux le plus souvent, parfois un consommable précieux, très rarement un Reliquaire scellé. */
    private static void draw(ServerPlayer p, int lv) {
        double r = RNG.nextDouble();
        double rel = 0.03 + 0.015 * (lv - 1), mid = 0.15 + 0.05 * (lv - 1);
        ItemStack gift;
        boolean rare = false;
        if (r < rel) { gift = ConquestLoot.stack("wavesurvivor:reliquaire_scelle", 1); rare = true; }
        else if (r < rel + mid) {
            String[] ids = {"wavesurvivor:conquest_ankh", "wavesurvivor:conquest_vial", "wavesurvivor:relance_benediction"};
            gift = ConquestLoot.stack(ids[RNG.nextInt(ids.length)], 1);
        } else {
            ConquestFortress f = ConquestRun.fortress();
            gift = ConquestLoot.stack("wavesurvivor:conquest_seal", 3 + RNG.nextInt(4) + 2 * (lv - 1) + (f == null ? 0 : f.n / 4));
        }
        if (gift.isEmpty()) return;
        String name = gift.getHoverName().getString(), n = gift.getCount() > 1 ? gift.getCount() + "× " : "";
        if (!p.getInventory().add(gift)) p.drop(gift, false);
        p.sendSystemMessage(WSLang.c(rare ? "conquest.nook.draw_rare" : "conquest.nook.draw", n + name));
        if (rare) EventFeedPacket.toAll(p.server, WSLang.c("conquest.nook.feed_rare", p.getGameProfile().getName()), "wavesurvivor:reliquaire_scelle", EventFeedPacket.BLESSING, true);
        p.level().playSound(null, p.blockPosition(), rare ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.1f);
    }

    // ─── Partie ───

    static void reset() {
        PROGRESS.clear();
        opened = false;
    }

    static CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (var en : PROGRESS.entrySet()) t.putIntArray(en.getKey().toString(), en.getValue());
        return t;
    }

    static void load(CompoundTag t) {
        reset();
        if (t == null) return;
        for (String k : t.getAllKeys())
            try {
                int[] v = t.getIntArray(k);
                if (v.length >= 2) PROGRESS.put(UUID.fromString(k), new int[]{v[0], v[1]});
            } catch (IllegalArgumentException ignored) { }
        WaveSurvivorMod.LOGGER.debug("[Conquête] Colporteur : {} progression(s) rechargée(s).", PROGRESS.size());
    }
}
