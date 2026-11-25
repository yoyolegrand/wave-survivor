package com.wavesurvivor.item;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * RELIQUAIRE SCELLÉ (boutique de Renaissance) : clic droit → il se brise et donne une relique de BASE au hasard
 * (jamais une légendaire, qui ne s'obtient que par fusion). Sert surtout à trouver des doublons pour la Forge.
 */
public class RelicCacheItem extends Item {

    public RelicCacheItem(Properties props) {
        super(props.stacksTo(16).rarity(Rarity.EPIC));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack st = player.getItemInHand(hand);
        if (level.isClientSide) return InteractionResultHolder.success(st);
        List<Item> pool = new ArrayList<>();
        for (RelicSets.Family f : RelicSets.Family.values()) if (f != RelicSets.Family.RIFT) pool.addAll(f.items()); // Faille : Coffre du Titan seulement
        if (pool.isEmpty()) return InteractionResultHolder.fail(st);
        ItemStack relic = new ItemStack(pool.get(level.random.nextInt(pool.size())));
        String name = relic.getHoverName().getString(); // avant l'ajout : l'inventaire vide la pile d'origine
        if (!player.getAbilities().instabuild) st.shrink(1);
        // Dernier reliquaire de la pile : la relique prend sa place dans la main (sinon le jeu remettait en main la pile vide
        // renvoyée par use(), par-dessus la relique rangée dans cette même case : elle disparaissait)
        boolean last = st.isEmpty();
        if (!last && !player.getInventory().add(relic)) player.drop(relic, false);
        if (level instanceof ServerLevel sl) openFx(sl, player, relic.copy(), name);   // la relique est déjà rangée : l'animation n'est que visuelle
        else player.sendSystemMessage(Component.literal(WSLang.t("relic_cache.opened", name)));
        return InteractionResultHolder.consume(last ? relic : st);
    }

    /**
     * 2.2 — Ouverture mise en scène devant le joueur : le reliquaire tremble de plus en plus, son couvercle saute, la relique
     * apparaît et tourne sur elle-même (étincelles de sa rareté), puis file vers le joueur. Le message vient à la révélation.
     */
    private static void openFx(ServerLevel sl, Player player, ItemStack relic, String name) {
        net.minecraft.world.phys.Vec3 look = player.getLookAngle();
        net.minecraft.world.phys.Vec3 flat = new net.minecraft.world.phys.Vec3(look.x, 0, look.z);
        flat = flat.lengthSqr() < 1e-4 ? new net.minecraft.world.phys.Vec3(0, 0, 1) : flat.normalize();
        net.minecraft.world.phys.Vec3 at = player.getEyePosition().add(flat.scale(1.4)).add(0, -0.35, 0);
        ItemStack cache = new ItemStack(com.wavesurvivor.registry.ModItems.RELIQUAIRE_SCELLE.get());
        float yaw = (float) Math.toRadians(180 - player.getYRot());
        org.joml.Quaternionf base = new org.joml.Quaternionf().rotateY(yaw);
        var box = com.wavesurvivor.fx.ShowFx.item(sl, at.x, at.y, at.z, cache, 0.7f, 24);
        com.wavesurvivor.fx.ShowFx.animate(box, com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(), base, 0.7f), 0);
        net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(at);
        // 1. il tremble, de plus en plus fort
        float[] shake = {0.22f, -0.22f, 0.3f, -0.3f, 0.4f, -0.4f};
        for (int i = 0; i < shake.length; i++) {
            final int fi = i;
            com.wavesurvivor.fx.ShowFx.later(1 + i * 2, () -> {
                com.wavesurvivor.fx.ShowFx.animate(box, com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(0, 0.02f * fi, 0), new org.joml.Quaternionf(base).rotateZ(shake[fi]), 0.7f), 2);
                sl.playSound(null, bp, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.8f, 0.8f + fi * 0.12f);
            });
        }
        // 2. le couvercle saute : le reliquaire s'envole en tournoyant et se brise ; la relique apparaît
        Integer rc = relic.getRarity().color.getColor();
        int rgb = rc != null ? rc : 0xC86BFF;
        net.minecraft.core.particles.DustParticleOptions dust = new net.minecraft.core.particles.DustParticleOptions(
                new org.joml.Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), 1.1f);
        com.wavesurvivor.fx.ShowFx.later(13, () -> {
            com.wavesurvivor.fx.ShowFx.animate(box, com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(0, 1.3f, 0), new org.joml.Quaternionf(base).rotateX(2.6f), 0.15f), 8);
            sl.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, cache), at.x, at.y, at.z, 24, 0.15, 0.15, 0.15, 0.12);
            sl.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 14, 0.1, 0.1, 0.1, 0.08);
            sl.playSound(null, bp, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 1.1f);
            sl.playSound(null, bp, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1f, 0.8f);
            sl.playSound(null, bp, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.4f);
            player.sendSystemMessage(Component.literal(WSLang.t("relic_cache.opened", name)));
            var gem = com.wavesurvivor.fx.ShowFx.item(sl, at.x, at.y, at.z, relic, 0.01f, 48);
            com.wavesurvivor.fx.ShowFx.animate(gem, com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(), base, 0.01f), 0);
            com.wavesurvivor.fx.ShowFx.later(1, () -> com.wavesurvivor.fx.ShowFx.animate(gem,
                    com.wavesurvivor.fx.ShowFx.itemPose(new org.joml.Vector3f(0, 0.25f, 0), base, 0.8f), 6));
            // 3. elle tourne sur elle-même, avec des étincelles de sa rareté
            for (int k = 0; k < 8; k++) {
                final int fk = k;
                com.wavesurvivor.fx.ShowFx.later(8 + k * 4, () -> {
                    float a = yaw + (float) (Math.PI * 2 / 3) * (fk + 1);
                    com.wavesurvivor.fx.ShowFx.animate(gem, com.wavesurvivor.fx.ShowFx.itemPose(
                            new org.joml.Vector3f(0, 0.25f + 0.06f * (float) Math.sin(fk * 0.9), 0), new org.joml.Quaternionf().rotateY(a), 0.8f), 4);
                    for (int i = 0; i < 6; i++) {
                        double an = Math.PI * 2 * i / 6 + fk;
                        sl.sendParticles(dust, at.x + Math.cos(an) * 0.45, at.y + 0.25, at.z + Math.sin(an) * 0.45, 1, 0, 0.05, 0, 0);
                    }
                });
            }
            // 4. elle file vers le joueur
            com.wavesurvivor.fx.ShowFx.later(41, () -> {
                if (player.isRemoved()) return;
                org.joml.Vector3f to = new org.joml.Vector3f((float) (player.getX() - at.x), (float) (player.getY() + 1.0 - at.y), (float) (player.getZ() - at.z));
                com.wavesurvivor.fx.ShowFx.animate(gem, com.wavesurvivor.fx.ShowFx.itemPose(to, new org.joml.Quaternionf().rotateY(yaw), 0.1f), 6);
                sl.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.6f, 1.2f);
            });
        });
    }

    @Override
    public void appendHoverText(ItemStack st, Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(Component.literal(WSLang.t("relic_cache.tip")).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack st) {
        return true;
    }
}
