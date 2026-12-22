package fr.scaddons.peinture;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> serveur : « règle mon pistolet sur cette couleur » (joueur ou serveur resté en 0.6). */
public record SetColorPayload(int color) implements CustomPacketPayload {
    public static final Type<SetColorPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Painter.MOD_ID, "set_color"));
    public static final StreamCodec<ByteBuf, SetColorPayload> CODEC =
        ByteBufCodecs.VAR_INT.map(SetColorPayload::new, SetColorPayload::color);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
