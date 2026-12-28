package fr.spacebounty.client;

import com.spacecraft.client.logic.LogicUi;
import fr.spacebounty.BountyPayloads.Notice;
import fr.spacebounty.Signal;
import fr.spacebounty.Worlds;
import fr.spacebounty.SpaceBounty;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** En jeu : le radar du traqueur, et les bannières d'alerte. */
final class TrackerHud {
	private static final long SHOWN = 6000;
	private static final Deque<Notice> WAITING = new ArrayDeque<>();
	private static @Nullable Notice current;
	private static long since;

	private TrackerHud() {
	}

	static void notice(Notice notice) {
		WAITING.add(notice);
	}

	static void clear() {
		WAITING.clear();
		current = null;
	}

	static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null) {
			return;
		}
		int y = 24;
		ItemStack main = minecraft.player.getMainHandItem(), off = minecraft.player.getOffhandItem();
		ItemStack stack = main.is(SpaceBounty.TRACKER) ? main : off;
		if (stack.is(SpaceBounty.TRACKER) && minecraft.gui.screen() == null) {
			radar(g, minecraft, stack, y);
			y += 58;
		}
		banner(g, minecraft, y);
	}

	private static void radar(GuiGraphicsExtractor g, Minecraft minecraft, ItemStack stack, int y) {
		Font font = minecraft.font;
		Signal signal = stack.getOrDefault(SpaceBounty.SIGNAL, Signal.LOST);
		boolean lost = signal.radius() == 0;
		int w = 178, h = 52, x = (g.guiWidth() - w) / 2, cx = x + 28, cy = y + 26;
		double dx = signal.x() - minecraft.player.getX(), dz = signal.z() - minecraft.player.getZ(), distance = Math.sqrt(dx * dx + dz * dz);
		String here = Worlds.of(minecraft.level);
		boolean away = !lost && !signal.world().equals(here);
		// Dans l'espace, il faut aussi être à la bonne hauteur. Elle est donnée à 250 blocs près.
		int up = !lost && !away && here.equals(Worlds.SPACE) ? signal.height() - (int) Worlds.height(minecraft.level, minecraft.player.getY()) : 0;
		boolean level = Math.abs(up) <= Worlds.STEP;
		boolean inside = !lost && !away && level && distance < signal.radius();
		int mood = lost ? LogicUi.BAD : inside ? LogicUi.GOOD : LogicUi.AMBER;
		Draw.panel(g, x, y, w, h, mood);
		Draw.image(g, "radar", cx - 22, cy - 22, 44, 44, 44, 44, 0xFFFFFFFF);
		float time = Util.getMillis() % 100_000L / 1000F;
		// Le balayage : un trait et sa traînée.
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate(time * 2.1F);
		for (int i = 0; i < 9; i++) {
			g.fill(0, -20, 1, 0, Draw.fade(mood, 0.55F - i * 0.06F));
			g.pose().rotate(-0.055F);
		}
		g.pose().popMatrix();
		if (!lost && !away) {
			float turn = (float) (Math.atan2(-dx, dz) - Math.toRadians(minecraft.player.getViewYRot(1)));
			// 700 blocs du centre au bord : au-delà, la zone reste collée au bord.
			float size = Math.clamp(signal.radius() / 700F * 20F, 4F, 14F), far = Math.min((float) distance / 700F * 20F, 20F - Math.min(size, 6F));
			float zx = cx + (float) Math.sin(turn) * far, zy = cy - (float) Math.cos(turn) * far;
			g.enableScissor(cx - 20, cy - 20, cx + 20, cy + 20);
			g.pose().pushMatrix();
			g.pose().translate(zx, zy);
			g.pose().scale(size / 32F, size / 32F);
			Draw.image(g, "zone", -32, -32, 64, 64, 64, 64, Draw.fade(mood, 0.75F + 0.2F * (float) Math.sin(time * 4)));
			g.pose().popMatrix();
			g.disableScissor();
			if (!inside) {
				// Au centre, c'est moi : la flèche montre où aller.
				Draw.turned(g, "arrow", cx, cy, 9, turn, 0xFFFFFFFF);
			}
		}
		if (lost || away || inside) {
			g.fill(cx - 1, cy - 1, cx + 1, cy + 1, 0xFFFFFFFF);
		}

		int tx = x + 56, tw = w - 62;
		var profile = stack.get(DataComponents.PROFILE);
		if (profile != null) {
			Draw.face(g, profile.partialProfile().id(), tx, y + 7, 8, lost ? LogicUi.BAD : LogicUi.EDGE_LIGHT);
		}
		g.text(font, LogicUi.trim(font, name(stack), tw - 14), tx + 13, y + 7, LogicUi.TEXT, false);
		if (lost) {
			g.text(font, Draw.tr("lost"), tx, y + 21, LogicUi.BAD, false);
			g.text(font, LogicUi.trim(font, Draw.tr("lost.text").getString(), tw), tx, y + 34, LogicUi.TEXT_DIM, false);
			return;
		}
		if (away) {
			g.text(font, LogicUi.trim(font, Worlds.name(signal.world()).getString(), tw), tx, y + 21, LogicUi.AMBER, false);
		} else if (inside) {
			g.text(font, LogicUi.trim(font, Draw.tr("inside").getString(), tw), tx, y + 21, LogicUi.GOOD, false);
		} else {
			// Juste au-dessus ou au-dessous de la zone : seule la hauteur compte.
			g.text(font, distance < signal.radius() ? Draw.tr("level") : Draw.tr("distance", (int) distance), tx, y + 21, LogicUi.AMBER, false);
		}
		long left = signal.next() == 0 ? 0 : Math.max(0, signal.next() - minecraft.level.getGameTime()) / 20;
		// Les deux infos se relaient sur la même ligne.
		Component line = time % 8 < 4 && left > 0 ? Draw.tr("next", String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60))
			: away ? Draw.tr("coords", signal.x(), signal.z()) : !level ? Draw.tr(up > 0 ? "above" : "below", (Math.abs(up) + 50) / 100 * 100) : Draw.tr("around", signal.radius());
		g.text(font, LogicUi.trim(font, line.getString(), tw), tx, y + 34, LogicUi.TEXT_DIM, false);
	}

	private static String name(ItemStack stack) {
		// « Traqueur : Nom » : on ne garde que le nom.
		String full = stack.getHoverName().getString();
		return full.substring(full.indexOf(':') + 1).strip();
	}

	private static void banner(GuiGraphicsExtractor g, Minecraft minecraft, int y) {
		long now = Util.getMillis();
		if (current != null && now - since > SHOWN) {
			current = null;
		}
		if (current == null) {
			// Une alerte de proximité n'attend pas son tour derrière les autres.
			current = WAITING.stream().filter(n -> n.kind().equals("near")).findFirst().orElse(WAITING.peek());
			if (current == null) {
				return;
			}
			WAITING.remove(current);
			since = now;
		}
		Font font = minecraft.font;
		boolean danger = current.kind().equals("near") || current.kind().equals("hunted");
		int color = danger ? LogicUi.BAD : current.kind().equals("toolate") ? LogicUi.TEXT_DIM : LogicUi.AMBER;
		long age = now - since;
		float in = Math.clamp(age / 220F, 0F, 1F), out = Math.clamp((SHOWN - age) / 300F, 0F, 1F);
		float ease = 1 - (1 - in) * (1 - in) * (1 - in);
		if (current.kind().equals("near")) {
			// Les bords de l'écran rougissent par vagues, le centre reste net.
			float pulse = out * in * (0.30F + 0.20F * (float) Math.sin(age / 180.0));
			int edge = Draw.fade(LogicUi.BAD, pulse), none = edge & 0xFFFFFF, deep = g.guiHeight() / 7;
			g.fillGradient(0, 0, g.guiWidth(), deep, edge, none);
			g.fillGradient(0, g.guiHeight() - deep, g.guiWidth(), g.guiHeight(), none, edge);
		}
		Component title = Draw.tr("notice." + current.kind()), text = Draw.tr("notice." + current.kind() + ".text", current.detail());
		int w = Math.max(font.width(title), font.width(text)) + 42, h = 30, x = (g.guiWidth() - w) / 2;
		int top = Math.round(y - (1 - ease * out) * (y + h + 4));
		Draw.panel(g, x, top, w, h, color);
		float beat = danger ? 0.75F + 0.25F * (float) Math.sin(age / 140.0) : 1;
		Draw.image(g, "target", x + 8, top + 6, 18, 18, 64, 64, Draw.fade(color, beat));
		g.text(font, title, x + 33, top + 6, color, false);
		g.text(font, text, x + 33, top + 17, LogicUi.TEXT, false);
	}
}
