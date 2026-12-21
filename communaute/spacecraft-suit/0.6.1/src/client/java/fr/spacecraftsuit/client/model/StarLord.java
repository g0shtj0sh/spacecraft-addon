package fr.spacecraftsuit.client.model;

import static fr.spacecraftsuit.client.model.Material.DETAIL;
import static fr.spacecraftsuit.client.model.Material.EYES;
import static fr.spacecraftsuit.client.model.Material.FABRIC;
import static fr.spacecraftsuit.client.model.Material.GLOW;
import static fr.spacecraftsuit.client.model.Material.MAIN;
import static fr.spacecraftsuit.client.model.Material.METAL;

/** Le casque de Star-Lord. Ouvert, il n'en reste que le petit boîtier derrière chaque oreille. */
final class StarLord {
	private StarLord() {
	}

	static void helmet(PieceBuilder b) {
		b.pair(METAL, -5.0F, -5.4F, 0.8F, 0.5F, 2.0F, 2.2F)
			.pair(GLOW, -5.1F, -4.8F, 1.4F, 0.3F, 0.8F, 1.0F);
		b.nano();
		// Calotte et crête
		b.box(MAIN, -4.8F, -9.5F, -4.9F, 9.6F, 1.0F, 10.0F)
			.box(MAIN, -3.5F, -10.2F, -5.4F, 7.0F, 0.9F, 9.4F)
			.box(MAIN, -2.0F, -10.7F, -5.6F, 4.0F, 0.7F, 8.0F)
			.pair(FABRIC, -2.35F, -10.35F, -5.5F, 0.3F, 0.5F, 8.6F)
			.tilt(-5.0F, -8.9F, 0, 0, 0, -45).box(MAIN, -5.9F, -9.3F, -4.7F, 1.8F, 0.8F, 9.8F)
			.tilt(5.0F, -8.9F, 0, 0, 0, 45).box(MAIN, 4.1F, -9.3F, -4.7F, 1.8F, 0.8F, 9.8F)
			.straight()
			// Côtés et nuque
			.pair(MAIN, -5.65F, -8.5F, -3.6F, 1.0F, 5.0F, 8.8F)
			.box(MAIN, -4.9F, -8.7F, 4.6F, 9.8F, 6.4F, 1.1F)
			.box(DETAIL, -4.7F, -2.5F, 4.65F, 9.4F, 2.8F, 0.8F)
			.pair(DETAIL, -5.55F, -3.6F, 3.0F, 0.9F, 3.6F, 2.4F)
			.pair(FABRIC, -5.5F, -3.6F, -3.8F, 0.9F, 3.8F, 7.0F)
			// Arceau autour de l'oreille
			.pair(MAIN, -6.3F, -6.4F, 0.2F, 0.8F, 1.2F, 4.2F)
			.pair(MAIN, -6.3F, -5.4F, 3.2F, 0.8F, 5.6F, 1.2F)
			.pair(MAIN, -6.0F, -5.3F, 0.4F, 0.5F, 2.2F, 2.9F);
		// Trois cartouches de chaque côté
		for (int i = 0; i < 3; i++) {
			float y = -3.3F + i * 1.15F;
			b.pair(MAIN, -6.15F, y, -3.2F + i * 0.3F, 0.9F, 0.85F, 4.0F)
				.pair(METAL, -6.25F, y + 0.1F, -1.7F + i * 0.3F, 0.9F, 0.65F, 1.0F);
		}
		// Arcade sourcilière, qui descend de chaque côté du visage
		b.box(MAIN, -4.9F, -8.9F, -6.5F, 9.8F, 1.3F, 2.2F)
			.box(MAIN, -1.6F, -8.6F, -6.9F, 3.2F, 1.0F, 0.8F)
			.tilt(-3.4F, -8.2F, -6.6F, 0, 0, 9).box(MAIN, -5.5F, -8.8F, -7.0F, 4.0F, 1.0F, 1.6F)
			.tilt(3.4F, -8.2F, -6.6F, 0, 0, -9).box(MAIN, 1.5F, -8.8F, -7.0F, 4.0F, 1.0F, 1.6F)
			.straight()
			.pair(MAIN, -5.8F, -8.4F, -6.2F, 1.1F, 5.2F, 3.0F)
			.tilt(-4.6F, -3.2F, -5.8F, 0, 0, -28).box(MAIN, -5.4F, -4.2F, -6.4F, 2.2F, 1.2F, 1.4F)
			.tilt(4.6F, -3.2F, -5.8F, 0, 0, 28).box(MAIN, 3.2F, -4.2F, -6.4F, 2.2F, 1.2F, 1.4F)
			.straight()
			// Plaque de visage couleur bronze
			.box(DETAIL, -4.8F, -7.8F, -5.5F, 9.6F, 5.0F, 1.0F)
			.pair(DETAIL, -4.7F, -2.9F, -5.3F, 2.0F, 3.0F, 0.9F)
			.box(FABRIC, -2.9F, -2.9F, -5.2F, 5.8F, 3.2F, 0.8F);
		// Yeux
		for (int side = -1; side <= 1; side += 2) {
			b.disc(MAIN, side * 2.45F, -5.8F, -6.5F, 1.85F, 1.4F)
				.disc(METAL, side * 2.45F, -5.8F, -6.62F, 1.55F, 0.5F)
				.disc(FABRIC, side * 2.45F, -5.8F, -6.74F, 1.42F, 0.5F)
				.disc(EYES, side * 2.45F, -5.8F, -6.86F, 1.15F, 0.4F);
		}
		// Museau à ouïes, bordé d'argent
		b.box(METAL, -1.3F, -4.7F, -7.0F, 2.6F, 0.6F, 1.8F)
			.tilt(-1.7F, -3.6F, -6.4F, 0, 0, 24).box(METAL, -2.0F, -4.9F, -6.9F, 0.6F, 3.0F, 1.8F)
			.tilt(1.7F, -3.6F, -6.4F, 0, 0, -24).box(METAL, 1.4F, -4.9F, -6.9F, 0.6F, 3.0F, 1.8F)
			.straight()
			.box(FABRIC, -1.4F, -4.3F, -7.1F, 2.8F, 1.3F, 1.9F)
			.box(FABRIC, -2.1F, -3.1F, -7.2F, 4.2F, 2.1F, 2.0F)
			.pair(METAL, -2.45F, -2.5F, -7.0F, 0.4F, 2.4F, 1.6F);
		for (int i = 0; i < 4; i++) {
			float half = 1.2F + Math.min(i, 2) * 0.3F;
			b.box(MAIN, -half, -4.0F + i * 0.75F, -7.4F, half * 2, 0.4F, 0.5F);
		}
		b.box(METAL, -1.5F, -1.1F, -7.6F, 3.0F, 1.7F, 2.2F)
			.box(METAL, -0.7F, -1.4F, -7.9F, 1.4F, 1.4F, 0.6F)
			.pair(METAL, -2.6F, -0.3F, -7.0F, 1.3F, 0.5F, 0.6F);
		// Deux filtres dirigés vers l'avant, et leurs tuyaux
		for (int side = -1; side <= 1; side += 2) {
			b.disc(MAIN, side * 3.5F, -0.5F, -7.0F, 1.4F, 2.9F)
				.disc(METAL, side * 3.5F, -0.5F, -7.4F, 1.5F, 0.6F)
				.disc(FABRIC, side * 3.5F, -0.5F, -7.52F, 1.1F, 0.3F)
				.disc(METAL, side * 3.5F, -0.5F, -4.4F, 1.15F, 0.6F);
		}
		b.pair(METAL, -5.9F, -0.4F, -4.4F, 2.4F, 0.6F, 0.6F)
			.pair(METAL, -6.0F, -0.4F, -4.4F, 0.6F, 0.6F, 7.6F);
	}
}
