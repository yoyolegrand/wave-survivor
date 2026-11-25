package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 2.2 — Conquête, étape 4 : écran de carte en 3D et écran d'événement (serveur → client), vote (client → serveur), fermeture.
 */
public final class ConquestPackets {

    private ConquestPackets() {}

    /**
     * Une île de la carte. type = ordinal de ConquestMap.Type (−1 = inconnue), state : 0 à venir, 1 passée, 2 actuelle, 3 au choix.
     * n = numéro de forteresse (0 pour une étape sans combat), threat = menace relative, tier = palier de butin, floors = étages.
     */
    /** @param flags bit 0 : le Némésis rôde sur cette île, bit 1 : combat final (2.2). */
    public record NodeView(int id, int row, float lane, int type, int n, String theme, int state, int[] next, float threat, int tier, int floors, int flags) {}

    /**
     * Un vote : nom du joueur, sa couleur, l'option choisie (id d'île, −2 = encaisser, index d'option d'événement, −9 = pas encore voté) ;
     * 2.2 : son UUID (tête), son étendard de la partie (ordinal), son niveau et son design (mini-étendard).
     */
    public record VoteView(String name, int color, int option, java.util.UUID uuid, int banner, int level, com.wavesurvivor.horde.conquest.BannerDesign design) {}

    /** Une option d'événement : clé de texte, possible ou non (coût non payable…). */
    public record OptView(String key, boolean enabled) {}

    private static void writeVotes(FriendlyByteBuf b, List<VoteView> votes) {
        b.writeVarInt(votes.size());
        for (VoteView v : votes) {
            b.writeUtf(v.name(), 64);
            b.writeVarInt(v.color());
            b.writeVarInt(v.option() + 10);
            b.writeUUID(v.uuid());
            b.writeVarInt(v.banner());
            b.writeVarInt(v.level());
            v.design().write(b);
        }
    }

    private static List<VoteView> readVotes(FriendlyByteBuf b) {
        int n = Math.min(32, b.readVarInt());
        List<VoteView> l = new ArrayList<>();
        for (int i = 0; i < n; i++)
            l.add(new VoteView(b.readUtf(64), b.readVarInt(), b.readVarInt() - 10, b.readUUID(), b.readVarInt(), b.readVarInt(),
                    com.wavesurvivor.horde.conquest.BannerDesign.read(b)));
        return l;
    }

    // ─── Carte ───

    public static class MapOpen {
        public final List<NodeView> nodes;
        public final int curRow, fortressN, conquered, discount, lives, loot, seconds, teamSize, myVote;
        public final int[] trophies;
        /** Vies maximum du joueur (affichées « vies / max »). */
        public final int maxLives;
        /** Par type (ordre de ConquestMap.Type) : bonus de conquête (PR de fin en %, relances, remise en %, vies ; 0 = aucun). */
        public final float[] typeBonus;
        /** Par type : vagues ajoutées au niveau des bénédictions (0 = normales, > 0 = meilleure rareté). */
        public final int[] typeBless;
        /** 2.2 — Bénédictions du joueur (id → niveau) : onglet « Bénédictions » de la carte. */
        public final java.util.Map<String, Integer> owned;
        public final float prMult;
        public final List<VoteView> votes;
        public final boolean canVote;
        /** 2.2 — Clé de texte du rôle du prisonnier en attente (vide = aucun). */
        public final String prisoner;
        /** 2.2 — Clé de texte du pacte scellé ou en cours (vide = aucun). */
        public final String pact;

        public MapOpen(List<NodeView> nodes, int curRow, int fortressN, int conquered, int[] trophies, float prMult, int discount, int lives,
                       int loot, List<VoteView> votes, int seconds, int teamSize, int myVote, boolean canVote,
                       int maxLives, float[] typeBonus, int[] typeBless, java.util.Map<String, Integer> owned, String prisoner, String pact) {
            this.owned = owned;
            this.pact = pact == null ? "" : pact;
            this.prisoner = prisoner == null ? "" : prisoner;
            this.nodes = nodes;
            this.maxLives = maxLives;
            this.typeBonus = typeBonus;
            this.typeBless = typeBless;
            this.curRow = curRow;
            this.fortressN = fortressN;
            this.conquered = conquered;
            this.trophies = trophies;
            this.prMult = prMult;
            this.discount = discount;
            this.lives = lives;
            this.loot = loot;
            this.votes = votes;
            this.seconds = seconds;
            this.teamSize = teamSize;
            this.myVote = myVote;
            this.canVote = canVote;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeVarInt(nodes.size());
            for (NodeView n : nodes) {
                b.writeVarInt(n.id());
                b.writeVarInt(n.row());
                b.writeFloat(n.lane());
                b.writeVarInt(n.type() + 1);
                b.writeVarInt(n.n());
                b.writeUtf(n.theme(), 64);
                b.writeVarInt(n.state());
                b.writeVarIntArray(n.next());
                b.writeFloat(n.threat());
                b.writeVarInt(n.tier());
                b.writeVarInt(n.floors());
                b.writeVarInt(n.flags());
            }
            b.writeVarInt(curRow);
            b.writeVarInt(fortressN);
            b.writeVarInt(conquered);
            b.writeVarIntArray(trophies);
            b.writeFloat(prMult);
            b.writeVarInt(discount);
            b.writeVarInt(lives);
            b.writeVarInt(loot);
            writeVotes(b, votes);
            b.writeVarInt(seconds);
            b.writeVarInt(teamSize);
            b.writeVarInt(myVote + 10);
            b.writeBoolean(canVote);
            b.writeVarInt(maxLives);
            b.writeVarInt(typeBonus.length);
            for (float f : typeBonus) b.writeFloat(f);
            b.writeVarIntArray(typeBless);
            com.wavesurvivor.network.BlessingSummaryPacket.writeMap(b, owned);
            b.writeUtf(prisoner, 96);
            b.writeUtf(pact, 96);
        }

        public static MapOpen decode(FriendlyByteBuf b) {
            int c = Math.min(64, b.readVarInt());
            List<NodeView> nodes = new ArrayList<>();
            for (int i = 0; i < c; i++)
                nodes.add(new NodeView(b.readVarInt(), b.readVarInt(), b.readFloat(), b.readVarInt() - 1, b.readVarInt(), b.readUtf(64),
                        b.readVarInt(), b.readVarIntArray(16), b.readFloat(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
            int curRow = b.readVarInt(), fortressN = b.readVarInt(), conquered = b.readVarInt();
            int[] trophies = b.readVarIntArray(16);
            float prMult = b.readFloat();
            int discount = b.readVarInt(), lives = b.readVarInt(), loot = b.readVarInt();
            List<VoteView> votes = readVotes(b);
            int seconds = b.readVarInt(), teamSize = b.readVarInt(), myVote = b.readVarInt() - 10;
            boolean canVote = b.readBoolean();
            int maxLives = b.readVarInt();
            float[] typeBonus = new float[Math.min(16, b.readVarInt())];
            for (int i = 0; i < typeBonus.length; i++) typeBonus[i] = b.readFloat();
            int[] typeBless = b.readVarIntArray(16);
            java.util.Map<String, Integer> owned = com.wavesurvivor.network.BlessingSummaryPacket.readMap(b);
            String prisoner = b.readUtf(96), pact = b.readUtf(96);
            return new MapOpen(nodes, curRow, fortressN, conquered, trophies, prMult, discount, lives, loot, votes,
                    seconds, teamSize, myVote, canVote, maxLives, typeBonus, typeBless, owned, prisoner, pact);
        }

        public static void handle(MapOpen pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.ConquestMapScreen.receive(pkt)));
            ctx.get().setPacketHandled(true);
        }
    }

    // ─── Événement ───

    public static class EventOpen {
        public final String id;
        public final List<OptView> options;
        public final List<VoteView> votes;
        public final int seconds, teamSize, myVote;
        public final boolean canVote;
        /** Rouvrir l'écran même si le joueur l'a fermé (clic sur le Monolithe). */
        public final boolean force;

        public EventOpen(String id, List<OptView> options, List<VoteView> votes, int seconds, int teamSize, int myVote, boolean canVote, boolean force) {
            this.force = force;
            this.id = id;
            this.options = options;
            this.votes = votes;
            this.seconds = seconds;
            this.teamSize = teamSize;
            this.myVote = myVote;
            this.canVote = canVote;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeUtf(id, 64);
            b.writeVarInt(options.size());
            for (OptView o : options) {
                b.writeUtf(o.key(), 128);
                b.writeBoolean(o.enabled());
            }
            writeVotes(b, votes);
            b.writeVarInt(seconds);
            b.writeVarInt(teamSize);
            b.writeVarInt(myVote + 10);
            b.writeBoolean(canVote);
            b.writeBoolean(force);
        }

        public static EventOpen decode(FriendlyByteBuf b) {
            String id = b.readUtf(64);
            int n = Math.min(8, b.readVarInt());
            List<OptView> opts = new ArrayList<>();
            for (int i = 0; i < n; i++) opts.add(new OptView(b.readUtf(128), b.readBoolean()));
            List<VoteView> votes = readVotes(b);
            int secs = b.readVarInt(), team = b.readVarInt(), mine = b.readVarInt() - 10;
            boolean can = b.readBoolean();
            return new EventOpen(id, opts, votes, secs, team, mine, can, b.readBoolean());
        }

        public static void handle(EventOpen pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.ConquestEventScreen.receive(pkt)));
            ctx.get().setPacketHandled(true);
        }
    }

    // ─── Vote ───

    public static class Vote {
        /** 0 = carte (value = id d'île, −2 = encaisser), 1 = événement (value = index d'option). */
        public final int kind, value;

        public Vote(int kind, int value) {
            this.kind = kind;
            this.value = value;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeVarInt(kind);
            b.writeVarInt(value + 10);
        }

        public static Vote decode(FriendlyByteBuf b) { return new Vote(b.readVarInt(), b.readVarInt() - 10); }

        public static void handle(Vote pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.conquest.ConquestMap.onVote(p, pkt.kind, pkt.value);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ─── Fermeture ───

    public static class Close {
        public void encode(FriendlyByteBuf b) { }

        public static Close decode(FriendlyByteBuf b) { return new Close(); }

        public static void handle(Close pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.ConquestMapScreen.closeAll()));
            ctx.get().setPacketHandled(true);
        }
    }
}
