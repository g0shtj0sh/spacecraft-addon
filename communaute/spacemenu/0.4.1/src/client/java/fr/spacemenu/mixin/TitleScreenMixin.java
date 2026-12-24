package fr.spacemenu.mixin;

import fr.spacemenu.SpaceMenu;
import fr.spacemenu.TitleLayout;
import fr.spacemenu.TitleScaling;
import fr.spacemenu.space.SpaceScene;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.LogoRenderer;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TitleScreen.class)
abstract class TitleScreenMixin extends Screen {
	@Unique
	private static final Identifier LOGO = SpaceMenu.id("textures/gui/logo.png");
	@Unique
	private int spaceMenu$mouseX;
	@Unique
	private int spaceMenu$mouseY;

	private TitleScreenMixin(Component title) {
		super(title);
	}

	/** L'écran se croit plus petit : on le dessine ensuite agrandi d'autant. */
	@Inject(method = "init()V", at = @At("HEAD"))
	private void spaceMenu$virtualSize(CallbackInfo ci) {
		float k = TitleScaling.factor();
		width = Math.round(minecraft.getWindow().getGuiScaledWidth() / k);
		height = Math.round(minecraft.getWindow().getGuiScaledHeight() / k);
	}

	@Inject(method = "init()V", at = @At("TAIL"))
	private void spaceMenu$arrange(CallbackInfo ci) {
		TitleLayout.arrange(children(), width, height);
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void spaceMenu$rememberMouse(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		spaceMenu$mouseX = mouseX;
		spaceMenu$mouseY = mouseY;
	}

	/** L'espace à la place du panorama. */
	@Redirect(method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/TitleScreen;extractPanorama(Lnet/minecraft/client/gui/GuiGraphicsExtractor;F)V"))
	private void spaceMenu$space(TitleScreen self, GuiGraphicsExtractor graphics, float a) {
		float k = TitleScaling.factor();
		SpaceScene.extract(graphics, graphics.guiWidth(), graphics.guiHeight(), (int) (spaceMenu$mouseX * k), (int) (spaceMenu$mouseY * k));
		// Tout ce qui suit (logo, boutons, textes) est dessiné agrandi.
		graphics.pose().pushMatrix();
		graphics.pose().scale(k);
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void spaceMenu$endScale(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		graphics.pose().popMatrix();
	}

	/** Les nouvelles de Realms s'accrochaient au centre de l'écran, au milieu du décor : on les retire. */
	@Inject(method = "realmsNotificationsEnabled", at = @At("HEAD"), cancellable = true)
	private void spaceMenu$noRealmsNews(CallbackInfoReturnable<Boolean> cir) {
		cir.setReturnValue(false);
	}

	/** Le logo SpaceCraft, en haut à gauche, à la place de celui de Minecraft. */
	@Redirect(method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/LogoRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IF)V"))
	private void spaceMenu$logo(LogoRenderer logo, GuiGraphicsExtractor graphics, int screenWidth, float alpha) {
		int w = TitleLayout.logoWidth(screenWidth);
		int h = TitleLayout.logoHeight(screenWidth);
		graphics.blit(RenderPipelines.GUI_TEXTURED, LOGO, TitleLayout.MARGIN - 4, TitleLayout.logoTop(), 0, 0, w, h, 600, 193, 600, 193,
			ARGB.white(alpha));
	}

	/** Pas de phrase jaune qui clignote : elle n'a plus sa place sans le logo de Minecraft. */
	@Redirect(method = "extractRenderState",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/SplashRenderer;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;ILnet/minecraft/client/gui/Font;F)V"))
	private void spaceMenu$noSplash(SplashRenderer splash, GuiGraphicsExtractor graphics, int screenWidth, Font font, float alpha) {
	}
}
