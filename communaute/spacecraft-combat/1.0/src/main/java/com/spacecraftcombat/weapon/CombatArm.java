package com.spacecraftcombat.weapon;

import com.spacecraft.combat.Shooter;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Une arme fixe du catalogue : bloc de l'addon, ou arme native qui suit son profil rééquilibré. */
public interface CombatArm {
	WeaponCore combat$core();

	/** Faux pour une arme native laissée à SpaceCraft (profil rééquilibré coupé). */
	boolean combat$active();

	/** Coups disponibles, −1 pour une arme électrique. */
	int combat$rounds();

	/** Prélève une munition. Toujours vrai pour une arme électrique. */
	boolean combat$takeRound();

	/** Commande propre au bloc : barre, gâchette équipée, tir continu ou coup unique. */
	boolean combat$wants();

	/** Pilote qui tient la gâchette de ce bloc, ou null. */
	@Nullable ServerPlayer combat$pilot(GridContext context);

	/** Le coup unique demandé est parti ou impossible. */
	void combat$answered(boolean fired);

	Shooter combat$shooter(GridContext context, @Nullable ServerPlayer player);

	/** Sortie de l'empreinte dans l'axe du canon, en coordonnées de grille. */
	Vec3 combat$breech();

	/** Bouche dessinée, en coordonnées de grille. */
	Vec3 combat$muzzle();

	/** Axe unitaire du canon, en coordonnées de grille. */
	Vec3 combat$axis();

	default SEBlockEntity combat$block() {
		return (SEBlockEntity) this;
	}
}
