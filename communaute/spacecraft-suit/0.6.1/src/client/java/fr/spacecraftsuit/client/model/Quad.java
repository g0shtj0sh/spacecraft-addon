package fr.spacecraftsuit.client.model;

import org.joml.Vector3f;

/** Une face prête à dessiner, en unités de modèle (16 = un bloc). */
public record Quad(Vector3f[] corners, float[] us, float[] vs, Vector3f normal, Material material) {
}
