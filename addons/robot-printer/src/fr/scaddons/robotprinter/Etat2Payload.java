package fr.scaddons.robotprinter;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Ce que la 0.3.0 montre en plus. « etat » et « action » ne changent plus jamais : une 0.2.2 en face doit encore les lire.
 * Ici, une version plus récente peut ajouter à la fin : le lecteur saute ce qu'il ne connaît pas.
 *
 * vaisseaux : ceux du joueur près de la station (vide sans module de réparation ni de recyclage). examen : ce qu'il doit confirmer. mission : le travail en cours.
 * charge : pour mille, -1 sans batterie. relies : conteneurs reliés par des tubes. aDeposer : objets de ce joueur encore utiles au plan.
 */
public record Etat2Payload(int menu, int charge, boolean vite, int relies, List<Module> modules, List<Depot> depots, int aDeposer,
                           List<Vaisseau> vaisseaux, Optional<Examine> examen, Optional<EnCours> mission) implements CustomPacketPayload {
    public static final Type<Etat2Payload> TYPE = new Type<>(RobotPrinterMod.id("etat2"));

    /** prix vide : installé. */
    public record Module(String nom, List<EtatPayload.Ligne> prix) {
        static final StreamCodec<RegistryFriendlyByteBuf, List<Module>> LISTE = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), Module::nom,
            EtatPayload.Ligne.LISTE, Module::prix, Module::new).apply(ByteBufCodecs.list());
    }

    public record Depot(String nom, int objets) {
        static final StreamCodec<RegistryFriendlyByteBuf, List<Depot>> LISTE = StreamCodec.<RegistryFriendlyByteBuf, Depot, String, Integer>composite(
            ByteBufCodecs.stringUtf8(64), Depot::nom, ByteBufCodecs.VAR_INT, Depot::objets, Depot::new).apply(ByteBufCodecs.list());
    }

    /** aRefaire : blocs manquants ou abîmés, -1 si la station ne connaît pas ce vaisseau. */
    public record Vaisseau(UUID id, String nom, int blocs, int distance, int aRefaire) {
        static final StreamCodec<RegistryFriendlyByteBuf, List<Vaisseau>> LISTE = StreamCodec.<RegistryFriendlyByteBuf, Vaisseau>of(
            (b, v) -> { b.writeUUID(v.id); b.writeUtf(v.nom, 128); b.writeVarInt(v.blocs); b.writeVarInt(v.distance); b.writeInt(v.aRefaire); },
            b -> new Vaisseau(b.readUUID(), b.readUtf(128), b.readVarInt(), b.readVarInt(), b.readInt())).apply(ByteBufCodecs.list());
    }

    /** source : rang dans Examen.Source. lignes : prix de la réparation, ou ce que rend le recyclage. */
    public record Examine(UUID id, String nom, boolean recycle, int source, String reference, int manquants, int abimes, int modifies, int ajoutes, int isoles, int blocs, long marque,
                          List<EtatPayload.Ligne> lignes, Optional<Component> refus) {
        static final StreamCodec<RegistryFriendlyByteBuf, Examine> CODEC = StreamCodec.of((b, e) -> {
            b.writeUUID(e.id);
            b.writeUtf(e.nom, 128);
            b.writeBoolean(e.recycle);
            b.writeVarInt(e.source);
            b.writeUtf(e.reference, 128);
            for (int n : new int[] {e.manquants, e.abimes, e.modifies, e.ajoutes, e.isoles, e.blocs}) b.writeVarInt(n);
            b.writeLong(e.marque);
            EtatPayload.Ligne.LISTE.encode(b, e.lignes);
            ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(b, e.refus);
        }, b -> new Examine(b.readUUID(), b.readUtf(128), b.readBoolean(), b.readVarInt(), b.readUtf(128), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
            b.readLong(), EtatPayload.Ligne.LISTE.decode(b), ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(b)));
    }

    public record EnCours(boolean recycle, String nom) {
        static final StreamCodec<RegistryFriendlyByteBuf, EnCours> CODEC = StreamCodec.of((b, m) -> { b.writeBoolean(m.recycle); b.writeUtf(m.nom, 128); }, b -> new EnCours(b.readBoolean(), b.readUtf(128)));
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, Etat2Payload> CODEC = CustomPacketPayload.codec(Etat2Payload::ecrire, Etat2Payload::lire);

    private void ecrire(RegistryFriendlyByteBuf b) {
        b.writeVarInt(menu);
        b.writeInt(charge);
        b.writeBoolean(vite);
        b.writeVarInt(relies);
        Module.LISTE.encode(b, modules);
        Depot.LISTE.encode(b, depots);
        b.writeVarInt(aDeposer);
        Vaisseau.LISTE.encode(b, vaisseaux);
        b.writeOptional(examen, (x, e) -> Examine.CODEC.encode((RegistryFriendlyByteBuf) x, e));
        b.writeOptional(mission, (x, m) -> EnCours.CODEC.encode((RegistryFriendlyByteBuf) x, m));
    }

    private static Etat2Payload lire(RegistryFriendlyByteBuf b) {
        Etat2Payload e = new Etat2Payload(b.readVarInt(), b.readInt(), b.readBoolean(), b.readVarInt(), Module.LISTE.decode(b), Depot.LISTE.decode(b), b.readVarInt(),
            Vaisseau.LISTE.decode(b), b.readOptional(x -> Examine.CODEC.decode((RegistryFriendlyByteBuf) x)), b.readOptional(x -> EnCours.CODEC.decode((RegistryFriendlyByteBuf) x)));
        b.skipBytes(b.readableBytes());
        return e;
    }

    public boolean installe(String module) {
        return modules.stream().anyMatch(m -> m.nom.equals(module) && m.prix.isEmpty());
    }

    public List<EtatPayload.Ligne> prix(String module) {
        for (Module m : modules) if (m.nom.equals(module)) return m.prix;
        return List.of();
    }

    @Override
    public Type<Etat2Payload> type() {
        return TYPE;
    }
}
