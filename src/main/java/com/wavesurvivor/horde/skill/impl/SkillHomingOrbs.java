package com.wavesurvivor.horde.skill.impl;

import com.wavesurvivor.config.model.CustomSkillData;
import com.wavesurvivor.horde.skill.BossSkill;
import com.wavesurvivor.horde.skill.DelayedActionScheduler;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ShulkerBullet;

import java.util.List;
import java.util.Random;

/**
 * homing_orbs — ORBES TRAQUEURS (signature du Gardien Shulker / Golem de l'End).
 * Lance homingOrbsCount balles de shulker téléguidées vers les joueurs proches (lévitation au contact).
 * Les orbes peuvent être détruites d'un coup (épée ou flèche) : il faut les abattre ou les esquiver.
 */
public class SkillHomingOrbs extends BossSkill {

    private static final Random RNG = new Random();

    public SkillHomingOrbs(CustomSkillData config) {
        super(config);
    }

    @Override
    public long getCooldownTicks() {
        return Math.max(40, config.homingOrbsCooldown);
    }

    @Override
    public boolean requiresTarget() {
        return false;
    }

    @Override
    public void execute(LivingEntity boss, LivingEntity target, ServerLevel level) {
        double range = Math.max(6, config.homingOrbsRange);
        List<ServerPlayer> players = level.getEntitiesOfClass(ServerPlayer.class, boss.getBoundingBox().inflate(range),
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
        if (players.isEmpty()) return;
        int n = Math.max(1, Math.min(10, config.homingOrbsCount));
        for (int i = 0; i < n; i++) {
            ServerPlayer p = players.get(RNG.nextInt(players.size()));
            // Tirs légèrement échelonnés (rafale)
            DelayedActionScheduler.schedule(level.getServer(), i * 6, () -> {
                if (!boss.isAlive() || !p.isAlive()) return;
                Direction.Axis axis = Direction.Axis.values()[RNG.nextInt(3)];
                ShulkerBullet orb = new ShulkerBullet(level, boss, p, axis);
                orb.setPos(boss.getX(), boss.getY() + boss.getBbHeight() * 0.7, boss.getZ());
                orb.getPersistentData().putBoolean(NO_LEVITATION, true);   // 2.2 : dégâts + lenteur, jamais de lévitation
                level.addFreshEntity(orb);
                level.sendParticles(ParticleTypes.END_ROD, orb.getX(), orb.getY(), orb.getZ(), 6, 0.2, 0.2, 0.2, 0.02);
                level.playSound(null, boss.blockPosition(), SoundEvents.SHULKER_SHOOT, SoundSource.HOSTILE, 1.5f, 0.9f + RNG.nextFloat() * 0.2f);
            }, "homing orbs");
        }
        if (config.homingOrbsMessage != null && !config.homingOrbsMessage.isBlank()) {
            Component msg = Component.literal(config.homingOrbsMessage);
            for (ServerPlayer p : players) p.displayClientMessage(msg, true);
        }
    }

    /** Marque des orbes du mod : à l'impact, dégâts et lenteur à la place de la lévitation (qui sortait les boss de l'arène). */
    public static final String NO_LEVITATION = "ws_orb_no_levitation";

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.wavesurvivor.WaveSurvivorMod.MODID)
    public static final class Impact {
        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onImpact(net.minecraftforge.event.entity.ProjectileImpactEvent e) {
            if (!(e.getProjectile() instanceof ShulkerBullet orb) || !orb.getPersistentData().getBoolean(NO_LEVITATION) || orb.level().isClientSide) return;
            e.setCanceled(true);
            ServerLevel l = (ServerLevel) orb.level();
            if (e.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult eh && eh.getEntity() instanceof net.minecraft.world.entity.LivingEntity victim
                    && victim != orb.getOwner() && !(victim instanceof net.minecraft.world.entity.monster.Enemy)) {
                net.minecraft.world.entity.Entity owner = orb.getOwner();
                victim.hurt(l.damageSources().mobProjectile(orb, owner instanceof net.minecraft.world.entity.LivingEntity le ? le : null), 4f);
                victim.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
            }
            l.sendParticles(ParticleTypes.EXPLOSION, orb.getX(), orb.getY(), orb.getZ(), 1, 0, 0, 0, 0);
            l.playSound(null, orb.blockPosition(), SoundEvents.SHULKER_BULLET_HIT, SoundSource.HOSTILE, 1f, 1f);
            orb.discard();
        }
    }
}
