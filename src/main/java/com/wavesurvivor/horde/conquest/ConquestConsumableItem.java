package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import com.wavesurvivor.registry.ModEffects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 2.2 — Consommables de la Conquête (savoir-faire des étendards) : Pierre à aiguiser, Cristal de mana, Encre runique, Bombe fumigène,
 * Fiole de transfusion, Kit de réparation, Huile bénite, Partition de guerre, Boussole de butin. Un seul objet par sorte (enum {@link Kind}).
 */
public class ConquestConsumableItem extends Item {

    public enum Kind { WHETSTONE, MANA_CRYSTAL, RUNIC_INK, SMOKE_BOMB, TRANSFUSION, REPAIR_KIT, HOLY_OIL, WAR_SCORE, LOOT_COMPASS, LOCKPICK }

    public final Kind kind;

    public ConquestConsumableItem(Kind kind) {
        super(new Item.Properties().stacksTo(kind == Kind.LOOT_COMPASS ? 4 : 16).rarity(kind == Kind.RUNIC_INK || kind == Kind.WAR_SCORE ? Rarity.RARE : Rarity.UNCOMMON));
        this.kind = kind;
    }

    private String key() { return "conquest.item." + kind.name().toLowerCase(java.util.Locale.ROOT); }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        for (String line : WSLang.t(key() + ".tip").split("\n")) tip.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
    }

    /** Fiole de transfusion : clic droit sur un allié. */
    @Override
    public InteractionResult interactLivingEntity(ItemStack st, Player player, LivingEntity target, InteractionHand hand) {
        if (kind != Kind.TRANSFUSION || !(target instanceof Player mate) || mate == player) return InteractionResult.PASS;
        if (player.level().isClientSide) return InteractionResult.SUCCESS;
        float give = Math.min(8f, player.getHealth() - 2f);
        if (give <= 0) {
            player.displayClientMessage(WSLang.c("conquest.item.transfusion.weak"), true);
            return InteractionResult.FAIL;
        }
        player.hurt(player.damageSources().magic(), give);
        mate.heal(give);
        ((ServerLevel) player.level()).sendParticles(ParticleTypes.HEART, mate.getX(), mate.getY() + 2, mate.getZ(), 6, 0.4, 0.3, 0.4, 0);
        player.level().playSound(null, mate.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1f, 1.4f);
        mate.sendSystemMessage(WSLang.c("conquest.item.transfusion.got", player.getName().getString(), (int) (give / 2)));
        if (!player.getAbilities().instabuild) st.shrink(1);
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (kind == Kind.TRANSFUSION || kind == Kind.LOCKPICK) {
            player.displayClientMessage(WSLang.c(kind == Kind.LOCKPICK ? "conquest.item.lockpick.how" : "conquest.item.transfusion.how"), true);
            return InteractionResultHolder.pass(st);
        }
        if (level.isClientSide || !(player instanceof ServerPlayer p)) return InteractionResultHolder.sidedSuccess(st, level.isClientSide);
        if (kind == Kind.LOOT_COMPASS) return useCompass(p, hand, st);
        if (!apply(p)) return InteractionResultHolder.fail(st);
        if (!p.getAbilities().instabuild) st.shrink(1);
        p.getCooldowns().addCooldown(this, 20);
        return InteractionResultHolder.consume(st);
    }

    private boolean apply(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        switch (kind) {
            case WHETSTONE -> {   // +20 % de dégâts de mêlée pendant 90 s
                p.addEffect(new MobEffectInstance(ModEffects.WHETTED.get(), 1800, 0, false, true, true));
                l.playSound(null, p.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1f, 1.2f);
            }
            case MANA_CRYSTAL -> {
                if (!ConquestIrons.available()) { p.displayClientMessage(WSLang.c("conquest.item.need_irons"), true); return false; }
                ConquestIrons.addMana(p, 150);
                // 2.2 : cristal qui se brise, onde d'énergie
                l.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.2f, 0.8f);
                l.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.5f, 1.2f);
                l.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.9f, 1.6f);
                l.sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.2, p.getZ(), 60, 0.5, 0.8, 0.5, 0.8);
                l.sendParticles(ParticleTypes.GLOW, p.getX(), p.getY() + 1, p.getZ(), 20, 0.6, 0.6, 0.6, 0.05);
            }
            case RUNIC_INK -> {
                if (!ConquestIrons.available()) { p.displayClientMessage(WSLang.c("conquest.item.need_irons"), true); return false; }
                ConquestIrons.clearCooldowns(p);
                // 2.2 : runes qui s'embrasent, sort relancé
                l.playSound(null, p.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.5f, 0.7f);
                l.playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.2f, 1.1f);
                l.playSound(null, p.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE, SoundSource.PLAYERS, 0.5f, 1.8f);
                l.sendParticles(ParticleTypes.ENCHANT, p.getX(), p.getY() + 1.2, p.getZ(), 80, 0.5, 0.8, 0.5, 1.2);
                l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1, p.getZ(), 16, 0.4, 0.5, 0.4, 0.03);
            }
            case SMOKE_BOMB -> {   // les monstres à 6 blocs perdent leur cible et sont aveuglés 4 s ; le joueur devient invisible 4 s
                for (Mob m : l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(6), x -> x instanceof Enemy && x.isAlive())) {
                    if (m.getTarget() != null) m.setTarget(null);
                    m.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                    m.getPersistentData().putLong("ws_smoked", l.getGameTime() + 80);
                }
                p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false, true));
                l.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX(), p.getY() + 0.5, p.getZ(), 60, 2.5, 0.8, 2.5, 0.02);
                l.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 80, 3, 1, 3, 0.05);
                l.playSound(null, p.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.2f, 0.7f);
            }
            case REPAIR_KIT -> {   // répare 25 % de chaque pièce d'armure portée
                boolean any = false;
                for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    ItemStack a = p.getItemBySlot(s);
                    if (!a.isDamageableItem() || !a.isDamaged()) continue;
                    a.setDamageValue(Math.max(0, a.getDamageValue() - a.getMaxDamage() / 4));
                    any = true;
                }
                if (!any) { p.displayClientMessage(WSLang.c("conquest.item.repair_kit.none"), true); return false; }
                l.playSound(null, p.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.7f, 1.3f);
            }
            case HOLY_OIL -> {   // +30 % contre les morts-vivants pendant 2 min
                p.addEffect(new MobEffectInstance(ModEffects.HOLY_OIL.get(), 2400, 0, false, true, true));
                l.playSound(null, p.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1f, 1f);
                l.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 20, 0.3, 0.5, 0.3, 0.02);
            }
            case WAR_SCORE -> {
                if (!ConquestStandards.warScore(p)) { p.displayClientMessage(WSLang.c("conquest.item.war_score.only"), true); return false; }
                l.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1f, 1.2f);
                p.displayClientMessage(WSLang.c("conquest.item.war_score.ready"), true);
            }
            default -> { return false; }
        }
        return true;
    }

    // ─── Boussole de butin : aiguille vers le coffre non ouvert le plus proche (et traînée de lumière), pendant 60 s ───

    private static final String T_X = "ws_loot_x", T_Y = "ws_loot_y", T_Z = "ws_loot_z", T_DIM = "ws_loot_dim", T_UNTIL = "ws_loot_until";

    /** Clic droit : une boussole se sépare de la pile et s'active (aiguille vers le coffre, 60 s) ; une boussole active redonne la distance. */
    private InteractionResultHolder<ItemStack> useCompass(ServerPlayer p, InteractionHand hand, ItemStack st) {
        ServerLevel l = p.serverLevel();
        if (st.hasTag() && st.getTag().contains(T_UNTIL)) {
            BlockPos t = new BlockPos(st.getTag().getInt(T_X), st.getTag().getInt(T_Y), st.getTag().getInt(T_Z));
            p.displayClientMessage(WSLang.c("conquest.item.loot_compass.on", (int) Math.sqrt(t.distSqr(p.blockPosition()))), true);
            return InteractionResultHolder.success(st);
        }
        BlockPos t = nearestChest(p);
        if (t == null) { p.displayClientMessage(WSLang.c("conquest.item.loot_compass.none"), true); return InteractionResultHolder.fail(st); }
        ItemStack active = new ItemStack(this);
        var tag = active.getOrCreateTag();
        tag.putInt(T_X, t.getX());
        tag.putInt(T_Y, t.getY());
        tag.putInt(T_Z, t.getZ());
        tag.putString(T_DIM, l.dimension().location().toString());
        tag.putLong(T_UNTIL, l.getGameTime() + 1200);
        if (!p.getAbilities().instabuild) st.shrink(1);
        if (st.isEmpty()) p.setItemInHand(hand, active);
        else if (!p.getInventory().add(active)) p.drop(active, false);
        COMPASS.put(p.getUUID(), new Track(t, l.getGameTime() + 1200));
        l.playSound(null, p.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1f, 1f);
        p.displayClientMessage(WSLang.c("conquest.item.loot_compass.on", (int) Math.sqrt(t.distSqr(p.blockPosition()))), true);
        return InteractionResultHolder.consume(p.getItemInHand(hand));
    }

    /** Cible de l'aiguille (client) : la position gardée dans une boussole active, sinon null (l'aiguille tourne). */
    public static net.minecraft.core.GlobalPos lootTarget(ItemStack st) {
        if (!st.hasTag() || !st.getTag().contains(T_UNTIL)) return null;
        net.minecraft.resources.ResourceLocation dim = net.minecraft.resources.ResourceLocation.tryParse(st.getTag().getString(T_DIM));
        if (dim == null) return null;
        return net.minecraft.core.GlobalPos.of(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dim),
                new BlockPos(st.getTag().getInt(T_X), st.getTag().getInt(T_Y), st.getTag().getInt(T_Z)));
    }

    /** Une boussole active disparaît au bout de 60 s ou quand son coffre est ouvert. */
    @Override
    public void inventoryTick(ItemStack st, Level level, net.minecraft.world.entity.Entity e, int slot, boolean selected) {
        if (kind != Kind.LOOT_COMPASS || level.isClientSide || !st.hasTag() || !st.getTag().contains(T_UNTIL) || level.getGameTime() % 10 != 0) return;
        BlockPos t = new BlockPos(st.getTag().getInt(T_X), st.getTag().getInt(T_Y), st.getTag().getInt(T_Z));
        ConquestStandards.Run r = e instanceof ServerPlayer sp ? ConquestStandards.run(sp) : null;
        if (level.getGameTime() > st.getTag().getLong(T_UNTIL) || (r != null && r.chests.contains(t))) {
            st.setCount(0);
            if (e instanceof ServerPlayer sp) sp.displayClientMessage(WSLang.c("conquest.item.loot_compass.done"), true);
        }
    }

    @Override
    public boolean isFoil(ItemStack st) { return kind == Kind.LOOT_COMPASS && st.hasTag() && st.getTag().contains(T_UNTIL); }


    private record Track(BlockPos target, long until) {}

    private static final java.util.Map<java.util.UUID, Track> COMPASS = new java.util.HashMap<>();

    private static BlockPos nearestChest(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        ConquestStandards.Run r = ConquestStandards.run(p);
        BlockPos best = null;
        double bd = 48 * 48;
        int cx = p.blockPosition().getX() >> 4, cz = p.blockPosition().getZ() >> 4;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                if (!l.hasChunk(cx + dx, cz + dz)) continue;
                for (var be : l.getChunk(cx + dx, cz + dz).getBlockEntities().values()) {
                    if (!(be instanceof RandomizableContainerBlockEntity)) continue;
                    BlockPos q = be.getBlockPos();
                    if (r != null && r.chests.contains(q)) continue;   // déjà ouvert par ce joueur
                    if (be instanceof net.minecraft.world.Container c && c.isEmpty() && !ConquestChests.tracked(q)) continue;
                    double d = q.distSqr(p.blockPosition());
                    if (d < bd) { bd = d; best = q.immutable(); }
                }
            }
        return best;
    }

    /** Chaque seconde : la traînée de la boussole (vue par son porteur seul). */
    static void tick(net.minecraft.server.MinecraftServer server) {
        if (COMPASS.isEmpty()) return;
        var it = COMPASS.entrySet().iterator();
        while (it.hasNext()) {
            var en = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            Track t = en.getValue();
            ConquestStandards.Run r = p == null ? null : ConquestStandards.run(p);
            if (p == null || p.serverLevel().getGameTime() > t.until || (r != null && r.chests.contains(t.target))) { it.remove(); continue; }
            Vec3 from = p.position().add(0, 1.2, 0), to = Vec3.atCenterOf(t.target);
            Vec3 d = to.subtract(from);
            double len = d.length();
            if (len < 1.5) continue;
            Vec3 u = d.normalize();
            for (double s = 1; s < Math.min(len, 8); s += 0.5) {
                Vec3 q = from.add(u.scale(s));
                p.serverLevel().sendParticles(p, ParticleTypes.WAX_ON, true, q.x, q.y, q.z, 1, 0, 0, 0, 0);
            }
        }
    }

    public static void reset() { COMPASS.clear(); }

    /** Monstre enfumé : il ne reprend pas de cible tant que la fumée dure. */
    static boolean smoked(Mob m) { return m.getPersistentData().getLong("ws_smoked") > m.level().getGameTime(); }

    /** Le monstre {@code m} est-il touché par l'Huile bénite ? (morts-vivants) */
    static boolean holyTarget(LivingEntity m) { return m.getMobType() == net.minecraft.world.entity.MobType.UNDEAD; }

    static AABB around(Player p, double r) { return p.getBoundingBox().inflate(r); }
}
