package com.spacecraftcombat.client.render;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.content.CombatContent;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Modèle d'un projectile, lu dans {@code shots/<id>.json} : avant vers -Z, en blocs. {@code pixels} est sa taille minimale sur un écran de 1080 lignes. */
public record ShotModel(Identifier texture, List<Part> parts, float length, float diameter, float pixels) {
	private static final int FULL_LIGHT = 0xF000F0;
	private static final Map<String, ShotModel> LOADED = new HashMap<>();

	/** Faces éclairées, lumineuses et translucides d'un groupe. {@code spin} : tours par seconde. */
	record Part(boolean flame, int spin, float[][] skin, Vector3f[] normals, float[][] glow, float[][] shell) {
	}

	/** Un exemplaire à dessiner : une pose par groupe. */
	record Placed(ShotModel model, PoseStack.Pose[] poses) {
		void solid(VertexConsumer buffer) {
			for (int i = 0; i < poses.length; i++) {
				quads(poses[i], buffer, model.parts.get(i).skin, model.parts.get(i).normals);
				quads(poses[i], buffer, model.parts.get(i).glow, null);
			}
		}

		void shell(VertexConsumer buffer) {
			for (int i = 0; i < poses.length; i++) {
				quads(poses[i], buffer, model.parts.get(i).shell, null);
			}
		}
	}

	static ShotModel of(String id) {
		return LOADED.computeIfAbsent(id, ShotModel::load);
	}

	public static void clear() {
		LOADED.clear();
	}

	boolean translucent() {
		return parts.stream().anyMatch(part -> part.shell.length > 0);
	}

	private static ShotModel load(String id) {
		Identifier file = CombatContent.id("shots/" + id + ".json");
		Identifier texture = CombatContent.id("textures/projectile/" + id + ".png");
		try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
			JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
			List<Part> parts = new ArrayList<>();
			for (var entry : json.getAsJsonObject("bones").entrySet()) {
				JsonObject bone = entry.getValue().getAsJsonObject();
				float[][] skin = MeshModel.quads(bone, "skin");
				Vector3f[] normals = new Vector3f[skin.length];
				for (int i = 0; i < normals.length; i++) {
					normals[i] = MeshModel.normal(skin[i]);
				}
				parts.add(new Part(entry.getKey().equals("flamme"), entry.getKey().equals("rotor_1") ? 1 : entry.getKey().equals("rotor_2") ? -1 : 0,
					skin, normals, MeshModel.quads(bone, "glow"), MeshModel.quads(bone, "shell")));
			}
			return new ShotModel(texture, List.copyOf(parts), json.get("length").getAsFloat(), json.get("diameter").getAsFloat(), json.get("pixels").getAsFloat());
		} catch (Exception e) {
			SpaceCraftCombat.LOGGER.error("Modèle de projectile illisible : {}", file, e);
			return new ShotModel(texture, List.of(), 1, 0.3F, 10);
		}
	}

	private static void quads(PoseStack.Pose pose, VertexConsumer buffer, float[][] quads, Vector3f @Nullable [] normals) {
		for (int i = 0; i < quads.length; i++) {
			float[] q = quads[i];
			Vector3f n = normals == null ? null : normals[i];
			for (int v = 0; v < 20; v += 5) {
				VertexConsumer vertex = buffer.addVertex(pose, q[v], q[v + 1], q[v + 2]).setColor(0xFFFFFFFF).setUv(q[v + 3], q[v + 4])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_LIGHT);
				if (n == null) {
					// Normale vers le haut du monde : pleine lumière, sans ombrage.
					vertex.setNormal(0, 1, 0);
				} else {
					vertex.setNormal(pose, n.x, n.y, n.z);
				}
			}
		}
	}
}
