package fr.scaddons.creatif.client.depanneur;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** La petite carte à droite : un écran sans voile ni pause, pour avoir la souris. */
final class CarteEcran extends Screen {
	private CarteMise.@Nullable Mise mise;
	private float x, y, k = 1;

	CarteEcran() { super(Component.empty()); }

	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int sx, int sy, float pt) {}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float pt) {
		CarteMise.Carte carte = DepanneurClient.carte();
		mise = null;
		if (carte == null) return;
		k = DepanneurHud.unite();
		int largeur = carte.familles() != null ? CarteMise.LARGEUR_OPTIONS : CarteMise.LARGEUR;
		x = g.guiWidth() - (6 + largeur) * k;
		y = Math.round(g.guiHeight() * .22F);
		mise = CarteMise.placer(carte, DepanneurClient.defil, (sx - x) / k, (sy - y) / k, font::width);
		DepanneurClient.defil = mise.defil();
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(k, k);
		Peinture.peindre(g, font, mise.ops());
		g.pose().popMatrix();
	}

	/** Bord gauche de la carte à l'écran, pour que l'étiquette ne passe pas dessous. */
	float bord() { return mise == null ? Float.MAX_VALUE : x; }

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean deux) {
		if (mise == null) return true;
		double px = (e.x() - x) / k, py = (e.y() - y) / k;
		if (mise.dedans(px, py)) {
			String action = e.button() == 0 ? mise.action(px, py) : null;
			if (action != null) DepanneurClient.agir(action);
		} else if (e.button() == 1) {
			// Hors de la carte, les gestes de l'outil restent les mêmes.
			if (minecraft.hasShiftDown()) { DepanneurClient.ouvert = DepanneurClient.Ouvert.OPTIONS; DepanneurClient.confirme = 0; }
			else DepanneurClient.verifier(minecraft, -1);
		} else if (e.button() == 0) DepanneurClient.fermer();
		return true;
	}

	@Override
	public boolean mouseScrolled(double sx, double sy, double dx, double dy) {
		double crans = dy != 0 ? dy : -dx;
		if (mise == null || crans == 0) return true;
		if (mise.dedans((sx - x) / k, (sy - y) / k)) DepanneurClient.defil = Math.clamp(DepanneurClient.defil - (int) Math.signum(crans) * CarteMise.LIGNE, 0, mise.defilMax());
		else DepanneurClient.tourner(crans < 0 ? 1 : -1);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (minecraft.options.keyInventory.matches(e)) { DepanneurClient.fermer(); return true; }
		return super.keyPressed(e);
	}

	@Override public void onClose() { DepanneurClient.fermer(); }
}
