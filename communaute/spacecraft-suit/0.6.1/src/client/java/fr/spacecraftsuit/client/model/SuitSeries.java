package fr.spacecraftsuit.client.model;

import static fr.spacecraftsuit.client.model.Material.DETAIL;
import static fr.spacecraftsuit.client.model.Material.FABRIC;
import static fr.spacecraftsuit.client.model.Material.GLASS;
import static fr.spacecraftsuit.client.model.Material.GLOW;
import static fr.spacecraftsuit.client.model.Material.MAIN;
import static fr.spacecraftsuit.client.model.Material.METAL;

/**
 * Les séries arrivées avec la 0.3, dans le même ordre pour chaque partie du corps :
 * Voyageur, Lunaire, Ingénieur, Sentinelle, Cyber, Colosse, Nomade, Spectre.
 */
final class SuitSeries {
	static final int COUNT = 8;

	private SuitSeries() {
	}

	// --- Casques ronds ---

	/** Coque arrondie : tout sauf la face, avec les arêtes rabattues. */
	private static PieceBuilder shell(PieceBuilder b, Material material) {
		return b.box(material, -4.3F, -10.0F, -4.9F, 8.6F, 1.0F, 10.0F)
			.box(material, -3.2F, -10.5F, -3.6F, 6.4F, 0.7F, 7.4F)
			.tilt(-5.1F, -9.0F, 0, 0, 0, -45).box(material, -6.2F, -9.4F, -4.7F, 2.2F, 0.8F, 9.8F)
			.tilt(5.1F, -9.0F, 0, 0, 0, 45).box(material, 4.0F, -9.4F, -4.7F, 2.2F, 0.8F, 9.8F)
			.tilt(0, -9.0F, 5.3F, -45, 0, 0).box(material, -4.4F, -9.4F, 4.2F, 8.8F, 0.8F, 2.2F)
			.tilt(-5.1F, 0, 5.2F, 0, -45, 0).box(material, -6.2F, -8.4F, 4.8F, 2.2F, 8.4F, 0.8F)
			.tilt(5.1F, 0, 5.2F, 0, 45, 0).box(material, 4.0F, -8.4F, 4.8F, 2.2F, 8.4F, 0.8F)
			.straight()
			.pair(material, -5.9F, -8.3F, -1.8F, 1.0F, 8.3F, 6.4F)
			.box(material, -4.4F, -8.3F, 5.2F, 8.8F, 8.3F, 0.9F);
	}

	/** Bandeau à trois pans devant le visage ; y et h donnent sa hauteur. */
	private static PieceBuilder band(PieceBuilder b, Material material, float y, float h, float out) {
		return b.box(material, -3.85F, y, -6.4F - out, 7.7F, h, 0.4F + out)
			.tilt(-4.75F, 0, -5.25F, 0, 45, 0).box(material, -6.4F, y, -5.45F - out, 3.3F, h, 0.4F + out)
			.tilt(4.75F, 0, -5.25F, 0, -45, 0).box(material, 3.1F, y, -5.45F - out, 3.3F, h, 0.4F + out)
			.straight()
			.pair(material, -6.15F - out * 0.6F, y, -4.35F, 0.4F + out * 0.6F, h, 3.15F);
	}

	private static PieceBuilder collar(PieceBuilder b, Material material) {
		return b.box(material, -4.9F, -0.2F, -4.9F, 9.8F, 1.0F, 10.4F);
	}

	static void helmet(PieceBuilder b, int series) {
		switch (series) {
			case 0 -> { // Voyageur : casque de pilote à bandes, écouteurs et deux antennes
				collar(shell(b, MAIN), FABRIC)
					.pair(DETAIL, -2.3F, -10.75F, -3.8F, 1.6F, 0.5F, 7.8F)
					.pair(DETAIL, -2.3F, -8.4F, 5.9F, 1.6F, 7.6F, 0.4F)
					.pair(MAIN, -7.0F, -6.6F, -1.2F, 1.2F, 3.8F, 3.8F)
					.pair(METAL, -7.4F, -5.8F, -0.4F, 0.5F, 2.2F, 2.2F)
					.pair(DETAIL, -7.1F, -8.4F, 0.4F, 0.7F, 1.9F, 0.7F)
					.pair(METAL, -6.95F, -14.4F, 0.55F, 0.4F, 6.1F, 0.4F);
				b.moving();
				band(b, GLASS, -7.6F, 5.4F, 0);
				band(b, MAIN, -8.7F, 1.2F, 0.4F);
				band(b, MAIN, -2.3F, 2.3F, 0.5F)
					.box(DETAIL, -2.6F, -1.7F, -7.15F, 5.2F, 0.7F, 0.4F)
					.pair(DETAIL, -2.3F, -8.9F, -7.0F, 1.6F, 1.0F, 0.5F)
					.box(FABRIC, -1.2F, -0.9F, -7.1F, 2.4F, 0.6F, 0.3F);
			}
			case 1 -> { // Lunaire : capuche de toile, grande visière dorée
				shell(b, MAIN)
					.box(METAL, -5.3F, -0.1F, -5.3F, 10.6F, 0.9F, 10.8F)
					.pair(MAIN, -6.7F, -7.4F, -2.2F, 1.0F, 5.6F, 4.4F)
					.pair(DETAIL, -6.95F, -5.6F, -1.0F, 0.4F, 2.0F, 2.0F)
					.box(MAIN, -4.8F, -2.6F, 5.4F, 9.6F, 3.4F, 1.4F)
					.box(FABRIC, -4.5F, -5.4F, 5.9F, 9.0F, 0.4F, 0.4F);
				b.moving();
				band(b, GLASS, -8.2F, 7.4F, 0.1F);
				band(b, MAIN, -9.6F, 1.5F, 0.6F);
				band(b, METAL, -0.9F, 0.7F, 0.4F)
					.pair(MAIN, -6.75F, -8.2F, -4.0F, 0.6F, 7.4F, 2.3F)
					.box(DETAIL, -1.4F, -9.8F, -7.3F, 2.8F, 0.8F, 0.4F);
			}
			case 2 -> { // Ingénieur : sphère sombre, cadre de métal, feux latéraux
				shell(b, MAIN)
					.box(FABRIC, -5.4F, -0.7F, -5.2F, 10.8F, 1.6F, 11.0F)
					.pair(METAL, -7.0F, -7.4F, -2.9F, 1.2F, 3.4F, 3.0F)
					.pair(GLOW, -6.8F, -7.0F, -3.05F, 0.8F, 0.8F, 0.3F)
					.pair(GLOW, -6.8F, -5.6F, -3.05F, 0.8F, 0.8F, 0.3F)
					.box(DETAIL, -1.5F, -7.0F, 6.0F, 3.0F, 1.6F, 0.3F)
					.pair(METAL, -6.2F, -3.4F, 1.6F, 0.4F, 1.6F, 2.2F);
				b.moving();
				band(b, GLASS, -7.7F, 5.7F, 0);
				band(b, METAL, -8.6F, 1.0F, 0.6F);
				band(b, METAL, -2.2F, 0.9F, 0.6F);
				band(b, MAIN, -1.3F, 1.2F, 0.3F)
					.pair(METAL, -6.5F, -8.2F, -3.6F, 0.5F, 6.8F, 0.8F)
					.box(FABRIC, -1.6F, -1.5F, -7.2F, 3.2F, 1.2F, 0.5F)
					.box(DETAIL, -0.4F, -8.5F, -7.15F, 0.8F, 0.6F, 0.3F);
			}
			case 3 -> { // Sentinelle : casque de combat à crête et respirateurs
				collar(shell(b, MAIN), FABRIC)
					.box(MAIN, -1.4F, -11.0F, -4.6F, 2.8F, 0.8F, 9.6F)
					.box(DETAIL, -0.5F, -11.2F, -4.8F, 1.0F, 0.6F, 7.0F)
					.pair(MAIN, -6.6F, -6.8F, -1.6F, 0.9F, 4.6F, 4.6F)
					.pair(METAL, -6.95F, -5.6F, -0.4F, 0.5F, 2.2F, 2.2F)
					.pair(DETAIL, -6.75F, -7.4F, -1.2F, 0.6F, 0.6F, 4.0F)
					.box(METAL, -2.2F, -4.6F, 5.9F, 4.4F, 2.6F, 0.5F)
					.box(GLOW, -1.3F, -4.0F, 6.2F, 2.6F, 0.6F, 0.4F);
				b.moving();
				band(b, GLASS, -7.4F, 4.2F, 0);
				band(b, MAIN, -8.9F, 1.6F, 0.7F);
				band(b, MAIN, -3.3F, 1.0F, 0.3F)
					.box(MAIN, -2.7F, -2.8F, -7.3F, 5.4F, 3.0F, 1.6F)
					.pair(METAL, -4.4F, -2.4F, -7.2F, 1.8F, 1.8F, 1.8F)
					.pair(FABRIC, -4.0F, -2.0F, -7.35F, 1.0F, 1.0F, 0.3F)
					.box(DETAIL, -1.6F, -9.1F, -7.4F, 3.2F, 0.7F, 0.4F)
					.box(FABRIC, -1.4F, -1.6F, -7.45F, 2.8F, 0.9F, 0.3F);
			}
			case 4 -> { // Cyber : casque effilé à deux ailerons
				collar(shell(b, MAIN), FABRIC)
					.tilt(-3.9F, -10.0F, 0.5F, 18, 0, -22).box(MAIN, -4.9F, -13.2F, -1.2F, 1.4F, 3.8F, 4.2F)
					.box(DETAIL, -5.05F, -12.4F, -0.4F, 0.4F, 2.4F, 2.6F)
					.tilt(3.9F, -10.0F, 0.5F, 18, 0, 22).box(MAIN, 3.5F, -13.2F, -1.2F, 1.4F, 3.8F, 4.2F)
					.box(DETAIL, 4.65F, -12.4F, -0.4F, 0.4F, 2.4F, 2.6F)
					.straight()
					.pair(DETAIL, -6.6F, -6.4F, -1.0F, 0.9F, 3.4F, 3.4F)
					.pair(GLOW, -6.75F, -5.5F, -0.1F, 0.4F, 1.6F, 1.6F)
					.box(DETAIL, -0.6F, -10.7F, -4.2F, 1.2F, 0.5F, 8.8F);
				b.moving();
				band(b, GLASS, -7.8F, 4.8F, 0);
				band(b, MAIN, -8.7F, 1.0F, 0.3F);
				band(b, FABRIC, -3.1F, 0.8F, 0.1F);
				band(b, MAIN, -2.4F, 2.2F, 0.2F)
					.box(MAIN, -1.9F, -2.6F, -7.6F, 3.8F, 2.8F, 1.2F)
					.pair(GLOW, -3.6F, -1.5F, -6.85F, 1.3F, 0.4F, 0.3F);
			}
			case 5 -> { // Colosse : dôme rayé et grille
				collar(shell(b, MAIN), METAL)
					.box(MAIN, -2.6F, -11.0F, -3.2F, 5.2F, 0.7F, 6.6F)
					.box(DETAIL, -0.7F, -11.2F, -3.6F, 1.4F, 0.5F, 7.4F)
					.pair(DETAIL, -3.6F, -10.8F, -4.4F, 1.3F, 0.5F, 8.8F)
					.box(DETAIL, -0.7F, -8.6F, 5.9F, 1.4F, 7.6F, 0.4F)
					.pair(DETAIL, -3.6F, -8.6F, 5.9F, 1.3F, 7.6F, 0.4F)
					.pair(METAL, -6.7F, -6.0F, -1.2F, 1.0F, 4.2F, 4.0F);
				b.moving();
				band(b, GLASS, -6.0F, 2.8F, 0);
				band(b, MAIN, -9.0F, 3.1F, 0.4F);
				band(b, MAIN, -3.3F, 3.3F, 0.5F)
					.box(DETAIL, -0.7F, -9.1F, -7.0F, 1.4F, 3.0F, 0.4F)
					.pair(DETAIL, -3.5F, -9.1F, -7.0F, 1.3F, 3.0F, 0.4F)
					.box(METAL, -2.4F, -2.5F, -7.1F, 4.8F, 0.4F, 0.4F)
					.box(METAL, -2.4F, -1.7F, -7.1F, 4.8F, 0.4F, 0.4F)
					.box(METAL, -2.4F, -0.9F, -7.1F, 4.8F, 0.4F, 0.4F);
			}
			case 6 -> { // Nomade : casque de désert et chèche enroulé
				shell(b, MAIN)
					.box(DETAIL, -5.9F, -1.6F, -6.0F, 11.8F, 2.0F, 12.0F)
					.box(DETAIL, -5.3F, 0.1F, -5.4F, 10.6F, 1.1F, 11.2F)
					.tilt(0, -0.6F, 0, 0, 0, 7).box(DETAIL, -6.3F, -1.3F, -6.4F, 12.6F, 1.2F, 12.6F)
					.straight()
					.pair(METAL, -6.6F, -6.6F, -1.0F, 0.9F, 3.0F, 3.0F)
					.box(METAL, 5.4F, -13.0F, 2.0F, 0.35F, 5.0F, 0.35F)
					.box(DETAIL, -2.6F, -10.7F, -2.4F, 5.2F, 0.5F, 1.4F);
				b.moving();
				band(b, GLASS, -7.6F, 4.0F, 0);
				band(b, MAIN, -8.8F, 1.3F, 0.6F);
				band(b, FABRIC, -3.7F, 2.2F, 0.1F)
					.pair(GLOW, -3.0F, -6.3F, -6.0F, 1.9F, 0.8F, 0.25F)
					.box(METAL, -1.3F, -3.6F, -7.0F, 2.6F, 1.8F, 0.7F);
			}
			case 7 -> { // Spectre : grande capuche et masque lisse
				b.box(MAIN, -4.6F, -10.4F, -6.2F, 9.2F, 0.8F, 11.6F)
					.tilt(-5.5F, -9.3F, 0, 0, 0, -45).box(MAIN, -6.7F, -9.7F, -6.4F, 2.4F, 0.8F, 12.0F)
					.tilt(5.5F, -9.3F, 0, 0, 0, 45).box(MAIN, 4.3F, -9.7F, -6.4F, 2.4F, 0.8F, 12.0F)
					.tilt(0, -9.0F, 5.6F, -38, 0, 0).box(MAIN, -4.8F, -9.6F, 4.4F, 9.6F, 0.8F, 3.4F)
					.straight()
					.pair(MAIN, -6.5F, -8.6F, -5.8F, 0.8F, 10.0F, 11.6F)
					.box(MAIN, -5.8F, -8.0F, 5.3F, 11.6F, 9.6F, 0.9F)
					.pair(DETAIL, -6.65F, -8.4F, -6.2F, 1.0F, 9.8F, 0.6F)
					.box(DETAIL, -4.4F, -10.55F, -6.6F, 8.8F, 0.9F, 0.6F)
					.box(FABRIC, -5.6F, 0.4F, -5.0F, 11.2F, 1.0F, 10.4F)
					.pair(METAL, -5.6F, -8.4F, -3.4F, 0.7F, 8.2F, 5.0F);
				b.moving()
					.box(GLASS, -4.6F, -7.8F, -5.4F, 9.2F, 4.4F, 0.3F)
					.pair(GLASS, -5.0F, -7.8F, -5.2F, 0.3F, 4.4F, 1.6F)
					.box(METAL, -5.0F, -8.7F, -5.6F, 10.0F, 1.0F, 1.0F)
					.box(METAL, -5.0F, -3.5F, -5.6F, 10.0F, 3.6F, 0.9F)
					.box(METAL, -2.0F, -3.7F, -6.2F, 4.0F, 3.6F, 0.8F)
					.pair(FABRIC, -4.0F, -2.2F, -5.8F, 1.4F, 1.4F, 0.4F)
					.box(GLOW, -0.3F, -8.4F, -5.8F, 0.6F, 0.6F, 0.3F);
			}
		}
	}

	// --- Torses ---

	static void torso(PieceBuilder b, int series) {
		switch (series) {
			case 0 -> { // Voyageur : combinaison matelassée, harnais et disque lumineux
				b.box(MAIN, -4.35F, -0.3F, -2.6F, 8.7F, 10.4F, 5.2F)
					.box(FABRIC, -4.4F, 6.5F, -2.65F, 8.8F, 0.3F, 5.3F)
					.box(MAIN, -4.3F, 11.0F, -2.55F, 8.6F, 1.3F, 5.1F)
					.box(DETAIL, -4.5F, 9.8F, -2.8F, 9.0F, 1.4F, 5.6F)
					.box(METAL, -1.2F, 9.7F, -3.1F, 2.4F, 1.6F, 0.5F)
					.pair(METAL, -3.3F, 9.7F, -3.0F, 0.6F, 1.6F, 0.4F)
					.pair(DETAIL, -3.7F, -0.5F, -2.95F, 1.5F, 2.6F, 5.9F)
					.box(DETAIL, -3.5F, 1.8F, -3.3F, 7.0F, 3.6F, 1.0F)
					.box(DETAIL, -2.3F, 5.2F, -3.25F, 4.6F, 1.0F, 0.9F)
					.disc(METAL, 0, 3.7F, -3.9F, 1.9F, 0.9F)
					.disc(FABRIC, 0, 3.7F, -4.1F, 1.45F, 0.4F)
					.disc(GLOW, 0, 3.7F, -4.25F, 0.95F, 0.3F)
					.pair(METAL, -3.4F, 1.4F, -3.55F, 0.9F, 0.9F, 0.5F)
					.tilt(-3.0F, 5.4F, -3.2F, 0, 0, -28).box(FABRIC, -4.9F, 5.0F, -3.5F, 3.6F, 0.6F, 0.6F).straight()
					.box(FABRIC, -3.4F, -0.8F, -3.0F, 6.8F, 0.9F, 6.0F);
			}
			case 1 -> { // Lunaire : toile épaisse, boîtier et tuyaux
				b.box(MAIN, -4.6F, -0.3F, -2.9F, 9.2F, 12.5F, 5.8F)
					.box(FABRIC, -4.65F, 6.4F, -2.95F, 9.3F, 0.3F, 5.9F)
					.box(METAL, -2.2F, 1.0F, -4.4F, 4.4F, 2.6F, 1.8F)
					.box(FABRIC, -1.7F, 1.3F, -4.55F, 1.6F, 0.8F, 0.3F)
					.box(GLOW, 0.5F, 1.4F, -4.55F, 1.0F, 0.5F, 0.3F)
					.pair(METAL, -1.8F, 0.4F, -4.0F, 0.8F, 0.8F, 1.0F)
					.pair(DETAIL, -3.2F, 4.2F, -3.6F, 1.1F, 1.1F, 0.9F)
					.pair(DETAIL, -3.2F, 5.7F, -3.6F, 1.1F, 1.1F, 0.9F)
					.tilt(-3.4F, 3.0F, -3.4F, 0, 0, 24).box(FABRIC, -4.0F, 0.6F, -3.9F, 0.9F, 5.6F, 0.9F)
					.tilt(3.4F, 3.0F, -3.4F, 0, 0, -24).box(FABRIC, 3.1F, 0.6F, -3.9F, 0.9F, 5.6F, 0.9F)
					.straight()
					.box(DETAIL, -0.3F, 3.8F, -3.05F, 0.6F, 2.6F, 0.3F)
					.pair(METAL, -3.4F, 10.0F, -3.1F, 1.2F, 0.8F, 0.4F)
					.box(METAL, -3.8F, -0.9F, -3.4F, 7.6F, 1.0F, 6.8F);
			}
			case 2 -> { // Ingénieur : harnais et module octogonal
				b.box(MAIN, -4.3F, -0.3F, -2.5F, 8.6F, 12.5F, 5.0F)
					.box(FABRIC, -2.9F, 0.2F, -3.1F, 5.8F, 6.4F, 0.9F)
					.pair(FABRIC, -4.0F, -0.6F, -2.9F, 1.7F, 6.0F, 5.8F)
					.pair(DETAIL, -3.6F, 0.9F, -3.05F, 0.9F, 0.5F, 0.4F)
					.box(METAL, -1.7F, 0.1F, -3.5F, 3.4F, 1.2F, 0.6F)
					.disc(METAL, 0, 3.9F, -4.1F, 2.5F, 1.2F)
					.disc(FABRIC, 0, 3.9F, -4.25F, 1.5F, 0.4F)
					.disc(GLOW, 0, 3.9F, -4.35F, 0.6F, 0.3F)
					.pair(FABRIC, -2.3F, 3.2F, -4.3F, 0.5F, 0.5F, 0.3F)
					.pair(FABRIC, -2.3F, 4.1F, -4.3F, 0.5F, 0.5F, 0.3F)
					.box(FABRIC, -4.6F, 9.2F, -2.9F, 9.2F, 2.0F, 5.8F)
					.pair(FABRIC, -4.6F, 9.0F, -3.7F, 2.4F, 2.4F, 1.0F)
					.pair(METAL, -4.0F, 9.4F, -3.8F, 1.2F, 0.4F, 0.3F)
					.box(METAL, -0.9F, 9.3F, -3.2F, 1.8F, 1.8F, 0.4F)
					.pair(DETAIL, -1.9F, 10.0F, -3.1F, 0.7F, 0.4F, 0.4F)
					.box(FABRIC, -3.6F, -0.9F, -3.2F, 7.2F, 1.0F, 6.4F);
			}
			case 3 -> { // Sentinelle : armure articulée et ailes dorées
				b.box(FABRIC, -4.25F, -0.2F, -2.4F, 8.5F, 12.4F, 4.8F)
					.box(MAIN, -4.7F, -0.4F, -3.3F, 9.4F, 4.8F, 6.3F)
					.pair(MAIN, -4.3F, 0.4F, -3.9F, 3.9F, 3.6F, 0.9F)
					.tilt(0, 2.4F, 0, 0, 0, 16).box(DETAIL, -3.9F, 1.5F, -4.1F, 3.3F, 0.7F, 0.4F).box(DETAIL, -3.4F, 2.5F, -4.1F, 2.6F, 0.5F, 0.4F)
					.tilt(0, 2.4F, 0, 0, 0, -16).box(DETAIL, 0.6F, 1.5F, -4.1F, 3.3F, 0.7F, 0.4F).box(DETAIL, 0.8F, 2.5F, -4.1F, 2.6F, 0.5F, 0.4F)
					.tilt(0, 2.8F, 0, 0, 0, 45).box(METAL, -0.9F, 1.9F, -4.3F, 1.8F, 1.8F, 0.6F).box(GLOW, -0.5F, 2.3F, -4.45F, 1.0F, 1.0F, 0.3F)
					.straight()
					.box(MAIN, -3.9F, 4.6F, -3.1F, 7.8F, 2.2F, 5.8F)
					.box(METAL, -3.2F, 6.9F, -2.9F, 6.4F, 1.8F, 5.4F)
					.box(DETAIL, -4.5F, 9.4F, -2.8F, 9.0F, 1.0F, 5.6F)
					.box(MAIN, -1.9F, 9.2F, -3.3F, 3.8F, 3.0F, 0.9F)
					.pair(MAIN, -4.7F, 10.2F, -2.5F, 1.4F, 2.0F, 5.0F)
					.box(FABRIC, -3.5F, -1.0F, -3.1F, 7.0F, 0.9F, 6.2F);
			}
			case 4 -> { // Cyber : seconde peau et harnais fin
				b.box(FABRIC, -4.2F, -0.3F, -2.35F, 8.4F, 12.5F, 4.7F)
					.pair(MAIN, -4.4F, -0.5F, -2.8F, 2.0F, 2.2F, 5.6F)
					.tilt(-2.6F, 2.2F, -2.9F, 0, 0, -32).box(MAIN, -3.4F, 0.6F, -3.2F, 1.5F, 4.0F, 0.8F)
					.tilt(2.6F, 2.2F, -2.9F, 0, 0, 32).box(MAIN, 1.9F, 0.6F, -3.2F, 1.5F, 4.0F, 0.8F)
					.straight()
					.disc(MAIN, 0, 4.0F, -3.5F, 2.0F, 1.0F)
					.disc(METAL, 0, 4.0F, -3.7F, 1.5F, 0.4F)
					.disc(GLOW, 0, 4.0F, -3.85F, 1.0F, 0.3F)
					.box(FABRIC, -0.35F, 3.65F, -3.95F, 0.7F, 0.7F, 0.3F)
					.pair(DETAIL, -4.3F, 5.2F, -2.5F, 0.9F, 3.8F, 5.0F)
					.pair(GLOW, -4.4F, 6.0F, -1.2F, 0.3F, 1.8F, 0.4F)
					.box(MAIN, -4.4F, 9.6F, -2.6F, 8.8F, 1.1F, 5.2F)
					.box(DETAIL, -1.3F, 9.4F, -2.9F, 2.6F, 1.5F, 0.5F)
					.box(FABRIC, -3.3F, -0.8F, -2.9F, 6.6F, 0.8F, 5.8F);
			}
			case 5 -> { // Colosse : buste énorme et œil décentré
				b.box(FABRIC, -4.25F, -0.2F, -2.4F, 8.5F, 12.4F, 4.8F)
					.box(MAIN, -5.2F, -0.6F, -3.9F, 10.4F, 5.8F, 7.4F)
					.box(MAIN, -4.4F, -1.2F, -3.2F, 8.8F, 0.8F, 6.2F)
					.box(DETAIL, -5.3F, 4.2F, -4.0F, 10.6F, 0.7F, 7.6F)
					.disc(METAL, 1.6F, 2.0F, -4.7F, 1.8F, 1.1F)
					.disc(FABRIC, 1.6F, 2.0F, -4.85F, 1.3F, 0.4F)
					.disc(GLOW, 1.6F, 2.0F, -4.95F, 0.8F, 0.3F)
					.box(METAL, -3.9F, 0.7F, -4.2F, 2.6F, 0.4F, 0.5F)
					.box(METAL, -3.9F, 1.6F, -4.2F, 2.6F, 0.4F, 0.5F)
					.box(METAL, -3.9F, 2.5F, -4.2F, 2.6F, 0.4F, 0.5F)
					.pair(METAL, -3.6F, 5.2F, -2.9F, 1.2F, 4.4F, 1.2F)
					.box(FABRIC, -2.2F, 5.3F, -2.9F, 4.4F, 4.2F, 0.8F)
					.box(MAIN, -4.6F, 9.6F, -3.0F, 9.2F, 1.6F, 6.0F)
					.box(DETAIL, -1.6F, 9.4F, -3.4F, 3.2F, 2.6F, 0.7F);
			}
			case 6 -> { // Nomade : poncho asymétrique sur combinaison
				b.box(FABRIC, -4.25F, -0.2F, -2.4F, 8.5F, 12.4F, 4.8F)
					.box(MAIN, -5.0F, -0.7F, -3.3F, 10.0F, 4.6F, 6.6F)
					.box(DETAIL, -4.6F, -1.1F, -3.0F, 9.2F, 0.9F, 6.0F)
					.box(MAIN, -5.0F, 3.8F, -3.25F, 6.6F, 2.6F, 0.5F)
					.box(MAIN, -5.0F, 6.3F, -3.25F, 4.4F, 2.4F, 0.5F)
					.box(MAIN, -5.0F, 8.6F, -3.25F, 2.2F, 2.2F, 0.5F)
					.box(DETAIL, 1.6F, 3.9F, -3.35F, 3.4F, 0.6F, 0.6F)
					.box(DETAIL, -0.6F, 6.4F, -3.35F, 2.2F, 0.6F, 0.6F)
					.box(DETAIL, -2.8F, 8.7F, -3.35F, 2.2F, 0.6F, 0.6F)
					.box(DETAIL, -5.0F, 10.7F, -3.35F, 2.2F, 0.6F, 0.6F)
					.box(MAIN, -5.05F, 3.8F, -3.2F, 0.5F, 6.6F, 6.4F)
					.box(MAIN, -5.0F, 3.8F, 2.75F, 10.0F, 5.4F, 0.5F)
					.box(METAL, 1.9F, 5.2F, -3.3F, 2.2F, 1.8F, 1.0F)
					.box(GLOW, 2.3F, 5.6F, -3.45F, 0.8F, 0.6F, 0.3F)
					.box(DETAIL, -4.4F, 9.7F, -2.6F, 8.8F, 1.2F, 5.2F);
			}
			case 7 -> { // Spectre : cuirasse lisse et ceinture drapée
				b.box(FABRIC, -4.2F, -0.3F, -2.35F, 8.4F, 12.5F, 4.7F)
					.box(METAL, -4.5F, -0.3F, -3.1F, 9.0F, 4.2F, 6.0F)
					.box(METAL, -3.8F, 0.4F, -3.7F, 7.6F, 3.0F, 0.9F)
					.box(METAL, -3.7F, 3.8F, -3.0F, 7.4F, 1.6F, 5.6F)
					.box(METAL, -2.7F, 5.3F, -2.8F, 5.4F, 1.2F, 5.0F)
					.disc(FABRIC, 1.7F, 3.0F, -3.95F, 0.9F, 0.5F)
					.disc(GLOW, 1.7F, 3.0F, -4.05F, 0.45F, 0.3F)
					.box(DETAIL, -4.45F, 9.0F, -2.7F, 8.9F, 1.7F, 5.4F)
					.box(DETAIL, -3.4F, 10.5F, -2.95F, 2.0F, 4.6F, 0.4F)
					.box(METAL, -3.7F, 9.1F, -3.0F, 1.4F, 1.4F, 0.4F)
					.pair(MAIN, -5.0F, -0.8F, -3.2F, 2.6F, 1.2F, 6.6F)
					.box(MAIN, -3.2F, -1.1F, -3.4F, 6.4F, 1.0F, 6.8F);
			}
		}
	}

	// --- Bras (côté droit) ---

	static void arm(PieceBuilder b, int series) {
		switch (series) {
			case 0 -> // Voyageur
				b.box(MAIN, -3.35F, -2.4F, -2.4F, 4.65F, 8.4F, 4.8F)
					.box(FABRIC, -3.55F, -0.8F, -1.3F, 0.4F, 2.2F, 2.6F)
					.box(FABRIC, -3.45F, 2.4F, -2.5F, 4.85F, 1.5F, 5.0F)
					.box(DETAIL, -3.6F, -2.2F, -1.8F, 0.5F, 1.0F, 3.6F)
					.box(METAL, -3.6F, 5.8F, -2.65F, 5.05F, 2.0F, 5.3F)
					.box(FABRIC, -3.7F, 6.4F, -2.75F, 5.2F, 0.6F, 5.5F)
					.box(FABRIC, -3.3F, 7.7F, -2.35F, 4.6F, 2.6F, 4.7F);
			case 1 -> // Lunaire
				b.box(MAIN, -3.7F, -2.6F, -2.7F, 5.0F, 10.0F, 5.4F)
					.box(DETAIL, -3.85F, -0.9F, -1.7F, 0.4F, 2.0F, 3.4F)
					.box(METAL, -3.95F, -0.5F, -1.3F, 0.3F, 0.4F, 2.6F)
					.box(METAL, -3.95F, 0.3F, -1.3F, 0.3F, 0.4F, 2.6F)
					.box(FABRIC, -3.75F, 3.0F, -2.75F, 5.1F, 0.4F, 5.5F)
					.box(FABRIC, -3.75F, 4.4F, -2.75F, 5.1F, 0.4F, 5.5F)
					.box(DETAIL, -3.75F, 7.2F, -2.75F, 5.1F, 0.8F, 5.5F)
					.box(FABRIC, -3.4F, 7.9F, -2.45F, 4.75F, 2.4F, 4.9F);
			case 2 -> // Ingénieur
				b.box(MAIN, -3.35F, -2.4F, -2.4F, 4.65F, 7.6F, 4.8F)
					.box(METAL, -3.5F, -2.0F, -1.9F, 0.4F, 0.6F, 3.8F)
					.box(METAL, -3.5F, -1.5F, -1.9F, 0.4F, 1.6F, 0.6F)
					.box(FABRIC, -3.45F, 2.6F, -2.0F, 0.4F, 2.0F, 4.0F)
					.box(DETAIL, -3.55F, 1.3F, -0.9F, 0.4F, 0.6F, 1.8F)
					.box(METAL, -3.6F, 4.9F, -2.65F, 5.05F, 0.9F, 5.3F)
					.box(FABRIC, -3.55F, 5.7F, -2.6F, 5.0F, 2.6F, 5.2F)
					.box(METAL, -3.65F, 7.0F, -2.7F, 5.1F, 0.5F, 5.4F)
					.box(FABRIC, -3.3F, 8.2F, -2.35F, 4.6F, 2.1F, 4.7F)
					.box(METAL, -3.7F, 8.5F, -1.2F, 0.6F, 1.5F, 2.4F)
					.box(DETAIL, -3.8F, 9.5F, -0.7F, 0.3F, 0.3F, 1.4F);
			case 3 -> // Sentinelle
				b.box(FABRIC, -3.3F, -2.3F, -2.35F, 4.6F, 12.5F, 4.7F)
					.tilt(-1, -2, 0, 0, 0, -10)
					.box(MAIN, -4.6F, -3.1F, -3.1F, 5.8F, 2.8F, 6.2F)
					.box(DETAIL, -4.75F, -0.6F, -3.2F, 3.0F, 0.6F, 6.4F)
					.box(MAIN, -4.3F, 0.0F, -2.7F, 1.6F, 1.8F, 5.4F)
					.box(METAL, -4.85F, -2.4F, -1.0F, 0.4F, 1.2F, 2.0F)
					.straight()
					.box(MAIN, -3.8F, 3.8F, -2.7F, 5.2F, 4.4F, 5.4F)
					.box(METAL, -4.2F, 4.3F, -1.5F, 0.7F, 3.2F, 3.0F)
					.box(GLOW, -4.35F, 4.9F, -0.8F, 0.3F, 2.0F, 1.6F)
					.box(DETAIL, -3.95F, 8.0F, -2.8F, 5.4F, 0.6F, 5.6F);
			case 4 -> // Cyber
				b.box(FABRIC, -3.25F, -2.3F, -2.3F, 4.5F, 12.5F, 4.6F)
					.box(MAIN, -3.7F, -2.6F, -2.5F, 4.4F, 2.0F, 5.0F)
					.box(DETAIL, -3.85F, -1.9F, -1.4F, 0.4F, 2.4F, 2.8F)
					.box(MAIN, -3.6F, 4.6F, -1.7F, 0.6F, 4.4F, 3.4F)
					.box(MAIN, -3.4F, 5.6F, -2.6F, 4.8F, 2.2F, 5.2F)
					.box(GLOW, -3.75F, 5.0F, -0.3F, 0.3F, 3.4F, 0.6F)
					.box(DETAIL, -3.5F, 8.8F, -2.0F, 0.4F, 1.2F, 4.0F);
			case 5 -> // Colosse
				b.box(FABRIC, -3.3F, -2.3F, -2.35F, 4.6F, 12.5F, 4.7F)
					.box(MAIN, -5.0F, -3.4F, -3.4F, 6.0F, 4.8F, 6.8F)
					.box(MAIN, -4.4F, -4.1F, -2.7F, 4.6F, 0.9F, 5.4F)
					.box(MAIN, -5.6F, -2.6F, -2.6F, 0.8F, 3.4F, 5.2F)
					.box(METAL, -5.8F, -1.8F, -1.2F, 0.4F, 1.8F, 2.4F)
					.box(DETAIL, -5.1F, 0.8F, -3.5F, 6.1F, 0.7F, 7.0F)
					.box(MAIN, -3.9F, 4.2F, -2.8F, 5.3F, 4.2F, 5.6F)
					.box(METAL, -4.1F, 5.0F, -1.8F, 0.4F, 0.6F, 3.6F)
					.box(METAL, -4.1F, 6.2F, -1.8F, 0.4F, 0.6F, 3.6F)
					.box(DETAIL, -3.7F, 8.7F, -2.6F, 5.0F, 1.4F, 5.2F);
			case 6 -> // Nomade
				b.box(FABRIC, -3.3F, -2.3F, -2.35F, 4.6F, 12.5F, 4.7F)
					.box(MAIN, -4.0F, -2.8F, -2.8F, 5.0F, 4.4F, 5.6F)
					.box(DETAIL, -4.1F, 1.3F, -2.9F, 5.1F, 0.6F, 5.8F)
					.box(DETAIL, -3.45F, 4.4F, -2.5F, 4.8F, 0.7F, 5.0F)
					.box(DETAIL, -3.45F, 5.7F, -2.5F, 4.8F, 0.7F, 5.0F)
					.box(DETAIL, -3.45F, 7.0F, -2.5F, 4.8F, 0.7F, 5.0F)
					.box(METAL, -3.7F, 8.4F, -1.8F, 0.6F, 1.6F, 3.6F);
			case 7 -> // Spectre
				b.box(FABRIC, -3.25F, -2.3F, -2.3F, 4.5F, 12.5F, 4.6F)
					.box(MAIN, -3.9F, -2.7F, -2.7F, 4.8F, 3.0F, 5.4F)
					.box(DETAIL, -4.0F, 0.0F, -2.8F, 4.9F, 0.5F, 5.6F)
					.box(METAL, -3.6F, 4.4F, -2.5F, 5.0F, 4.0F, 5.0F)
					.tilt(-3.6F, 6.0F, 0, 0, 0, -8).box(METAL, -4.3F, 3.6F, -0.5F, 0.7F, 4.6F, 1.0F).straight()
					.box(DETAIL, -3.5F, 6.0F, -2.6F, 4.9F, 0.5F, 5.2F);
			default -> throw new IllegalArgumentException();
		}
	}

	// --- Jambes (côté droit) ---

	static void leg(PieceBuilder b, int series) {
		switch (series) {
			case 0 -> // Voyageur : boudins matelassés et genouillère
				b.box(MAIN, -2.4F, -0.1F, -2.4F, 4.45F, 9.2F, 4.8F)
					.box(MAIN, -2.65F, 0.3F, -2.65F, 4.7F, 1.4F, 5.3F)
					.box(MAIN, -2.65F, 2.1F, -2.65F, 4.7F, 1.4F, 5.3F)
					.box(FABRIC, -2.5F, 4.6F, -2.5F, 4.55F, 1.8F, 5.0F)
					.box(FABRIC, -1.9F, 3.9F, -3.3F, 3.6F, 2.8F, 1.1F)
					.box(METAL, -1.3F, 4.4F, -3.5F, 2.4F, 1.4F, 0.4F)
					.box(DETAIL, -2.75F, 2.6F, -1.0F, 0.4F, 1.6F, 2.0F);
			case 1 -> // Lunaire : toile ample et grandes poches
				b.box(MAIN, -2.75F, -0.1F, -2.75F, 4.8F, 9.0F, 5.5F)
					.box(MAIN, -3.2F, 0.8F, -1.9F, 0.7F, 3.2F, 3.8F)
					.box(DETAIL, -3.3F, 0.8F, -1.9F, 0.5F, 0.8F, 3.8F)
					.box(MAIN, -1.9F, 1.2F, -3.2F, 3.4F, 2.6F, 0.7F)
					.box(FABRIC, -2.8F, 4.8F, -2.8F, 4.85F, 0.4F, 5.6F)
					.box(FABRIC, -2.8F, 6.2F, -2.8F, 4.85F, 0.4F, 5.6F)
					.box(METAL, -0.9F, 7.4F, -2.95F, 1.4F, 0.7F, 0.4F);
			case 2 -> // Ingénieur : sacoche de cuisse, genouillère, bandes réfléchissantes
				b.box(MAIN, -2.4F, -0.1F, -2.4F, 4.45F, 9.4F, 4.8F)
					.box(FABRIC, -2.5F, 0.4F, -2.5F, 4.55F, 0.6F, 5.0F)
					.box(FABRIC, -2.4F, 0.9F, -3.5F, 3.8F, 2.6F, 1.3F)
					.box(METAL, -1.8F, 1.3F, -3.65F, 1.4F, 0.6F, 0.3F)
					.box(FABRIC, -1.8F, 4.2F, -3.2F, 3.4F, 2.0F, 1.0F)
					.box(FABRIC, -2.5F, 4.8F, -2.5F, 4.55F, 0.6F, 5.0F)
					.box(DETAIL, -2.5F, 6.7F, -2.5F, 4.55F, 0.7F, 5.0F)
					.box(DETAIL, -2.5F, 7.9F, -2.5F, 4.55F, 0.7F, 5.0F);
			case 3 -> // Sentinelle : cuissarde, genou rond, tibia
				b.box(FABRIC, -2.35F, -0.1F, -2.35F, 4.4F, 9.2F, 4.7F)
					.box(MAIN, -2.7F, 0.1F, -2.9F, 4.7F, 3.6F, 5.4F)
					.box(DETAIL, -2.85F, 0.5F, -1.5F, 0.4F, 2.6F, 0.7F)
					.box(GLOW, -2.85F, 1.0F, -0.4F, 0.3F, 1.4F, 0.4F)
					.disc(MAIN, -0.2F, 4.9F, -3.5F, 1.7F, 1.3F)
					.disc(METAL, -0.2F, 4.9F, -3.65F, 0.9F, 0.3F)
					.box(METAL, -2.9F, 4.0F, -1.0F, 0.6F, 1.8F, 2.0F)
					.box(MAIN, -2.6F, 6.4F, -2.8F, 4.6F, 2.6F, 5.3F)
					.box(DETAIL, -1.5F, 6.6F, -3.0F, 2.6F, 0.6F, 0.4F);
			case 4 -> // Cyber : plaque latérale
				b.box(FABRIC, -2.3F, -0.1F, -2.3F, 4.35F, 9.2F, 4.6F)
					.box(MAIN, -2.75F, 0.3F, -2.1F, 0.7F, 4.2F, 4.0F)
					.box(MAIN, -2.4F, 0.6F, -2.7F, 2.4F, 3.2F, 0.7F)
					.box(DETAIL, -2.9F, 1.0F, -0.6F, 0.4F, 2.4F, 1.2F)
					.box(DETAIL, -1.5F, 4.4F, -2.8F, 2.8F, 1.6F, 0.8F)
					.box(MAIN, -1.7F, 6.4F, -2.8F, 3.2F, 2.6F, 0.8F)
					.box(GLOW, -0.4F, 6.8F, -2.95F, 0.5F, 1.8F, 0.3F);
			case 5 -> // Colosse
				b.box(FABRIC, -2.35F, -0.1F, -2.35F, 4.4F, 9.2F, 4.7F)
					.box(MAIN, -3.1F, 0.0F, -3.1F, 5.15F, 4.0F, 6.2F)
					.box(METAL, -3.4F, 0.8F, -1.6F, 0.5F, 2.4F, 3.2F)
					.box(FABRIC, -3.5F, 1.2F, -0.8F, 0.3F, 1.6F, 1.6F)
					.box(DETAIL, -2.3F, 3.7F, -3.5F, 4.0F, 2.2F, 1.4F)
					.box(METAL, -2.6F, 4.3F, 1.8F, 4.6F, 1.4F, 1.0F)
					.box(MAIN, -3.0F, 6.0F, -3.0F, 5.05F, 3.0F, 6.0F);
			case 6 -> // Nomade : bandelettes et holster de voyage
				b.box(MAIN, -2.4F, -0.1F, -2.4F, 4.45F, 5.2F, 4.8F)
					.box(FABRIC, -2.35F, 5.0F, -2.35F, 4.4F, 4.2F, 4.7F)
					.box(DETAIL, -2.5F, 5.3F, -2.5F, 4.55F, 0.7F, 5.0F)
					.box(DETAIL, -2.5F, 6.6F, -2.5F, 4.55F, 0.7F, 5.0F)
					.box(DETAIL, -2.5F, 7.9F, -2.5F, 4.55F, 0.7F, 5.0F)
					.box(MAIN, -3.1F, -0.2F, -2.8F, 1.0F, 4.0F, 5.6F)
					.box(DETAIL, -3.2F, 3.6F, -2.9F, 1.1F, 0.5F, 5.8F);
			case 7 -> // Spectre : pan de toge et jambière d'acier
				b.box(FABRIC, -2.3F, -0.1F, -2.3F, 4.35F, 9.2F, 4.6F)
					.box(MAIN, -2.9F, -0.2F, -2.7F, 0.8F, 5.8F, 5.4F)
					.box(DETAIL, -3.0F, 5.3F, -2.8F, 0.9F, 0.5F, 5.6F)
					.box(METAL, -1.7F, 3.9F, -2.9F, 3.2F, 1.8F, 0.9F)
					.box(METAL, -2.4F, 6.0F, -2.7F, 4.4F, 3.0F, 5.1F)
					.box(DETAIL, -0.5F, 6.2F, -2.85F, 0.7F, 2.6F, 0.3F);
			default -> throw new IllegalArgumentException();
		}
	}

	// --- Bottes (côté droit) ---

	static void boot(PieceBuilder b, int series) {
		switch (series) {
			case 0 -> // Voyageur : grandes bottes de caoutchouc
				b.box(FABRIC, -2.7F, 7.0F, -2.75F, 4.75F, 4.3F, 5.5F)
					.box(FABRIC, -2.85F, 6.8F, -2.9F, 4.9F, 0.7F, 5.8F)
					.box(METAL, -1.0F, 9.0F, -3.0F, 1.8F, 0.6F, 0.4F)
					.box(FABRIC, -2.4F, 9.9F, -3.9F, 4.3F, 1.4F, 1.4F)
					.box(DETAIL, -2.8F, 11.2F, -4.0F, 4.85F, 0.82F, 6.9F);
			case 1 -> // Lunaire : surbotte à semelle épaisse
				b.box(MAIN, -2.9F, 7.9F, -2.95F, 4.95F, 3.0F, 5.9F)
					.box(FABRIC, -3.0F, 8.6F, -3.05F, 5.05F, 0.7F, 6.1F)
					.box(METAL, -1.0F, 8.5F, -3.2F, 1.6F, 0.9F, 0.4F)
					.box(DETAIL, -2.8F, 9.8F, -4.3F, 4.8F, 1.2F, 1.8F)
					.box(DETAIL, -3.1F, 10.8F, -4.5F, 5.15F, 1.22F, 7.8F);
			case 2 -> // Ingénieur : basket de travail à bout clair
				b.box(MAIN, -2.55F, 8.9F, -2.6F, 4.6F, 2.4F, 5.2F)
					.box(FABRIC, -2.65F, 8.7F, -2.7F, 4.7F, 0.8F, 5.4F)
					.box(METAL, -1.2F, 9.4F, -2.9F, 2.2F, 0.4F, 0.4F)
					.box(METAL, -1.2F, 10.2F, -3.3F, 2.2F, 0.4F, 0.6F)
					.box(FABRIC, -2.4F, 10.1F, -3.7F, 4.3F, 1.2F, 1.2F)
					.box(DETAIL, -2.7F, 11.0F, -4.0F, 4.75F, 1.02F, 6.8F)
					.box(DETAIL, -2.3F, 10.5F, -4.1F, 4.2F, 0.7F, 0.6F);
			case 3 -> // Sentinelle : botte d'armure
				b.box(MAIN, -2.8F, 8.0F, -2.9F, 4.85F, 3.2F, 5.8F)
					.box(DETAIL, -1.9F, 7.8F, -3.3F, 3.4F, 1.0F, 0.7F)
					.box(MAIN, -2.6F, 9.6F, -4.1F, 4.6F, 1.7F, 1.6F)
					.box(DETAIL, -1.6F, 9.4F, -4.0F, 2.6F, 0.4F, 1.3F)
					.box(METAL, -3.0F, 8.8F, 0.4F, 0.5F, 1.8F, 1.8F)
					.box(FABRIC, -2.9F, 11.1F, -4.2F, 4.95F, 0.92F, 7.3F);
			case 4 -> // Cyber : botte fine à semelle lumineuse
				b.box(MAIN, -2.5F, 8.4F, -2.55F, 4.55F, 2.8F, 5.1F)
					.box(FABRIC, -2.6F, 9.2F, -2.65F, 4.65F, 0.5F, 5.3F)
					.box(DETAIL, -2.65F, 8.6F, -1.0F, 0.4F, 2.2F, 2.0F)
					.box(MAIN, -2.2F, 10.0F, -3.7F, 4.0F, 1.2F, 1.3F)
					.box(GLOW, -2.6F, 11.1F, -3.75F, 4.65F, 0.3F, 6.4F)
					.box(FABRIC, -2.6F, 11.4F, -3.8F, 4.65F, 0.62F, 6.5F);
			case 5 -> // Colosse : sabot blindé
				b.box(MAIN, -3.2F, 8.2F, -3.3F, 5.25F, 3.0F, 6.6F)
					.box(METAL, -3.4F, 8.0F, -3.5F, 5.45F, 0.8F, 7.0F)
					.box(MAIN, -3.1F, 9.6F, -4.8F, 5.15F, 1.8F, 1.8F)
					.box(DETAIL, -2.6F, 9.3F, -4.5F, 1.4F, 0.5F, 1.4F)
					.box(DETAIL, 0.0F, 9.3F, -4.5F, 1.4F, 0.5F, 1.4F)
					.box(METAL, -3.3F, 11.1F, -5.0F, 5.35F, 0.92F, 8.5F);
			case 6 -> // Nomade : botte souple lacée
				b.box(MAIN, -2.5F, 8.6F, -2.55F, 4.55F, 2.8F, 5.1F)
					.box(DETAIL, -2.7F, 8.4F, -2.75F, 4.75F, 1.0F, 5.5F)
					.box(FABRIC, -1.0F, 9.6F, -2.8F, 1.8F, 0.3F, 0.4F)
					.box(FABRIC, -1.0F, 10.2F, -3.3F, 1.8F, 0.3F, 0.7F)
					.box(MAIN, -2.2F, 10.3F, -3.4F, 4.0F, 1.1F, 1.0F)
					.box(FABRIC, -2.6F, 11.2F, -3.5F, 4.65F, 0.82F, 6.2F);
			case 7 -> // Spectre : chausson d'acier à sangles
				b.box(FABRIC, -2.45F, 8.6F, -2.5F, 4.5F, 2.8F, 5.0F)
					.box(METAL, -2.6F, 8.3F, -2.7F, 4.65F, 1.0F, 5.4F)
					.box(DETAIL, -2.55F, 9.7F, -2.65F, 4.6F, 0.5F, 5.3F)
					.box(MAIN, -2.2F, 10.1F, -3.6F, 4.0F, 1.2F, 1.2F)
					.box(DETAIL, -2.3F, 10.0F, -3.3F, 4.2F, 0.5F, 0.6F)
					.box(MAIN, -2.6F, 11.2F, -3.7F, 4.65F, 0.82F, 6.4F);
			default -> throw new IllegalArgumentException();
		}
	}

	// --- Modules dorsaux ---

	static void backpack(PieceBuilder b, int series) {
		switch (series) {
			case 0 -> // Voyageur : sac rond et deux propulseurs de côté
				b.box(MAIN, -3.4F, 0.6F, 2.7F, 6.8F, 8.0F, 3.0F)
					.box(MAIN, -2.8F, -0.1F, 3.0F, 5.6F, 9.4F, 2.2F)
					.box(DETAIL, -2.2F, 1.2F, 5.4F, 4.4F, 2.4F, 0.6F)
					.disc(METAL, 0, 6.3F, 5.4F, 1.5F, 0.6F)
					.disc(GLOW, 0, 6.3F, 5.8F, 0.8F, 0.35F)
					.pair(DETAIL, -6.2F, -0.8F, 3.0F, 2.6F, 4.8F, 2.6F)
					.pair(DETAIL, -5.8F, -1.5F, 3.4F, 1.8F, 0.9F, 1.8F)
					.pair(METAL, -6.4F, 1.0F, 2.8F, 3.0F, 0.7F, 3.0F)
					.pair(METAL, -5.9F, 3.9F, 3.3F, 2.0F, 1.6F, 2.0F)
					.flames(-5.7F, 5.5F, 3.5F, 1.6F, 1.6F);
			case 1 -> // Lunaire : grand module de survie
				b.box(MAIN, -4.2F, 0.4F, 2.9F, 8.4F, 9.8F, 3.6F)
					.box(MAIN, -4.0F, -4.4F, 6.5F, 8.0F, 6.0F, 2.6F)
					.box(FABRIC, -4.25F, 4.8F, 2.85F, 8.5F, 0.3F, 3.75F)
					.box(METAL, -3.6F, -0.2F, 3.4F, 7.2F, 0.8F, 3.0F)
					.box(DETAIL, -1.6F, -3.4F, 9.0F, 3.2F, 1.6F, 0.3F)
					.pair(FABRIC, -3.2F, 10.0F, 3.6F, 1.6F, 0.6F, 2.0F)
					.box(METAL, 2.9F, -8.4F, 7.4F, 0.4F, 4.2F, 0.4F);
			case 2 -> // Ingénieur : long sac, sangles et module octogonal
				b.box(MAIN, -3.7F, -2.0F, 3.0F, 7.4F, 13.6F, 3.2F)
					.box(MAIN, -3.1F, -4.6F, 6.4F, 6.2F, 3.2F, 1.0F)
					.box(MAIN, -3.1F, -3.0F, 5.6F, 6.2F, 15.4F, 1.4F)
					.pair(FABRIC, -2.5F, -3.1F, 6.9F, 0.7F, 15.6F, 0.4F)
					.box(FABRIC, -3.85F, 1.4F, 2.9F, 7.7F, 0.6F, 4.2F)
					.box(FABRIC, -3.85F, 9.6F, 2.9F, 7.7F, 0.6F, 4.2F)
					.disc(METAL, 0, 4.4F, 6.8F, 2.3F, 1.2F)
					.disc(FABRIC, 0, 4.4F, 7.8F, 1.3F, 0.4F)
					.disc(GLOW, 0, 4.4F, 8.0F, 0.5F, 0.3F)
					.box(DETAIL, -1.2F, -2.4F, 6.95F, 2.4F, 1.2F, 0.4F);
			case 3 -> // Sentinelle : module blindé à deux réacteurs ronds
				b.box(MAIN, -4.4F, -0.4F, 2.8F, 8.8F, 10.2F, 3.2F)
					.box(MAIN, -3.4F, -1.4F, 3.4F, 6.8F, 1.2F, 3.2F)
					.box(DETAIL, -2.0F, -1.6F, 6.1F, 4.0F, 0.9F, 0.5F)
					.disc(METAL, -2.7F, 1.6F, 5.9F, 1.6F, 1.3F)
					.disc(METAL, 2.7F, 1.6F, 5.9F, 1.6F, 1.3F)
					.disc(GLOW, -2.7F, 1.6F, 7.0F, 0.8F, 0.35F)
					.disc(GLOW, 2.7F, 1.6F, 7.0F, 0.8F, 0.35F)
					.box(DETAIL, -3.9F, 7.2F, 5.9F, 7.8F, 0.6F, 0.4F)
					.pair(METAL, -5.0F, 1.0F, 3.4F, 0.8F, 6.6F, 1.6F)
					.pair(METAL, -3.4F, 9.6F, 3.4F, 2.2F, 1.0F, 2.2F)
					.flames(-3.2F, 10.6F, 3.6F, 1.8F, 1.8F);
			case 4 -> // Cyber : colonne lumineuse et ailettes
				b.box(FABRIC, -1.9F, 0.0F, 2.5F, 3.8F, 9.4F, 1.2F)
					.box(MAIN, -1.5F, -0.4F, 3.2F, 3.0F, 2.2F, 1.6F)
					.box(MAIN, -1.5F, 2.2F, 3.2F, 3.0F, 2.2F, 1.6F)
					.box(MAIN, -1.5F, 4.8F, 3.2F, 3.0F, 2.2F, 1.6F)
					.box(MAIN, -1.5F, 7.4F, 3.2F, 3.0F, 2.2F, 1.6F)
					.box(GLOW, -0.3F, 0.2F, 4.7F, 0.6F, 8.8F, 0.3F)
					.tilt(-1.6F, 2, 3.6F, 0, 0, 28).box(DETAIL, -6.2F, 1.2F, 3.3F, 4.6F, 1.6F, 0.6F).box(DETAIL, -5.2F, 3.8F, 3.3F, 3.6F, 1.3F, 0.6F)
					.tilt(1.6F, 2, 3.6F, 0, 0, -28).box(DETAIL, 1.6F, 1.2F, 3.3F, 4.6F, 1.6F, 0.6F).box(DETAIL, 1.6F, 3.8F, 3.3F, 3.6F, 1.3F, 0.6F)
					.straight();
			case 5 -> // Colosse : chaudière et cheminées
				b.box(MAIN, -4.6F, -0.2F, 2.8F, 9.2F, 9.0F, 3.8F)
					.box(METAL, -3.4F, 1.0F, 6.3F, 6.8F, 0.6F, 0.6F)
					.box(METAL, -3.4F, 2.2F, 6.3F, 6.8F, 0.6F, 0.6F)
					.box(METAL, -3.4F, 3.4F, 6.3F, 6.8F, 0.6F, 0.6F)
					.box(DETAIL, -4.75F, 7.8F, 2.75F, 9.5F, 0.8F, 4.0F)
					.pair(METAL, -5.0F, -4.2F, 6.0F, 1.8F, 9.6F, 1.8F)
					.pair(DETAIL, -5.15F, -3.4F, 5.85F, 2.1F, 0.7F, 2.1F)
					.pair(METAL, -3.6F, 8.7F, 3.4F, 2.4F, 1.4F, 2.4F)
					.flames(-3.4F, 10.1F, 3.6F, 2.0F, 2.0F);
			case 6 -> // Nomade : sac de marche et couverture roulée
				b.box(MAIN, -3.6F, 1.2F, 2.7F, 7.2F, 7.6F, 3.2F)
					.box(FABRIC, -3.2F, 4.6F, 5.8F, 6.4F, 3.6F, 1.0F)
					.pair(FABRIC, -4.6F, 4.4F, 3.2F, 1.2F, 3.4F, 2.2F)
					.box(DETAIL, -5.2F, -1.2F, 3.4F, 10.4F, 2.4F, 2.4F)
					.box(DETAIL, -5.0F, -1.5F, 3.8F, 10.0F, 3.0F, 1.6F)
					.pair(FABRIC, -3.0F, -1.6F, 3.2F, 0.8F, 3.2F, 2.9F)
					.pair(METAL, -2.7F, 3.6F, 5.8F, 0.6F, 1.6F, 0.4F)
					.box(METAL, 4.6F, 1.6F, 3.8F, 1.2F, 0.5F, 1.2F)
					.box(GLOW, 4.7F, 2.1F, 3.9F, 1.0F, 1.4F, 1.0F)
					.box(METAL, 4.6F, 3.5F, 3.8F, 1.2F, 0.4F, 1.2F);
			case 7 -> // Spectre : cape, elle vole avec les mouvements
				b.box(MAIN, -5.0F, -0.6F, 2.4F, 10.0F, 1.6F, 1.2F)
					.pair(METAL, -4.8F, -0.4F, 1.6F, 1.4F, 1.4F, 2.2F)
					.moving()
					.box(MAIN, -5.0F, 0.4F, 3.0F, 10.0F, 17.6F, 0.4F)
					.box(DETAIL, -5.05F, 17.4F, 2.95F, 10.1F, 0.8F, 0.5F)
					.pair(DETAIL, -5.05F, 0.4F, 2.95F, 0.6F, 17.2F, 0.5F);
			default -> throw new IllegalArgumentException();
		}
	}
}
