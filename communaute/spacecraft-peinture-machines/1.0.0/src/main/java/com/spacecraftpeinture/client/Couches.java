// SpaceCraft Peinture Machines - addon créé par Feroz. Nécessite le mod SpaceCraft (par Oxilac), non inclus.
package com.spacecraftpeinture.client;

import com.mojang.blaze3d.platform.Transparency;
import com.spacecraft.paint.PaintFinish;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

/** Un quad d'une machine, remplacé par ses couches peintes : coque à teinter ou finition, puis détails d'origine par-dessus. */
final class Couches {
	/** Indice de teinte que {@code PaintedPart} colore ; −1 : gardé tel quel. */
	private static final int TINT = 0, PLAIN = -1;
	/** Finitions dont le reflet couvre toute la face, comme sur une armure entourée d'autres. */
	private static final Set<PaintFinish> SHINY = EnumSet.of(PaintFinish.CHROME, PaintFinish.CERAMIC, PaintFinish.PEARL, PaintFinish.RUST);

	private Couches() {
	}

	static void add(BakedQuad quad, PaintFinish finish, int parity, List<BakedQuad> output) {
		BakedQuad.MaterialInfo info = quad.materialInfo();
		// Lueurs, uranium, écrans, hélices (que SpaceCraft anime à part) et verre : jamais peints.
		if (info.lightEmission() > 0 || info.isTinted() || info.layer() == ChunkSectionLayer.TRANSLUCENT) {
			output.add(quad);
			return;
		}
		TextureAtlasSprite source = info.sprite();
		Identifier name = source.contents().name();
		Coques.Plan plan = Coques.plan(name);
		if (plan == null) {
			output.add(new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), quad.packedUV0(), quad.packedUV1(),
				quad.packedUV2(), quad.packedUV3(), quad.direction(),
				new BakedQuad.MaterialInfo(source, info.layer(), info.itemRenderType(), TINT, info.shade(), 0)));
			return;
		}
		int[] counts = count(quad, source, plan);
		if (counts[Coques.COQUE] + counts[Coques.CREUX] == 0) {
			output.add(quad);
			return;
		}
		// Une finition est pleine : elle boucherait les trous d'une texture ajourée, qui prend donc la couleur seule. Le néon du mod n'éclaire
		// que le bord des grandes surfaces et laisserait la machine noire : ici, c'est toute la coque qui luit.
		if (finish == PaintFinish.STANDARD || finish == PaintFinish.NEON || counts[Coques.VIDE] > 0) {
			output.add(moved(quad, source, sprite(Coques.sprite("coque", name)), TINT, finish.emission()));
			if (counts[Coques.DETAIL] > 0) {
				output.add(moved(quad, source, sprite(Coques.sprite("details", name)), PLAIN, 0));
			}
			return;
		}
		String texture = "block/paint/" + finish.name().toLowerCase(Locale.ROOT);
		output.add(projected(quad, sprite(Identifier.fromNamespaceAndPath("spacecraft", texture + (finish.framed() ? "_00" : "_alone"))), TINT,
			finish.emission(), parity));
		if (SHINY.contains(finish)) {
			output.add(projected(quad, sprite(Identifier.fromNamespaceAndPath("spacecraft", texture + "_alone_overlay")), PLAIN, finish.emission(), parity));
		}
		if (counts[Coques.DETAIL] + counts[Coques.CREUX] > 0) {
			output.add(moved(quad, source, sprite(Coques.sprite("relief", name)), PLAIN, 0));
		}
	}

	private static TextureAtlasSprite sprite(Identifier id) {
		return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.BLOCKS).getSprite(id);
	}

	private static BakedQuad.MaterialInfo material(TextureAtlasSprite sprite, int tint, boolean shade, int emission) {
		Transparency transparency = sprite.contents().transparency();
		return BakedQuad.MaterialInfo.of(new Material.Baked(sprite, false), transparency, tint, shade, emission);
	}

	private static int[] count(BakedQuad quad, TextureAtlasSprite source, Coques.Plan plan) {
		float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
		for (int i = 0; i < 4; i++) {
			float u = u(quad.packedUV(i), source), v = v(quad.packedUV(i), source);
			u0 = Math.min(u0, u);
			u1 = Math.max(u1, u);
			v0 = Math.min(v0, v);
			v1 = Math.max(v1, v);
		}
		return plan.count(u0, v0, u1, v1);
	}

	private static float u(long uv, TextureAtlasSprite sprite) {
		return (UVPair.unpackU(uv) - sprite.getU0()) / (sprite.getU1() - sprite.getU0());
	}

	private static float v(long uv, TextureAtlasSprite sprite) {
		return (UVPair.unpackV(uv) - sprite.getV0()) / (sprite.getV1() - sprite.getV0());
	}

	/** Le même quad, avec la même zone d'une autre texture. */
	private static BakedQuad moved(BakedQuad quad, TextureAtlasSprite from, TextureAtlasSprite to, int tint, int emission) {
		long[] uv = new long[4];
		for (int i = 0; i < 4; i++) {
			uv[i] = UVPair.pack(to.getU(u(quad.packedUV(i), from)), to.getV(v(quad.packedUV(i), from)));
		}
		return with(quad, uv, material(to, tint, quad.materialInfo().shade(), emission));
	}

	/** Le même quad, couvert d'une finition : elle est projetée sur sa face et, comme sur les armures, s'étale sur 2 × 2 blocs. */
	private static BakedQuad projected(BakedQuad quad, TextureAtlasSprite to, int tint, int emission, int parity) {
		Direction.Axis axis = quad.direction().getAxis();
		int x = parity & 1, y = parity >> 1 & 1, z = parity >> 2;
		long[] uv = new long[4];
		for (int i = 0; i < 4; i++) {
			Vector3fc at = quad.position(i);
			float u = axis == Direction.Axis.X ? z + at.z() : x + at.x();
			float v = axis == Direction.Axis.Y ? z + at.z() : y + 1 - at.y();
			uv[i] = UVPair.pack(to.getU(Math.clamp(u / 2, 0.0F, 1.0F)), to.getV(Math.clamp(v / 2, 0.0F, 1.0F)));
		}
		return with(quad, uv, material(to, tint, quad.materialInfo().shade(), emission));
	}

	private static BakedQuad with(BakedQuad quad, long[] uv, BakedQuad.MaterialInfo material) {
		return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(), uv[0], uv[1], uv[2], uv[3], quad.direction(), material);
	}
}
