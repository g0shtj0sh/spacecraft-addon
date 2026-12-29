package com.spacecraftcombat.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Transparency;
import java.util.Map;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Maillage libre ({@code "fabric:type": "spacecraft_combat:mesh"}) : deux listes de faces, l'une éclairée et l'autre lumineuse. */
public record MeshModel(@Nullable Identifier parent, TextureSlots.Data textureSlots, UnbakedGeometry geometry) implements UnbakedModel {
	public static MeshModel read(JsonObject json) {
		TextureSlots.Data.Builder slots = new TextureSlots.Data.Builder();
		if (json.has("textures")) {
			for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("textures").entrySet()) {
				String value = entry.getValue().getAsString();
				if (value.startsWith("#")) {
					slots.addReference(entry.getKey(), value.substring(1));
				} else {
					slots.addTexture(entry.getKey(), new Material(Identifier.parse(value)));
				}
			}
		}
		Identifier parent = json.has("parent") ? Identifier.parse(GsonHelper.getAsString(json, "parent")) : null;
		// Sans faces propres (variante abîmée), la géométrie du parent sert avec ces textures.
		UnbakedGeometry geometry = json.has("skin") ? new Mesh(quads(json, "skin"), quads(json, "glow")) : null;
		return new MeshModel(parent, slots.build(), geometry);
	}

	@Override
	public Boolean ambientOcclusion() {
		return false;
	}

	static float[][] quads(JsonObject json, String key) {
		JsonArray list = json.has(key) ? json.getAsJsonArray(key) : new JsonArray();
		float[][] quads = new float[list.size()][20];
		for (int i = 0; i < quads.length; i++) {
			JsonArray values = list.get(i).getAsJsonArray();
			for (int j = 0; j < 20; j++) {
				quads[i][j] = values.get(j).getAsFloat();
			}
		}
		return quads;
	}

	/** Normale d'une face de 4 sommets (20 nombres). */
	static Vector3f normal(float[] q) {
		Vector3f a = new Vector3f(q[10] - q[0], q[11] - q[1], q[12] - q[2]);
		Vector3f b = new Vector3f(q[15] - q[5], q[16] - q[6], q[17] - q[7]);
		Vector3f n = a.cross(b);
		return n.lengthSquared() < 1e-12F ? n.set(0, 1, 0) : n.normalize();
	}

	private record Mesh(float[][] skin, float[][] glow) implements UnbakedGeometry {
		@Override
		public QuadCollection bake(TextureSlots slots, ModelBaker baker, ModelState state, ModelDebugName name) {
			QuadCollection.Builder builder = new QuadCollection.Builder();
			add(builder, skin, "skin", slots, baker, state, name, false);
			add(builder, glow, "glow", slots, baker, state, name, true);
			return builder.build();
		}

		private static void add(QuadCollection.Builder builder, float[][] quads, String slot, TextureSlots slots, ModelBaker baker, ModelState state,
			ModelDebugName name, boolean light) {
			if (quads.length == 0 || slots.getMaterial(slot) == null) {
				return;
			}
			Material.Baked material = baker.materials().resolveSlot(slots, slot, name);
			BakedQuad.MaterialInfo info = BakedQuad.MaterialInfo.of(material, Transparency.TRANSPARENT, -1, !light, light ? 15 : 0);
			Matrix4fc matrix = state.transformation().getMatrix();
			for (float[] q : quads) {
				Vector3f[] p = new Vector3f[4];
				long[] uv = new long[4];
				for (int i = 0; i < 4; i++) {
					p[i] = matrix.transformPosition(new Vector3f(q[i * 5] - 0.5F, q[i * 5 + 1] - 0.5F, q[i * 5 + 2] - 0.5F)).add(0.5F, 0.5F, 0.5F);
					uv[i] = UVPair.pack(material.sprite().getU(q[i * 5 + 3]), material.sprite().getV(q[i * 5 + 4]));
				}
				Vector3f n = matrix.transformDirection(normal(q));
				builder.addUnculledFace(new BakedQuad(p[0], p[1], p[2], p[3], uv[0], uv[1], uv[2], uv[3], Direction.getApproximateNearest(n.x, n.y, n.z), info));
			}
		}
	}
}
