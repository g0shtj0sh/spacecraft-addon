package fr.spacedeco.client.neon;

import com.mojang.blaze3d.platform.NativeImage;
import com.spacecraft.client.logic.ClientBlockScreens;
import com.spacecraft.client.logic.LogicUi;
import com.spacecraft.client.paint.ClientWorldPaint;
import com.spacecraft.logic.config.BlockConfigService;
import com.spacecraft.logic.config.ConfigValue;
import com.spacecraft.paint.Paint;
import com.spacecraft.ship.ShipEntity;
import fr.spacedeco.SpaceDeco;
import fr.spacedeco.neon.Neon;
import fr.spacedeco.neon.SignBlockEntity;
import fr.spacedeco.neon.SignMenu;
import fr.spacedeco.neon.SignStyle;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import org.jspecify.annotations.Nullable;

/** L'écran d'une enseigne : l'aperçu en grand, le texte, et les trois écritures qui montrent chacune ce texte. */
public final class SignScreen extends AbstractContainerScreen<SignMenu> implements ClientBlockScreens.StateListener {
	private static final int W = 316, H = 188, LEFT = 8, TOP = 20, EDIT_Y = 98, EDIT_W = 222, CARD_Y = 121, CARD_W = 98, CARD_H = 48, HINT_Y = 174;
	/** L'image de chaque écriture, un pixel de néon par point : elle remplit l'aperçu en double, et les vignettes à l'échelle un. */
	private static final int IMAGE_W = 150, IMAGE_H = 36, WALL = 0x262A30;
	private static final int STYLES = SignStyle.values().length;
	private static final String GUI = "gui.spacedeco.sign.";

	private final DynamicTexture[] pictures = new DynamicTexture[STYLES];
	private final boolean[] fits = new boolean[STYLES];
	private EditBox edit;
	private String text = "", saved = "";
	private SignStyle style = SignStyle.FUTURE;
	private int blocks = 3, ship = -1, color;
	private long at;
	private boolean received, reverting;
	private @Nullable Component warning;
	private long warnedUntil;

	public SignScreen(SignMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, W, H);
	}

	@Override
	protected void init() {
		super.init();
		if (pictures[0] == null) {
			for (int i = 0; i < STYLES; i++) {
				pictures[i] = new DynamicTexture(() -> "spacedeco sign preview", IMAGE_W, IMAGE_H, false);
				minecraft.getTextureManager().register(picture(i), pictures[i]);
			}
		}
		edit = new EditBox(font, leftPos + LEFT, topPos + EDIT_Y, EDIT_W, 16, Component.translatable(GUI + "text"));
		edit.setMaxLength(40);
		edit.setHint(Component.literal(SignLayout.SAMPLE).withColor(0xFF6A737C));
		edit.setValue(text);
		edit.setResponder(this::typed);
		addRenderableWidget(edit);
		setInitialFocus(edit);
		CompoundTag state = ClientBlockScreens.state(menu.containerId);
		if (state != null) {
			onState(state);
		}
		refresh();
	}

	private static Identifier picture(int style) {
		return SpaceDeco.id("sign_preview_" + style);
	}

	@Override
	public void removed() {
		super.removed();
		ClientBlockScreens.forget(menu.containerId);
		for (int i = 0; i < STYLES; i++) {
			if (pictures[i] != null) {
				minecraft.getTextureManager().release(picture(i));
				pictures[i] = null;
			}
		}
	}

	// ---------------------------------------------------------------- du serveur, et vers lui

	@Override
	public int stateContainerId() {
		return menu.containerId;
	}

	@Override
	public void onState(CompoundTag state) {
		if (BuiltInRegistries.BLOCK.getValue(Identifier.parse(state.getStringOr(BlockConfigService.BLOCK, "minecraft:air"))) instanceof Neon sign) {
			blocks = sign.shape().w;
		}
		CompoundTag custom = state.getCompoundOrEmpty(BlockConfigService.CUSTOM);
		ship = custom.getIntOr(SignBlockEntity.SHIP, -1);
		at = custom.getLongOr(SignBlockEntity.AT, 0);
		for (BlockConfigService.FieldValue value : BlockConfigService.values(state)) {
			if (value.id() == SignBlockEntity.FIELD_TEXT && value.value() instanceof ConfigValue.Text words) {
				// Ce qui est en train d'être tapé reste ; sinon l'écran suit l'enseigne.
				boolean untouched = !received || text.equals(saved);
				saved = words.value();
				if (untouched) {
					text = saved;
				}
			} else if (value.id() == SignBlockEntity.FIELD_STYLE && value.value() instanceof ConfigValue.Num number) {
				style = SignStyle.of((int) number.value());
			}
		}
		received = true;
		if (edit != null) {
			if (!edit.getValue().equals(text)) {
				reverting = true;
				edit.setValue(text);
				reverting = false;
			}
			refresh();
		}
	}

	private void save() {
		if (received && !text.strip().equals(saved)) {
			saved = text.strip();
			ClientBlockScreens.send(menu.containerId, SignBlockEntity.FIELD_TEXT, new ConfigValue.Text(saved));
		}
	}

	/** Échap, Entrée ou Valider : ce qui est écrit est gardé. */
	@Override
	public void onClose() {
		save();
		super.onClose();
	}

	/** Un signe de trop, ou qu'on ne sait pas plier dans un tube, ne s'écrit pas. */
	private void typed(String now) {
		if (reverting) {
			return;
		}
		boolean known = now.codePoints().allMatch(SignLayout::knows);
		if (known && (now.length() <= text.length() || SignLayout.fits(now, style, blocks))) {
			text = now;
			refresh();
			return;
		}
		warning = Component.translatable(GUI + (known ? "full" : "unknown"));
		warnedUntil = Util.getMillis() + 2500;
		int cursor = edit.getCursorPosition() - (now.length() - text.length());
		reverting = true;
		edit.setValue(text);
		edit.moveCursorTo(Math.clamp(cursor, 0, text.length()), false);
		reverting = false;
	}

	// ---------------------------------------------------------------- les images

	/** La peinture de l'enseigne, comme elle est là-bas. */
	private int paint() {
		BlockPos pos = BlockPos.of(at);
		int paint = ship < 0 ? ClientWorldPaint.get(pos) : minecraft.level != null && minecraft.level.getEntity(ship) instanceof ShipEntity there ? there.getStorage().getPaint(pos) : Paint.NONE;
		return Neons.light(paint);
	}

	private void refresh() {
		color = paint();
		String words = text.isBlank() ? SignLayout.SAMPLE : text;
		for (int i = 0; i < STYLES; i++) {
			SignLayout layout = SignLayout.of(words, SignStyle.of(i), blocks);
			fits[i] = layout.whole;
			draw(pictures[i], layout);
		}
	}

	private void draw(DynamicTexture picture, SignLayout layout) {
		NativeImage image = picture.getPixels();
		int left = (IMAGE_W - layout.width) / 2, low = 2;
		for (int y = 0; y < IMAGE_H; y++) {
			for (int x = 0; x < IMAGE_W; x++) {
				int u = x - left, v = IMAGE_H - 1 - y - low;
				float near = layout.near(u, v), glow = near < SignLayout.TUBE ? 0 : 0.55F * glow(layout, u + 0.5F, v + 0.5F);
				int pixel = 0xFF;
				for (int shift = 16; shift >= 0; shift -= 8) {
					float light = color >> shift & 255, wall = WALL >> shift & 255;
					wall += (light - wall * 0.35F) * glow;
					if (near < SignLayout.CORE) {
						wall = light + (255 - light) * 0.72F;
					} else if (near < SignLayout.TUBE) {
						wall = light;
					} else if (near < SignLayout.RAIL) {
						wall = 26 + light * 0.12F;
					}
					pixel = pixel << 8 | Math.clamp(Math.round(wall), 0, 255);
				}
				image.setPixel(x, y, pixel);
			}
		}
		picture.upload();
	}

	/** La lueur en un point, entre les quatre coins de sa case. */
	private static float glow(SignLayout layout, float u, float v) {
		float cu = u / SignLayout.CELL, cv = v / SignLayout.CELL;
		int i = (int) Math.floor(cu), j = (int) Math.floor(cv);
		if (i < -SignLayout.SPILL || j < -SignLayout.SPILL || i >= layout.width / SignLayout.CELL + SignLayout.SPILL || j >= 32 / SignLayout.CELL + SignLayout.SPILL) {
			return 0;
		}
		cu -= i;
		cv -= j;
		return (layout.glow(i, j) * (1 - cu) + layout.glow(i + 1, j) * cu) * (1 - cv) + (layout.glow(i, j + 1) * (1 - cu) + layout.glow(i + 1, j + 1) * cu) * cv;
	}

	// ---------------------------------------------------------------- dessin

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(g, mouseX, mouseY, partialTick);
		int x = leftPos, y = topPos;
		LogicUi.panel(g, x, y, W, H);
		LogicUi.header(g, x, y, W);
		g.text(font, LogicUi.trim(font, title.getString(), W - 16), x + LEFT, y + 5, LogicUi.AMBER, false);
		if (color != paint()) {
			refresh();
		}
		LogicUi.well(g, x + LEFT - 1, y + TOP - 1, IMAGE_W * 2 + 2, IMAGE_H * 2 + 2);
		g.pose().pushMatrix();
		g.pose().translate(x + LEFT, y + TOP);
		g.pose().scale(2, 2);
		g.blit(RenderPipelines.GUI_TEXTURED, picture(style.ordinal()), 0, 0, 0, 0, IMAGE_W, IMAGE_H, IMAGE_W, IMAGE_H);
		g.pose().popMatrix();
		LogicUi.button(g, font, x + LEFT + EDIT_W + 4, y + EDIT_Y, W - 2 * LEFT - EDIT_W - 4, 16, Component.translatable(GUI + "done"), mouseX, mouseY, false, true);
		for (int i = 0; i < STYLES; i++) {
			card(g, x + cardX(i), y + CARD_Y, i, LogicUi.inside(x + cardX(i), y + CARD_Y, CARD_W, CARD_H, mouseX, mouseY));
		}
		boolean warned = warning != null && Util.getMillis() < warnedUntil;
		g.text(font, LogicUi.trim(font, (warned ? warning : Component.translatable(GUI + "hint")).getString(), W - 16), x + LEFT, y + HINT_Y, warned ? LogicUi.BAD : LogicUi.TEXT_DIM, false);
	}

	private static int cardX(int index) {
		return LEFT + index * (CARD_W + 3);
	}

	private void card(GuiGraphicsExtractor g, int x, int y, int index, boolean over) {
		boolean chosen = index == style.ordinal();
		g.fill(x, y, x + CARD_W, y + CARD_H, chosen ? LogicUi.AMBER : over && fits[index] ? LogicUi.TEXT : LogicUi.EDGE_LIGHT);
		g.fill(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1, LogicUi.PANEL_INSET);
		g.blit(RenderPipelines.GUI_TEXTURED, picture(index), x + 1, y + 1, (IMAGE_W - CARD_W) / 2 + 1, 1, CARD_W - 2, 34, IMAGE_W, IMAGE_H);
		if (!fits[index]) {
			g.fill(x + 1, y + 1, x + CARD_W - 1, y + 35, 0xB0181B1F);
		}
		String name = Component.translatable(fits[index] ? GUI + "style." + style(index) : GUI + "long").getString();
		g.text(font, LogicUi.trim(font, name, CARD_W - 6), x + (CARD_W - Math.min(CARD_W - 6, font.width(name))) / 2, y + 37,
			!fits[index] ? LogicUi.BAD : chosen ? LogicUi.AMBER : LogicUi.TEXT, false);
	}

	private static String style(int index) {
		return SignStyle.of(index).name().toLowerCase(Locale.ROOT);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	// ---------------------------------------------------------------- souris et clavier

	private void click() {
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (received && event.button() == 0) {
			for (int i = 0; i < STYLES; i++) {
				if (LogicUi.inside(leftPos + cardX(i), topPos + CARD_Y, CARD_W, CARD_H, event.x(), event.y())) {
					if (fits[i] && i != style.ordinal()) {
						style = SignStyle.of(i);
						click();
						ClientBlockScreens.send(menu.containerId, SignBlockEntity.FIELD_STYLE, new ConfigValue.Num(i));
						save();
					}
					return true;
				}
			}
			if (LogicUi.inside(leftPos + LEFT + EDIT_W + 4, topPos + EDIT_Y, W - 2 * LEFT - EDIT_W - 4, 16, event.x(), event.y())) {
				click();
				onClose();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	/** Tant qu'on écrit, les lettres vont au texte : le E n'est pas l'inventaire. */
	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 257 || event.key() == 335) {
			click();
			onClose();
			return true;
		}
		if (edit.isFocused() && !event.isEscape()) {
			edit.keyPressed(event);
			return true;
		}
		return super.keyPressed(event);
	}
}
