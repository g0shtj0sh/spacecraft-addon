package fr.spacedeco.trap;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** Où en sont les panneaux : fermés (étanches), en route (on ne passe pas encore), ouverts. */
public enum TrapPanel implements StringRepresentable {
	CLOSED, MOVING, OPEN;

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
