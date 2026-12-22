package fr.spacemenu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlainTextButton;
import net.minecraft.client.gui.components.events.GuiEventListener;

/**
 * Range les boutons de l'écran titre en colonne à gauche, sous le logo.
 * On garde les vrais boutons de Minecraft (et ceux que d'autres mods ajoutent) : seule leur place change.
 */
public final class TitleLayout {
	public static final int MARGIN = 22;
	private static final int LOGO_TOP = 18;
	private static final int BUTTON_HEIGHT = 20;
	private static final Set<AbstractWidget> STYLED = Collections.newSetFromMap(new WeakHashMap<>());

	private TitleLayout() {
	}

	public static int logoWidth(int screenWidth) {
		return Math.min(150, (int) (screenWidth * 0.36F));
	}

	public static int logoHeight(int screenWidth) {
		return logoWidth(screenWidth) * 193 / 600;
	}

	public static int logoTop() {
		return LOGO_TOP;
	}

	public static boolean isStyled(AbstractWidget widget) {
		return STYLED.contains(widget);
	}

	public static void arrange(List<? extends GuiEventListener> children, int width, int height) {
		List<AbstractWidget> main = new ArrayList<>();
		List<AbstractWidget> icons = new ArrayList<>();
		for (GuiEventListener child : children) {
			if (!(child instanceof AbstractWidget widget) || child instanceof PlainTextButton) {
				continue;
			}
			if (widget.getWidth() <= 24 && widget.getHeight() <= 24) {
				icons.add(widget);
			} else if (child instanceof Button && widget.getWidth() >= 90) {
				main.add(widget);
			}
		}
		Comparator<AbstractWidget> reading = Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX);
		main.sort(reading);
		icons.sort(reading);

		int columnWidth = Math.max(logoWidth(width) - 18, 120);
		int top = LOGO_TOP + logoHeight(width) + 16;
		int rows = main.size() + (icons.isEmpty() ? 0 : 1);
		int gap = 4;
		// Sur un petit écran, on serre un peu pour laisser la place à la version en bas.
		if (top + rows * (BUTTON_HEIGHT + gap) > height - 14) {
			gap = 2;
			top = Math.max(LOGO_TOP + logoHeight(width) + 6, height - 14 - rows * (BUTTON_HEIGHT + gap));
		}
		int y = top;
		for (AbstractWidget button : main) {
			button.setRectangle(columnWidth, BUTTON_HEIGHT, MARGIN, y);
			STYLED.add(button);
			y += BUTTON_HEIGHT + gap;
		}
		int x = MARGIN;
		for (AbstractWidget icon : icons) {
			icon.setPosition(x, y);
			STYLED.add(icon);
			x += icon.getWidth() + 4;
		}
	}
}
