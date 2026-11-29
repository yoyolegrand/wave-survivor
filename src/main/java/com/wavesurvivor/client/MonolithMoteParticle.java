package com.wavesurvivor.client;

import com.wavesurvivor.altar.MonolithMoteOptions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/**
 * 2.2 — Particule du Monolithe runique : sprite gris (glyphe / orbe / éclat) teinté, pleine lumière, translucide.
 * Trois mouvements : droit (vitesse), orbite inclinée autour du monolithe, spirale montante.
 */
@OnlyIn(Dist.CLIENT)
public class MonolithMoteParticle extends TextureSheetParticle {

    /** Sprites (index 0 glyphe, 1 orbe, 2 éclat), retenus à l'enregistrement du fournisseur. */
    static SpriteSet SPRITES;

    private static final int LINEAR = 0, ORBIT = 1, SPIRAL = 2;
    private int mode = LINEAR;
    private double cx, cz, rx, rz, angle, omega, y0, y1;
    private final float maxAlpha;

    MonolithMoteParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                         int style, float r, float g, float b, float size, int life, SpriteSet sprites) {
        super(level, x, y, z);
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.rCol = r;
        this.gCol = g;
        this.bCol = b;
        this.quadSize = size;
        this.lifetime = life;
        this.gravity = 0;
        this.hasPhysics = false;
        this.friction = 1f;
        this.maxAlpha = 0.95f;
        this.alpha = 0;
        setSprite(sprites.get(Mth.clamp(style, 0, 2), 2));
    }

    /** Orbite inclinée : ellipse rx × rz, hauteur y0 + amp·sin(angle + 0.7). */
    static MonolithMoteParticle orbit(ClientLevel level, double cx, double cz, double rx, double rz, double angle, double omega,
                                      double yMid, double amp, int style, int rgb, float size, int life) {
        MonolithMoteParticle p = make(level, cx, yMid, cz, style, rgb, size, life);
        if (p == null) return null;
        p.mode = ORBIT;
        p.cx = cx; p.cz = cz; p.rx = rx; p.rz = rz; p.angle = angle; p.omega = omega; p.y0 = yMid; p.y1 = amp;
        p.place(true);
        return p;
    }

    /** Spirale montante de y0 à y1 pendant toute sa vie. */
    static MonolithMoteParticle spiral(ClientLevel level, double cx, double cz, double rx, double rz, double angle, double omega,
                                       double y0, double y1, int style, int rgb, float size, int life) {
        MonolithMoteParticle p = make(level, cx, y0, cz, style, rgb, size, life);
        if (p == null) return null;
        p.mode = SPIRAL;
        p.cx = cx; p.cz = cz; p.rx = rx; p.rz = rz; p.angle = angle; p.omega = omega; p.y0 = y0; p.y1 = y1;
        p.place(true);
        return p;
    }

    /** Mouvement droit (éclats qui montent). */
    static MonolithMoteParticle linear(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                                       int style, int rgb, float size, int life) {
        if (SPRITES == null) return null;
        return new MonolithMoteParticle(level, x, y, z, vx, vy, vz, style,
                ((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f, size, life, SPRITES);
    }

    private static MonolithMoteParticle make(ClientLevel level, double x, double y, double z, int style, int rgb, float size, int life) {
        return linear(level, x, y, z, 0, 0, 0, style, rgb, size, life);
    }

    private void place(boolean first) {
        double nx, ny, nz;
        if (mode == ORBIT) {
            nx = cx + Math.cos(angle) * rx;
            nz = cz + Math.sin(angle) * rz;
            ny = y0 + y1 * Math.sin(angle + 0.7);
        } else {
            double k = lifetime > 0 ? (double) age / lifetime : 0;
            nx = cx + Math.cos(angle) * rx;
            nz = cz + Math.sin(angle) * rz;
            ny = y0 + (y1 - y0) * k;
        }
        if (first) { xo = nx; yo = ny; zo = nz; }
        setPos(nx, ny, nz);
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ >= lifetime) {
            remove();
            return;
        }
        if (mode == LINEAR) {
            setPos(x + xd, y + yd, z + zd);
        } else {
            angle += omega;
            place(false);
        }
        // Apparition et disparition en fondu
        float k = (float) age / lifetime;
        alpha = maxAlpha * Math.min(1f, Math.min(k * 5f, (1f - k) * 4f));
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    /** Fournisseur (commande /particle, paquets serveur) : particule droite. */
    @OnlyIn(Dist.CLIENT)
    public static class Provider implements ParticleProvider<MonolithMoteOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
            SPRITES = sprites;
        }

        @Override
        public Particle createParticle(MonolithMoteOptions o, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new MonolithMoteParticle(level, x, y, z, vx, vy, vz, o.style(), o.r(), o.g(), o.b(), 0.07f, 40, sprites);
        }
    }
}
