package com.spacecraftmobs.client.laser;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.spacecraftmobs.LaserRifle;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Animations du fusil et de son porteur, lues dans arme/olivine_laser.json : mêmes clés que dans Blockbench, angles en degrés. */
final class LaserAnim {
	/** Position, rotation, échelle d'un os ; dans l'ordre x y z. */
	static final class Bone {
		final float[] pos = {0, 0, 0}, rot = {0, 0, 0}, scale = {1, 1, 1};
	}

	record Clip(float length, boolean loop, Map<String, float[][][]> bones) {}

	private record Joint(float[] pivot, float[] rotation) {}

	static final Map<String, Clip> GUN, BODY;
	private static final Map<String, Joint> JOINTS = new HashMap<>();
	/** Orientation de l'arme dans la main droite. */
	static final Matrix4f GRIP;
	private static final String[] CHANNELS = {"position", "rotation", "scale"};

	static {
		try (var reader = new InputStreamReader(LaserRifle.class.getResourceAsStream("/assets/spacecraft_mobs/arme/olivine_laser.json"), StandardCharsets.UTF_8)) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			GUN = clips(root.getAsJsonObject("arme"));
			BODY = clips(root.getAsJsonObject("joueur"));
			root.getAsJsonObject("os").entrySet().forEach(bone -> JOINTS.put(bone.getKey(),
					new Joint(floats(bone.getValue().getAsJsonObject().getAsJsonArray("pivot")), floats(bone.getValue().getAsJsonObject().getAsJsonArray("rotation")))));
			JsonArray m = root.getAsJsonArray("attache");
			GRIP = new Matrix4f();

			for (int row = 0; row < 3; row++)
				for (int column = 0; column < 3; column++)
					GRIP.set(column, row, m.get(row).getAsJsonArray().get(column).getAsFloat());
		}
		catch (java.io.IOException exception) {
			throw new java.io.UncheckedIOException(exception);
		}
	}

	private LaserAnim() {}

	private static float[] floats(JsonArray array) {
		float[] values = new float[array.size()];

		for (int i = 0; i < values.length; i++)
			values[i] = array.get(i).getAsFloat();

		return values;
	}

	private static Map<String, Clip> clips(JsonObject json) {
		Map<String, Clip> clips = new HashMap<>();

		for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
			JsonObject clip = entry.getValue().getAsJsonObject();
			Map<String, float[][][]> bones = new HashMap<>();

			for (Map.Entry<String, JsonElement> bone : clip.getAsJsonObject("bones").entrySet()) {
				float[][][] channels = new float[3][][];

				for (int c = 0; c < 3; c++) {
					JsonArray keys = bone.getValue().getAsJsonObject().getAsJsonArray(CHANNELS[c]);

					if (keys != null) {
						channels[c] = new float[keys.size()][];

						for (int i = 0; i < keys.size(); i++)
							channels[c][i] = floats(keys.get(i).getAsJsonArray());
					}
				}

				bones.put(bone.getKey(), channels);
			}

			clips.put(entry.getKey(), new Clip(clip.get("length").getAsFloat(), clip.get("loop").getAsBoolean(), bones));
		}

		return clips;
	}

	static Map<String, Bone> sample(Clip clip, float time) {
		float t = clip.loop() ? time % clip.length() : Math.min(time, clip.length());
		Map<String, Bone> pose = new HashMap<>();

		clip.bones().forEach((name, channels) -> {
			Bone bone = new Bone();
			track(channels[0], t, bone.pos);
			track(channels[1], t, bone.rot);
			track(channels[2], t, bone.scale);
			pose.put(name, bone);
		});

		return pose;
	}

	/** Une clé : temps, x, y, z, puis 1 si elle est en courbe (Catmull-Rom). */
	private static void track(float[][] keys, float t, float[] out) {
		if (keys == null)
			return;

		int last = keys.length - 1;

		if (t <= keys[0][0] || last == 0) {
			System.arraycopy(keys[0], 1, out, 0, 3);
			return;
		}

		if (t >= keys[last][0]) {
			System.arraycopy(keys[last], 1, out, 0, 3);
			return;
		}

		int i = 0;

		while (keys[i + 1][0] <= t)
			i++;

		float[] p = keys[i], q = keys[i + 1], a = i > 0 ? keys[i - 1] : p, b = i + 2 <= last ? keys[i + 2] : q;
		float u = (t - p[0]) / (q[0] - p[0]);
		boolean curve = p[4] > 0 || q[4] > 0;

		for (int c = 1; c <= 3; c++)
			out[c - 1] = curve ? 0.5f * (2 * p[c] + (q[c] - a[c]) * u + (2 * a[c] - 5 * p[c] + 4 * q[c] - b[c]) * u * u + (3 * p[c] - a[c] - 3 * q[c] + b[c]) * u * u * u) : p[c] + (q[c] - p[c]) * u;
	}

	/** Passe d'une pose à l'autre ; {@code cut} : os qui changent d'un coup (éclair, cellule). */
	static Map<String, Bone> blend(Map<String, Bone> from, Map<String, Bone> to, float k, java.util.Set<String> cut) {
		Map<String, Bone> result = new HashMap<>();
		java.util.Set<String> names = new java.util.HashSet<>(from.keySet());
		names.addAll(to.keySet());

		for (String name : names) {
			Bone a = from.getOrDefault(name, REST), b = to.getOrDefault(name, REST);

			if (cut.contains(name)) {
				result.put(name, b);
				continue;
			}

			Bone mix = new Bone();

			for (int c = 0; c < 3; c++) {
				mix.pos[c] = a.pos[c] + (b.pos[c] - a.pos[c]) * k;
				mix.rot[c] = a.rot[c] + (b.rot[c] - a.rot[c]) * k;
				mix.scale[c] = a.scale[c] + (b.scale[c] - a.scale[c]) * k;
			}

			result.put(name, mix);
		}

		return result;
	}

	static final Bone REST = new Bone();

	/** Place le repère sur cet os du fusil (chaîne racine, arme, canon…), en blocs, comme le fait GeckoLib. */
	static void enter(PoseStack stack, Map<String, Bone> pose, String... chain) {
		float px = 0, py = 0, pz = 0;

		for (String name : chain) {
			Joint joint = JOINTS.get(name);
			Bone bone = pose.getOrDefault(name, REST);
			float x = -joint.pivot()[0], y = joint.pivot()[1], z = joint.pivot()[2];
			stack.translate((x - px - bone.pos[0]) / 16, (y - py + bone.pos[1]) / 16, (z - pz + bone.pos[2]) / 16);
			stack.mulPose(new Quaternionf().rotationZYX(rad(joint.rotation()[2] + bone.rot[2]), -rad(joint.rotation()[1] + bone.rot[1]), -rad(joint.rotation()[0] + bone.rot[0])));
			px = x;
			py = y;
			pz = z;
		}
	}

	static float rad(float degrees) {
		return degrees * ((float)Math.PI / 180);
	}
}
