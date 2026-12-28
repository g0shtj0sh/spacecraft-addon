package fr.spacebounty;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** L'argent du serveur, à travers ses commandes. Chaque paiement est vérifié en relisant le solde. */
public final class Money {
	private static final Pattern NUMBER = Pattern.compile("-?\\d[\\d \\u00A0\\u202F']*");
	private static @Nullable ServerPlayer reading;
	private static final StringBuilder ANSWER = new StringBuilder();

	/** Écoute la réponse, même quand le serveur cache les messages des commandes (send_command_feedback). */
	private static final CommandSource EAR = new CommandSource() {
		@Override
		public void sendSystemMessage(Component message) {
			ANSWER.append(message.getString()).append('\n');
		}

		@Override
		public boolean acceptsSuccess() {
			return true;
		}

		@Override
		public boolean acceptsFailure() {
			return true;
		}

		@Override
		public boolean shouldInformAdmins() {
			return false;
		}
	};

	private Money() {
	}

	public static boolean intercept(ServerPlayer player, Component message) {
		if (reading != player) {
			return false;
		}
		ANSWER.append(message.getString()).append('\n');
		return true;
	}

	public static OptionalLong balance(ServerPlayer player) {
		ANSWER.setLength(0);
		reading = player;
		try {
			player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withSource(EAR), BountyConfig.get().balanceCommand);
		} finally {
			reading = null;
		}
		return parse(ANSWER.toString().replace(player.getScoreboardName(), ""));
	}

	static OptionalLong parse(String answer) {
		// « 1,234 » ou « 1.234 » : séparateur de milliers. Les centimes sont ignorés.
		Matcher found = NUMBER.matcher(answer.replaceAll("§.", "").replaceAll("(?<=\\d)[.,](?=\\d{3}(?!\\d))", ""));
		if (!found.find()) {
			return OptionalLong.empty();
		}
		try {
			return OptionalLong.of(Long.parseLong(found.group().replaceAll("[^\\d-]", "")));
		} catch (NumberFormatException e) {
			return OptionalLong.empty();
		}
	}

	/** Vrai seulement si le solde a baissé exactement du montant. */
	public static boolean take(ServerPlayer player, long amount) {
		OptionalLong before = balance(player);
		return before.isPresent() && before.getAsLong() >= amount && move(player, BountyConfig.get().takeCommand, amount, before.getAsLong() - amount);
	}

	public static boolean give(ServerPlayer player, long amount) {
		OptionalLong before = balance(player);
		return before.isPresent() && move(player, BountyConfig.get().giveCommand, amount, before.getAsLong() + amount);
	}

	private static boolean move(ServerPlayer player, String command, long amount, long expected) {
		MinecraftServer server = player.level().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
			command.replace("{joueur}", player.getScoreboardName()).replace("{montant}", Long.toString(amount)));
		OptionalLong after = balance(player);
		boolean ok = after.isPresent() && after.getAsLong() == expected;
		if (!ok) {
			SpaceBounty.LOGGER.warn("Paiement non confirmé : « {} », solde attendu {}, lu {}. Vérifie config/spacebounty.json", command, expected, after);
		}
		return ok;
	}
}
