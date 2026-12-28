package fr.spacedeco.trap;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.spacecraft.content.block.ConstructibleBehaviour;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.block.multicell.AutoOrientation;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.content.block.multicell.FootprintEntityBlock;
import com.spacecraft.content.block.multicell.MultiCellSpec;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.pressure.AirtightBlock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Une trappe d'un, quatre ou neuf blocs, au sol, au plafond ou au mur. Un clic l'ouvre ou la ferme, accroupi ouvre ses réglages.
 * Le bloc immobile est un modèle ordinaire ; le mouvement est dessiné à part, seulement pendant qu'elle bouge (TrapMotions).
 */
public final class TrapBlock extends FootprintEntityBlock implements AirtightBlock {
	public static final EnumProperty<TrapPanel> PANEL = EnumProperty.create("panel", TrapPanel.class);
	public static final MapCodec<TrapBlock> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(propertiesCodec(),
		TrapStyle.CODEC.fieldOf("style").forGetter(block -> block.style), Codec.INT.fieldOf("size").forGetter(block -> block.size))
		.apply(i, TrapBlock::new));
	/** Presque un cube : on ne passe pas, mais la lumière de la case éclaire l'intérieur du passage. */
	private static final VoxelShape MOVING = Shapes.box(0, 0.03, 0, 1, 1, 1);
	/** Fermée, la moitié du dessous arrête la lumière : le jour n'entre pas dans la pièce, et chaque côté garde son éclairage. */
	private static final VoxelShape[] SHADE = new VoxelShape[6];

	static {
		for (Direction side : Direction.values()) {
			double x = side.getStepX() * 0.5, y = side.getStepY() * 0.5, z = side.getStepZ() * 0.5;
			SHADE[side.ordinal()] = Shapes.box(Math.max(0, x), Math.max(0, y), Math.max(0, z), 1 + Math.min(0, x), 1 + Math.min(0, y), 1 + Math.min(0, z));
		}
	}

	public final TrapStyle style;
	public final int size;

	public TrapBlock(Properties properties, TrapStyle style, int size) {
		super(properties, spec(style, size));
		this.style = style;
		this.size = size;
		registerDefaultState(defaultBlockState().setValue(PANEL, TrapPanel.CLOSED));
	}

	/** L'empreinte, avec le cadre comme collision : c'est ce qui reste une fois ouverte. */
	private static MultiCellSpec spec(TrapStyle style, int size) {
		double w = size * 16.0, rim = size == 1 ? 2.0 : 2.5;
		List<double[]> boxes = new ArrayList<>(List.of(new double[] {0, 0, w, rim}, new double[] {0, w - rim, w, w},
			new double[] {0, rim, rim, w - rim}, new double[] {w - rim, rim, w, w - rim}));
		if (style.round) {
			// Les coins d'un passage rond, en marches d'escalier.
			double radius = w / 2 - rim, step = size == 1 ? 2.0 : 3.0;
			for (double z = rim; z < w / 2 - 0.5; z += step) {
				double far = w / 2 - Math.min(z + step * 0.7, w / 2);
				double in = w / 2 - Math.sqrt(Math.max(0, radius * radius - far * far));
				if (in > rim + 0.4) {
					double end = Math.min(z + step, w / 2);
					boxes.addAll(List.of(new double[] {rim, z, in, end}, new double[] {w - in, z, w - rim, end},
						new double[] {rim, w - end, in, w - z}, new double[] {w - in, w - end, w - rim, w - z}));
				}
			}
		}
		MultiCellSpec.Builder builder = MultiCellSpec.box(size, 1, size).upright();
		for (double[] box : boxes) {
			builder.collision(box[0], 0, box[1], box[2], 16, box[3]);
		}
		return builder.build();
	}

	/** Durée de l'ouverture, en ticks : une image du dessin par tick. */
	public int steps() {
		return 8 + size * 2;
	}

	@Override
	protected MapCodec<TrapBlock> codec() {
		return CODEC;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(PANEL);
	}

	@Override
	protected BlockEntity newMainBlockEntity(BlockPos pos, BlockState state) {
		return new TrapBlockEntity(pos, state);
	}

	/** Regard vers le bas ou le haut : à plat, au sol ou au plafond. Regard droit devant : debout, dans un mur. */
	@Override
	public ShapeOrientation autoOrientation(BlockPlaceContext context) {
		Direction out = context.getNearestLookingDirection().getOpposite();
		return AutoOrientation.of(out.getAxis().isVertical() ? context.getHorizontalDirection() : Direction.UP, out);
	}

	static boolean closed(BlockState state) {
		return state.getValue(PANEL) == TrapPanel.CLOSED;
	}

	// ---------------------------------------------------------------- formes, air et lumière

	@Override
	public int airtightFaces(BlockState state) {
		return closed(state) ? ALL_FACES : 0;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(PANEL) == TrapPanel.OPEN ? super.getShape(state, level, pos, context) : Shapes.block();
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(PANEL)) {
			case CLOSED -> Shapes.block();
			case MOVING -> MOVING;
			case OPEN -> super.getCollisionShape(state, level, pos, context);
		};
	}

	@Override
	protected VoxelShape getOcclusionShape(BlockState state) {
		return closed(state) && !style.glazed() && BuildStage.isOperational(state) ? SHADE[FootprintBlock.orientation(state).base().ordinal()] : Shapes.empty();
	}

	@Override
	protected boolean useShapeForLightOcclusion(BlockState state) {
		return closed(state);
	}

	@Override
	protected int getLightDampening(BlockState state) {
		return closed(state) ? 1 : 0;
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return !closed(state);
	}

	// ---------------------------------------------------------------- commandes

	@Override
	protected InteractionResult useMain(GridContext context, BlockState state, BlockPos pos, BlockPos clicked, Player player, BlockHitResult hit) {
		if (openConfigOnSneak(context, pos, player)) {
			return InteractionResult.SUCCESS;
		}
		if (!context.isFunctional(pos)) {
			ConstructibleBehaviour.notFunctionalMessage(context, state, pos, player);
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer server && LogicPermissions.checkConfigure(server, context, pos)
			&& context.getBlockEntity(pos) instanceof TrapBlockEntity trap) {
			trap.command(context, !trap.isOpen(), server);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, @Nullable Orientation orientation, boolean moved) {
		super.neighborChanged(state, level, pos, neighbor, orientation, moved);
		if (!level.isClientSide() && !(neighbor instanceof TrapBlock) && level.getBlockEntity(mainCell(state, pos)) instanceof TrapBlockEntity trap) {
			trap.signalChanged();
		}
	}
}
