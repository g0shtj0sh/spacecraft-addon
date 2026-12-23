package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.gps.GpsNames;
import io.netty.buffer.ByteBuf;
import java.util.Locale;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Un robot de la station : son allure et son nom. Même prix et même vitesse pour tous ; la couleur est la même pour tous. */
public record Robot(Type type, String nom) {
    public static final int NOM_MAX = 16;

    public enum Type {
        BOULON, COSTAUD;

        static Type de(String nom) {
            for (Type t : values()) if (t.name().equalsIgnoreCase(nom)) return t;
            return BOULON;
        }

        static Type de(int i) {
            return i == 1 ? COSTAUD : BOULON;
        }

        public String cle() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public Robot {
        nom = GpsNames.sanitize(nom, NOM_MAX);
    }

    static final Codec<Robot> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.STRING.optionalFieldOf("type", "boulon").xmap(Type::de, Type::cle).forGetter(Robot::type),
        Codec.STRING.optionalFieldOf("nom", "").forGetter(Robot::nom)).apply(i, Robot::new));
    static final StreamCodec<ByteBuf, Robot> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, r -> r.type.ordinal(), ByteBufCodecs.stringUtf8(64), Robot::nom, (t, n) -> new Robot(Type.de(t), n));
}
