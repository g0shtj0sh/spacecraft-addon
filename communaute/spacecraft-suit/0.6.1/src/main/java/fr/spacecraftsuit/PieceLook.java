package fr.spacecraftsuit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Une pièce : le modèle choisi, ses deux couleurs (0xRRGGBB) et sa finition. */
public record PieceLook(int choice, int main, int detail, Finish finish) {
	public static final Codec<PieceLook> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.fieldOf("choice").forGetter(PieceLook::choice),
		Codec.INT.fieldOf("main").forGetter(PieceLook::main),
		Codec.INT.fieldOf("detail").forGetter(PieceLook::detail),
		Codec.INT.optionalFieldOf("finish", 0).forGetter(p -> p.finish.ordinal())
	).apply(i, (choice, main, detail, finish) -> new PieceLook(choice, main, detail, Finish.of(finish))));

	public PieceLook {
		main &= 0xFFFFFF;
		detail &= 0xFFFFFF;
	}

	PieceLook validFor(SuitSlot slot) {
		return choice >= 0 && choice < slot.choices() ? this : withChoice(0);
	}

	public PieceLook withChoice(int value) {
		return new PieceLook(value, main, detail, finish);
	}

	public PieceLook withMain(int color) {
		return new PieceLook(choice, color, detail, finish);
	}

	public PieceLook withDetail(int color) {
		return new PieceLook(choice, main, color, finish);
	}

	public PieceLook withFinish(Finish value) {
		return new PieceLook(choice, main, detail, value);
	}

	/** Même modèle, mais la peinture d'une autre pièce. */
	public PieceLook paintedLike(PieceLook other) {
		return new PieceLook(choice, other.main, other.detail, other.finish);
	}
}
