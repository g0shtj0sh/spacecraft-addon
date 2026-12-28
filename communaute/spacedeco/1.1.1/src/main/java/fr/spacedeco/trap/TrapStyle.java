package fr.spacedeco.trap;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringRepresentable;

/** Les seize modèles de trappes. Tous marchent pareil : seuls le dessin, l'animation et le son changent. */
public enum TrapStyle implements StringRepresentable {
	LENS(true, 1.35F), IRIS(true, 1.25F), SHUTTER(true, 1.3F), VORTEX(true, 1.2F),
	HATCH(true, 0.7F), CONNING(true, 0.65F), BATHYSCAPHE(true, 0.75F), TORPEDO(true, 0.6F),
	AIRLOCK(false, 0.95F), CORNERS(false, 1.0F), FANGS(false, 0.9F), BLINDS(false, 1.15F),
	PORTHOLE(false, 1.0F), ARMORED(false, 0.7F), CROSS(false, 1.05F), NEON(false, 1.2F);

	public static final Codec<TrapStyle> CODEC = StringRepresentable.fromEnum(TrapStyle::values);

	/** Le passage est un cercle, sinon un carré. */
	public final boolean round;
	private final float pitch;

	TrapStyle(boolean round, float pitch) {
		this.round = round;
		this.pitch = pitch;
	}

	/** On voit à travers, même fermée. */
	public boolean glazed() {
		return this == BATHYSCAPHE || this == PORTHOLE;
	}

	/** Les grandes trappes ont un son plus grave. */
	float pitch(int size) {
		return pitch * (1.1F - size * 0.1F);
	}

	SoundEvent sound(boolean opening) {
		return ordinal() < 4 ? opening ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE
			: opening ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE;
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
