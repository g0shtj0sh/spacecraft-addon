package fr.scaddons.creatif.baton;

import fr.scaddons.creatif.Creatif;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Paquets du bâton : le client envoie un geste, le serveur décide et annonce l'état aux joueurs proches. */
public final class BatonPayloads {
    private BatonPayloads() {}

    public static final int PRENDRE = 0, POSER = 1, FIGER = 2, LIBERER = 3, DISTANCE = 4, LACET = 5, TANGAGE = 6, ROULIS = 7, A_PLAT = 8, CHARGER = 9, LANCER = 10;
    /** Phases annoncées aux clients ; seules PORTE et CHARGE gardent le rayon. */
    public static final int FINI = 0, PORTE = 1, CHARGE = 2, FIGE = 3, LANCE = 4;

    /** {@code vaisseau} = celui que le joueur voit visé (PRENDRE, LIBERER) ; {@code valeur} = crans de molette ou pas de 15°, regroupés par tick. */
    public record Geste(int action, int vaisseau, int valeur) implements CustomPacketPayload {
        public static final Type<Geste> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "baton_geste"));
        public static final StreamCodec<ByteBuf, Geste> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Geste::action,
            ByteBufCodecs.VAR_INT, Geste::vaisseau, ByteBufCodecs.VAR_INT, Geste::valeur, Geste::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Ce que ce joueur fait de ce vaisseau ({@code phase}). {@code prise} : point saisi, dans la grille du vaisseau, pour le rayon et la lueur. */
    public record Etat(int joueur, int vaisseau, int phase, float distance, org.joml.Vector3fc prise) implements CustomPacketPayload {
        public static final Type<Etat> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "baton_etat"));
        public static final StreamCodec<ByteBuf, Etat> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Etat::joueur,
            ByteBufCodecs.VAR_INT, Etat::vaisseau, ByteBufCodecs.VAR_INT, Etat::phase, ByteBufCodecs.FLOAT, Etat::distance, ByteBufCodecs.VECTOR3F, Etat::prise, Etat::new);
        public boolean porte() { return phase == PORTE || phase == CHARGE; }
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Geste.TYPE, Geste.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Etat.TYPE, Etat.CODEC);
    }
}
