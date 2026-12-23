package fr.scaddons.robotprinter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Nouveau nom du robot « numero » (0 à 5). */
public record NomPayload(int menu, int numero, String nom) implements CustomPacketPayload {
    public static final Type<NomPayload> TYPE = new Type<>(RobotPrinterMod.id("nom"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NomPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, NomPayload::menu, ByteBufCodecs.VAR_INT, NomPayload::numero, ByteBufCodecs.stringUtf8(64), NomPayload::nom, NomPayload::new);

    @Override
    public Type<NomPayload> type() {
        return TYPE;
    }
}
