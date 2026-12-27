package fr.scaddons.resizer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** « Pose cette taille ici ». Le matériau et la forme ne sont pas envoyés : le serveur les lit sur l'outil tenu. vaisseau = -1 : grille du monde. tic : pose du vaisseau que voyait le joueur, comme les paquets de SpaceCraft. */
public record PosePayload(int vaisseau, BlockPos origine, int sens, int l, int h, int w, double tic) implements CustomPacketPayload {
    public static final Type<PosePayload> TYPE = new Type<>(ResizerMod.id("place"));
    public static final StreamCodec<FriendlyByteBuf, PosePayload> CODEC = StreamCodec.of((b, p) -> {
        b.writeVarInt(p.vaisseau + 1);
        b.writeBlockPos(p.origine);
        for (int v : new int[] {p.sens, p.l, p.h, p.w}) b.writeByte(v);
        b.writeDouble(p.tic);
    }, b -> new PosePayload(b.readVarInt() - 1, b.readBlockPos(), b.readByte(), b.readByte(), b.readByte(), b.readByte(), b.readDouble()));

    @Override
    public Type<PosePayload> type() {
        return TYPE;
    }
}
