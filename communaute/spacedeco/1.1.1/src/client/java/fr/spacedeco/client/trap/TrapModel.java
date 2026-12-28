package fr.spacedeco.client.trap;

import com.mojang.blaze3d.platform.Transparency;
import com.mojang.serialization.MapCodec;
import com.spacecraft.client.render.connected.PaintView;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.Footprint;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.paint.PaintFinish;
import fr.spacedeco.SpaceDeco;
import fr.spacedeco.trap.TrapBlock;
import fr.spacedeco.trap.TrapPanel;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * Le bloc immobile : la trappe fermée, ou son cadre seul dès qu'elle bouge. Les faces d'une case ne sont faites qu'à la première
 * fois qu'on la voit dans ce sens, puis partagées : un monde sans trappe ne paie rien.
 */
public final class TrapModel implements BlockStateModel {
	private static final Vector3fc CENTER = new Vector3f(0.5F, 0.5F, 0.5F);

	/** Les textures d'un modèle, prêtes à poser. */
	private record Look(Material.Baked style, Material.Baked ring, Material.Baked shaft, Material.Baked side, Material.Baked relief, TrapSkins skins) {
		Material.Baked of(int sprite) {
			return switch (sprite) {
				case TrapMesh.RING -> ring;
				case TrapMesh.SHAFT -> shaft;
				case TrapMesh.SIDE -> side;
				default -> style;
			};
		}
	}

	private final TrapBlock block;
	private final Look look;
	private final ShapeOrientation orientation;
	private final int part;
	private final boolean closed;
	/** Le dessin de chaque finition de peinture, fait la première fois qu'on la voit. */
	private final AtomicReferenceArray<BlockStateModelPart> made = new AtomicReferenceArray<>(PaintFinish.values().length);

	private TrapModel(TrapBlock block, Look look, ShapeOrientation orientation, int part, boolean closed) {
		this.block = block;
		this.look = look;
		this.orientation = orientation;
		this.part = part;
		this.closed = closed;
	}

	static void register() {
		CustomUnbakedBlockStateModel.register(Unbaked.ID, Unbaked.CODEC);
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
		output.add(part(PaintFinish.STANDARD));
	}

	/** Dans le monde : le dessin de la finition de cette case. */
	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
		Predicate<@Nullable Direction> cullTest) {
		BlockStateModelPart part = part(finish(level, pos, state));
		if (level == BlockAndTintGetter.EMPTY) {
			part.emitQuads(emitter, cullTest);
			return;
		}
		int front = frontLight(level, pos), back = backLight(level, pos);
		Direction up = orientation.up();
		emitter.pushTransform(quad -> {
			if (quad.cullFace() == null && quad.lightFace().getAxis() != up.getAxis()) {
				int axis = up.getAxis().ordinal();
				float middle = (quad.posByIndex(0, axis) + quad.posByIndex(1, axis) + quad.posByIndex(2, axis) + quad.posByIndex(3, axis)) / 4;
				quad.minLightmap(wallLight(up, middle, front, back));
			}
			return true;
		});
		part.emitQuads(emitter, cullTest);
		emitter.popTransform();
	}

	private int frontLight(BlockAndTintGetter level, BlockPos pos) {
		return LightCoordsUtil.getLightCoords(level, pos.relative(orientation.up()));
	}

	private int backLight(BlockAndTintGetter level, BlockPos pos) {
		return LightCoordsUtil.getLightCoords(level, pos.relative(orientation.up().getOpposite()));
	}

	/**
	 * Le côté d'un relief prend la lumière du devant de la trappe, ou du derrière : le jeu lui donnerait celle du bloc d'à côté, qui est plein,
	 * donc noire dès que la trappe est dans un sol ou un mur.
	 */
	private static int wallLight(Direction up, float middle, int front, int back) {
		float height = up.getAxisDirection() == Direction.AxisDirection.POSITIVE ? middle : 1 - middle;
		return height > 0.55F ? front : height < 0.45F ? back : LightCoordsUtil.max(front, back);
	}

	/** La même lumière à bord d'un vaisseau, où les faces passent une par une. */
	public BlockQuadOutput lit(BlockQuadOutput output, BlockAndTintGetter level, BlockPos pos) {
		int front = frontLight(level, pos), back = backLight(level, pos);
		Direction up = orientation.up();
		return (x, y, z, quad, instance) -> {
			Direction.Axis side = quad.direction().getAxis();
			float edge = quad.position(0).get(side.ordinal());
			// Les flancs, tout au bord du bloc, gardent la leur.
			if (side != up.getAxis() && edge > 0.001F && edge < 0.999F) {
				int axis = up.getAxis().ordinal();
				float middle = (quad.position(0).get(axis) + quad.position(1).get(axis) + quad.position(2).get(axis) + quad.position(3).get(axis)) / 4;
				int light = wallLight(up, middle, front, back);
				for (int corner = 0; corner < 4; corner++) {
					instance.setLightCoords(corner, LightCoordsUtil.max(instance.getLightCoords(corner), light));
				}
			}
			output.put(x, y, z, quad, instance);
		};
	}

	/** À bord d'un vaisseau : pareil, sous la forme d'un modèle ordinaire. */
	public BlockStateModel in(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		PaintFinish finish = finish(level, pos, state);
		return finish == PaintFinish.STANDARD ? this : new SingleVariant(part(finish));
	}

	private static PaintFinish finish(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		PaintView view = level == BlockAndTintGetter.EMPTY ? null : PaintView.of(level);
		return view == null ? PaintFinish.STANDARD : TrapSkins.finish(state, view.paint(pos));
	}

	private BlockStateModelPart part(PaintFinish finish) {
		BlockStateModelPart part = made.get(finish.ordinal());
		if (part == null) {
			part = make(finish);
			made.set(finish.ordinal(), part);
		}
		return part;
	}

	@Override
	public Material.Baked particleMaterial() {
		return look.side;
	}

	@Override
	@BakedQuad.MaterialFlags
	public int materialFlags() {
		return block.style.glazed() ? BakedQuad.FLAG_TRANSLUCENT : 0;
	}

	private BlockStateModelPart make(PaintFinish finish) {
		Footprint footprint = block.spec().footprint();
		int cx = footprint.x(part), cz = footprint.z(part);
		TrapMesh mesh = TrapMesh.of(block);
		List<List<TrapMesh.Face>> cells = closed ? mesh.closed : mesh.frame;
		QuadCollection.Builder quads = new QuadCollection.Builder();
		if (!cells.isEmpty()) {
			for (TrapMesh.Face face : cells.get(cz * block.size + cx)) {
				add(face, cx, cz, finish, quads::addUnculledFace);
			}
		}
		for (int edge = 0; edge < 4; edge++) {
			if ((edge < 2 ? cz : cx) == (edge % 2 == 0 ? 0 : block.size - 1)) {
				add(TrapMesh.side(cx, cz, edge, block.size), cx, cz, finish, quad -> quads.addCulledFace(quad.direction(), quad));
			}
		}
		return new SimpleModelWrapper(quads.build(), false, look.side);
	}

	/** Une face, avec sa finition s'il y en a une : la texture de SpaceCraft, ses reflets, puis les joints et les arêtes de la trappe. */
	private void add(TrapMesh.Face face, int cx, int cz, PaintFinish finish, Consumer<BakedQuad> output) {
		TrapMesh.Skin skin = finish == PaintFinish.STANDARD ? null : face.skin();
		if (skin == null) {
			boolean lit = face.matter() == TrapMesh.GLOW || face.matter() == TrapMesh.LAMP;
			output.accept(quad(face, cx, cz, look.of(face.sprite()), face.uv(), face.matter() == TrapMesh.GLASS ? Transparency.TRANSLUCENT
				: face.sprite() == TrapMesh.RING ? Transparency.TRANSPARENT : Transparency.NONE, face.matter(), lit ? 13 : 0));
			return;
		}
		output.accept(quad(face, cx, cz, look.skins.baseOf(finish, skin.free()), skin.uv(), Transparency.NONE, TrapTints.FINISH, finish.emission()));
		Material.Baked over = look.skins.overOf(finish, skin.free());
		if (over != null) {
			output.accept(quad(face, cx, cz, over, skin.uv(), Transparency.TRANSPARENT, -1, finish.emission()));
		}
		if (skin.relief()) {
			output.accept(quad(face, cx, cz, look.relief, face.uv(), Transparency.TRANSPARENT, face.matter(), finish.emission()));
		}
	}

	/** Une face, tournée dans le sens de la trappe. */
	private BakedQuad quad(TrapMesh.Face face, int cx, int cz, Material.Baked material, float[] points, Transparency transparency, int tint, int emission) {
		Vector3fc[] at = new Vector3fc[4];
		long[] uv = new long[4];
		TextureAtlasSprite sprite = material.sprite();
		Vector3d turned = new Vector3d();
		for (int i = 0; i < 4; i++) {
			orientation.rotation().transform(face.at()[i * 3] / TrapMesh.P - cx - 0.5, face.at()[i * 3 + 1] / TrapMesh.P - 0.5,
				face.at()[i * 3 + 2] / TrapMesh.P - cz - 0.5, turned);
			at[i] = new Vector3f((float) turned.x, (float) turned.y, (float) turned.z).add(CENTER);
			uv[i] = UVPair.pack(sprite.getU(points[i * 2]), sprite.getV(points[i * 2 + 1]));
		}
		return new BakedQuad(at[0], at[1], at[2], at[3], uv[0], uv[1], uv[2], uv[3], facing(at),
			BakedQuad.MaterialInfo.of(material, transparency, tint, emission == 0, emission));
	}

	private static Direction facing(Vector3fc[] at) {
		Vector3f a = new Vector3f(at[1]).sub(at[0]), b = new Vector3f(at[2]).sub(at[1]), normal = a.cross(b);
		return Direction.getApproximateNearest(normal.x, normal.y, normal.z);
	}

	/** Une ligne par bloc dans son fichier d'états : tout le reste se déduit de l'état. */
	private static final class Unbaked implements CustomUnbakedBlockStateModel, BlockStateModel.UnbakedRoot {
		static final Identifier ID = SpaceDeco.id("trap");
		static final MapCodec<Unbaked> CODEC = MapCodec.unit(Unbaked::new);

		private record Key(boolean closed, ShapeOrientation orientation, int part) {
		}

		private final Map<Object, BlockStateModel> made = new ConcurrentHashMap<>();
		private volatile @Nullable Look look;

		@Override
		public MapCodec<Unbaked> codec() {
			return CODEC;
		}

		@Override
		public void resolveDependencies(Resolver resolver) {
			// Les squelettes de SpaceCraft, qu'on ne copie pas : on les cite.
			for (int mask = 1; mask < 64; mask++) {
				resolver.markDependency(cage(mask));
			}
		}

		private static Identifier cage(int mask) {
			return Identifier.fromNamespaceAndPath("spacecraft", "block/construction_frame_cage_" + mask);
		}

		@Override
		public BlockStateModel.UnbakedRoot asRoot() {
			return this;
		}

		@Override
		public BlockStateModel bake(ModelBaker baker) {
			throw new UnsupportedOperationException("une trappe se dessine selon son état");
		}

		@Override
		public BlockStateModel bake(BlockState state, ModelBaker baker) {
			if (!(state.getBlock() instanceof TrapBlock block)) {
				return new SingleVariant(baker.missingBlockModelPart());
			}
			ShapeOrientation orientation = FootprintBlock.orientation(state);
			int part = block.part(state);
			if (BuildStage.of(state) == BuildStage.FRAME) {
				int mask = block.spec().footprint().cageMask(orientation, part);
				return made.computeIfAbsent(mask, key -> new SingleVariant(SimpleModelWrapper.bake(baker, cage(mask), BlockModelRotation.IDENTITY)));
			}
			Look look = this.look;
			if (look == null) {
				this.look = look = new Look(material(baker, block.style.getSerializedName() + "_" + block.size), material(baker, "ring_" + block.size),
					material(baker, "shaft"), material(baker, "side"),
					material(baker, block.style.getSerializedName() + "_" + block.size + "_relief"), baker.compute(new TrapSkins.Key()));
			}
			Look found = look;
			return made.computeIfAbsent(new Key(state.getValue(TrapBlock.PANEL) == TrapPanel.CLOSED, orientation, part),
				key -> new TrapModel(block, found, orientation, part, ((Key) key).closed));
		}

		private static Material.Baked material(ModelBaker baker, String name) {
			return baker.materials().get(new Material(SpaceDeco.id("block/trap/" + name)), () -> "spacedeco:trap");
		}

		/** Deux états qui se ressemblent n'obligent pas à refaire le morceau de monde. */
		@Override
		public Object visualEqualityGroup(BlockState state) {
			TrapBlock block = (TrapBlock) state.getBlock();
			return List.of(this, BuildStage.of(state), state.getValue(TrapBlock.PANEL) == TrapPanel.CLOSED, FootprintBlock.orientation(state), block.part(state));
		}
	}
}
