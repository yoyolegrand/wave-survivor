package com.wavesurvivor.network;

import com.wavesurvivor.carnet.CarnetConfig;
import com.wavesurvivor.carnet.CarnetObjectives;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Serveur → client : ouvre le Carnet du Survivant avec l'état des objectifs du joueur. */
public class CarnetPacket {

    /** Un objectif tel que l'écran l'affiche. */
    public record Obj(String id, long progress, long threshold, boolean done, int pr, List<String> items, List<Integer> counts, String icon) {}

    /** 2.3 — Un village connu (menace) : distance −1 = autre dimension ; rumorDays −1 = pas de rumeur. */
    public record Village(String name, int distance, int threat, int rumorDays, boolean pending, int won, int lost, String kind) {}

    public final List<Obj> objectives;
    public final List<Village> villages;

    public CarnetPacket(List<Obj> objectives) { this(objectives, List.of()); }

    public CarnetPacket(List<Obj> objectives, List<Village> villages) {
        this.objectives = objectives;
        this.villages = villages;
    }

    public void encode(FriendlyByteBuf b) {
        b.writeVarInt(objectives.size());
        for (Obj o : objectives) {
            b.writeUtf(o.id());
            b.writeVarLong(o.progress());
            b.writeVarLong(o.threshold());
            b.writeBoolean(o.done());
            b.writeVarInt(o.pr());
            b.writeVarInt(o.items().size());
            for (int i = 0; i < o.items().size(); i++) {
                b.writeUtf(o.items().get(i));
                b.writeVarInt(o.counts().get(i));
            }
            b.writeUtf(o.icon());
        }
        b.writeVarInt(villages.size());
        for (Village v : villages) {
            b.writeUtf(v.name(), 128);
            b.writeVarInt(v.distance() + 1);
            b.writeVarInt(v.threat());
            b.writeVarInt(v.rumorDays() + 1);
            b.writeBoolean(v.pending());
            b.writeVarInt(v.won());
            b.writeVarInt(v.lost());
            b.writeUtf(v.kind(), 16);
        }
    }

    public static CarnetPacket decode(FriendlyByteBuf b) {
        int n = b.readVarInt();
        List<Obj> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String id = b.readUtf();
            long prog = b.readVarLong(), thr = b.readVarLong();
            boolean done = b.readBoolean();
            int pr = b.readVarInt(), k = b.readVarInt();
            List<String> items = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();
            for (int j = 0; j < k; j++) { items.add(b.readUtf()); counts.add(b.readVarInt()); }
            out.add(new Obj(id, prog, thr, done, pr, items, counts, b.readUtf()));
        }
        int nv = b.readVarInt();
        List<Village> vs = new ArrayList<>();
        for (int i = 0; i < nv; i++) vs.add(new Village(b.readUtf(128), b.readVarInt() - 1, b.readVarInt(), b.readVarInt() - 1, b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readUtf(16)));
        return new CarnetPacket(out, vs);
    }

    public static void handle(CarnetPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> com.wavesurvivor.client.CarnetScreen.open(pkt.objectives, pkt.villages)));
        ctx.get().setPacketHandled(true);
    }

    public static void openFor(ServerPlayer p) {
        List<Obj> list = new ArrayList<>();
        for (CarnetObjectives.State s : CarnetObjectives.states(p)) {
            CarnetConfig.Objective o = s.objective();
            List<String> items = new ArrayList<>();
            List<Integer> counts = new ArrayList<>();
            for (CarnetConfig.Reward r : o.items()) { items.add(r.item()); counts.add(r.count()); }
            list.add(new Obj(o.id(), s.progress(), o.threshold(), s.done(), o.pr(), items, counts, o.icon()));
        }
        NetworkHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new CarnetPacket(list, com.wavesurvivor.horde.threat.ThreatService.villages(p)));
    }
}
