package fr.spaceguide;

import com.spacecraft.client.logic.LogicUi;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Tous les guides, rangés par famille. */
final class GuideListScreen extends Screen {
	private static final int CELL = 24;
	private final @Nullable Screen parent;
	private int scroll, content;
	private @Nullable Block hovered;

	GuideListScreen(@Nullable Screen parent) {
		super(Component.translatable("gui.spaceguide.list"));
		this.parent = parent;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		int w = Math.min(width - 20, 400), x0 = (width - w) / 2, top = 12, bottom = height - 12;
		int total = Guides.families().values().stream().mapToInt(List::size).sum();
		Ui.window(g, font, x0, top, w, bottom - top, title.getString(), Component.translatable("gui.spaceguide.count", total).getString());
		int first = top + Ui.HEADER, last = bottom - 8;
		g.enableScissor(x0 + 8, first - 1, x0 + w - 7, last);
		hovered = null;
		int y = first - scroll, across = (w - 22) / CELL;
		for (Map.Entry<String, List<Block>> family : Guides.families().entrySet()) {
			g.text(font, family.getKey(), x0 + 9, y, Ui.DIM, false);
			g.fill(x0 + 9, y + 9, x0 + w - 13, y + 10, Ui.AMBER_DIM);
			y += 13;
			List<Block> blocks = family.getValue();
			for (int i = 0; i < blocks.size(); i++) {
				int x = x0 + 9 + (i % across) * CELL, cy = y + (i / across) * CELL;
				boolean hover = mouseY >= first && mouseY < last && Ui.inside(mouseX, mouseY, x, cy, CELL - 2, CELL - 2);
				g.fill(x, cy, x + CELL - 2, cy + CELL - 2, hover ? Ui.AMBER : Ui.DARK);
				g.fill(x + 1, cy + 1, x + CELL - 3, cy + CELL - 3, hover ? Ui.AMBER_DIM : Ui.INSET);
				g.item(new ItemStack(blocks.get(i)), x + 3, cy + 3);
				if (hover) {
					hovered = blocks.get(i);
					g.setTooltipForNextFrame(blocks.get(i).getName(), mouseX, mouseY);
				}
			}
			y += (blocks.size() + across - 1) / across * CELL + 6;
		}
		g.disableScissor();
		content = y + scroll - first;
		scroll = Math.clamp(scroll, 0, Math.max(0, content - (last - first)));
		LogicUi.scrollbar(g, x0 + w - 10, first, last - first, scroll, last - first, content);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() == 0 && hovered != null) {
			Ui.click();
			minecraft.gui.setScreen(new GuideScreen(Guides.of(hovered), parent instanceof GuideScreen ? null : this));
			return true;
		}
		return super.mouseClicked(event, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		scroll = Math.max(0, scroll - (int) (dy * 20));
		return true;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}
}
