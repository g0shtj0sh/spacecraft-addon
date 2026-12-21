package fr.spacecraftsuit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import net.minecraft.network.chat.Component;

public record VisorLook(Type type, int color, int opacity) {
	public static final int MIN_OPACITY = 20;
	public static final int MAX_OPACITY = 90;
	public static final Codec<VisorLook> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("type").forGetter(v -> v.type.ordinal()),
		Codec.INT.fieldOf("color").forGetter(VisorLook::color),
		Codec.INT.fieldOf("opacity").forGetter(VisorLook::opacity)
	).apply(i, VisorLook::of));

	public VisorLook {
		color &= 0xFFFFFF;
		opacity = Math.clamp(opacity, MIN_OPACITY, MAX_OPACITY);
	}

	public static VisorLook of(int type, int color, int opacity) {
		return new VisorLook(type >= 0 && type < Type.ALL.length ? Type.ALL[type] : Type.CLEAR, color, opacity);
	}

	public VisorLook withType(Type value) {
		return new VisorLook(value, color, opacity);
	}

	public VisorLook withColor(int value) {
		return new VisorLook(type, value, opacity);
	}

	public VisorLook withOpacity(int value) {
		return new VisorLook(type, color, value);
	}

	public enum Type {
		/** On voit le visage. */
		CLEAR,
		/** Le visage est entièrement caché. */
		OPAQUE,
		/** Teinte et opacité au choix. */
		TINTED;

		public static final Type[] ALL = values();

		public Component title() {
			return Component.translatable("spacecraft_suit.visor." + name().toLowerCase(Locale.ROOT));
		}
	}
}
