package fr.scaddons.socle.construction;

import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.core.definition.ConstructionDefinitions.Category;
import fr.scaddons.socle.Socle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/**
 * Fiches de construction des blocs de NOS addons : composants, temps de soudure, place dans la palette du Construction Tool.
 * SpaceCraft range les siennes dans une table construite à la première lecture ; ConstructionDefinitionsMixin y ajoute les nôtres
 * à la suite. Aucune fiche de SpaceCraft n'est changée. Sans fiche, un bloc ne « coûte » que lui-même : introuvable en survie.
 */
public final class Fiches {
    /**
     * @param meneur  bloc de SpaceCraft dont celui-ci est une variante dans la palette
     * @param masseKg masse sur un vaisseau
     * @param pioche  bloc choisi quand le Construction Tool copie celui-ci (Maj + clic) ; null = lui-même
     * @param canal   canal que le serveur annonce s'il connaît cette fiche ; null = jamais proposé dans la palette (bloc seulement repris)
     */
    public record Fiche(Block bloc, Category categorie, float secondes, List<ComponentGroup> composants, Block meneur, double masseKg, Block pioche,
                        CustomPacketPayload.Type<Annonce> canal) {}

    /** Paquet vide, jamais envoyé : le serveur qui l'accepte dit seulement « je connais ces fiches ». */
    public record Annonce(Type<Annonce> type) implements CustomPacketPayload {}

    private static final Map<Block, Fiche> FICHES = new LinkedHashMap<>();
    private static boolean lues;

    private Fiches() {}

    /** À appeler pendant l'initialisation de l'addon, une fois ses blocs enregistrés. */
    public static void ajouter(Fiche fiche) {
        if (lues) throw new IllegalStateException("Fiche de construction ajoutée trop tard : " + fiche.bloc());
        FICHES.put(fiche.bloc(), fiche);
    }

    /** Ouvre le canal « <espace>:construction » des deux côtés. Un serveur sans l'addon (ou en ancienne version) ne l'annonce pas. */
    public static CustomPacketPayload.Type<Annonce> canal(String espace) {
        CustomPacketPayload.Type<Annonce> type = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(espace, "construction"));
        StreamCodec<RegistryFriendlyByteBuf, Annonce> codec = StreamCodec.unit(new Annonce(type));
        PayloadTypeRegistry.serverboundPlay().register(type, codec);
        ServerPlayNetworking.registerGlobalReceiver(type, (paquet, contexte) -> {});
        return type;
    }

    public static Fiche de(Block bloc) {
        return FICHES.get(bloc);
    }

    /** Lu une seule fois par SpaceCraft, quand il construit sa table. */
    public static Iterable<Fiche> lire() {
        lues = true;
        Socle.log(FICHES.size() + " fiche(s) de construction ajoutée(s)");
        return FICHES.values();
    }
}
