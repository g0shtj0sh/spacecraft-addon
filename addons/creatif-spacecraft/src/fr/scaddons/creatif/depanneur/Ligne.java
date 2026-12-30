package fr.scaddons.creatif.depanneur;

/** Une ligne de programme montrée dans une fiche. */
public record Ligne(int numero, String texte, Style style) {
	public enum Style { NORMALE, FAUTIVE, ERREUR, AVANT, APRES }
	public Ligne { texte = texte.length() > 160 ? texte.substring(0, 159) + "…" : texte; }
}
