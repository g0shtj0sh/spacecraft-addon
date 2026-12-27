package fr.scaddons.utilities;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Ce que l'écran du jukebox dit et reçoit en plus des gestes ordinaires. */
public final class JukeboxEnvois {
    private JukeboxEnvois() { }
    public static final byte AJOUTER = 0, MUSIQUE = 1, CATALOGUE = 2;
    /** Un texte du joueur : adresse ou titre tapé, musique choisie dans la liste, ou demande de la liste. */
    public record Texte(int menu, byte quoi, String texte) implements CustomPacketPayload {
        public static final Type<Texte> TYPE = new Type<>(Utilities.id("jukebox_texte"));
        static final StreamCodec<RegistryFriendlyByteBuf, Texte> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.menu); b.writeByte(p.quoi); b.writeUtf(p.texte, Adresses.LONGUEUR); }, b -> new Texte(b.readVarInt(), b.readByte(), b.readUtf(Adresses.LONGUEUR)));
        @Override public Type<Texte> type() { return TYPE; }
    }
    /** Une ligne de la liste. ref : « s: » ou « r: », puis le nom chez le serveur. */
    public record Ligne(String ref, String titre, boolean libre, int duree) { }
    /** Les musiques du serveur. */
    public record Catalogue(int menu, List<Ligne> lignes) implements CustomPacketPayload {
        public static final Type<Catalogue> TYPE = new Type<>(Utilities.id("jukebox_liste"));
        static final StreamCodec<RegistryFriendlyByteBuf, Catalogue> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeVarInt(p.menu); b.writeVarInt(p.lignes.size()); for (Ligne l : p.lignes) { b.writeUtf(l.ref); b.writeUtf(l.titre); b.writeBoolean(l.libre); b.writeVarInt(l.duree); } },
            b -> { int m = b.readVarInt(), n = Math.clamp(b.readVarInt(), 0, 2 * Musiques.MAX); List<Ligne> l = new ArrayList<>(n); for (int i = 0; i < n; i++) l.add(new Ligne(b.readUtf(), b.readUtf(), b.readBoolean(), b.readVarInt())); return new Catalogue(m, l); });
        @Override public Type<Catalogue> type() { return TYPE; }
    }
    /** Un son YouTube à jouer chez ce joueur : quel jukebox, quel essai, qui l'a mis, où il en est (millisecondes) et s'il court, de quel haut-parleur il sort (vaisseau -1 : posé dans le monde), jusqu'où il porte, sa force, et si une paroi l'étouffe. Le serveur n'envoie jamais de son ni d'adresse, seulement l'identifiant contrôlé.
     *  ref vide : plus rien. suite : le morceau d'après, à préparer d'avance, ou vide. */
    public record Son(long jukebox, int essai, String ref, String par, int position, boolean marche, int vaisseau, BlockPos bloc, Vec3 ou, float portee, float volume, boolean etouffe, String suite) implements CustomPacketPayload {
        public static final Type<Son> TYPE = new Type<>(Utilities.id("jukebox_son"));
        static Son rien(long jukebox, int essai, String suite) { return new Son(jukebox, essai, "", "", 0, false, -1, BlockPos.ZERO, Vec3.ZERO, 0, 0, false, suite); }
        static final StreamCodec<RegistryFriendlyByteBuf, Son> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeLong(p.jukebox); b.writeVarInt(p.essai); b.writeUtf(p.ref, 66); b.writeUtf(p.suite, 66); if (p.ref.isEmpty()) return; b.writeUtf(p.par, 64); b.writeVarInt(p.position); b.writeBoolean(p.marche); b.writeInt(p.vaisseau); b.writeBlockPos(p.bloc); b.writeDouble(p.ou.x); b.writeDouble(p.ou.y); b.writeDouble(p.ou.z); b.writeFloat(p.portee); b.writeFloat(p.volume); b.writeBoolean(p.etouffe); },
            b -> { long j = b.readLong(); int e = b.readVarInt(); String r = b.readUtf(66), s = b.readUtf(66); return r.isEmpty() ? rien(j, e, s) : new Son(j, e, r, b.readUtf(64), b.readVarInt(), b.readBoolean(), b.readInt(), b.readBlockPos(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readFloat(), b.readFloat(), b.readBoolean(), s); });
        @Override public Type<Son> type() { return TYPE; }
    }
    /** Ce que le jeu de ce joueur dit du morceau (Youtube.JOUE, FINI, REFUS, PREPARE, PANNE) ; liste : les vidéos d'une playlist. */
    public record Vu(long jukebox, int essai, byte etat, int duree, String titre, List<String> liste) implements CustomPacketPayload {
        public static final Type<Vu> TYPE = new Type<>(Utilities.id("jukebox_vu"));
        static final StreamCodec<RegistryFriendlyByteBuf, Vu> CODEC = CustomPacketPayload.codec((p, b) -> { b.writeLong(p.jukebox); b.writeVarInt(p.essai); b.writeByte(p.etat); b.writeVarInt(p.duree); b.writeUtf(p.titre, 200); b.writeVarInt(p.liste.size()); for (String s : p.liste) b.writeUtf(s, 11); },
            b -> { long j = b.readLong(); int e = b.readVarInt(); byte q = b.readByte(); int d = b.readVarInt(); String t = b.readUtf(200); int n = b.readVarInt(); if (n < 0 || n > Youtube.LISTE_MAX) throw new IllegalArgumentException("liste trop longue"); List<String> l = new ArrayList<>(n); for (int i = 0; i < n; i++) l.add(b.readUtf(11)); return new Vu(j, e, q, d, t, l); });
        @Override public Type<Vu> type() { return TYPE; }
    }
    static void initialiser() {
        PayloadTypeRegistry.serverboundPlay().register(Texte.TYPE, Texte.CODEC); PayloadTypeRegistry.clientboundPlay().register(Catalogue.TYPE, Catalogue.CODEC); PayloadTypeRegistry.clientboundPlay().register(Son.TYPE, Son.CODEC); PayloadTypeRegistry.serverboundPlay().register(Vu.TYPE, Vu.CODEC); Musiques.premiere();
        ServerPlayNetworking.registerGlobalReceiver(Texte.TYPE, (t, c) -> { if (c.player().containerMenu instanceof ModuleMenu m && m.containerId == t.menu()) m.texte(c.player(), t); }); ServerPlayNetworking.registerGlobalReceiver(Vu.TYPE, (v, c) -> JukeboxEntite.vu(c.player(), v));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(s -> { Diffuseur.toutFermer(); JukeboxEntite.oublier(); });
    }
    static Catalogue catalogue(int menu) { return new Catalogue(menu, Musiques.liste().stream().map(m -> new Ligne((m.sorte() == Morceau.Sorte.RADIO ? "r:" : "s:") + m.ref(), m.titre(), m.libre(), m.duree())).toList()); }
}
