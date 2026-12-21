package fr.spacecraftsuit.client.gui;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.tabs.InventoryTabBar;
import com.spacecraft.client.tabs.InventoryTabs;
import fr.spacecraftsuit.SpaceCraftSuit;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** Ajoute l'onglet Scaphandre à droite de la barre d'onglets de SpaceCraft, dont la liste est fermée. */
public final class SuitTabs {
	static final int WIDTH = InventoryTabBar.TAB_WIDTH;
	static final int STEP = WIDTH + 1;
	static final int RISE = InventoryTabBar.RISE;
	private static final Component TITLE = Component.translatable("spacecraft_suit.title");
	private static final Identifier ICON = SpaceCraftSuit.id("tab");
	private static final Identifier VANILLA_TAB = Identifier.withDefaultNamespace("container/creative_inventory/tab_top_unselected_2");

	private SuitTabs() {
	}

	public static void initialize() {
		// SpaceCraft pose sa barre dans ce même événement : on passe toujours après lui, quel que soit l'ordre de chargement.
		Identifier late = SpaceCraftSuit.id("after_spacecraft");
		ScreenEvents.AFTER_INIT.addPhaseOrdering(Event.DEFAULT_PHASE, late);
		ScreenEvents.AFTER_INIT.register(late, (client, screen, width, height) -> {
			InventoryTabBar bar = InventoryTabs.barOf(screen);
			if (bar == null) {
				return;
			}
			BarTab tab = new BarTab(bar);
			Screens.getWidgets(screen).add(tab);
			// Comme SpaceCraft : on prend le clic avant l'inventaire, qui jetterait l'objet tenu par la souris.
			ScreenMouseEvents.allowMouseClick(screen).register((current, event) -> !tab.press(event));
			ScreenMouseEvents.allowMouseRelease(screen).register((current, event) -> !tab.release());
		});
	}

	public static void openSuitScreen() {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (player == null) {
			return;
		}
		if (minecraft.gui.screen() instanceof AbstractContainerScreen<?>) {
			player.connection.send(new ServerboundContainerClosePacket(player.containerMenu.containerId));
			player.containerMenu = player.inventoryMenu;
		}
		minecraft.gui.setScreen(new SuitScreen());
	}

	/** Onglet au style sombre des écrans de SpaceCraft. */
	private static void darkTab(GuiGraphicsExtractor graphics, int x, int y, int line, boolean chosen, boolean hovered) {
		int top = chosen ? y : y + 2;
		int bottom = chosen ? line + 1 : line;
		graphics.fill(x, top, x + WIDTH, bottom, LogicUi.EDGE_LIGHT);
		graphics.fill(x + 1, top + 1, x + WIDTH - 1, bottom, chosen ? LogicUi.PANEL : hovered ? LogicUi.ROW_HOVER : LogicUi.PANEL_INSET);
		if (chosen || hovered) {
			graphics.fill(x + 1, top, x + WIDTH - 1, top + 1, chosen ? LogicUi.AMBER : LogicUi.AMBER_DIM);
		}
	}

	private static void suitIcon(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, ICON, x, y, 16, 16);
	}

	/** Notre onglet, posé à côté de la barre sur les écrans des autres. */
	private static final class BarTab extends AbstractWidget {
		private final InventoryTabBar bar;
		private boolean pressed;

		BarTab(InventoryTabBar bar) {
			super(0, 0, WIDTH, RISE, TITLE);
			this.bar = bar;
			follow();
		}

		private void follow() {
			setX(bar.getX() + bar.getWidth() + 1);
			setY(bar.getY());
			height = bar.getHeight();
		}

		boolean press(MouseButtonEvent event) {
			follow();
			if (!isMouseOver(event.x(), event.y())) {
				return false;
			}
			pressed = true;
			if (event.button() == 0) {
				playDownSound(Minecraft.getInstance().getSoundManager());
				openSuitScreen();
			}
			return true;
		}

		boolean release() {
			boolean was = pressed;
			pressed = false;
			return was;
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			return false;
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			follow();
			boolean hovered = isMouseOver(mouseX, mouseY);
			int line = getY() + height;
			graphics.enableScissor(getX(), getY(), getX() + WIDTH, line);
			if (bar.skin() == InventoryTabBar.Skin.VANILLA) {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, VANILLA_TAB, getX(), getY(), WIDTH, InventoryTabBar.TAB_HEIGHT);
			} else {
				darkTab(graphics, getX(), getY(), line, false, hovered);
			}
			suitIcon(graphics, getX() + 5, getY() + Math.clamp(height - 18, 3, 9));
			graphics.disableScissor();
			if (hovered) {
				graphics.requestCursor(CursorTypes.POINTING_HAND);
				graphics.setTooltipForNextFrame(Minecraft.getInstance().font, TITLE, mouseX, mouseY);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** Un onglet de la barre affichée sur notre propre écran ; null = l'onglet Scaphandre, déjà ouvert. */
	static final class OwnTab extends AbstractWidget {
		private final InventoryTabs.@Nullable Tab target;

		OwnTab(int x, int y, InventoryTabs.@Nullable Tab target) {
			super(x, y, WIDTH, RISE, target == null ? TITLE : target.title());
			this.target = target;
		}

		@Override
		public void onClick(MouseButtonEvent event, boolean doubleClick) {
			if (target != null) {
				InventoryTabs.open(Minecraft.getInstance(), target);
			}
		}

		@Override
		protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			darkTab(graphics, getX(), getY(), getY() + RISE, target == null, isHovered());
			int x = getX() + 5;
			int y = getY() + 9;
			if (target == null) {
				suitIcon(graphics, x, y);
			} else if (target == InventoryTabs.Tab.INVENTORY) {
				graphics.item(new ItemStack(Items.CHEST), x, y);
			} else {
				String name = target == InventoryTabs.Tab.GPS ? "tabs/gps" : "tabs/group";
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("spacecraft", name), x, y, 16, 16);
			}
			if (isHovered()) {
				graphics.setTooltipForNextFrame(Minecraft.getInstance().font, getMessage(), mouseX, mouseY);
			}
		}

		@Override
		protected void updateWidgetNarration(NarrationElementOutput output) {
			defaultButtonNarrationText(output);
		}
	}

	/** Barre complète pour notre écran. */
	static void addOwnTabs(int centerX, int lineY, Consumer<AbstractWidget> add) {
		InventoryTabs.Tab[] others = InventoryTabs.Tab.values();
		// Même départ que la barre de SpaceCraft, pour que les onglets ne bougent pas d'un écran à l'autre.
		int x = centerX - (others.length * STEP - 1) / 2;
		for (InventoryTabs.Tab other : others) {
			add.accept(new OwnTab(x, lineY - RISE, other));
			x += STEP;
		}
		add.accept(new OwnTab(x, lineY - RISE, null));
	}
}
