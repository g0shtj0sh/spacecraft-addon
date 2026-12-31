package fr.scaddons.smoothships;

import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** Ce que le joueur lit : une ligne si le mod se retire, et /smoothrender (ou /smoothships, son ancien nom), un rapport à copier, sans rien de personnel. */
final class Rapport {
	private static final List<Component> aDire = new ArrayList<>();

	private Rapport() {}

	static void enregistrer() {
		ClientCommandRegistrationCallback.EVENT.register((commandes, contexte) -> { for (String nom : new String[] {"smoothrender", "smoothships"}) commandes.register(ClientCommands.literal(nom).executes(c -> {
			String r = texte();
			for (String l : r.split("\n")) c.getSource().sendFeedback(Component.literal(l));
			c.getSource().sendFeedback(bouton("report.copy", new ClickEvent.CopyToClipboard(r)));
			return 1;
		})); });
	}

	private static Component bouton(String cle, ClickEvent clic) {
		return Component.literal("[").append(Component.translatable(SmoothShips.ID + "." + cle)).append("]")
			.withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(clic).withHoverEvent(new HoverEvent.ShowText(Component.translatable(SmoothShips.ID + "." + cle + ".tip"))));
	}

	/** Dit une fois au joueur que SpaceCraft reprend ses vaisseaux, et comment réessayer. */
	static void prevenir(String cle, String pack) {
		aDire.add(Component.translatable(SmoothShips.ID + ".stopped." + cle, pack).withStyle(ChatFormatting.YELLOW).append(" ")
			.append(bouton("report", new ClickEvent.RunCommand("smoothrender"))));
	}

	static void finImage() {
		Minecraft jeu = Minecraft.getInstance();
		if (aDire.isEmpty() || jeu.player == null) return;
		for (Component c : aDire) jeu.player.sendSystemMessage(c);
		aDire.clear();
	}

	private static String version(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("none");
	}

	static String texte() {
		DeviceInfo i = RenderSystem.getDevice().getDeviceInfo();
		StringBuilder s = new StringBuilder();
		s.append("SC Smooth Render ").append(version(SmoothShips.ID)).append(", SpaceCraft ").append(version("spacecraft")).append(", Minecraft ").append(version("minecraft")).append('\n');
		s.append("Graphics: ").append(i.name()).append(" (").append(i.vendorName()).append(", ").append(i.type()).append(")\n");
		s.append("Driver: ").append(i.backendName()).append(' ').append(i.driverInfo().lines().findFirst().orElse("?")).append('\n');
		s.append("System: ").append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.version")).append(' ').append(System.getProperty("os.arch"))
			.append(", Java ").append(System.getProperty("java.version")).append('\n');
		s.append("Sodium ").append(version("sodium")).append(", Iris ").append(version("iris")).append(", shader pack: ").append(Packs.actif() ? Packs.nom() : "none").append('\n');
		String qui = Dessin.etait();
		s.append("State: ").append(!Reglages.actif ? "off" : qui.isEmpty() ? "SpaceCraft draws its ships" : "on").append(", ").append(Memoire.nombre()).append(" buffers, ")
			.append(Memoire.octets() >> 20).append(" MB (up to ").append(Memoire.plafond() >> 20).append(" MB out of sight)\n");
		s.append("Checked without shaders: ").append(Temoin.JEU.verdict).append("; with shaders: ").append(Temoin.PACK.verdict)
			.append("\nColours of turning ships: ").append(Voie.verdict);
		s.append("\nDistant Horizons ").append(EtatLointain.rapport());
		Dessin.raisons().forEach((ou, raison) -> s.append("\nStopped (").append(ou).append("): ").append(raison));
		return s.toString();
	}
}
