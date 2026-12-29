package com.spacecraftcombat.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spacecraftcombat.SpaceCraftCombat;
import com.spacecraftcombat.content.CombatContent;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Parties mobiles d'une arme : os, faces et animations, lus dans {@code arms/<id>.json}. */
public record ArmModel(List<Bone> bones, Map<String, Clip> clips) {
	private static final Map<String, ArmModel> LOADED = new HashMap<>();
	private static final ArmModel NONE = new ArmModel(List.of(), Map.of());

	/** Faces de 20 nombres, repère de la case principale droite ; la normale suit dans le même ordre. */
	public record Bone(String name, int parent, float[] pivot, float[] rotation, float[][] skin, float[][] skinNormals, float[][] glow, float[][] glowNormals) {
	}

	/** Images clés {t, x, y, z} de chaque os. */
	public record Clip(float length, Map<Integer, Track> tracks) {
	}

	public record Track(float @Nullable [][] rotation, float @Nullable [][] position, float @Nullable [][] scale) {
	}

	public static ArmModel of(String id) {
		return LOADED.computeIfAbsent(id, ArmModel::load);
	}

	public static void clear() {
		LOADED.clear();
	}

	private static ArmModel load(String id) {
		Identifier file = CombatContent.id("arms/" + id + ".json");
		try (Reader reader = Minecraft.getInstance().getResourceManager().openAsReader(file)) {
			JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
			List<Bone> bones = new ArrayList<>();
			Map<String, Integer> index = new HashMap<>();
			for (JsonElement element : json.getAsJsonArray("bones")) {
				JsonObject bone = element.getAsJsonObject();
				float[][] skin = MeshModel.quads(bone, "skin");
				float[][] glow = MeshModel.quads(bone, "glow");
				index.put(bone.get("name").getAsString(), bones.size());
				bones.add(new Bone(bone.get("name").getAsString(), bone.get("parent").getAsInt(), floats(bone.getAsJsonArray("pivot")),
					floats(bone.getAsJsonArray("rotation")), skin, normals(skin), glow, normals(glow)));
			}
			Map<String, Clip> clips = new HashMap<>();
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("animations").entrySet()) {
				JsonObject clip = entry.getValue().getAsJsonObject();
				Map<Integer, Track> tracks = new HashMap<>();
				for (Map.Entry<String, JsonElement> track : clip.getAsJsonObject("bones").entrySet()) {
					Integer bone = index.get(track.getKey());
					if (bone != null) {
						JsonObject keys = track.getValue().getAsJsonObject();
						tracks.put(bone, new Track(keys(keys, "rotation"), keys(keys, "position"), keys(keys, "scale")));
					}
				}
				clips.put(entry.getKey(), new Clip(clip.get("length").getAsFloat(), tracks));
			}
			return new ArmModel(bones, clips);
		} catch (Exception e) {
			SpaceCraftCombat.LOGGER.error("Modèle d'arme illisible : {}", file, e);
			return NONE;
		}
	}

	private static float[][] normals(float[][] quads) {
		float[][] normals = new float[quads.length][];
		for (int i = 0; i < quads.length; i++) {
			var n = MeshModel.normal(quads[i]);
			normals[i] = new float[] {n.x, n.y, n.z};
		}
		return normals;
	}

	private static float @Nullable [][] keys(JsonObject json, String key) {
		if (!json.has(key)) {
			return null;
		}
		JsonArray list = json.getAsJsonArray(key);
		float[][] keys = new float[list.size()][];
		for (int i = 0; i < keys.length; i++) {
			keys[i] = floats(list.get(i).getAsJsonArray());
		}
		return keys;
	}

	private static float[] floats(JsonArray array) {
		float[] values = new float[array.size()];
		for (int i = 0; i < values.length; i++) {
			values[i] = array.get(i).getAsFloat();
		}
		return values;
	}

	/** Valeur interpolée d'une piste à l'instant {@code t} en secondes, {@code rest} sans piste. */
	static float[] sample(float @Nullable [][] keys, float t, float rest) {
		if (keys == null || keys.length == 0) {
			return new float[] {rest, rest, rest};
		}
		float[] before = keys[0];
		for (float[] key : keys) {
			if (key[0] > t) {
				float k = key[0] - before[0] < 1e-6F ? 1 : Math.clamp((t - before[0]) / (key[0] - before[0]), 0, 1);
				return new float[] {before[1] + (key[1] - before[1]) * k, before[2] + (key[2] - before[2]) * k, before[3] + (key[3] - before[3]) * k};
			}
			before = key;
		}
		return new float[] {before[1], before[2], before[3]};
	}
}
