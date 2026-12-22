package fr.scaddons.peinture;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> serveur (0.7) : couleur, matériau et couleur secondaire du pistolet tenu en main. Vérifié par reglage(). */
public record ReglerPayload(boolean peinte, int rvb, int materiau, int secondaire) implements CustomPacketPayload {
    public static final Type<ReglerPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Painter.MOD_ID, "regler"));
    public static final StreamCodec<ByteBuf, ReglerPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.BOOL, ReglerPayload::peinte, ByteBufCodecs.VAR_INT, ReglerPayload::rvb,
        ByteBufCodecs.VAR_INT, ReglerPayload::materiau, ByteBufCodecs.VAR_INT, ReglerPayload::secondaire, ReglerPayload::new);

    /** La peinture demandée, ou null si le paquet n'est pas valable (couleur hors 24 bits, matériau inconnu). */
    public Peinture reglage() {
        Materiau m = Materiau.parNumero(materiau);
        if (m == null || (rvb & ~0xFFFFFF) != 0 || (secondaire & ~0xFFFFFF) != 0) return null;
        return peinte ? Peinture.de(rvb, m) : Peinture.AUCUNE;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
