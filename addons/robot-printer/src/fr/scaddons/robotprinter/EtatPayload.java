package fr.scaddons.robotprinter;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;

/** Tout ce que l'interface affiche. Envoyé seulement au joueur qui l'a ouverte. */
public record EtatPayload(int menu, Phase phase, Optional<Component> raison, List<Robot> robots, int coffres, Optional<Plan> plan, int faits, int total,
                          List<Ligne> cout, List<Ligne> prixRobot, List<Ligne> prixCoffre, List<Ligne> reserve, List<Attente> file) implements CustomPacketPayload {
    public static final Type<EtatPayload> TYPE = new Type<>(RobotPrinterMod.id("etat"));
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<Robot>> ROBOTS = Robot.STREAM_CODEC.apply(ByteBufCodecs.list(Regles.ROBOTS_MAX));

    public record Plan(UUID id, String nom, int blocs, Vec3i taille, int quarts, BlockPos decalage) {
        static final StreamCodec<RegistryFriendlyByteBuf, Plan> CODEC = StreamCodec.of(
            (b, p) -> { b.writeUUID(p.id); b.writeUtf(p.nom, 128); b.writeVarInt(p.blocs); b.writeVarInt(p.taille.getX()); b.writeVarInt(p.taille.getY());
                b.writeVarInt(p.taille.getZ()); b.writeByte(p.quarts); b.writeBlockPos(p.decalage); },
            b -> new Plan(b.readUUID(), b.readUtf(128), b.readVarInt(), new Vec3i(b.readVarInt(), b.readVarInt(), b.readVarInt()), b.readByte(), b.readBlockPos()));
    }

    /** Un plan de la file. manque : nombre de composants différents qui manquent dans la station en ce moment, -1 si le plan est impossible. */
    public record Attente(String nom, int blocs, String par, int manque, int marque) {
        static final StreamCodec<io.netty.buffer.ByteBuf, List<Attente>> LISTE = StreamCodec.composite(ByteBufCodecs.stringUtf8(128), Attente::nom, ByteBufCodecs.VAR_INT, Attente::blocs,
            ByteBufCodecs.stringUtf8(64), Attente::par, ByteBufCodecs.VAR_INT, Attente::manque, ByteBufCodecs.INT, Attente::marque, Attente::new).apply(ByteBufCodecs.list(Regles.FILE_MAX));
    }

    /** Un composant : combien il en faut, combien le joueur en a ici (inventaire, coffres et réserve), dont combien dans la station. */
    public record Ligne(Item item, int besoin, int dispo, int station) {
        static final StreamCodec<RegistryFriendlyByteBuf, Ligne> CODEC = StreamCodec.composite(ByteBufCodecs.registry(Registries.ITEM), Ligne::item,
            ByteBufCodecs.VAR_INT, Ligne::besoin, ByteBufCodecs.VAR_INT, Ligne::dispo, ByteBufCodecs.VAR_INT, Ligne::station, Ligne::new);
        static final StreamCodec<RegistryFriendlyByteBuf, List<Ligne>> LISTE = CODEC.apply(ByteBufCodecs.list());

        static List<Ligne> de(Lot lot, Lot dispo, Lot station) {
            List<Ligne> l = new ArrayList<>();
            lot.compte().forEach((item, n) -> l.add(new Ligne(item, n, dispo.de(item), station.de(item))));
            return l;
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, EtatPayload> CODEC = CustomPacketPayload.codec(EtatPayload::ecrire, EtatPayload::lire);

    private void ecrire(RegistryFriendlyByteBuf b) {
        b.writeVarInt(menu);
        b.writeEnum(phase);
        ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.encode(b, raison);
        ROBOTS.encode(b, robots);
        b.writeVarInt(coffres);
        b.writeBoolean(plan.isPresent());
        plan.ifPresent(p -> Plan.CODEC.encode(b, p));
        b.writeVarInt(faits);
        b.writeVarInt(total);
        for (List<Ligne> l : List.of(cout, prixRobot, prixCoffre, reserve)) Ligne.LISTE.encode(b, l);
        Attente.LISTE.encode(b, file);
    }

    private static EtatPayload lire(RegistryFriendlyByteBuf b) {
        return new EtatPayload(b.readVarInt(), b.readEnum(Phase.class), ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC.decode(b), ROBOTS.decode(b), b.readVarInt(),
            b.readBoolean() ? Optional.of(Plan.CODEC.decode(b)) : Optional.empty(), b.readVarInt(), b.readVarInt(),
            Ligne.LISTE.decode(b), Ligne.LISTE.decode(b), Ligne.LISTE.decode(b), Ligne.LISTE.decode(b), Attente.LISTE.decode(b));
    }

    @Override
    public Type<EtatPayload> type() {
        return TYPE;
    }
}
