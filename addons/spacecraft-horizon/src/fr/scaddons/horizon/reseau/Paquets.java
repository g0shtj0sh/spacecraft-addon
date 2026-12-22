package fr.scaddons.horizon.reseau;

import fr.scaddons.horizon.Horizon;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Tous les paquets de l'addon, dans son propre espace de noms. */
public final class Paquets {
    public static final int MAX_FORME = 900_000;

    private Paquets() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String nom) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Horizon.ID, nom));
    }

    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(BiConsumer<RegistryFriendlyByteBuf, T> ecrire, Function<RegistryFriendlyByteBuf, T> lire) {
        return StreamCodec.of(ecrire::accept, lire::apply);
    }

    /** Joueur -> serveur : ce qu'il veut voir (0 = rien), pour ne rien envoyer d'inutile. */
    public record Souhait(int vaisseaux, int joueurs) implements CustomPacketPayload {
        public static final Type<Souhait> TYPE = Paquets.type("souhait");
        static final StreamCodec<RegistryFriendlyByteBuf, Souhait> CODEC = codec((b, p) -> {
            b.writeVarInt(p.vaisseaux);
            b.writeVarInt(p.joueurs);
        }, b -> new Souhait(b.readVarInt(), b.readVarInt()));

        @Override
        public Type<Souhait> type() {
            return TYPE;
        }
    }

    /** Forme d'un vaisseau (voir Forme). */
    public record FormeVaisseau(int numero, UUID vaisseau, byte[] octets) implements CustomPacketPayload {
        public static final Type<FormeVaisseau> TYPE = Paquets.type("forme");
        static final StreamCodec<RegistryFriendlyByteBuf, FormeVaisseau> CODEC = codec((b, p) -> {
            b.writeVarInt(p.numero);
            b.writeUUID(p.vaisseau);
            b.writeByteArray(p.octets);
        }, b -> new FormeVaisseau(b.readVarInt(), b.readUUID(), b.readByteArray(MAX_FORME)));

        @Override
        public Type<FormeVaisseau> type() {
            return TYPE;
        }
    }

    /** Position, rotation, centre de masse et vitesses (par seconde). Dans l'espace, y est la hauteur globale, toutes tranches confondues. */
    public record Pose(int numero, double x, double y, double z, float qx, float qy, float qz, float qw, float cx, float cy, float cz,
                       float vx, float vy, float vz, float wx, float wy, float wz) {
        void ecrire(RegistryFriendlyByteBuf b) {
            boolean bouge = vx != 0 || vy != 0 || vz != 0 || wx != 0 || wy != 0 || wz != 0;
            b.writeVarInt(numero << 1 | (bouge ? 1 : 0));
            b.writeDouble(x).writeDouble(y).writeDouble(z);
            b.writeShort(court(qx)).writeShort(court(qy)).writeShort(court(qz)).writeShort(court(qw));
            b.writeFloat(cx).writeFloat(cy).writeFloat(cz);
            if (bouge) {
                b.writeFloat(vx).writeFloat(vy).writeFloat(vz);
                b.writeFloat(wx).writeFloat(wy).writeFloat(wz);
            }
        }

        private static int court(float v) {
            return Math.round(Math.clamp(v, -1F, 1F) * 32767F);
        }

        static Pose lire(RegistryFriendlyByteBuf b) {
            int n = b.readVarInt();
            double x = b.readDouble(), y = b.readDouble(), z = b.readDouble();
            float qx = b.readShort() / 32767F, qy = b.readShort() / 32767F, qz = b.readShort() / 32767F, qw = b.readShort() / 32767F;
            float cx = b.readFloat(), cy = b.readFloat(), cz = b.readFloat();
            if ((n & 1) == 0) return new Pose(n >>> 1, x, y, z, qx, qy, qz, qw, cx, cy, cz, 0, 0, 0, 0, 0, 0);
            return new Pose(n >>> 1, x, y, z, qx, qy, qz, qw, cx, cy, cz, b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat());
        }
    }

    /** Joueur lointain : numéro d'entité, jamais son identifiant ; pseudo vide si le serveur ne le montre pas. */
    public record Silhouette(int entite, double x, double y, double z, float cap, float vx, float vy, float vz, String pseudo) {
        void ecrire(RegistryFriendlyByteBuf b) {
            b.writeVarInt(entite);
            b.writeDouble(x).writeDouble(y).writeDouble(z);
            b.writeByte((int) (cap * 256F / 360F));
            b.writeFloat(vx).writeFloat(vy).writeFloat(vz);
            b.writeUtf(pseudo, 32);
        }

        static Silhouette lire(RegistryFriendlyByteBuf b) {
            return new Silhouette(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readByte() * 360F / 256F,
                b.readFloat(), b.readFloat(), b.readFloat(), b.readUtf(32));
        }
    }

    public record Mouvements(long tick, List<Pose> vaisseaux, List<Silhouette> joueurs) implements CustomPacketPayload {
        public static final Type<Mouvements> TYPE = Paquets.type("mouvements");
        static final StreamCodec<RegistryFriendlyByteBuf, Mouvements> CODEC = codec((b, p) -> {
            b.writeVarLong(p.tick);
            b.writeVarInt(p.vaisseaux.size());
            for (Pose v : p.vaisseaux) v.ecrire(b);
            b.writeVarInt(p.joueurs.size());
            for (Silhouette s : p.joueurs) s.ecrire(b);
        }, b -> {
            long t = b.readVarLong();
            int n = borne(b.readVarInt());
            List<Pose> v = new ArrayList<>(n);
            for (int i = 0; i < n; i++) v.add(Pose.lire(b));
            int m = borne(b.readVarInt());
            List<Silhouette> s = new ArrayList<>(m);
            for (int i = 0; i < m; i++) s.add(Silhouette.lire(b));
            return new Mouvements(t, v, s);
        });

        @Override
        public Type<Mouvements> type() {
            return TYPE;
        }
    }

    /** À oublier. tout = changement de monde. */
    public record Retrait(boolean tout, int[] vaisseaux, int[] joueurs) implements CustomPacketPayload {
        public static final Type<Retrait> TYPE = Paquets.type("retrait");
        static final StreamCodec<RegistryFriendlyByteBuf, Retrait> CODEC = codec((b, p) -> {
            b.writeBoolean(p.tout);
            b.writeVarIntArray(p.vaisseaux);
            b.writeVarIntArray(p.joueurs);
        }, b -> new Retrait(b.readBoolean(), b.readVarIntArray(4096), b.readVarIntArray(4096)));

        @Override
        public Type<Retrait> type() {
            return TYPE;
        }
    }

    private static int borne(int n) {
        if (n < 0 || n > 4096) throw new IllegalArgumentException("nombre " + n);
        return n;
    }

    public static void enregistrer() {
        PayloadTypeRegistry.serverboundPlay().register(Souhait.TYPE, Souhait.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FormeVaisseau.TYPE, FormeVaisseau.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Mouvements.TYPE, Mouvements.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Retrait.TYPE, Retrait.CODEC);
    }
}
