package fr.spacebounty;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Ce que sait le traqueur : une zone, jamais la position exacte. radius = 0 : signal perdu. next : heure du monde du prochain relevé.
 * world : le monde de la cible, voir Worlds. height : sa hauteur dans l'espace, arrondie.
 */
public record Signal(int x, int z, int radius, long next, String world, int height) {
	public static final Signal LOST = new Signal(0, 0, 0, 0, "", 0);
	static final Codec<Signal> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("x").forGetter(Signal::x),
		Codec.INT.fieldOf("z").forGetter(Signal::z), Codec.INT.fieldOf("radius").forGetter(Signal::radius), Codec.LONG.optionalFieldOf("next", 0L).forGetter(Signal::next),
		Codec.STRING.optionalFieldOf("world", "").forGetter(Signal::world), Codec.INT.optionalFieldOf("height", 0).forGetter(Signal::height)).apply(i, Signal::new));
	static final StreamCodec<RegistryFriendlyByteBuf, Signal> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Signal::x,
		ByteBufCodecs.VAR_INT, Signal::z, ByteBufCodecs.VAR_INT, Signal::radius, ByteBufCodecs.VAR_LONG, Signal::next,
		ByteBufCodecs.STRING_UTF8, Signal::world, ByteBufCodecs.VAR_INT, Signal::height, Signal::new);
}
