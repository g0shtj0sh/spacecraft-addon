package fr.spaceguide;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import com.spacecraft.content.block.multicell.FootprintBlock;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.conveyor.ConveyorConnectable;
import com.spacecraft.paint.Paint;
import com.spacecraft.content.block.ship.CockpitBlock;
import com.spacecraft.ship.control.SeatFrame;
import com.spacecraft.paint.PaintFinish;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Le guide d'un bloc : des étapes, et tout ce qui apparaît dans la scène au fil du temps.
 * On l'écrit comme une petite histoire : step(...) ouvre une étape, et ce qui suit apparaît pendant elle.
 */
public final class Guide {
	static final double FOREVER = 1.0E9;
	/** Énergie, oxygène, hydrogène, objets, danger. */
	public static final int POWER = 0xFFD24A, OXYGEN = 0x57C8FF, HYDROGEN = 0xFF8A5C, GOOD = 0x66E07E, BAD = 0xFF5545, AMBER = 0xFFB000, LOGIC = 0xC58BFF;

	public record Step(String title, String text, double start, double length) {
	}

	record Solid(String group, float x, float y, float z, BlockState state, double start, double end, boolean drop, int paint) {
	}

	record Flow(float[] path, int color, @Nullable ItemStack item, double start, double end, float speed) {
	}

	record Zone(float x0, float y0, float z0, float x1, float y1, float z1, int color, boolean outline, double start, double end) {
	}

	record Flame(String group, float x, float y, float z, Vector3f direction, float size, int color, double start, double end) {
	}

	/** Le joueur, avec sa tenue. pose : « » debout, « vise » bras tendus, « tape » bras qui bat, « assis ». */
	record Actor(String group, float x, float y, float z, float turn, float look, @Nullable ItemStack held, String pose, double start, double end) {
	}

	/** Un objet posé en grand au centre de la scène, qui tourne lentement. */
	record Prop(float x, float y, float z, float size, ItemStack item, double start, double end) {
	}

	record Motion(String group, double start, double end, Function<Float, Matrix4f> at) {
	}

	/** L'objet expliqué ; block vaut AIR si ce n'est pas un bloc. */
	public final Item item;
	public final Block block;
	public final List<String> facts = new ArrayList<>();
	public final List<Item> see = new ArrayList<>();
	public final List<Step> steps = new ArrayList<>();
	final List<Solid> solids = new ArrayList<>();
	final List<Flow> flows = new ArrayList<>();
	final List<Zone> zones = new ArrayList<>();
	final List<Flame> flames = new ArrayList<>();
	final List<Motion> motions = new ArrayList<>();
	final List<Actor> actors = new ArrayList<>();
	final List<Prop> props = new ArrayList<>();
	boolean space;
	float @Nullable [][][] frames;
	/** Angle de départ de la caméra : par défaut, on regarde les faces nord, là où sont les écrans. */
	float view = (float) Math.PI + 0.65F;
	private String group = "";
	private int brush;
	private double delay;

	Guide(Item item) {
		this.item = item;
		this.block = Block.byItem(item);
	}

	public Component name() {
		// Le nom nu : celui du pistolet à peinture, par exemple, ajoute sa couleur du moment.
		return Component.translatable(item.getDescriptionId());
	}

	public double length() {
		return steps.isEmpty() ? 1.0 : steps.getLast().start + steps.getLast().length;
	}

	public int stepAt(double time) {
		for (int i = steps.size() - 1; i > 0; i--) {
			if (time >= steps.get(i).start) {
				return i;
			}
		}
		return 0;
	}

	// ---------------------------------------------------------------- écriture d'une scène

	/** La scène se passe dans le vide : pas de sol. */
	Guide space() {
		space = true;
		return this;
	}

	Guide view(double angle) {
		view = (float) angle;
		return this;
	}

	Guide fact(String text) {
		facts.add(text);
		return this;
	}

	Guide see(String... ids) {
		for (String id : ids) {
			// Un bloc d'un autre addon, absent : on l'oublie, tout simplement.
			Item other = BuiltInRegistries.ITEM.getOptional(id(id)).orElse(Items.AIR);
			if (other != Items.AIR) {
				see.add(other);
			}
		}
		return this;
	}

	/** La durée suit la longueur du texte : on a le temps de lire. */
	Guide step(String title, String text) {
		if (!steps.isEmpty()) {
			// Chaque étape repart avec une scène propre : ses propres flux et ses propres zones.
			delay = steps.getLast().length;
			stopFlows().clearZones();
		}
		steps.add(new Step(title, text, steps.isEmpty() ? 0.0 : length(), Math.max(4.0, 2.0 + text.length() / 17.0)));
		delay = 0.15;
		return this;
	}

	/** Garde les flux et les zones de l'étape précédente. */
	Guide keep() {
		double cut = steps.getLast().start;
		flows.replaceAll(f -> f.end == cut ? new Flow(f.path, f.color, f.item, f.start, FOREVER, f.speed) : f);
		zones.replaceAll(z -> z.end == cut && !z.outline ? new Zone(z.x0, z.y0, z.z0, z.x1, z.y1, z.z1, z.color, false, z.start, FOREVER) : z);
		return this;
	}

	private double now() {
		return steps.getLast().start + delay;
	}

	/** Attend un peu avant la suite, dans la même étape. */
	Guide wait(double seconds) {
		delay += seconds;
		return this;
	}

	/** Les éléments suivants bougent ensemble (voir slide, spin...). */
	Guide in(String name) {
		group = name;
		return this;
	}

	Guide block(double x, double y, double z, String id, String... properties) {
		return put(x, y, z, state(id, properties), true);
	}

	private Guide put(double x, double y, double z, BlockState state, boolean drop) {
		int[] main = main(state);
		solids.add(new Solid(group, (float) x + main[0], (float) y + main[1], (float) z + main[2], state, now(), FOREVER, drop, brush));
		if (drop) {
			delay += 0.09;
		}
		return this;
	}

	/** Une rangée pleine de blocs, bornes comprises. */
	Guide fill(double x0, double y0, double z0, double x1, double y1, double z1, String id, String... properties) {
		BlockState state = state(id, properties);
		double count = (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1);
		for (double y = y0; y <= y1; y++) {
			for (double x = x0; x <= x1; x++) {
				for (double z = z0; z <= z1; z++) {
					solids.add(new Solid(group, (float) x, (float) y, (float) z, state, now(), FOREVER, true, brush));
					delay += Math.min(0.09, 0.9 / count);
				}
			}
		}
		return this;
	}

	/** Change l'état d'un bloc déjà là (porte qui s'ouvre, lampe qui s'allume). */
	Guide change(double x, double y, double z, String id, String... properties) {
		String kept = remove(x, y, z);
		String before = group;
		group = kept;
		put(x, y, z, state(id, properties), false);
		group = before;
		return this;
	}

	/** Les blocs suivants sont peints (0xRRGGBB) ; -1 : plus de peinture. */
	Guide brush(int rgb, String finish) {
		brush = rgb < 0 ? 0 : Paint.of(rgb, PaintFinish.valueOf(finish));
		return this;
	}

	/** Repeint sur place des blocs déjà là, un par un. */
	Guide paint(double x0, double y0, double z0, double x1, double y1, double z1, double pause) {
		for (double y = y1; y >= y0; y--) {
			for (double x = x0; x <= x1; x++) {
				for (double z = z0; z <= z1; z++) {
					for (int i = solids.size() - 1; i >= 0; i--) {
						Solid s = solids.get(i);
						if (s.x == (float) x && s.y == (float) y && s.z == (float) z && s.end == FOREVER) {
							solids.set(i, new Solid(s.group, s.x, s.y, s.z, s.state, s.start, now(), s.drop, s.paint));
							solids.add(new Solid(s.group, s.x, s.y, s.z, s.state, now(), FOREVER, false, brush));
							delay += pause;
							break;
						}
					}
				}
			}
		}
		return this;
	}

	/** Le joueur entre en scène, ou change de place et de geste. turn : degrés, 0 = tourné vers le nord ; look : degrés vers le bas. */
	Guide player(double x, double y, double z, double turn, double look, String held, String pose) {
		leave();
		actors.add(new Actor(group, (float) x + 0.5F, (float) y, (float) z + 0.5F, (float) turn, (float) look, held.isEmpty() ? null : new ItemStack(item(held)), pose, now(), FOREVER));
		return this;
	}

	/** Le joueur s'assoit sur le siège posé là, à la hauteur prévue par SpaceCraft. */
	Guide sit(double x, double y, double z) {
		for (Solid s : solids) {
			int[] main = main(s.state);
			if (s.x == (float) x + main[0] && s.y == (float) y + main[1] && s.z == (float) z + main[2] && s.end == FOREVER) {
				var eye = SeatFrame.eyeLocal(BlockPos.ZERO, s.state, new Vector3d());
				double feet = s.y + eye.y - 1.62;
				leave();
				actors.add(new Actor(s.group, (float) (s.x + eye.x), (float) feet, (float) (s.z + eye.z), 0.0F, 5.0F, null, s.state.getBlock() instanceof CockpitBlock ? "cabine" : "assis", now(), FOREVER));
				return this;
			}
		}
		throw new IllegalArgumentException("pas de siège en " + x + " " + y + " " + z);
	}

	Guide leave() {
		actors.replaceAll(a -> a.end == FOREVER ? new Actor(a.group, a.x, a.y, a.z, a.turn, a.look, a.held, a.pose, a.start, now()) : a);
		return this;
	}

	/** L'objet en grand ; il s'en va avec putAway(). */
	Guide show(double x, double y, double z, double size, String id) {
		props.add(new Prop((float) x + 0.5F, (float) y + 0.5F, (float) z + 0.5F, (float) size, new ItemStack(item(id)), now(), FOREVER));
		delay += 0.12;
		return this;
	}

	Guide putAway() {
		props.replaceAll(p -> p.end == FOREVER ? new Prop(p.x, p.y, p.z, p.size, p.item, p.start, now()) : p);
		return this;
	}

	/**
	 * Un gros bloc se place par le coin de sa plus petite case, quelle que soit la case que SpaceCraft prend comme repère :
	 * c'est l'écart entre les deux.
	 */
	static int[] main(BlockState state) {
		int[] shift = new int[3];
		if (state.getBlock() instanceof FootprintBlock) {
			for (MultiCellBlock.Cell cell : MultiCellBlock.secondaries(state, BlockPos.ZERO)) {
				shift[0] = Math.max(shift[0], -cell.pos().getX());
				shift[1] = Math.max(shift[1], -cell.pos().getY());
				shift[2] = Math.max(shift[2], -cell.pos().getZ());
			}
		}
		return shift;
	}

	/** Les cases occupées à un instant, dans le repère de chaque groupe. */
	Map<BlockPos, BlockState> cells(String name, double time) {
		Map<BlockPos, BlockState> cells = new HashMap<>();
		for (Solid s : solids) {
			if (s.group.equals(name) && time >= s.start && time < s.end) {
				BlockPos at = BlockPos.containing(s.x + 0.01, s.y + 0.01, s.z + 0.01);
				cells.put(at, s.state);
				MultiCellBlock.secondaries(s.state, at).forEach(cell -> cells.put(cell.pos(), cell.state()));
			}
		}
		return cells;
	}

	/** Un tube tend ses bras vers les blocs où il se branche vraiment, avec la règle de SpaceCraft. */
	static BlockState connect(BlockState tube, BlockPos at, Map<BlockPos, BlockState> cells) {
		for (Direction side : Direction.values()) {
			BlockState other = cells.get(at.relative(side));
			tube = tube.setValue(com.spacecraft.content.block.logistics.ConveyorTubeBlock.PROPERTY_BY_DIRECTION.get(side),
				other != null && ConveyorConnectable.linked(tube, side, other));
		}
		return tube;
	}

	String remove(double x, double y, double z) {
		for (int i = solids.size() - 1; i >= 0; i--) {
			Solid s = solids.get(i);
			int[] main = main(s.state);
			if (s.x == (float) x + main[0] && s.y == (float) y + main[1] && s.z == (float) z + main[2] && s.end == FOREVER) {
				solids.set(i, new Solid(s.group, s.x, s.y, s.z, s.state, s.start, now(), s.drop, s.paint));
				return s.group;
			}
		}
		return "";
	}

	Guide gone(double x, double y, double z) {
		remove(x, y, z);
		delay += 0.12;
		return this;
	}

	/** Un tube de convoyeur ; sides : n, s, e, w, u, d. */
	Guide tube(double x, double y, double z, String sides) {
		String[] names = {"north", "south", "east", "west", "up", "down"};
		String[] properties = new String[6];
		for (int i = 0; i < 6; i++) {
			properties[i] = names[i] + "=" + (sides.indexOf(names[i].charAt(0)) >= 0);
		}
		return block(x, y, z, "conveyor_tube", properties);
	}

	/** Des points lumineux qui suivent un chemin (centre des blocs). */
	Guide flow(int color, double... path) {
		flows.add(new Flow(centers(path), color, null, now(), FOREVER, 2.2F));
		return this;
	}

	/** Des objets qui suivent un chemin. */
	Guide items(String item, double... path) {
		flows.add(new Flow(centers(path), 0, new ItemStack(item(item)), now(), FOREVER, 1.5F));
		return this;
	}

	/** Des tirs : rapides, d'un point à un autre. */
	Guide shots(int color, double... path) {
		flows.add(new Flow(centers(path), color, null, now(), FOREVER, 9.0F));
		return this;
	}

	/** Coupe tous les flux en cours. */
	Guide stopFlows() {
		flows.replaceAll(f -> f.end == FOREVER ? new Flow(f.path, f.color, f.item, f.start, now(), f.speed) : f);
		return this;
	}

	private static float[] centers(double... path) {
		float[] at = new float[path.length];
		for (int i = 0; i < path.length; i++) {
			at[i] = (float) path[i] + 0.5F;
		}
		return at;
	}

	Guide zone(int color, double x0, double y0, double z0, double x1, double y1, double z1) {
		zones.add(new Zone((float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, color, false, now(), FOREVER));
		return this;
	}

	Guide clearZones() {
		zones.replaceAll(z -> z.end == FOREVER ? new Zone(z.x0, z.y0, z.z0, z.x1, z.y1, z.z1, z.color, z.outline, z.start, now()) : z);
		return this;
	}

	/** Un cadre ambre qui palpite autour d'un endroit, le temps de l'étape. */
	Guide focus(double x0, double y0, double z0, double x1, double y1, double z1) {
		zones.add(new Zone((float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, AMBER, true, now(), length()));
		return this;
	}

	Guide focus(double x, double y, double z) {
		return focus(x, y, z, x + 1, y + 1, z + 1);
	}

	/** Une flamme de propulseur qui part du centre du bloc donné. */
	Guide flame(double x, double y, double z, double dx, double dy, double dz, double size, int color) {
		flames.add(new Flame(group, (float) x + 0.5F, (float) y + 0.5F, (float) z + 0.5F, new Vector3f((float) dx, (float) dy, (float) dz), (float) size, color, now(), FOREVER));
		return this;
	}

	Guide flamesOut() {
		flames.replaceAll(f -> f.end == FOREVER ? new Flame(f.group, f.x, f.y, f.z, f.direction, f.size, f.color, f.start, now()) : f);
		return this;
	}

	/** Déplace un groupe et l'y laisse. */
	Guide slide(String name, double dx, double dy, double dz, double seconds) {
		motions.add(new Motion(name, now(), FOREVER, t -> {
			float k = ease((float) (t / seconds));
			return new Matrix4f().translation((float) dx * k, (float) dy * k, (float) dz * k);
		}));
		return this;
	}

	/** Tourne un groupe une fois pour toutes, sans animation. */
	Guide turned(String name, char axis, double x, double y, double z, double degrees) {
		motions.add(new Motion(name, 0.0, FOREVER, t -> turn(axis, x, y, z, (float) Math.toRadians(degrees))));
		return this;
	}

	/** Va-et-vient, à partir de la place de départ. */
	Guide sway(String name, double dx, double dy, double dz, double period) {
		motions.add(new Motion(name, now(), FOREVER, t -> {
			float k = 0.5F - 0.5F * (float) Math.cos(t / period * Math.PI * 2.0);
			return new Matrix4f().translation((float) dx * k, (float) dy * k, (float) dz * k);
		}));
		return this;
	}

	/** Tourne sans fin autour d'un axe qui passe par un point. */
	Guide spin(String name, char axis, double x, double y, double z, double turnsPerSecond) {
		motions.add(new Motion(name, now(), FOREVER, t -> turn(axis, x, y, z, (float) (t * turnsPerSecond * Math.PI * 2.0))));
		return this;
	}

	/** Oscille entre deux angles, en degrés. */
	Guide swing(String name, char axis, double x, double y, double z, double degrees, double period) {
		motions.add(new Motion(name, now(), FOREVER, t -> turn(axis, x, y, z, (float) (Math.toRadians(degrees) * Math.sin(t / period * Math.PI * 2.0)))));
		return this;
	}

	private static Matrix4f turn(char axis, double x, double y, double z, float angle) {
		Matrix4f m = new Matrix4f().translation((float) x, (float) y, (float) z);
		switch (axis) {
			case 'x' -> m.rotateX(angle);
			case 'z' -> m.rotateZ(angle);
			default -> m.rotateY(angle);
		}
		return m.translate((float) -x, (float) -y, (float) -z);
	}

	static float ease(float k) {
		k = Math.clamp(k, 0.0F, 1.0F);
		return k * k * (3.0F - 2.0F * k);
	}

	// ---------------------------------------------------------------- noms vers objets du jeu

	static Identifier id(String id) {
		return id.indexOf(':') >= 0 ? Identifier.parse(id) : Identifier.fromNamespaceAndPath("spacecraft", id);
	}

	static Block find(String id) {
		return BuiltInRegistries.BLOCK.getOptional(id(id)).orElse(Blocks.AIR);
	}

	static Item item(String id) {
		return BuiltInRegistries.ITEM.getOptional(id(id)).orElseThrow(() -> new IllegalArgumentException("objet inconnu : " + id));
	}

	/** Un bloc par son nom, avec ses propriétés « nom=valeur ». Une faute de frappe se voit tout de suite au test. */
	static BlockState state(String id, String... properties) {
		Block block = find(id);
		if (block == Blocks.AIR) {
			throw new IllegalArgumentException("bloc inconnu : " + id);
		}
		BlockState state = block.defaultBlockState();
		for (String entry : properties) {
			int cut = entry.indexOf('=');
			state = with(state, block.getStateDefinition().getProperty(entry.substring(0, cut)), entry, entry.substring(cut + 1));
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState with(BlockState state, @Nullable Property<T> property, String entry, String value) {
		Optional<T> parsed = property == null ? Optional.empty() : property.getValue(value);
		return state.setValue(property, parsed.orElseThrow(() -> new IllegalArgumentException(state + " n'a pas " + entry)));
	}
}
