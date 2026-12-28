package fr.spacedeco.neon;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** Ce qu'une enseigne écrit, et dans quel style. */
public record SignWords(String text, SignStyle style) {
	/** Une enseigne neuve : l'écran montre un mot d'exemple. */
	public static final SignWords NEW = new SignWords("", SignStyle.FUTURE);
	/** Signes au plus par bloc de large. Au-delà, même des I serrés ne tiendraient pas. */
	private static final int PER_BLOCK = 6;
	private static final int MOST = 3 * PER_BLOCK;
	static final StreamCodec<ByteBuf, SignWords> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(64), SignWords::text,
		ByteBufCodecs.VAR_INT, words -> words.style.ordinal(), (text, style) -> new SignWords(text, SignStyle.of(style)));

	/** Un texte venu d'une commande ou d'une vieille sauvegarde peut être trop long pour l'écran et pour l'envoi : on garde le début. */
	public SignWords {
		text = text.codePoints().filter(c -> !Character.isISOControl(c)).limit(MOST)
			.collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
	}

	public static int longest(NeonShape shape) {
		return shape.w * PER_BLOCK;
	}
}
