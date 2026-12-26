package com.spacecraftmobs;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Réserve d'un inhibiteur, posé au sol ({@link InhibitorBlockEntity}) ou à bord (compat/Inhibitors). Un cristal d'olivine protège une minute ;
 * éteint, le temps entamé est gardé.
 */
public interface InhibitorTank {
	/** Durée d'un cristal, en ticks. */
	int MINUTE = 1200;
	/** 64 minutes à la fois, cristal entamé compris. */
	int MAX = 64;

	/** Cristaux en réserve. */
	int fuel();

	/** Ticks restants du cristal entamé. */
	int burn();

	void store(int fuel, int burn);

	boolean lit();

	void light(boolean on);

	/** Faux tant qu'il n'est pas soudé en entier. */
	boolean working();

	Level level();

	Vec3 at();

	default int room() {
		return MAX - (burn() > 0 ? 1 : 0);
	}

	default int seconds() {
		return fuel() * MINUTE / 20 + (burn() + 19) / 20;
	}

	/** Allume ou éteint ; sans olivine, il reste éteint. */
	default void toggle() {
		if (lit())
			light(false);
		else if (working() && refill())
			light(true);
		else
			return;

		Inhibitor.sound(level(), at(), lit());
	}

	/** À chaque tick, allumé ou non. */
	default void burnTick() {
		if (!lit())
			return;

		if (burn() > 0)
			store(fuel(), burn() - 1);

		if (!working() || !refill()) {
			light(false);
			Inhibitor.sound(level(), at(), false);
		}
	}

	/** Entame un cristal si le précédent est fini. @return faux s'il n'y a plus rien */
	private boolean refill() {
		if (burn() > 0)
			return true;

		if (fuel() <= 0)
			return false;

		store(fuel() - 1, MINUTE);
		return true;
	}
}
