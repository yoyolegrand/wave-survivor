package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 2.2 — Étendards de la Conquête : écran de choix (serveur → client), choix et touche d'étendard (client → serveur). */
public final class ConquestBannerPackets {

    private ConquestBannerPackets() {}

    /** Un étendard : rang (ordinal), débloqué, niveau, expérience (totale, début et fin du niveau), traits choisis, aperçu du kit. */
    /** {@code passive} : valeurs du passif au palier du joueur (Mage : régénération, mana) ; {@code bonuses} : « attribut|montant|opération ». */
    public record BannerView(int id, boolean unlocked, String unlock, int level, int xp, int xpCur, int xpNext, int[] traits, List<ItemStack> kit,
                             double[] passive, List<String> bonuses, List<Knowledge> knowledge, com.wavesurvivor.horde.conquest.BannerDesign design,
                             int[] challenges, int[] doctrine) {
        /** 2.2 — Doctrine : rang d'affichage (10 + étoiles), points, voie, palier, renfort, disponible (0/1), défis réussis (bits). */
        public int rank() { return doctrine[0]; }
        public int points() { return doctrine[1]; }
        public int path() { return doctrine[2]; }
        public int pathRank() { return doctrine[3]; }
        public int boost() { return doctrine[4]; }
        public boolean hasDoctrine() { return doctrine[5] == 1; }
        public int challengeMask() { return doctrine[6]; }
    }

    /** 2.2 — Savoir-faire : objet fabriqué, niveau requis, ingrédients (quantités regroupées). */
    public record Knowledge(ItemStack result, int level, List<ItemStack> ingredients) {}

    public static class Open {
        public final List<BannerView> banners;
        public final int chosen;
        public final List<String> schools;
        public final String school1, school2;
        public final boolean locked;
        /** 2.2 — Titres débloqués et titre choisi. */
        public final List<String> titles;
        public final String title;

        public Open(List<BannerView> banners, int chosen, List<String> schools, String school1, String school2, boolean locked, List<String> titles, String title) {
            this.titles = titles;
            this.title = title;
            this.banners = banners;
            this.chosen = chosen;
            this.schools = schools;
            this.school1 = school1;
            this.school2 = school2;
            this.locked = locked;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeVarInt(banners.size());
            for (BannerView v : banners) {
                b.writeVarInt(v.id());
                b.writeBoolean(v.unlocked());
                b.writeUtf(v.unlock(), 64);
                b.writeVarInt(v.level());
                b.writeVarInt(v.xp());
                b.writeVarInt(v.xpCur());
                b.writeVarInt(v.xpNext());
                b.writeVarIntArray(v.traits());
                b.writeVarInt(v.kit().size());
                for (ItemStack st : v.kit()) b.writeItem(st);
                b.writeDouble(v.passive()[0]);
                b.writeDouble(v.passive()[1]);
                b.writeVarInt(v.bonuses().size());
                for (String s : v.bonuses()) b.writeUtf(s, 256);
                b.writeVarInt(v.knowledge().size());
                for (Knowledge k : v.knowledge()) {
                    b.writeItem(k.result());
                    b.writeVarInt(k.level());
                    b.writeVarInt(k.ingredients().size());
                    for (ItemStack s : k.ingredients()) b.writeItem(s);
                }
                v.design().write(b);
                b.writeVarIntArray(v.challenges());
                b.writeVarIntArray(v.doctrine());
            }
            b.writeVarInt(chosen);
            b.writeVarInt(schools.size());
            for (String s : schools) b.writeUtf(s, 64);
            b.writeUtf(school1, 64);
            b.writeUtf(school2, 64);
            b.writeBoolean(locked);
            b.writeVarInt(titles.size());
            for (String t : titles) b.writeUtf(t, 64);
            b.writeUtf(title, 64);
        }

        public static Open decode(FriendlyByteBuf b) {
            int n = Math.min(16, b.readVarInt());
            List<BannerView> l = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int id = b.readVarInt();
                boolean un = b.readBoolean();
                String unlock = b.readUtf(64);
                int lv = b.readVarInt(), xp = b.readVarInt(), cur = b.readVarInt(), next = b.readVarInt();
                int[] tr = b.readVarIntArray(4);
                int k = Math.min(32, b.readVarInt());
                List<ItemStack> kit = new ArrayList<>();
                for (int j = 0; j < k; j++) kit.add(b.readItem());
                double[] pv = {b.readDouble(), b.readDouble()};
                int nb = Math.min(32, b.readVarInt());
                List<String> bonus = new ArrayList<>();
                for (int j = 0; j < nb; j++) bonus.add(b.readUtf(256));
                int nk = Math.min(32, b.readVarInt());
                List<Knowledge> know = new ArrayList<>();
                for (int j = 0; j < nk; j++) {
                    ItemStack res = b.readItem();
                    int klv = b.readVarInt();
                    int ni = Math.min(9, b.readVarInt());
                    List<ItemStack> ings = new ArrayList<>();
                    for (int q = 0; q < ni; q++) ings.add(b.readItem());
                    know.add(new Knowledge(res, klv, ings));
                }
                var design = com.wavesurvivor.horde.conquest.BannerDesign.read(b);
                l.add(new BannerView(id, un, unlock, lv, xp, cur, next, tr, kit, pv, bonus, know, design, b.readVarIntArray(8), b.readVarIntArray(8)));
            }
            int chosen = b.readVarInt();
            int sc = Math.min(32, b.readVarInt());
            List<String> schools = new ArrayList<>();
            for (int i = 0; i < sc; i++) schools.add(b.readUtf(64));
            String sc1 = b.readUtf(64), sc2 = b.readUtf(64);
            boolean lk = b.readBoolean();
            int nt = Math.min(32, b.readVarInt());
            List<String> titles = new ArrayList<>();
            for (int i = 0; i < nt; i++) titles.add(b.readUtf(64));
            return new Open(l, chosen, schools, sc1, sc2, lk, titles, b.readUtf(64));
        }

        public static void handle(Open pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.ConquestBannerScreen.receive(pkt)));
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Choose {
        public final int banner;
        public final int[] traits;
        public final String school1, school2;

        public Choose(int banner, int[] traits, String school1, String school2) {
            this.banner = banner;
            this.traits = traits;
            this.school1 = school1;
            this.school2 = school2;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeVarInt(banner);
            b.writeVarIntArray(traits);
            b.writeUtf(school1, 64);
            b.writeUtf(school2, 64);
        }

        public static Choose decode(FriendlyByteBuf b) { return new Choose(b.readVarInt(), b.readVarIntArray(4), b.readUtf(64), b.readUtf(64)); }

        public static void handle(Choose pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.conquest.ConquestStandards.choose(p, pkt.banner, pkt.traits, pkt.school1, pkt.school2);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** 2.2 — Enregistrer le design d'un étendard (le serveur le vérifie au niveau réel, l'enregistre et renvoie l'écran). */
    public static class SaveDesign {
        public final int banner;
        public final com.wavesurvivor.horde.conquest.BannerDesign design;

        public SaveDesign(int banner, com.wavesurvivor.horde.conquest.BannerDesign design) {
            this.banner = banner;
            this.design = design;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeVarInt(banner);
            design.write(b);
        }

        public static SaveDesign decode(FriendlyByteBuf b) { return new SaveDesign(b.readVarInt(), com.wavesurvivor.horde.conquest.BannerDesign.read(b)); }

        public static void handle(SaveDesign pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.conquest.ConquestStandards.saveDesign(p, pkt.banner, pkt.design);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    /** 2.2 — Doctrine (voie, palier, renfort du passif) et titre choisis dans l'écran ; le serveur vérifie et renvoie l'écran. */
    public static class Doctrine {
        public final int banner, path, rank, boost;
        public final String title;

        public Doctrine(int banner, int path, int rank, int boost, String title) {
            this.banner = banner; this.path = path; this.rank = rank; this.boost = boost; this.title = title;
        }

        public void encode(FriendlyByteBuf b) {
            b.writeVarInt(banner);
            b.writeVarInt(path + 1);
            b.writeVarInt(rank);
            b.writeVarInt(boost);
            b.writeUtf(title, 64);
        }

        public static Doctrine decode(FriendlyByteBuf b) { return new Doctrine(b.readVarInt(), b.readVarInt() - 1, b.readVarInt(), b.readVarInt(), b.readUtf(64)); }

        public static void handle(Doctrine pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p == null) return;
                var all = com.wavesurvivor.horde.conquest.ConquestBanner.values();
                if (pkt.banner >= 0 && pkt.banner < all.length) com.wavesurvivor.horde.conquest.ConquestDoctrine.set(p, all[pkt.banner], pkt.path, pkt.rank, pkt.boost);
                if (!pkt.title.equals(com.wavesurvivor.horde.renaissance.PlayerTitles.chosen(p))) com.wavesurvivor.horde.renaissance.PlayerTitles.choose(p, pkt.title);
                com.wavesurvivor.horde.conquest.ConquestStandards.openScreen(p);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public static class Key {
        public void encode(FriendlyByteBuf b) { }

        public static Key decode(FriendlyByteBuf b) { return new Key(); }

        public static void handle(Key pkt, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer p = ctx.get().getSender();
                if (p != null) com.wavesurvivor.horde.conquest.ConquestStandards.key(p);
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
