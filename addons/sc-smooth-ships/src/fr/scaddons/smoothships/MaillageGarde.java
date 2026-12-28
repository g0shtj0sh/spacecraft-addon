package fr.scaddons.smoothships;

/** Ajouté par mixin à chaque maillage de SpaceCraft : son tampon dans la carte graphique, s'il en a un. */
public interface MaillageGarde {
	Memoire.Tampon smoothships$tampon();
	void smoothships$tampon(Memoire.Tampon t);
	/** Rang d'ombrage de chaque face. */
	byte[] smoothships$rangs();
}
