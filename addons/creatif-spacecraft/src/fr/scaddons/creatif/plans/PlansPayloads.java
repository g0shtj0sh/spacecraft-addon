package fr.scaddons.creatif.plans;

import fr.scaddons.creatif.Creatif;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Paquets de l'interface des plans (communs au client et au serveur).
 * <ul>
 *   <li>{@link Ouvrir} serveur -> client : ouvrir la bibliothèque (clic droit avec un Blueprint créatif vierge, sans vaisseau visé).</li>
 *   <li>{@link Nommer} serveur -> client : un vaisseau est visé, demander un nom avant de le capturer.</li>
 *   <li>{@link Capturer} client -> serveur : capturer ce vaisseau sous ce nom dans le plan en main.</li>
 *   <li>{@link Decharger} client -> serveur : rendre vierge le Blueprint créatif en main (bouton « Décharger », 0.7.1).</li>
 * </ul>
 * Le chargement d'un plan du PC dans le plan en main passe par le paquet d'envoi de SpaceCraft lui-même
 * (BlueprintUploadPayload), voir BlueprintTransferMixin.
 */
public final class PlansPayloads {
    private PlansPayloads() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Creatif.MOD_ID, path);
    }

    public record Ouvrir() implements CustomPacketPayload {
        public static final Type<Ouvrir> TYPE = new Type<>(id("plans_ouvrir"));
        public static final StreamCodec<ByteBuf, Ouvrir> CODEC = StreamCodec.unit(new Ouvrir());
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Nommer(int shipId, String suggestion) implements CustomPacketPayload {
        public static final Type<Nommer> TYPE = new Type<>(id("plans_nommer"));
        public static final StreamCodec<ByteBuf, Nommer> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Nommer::shipId, ByteBufCodecs.stringUtf8(64), Nommer::suggestion, Nommer::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record Capturer(int shipId, String name) implements CustomPacketPayload {
        public static final Type<Capturer> TYPE = new Type<>(id("plans_capturer"));
        public static final StreamCodec<ByteBuf, Capturer> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Capturer::shipId, ByteBufCodecs.stringUtf8(64), Capturer::name, Capturer::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** {@code plan} = le plan que le joueur voit à l'écran : si l'objet en main a changé entre-temps, rien ne se passe. */
    public record Decharger(UUID plan) implements CustomPacketPayload {
        public static final Type<Decharger> TYPE = new Type<>(id("plans_decharger"));
        public static final StreamCodec<ByteBuf, Decharger> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Decharger::plan, Decharger::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** CTRL + clic droit : {@code shipId} = le vaisseau que le joueur vise à l'écran (le serveur revérifie). */
    public record Supprimer(int shipId) implements CustomPacketPayload {
        public static final Type<Supprimer> TYPE = new Type<>(id("vaisseau_supprimer"));
        public static final StreamCodec<ByteBuf, Supprimer> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Supprimer::shipId, Supprimer::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /**
     * Maj + clic droit, plan vierge (0.9.4). Paquet à part : le serveur apprend l'état de Maj après le clic s'ils tombent dans le même tick,
     * il prendrait alors ce geste pour CTRL et sauterait la confirmation en vol.
     */
    public record SupprimerMaj(int shipId) implements CustomPacketPayload {
        public static final Type<SupprimerMaj> TYPE = new Type<>(id("vaisseau_supprimer_maj"));
        public static final StreamCodec<ByteBuf, SupprimerMaj> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SupprimerMaj::shipId, SupprimerMaj::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(Supprimer.TYPE, Supprimer.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(SupprimerMaj.TYPE, SupprimerMaj.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Decharger.TYPE, Decharger.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Ouvrir.TYPE, Ouvrir.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Nommer.TYPE, Nommer.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Capturer.TYPE, Capturer.CODEC);
    }
}
