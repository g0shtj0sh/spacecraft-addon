package fr.scaddons.utilities;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.world.phys.Vec3;

/** Ce que le serveur dit aux joueurs proches pour dessiner les effets. Rien ne vient du client. */
public final class Envois {
    private Envois() { }
    public static final byte BOUCLIER = 0, CAMOUFLAGE = 1;
    /** Bouclier : part de la réserve (0 à 1), ou un de ces états. Camouflage : 1 caché, 0 visible. */
    public static final float AUCUN = -1, ROMPU = -2;
    public static final byte CHAMP_ETEINT = 0, CHAMP_TENDU = 1, CHAMP_CEDE = 2;

    public record Etat(int vaisseau, byte sorte, float valeur) implements CustomPacketPayload {
        public static final Type<Etat> TYPE = new Type<>(Utilities.id("etat"));
        static final StreamCodec<RegistryFriendlyByteBuf, Etat> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.vaisseau); b.writeByte(p.sorte); b.writeFloat(p.valeur); }, b -> new Etat(b.readVarInt(), b.readByte(), b.readFloat()));
        @Override public Type<Etat> type() { return TYPE; }
    }
    /** Chocs d'un tick, au plus 4, repère du vaisseau. */
    public record Chocs(int vaisseau, List<Choc> chocs) implements CustomPacketPayload {
        public static final Type<Chocs> TYPE = new Type<>(Utilities.id("chocs"));
        static final StreamCodec<RegistryFriendlyByteBuf, Chocs> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.vaisseau); b.writeByte(p.chocs.size()); for (Choc c : p.chocs) { b.writeFloat(c.x); b.writeFloat(c.y); b.writeFloat(c.z); b.writeFloat(c.force); } },
            b -> { int v = b.readVarInt(), n = Math.clamp(b.readByte(), 0, 4); List<Choc> l = new ArrayList<>(n); for (int i = 0; i < n; i++) l.add(new Choc(b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat())); return new Chocs(v, l); });
        @Override public Type<Chocs> type() { return TYPE; }
    }
    public record Choc(float x, float y, float z, float force) { }
    /** vaisseau = -1 : champ posé dans le monde. a, b : cadre, rails compris. */
    public record Champ(int vaisseau, BlockPos commande, byte etat, BlockPos a, BlockPos b, Direction face) implements CustomPacketPayload {
        public static final Type<Champ> TYPE = new Type<>(Utilities.id("champ"));
        static final StreamCodec<RegistryFriendlyByteBuf, Champ> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeInt(p.vaisseau); b.writeBlockPos(p.commande); b.writeByte(p.etat); b.writeBlockPos(p.a); b.writeBlockPos(p.b); b.writeEnum(p.face); },
            b -> new Champ(b.readInt(), b.readBlockPos(), b.readByte(), b.readBlockPos(), b.readBlockPos(), b.readEnum(Direction.class)));
        @Override public Type<Champ> type() { return TYPE; }
    }

    /** Aspect d'une machine, numéro dans l'ordre de ses modèles. vaisseau = -1 : posée dans le monde. */
    public record Visuel(int vaisseau, BlockPos ou, byte aspect) implements CustomPacketPayload {
        public static final Type<Visuel> TYPE = new Type<>(Utilities.id("visuel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Visuel> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeInt(p.vaisseau); b.writeBlockPos(p.ou); b.writeByte(p.aspect); }, b -> new Visuel(b.readInt(), b.readBlockPos(), b.readByte()));
        @Override public Type<Visuel> type() { return TYPE; }
    }

    /** Témoin de bord du bouclier, aux passagers : état, part en %, secondes avant le retour ou le plein, côté du dernier choc (Proue.COTES) et sa perte en %. */
    public record Temoin(int vaisseau, byte etat, byte part, short secondes, byte cote, byte perte) implements CustomPacketPayload {
        public static final Type<Temoin> TYPE = new Type<>(Utilities.id("temoin"));
        static final StreamCodec<RegistryFriendlyByteBuf, Temoin> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.vaisseau); b.writeByte(p.etat); b.writeByte(p.part); b.writeShort(p.secondes); b.writeByte(p.cote); b.writeByte(p.perte); }, b -> new Temoin(b.readVarInt(), b.readByte(), b.readByte(), b.readShort(), b.readByte(), b.readByte()));
        @Override public Type<Temoin> type() { return TYPE; }
    }

    /** Qui tient un micro de Sono, à voir dans sa main ; redit chaque seconde. */
    public record Micro(int joueur, boolean tient) implements CustomPacketPayload {
        public static final Type<Micro> TYPE = new Type<>(Utilities.id("micro"));
        static final StreamCodec<RegistryFriendlyByteBuf, Micro> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.joueur); b.writeBoolean(p.tient); }, b -> new Micro(b.readVarInt(), b.readBoolean()));
        @Override public Type<Micro> type() { return TYPE; }
    }
    /** Un son de la Sono, au haut-parleur que ce joueur entend. ou : place dans le monde, si le vaisseau est trop loin pour être connu. */
    public record Sonne(int vaisseau, BlockPos bloc, Vec3 ou, byte quel, int portee) implements CustomPacketPayload {
        public static final Type<Sonne> TYPE = new Type<>(Utilities.id("sonne"));
        static final StreamCodec<RegistryFriendlyByteBuf, Sonne> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeInt(p.vaisseau); b.writeBlockPos(p.bloc); b.writeDouble(p.ou.x); b.writeDouble(p.ou.y); b.writeDouble(p.ou.z); b.writeByte(p.quel); b.writeVarInt(p.portee); },
            b -> new Sonne(b.readInt(), b.readBlockPos(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readByte(), b.readVarInt()));
        @Override public Type<Sonne> type() { return TYPE; }
    }

    static void initialiser() {
        PayloadTypeRegistry.clientboundPlay().register(Micro.TYPE, Micro.CODEC); PayloadTypeRegistry.clientboundPlay().register(Sonne.TYPE, Sonne.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Temoin.TYPE, Temoin.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Visuel.TYPE, Visuel.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Etat.TYPE, Etat.CODEC); PayloadTypeRegistry.clientboundPlay().register(Chocs.TYPE, Chocs.CODEC); PayloadTypeRegistry.clientboundPlay().register(Champ.TYPE, Champ.CODEC);
    }

    /** L'aspect d'une machine, dit seulement quand il change et à ceux qui arrivent (moins de 160 blocs). */
    static final class Aspect {
        private final Diffusion d = new Diffusion(160); private int dernier = -1; private long prochain;
        void maj(com.spacecraft.grid.GridContext c, BlockPos p, int aspect) {
            if (!(c.level() instanceof ServerLevel l)) return; long t = l.getGameTime(); if (aspect == dernier && t < prochain && t > prochain - 10) return; dernier = aspect; prochain = t + 10; if (c.ship().isEmpty()) Lumieres.machine(l, p, aspect);
            d.maj(l, c.toWorld(Vec3.atCenterOf(p)), new Visuel(c.ship().orElse(null) instanceof com.spacecraft.ship.ShipEntity v ? v.getId() : -1, p, (byte) aspect));
        }
    }

    /** Suit qui connaît déjà l'état d'une machine : l'envoie quand il change, et à ceux qui arrivent. */
    static final class Diffusion {
        private final double portee; private final Set<ServerPlayer> connus = Collections.newSetFromMap(new WeakHashMap<>()); private CustomPacketPayload dernier; private long prochain;
        Diffusion(double portee) { this.portee = portee; }
        /** etat null : plus rien à montrer, et personne à prévenir. */
        void maj(ServerLevel l, Vec3 ou, CustomPacketPayload etat) {
            boolean change = !Objects.equals(etat, dernier); long t = l.getGameTime(); if (!change && t < prochain) return; dernier = etat; prochain = t + 10; if (etat == null) { connus.clear(); return; }
            for (ServerPlayer p : l.players()) {
                if (p.distanceToSqr(ou) > portee * portee) { connus.remove(p); continue; }
                if ((connus.add(p) || change) && ServerPlayNetworking.canSend(p, etat.type())) ServerPlayNetworking.send(p, etat);
            }
            connus.removeIf(p -> p.level() != l);
        }
        void dire(ServerLevel l, CustomPacketPayload p) { for (ServerPlayer j : connus) if (j.level() == l && ServerPlayNetworking.canSend(j, p.type())) ServerPlayNetworking.send(j, p); }
    }
}
