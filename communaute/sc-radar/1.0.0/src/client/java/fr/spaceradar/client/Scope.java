package fr.spaceradar.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.spaceradar.RadarBlockEntity;
import fr.spaceradar.RadarPayloads.Contact;
import fr.spaceradar.SpaceRadar;
import fr.spaceradar.client.Contacts.Heard;
import fr.spaceradar.client.Contacts.Seen;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Le rond du radar : le rayon qui balaye et un point par grille. Le même pour l'écran et pour le cockpit, en deux tailles. */
record Scope(int size, int reach, boolean small) {
	static final Scope SCREEN = new Scope(146, 66, false), COCKPIT = new Scope(88, 40, true);
	private static final RenderPipeline PIPE = RenderPipelines.GUI_TEXTURED;
	/** Autour des points du cockpit, pour les voir aussi sur un fond clair. */
	static final int OUTLINE = 0xA0061015;

	/** Un point du rond ; {@code x} vers la droite, {@code y} vers le bas, depuis le milieu. */
	record Blip(Contact contact, int x, int y, double distance, double height, double speed) {
	}

	/** Les grilles vues de {@code origin}. Le haut du rond est {@code ahead} ; ce qui sort du rond reste au bord. */
	List<Blip> blips(Heard heard, Vec3 origin, Vec3 ahead, Vec3 right, Vec3 up, double now) {
		List<Blip> out = new ArrayList<>();
		double scale = (double) reach / heard.sweep().range();
		for (Contact contact : heard.sweep().contacts()) {
			Vec3 to = new Seen(contact, heard.at()).place(now).subtract(origin);
			double x = to.dot(right) * scale, y = -to.dot(ahead) * scale, off = Math.max(1, Math.hypot(x, y) / reach);
			out.add(new Blip(contact, (int) Math.round(x / off), (int) Math.round(y / off), to.length(), to.dot(up), contact.speed().length()));
		}
		return out;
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
	void sweep(GuiGraphicsExtractor g, int x, int y, List<Blip> blips, int range, double now, int chosen) {
		int cx = x + size / 2, cy = y + size / 2;
		double turn = now / RadarBlockEntity.TURN * 2 * Math.PI % (2 * Math.PI);
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate((float) turn);
		int detail = detail(g), side = size * detail;
		g.blit(PIPE, texture("beam", detail), -size / 2, -size / 2, 0, 0, size, size, side, side, side, side);
		g.pose().popMatrix();
		for (int i = blips.size() - 1; i >= 0; i--) {
			Blip blip = blips.get(i);
			// Le point s'éclaire au passage du rayon, puis pâlit jusqu'au tour suivant.
			double age = ((turn - Math.atan2(blip.x, -blip.y)) / (2 * Math.PI) % 1 + 1) % 1;
			double least = small ? 0.8 : 0.55; // sans fond, il doit rester bien visible
			int alpha = i == chosen ? 255 : (int) (255 * (least + (1 - least) * Math.exp(-3.2 * age)));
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

	/** Un losange pour un vaisseau, un carré pour une base, plus gros quand la grille est grosse. */
	static void mark(GuiGraphicsExtractor g, int x, int y, Contact contact, int color, int least) {
		int size = contact.size() >= 2 ? least + 1 : least;
		if (contact.ship().isPresent()) {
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
