package com.wavesurvivor.client;

import com.wavesurvivor.altar.AltarBlock;
import com.wavesurvivor.altar.AltarBlockEntity;
import com.wavesurvivor.altar.AltarColors;
import com.wavesurvivor.altar.AltarParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.2 — Particules du Monolithe runique, générées côté client (tick du BlockEntity).
 *   Relié (préréglages Glyphes / Orbes / Éclats) : anneau incliné qui tourne lentement + spirale qui monte.
 *   Actif (quel que soit le préréglage, sauf Aucune) : éclats qui montent le long des fissures.
 *   Vierge : rien.
 */
@OnlyIn(Dist.CLIENT)
public final class MonolithFx {

    private MonolithFx() {}

    private static final RandomSource RNG = RandomSource.create();
    private static final double RANGE = 48;

    public static void tick(Level level, BlockPos pos, BlockState state, AltarBlockEntity be) {
        if (!(level instanceof ClientLevel cl) || !state.hasProperty(AltarBlock.LINK)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        double cx = pos.getX() + 0.5, cz = pos.getZ() + 0.5, by = pos.getY();
        if (mc.player.distanceToSqr(cx, by + 1.5, cz) > RANGE * RANGE) return;

        AltarBlock.Link link = state.getValue(AltarBlock.LINK);
        if (link == AltarBlock.Link.FREE || be.particle() == null) return;
        AltarParticles preset = AltarParticles.byId(be.particle());
        if (preset == AltarParticles.AUCUNE) return;
        DyeColor dye = state.hasProperty(AltarBlock.COLOR) ? state.getValue(AltarBlock.COLOR) : DyeColor.PURPLE;
        int rgb = AltarColors.rgb(dye);
        long t = level.getGameTime();

        int style = preset.moteStyle();
        if (style >= 0) {
            // Anneau : ~18 particules vivantes (une toutes les 2 ticks, 36 ticks de vie), 0,06 rad/tick
            if (t % 2 == 0) add(MonolithMoteParticle.orbit(cl, cx, cz, 0.95, 0.75, RNG.nextDouble() * Math.PI * 2, 0.06,
                    by + 1.35, 0.28, style, rgb, 0.075f, 36));
            // Spirale : ~10 particules plus petites, de 0,4 à 2,6
            if (t % 4 == 0) add(MonolithMoteParticle.spiral(cl, cx, cz, 0.6, 0.5, RNG.nextDouble() * Math.PI * 2, 0.12,
                    by + 0.4, by + 2.6, style, rgb, 0.05f, 40));
        }
        if (link == AltarBlock.Link.ACTIVE) {
            // Éclats qui montent le long des fissures (~1 par tick)
            double a = RNG.nextDouble() * Math.PI * 2, r = 0.25 + RNG.nextDouble() * 0.45;
            add(MonolithMoteParticle.linear(cl, cx + Math.cos(a) * r, by + 0.3 + RNG.nextDouble() * 2.7, cz + Math.sin(a) * r,
                    0, 0.03, 0, 2, rgb, 0.06f, 30));
        }
    }

    private static void add(Particle p) {
        if (p != null) Minecraft.getInstance().particleEngine.add(p);
    }
}
