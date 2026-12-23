package fr.scaddons.robotprinter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Un plan de la bibliothèque du joueur, envoyé à la station ouverte (file : à mettre derrière les autres) (format d'envoi de SpaceCraft). */
public record PlanPayload(int menu, boolean file, byte[] octets) implements CustomPacketPayload {
    public static final int OCTETS_MAX = 524288;
    public static final Type<PlanPayload> TYPE = new Type<>(RobotPrinterMod.id("plan"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PlanPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, PlanPayload::menu, ByteBufCodecs.BOOL, PlanPayload::file, ByteBufCodecs.byteArray(OCTETS_MAX), PlanPayload::octets, PlanPayload::new);

    @Override
    public Type<PlanPayload> type() {
        return TYPE;
    }
}
