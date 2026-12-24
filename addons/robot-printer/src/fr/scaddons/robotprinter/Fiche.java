package fr.scaddons.robotprinter;

import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.core.definition.ConstructionDefinitions.Category;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;

/**
 * La fiche de construction de la station : composants, temps de soudure, masse, place dans la palette du Construction Tool.
 * SpaceCraft construit sa table une fois ; ConstructionDefinitionsMixin y ajoute la nôtre à la fin, sans toucher aux siennes.
 */
public final class Fiche {
    public static final Category CATEGORIE = Category.PRODUCTION;
    public static final float SECONDES = 20.0F;

    /** Paquet vide, jamais envoyé : le serveur qui l'accepte dit seulement « je connais la station ». */
    record Annonce() implements CustomPacketPayload {
        @Override
        public Type<Annonce> type() {
            return CANAL;
        }
    }

    public static final CustomPacketPayload.Type<Annonce> CANAL = new CustomPacketPayload.Type<>(RobotPrinterMod.id("construction"));

    private Fiche() {}

    static void initialiser() {
        PayloadTypeRegistry.serverboundPlay().register(CANAL, StreamCodec.<RegistryFriendlyByteBuf, Annonce>unit(new Annonce()));
        ServerPlayNetworking.registerGlobalReceiver(CANAL, (paquet, contexte) -> {});
    }

    public static Block bloc() {
        return RobotPrinterMod.STATION;
    }

    public static List<ComponentGroup> composants() {
        return Regles.prixStation();
    }
}
