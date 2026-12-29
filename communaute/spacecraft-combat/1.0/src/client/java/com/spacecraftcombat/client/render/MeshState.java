package com.spacecraftcombat.client.render;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** État de bloc à maillage libre : cuit une fois droit, puis tourné à la première utilisation d'une des 24 orientations. */
public record MeshState(Variant variant) implements CustomUnbakedBlockStateModel {
	public static final MapCodec<MeshState> CODEC = Variant.MAP_CODEC.xmap(MeshState::new, MeshState::variant);

	@Override
	public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
		return CODEC;
	}

	@Override
	public void resolveDependencies(Resolver resolver) {
		variant.resolveDependencies(resolver);
	}

	@Override
	public BlockStateModel bake(ModelBaker baker) {
		ResolvedModel model = baker.getModel(variant.modelLocation());
		TextureSlots slots = model.getTopTextureSlots();
		return new Turned(model.bakeTopGeometry(slots, baker, BlockModelRotation.IDENTITY), model.resolveParticleMaterial(slots, baker),
			variant.modelState().asModelState().transformation().getMatrix());
	}

	private static final class Turned implements BlockStateModel, BlockStateModelPart {
		private final QuadCollection upright;
		private final Material.Baked particle;
		private final Matrix4fc rotation;
		private volatile @Nullable List<BakedQuad> quads;

		Turned(QuadCollection upright, Material.Baked particle, Matrix4fc rotation) {
			this.upright = upright;
			this.particle = particle;
			this.rotation = rotation;
		}

		@Override
		public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
			parts.add(this);
		}

		@Override
		public List<BakedQuad> getQuads(@Nullable Direction face) {
			if (face != null) {
				return List.of();
			}
			List<BakedQuad> known = quads;
			if (known == null) {
				known = new ArrayList<>();
				for (BakedQuad quad : upright.getAll()) {
					known.add(turn(quad));
				}
				quads = known = List.copyOf(known);
			}
			return known;
		}

		private BakedQuad turn(BakedQuad quad) {
			Vector3f[] p = new Vector3f[4];
			for (int i = 0; i < 4; i++) {
				p[i] = rotation.transformPosition(new Vector3f(quad.position(i)).sub(0.5F, 0.5F, 0.5F)).add(0.5F, 0.5F, 0.5F);
			}
			Vector3f n = rotation.transformDirection(new Vector3f(quad.direction().getStepX(), quad.direction().getStepY(), quad.direction().getStepZ()));
			return new BakedQuad(p[0], p[1], p[2], p[3], quad.packedUV0(), quad.packedUV1(), quad.packedUV2(), quad.packedUV3(),
				Direction.getApproximateNearest(n.x, n.y, n.z), quad.materialInfo());
		}

		@Override
		public boolean useAmbientOcclusion() {
			return false;
		}

		@Override
		public Material.Baked particleMaterial() {
			return particle;
		}

		@Override
		public int materialFlags() {
			return upright.materialFlags();
		}
	}
}
