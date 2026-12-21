package fr.spacecraftsuit.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.spacecraft.client.input.ModKeyMappings;
import com.spacecraft.client.tabs.InventoryTabBar;
import com.spacecraft.client.tabs.InventoryTabs;
import fr.spacecraftsuit.Finish;
import fr.spacecraftsuit.Marking;
import fr.spacecraftsuit.PieceLook;
import fr.spacecraftsuit.SpaceCraftSuit;
import fr.spacecraftsuit.SuitLook;
import fr.spacecraftsuit.SuitSlot;
import fr.spacecraftsuit.SuitStandBlockEntity;
import fr.spacecraftsuit.SuitStatus;
import fr.spacecraftsuit.VisorLook;
import fr.spacecraftsuit.client.ClientLooks;
import fr.spacecraftsuit.client.JetpackPose;
import fr.spacecraftsuit.client.Outfits;
import fr.spacecraftsuit.client.gui.SuitScreen;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** Joue une vraie partie : onglet, menu, tenues, oxygène, jetpack, porte-scaphandre, sauvegarde. */
public final class SuitClientTest implements FabricClientGameTest {
	private static final int[][] STYLES = {{0xF4F4F0, 0xE07B1F}, {0x5C6B3A, 0x2C2F35}, {0x1F4FA3, 0xFFD84A}, {0xB0B6BE, 0xD9302C}};
	private static final String KEY = "spacecraft_suit.";

	private static final List<String> FAILURES = Collections.synchronizedList(new ArrayList<>());

	private ClientGameTestContext context;
	private TestSingleplayerContext world;

	@Override
	public void runTest(ClientGameTestContext given) {
		context = given;
		context.getInput().resizeWindow(1280, 960);
		oldOutfitStillReads();
		TestWorldSave save;
		SuitLook last;
		try (TestSingleplayerContext first = context.worldBuilder().create()) {
			world = first;
			save = world.getWorldSave();
			command("gamemode survival @a");
			command("time set noon");
			command("item replace entity @a armor.head with diamond_helmet");
			command("item replace entity @a armor.chest with elytra");
			command("item replace entity @a armor.legs with diamond_leggings");
			command("item replace entity @a armor.feet with netherite_boots");
			context.waitTicks(150);
			french();
			int armor = onServer(ServerPlayer::getArmorValue);

			if ("flight".equals(System.getenv("SUIT_TEST"))) {
				wear(series(3));
				flight();
				throw new AssertionError("Essai partiel terminé. " + FAILURES);
			}
			openFromInventory();
			menu();
			starLord();
			// Pour retoucher un modèle sans attendre toute la partie.
			if ("starlord".equals(System.getenv("SUIT_TEST"))) {
				throw new AssertionError("Essai partiel terminé. " + FAILURES);
			}
			outfits();
			looks();
			living();
			stand();

			check(armor > 0 && armor == onServer(ServerPlayer::getArmorValue), "la protection a changé");
			check(onServer(p -> p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)), "les élytres ne sont plus équipées");
			context.setScreen(SuitScreen::new);
			click("enabled");
			close();
			camera(CameraType.THIRD_PERSON_FRONT);
			shot("90-cache");
			last = serverLook();
			check(!last.enabled(), "le bouton n'a pas caché le scaphandre");
		}
		try (TestSingleplayerContext again = save.open()) {
			world = again;
			context.waitTicks(20);
			check(last.equals(serverLook()), "le scaphandre n'est pas sauvegardé");
			check(last.equals(look()), "le client ne reçoit pas le scaphandre sauvegardé");
		}
		if (!FAILURES.isEmpty()) {
			throw new AssertionError(FAILURES.size() + " erreur(s) : " + String.join(" | ", FAILURES));
		}
	}

	private void oldOutfitStillReads() {
		StringBuilder pieces = new StringBuilder();
		for (int i = 0; i < 10; i++) {
			pieces.append(i == 0 ? "" : ",").append("{\"choice\":2,\"main\":1234567,\"detail\":89}");
		}
		SuitLook old = SuitLook.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
			"{\"enabled\":true,\"pieces\":[" + pieces + "],\"visor\":{\"type\":2,\"color\":5,\"opacity\":55}}")).getOrThrow();
		check(old.enabled() && old.piece(SuitSlot.HELMET).choice() == 2 && old.piece(SuitSlot.TORSO).main() == 1234567, "une tenue 0.1 est perdue");
		check(old.accessories() == 2 && old.lights() == SuitLook.DEFAULT_LIGHTS, "l'accessoire de la 0.1 est perdu : " + old.accessories());
		check(new Marking("§kAB\nçé1234567890", true, true, 0).text().equals("kABçé12345"), "le texte n'est pas nettoyé");
	}

	private void openFromInventory() {
		context.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		context.waitTicks(5);
		double[] tab = context.computeOnClient(mc -> {
			InventoryTabBar bar = InventoryTabs.barOf(mc.gui.screen());
			return new double[]{bar.getX() + bar.getWidth() + 14, bar.getY() + 14};
		});
		clickAt(tab[0], tab[1]);
		context.waitForScreen(SuitScreen.class);
		context.waitTicks(3);
		check(!look().enabled(), "le scaphandre est porté sans l'avoir demandé");
		shot("10-ouverture");
	}

	private void menu() {
		// Première modification : le scaphandre s'enfile tout seul.
		click("model.helmet.3");
		check(look().enabled() && look().piece(SuitSlot.HELMET).choice() == 3, "le premier choix n'enfile pas le scaphandre");
		// Couleur toute prête : deuxième ligne, deuxième colonne.
		double[] palette = widget("color.palette");
		double cell = Math.min((int) (palette[2] * 52 / 100 - 9) / 8, (int) ((palette[3] - 15) / 4));
		clickAt(palette[0] + palette[2] - cell * 6.5, palette[1] + cell * 1.5);
		check(look().piece(SuitSlot.HELMET).main() == 0xD9302C, "la couleur prête ne marche pas");
		// Palette libre : en haut à droite du carré, puis glissement sur la barre de teinte.
		double barX = palette[0] + palette[2] - cell * 8 - 4 - 4;
		dragFrom(barX, palette[1] + 2, barX, palette[1] + palette[3] / 3);
		int green = look().piece(SuitSlot.HELMET).main();
		check((green >> 8 & 255) > (green >> 16 & 255) && (green >> 8 & 255) > (green & 255), "la barre de teinte ne donne pas du vert : " + Integer.toHexString(green));
		clickAt(palette[0] + 2, palette[1] + 2);
		check((look().piece(SuitSlot.HELMET).main() & 0xF0F0F0) == 0xF0F0F0, "le coin du carré n'est pas blanc");
		// Un glissement complet = une seule annulation.
		click("undo");
		check(look().piece(SuitSlot.HELMET).main() == green, "annuler ne revient pas au vert");
		// Code de couleur tapé au clavier.
		double[] hex = widget("color.hex");
		clickAt(hex[0] + 10, hex[1] + 6);
		context.getInput().typeChars("#1F4FA3");
		context.waitTicks(1);
		check(look().piece(SuitSlot.HELMET).main() == 0x1F4FA3, "le code tapé n'est pas appliqué");
		click("color.detail");
		clickAt(palette[0] + palette[2] - cell * 1.5, palette[1] + cell * 1.5);
		check(look().piece(SuitSlot.HELMET).detail() == 0xFFD84A, "les détails ne se colorent pas");
		click("finish.metal");
		context.waitTicks(10);
		shot("11-couleurs");
		click("page.models");
		context.waitTicks(10);
		shot("11-modeles");
		scrollbar();
		click("page.colors");
		context.waitTicks(10);
		shot("11-couleurs-bas");
		click("color.everywhere");
		check(look().piece(SuitSlot.LEFT_BOOT).equals(look().piece(SuitSlot.HELMET).withChoice(0)), "peindre tout pareil ne marche pas");

		click("section.arms");
		click("model.arm.1");
		check(look().piece(SuitSlot.LEFT_ARM).choice() == 1 && look().piece(SuitSlot.RIGHT_ARM).choice() == 1, "les deux bras ne changent pas ensemble");
		click("side.left");
		click("model.arm.3");
		check(look().piece(SuitSlot.LEFT_ARM).choice() == 3 && look().piece(SuitSlot.RIGHT_ARM).choice() == 1, "les bras ne sont pas indépendants");
		context.waitTicks(3);
		shot("12-bras");
		click("side.both");

		click("section.accessories");
		for (int i = 0; i < 14; i++) {
			click("model.accessory." + i);
		}
		click("model.accessory.1");
		check(look().accessories() == 0b11111111111101, "les accessoires ne s'ajoutent pas");
		context.waitTicks(3);
		shot("13-accessoires");

		click("section.marking");
		double[] text = widget("marking.text");
		clickAt(text[0] + 20, text[1] + 8);
		// La touche E du clavier ferme l'inventaire, sauf quand on écrit.
		context.getInput().pressKey(GLFW.GLFW_KEY_E);
		context.getInput().typeChars("Zoe 07");
		context.waitTicks(3);
		check(look().marking().text().equals("Zoe 07"), "le nom n'est pas retenu : " + look().marking().text());
		shot("14-nom");
		click("section.lights");
		context.waitTicks(3);
		shot("15-lumieres");
		click("section.visor");
		click("visor.tinted");
		context.waitTicks(3);
		shot("16-visiere");
		click("section.back");
		click("model.backpack.3");
		context.waitTicks(12);
		check(look().piece(SuitSlot.BACKPACK).choice() == 4, "le module du bas de la page ne se choisit pas");
		shot("17-dos");
		// Clic sur le torse dans l'aperçu : on arrive dans la rubrique.
		click("section.helmet");
		double[] list = widget("section.outfits");
		double[] power = widget("preview.visor");
		clickAt(power[0] + power[2] / 2, (list[1] + power[1]) / 2 - 85);
		context.waitTicks(3);
		shot("18-clic-apercu");
		check(context.computeOnClient(mc -> find("model.helmet.4") == null && find("side.left") == null && find("model.torso.3") != null), "cliquer sur le torse n'ouvre pas la rubrique");
	}

	private void starLord() {
		click("section.helmet");
		SuitLook before = look();
		click("model.helmet.14");
		context.waitTicks(3);
		check(look().piece(SuitSlot.HELMET).main() == 0x3A404C && look().piece(SuitSlot.HELMET).choice() == SuitSlot.STAR_LORD, "le casque n'arrive pas avec ses couleurs");
		shot("70-menu");
		click("model.helmet.1");
		check(look().piece(SuitSlot.HELMET).equals(before.piece(SuitSlot.HELMET).withChoice(1)), "les couleurs d'avant ne reviennent pas");
		SuitLook worn = SuitLook.DEFAULT.withEnabled(true).withPiece(SuitSlot.HELMET, new PieceLook(SuitSlot.STAR_LORD, 0x3A404C, 0xA87424, Finish.MATTE))
			.withPiece(SuitSlot.TORSO, new PieceLook(7, 0x5A2A22, 0x3A2018, Finish.WORN)).withPiece(SuitSlot.BACKPACK, new PieceLook(0, 0, 0, Finish.MATTE));
		context.setScreen(() -> null);
		wear(worn);
		setHelmet(true);
		camera(CameraType.THIRD_PERSON_FRONT);
		context.runOnClient(mc -> mc.options.fov().set(65));
		// De face, puis de trois quarts en tournant la tête.
		for (int angle = 0; angle < 2; angle++) {
			if (angle == 1) {
				context.setScreen(SuitScreen::new);
				context.waitTicks(5);
			}
			shot("71-ferme-" + angle);
			if (angle == 0) {
				context.getInput().pressKey(ModKeyMappings.HELMET);
			} else {
				click("preview.visor");
			}
			for (int step = 1; step <= 7; step++) {
				context.waitTicks(3);
				shot("72-repli-" + angle + step);
			}
			context.waitTicks(10);
			shot("73-ouvert-" + angle);
		}
		check(!status().helmetClosed(), "le casque de Star-Lord ne s'ouvre pas");
		click("preview.visor");
		click("undo");
		context.runOnClient(mc -> ClientLooks.edit(before));
		context.setScreen(SuitScreen::new);
		context.waitTicks(12);
	}

	private void outfits() {
		context.runOnClient(mc -> {
			for (int i = 0; i < Outfits.SLOTS; i++) {
				Outfits.remove(i);
			}
		});
		context.setScreen(SuitScreen::new);
		click("section.outfits");
		context.waitTicks(3);
		shot("20-tenues-vides");
		SuitLook mine = look();
		click("outfit.empty");
		for (int style = 0; style < 4; style++) {
			SuitLook other = style(style);
			context.runOnClient(mc -> ClientLooks.edit(other));
			click("outfit.empty");
		}
		context.waitTicks(10);
		shot("21-tenues");
		String name = context.computeOnClient(mc -> Outfits.get(0).name());
		pressNamed(name);
		check(look().equals(mine), "la tenue gardée ne revient pas");
		click("outfit.delete");
		check(context.computeOnClient(mc -> Outfits.get(0)) != null, "suppression sans confirmation");
		click("outfit.delete.sure");
		check(context.computeOnClient(mc -> Outfits.get(0)) == null, "la tenue n'est pas supprimée");
		context.getInput().resizeWindow(1920, 1080);
		context.waitTicks(5);
		shot("22-grand-ecran");
		context.getInput().resizeWindow(1280, 960);
		context.waitTicks(5);
	}

	private void looks() {
		for (int style = 0; style < 4; style++) {
			wear(style(style));
			setHelmet(true);
			camera(CameraType.THIRD_PERSON_FRONT);
			shot("30-face-" + style);
			camera(CameraType.THIRD_PERSON_BACK);
			shot("31-dos-" + style);
			camera(CameraType.THIRD_PERSON_FRONT);
			context.getInput().pressKey(ModKeyMappings.HELMET);
			context.waitTicks(4);
			shot("32-mi-course-" + style);
			context.waitTicks(20);
			shot("33-ouvert-" + style);
			check(!status().helmetClosed(), "le casque devrait être ouvert");
		}
		String[] names = {"voyageur", "lunaire", "ingenieur", "sentinelle", "cyber", "colosse", "nomade", "spectre"};
		for (int i = 0; i < 8; i++) {
			wear(series(i));
			setHelmet(true);
			camera(CameraType.THIRD_PERSON_FRONT);
			shot("60-face-" + names[i]);
			camera(CameraType.THIRD_PERSON_BACK);
			shot("61-dos-" + names[i]);
			setHelmet(false);
			camera(CameraType.THIRD_PERSON_FRONT);
			shot("62-ouvert-" + names[i]);
		}
		camera(CameraType.THIRD_PERSON_BACK);
		context.getInput().holdKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keySprint);
		context.waitTicks(20);
		shot("63-cape-en-course");
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().releaseKey(o -> o.keySprint);
		context.waitTicks(10);
		camera(CameraType.THIRD_PERSON_FRONT);
		for (int helmet = 4; helmet < 6; helmet++) {
			SuitLook look = style(helmet - 4);
			wear(look.withPiece(SuitSlot.HELMET, look.piece(SuitSlot.HELMET).withChoice(helmet))
				.withVisor(new VisorLook(VisorLook.Type.CLEAR, 0, 50)).withAccessories(0));
			setHelmet(true);
			shot("34-casque-" + helmet);
			setHelmet(false);
			shot("35-casque-ouvert-" + helmet);
		}
		camera(CameraType.FIRST_PERSON);
		shot("36-premiere-personne");
	}

	private void living() {
		wear(style(3).withVisor(new VisorLook(VisorLook.Type.CLEAR, 0, 50)).withAccessories(0b1010).withLights(0x5FE0C0)
			.withPiece(SuitSlot.BACKPACK, new PieceLook(4, 0xB0B6BE, 0xD9302C, Finish.METAL)));
		setHelmet(true);
		command("spacecraft suit @a fill");
		context.waitTicks(10);
		camera(CameraType.THIRD_PERSON_FRONT);
		check(status().oxygen() == SuitStatus.Oxygen.GOOD, "l'oxygène plein n'est pas vu");
		shot("40-oxygene-plein");
		double full = onServer(p -> com.spacecraft.survival.SuitService.existing(p).oxygen());
		command("spacecraft suit @a set oxygen " + full * 0.2);
		context.waitTicks(10);
		check(status().oxygen() == SuitStatus.Oxygen.LOW, "l'oxygène bas n'est pas vu");
		shot("41-oxygene-bas");
		command("spacecraft suit @a set oxygen " + full * 0.06);
		context.waitTicks(70);
		check(status().oxygen() == SuitStatus.Oxygen.CRITICAL && status().fogged(), "le manque d'oxygène n'est pas vu");
		shot("42-oxygene-critique");
		command("spacecraft suit @a set oxygen 0");
		context.waitTicks(25);
		check(status().oxygen() == SuitStatus.Oxygen.LOW && !status().helmetClosed(), "alarme rouge alors que l'air est respirable");
		command("spacecraft suit @a fill");
		context.getInput().pressKey(ModKeyMappings.JETPACK);
		context.waitTicks(3);
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(14);
		check(status().thrusting(), "la poussée du jetpack n'est pas vue");
		camera(CameraType.THIRD_PERSON_BACK);
		shot("43-jetpack");
		context.getInput().releaseKey(o -> o.keyJump);
		context.getInput().pressKey(ModKeyMappings.JETPACK);
		context.waitTicks(80);
		check(!status().thrusting(), "les flammes ne s'éteignent pas");
		flight();
	}

	private void stand() {
		camera(CameraType.FIRST_PERSON);
		BlockPos pos = onServer(p -> p.blockPosition().offset(0, 0, 3));
		command("fill " + at(pos.offset(-2, 0, -3)) + " " + at(pos.offset(3, 3, 3)) + " air");
		command("fill " + at(pos.offset(-2, -1, -3)) + " " + at(pos.offset(3, -1, 3)) + " smooth_stone");
		command("setblock " + at(pos) + " spacecraft_suit:suit_stand[facing=north]");
		command("tp @a " + (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() - 1.5) + " 0 30");
		context.waitTicks(10);
		shot("50-porte-vide");
		SuitLook shown = look();
		context.getInput().pressMouse(1);
		context.waitTicks(5);
		SuitLook onStand = world.getServer().computeOnServer(s -> ((SuitStandBlockEntity) s.overworld().getBlockEntity(pos)).look());
		check(shown.equals(onStand), "la tenue n'est pas exposée");
		SuitLook other = style(2);
		wear(other);
		context.getInput().pressMouse(1);
		context.waitTicks(8);
		check(shown.equals(look()) && shown.equals(serverLook()), "la tenue exposée n'est pas enfilée");
		wear(other);
		context.getInput().holdShift();
		context.waitTicks(3);
		context.getInput().pressMouse(1);
		context.waitTicks(3);
		context.getInput().releaseShift();
		context.waitTicks(5);
		check(other.equals(world.getServer().computeOnServer(s -> ((SuitStandBlockEntity) s.overworld().getBlockEntity(pos)).look())),
			"accroupi, la tenue exposée n'est pas remplacée");
		command("setblock " + at(pos.offset(2, 0, 0)) + " spacecraft_suit:suit_stand[facing=north]");
		command("tp @a " + (pos.getX() + 1.5) + " " + pos.getY() + " " + (pos.getZ() - 3.0) + " 0 12");
		context.waitTicks(5);
		context.runOnClient(mc -> mc.options.fov().set(50));
		context.waitTicks(5);
		shot("51-porte-scaphandre");
		check(onServer(p -> p.level().getServer().getRecipeManager().getRecipes().stream()
			.anyMatch(r -> r.id().identifier().equals(SpaceCraftSuit.id("suit_stand")))), "pas de recette");
	}

	/** Vol au jetpack : le personnage doit s'animer, et redevenir normal une fois posé. */
	private void flight() {
		command("spacecraft suit @a fill");
		BlockPos ground = onServer(ServerPlayer::blockPosition);
		command("tp @a ~ ~ ~ 0 0");
		context.getInput().pressKey(ModKeyMappings.JETPACK);
		context.getInput().holdKey(o -> o.keyJump);
		context.waitTicks(25);
		context.getInput().releaseKey(o -> o.keyJump);
		context.waitTicks(10);
		check(status().jetFlying(), "le vol au jetpack n'est pas vu");
		camera(CameraType.THIRD_PERSON_BACK);
		shot("80-vol-stationnaire");
		context.getInput().holdKey(o -> o.keyUp);
		context.waitTicks(25);
		shot("81-vol-avant");
		context.runOnClient(mc -> mc.player.setXRot(55.0F));
		context.waitTicks(3);
		shot("82-vol-avant-dessus");
		context.runOnClient(mc -> mc.player.setXRot(0.0F));
		context.getInput().releaseKey(o -> o.keyUp);
		context.getInput().holdKey(o -> o.keyRight);
		context.waitTicks(20);
		shot("83-vol-cote");
		context.getInput().releaseKey(o -> o.keyRight);
		camera(CameraType.THIRD_PERSON_FRONT);
		context.getInput().holdKey(o -> o.keyLeft);
		context.waitTicks(20);
		shot("84-vol-cote-face");
		context.getInput().releaseKey(o -> o.keyLeft);
		side("86-profil-avant", 0.0, 0.32, 0.0);
		side("87-profil-arriere", 0.0, -0.2, 0.0);
		side("89-montee", 0.0, 0.0, 0.35);
		side("89-descente", 0.0, 0.0, -0.35);
		side("88-profil-cote", 0.3, 0.0, 0.0);
		context.setScreen(() -> null);
		context.getInput().pressKey(ModKeyMappings.JETPACK);
		// Approche du sol, comme pour se poser.
		command("tp @a " + ground.getX() + " " + (ground.getY() + 1.6) + " " + ground.getZ());
		context.waitTicks(2);
		context.setScreen(SuitScreen::new);
		context.waitTicks(3);
		for (int i = 0; i < 6; i++) {
			context.runOnClient(mc -> mc.player.setDeltaMovement(0.0, -0.12, 0.0));
			context.waitTick();
		}
		shot("8a-atterrissage");
		context.setScreen(() -> null);
		command("tp @a " + ground.getX() + " " + ground.getY() + " " + ground.getZ());
		context.waitFor(mc -> mc.player.onGround(), 400);
		context.waitTicks(30);
		check(!status().jetFlying(), "toujours en vol une fois posé");
		check(context.computeOnClient(mc -> JetpackPose.update(mc.player, 1.0F, mc.player.yBodyRot) == null), "la pose de vol reste au sol");
		shot("85-pose");
	}

	/** Vu de profil dans l'aperçu du menu, pendant que le joueur file dans une direction (blocs par tick, droite et avant). */
	private void side(String name, double right, double forward, double up) {
		if (!(context.computeOnClient(mc -> mc.gui.screen()) instanceof SuitScreen)) {
			context.setScreen(SuitScreen::new);
			context.waitTicks(3);
			double[] p = widget("preview.visor");
			dragFrom(p[0] + 10, p[1] - 80, p[0] + 70, p[1] - 80);
		}
		for (int i = 0; i < 30; i++) {
			context.runOnClient(mc -> {
				float yaw = mc.player.getYRot() * Mth.DEG_TO_RAD;
				double dx = -right * Mth.cos(yaw) - forward * Mth.sin(yaw);
				double dz = -right * Mth.sin(yaw) + forward * Mth.cos(yaw);
				mc.player.setDeltaMovement(dx, up != 0.0 ? up : mc.player.getDeltaMovement().y, dz);
			});
			context.waitTick();
		}
		shot(name);
	}

	// --- Outils ---

	private static SuitLook style(int style) {
		SuitLook look = SuitLook.DEFAULT.withEnabled(true)
			.withVisor(new VisorLook(VisorLook.Type.ALL[style % 3], 0xE0A020, 55))
			.withAccessories(new int[]{0b1, 0b1000110, 0b10110000, 0b1010}[style])
			.withMarking(new Marking(new String[]{"07", "ZOE", "ALPHA 2", "TITAN"}[style], true, true, 0xFFFFFF))
			.withEveryPiece(p -> new PieceLook(p.choice(), STYLES[style][0], STYLES[style][1], Finish.ALL[new int[]{0, 3, 1, 2}[style]]));
		for (SuitSlot slot : SuitSlot.ALL) {
			if (slot != SuitSlot.ACCESSORY) {
				look = look.withPiece(slot, look.piece(slot).withChoice((slot == SuitSlot.BACKPACK ? 1 : 0) + style));
			}
		}
		return look;
	}

	/** Les séries 0.3, dans les couleurs des images qui les ont inspirées. */
	private static SuitLook series(int i) {
		int[][] paint = {{0xE0A52A, 0xE8E4DA}, {0xF0EFEA, 0xB03A34}, {0x2A3A66, 0xF0F0F0}, {0x2A4C94, 0xD0A544},
			{0xDADDE4, 0x5A6070}, {0xB4BAC4, 0xB02A2E}, {0xC9C4B6, 0x4A4E5C}, {0xCFC6D8, 0x8E6FA8}};
		int[] glass = {0x0A0C10, 0xE0A020, 0x10131A, 0x0C1018, 0x10141C, 0x200A0C, 0x701014, 0x801018};
		SuitLook look = SuitLook.DEFAULT.withEnabled(true).withVisor(new VisorLook(VisorLook.Type.OPAQUE, glass[i], 90))
			.withMarking(new Marking("0" + (i + 1), i % 2 == 1, true, 0xFFFFFF))
			.withLights(i == 5 || i == 6 ? 0xFF4A30 : 0x9FE8FF)
			.withEveryPiece(p -> new PieceLook(p.choice(), paint[i][0], paint[i][1], Finish.MATTE));
		for (SuitSlot slot : SuitSlot.ALL) {
			if (slot != SuitSlot.ACCESSORY) {
				look = look.withPiece(slot, look.piece(slot).withChoice(slot.choices() - 8 + i));
			}
		}
		return look;
	}

	/** Attrape la barre de défilement et la tire jusqu'en bas. */
	private void scrollbar() {
		double[] page = context.computeOnClient(mc -> {
			for (GuiEventListener child : mc.gui.screen().children()) {
				if (child instanceof AbstractContainerWidget p) {
					return new double[]{p.getRight() - 2, p.getY() + 5, p.getBottom() + 10};
				}
			}
			throw new AssertionError("pas de page");
		});
		dragFrom(page[0], page[1], page[0], page[2]);
		context.waitTicks(3);
		double[] state = context.computeOnClient(mc -> {
			for (GuiEventListener child : mc.gui.screen().children()) {
				if (child instanceof AbstractContainerWidget p) {
					return new double[]{p.scrollAmount(), p.maxScrollAmount()};
				}
			}
			return null;
		});
		check(state[1] > 0 && state[0] == state[1], "la barre de défilement ne va pas en bas : " + state[0] + "/" + state[1]);
	}

	private void wear(SuitLook look) {
		context.runOnClient(mc -> ClientLooks.edit(look));
		context.waitTicks(12);
		check(look.equals(serverLook()), "le serveur n'a pas reçu la tenue");
	}

	private void close() {
		context.setScreen(() -> null);
		context.waitTicks(12);
	}

	private void french() {
		context.runOnClient(mc -> {
			mc.getLanguageManager().setSelected("fr_fr");
			mc.options.languageCode = "fr_fr";
		});
		CompletableFuture<?> reload = context.computeOnClient(Minecraft::reloadResourcePacks);
		context.waitFor(mc -> reload.isDone() && mc.gui.overlay() == null);
	}

	private void click(String key) {
		double[] w = widget(key);
		clickAt(w[0] + w[2] / 2, w[1] + w[3] / 2);
	}

	private void pressNamed(String name) {
		double[] w = reach(x -> x.getMessage().getString().equals(name), name);
		clickAt(w[0] + w[2] / 2, w[1] + w[3] / 2);
	}

	private static AbstractWidget find(String key) {
		String name = Component.translatable(KEY + key).getString();
		return find(w -> w.getMessage().getString().equals(name));
	}

	private static AbstractWidget find(Predicate<AbstractWidget> wanted) {
		for (GuiEventListener child : Minecraft.getInstance().gui.screen().children()) {
			if (child instanceof AbstractWidget w && wanted.test(w)) {
				return w;
			}
			if (child instanceof AbstractContainerWidget page) {
				for (GuiEventListener inside : page.children()) {
					if (inside instanceof AbstractWidget w && wanted.test(w)) {
						return w;
					}
				}
			}
		}
		return null;
	}

	/** De combien l'élément dépasse de la page : négatif au-dessus, positif en dessous, 0 s'il est visible. */
	private static int outside(AbstractWidget w) {
		for (GuiEventListener child : Minecraft.getInstance().gui.screen().children()) {
			if (child instanceof AbstractContainerWidget page && page.children().contains(w)) {
				return w.getY() < page.getY() ? w.getY() - page.getY() : Math.max(0, w.getBottom() - page.getBottom());
			}
		}
		return 0;
	}

	/** Amène l'élément à l'écran comme un joueur : à la molette. */
	private double[] reach(Predicate<AbstractWidget> wanted, String what) {
		for (int i = 0; i < 60; i++) {
			int out = context.computeOnClient(mc -> {
				AbstractWidget w = find(wanted);
				if (w == null) {
					throw new AssertionError("introuvable : " + what);
				}
				return outside(w);
			});
			if (out == 0) {
				break;
			}
			double[] list = context.computeOnClient(mc -> {
				AbstractWidget w = find("section.outfits");
				return new double[]{w.getX() + 5, w.getY() + 5};
			});
			moveTo(list[0], list[1]);
			context.getInput().scroll(out < 0 ? 1 : -1);
			context.waitTicks(8);
			check(i < 50, "impossible de faire défiler jusqu'à " + what);
		}
		return context.computeOnClient(mc -> {
			AbstractWidget w = find(wanted);
			return new double[]{w.getX(), w.getY(), w.getWidth(), w.getHeight()};
		});
	}

	/** Position et taille d'un élément du menu. */
	private double[] widget(String key) {
		return reach(w -> w.getMessage().getString().equals(Component.translatable(KEY + key).getString()), key);
	}

	private void moveTo(double x, double y) {
		double scale = context.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		context.getInput().setCursorPos(x * scale, y * scale);
		context.waitTicks(1);
	}

	private void clickAt(double x, double y) {
		moveTo(x, y);
		context.getInput().pressMouse(0);
		context.waitTicks(1);
	}

	private void dragFrom(double x0, double y0, double x1, double y1) {
		moveTo(x0, y0);
		context.getInput().holdMouse(0);
		context.waitTicks(1);
		moveTo((x0 + x1) / 2, (y0 + y1) / 2);
		moveTo(x1, y1);
		context.getInput().releaseMouse(0);
		context.waitTicks(1);
	}

	private void setHelmet(boolean closed) {
		if (closed != status().helmetClosed()) {
			context.setScreen(() -> null);
			context.getInput().pressKey(ModKeyMappings.HELMET);
			context.waitTicks(20);
		}
		check(closed == status().helmetClosed(), "la touche du casque n'est pas suivie");
	}

	private void camera(CameraType type) {
		context.setScreen(() -> null);
		context.runOnClient(mc -> {
			mc.options.setCameraType(type);
			mc.options.fov().set(45);
		});
		context.waitTicks(3);
	}

	private void shot(String name) {
		context.runOnClient(mc -> {
			JetpackPose.Pose p = JetpackPose.update(mc.player, 1.0F, mc.player.yBodyRot);
			if (p != null) {
				System.out.printf("POSE %s lean=%.1f bank=%.1f climb=%.2f landing=%.2f%n", name, p.lean(), p.bank(), p.climb(), p.landing());
			}
		});
		// Interface de jeu masquée pour bien voir le scaphandre.
		if (context.computeOnClient(mc -> mc.gui.screen() == null && !mc.gui.hud.isHidden() && !mc.options.getCameraType().isFirstPerson())) {
			context.getInput().pressKey(GLFW.GLFW_KEY_F1);
			context.waitTick();
		}
		context.takeScreenshot(name);
	}

	private void command(String command) {
		world.getServer().runCommand(command);
	}

	private static String at(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private SuitLook look() {
		return context.computeOnClient(mc -> ClientLooks.own());
	}

	private SuitLook serverLook() {
		return onServer(p -> p.getAttached(SpaceCraftSuit.LOOK));
	}

	private SuitStatus status() {
		return SuitStatus.unpack(onServer(p -> p.getAttached(SpaceCraftSuit.STATUS)));
	}

	private <T> T onServer(Function<ServerPlayer, T> question) {
		return world.getServer().computeOnServer(server -> question.apply(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean ok, String failure) {
		// On va jusqu'au bout pour tout relever en un seul passage.
		if (!ok) {
			FAILURES.add(failure);
		}
	}
}
