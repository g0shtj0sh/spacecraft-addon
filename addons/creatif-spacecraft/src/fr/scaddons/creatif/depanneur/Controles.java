package fr.scaddons.creatif.depanneur;

import java.util.List;

/** Toutes les familles, dans l'ordre où elles passent (les causes d'abord). */
public final class Controles {
	private Controles() {}
	public static final List<Controle> TOUS = List.of(new fr.scaddons.creatif.depanneur.familles.Mach(), new fr.scaddons.creatif.depanneur.familles.Elec(), new fr.scaddons.creatif.depanneur.familles.Air(), new fr.scaddons.creatif.depanneur.familles.H2(), new fr.scaddons.creatif.depanneur.familles.Pouss(), new fr.scaddons.creatif.depanneur.familles.Assem(), new fr.scaddons.creatif.depanneur.familles.Cmd(), new fr.scaddons.creatif.depanneur.familles.Prog(), new fr.scaddons.creatif.depanneur.familles.Def(), new fr.scaddons.creatif.depanneur.familles.Plan(), new fr.scaddons.creatif.depanneur.familles.Droit(), new fr.scaddons.creatif.depanneur.familles.Perf());
}
