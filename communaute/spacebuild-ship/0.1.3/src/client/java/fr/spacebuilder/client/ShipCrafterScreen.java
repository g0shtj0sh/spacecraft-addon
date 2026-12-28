package fr.spacebuilder.client;

import fr.spacebuilder.CrafterStatus;
import fr.spacebuilder.CrafterView;
import fr.spacebuilder.ShipCrafterMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** L'écran du Crafteur : état, étapes, avancement, temps restant et liste des matériaux. */
final class ShipCrafterScreen extends AbstractContainerScreen<ShipCrafterMenu> {
	private static final int W = 230, H = 212;
	private static final int PANEL = 0xFF2B3036, INSET = 0xFF22262B, EDGE = 0xFF59616B, EDGE_DARK = 0xFF121417, TRACK = 0xFF151A1B;
	private static final int AMBER = 0xFFFFB000, AMBER_DIM = 0xFF7A5A12, TEXT = 0xFFDCE1E6, DIM = 0xFF8D97A1, GOOD = 0xFF7BCB6A, BAD = 0xFFE5583F, CYAN = 0xFF45C9F0;
	private static final int LIST_Y = 86, ROW = 18, ROWS = 5;
	private static final int BUTTON_Y = 188;
	private int scroll;

	ShipCrafterScreen(ShipCrafterMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, W, H);
	}

	private static Component tr(String key, Object... args) {
		return Component.translatable("gui.spacebuilder." + key, args);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		int x = leftPos, y = topPos;
		CrafterView view = menu.view();
		g.fill(x, y, x + W, y + H, EDGE_DARK);
		g.fill(x, y, x + W - 1, y + H - 1, EDGE);
		g.fill(x + 1, y + 1, x + W - 1, y + H - 1, PANEL);
		g.fill(x + 4, y + 4, x + W - 4, y + 15, INSET);
		g.fill(x + 4, y + 15, x + W - 4, y + 16, AMBER_DIM);
		// Les étapes : une case par matériau, celle en cours clignote.
		int steps = Math.max(1, view.steps());
		int width = W - 16;
		for (int i = 0; i < steps; i++) {
			int x0 = x + 8 + width * i / steps, x1 = x + 8 + width * (i + 1) / steps - 2;
			boolean finished = view.steps() > 0 && (view.progress() >= 0.9999F || view.running() && i < view.step());
			boolean now = view.running() && i == view.step();
			boolean lit = System.currentTimeMillis() / 400 % 2 == 0;
			g.fill(x0, y + 44, x1, y + 48, finished ? GOOD : now ? (lit ? AMBER : AMBER_DIM) : TRACK);
		}
		g.fill(x + 8, y + 62, x + W - 8, y + 70, TRACK);
		int filled = Math.round((W - 16) * Math.clamp(view.progress(), 0.0F, 1.0F));
		g.fill(x + 8, y + 62, x + 8 + filled, y + 70, view.progress() >= 0.9999F ? GOOD : CYAN);
		g.fill(x + 8, y + LIST_Y - 1, x + W - 8, y + LIST_Y + ROWS * ROW + 1, EDGE_DARK);
		g.fill(x + 9, y + LIST_Y, x + W - 9, y + LIST_Y + ROWS * ROW, INSET);
		List<CrafterView.Line> lines = view.lines();
		scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - ROWS));
		if (lines.size() > ROWS) {
			int track = ROWS * ROW, size = Math.max(10, track * ROWS / lines.size());
			int at = (track - size) * scroll / (lines.size() - ROWS);
			g.fill(x + W - 13, y + LIST_Y, x + W - 9, y + LIST_Y + track, TRACK);
			g.fill(x + W - 13, y + LIST_Y + at, x + W - 9, y + LIST_Y + at + size, EDGE);
		}
		boolean hover = canToggle() && overButton(mouseX, mouseY);
		g.fill(x + 8, y + BUTTON_Y, x + W - 8, y + BUTTON_Y + 16, !canToggle() ? EDGE_DARK : hover ? AMBER : EDGE);
		g.fill(x + 9, y + BUTTON_Y + 1, x + W - 9, y + BUTTON_Y + 15, hover ? 0xFF3A3F46 : INSET);
		if (hover) {
			g.fill(x + 8, y + BUTTON_Y, x + 10, y + BUTTON_Y + 16, AMBER);
		}
	}

	private boolean canToggle() {
		CrafterView view = menu.view();
		return view.running() || view.steps() > 0 && view.progress() < 0.9999F;
	}

	private boolean overButton(double mouseX, double mouseY) {
		return mouseX >= leftPos + 8 && mouseX < leftPos + W - 8 && mouseY >= topPos + BUTTON_Y && mouseY < topPos + BUTTON_Y + 16;
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		CrafterView view = menu.view();
		CrafterStatus status = CrafterStatus.byId(view.status());
		g.text(font, title, 8, 6, AMBER, false);
		String plan = view.plan().isEmpty() ? tr("no_plan").getString() : tr("plan", view.plan()).getString();
		g.text(font, font.plainSubstrByWidth(plan, W - 16), 8, 20, TEXT, false);
		int color = status == CrafterStatus.BUILDING ? CYAN : status == CrafterStatus.DONE || status == CrafterStatus.READY ? GOOD
			: status == CrafterStatus.NO_PROJECTOR || status == CrafterStatus.NO_PLAN ? AMBER : BAD;
		g.text(font, tr("status." + status.name().toLowerCase(Locale.ROOT)), 8, 32, color, false);
		if (view.steps() > 0) {
			Component step = !view.running() ? tr("step.idle", view.steps())
				: view.step() == 0 ? tr("step.0", 1, view.steps()) : tr("step.n", view.step() + 1, view.steps(), view.step());
			g.text(font, step, 8, 51, DIM, false);
			String percent = (int) (view.progress() * 100.0F) + " %";
			g.text(font, percent, W - 8 - font.width(percent), 51, TEXT, false);
			g.text(font, tr("blocks", view.blocksDone(), view.blocks()), 8, 74, DIM, false);
			if (view.secondsLeft() > 0) {
				Component left = tr("left", time(view.secondsLeft()));
				g.text(font, left, W - 8 - font.width(left), 74, AMBER, false);
			}
		}
		List<CrafterView.Line> lines = view.lines();
		if (lines.isEmpty() && view.steps() > 0) {
			g.centeredText(font, tr("complete"), W / 2, LIST_Y + 40, DIM);
		}
		for (int i = 0; i < ROWS && i + scroll < lines.size(); i++) {
			CrafterView.Line line = lines.get(i + scroll);
			int y = LIST_Y + i * ROW;
			ItemStack stack = new ItemStack(line.item());
			if (i % 2 == 1) {
				g.fill(9, y, W - 13, y + ROW, 0x18FFFFFF);
			}
			g.item(stack, 11, y + 1);
			String count = line.available() + " / " + line.needed();
			int tint = line.enough() ? GOOD : line.available() > 0 ? AMBER : BAD;
			g.text(font, count, W - 18 - font.width(count), y + 3, tint, false);
			g.text(font, font.plainSubstrByWidth(stack.getHoverName().getString(), W - 58 - font.width(count)), 31, y + 3, TEXT, false);
			g.fill(31, y + 13, W - 18, y + 15, TRACK);
			g.fill(31, y + 13, 31 + Math.round((W - 49) * Math.min(1.0F, line.available() / (float) Math.max(1, line.needed()))), y + 15, tint);
		}
		Component label = tr(view.running() ? "pause" : "start");
		g.text(font, label, (W - font.width(label)) / 2, BUTTON_Y + 4, canToggle() ? TEXT : DIM, false);
		if (status == CrafterStatus.UNREACHABLE && mouseY >= topPos + 30 && mouseY < topPos + 42 && mouseX >= leftPos && mouseX < leftPos + W) {
			g.setTooltipForNextFrame(font, font.split(tr("unreachable.tip"), 200), mouseX, mouseY);
		}
	}

	private static String time(int seconds) {
		return seconds >= 3600 ? String.format(Locale.ROOT, "%d h %02d min", seconds / 3600, seconds / 60 % 60)
			: seconds >= 60 ? String.format(Locale.ROOT, "%d min %02d s", seconds / 60, seconds % 60) : seconds + " s";
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
		scroll = Math.clamp(scroll - (int) Math.signum(dy), 0, Math.max(0, menu.view().lines().size() - ROWS));
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (event.button() == 0 && canToggle() && overButton(event.x(), event.y())) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId, ShipCrafterMenu.TOGGLE);
			return true;
		}
		return super.mouseClicked(event, doubled);
	}
}
