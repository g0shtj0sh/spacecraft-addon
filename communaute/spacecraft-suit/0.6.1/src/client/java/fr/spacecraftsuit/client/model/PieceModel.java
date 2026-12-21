package fr.spacecraftsuit.client.model;

import java.util.List;

/**
 * Un modèle en quatre parties : ce qui est fixe, ce qui se relève avec la visière, les flammes du jetpack,
 * et les plaques qui se replient vers l'oreille façon nanotechnologie. Les trois dernières sont vides pour la plupart des pièces.
 */
public record PieceModel(List<Quad> fixed, List<Quad> moving, List<Quad> flames, List<Quad> nano) {
}
