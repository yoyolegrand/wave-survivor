package com.wavesurvivor.horde.conquest;

import com.wavesurvivor.i18n.WSLang;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 2.2 — Flèche explosive (savoir-faire de l'Archer) : à l'impact, une petite explosion de 2 blocs de rayon (6 dégâts aux monstres, aucun bloc
 * cassé, le tireur et ses alliés épargnés). Une flèche ordinaire marquée « ws_explosive ».
 */
public class ExplosiveArrowItem extends ArrowItem {

    public ExplosiveArrowItem() { super(new Item.Properties()); }

    @Override
    public AbstractArrow createArrow(Level level, ItemStack st, LivingEntity shooter) {
        Arrow a = new Arrow(level, shooter);
        a.getPersistentData().putBoolean("ws_explosive", true);
        return a;
    }

    @Override
    public void appendHoverText(ItemStack st, @Nullable Level level, List<Component> tip, TooltipFlag flag) {
        tip.add(WSLang.c("conquest.item.explosive_arrow.tip").copy().withStyle(ChatFormatting.GRAY));
    }

    /** Impact : explosion sans casse (appelé par ConquestStandards). */
    static void blast(AbstractArrow a, Vec3 at) {
        if (!(a.level() instanceof ServerLevel l)) return;
        LivingEntity owner = a.getOwner() instanceof LivingEntity le ? le : null;
        for (LivingEntity e : l.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(2), x -> x.isAlive() && !(x instanceof Player))) {
            if (e.distanceToSqr(at) > 4.5) continue;
            e.hurt(owner != null ? l.damageSources().explosion(a, owner) : l.damageSources().explosion(a, null), 6f);
            Vec3 d = e.position().subtract(at);
            if (d.lengthSqr() > 1e-4) { d = d.normalize().scale(0.5); e.push(d.x, 0.25, d.z); e.hurtMarked = true; }
        }
        l.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, 0.6, 0.4, 0.6, 0);
        l.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 16, 0.8, 0.4, 0.8, 0.03);
        l.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.4f);
        a.discard();
    }
}
