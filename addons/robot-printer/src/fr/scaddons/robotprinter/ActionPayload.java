package fr.scaddons.robotprinter;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Un geste dans l'interface. Le serveur revérifie tout. */
public record ActionPayload(int menu, Geste geste, int a, int b, int c) implements CustomPacketPayload {
    /** PLAN_OBJET : a = case de l'inventaire où est l'objet Plan, b = 1 pour la file. FILE_* : a = numéro dans la file, c = marque du plan visé. DECALER : a, b, c. TOURNER : a = quarts de tour. COFFRE : a = numéro du coffre. AMELIORER_ROBOT : a = 0 Boulon, 1 Costaud. */
    public enum Geste { PLAN_OBJET, PLAN_AUCUN, DECALER, TOURNER, IMPRIMER, ANNULER, REPRENDRE, RECUPERER, AMELIORER_ROBOT, AMELIORER_COFFRE, COFFRE, FILE_RETIRER, FILE_MONTER }

    public static final Type<ActionPayload> TYPE = new Type<>(RobotPrinterMod.id("action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC = CustomPacketPayload.codec(
        (p, b) -> { b.writeVarInt(p.menu); b.writeEnum(p.geste); b.writeInt(p.a); b.writeInt(p.b); b.writeInt(p.c); },
        b -> new ActionPayload(b.readVarInt(), b.readEnum(Geste.class), b.readInt(), b.readInt(), b.readInt()));

    @Override
    public Type<ActionPayload> type() {
        return TYPE;
    }
}
