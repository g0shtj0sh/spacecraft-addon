package fr.spacecraftsuit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Nom ou numéro écrit sur le scaphandre. Le texte est toujours nettoyé, d'où qu'il vienne. */
public record Marking(String text, boolean chest, boolean back, int color) {
	public static final int MAX_LENGTH = 10;
	public static final Marking NONE = new Marking("", true, true, 0xFFFFFF);
	public static final Codec<Marking> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("text").forGetter(Marking::text),
		Codec.BOOL.fieldOf("chest").forGetter(Marking::chest),
		Codec.BOOL.fieldOf("back").forGetter(Marking::back),
		Codec.INT.fieldOf("color").forGetter(Marking::color)
	).apply(i, Marking::new));

	public Marking {
		StringBuilder clean = new StringBuilder();
		text.codePoints()
			.filter(c -> c != '§' && (c == ' ' || Character.isLetterOrDigit(c) || c > ' ' && c < 127))
			.limit(MAX_LENGTH)
			.forEach(clean::appendCodePoint);
		text = clean.toString();
		color &= 0xFFFFFF;
	}

	public Marking withText(String value) {
		return new Marking(value, chest, back, color);
	}

	public Marking withPlaces(boolean onChest, boolean onBack) {
		return new Marking(text, onChest, onBack, color);
	}

	public Marking withColor(int value) {
		return new Marking(text, chest, back, value);
	}
}
