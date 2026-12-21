package fr.scaddons.socle;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Serveur -> client : toutes les marques d'un vaisseau (id d'entité). */
public record VaisseauPayload(int entite, Marques marques) implements CustomPacketPayload {
    public static final Type<VaisseauPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Socle.MOD_ID, "vaisseau"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VaisseauPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, VaisseauPayload::entite,
        Marques.STREAM_CODEC, VaisseauPayload::marques,
        VaisseauPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
