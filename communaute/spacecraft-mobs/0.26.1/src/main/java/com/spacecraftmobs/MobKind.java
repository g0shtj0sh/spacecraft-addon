package com.spacecraftmobs;

import org.jspecify.annotations.Nullable;

/**
 * Réglages de chaque créature. Tailles en blocs, à l'échelle 1.
 *
 * @param scale     échelle de départ (attribut minecraft:scale, modifiable en jeu)
 * @param reach     rayon qui englobe tout le modèle, pour ne pas le couper quand son centre sort de l'écran
 * @param lift      hauteur ajoutée à l'apparition, pour que rien ne s'enfonce dans le sol
 * @param distance  recul devant le joueur avec l'œuf, en blocs réels
 * @param animation animation jouée en boucle, ou null
 */
public record MobKind(String id, float width, float height, float scale, float reach, float lift, float distance, @Nullable String animation) {
	public static final MobKind PALLASTRE = new MobKind("pallastre", 1.2f, 1.9f, 1f, 3f, 0f, 0f, "animation.pallastre.ground_idle");
	public static final MobKind MANGEUR_JEUNE = new MobKind("mangeur_de_coque_jeune", 0.7f, 0.7f, 1f, 3f, 0f, 0f, "animation.mangeur_de_coque.idle");
	public static final MobKind MANGEUR_EVOLUE = new MobKind("mangeur_de_coque_evolue", 0.8f, 0.8f, 1f, 3f, 0f, 0f, "animation.mangeur_de_coque.idle");
	public static final MobKind MANGEUR_OEUF = new MobKind("mangeur_de_coque_oeuf", 0.7f, 0.7f, 1f, 1.5f, 0f, 0f, "animation.mangeur_de_coque_oeuf.idle");
	public static final MobKind MANGEUR_MAXI = new MobKind("mangeur_de_coque_maxi", 3f, 3f, 4f, 28f, 0f, 80f, "animation.mangeur_de_coque_maxi.vol");
	public static final MobKind BEANT = new MobKind("beant", 2f, 2f, 4f, 30f, 13f, 72f, "animation.beant.idle");
	public static final MobKind TROU_NOIR = new MobKind("trou_noir", 2f, 2f, 4f, 45f, 13f, 72f, "animation.trou_noir.despawn");

	/** Flaque du Pallastre : pas d'œuf, elle ne vit que 10 secondes. */
	public static final MobKind FLAQUE = new MobKind("flaque_toxique", 1f, 0.5f, 1f, 4f, 0f, 0f, null);

	public static final MobKind[] ALL = {PALLASTRE, MANGEUR_JEUNE, MANGEUR_EVOLUE, MANGEUR_OEUF, MANGEUR_MAXI, BEANT, TROU_NOIR};
}
