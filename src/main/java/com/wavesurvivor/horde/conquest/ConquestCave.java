package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.horde.model.HordeEntity;
import com.wavesurvivor.i18n.WSLang;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 2.4 — Règles des grottes secrètes (terrain : {@code gen/CavePass}). Un mur fissuré du rez-de-chaussée, à ouvrir avec une charge de
 * brèche. Mine : minerais à miner, en quantité limitée, partagés par l'équipe. Grotte forestière : aucun monstre, la source soigne et
 * purifie, le nid donne du miel. Forge oubliée : le foyer remet tout l'équipement à neuf et renforce l'objet tenu, une fois par joueur.
 * Lac : coffre au fond de l'eau. Dans chaque grotte, un coffre de salle secrète (butin par joueur) ; partout sauf dans la forêt, des
 * monstres attendent. Ils ne comptent pas dans l'objectif de l'étage.
 */
public final class ConquestCave {

    private ConquestCave() { }

    private static final Random RNG = new Random();
    private static ConquestFortress fort;
    private static boolean awake;
    private static int oresLeft;
    private static long ticks;
    private static final Set<BlockPos> ORES = new HashSet<>();
    private static final Set<UUID> SEEN = new HashSet<>(), HINTED = new HashSet<>(), HEALED = new HashSet<>(), FORGED = new HashSet<>(), HONEY = new HashSet<>(), MOBS = new HashSet<>();

    static void clear() {
        fort = null;
        awake = false;
        oresLeft = 0;
        for (Set<?> s : List.of(ORES, SEEN, HINTED, HEALED, FORGED, HONEY, MOBS)) s.clear();
    }

    /** Début d'une forteresse : coffre et tonneau garnis, minerais repérés. */
    static void begin(ServerLevel l, ConquestFortress f) {
        clear();
        if (f.gen.cave == null) return;
        fort = f;
        if (f.gen.caveChest != null) {
            BlockPos p = at(f.gen.caveChest);
            if (l.getBlockEntity(p) instanceof Container ct) {
                ConquestLoot.fill(ct, f.n, ConquestLoot.Chest.SECRET, RNG);
                ConquestChests.track(ct, p, ConquestLoot.Chest.SECRET, f.n, false);
            }
        }
        if (f.gen.caveBarrel != null) {
            BlockPos p = at(f.gen.caveBarrel);
            if (l.getBlockEntity(p) instanceof Container ct) {   // une pioche pour chacun
                ct.clearContent();
                ct.setItem(13, new ItemStack(Items.IRON_PICKAXE));
                ct.setItem(12, new ItemStack(Items.TORCH, 8));
                ct.setItem(14, new ItemStack(Items.BREAD, 3));
                ConquestChests.track(ct, p);
            }
        }
        for (int[] o : f.gen.caveOres) ORES.add(at(o));
        oresLeft = ORES.size();
    }

    private static BlockPos at(int[] c) { return fort.world(c[0], c[1], c[2]); }

    /** Bas du mur fissuré qui cache la grotte (null = pas de grotte dans cette forteresse). */
    public static BlockPos doorPos() { return fort == null ? null : at(fort.gen.caveDoor); }

    /** Entrée à trouver (Boussole des profondeurs) : null sans grotte ou une fois que quelqu'un y est entré. */
    static BlockPos toFind() { return awake ? null : doorPos(); }

    /** Au moins un minerai de la mine a été extrait. */
    static boolean minedSome() { return fort != null && oresLeft < fort.gen.caveOres.size(); }

    static boolean door(BlockPos p) { return p.equals(doorPos()); }

    private static boolean inside(Entity e) {
        BlockPos o = fort.origin, p = e.blockPosition();
        int x = p.getX() - o.getX(), y = p.getY() - o.getY(), z = p.getZ() - o.getZ();
        return fort.gen.caveCells.contains(BlockPos.asLong(x, y, z)) || fort.gen.caveCells.contains(BlockPos.asLong(x, y + 1, z));   // pieds dans la source : sous le sol
    }

    /** Appelé toutes les 10 ticks par ConquestRun. */
    static void tick(ServerLevel l, List<ServerPlayer> team) {
        if (fort == null) return;
        ticks++;
        BlockPos d = doorPos();
        if (l.getBlockState(d) == fort.gen.crack()) hint(l, team, d);
        for (ServerPlayer p : team) {
            if (!inside(p)) continue;
            if (SEEN.add(p.getUUID())) welcome(l, p);
            if (!awake) wake(l);
            if ("forest".equals(fort.gen.cave)) spring(l, p);
            if ("mine".equals(fort.gen.cave) && RNG.nextInt(6) == 0) {   // la mine travaille : poussière qui tombe de la voûte, bois qui grince
                l.sendParticles(ParticleTypes.WHITE_ASH, p.getX() + RNG.nextInt(9) - 4, p.getY() + 4, p.getZ() + RNG.nextInt(9) - 4, 24, 0.7, 0.4, 0.7, 0.01);
                if (RNG.nextInt(5) == 0) l.playSound(null, p.blockPosition().offset(RNG.nextInt(13) - 6, 4, RNG.nextInt(13) - 6), RNG.nextBoolean() ? SoundEvents.WOOD_STEP : SoundEvents.CHAIN_STEP, SoundSource.AMBIENT, 0.7f, 0.5f);
            }
        }
        if (ticks % 4 == 0) leash(l);
        if (awake && ticks % 2 == 0) mood(l);
        if ("forest".equals(fort.gen.cave) && ticks % 2 == 0) {
            BlockPos h = at(fort.gen.caveHeart);
            if (l.hasNearbyAlivePlayer(h.getX(), h.getY(), h.getZ(), 24)) l.sendParticles(ParticleTypes.HAPPY_VILLAGER, h.getX() + 0.5, h.getY() + 1.2, h.getZ() + 0.5, 3, 1.4, 0.3, 1.4, 0);
        }
    }

    /** Vie de la grotte autour du joueur : rayon de lumière sur la source, embruns des cascades, fumée et ronflement du foyer. */
    private static void mood(ServerLevel l) {
        String k = fort.gen.cave;
        if ("mine".equals(k)) return;
        BlockPos h = at("lake".equals(k) ? fort.gen.caveAt : fort.gen.caveHeart);
        if (!l.hasNearbyAlivePlayer(h.getX(), h.getY(), h.getZ(), 26)) return;
        if ("forest".equals(k)) l.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1f, 0.93f, 0.62f), 0.7f), h.getX() + 0.5, h.getY() + 6, h.getZ() + 0.5, 14, 0.8, 2.8, 0.8, 0);
        if ("forge".equals(k)) {
            l.sendParticles(ParticleTypes.LAVA, h.getX() + 0.5 + fort.gen.caveDoor[3] * 0.8, h.getY() + 1.6, h.getZ() + 0.5 + fort.gen.caveDoor[4] * 0.8, 2, 0.6, 0.4, 0.6, 0);
            l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, h.getX() + 0.5 + fort.gen.caveDoor[3] * 0.9, h.getY() + 6.5, h.getZ() + 0.5 + fort.gen.caveDoor[4] * 0.9, 1, 0.5, 0.2, 0.5, 0.005);
            if (ticks % 8 == 0) l.playSound(null, h, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, SoundSource.AMBIENT, 1.4f, 0.6f);
        }
        boolean lava = "forge".equals(k);
        int n = 0;
        for (int[] f : fort.gen.falls) {   // pied des chutes
            if (f[1] != com.wavesurvivor.horde.conquest.gen.FortressGen.G + 1 || !fort.gen.caveCells.contains(BlockPos.asLong(f[0], f[1], f[2]))) continue;
            BlockPos p = at(f);
            l.sendParticles(lava ? ParticleTypes.SMOKE : ParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.2, p.getZ() + 0.5, 2, 0.5, 0.1, 0.5, 0.01);
            if (n++ == 0 && !lava && ticks % 4 == 0) l.playSound(null, p, SoundEvents.WATER_AMBIENT, SoundSource.AMBIENT, 0.9f, 0.9f);
        }
    }

    /** Indices devant le mur : poussière poussée par un courant d'air, sons de grotte, un mot la première fois. */
    private static void hint(ServerLevel l, List<ServerPlayer> team, BlockPos d) {
        int vx = fort.gen.caveDoor[3], vz = fort.gen.caveDoor[4];
        double x = d.getX() + 0.5 + vx * 0.6, z = d.getZ() + 0.5 + vz * 0.6;
        boolean near = false;
        for (ServerPlayer p : team) {
            if (p.distanceToSqr(x, d.getY(), z) > 9 * 9 || Math.abs(p.getY() - d.getY()) > 4) continue;
            near = true;
            if (HINTED.add(p.getUUID())) p.displayClientMessage(WSLang.c("conquest.cave.draft"), true);
        }
        if (!near) return;
        l.sendParticles(ParticleTypes.CLOUD, x + vz * (RNG.nextDouble() - 0.5) * 2, d.getY() + 0.3 + RNG.nextDouble() * 2, z + vx * (RNG.nextDouble() - 0.5) * 2, 0, vx * 0.08, 0, vz * 0.08, 1);
        l.sendParticles(ParticleTypes.WHITE_ASH, x, d.getY() + 1.2, z, 5, 0.8, 0.8, 0.8, 0.02);
        if (ticks % 12 == 0) l.playSound(null, d, SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 0.5f, 0.8f);
    }

    private static void welcome(ServerLevel l, ServerPlayer p) {
        p.connection.send(new ClientboundSetTitleTextPacket(WSLang.c("conquest.cave." + fort.gen.cave + ".title")));
        p.connection.send(new ClientboundSetSubtitleTextPacket(WSLang.c("conquest.cave." + fort.gen.cave + ".sub")));
        l.playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_IN, SoundSource.PLAYERS, 1f, 0.7f);
    }

    /** Premier joueur dans la grotte : les monstres qui l'habitent apparaissent au fond (aucun dans la forêt). */
    private static void wake(ServerLevel l) {
        awake = true;
        if ("forest".equals(fort.gen.cave) || fort.gen.caveSpots.isEmpty()) return;
        List<HordeEntity> pool = ConquestRules.pool(ConquestRules.virtualWave(fort.n, 0));
        if (pool.isEmpty()) return;
        List<int[]> spots = new ArrayList<>(fort.gen.caveSpots);
        java.util.Collections.shuffle(spots, RNG);
        int count = Math.min(7, 3 + fort.n / 4 + Math.max(0, ConquestRun.team(l.getServer()).size() - 1));
        for (int i = 0; i < count; i++) {
            LivingEntity le = ConquestRun.spawnUnit(l, pool.get(RNG.nextInt(pool.size())), at(spots.get(i % spots.size())), 1, 1, i == 0 && fort.n >= 4);
            if (le == null) continue;
            MOBS.add(le.getUUID());
            l.sendParticles(ParticleTypes.POOF, le.getX(), le.getY() + 0.8, le.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        }
    }

    /** Un habitant de la grotte tombé hors du terrain ou parti trop loin y revient. */
    private static void leash(ServerLevel l) {
        BlockPos c = at(fort.gen.caveAt);
        for (UUID id : MOBS)
            if (l.getEntity(id) instanceof LivingEntity e && e.isAlive() && e.distanceToSqr(Vec3.atCenterOf(c)) > 40 * 40) {
                BlockPos to = at(fort.gen.caveSpots.get(RNG.nextInt(fort.gen.caveSpots.size())));
                e.fallDistance = 0;
                e.setDeltaMovement(Vec3.ZERO);
                e.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
            }
    }

    // ─── Grotte forestière ───

    /** Dans la source : régénération ; la première fois, vie rendue, effets néfastes retirés et cœurs d'absorption. */
    private static void spring(ServerLevel l, ServerPlayer p) {
        BlockPos h = at(fort.gen.caveHeart);
        if (!p.isInWater() || p.distanceToSqr(h.getX() + 0.5, h.getY() + 0.5, h.getZ() + 0.5) > 3.2 * 3.2) return;
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, true, false, true));
        if (!HEALED.add(p.getUUID())) return;
        List<MobEffectInstance> bad = new ArrayList<>(p.getActiveEffects());
        for (MobEffectInstance e : bad) if (e.getEffect().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(e.getEffect());
        p.setHealth(p.getMaxHealth());
        p.getFoodData().eat(20, 0.5f);
        p.clearFire();
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 20 * 180, 1));
        l.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.4, p.getZ(), 12, 0.6, 0.6, 0.6, 0);
        l.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.6f);
        p.sendSystemMessage(WSLang.c("conquest.cave.spring"));
    }

    // ─── Clics : foyer de la forge, nid d'abeilles ───

    /** @return vrai si le clic concerne la grotte (il est alors annulé). */
    static boolean click(ServerPlayer p, BlockPos pos, InteractionHand hand) {
        if (fort == null || !ConquestManager.member(p.getUUID())) return false;
        if ("forge".equals(fort.gen.cave) && pos.equals(at(fort.gen.caveHeart))) {
            if (hand == InteractionHand.MAIN_HAND) forge(p, pos);
            return true;
        }
        if (fort.gen.caveNest != null && pos.equals(at(fort.gen.caveNest))) {
            if (hand == InteractionHand.MAIN_HAND) honey(p, pos);
            return true;
        }
        return false;
    }

    private static void honey(ServerPlayer p, BlockPos pos) {
        ServerLevel l = p.serverLevel();
        if (!HONEY.add(p.getUUID())) { p.displayClientMessage(WSLang.c("conquest.cave.honey_used"), true); return; }
        give(p, new ItemStack(Items.HONEY_BOTTLE, 3));
        l.playSound(null, pos, SoundEvents.BEEHIVE_SHEAR, SoundSource.BLOCKS, 1f, 1f);
        l.sendParticles(ParticleTypes.FALLING_HONEY, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 15, 0.5, 0.3, 0.5, 0);
        BlockState s = l.getBlockState(pos);   // le nid se vide quand toute l'équipe s'est servie
        if (s.hasProperty(BeehiveBlock.HONEY_LEVEL) && ConquestRun.team(l.getServer()).stream().allMatch(m -> HONEY.contains(m.getUUID()))) l.setBlock(pos, s.setValue(BeehiveBlock.HONEY_LEVEL, 0), 3);
        p.displayClientMessage(WSLang.c("conquest.cave.honey"), true);
    }

    /** Une fois par joueur : tout l'équipement porté est réparé, l'arme ou l'armure tenue gagne un niveau d'enchantement (V au plus). */
    private static void forge(ServerPlayer p, BlockPos pos) {
        ServerLevel l = p.serverLevel();
        if (FORGED.contains(p.getUUID())) { p.displayClientMessage(WSLang.c("conquest.cave.forge_used"), true); return; }
        ItemStack held = p.getMainHandItem();
        Enchantment up = temper(held);
        if (up == null && !p.isShiftKeyDown()) { p.displayClientMessage(WSLang.c("conquest.cave.forge_hold"), true); return; }   // rien à renforcer : prévenu avant de dépenser sa fois
        FORGED.add(p.getUUID());
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.isDamageableItem() && st.isDamaged()) st.setDamageValue(0);
        }
        if (up != null) {
            Map<Enchantment, Integer> m = EnchantmentHelper.getEnchantments(held);
            m.put(up, m.getOrDefault(up, 0) + 1);
            EnchantmentHelper.setEnchantments(m, held);
            p.sendSystemMessage(WSLang.c("conquest.cave.forge_done", held.getHoverName(), up.getFullname(m.get(up))));
        } else p.sendSystemMessage(WSLang.c("conquest.cave.forge_repair"));
        l.sendParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 14, 0.4, 0.4, 0.4, 0);
        l.sendParticles(ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY() + 1, p.getZ(), 25, 0.5, 0.7, 0.5, 0.2);
        for (int k = 0; k < 3; k++) {
            float pitch = 0.8f + k * 0.15f;
            ConquestFx.later(k * 8, () -> l.playSound(null, pos, SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.7f, pitch));
        }
    }

    /** Enchantement que le foyer peut faire monter sur cet objet : Tranchant, Puissance ou Protection, sous le niveau V. */
    private static Enchantment temper(ItemStack st) {
        if (st.isEmpty() || !st.isDamageableItem()) return null;
        for (Enchantment e : new Enchantment[]{Enchantments.SHARPNESS, Enchantments.POWER_ARROWS, Enchantments.ALL_DAMAGE_PROTECTION})
            if (e.canEnchant(st)) return EnchantmentHelper.getItemEnchantmentLevel(e, st) < 5 ? e : null;
        return null;
    }

    private static void give(ServerPlayer p, ItemStack st) { if (!p.getInventory().add(st)) p.drop(st, false); }

    // ─── Mine abandonnée ───

    /** Minerai de la mine cassé : il donne son contenu, quel que soit l'outil (la pioche va seulement plus vite). */
    static boolean mine(ServerLevel l, BlockPos pos, ServerPlayer p) {
        if (fort == null || !ORES.remove(pos)) return false;
        BlockState s = l.getBlockState(pos);
        ItemStack out = s.is(Blocks.DIAMOND_ORE) || s.is(Blocks.DEEPSLATE_DIAMOND_ORE) ? new ItemStack(Items.DIAMOND)
                : s.is(Blocks.EMERALD_ORE) || s.is(Blocks.DEEPSLATE_EMERALD_ORE) ? new ItemStack(Items.EMERALD, 1 + RNG.nextInt(2))
                : s.is(Blocks.IRON_ORE) || s.is(Blocks.DEEPSLATE_IRON_ORE) ? new ItemStack(Items.IRON_INGOT, 2 + RNG.nextInt(2)) : new ItemStack(Items.GOLD_INGOT, 1 + RNG.nextInt(2));
        oresLeft--;
        ConquestHermit.mined(p);   // 2.4 : quête de l'ermite
        BlockState rest = fort.gen.theme.id.equals("nether") ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.COBBLED_DEEPSLATE.defaultBlockState();
        ItemStack tool = p.getMainHandItem();
        // Au tick suivant : l'annulation de la casse renvoie d'abord l'ancien bloc au client. La veine épuisée laisse de la roche (paroi étanche).
        ConquestFx.later(1, () -> l.setBlock(pos, rest, 3));
        if (tool.isDamageableItem()) tool.hurtAndBreak(1, p, x -> x.broadcastBreakEvent(InteractionHand.MAIN_HAND));
        l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, s), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 30, 0.4, 0.4, 0.4, 0.1);
        l.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 1f, 0.8f);
        give(p, out);
        p.displayClientMessage(oresLeft > 0 ? WSLang.c("conquest.cave.mined", oresLeft) : WSLang.c("conquest.cave.mined_out"), true);
        return true;
    }
}
