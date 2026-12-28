package fr.spaceradar.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarPayloads.Contact;
import fr.spaceradar.SpaceRadar;
import fr.spaceradar.client.Contacts.Heard;
import fr.spaceradar.client.Contacts.Seen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Le rond du radar : le rayon qui balaye et un point par grille. Le même pour l'écran et pour le cockpit, en deux tailles. */
record Scope(int size, int reach, boolean small) {
	static final Scope SCREEN = new Scope(146, 66, false), COCKPIT = new Scope(88, 40, true);
	private static final RenderPipeline PIPE = RenderPipelines.GUI_TEXTURED;
	/** Autour des points du cockpit, pour les voir aussi sur un fond clair. */
	static final int OUTLINE = 0xA0061015;

	/** Un point du rond ; {@code x} vers la droite, {@code y} vers le bas, depuis le milieu ; {@code age} : le temps depuis le passage du rayon, en tours. */
	record Blip(Contact contact, int x, int y, double distance, double height, double speed, double age) {
	}

	/** Un point dessiné par le rayon, figé sur le rond jusqu'au passage suivant, même si le vaisseau tourne. {@code turns} : voir {@link Trace}. */
	private record Drawn(Contact contact, int x, int y, double distance, double height, double turns) {
	}

	/** Ce que le rayon d'un radar a dessiné sur ce rond. {@code turns} : les tours qu'il a faits depuis le début. */
	private static final class Trace {
		private final Map<Long, Drawn> drawn = new HashMap<>();
		/** Le chemin du rayon depuis chaque grille, de 0 à 1 tour : quand il revient à 0, le rayon vient de passer dessus. */
		private final Map<Long, Double> since = new HashMap<>();
		private double beam, turns, at = Double.NaN;
		private int range;
	}

	/** Le rayon à cet instant, en radians depuis le haut du rond, et les points qu'il a dessinés. */
	record Picture(double beam, List<Blip> blips) {
	}

	private static final Map<Long, Trace> SCREENS = new HashMap<>(), COCKPITS = new HashMap<>();
	static void forget(long radar) {
		SCREENS.remove(radar);
		COCKPITS.remove(radar);
	}

	/** Pour les essais : le rayon en degrés, et chaque point avec sa place et son âge. */
	static String describe(long radar) {
		Trace trace = COCKPITS.get(radar);
		if (trace == null) {
			return "rien";
		}
		StringBuilder out = new StringBuilder("rayon " + Math.round(Math.toDegrees(trace.beam)));
		trace.drawn.forEach((id, one) -> out.append(" | ").append(one.x).append(",").append(one.y).append(" vu il y a ").append(Math.round((trace.turns - one.turns) * 100)).append("%"));
		return out.toString();
	}

	/** Pour les essais. */
	static double turns(long radar) {
		Trace trace = COCKPITS.get(radar);
		return trace == null ? 0 : trace.turns;
	}

	static void clear() {
		SCREENS.clear();
		COCKPITS.clear();
	}

	/** Fait avancer le rayon jusqu'à cet instant : il redessine les grilles sur lesquelles il passe. Le haut du rond est {@code ahead}. */
	Picture picture(Level level, long radar, Heard heard, Vec3 origin, Vec3 ahead, Vec3 right, Vec3 up, double now) {
		Vec3 facing = ShipRadars.beam(level, radar, origin, now);
		double beam = facing == null ? now / RadarBlockEntity.TURN * 2 * Math.PI : Math.atan2(facing.dot(right), facing.dot(ahead));
		Trace trace = (small ? COCKPITS : SCREENS).computeIfAbsent(radar, any -> new Trace());
		if (Double.isNaN(trace.at) || now < trace.at - 2 || now - trace.at > RadarBlockEntity.TURN / 3.0 || trace.range != heard.sweep().range()) {
			trace.drawn.clear(); // on vient d'arriver devant, ou l'échelle a changé : le rayon redessine tout
			trace.since.clear();
			trace.range = heard.sweep().range();
			trace.beam = beam;
		}
		trace.at = now;
		double swept = part(beam - trace.beam);
		if (swept < 0.5) { // l'horloge recule parfois un peu : le rayon attend
			trace.beam = beam;
			trace.turns += swept;
			draw(trace, heard, origin, ahead, right, up, now);
		}
		List<Blip> out = new ArrayList<>();
		for (Drawn drawn : trace.drawn.values()) {
			out.add(new Blip(drawn.contact, drawn.x, drawn.y, drawn.distance, drawn.height, drawn.contact.speed().length(), trace.turns - drawn.turns));
		}
		out.sort(Comparator.comparingDouble(Blip::distance));
		return new Picture(trace.beam, out);
	}

	private void draw(Trace trace, Heard heard, Vec3 origin, Vec3 ahead, Vec3 right, Vec3 up, double now) {
		double scale = (double) reach / trace.range;
		List<int[]> taken = new ArrayList<>();
		Set<Long> there = new HashSet<>();
		for (Contact contact : heard.sweep().contacts()) {
			Vec3 to = new Seen(contact, heard.at()).place(now).subtract(origin);
			int[] spot = spot(to, ahead, right, scale);
			spot = contact.vein() ? free(taken, spot[0], spot[1]) : spot;
			taken.add(spot);
			there.add(contact.id());
			double since = part(trace.beam - Math.atan2(spot[0], -spot[1]));
			Double before = trace.since.put(contact.id(), since);
			Drawn last = trace.drawn.get(contact.id());
			// De presque un tour à presque zéro : le rayon vient de passer. Une seule fois, même si la grille recule un peu dessous.
			if (before != null && before > 0.75 && since < 0.25 && (last == null || trace.turns - last.turns > 0.2)) {
				trace.drawn.put(contact.id(), new Drawn(contact, spot[0], spot[1], to.length(), to.dot(up), trace.turns));
				Contacts.touched(contact.id());
			}
		}
		trace.since.keySet().retainAll(there);
		// Le rayon est repassé sans rien trouver : le point s'en va. Si la grille est juste à côté, il attend d'être redessiné.
		trace.drawn.entrySet().removeIf(entry -> trace.turns - entry.getValue().turns >= (there.contains(entry.getKey()) ? 2 : 1));
	}

	/** La part d'un tour, de 0 à 1, dans le sens du rayon. */
	private static double part(double angle) {
		double part = angle / (2 * Math.PI) % 1;
		return part < 0 ? part + 1 : part;
	}

	/** Ce qui sort du rond reste au bord. */
	private int[] spot(Vec3 to, Vec3 ahead, Vec3 right, double scale) {
		double x = to.dot(right) * scale, y = -to.dot(ahead) * scale, off = Math.max(1, Math.hypot(x, y) / reach);
		return new int[] {(int) Math.round(x / off), (int) Math.round(y / off)};
	}

	/** Les filons d'un même astéroïde se cachent les uns les autres : chacun va à la place libre la plus proche, pour montrer sa couleur. */
	private int[] free(List<int[]> others, int x, int y) {
		int gap = small ? 4 : 6;
		for (int ring = 0; ring <= 4; ring++) {
			for (int step = 0; step < Math.max(1, ring * 6); step++) {
				double angle = step * Math.PI / 3 / Math.max(1, ring);
				int px = x + (int) Math.round(Math.cos(angle) * ring * gap), py = y + (int) Math.round(Math.sin(angle) * ring * gap);
				if (Math.hypot(px, py) <= reach && Math.hypot(px, py) >= gap - 1
					&& others.stream().noneMatch(other -> Math.hypot(other[0] - px, other[1] - py) < gap - 0.8)) {
					return new int[] {px, py};
				}
			}
		}
		return new int[] {x, y};
	}

	void background(GuiGraphicsExtractor g, int x, int y, int tint) {
		int detail = detail(g), side = size * detail;
		g.blit(PIPE, texture("scope", detail), x, y, 0, 0, size, size, side, side, side, side, tint);
	}

	/** Le rond du cockpit est dessiné pour chaque taille d'interface : ses traits restent fins et réguliers. */
	private int detail(GuiGraphicsExtractor g) {
		return small ? Math.clamp(Math.round((float) Minecraft.getInstance().getWindow().getWidth() / g.guiWidth()), 2, 4) : 2;
	}

	private Identifier texture(String name, int detail) {
		return SpaceRadar.id("textures/gui/" + name + (small ? "_cockpit_" + detail : "") + ".png");
	}

	/** {@code chosen} : le point sous la souris, ou -1. */
	void sweep(GuiGraphicsExtractor g, int x, int y, Picture picture, int range, int chosen) {
		List<Blip> blips = picture.blips;
		int cx = x + size / 2, cy = y + size / 2;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate((float) picture.beam);
		int detail = detail(g), side = size * detail;
		g.blit(PIPE, texture("beam", detail), -size / 2, -size / 2, 0, 0, size, size, side, side, side, side);
		g.pose().popMatrix();
		for (int i = blips.size() - 1; i >= 0; i--) {
			Blip blip = blips.get(i);
			// Le point brille quand le rayon le redessine, puis reste bien visible jusqu'au passage suivant.
			double age = blip.age;
			int alpha = i == chosen ? 255 : (int) (255 * (0.8 + 0.2 * Math.exp(-8 * age)));
			int color = alpha << 24 | Contacts.color(blip.contact) & 0xFFFFFF, bx = cx + blip.x, by = cy + blip.y;
			// Un trait vers le haut ou le bas : la grille est au-dessus ou au-dessous.
			int most = small ? 8 : 12, tall = (int) Mth.clamp(blip.height / range * reach, -most, most);
			if (Math.abs(tall) >= 3) {
				g.fill(bx, Math.min(by, by - tall), bx + 1, Math.max(by, by - tall) + 1, alpha / 2 << 24 | color & 0xFFFFFF);
			}
			if (small) {
				for (int way = 0; way < 4; way++) {
					mark(g, bx + (way == 0 ? -1 : way == 1 ? 1 : 0), by + (way == 2 ? -1 : way == 3 ? 1 : 0), blip.contact, OUTLINE, 1);
				}
			}
			mark(g, bx, by, blip.contact, color, small ? 1 : 2);
			if (i == chosen) {
				ring(g, bx, by, 6, 0xFFFFFFFF);
			} else if (age < 0.12) {
				ring(g, bx, by, (small ? 2 : 4) + (int) (age * (small ? 20 : 30)), (int) (150 * (1 - age / 0.12)) << 24 | color & 0xFFFFFF);
			}
		}
		g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
	}

	private static void ring(GuiGraphicsExtractor g, int x, int y, int ring, int color) {
		g.fill(x - ring, y - ring, x + ring + 1, y - ring + 1, color);
		g.fill(x - ring, y + ring, x + ring + 1, y + ring + 1, color);
		g.fill(x - ring, y - ring + 1, x - ring + 1, y + ring, color);
		g.fill(x + ring, y - ring + 1, x + ring + 1, y + ring, color);
	}

	/** Un losange pour un vaisseau, un carré pour une base, un rond pour un filon, plus gros quand la grille ou le filon est gros. */
	static void mark(GuiGraphicsExtractor g, int x, int y, Contact contact, int color, int least) {
		int size = contact.size() >= 2 ? least + 1 : least;
		if (contact.vein()) { // un rond
			g.fill(x - size, y - size + 1, x + size + 1, y + size, color);
			g.fill(x - size + 1, y - size, x + size, y + size + 1, color);
		} else if (contact.ship().isPresent()) {
			for (int i = -size; i <= size; i++) {
				int half = size - Math.abs(i);
				g.fill(x - half, y + i, x + half + 1, y + i + 1, color);
			}
		} else {
			int half = Math.max(1, size - 1);
			g.fill(x - half, y - half, x + half + 1, y + half + 1, color);
		}
	}
}
