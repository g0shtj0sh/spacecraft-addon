package fr.scaddons.robotprinter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Les gestes de la 0.3.0, par leur nom : un serveur plus ancien ou plus récent ignore celui qu'il ne connaît pas. */
public record Action2Payload(int menu, String geste, String cible, long a) implements CustomPacketPayload {
    /** MODULE : cible = nom du module à fabriquer. */
    public static final String MODULE = "module", DEPOSER = "deposer";
    /** cible = identifiant du vaisseau. EXAMINER : a = REPARER, REPARER_PLAN ou RECYCLER. LANCER : a = la marque de l'examen que le joueur a sous les yeux. */
    public static final String EXAMINER = "examiner", LANCER = "lancer", MEMORISER = "memoriser", FERMER = "fermer";
    /** REPARER_PLAN : avec le plan montré par la station, choisi par le joueur. */
    public static final int REPARER = 0, REPARER_PLAN = 1, RECYCLER = 2;

    public static final Type<Action2Payload> TYPE = new Type<>(RobotPrinterMod.id("action2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Action2Payload> CODEC = CustomPacketPayload.codec(
        (p, b) -> { b.writeVarInt(p.menu); b.writeUtf(p.geste, 32); b.writeUtf(p.cible, 64); b.writeLong(p.a); },
        b -> { var p = new Action2Payload(b.readVarInt(), b.readUtf(32), b.readUtf(64), b.readLong()); b.skipBytes(b.readableBytes()); return p; });

    @Override
    public Type<Action2Payload> type() {
        return TYPE;
    }
}
