package fr.scaddons.medical;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Serveur vers client : « le vestiaire est à toi, ouvre l'écran de la combinaison ». */
public record OuvrirVestiairePayload() implements CustomPacketPayload {
    public static final Type<OuvrirVestiairePayload> TYPE = new Type<>(MedicalMod.id("vestiaire"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OuvrirVestiairePayload> CODEC = StreamCodec.unit(new OuvrirVestiairePayload());

    @Override
    public Type<OuvrirVestiairePayload> type() {
        return TYPE;
    }
}
