package fr.spacecraftsuit.client.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.spacecraft.client.logic.LogicUi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/** Page qui défile comme sur un site : molette, ou barre à faire glisser. Le mouvement est adouci. */
final class ScrollPage extends AbstractContainerWidget {
	static final int BAR_WIDTH = 5;
	private static final int WHEEL_STEP = 32;

	private record Entry(AbstractWidget widget, int y) {
	}

	private final List<Entry> entries = new ArrayList<>();
	private int contentHeight;
	private double target;
	private long lastFrame = System.nanoTime();

	ScrollPage(int x, int y, int width, int height, Component title) {
		super(x, y, width, height, title, defaultSettings(WHEEL_STEP));
	}

	/** Le widget est donné à sa place pour une page tout en haut. */
	<T extends AbstractWidget> T add(T widget) {
		entries.add(new Entry(widget, widget.getY() - getY()));
		contentHeight = Math.max(contentHeight, widget.getBottom() - getY());
		return widget;
	}

	@Override
	protected int contentHeight() {
		return contentHeight;
	}

	@Override
	public int scrollbarWidth() {
		return BAR_WIDTH;
	}

	@Override
	public List<? extends GuiEventListener> children() {
		return entries.stream().map(Entry::widget).toList();
	}

	double target() {
		return target;
	}

	/** Défile en douceur jusque-là. */
	void scrollTo(double amount) {
		target = Mth.clamp(amount, 0.0, maxScrollAmount());
	}

	/** Y va tout de suite. */
	void jumpTo(double amount) {
		setScrollAmount(amount);
		place();
	}

	/** Au plus court pour que cette hauteur de la page soit visible. */
	double toReveal(int y, int rowHeight) {
		return y < target ? y : y + rowHeight > target + height ? y + rowHeight - height : target;
	}

	@Override
	public void setScrollAmount(double amount) {
		super.setScrollAmount(amount);
		target = scrollAmount();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scrollTo(target - scrollY * WHEEL_STEP);
		return scrollable();
	}

	/** Au clavier, l'élément choisi se montre. */
	@Override
	public void setFocused(@Nullable GuiEventListener focused) {
		super.setFocused(focused);
		for (Entry entry : entries) {
			if (entry.widget == focused && (entry.y + entry.widget.getHeight() <= target || entry.y >= target + height)) {
				scrollTo(toReveal(entry.y, entry.widget.getHeight()));
			}
		}
	}

	private void place() {
		for (Entry entry : entries) {
			entry.widget.setY(getY() + entry.y - (int) Math.round(scrollAmount()));
		}
	}

	private boolean onScreen(AbstractWidget widget) {
		return widget.getBottom() > getY() && widget.getY() < getBottom();
	}

	@Nullable CardButton cardAt(double mouseX, double mouseY) {
		if (isMouseOver(mouseX, mouseY)) {
			for (Entry entry : entries) {
				if (entry.widget instanceof CardButton card && card.isMouseOver(mouseX, mouseY)) {
					return card;
				}
			}
		}
		return null;
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		long now = System.nanoTime();
		double seconds = Math.min(0.1, (now - lastFrame) / 1.0E9);
		lastFrame = now;
		double wanted = target;
		double left = wanted - scrollAmount();
		super.setScrollAmount(Math.abs(left) < 0.5 ? wanted : scrollAmount() + left * (1.0 - Math.exp(-seconds * 16.0)));
		place();
		graphics.enableScissor(getX(), getY(), getRight(), getBottom());
		for (Entry entry : entries) {
			if (onScreen(entry.widget)) {
				entry.widget.extractRenderState(graphics, mouseX, mouseY, partialTick);
			}
		}
		graphics.disableScissor();
		if (scrollable()) {
			int x = scrollBarX();
			boolean over = isOverScrollbar(mouseX, mouseY);
			graphics.fill(x, getY(), x + BAR_WIDTH, getBottom(), LogicUi.PANEL_INSET);
			int y = scrollBarY();
			graphics.fill(x, y, x + BAR_WIDTH, y + scrollerHeight(), over ? LogicUi.AMBER : LogicUi.EDGE_LIGHT);
			if (over) {
				graphics.requestCursor(CursorTypes.POINTING_HAND);
			}
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, getMessage());
	}
}
