package fr.scaddons.creatif.depanneur;

import net.minecraft.network.chat.Component;

/** Les 12 familles, dans l'ordre du menu (cet ordre voyage dans les paquets). */
public enum Famille {
	AIR, ELEC, H2, POUSS, ASSEM, MACH, CMD, PROG, DEF, PLAN, DROIT, PERF;
	public Component nom() { return Textes.t("famille." + name().toLowerCase(java.util.Locale.ROOT)); }
}
