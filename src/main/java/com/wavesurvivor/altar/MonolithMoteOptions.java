package com.wavesurvivor.altar;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.wavesurvivor.registry.ModParticles;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;

import java.util.Locale;

/**
 * 2.2 — Options de la particule du Monolithe runique : style du sprite (0 glyphe, 1 orbe, 2 éclat) + couleur RGB.
 * Codec + réseau comme DustParticleOptions (utilisable aussi avec /particle wavesurvivor:monolith_mote 0 0.6 0.3 1).
 */
public record MonolithMoteOptions(int style, float r, float g, float b) implements ParticleOptions {

    public static final Codec<MonolithMoteOptions> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("style").forGetter(MonolithMoteOptions::style),
            Codec.FLOAT.fieldOf("r").forGetter(MonolithMoteOptions::r),
            Codec.FLOAT.fieldOf("g").forGetter(MonolithMoteOptions::g),
            Codec.FLOAT.fieldOf("b").forGetter(MonolithMoteOptions::b)
    ).apply(i, MonolithMoteOptions::new));

    @SuppressWarnings("deprecation")
    public static final ParticleOptions.Deserializer<MonolithMoteOptions> DESERIALIZER = new ParticleOptions.Deserializer<>() {
        @Override
        public MonolithMoteOptions fromCommand(ParticleType<MonolithMoteOptions> type, StringReader reader) throws CommandSyntaxException {
            reader.expect(' ');
            int style = reader.readInt();
            reader.expect(' ');
            float r = reader.readFloat();
            reader.expect(' ');
            float g = reader.readFloat();
            reader.expect(' ');
            float b = reader.readFloat();
            return new MonolithMoteOptions(style, r, g, b);
        }

        @Override
        public MonolithMoteOptions fromNetwork(ParticleType<MonolithMoteOptions> type, FriendlyByteBuf buf) {
            return new MonolithMoteOptions(buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat());
        }
    };

    public MonolithMoteOptions {
        style = Mth.clamp(style, 0, 2);
    }

    /** Depuis une couleur 0xRRGGBB. */
    public static MonolithMoteOptions of(int style, int rgb) {
        return new MonolithMoteOptions(style, ((rgb >> 16) & 0xFF) / 255f, ((rgb >> 8) & 0xFF) / 255f, (rgb & 0xFF) / 255f);
    }

    @Override
    public ParticleType<?> getType() {
        return ModParticles.MONOLITH_MOTE.get();
    }

    @Override
    public void writeToNetwork(FriendlyByteBuf buf) {
        buf.writeByte(style);
        buf.writeFloat(r);
        buf.writeFloat(g);
        buf.writeFloat(b);
    }

    @Override
    public String writeToString() {
        return String.format(Locale.ROOT, "wavesurvivor:monolith_mote %d %.2f %.2f %.2f", style, r, g, b);
    }
}
