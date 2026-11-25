package com.wavesurvivor.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * 2.2 — CARTE DE L'ÉTAGE de la Conquête (HUD à gauche, sous le fil d'événements). Coordonnées en cellules de la grille de l'étage
 * (0 … w, 0 … h). Une salle découverte a son type ; une salle voisine encore inconnue a le type −1 (carré sombre et « ? »).
 * {@code show = false} retire la carte (sommet, île, sortie).
 */
public class ConquestMinimapPacket {

    /** Salle : position et taille en cellules, type (ordinal de FortressGen.Kind, −1 = inconnue), nettoyée, joueur dedans. */
    public record Room(float x, float z, float sx, float sz, int kind, boolean cleared) {}
    /** Couloir entre deux salles (index dans la liste), grille ouverte ou non. */
    public record Link(int a, int b, boolean open) {}
    /** Joueur : position en cellules ; {@code self} = le joueur qui reçoit la carte. */
    public record Dot(float x, float z, boolean self) {}

    public final boolean show;
    public final int floor, floors, w, h;
    public final List<Room> rooms;
    public final List<Link> links;
    public final List<Dot> dots;

    public ConquestMinimapPacket(boolean show, int floor, int floors, int w, int h, List<Room> rooms, List<Link> links, List<Dot> dots) {
        this.show = show;
        this.floor = floor;
        this.floors = floors;
        this.w = w;
        this.h = h;
        this.rooms = rooms;
        this.links = links;
        this.dots = dots;
    }

    public static ConquestMinimapPacket hide() { return new ConquestMinimapPacket(false, 0, 0, 0, 0, List.of(), List.of(), List.of()); }

    public void encode(FriendlyByteBuf b) {
        b.writeBoolean(show);
        b.writeVarInt(floor);
        b.writeVarInt(floors);
        b.writeVarInt(w);
        b.writeVarInt(h);
        b.writeVarInt(rooms.size());
        for (Room r : rooms) {
            b.writeFloat(r.x()); b.writeFloat(r.z()); b.writeFloat(r.sx()); b.writeFloat(r.sz());
            b.writeVarInt(r.kind() + 1);
            b.writeBoolean(r.cleared());
        }
        b.writeVarInt(links.size());
        for (Link l : links) { b.writeVarInt(l.a()); b.writeVarInt(l.b()); b.writeBoolean(l.open()); }
        b.writeVarInt(dots.size());
        for (Dot d : dots) { b.writeFloat(d.x()); b.writeFloat(d.z()); b.writeBoolean(d.self()); }
    }

    public static ConquestMinimapPacket decode(FriendlyByteBuf b) {
        boolean show = b.readBoolean();
        int floor = b.readVarInt(), floors = b.readVarInt(), w = b.readVarInt(), h = b.readVarInt();
        int n = Math.min(64, b.readVarInt());
        List<Room> rooms = new ArrayList<>();
        for (int i = 0; i < n; i++) rooms.add(new Room(b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readVarInt() - 1, b.readBoolean()));
        n = Math.min(128, b.readVarInt());
        List<Link> links = new ArrayList<>();
        for (int i = 0; i < n; i++) links.add(new Link(b.readVarInt(), b.readVarInt(), b.readBoolean()));
        n = Math.min(16, b.readVarInt());
        List<Dot> dots = new ArrayList<>();
        for (int i = 0; i < n; i++) dots.add(new Dot(b.readFloat(), b.readFloat(), b.readBoolean()));
        return new ConquestMinimapPacket(show, floor, floors, w, h, rooms, links, dots);
    }

    public static void handle(ConquestMinimapPacket pkt, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.wavesurvivor.client.ConquestMinimap.receive(pkt)));
        ctx.get().setPacketHandled(true);
    }
}
