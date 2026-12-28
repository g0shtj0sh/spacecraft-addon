package fr.spacedeco.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.spacecraft.client.construction.ConstructionPaletteScreen;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.core.definition.ConstructionDefinitions;
import fr.spacedeco.client.neon.NeonScreen;
import fr.spacedeco.client.trap.StyleScreen;
import fr.spacedeco.neon.Neon;
import fr.spacedeco.neon.NeonMount;
import fr.spacedeco.neon.NeonShape;
import fr.spacedeco.trap.TrapBlock;
import fr.spacedeco.trap.TrapBlocks;
import fr.spacedeco.trap.TrapStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Trois cases pour les trappes, une par taille, et deux pour les néons, collés ou écartés : la palette montre le dernier modèle pris, et un
 * clic droit ouvre tous les autres.
 */
@Mixin(ConstructionPaletteScreen.class)
abstract class ConstructionPaletteScreenMixin extends Screen {
	/** La moitié d'une case. */
	@Unique
	private static final int spacedeco$HALF = 10;
	/** Les familles : les tailles de trappes, à partir de 1, puis les poses de néons. */
	@Unique
	private static final int spacedeco$FAMILIES = TrapBlocks.SIZES + NeonMount.values().length;

	@Shadow
	@Final
	private InteractionHand hand;

	private ConstructionPaletteScreenMixin(Component title) {
		super(title);
	}

	@Shadow
	public abstract double @Nullable [] cellCenter(Block block);

	@Inject(method = "init", at = @At("HEAD"))
	private void spacedeco$showChosen(CallbackInfo ci) {
		if (minecraft.player != null) {
			Block held = ConstructionToolItem.selectedBlock(minecraft.player.getItemInHand(hand));
			StyleScreen.front(held);
			NeonScreen.front(held);
		}
	}

	/** Le modèle que la palette montre pour une famille. */
	@Unique
	private static Block spacedeco$front(int family) {
		return family <= TrapBlocks.SIZES ? StyleScreen.front(family) : NeonScreen.front(NeonMount.values()[family - TrapBlocks.SIZES - 1]);
	}

	/** La décoration juste sous l'armure, avec les portes : tout en bas, il faudrait descendre à la molette pour la voir. */
	@WrapOperation(method = "layout", at = @At(value = "INVOKE", target = "Lcom/spacecraft/core/definition/ConstructionDefinitions;declared()Ljava/util/List;"))
	private List<ConstructionDefinitions.Entry> spacedeco$afterArmor(Operation<List<ConstructionDefinitions.Entry>> original) {
		List<ConstructionDefinitions.Entry> sorted = new ArrayList<>(original.call());
		sorted.sort(Comparator.comparingInt(entry -> entry.category() == ConstructionDefinitions.Category.ARMOR ? 0 : entry.block() instanceof TrapBlock || entry.block() instanceof Neon ? 1 : 2));
		return sorted;
	}

	@WrapOperation(method = "layout", at = @At(value = "INVOKE", target = "Lcom/spacecraft/core/definition/ConstructionDefinitions$Entry;isLeader()Z"))
	private boolean spacedeco$onePerSize(ConstructionDefinitions.Entry entry, Operation<Boolean> original) {
		return original.call(entry) && switch (entry.block()) {
			case TrapBlock trap -> StyleScreen.front(trap.size) == trap;
			case Neon neon -> NeonScreen.front(neon.mount()) == neon;
			default -> true;
		};
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void spacedeco$openStyles(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> result) {
		int family = event.button() == 1 ? spacedeco$familyAt(event.x(), event.y()) : 0;
		if (family > 0) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			minecraft.gui.setScreen(family <= TrapBlocks.SIZES ? new StyleScreen(this, hand, family)
				: new NeonScreen(this, hand, NeonMount.values()[family - TrapBlocks.SIZES - 1]));
			result.setReturnValue(true);
		}
	}

	/** La famille sous la souris, ou 0. */
	@Unique
	private int spacedeco$familyAt(double x, double y) {
		for (int family = 1; family <= spacedeco$FAMILIES; family++) {
			double[] center = cellCenter(spacedeco$front(family));
			if (center != null && Math.abs(x - center[0]) < spacedeco$HALF && Math.abs(y - center[1]) < spacedeco$HALF) {
				return family;
			}
		}
		return 0;
	}

	/** La taille en petit et le même coin ambre que les blocs de SpaceCraft qui ont des formes. */
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void spacedeco$marks(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		for (int family = 1; family <= spacedeco$FAMILIES; family++) {
			double[] center = cellCenter(spacedeco$front(family));
			if (center == null) {
				continue;
			}
			int x = (int) center[0] + spacedeco$HALF - 2, y = (int) center[1] + spacedeco$HALF - 2;
			for (int i = 0; i < 4; i++) {
				graphics.fill(x - 4 + i, y - 1 - i, x, y - i, 0xFFFFB000);
			}
			if (family > TrapBlocks.SIZES) {
				continue;
			}
			graphics.pose().pushMatrix();
			graphics.pose().translate((float) center[0] - spacedeco$HALF + 2, (float) center[1] - spacedeco$HALF + 2);
			graphics.pose().scale(0.5F, 0.5F);
			graphics.text(font, family + "x" + family, 0, 0, 0xFFE6EAEE, true);
			graphics.pose().popMatrix();
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V"))
	private void spacedeco$tellStyles(GuiGraphicsExtractor graphics, Font font, List<Component> lines, Optional<?> image, int mouseX, int mouseY, Operation<Void> original) {
		int family = spacedeco$familyAt(mouseX, mouseY);
		if (family > 0) {
			lines = new ArrayList<>(lines);
			lines.add((family <= TrapBlocks.SIZES ? Component.translatable("gui.spacedeco.styles.open", TrapStyle.values().length)
				: Component.translatable("gui.spacedeco.neons.open", NeonShape.values().length)).withStyle(ChatFormatting.YELLOW));
		}
		original.call(graphics, font, lines, image, mouseX, mouseY);
	}
}
