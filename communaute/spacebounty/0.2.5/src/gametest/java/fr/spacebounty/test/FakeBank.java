package fr.spacebounty.test;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Une banque de test qui répond comme le serveur : « Ton solde : N euros ». */
public final class FakeBank implements ModInitializer {
	static final Map<String, Long> MONEY = new HashMap<>();
	/** Pour vérifier qu'un paiement qui ne passe pas annule tout. */
	static boolean broken;

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var root = Commands.literal("money").executes(c -> {
				String name = c.getSource().getPlayerOrException().getScoreboardName();
				c.getSource().sendSuccess(() -> Component.literal("Ton solde : " + MONEY.getOrDefault(name, 0L) + " euros"), false);
				return 1;
			});
			for (int sign : new int[] {1, -1}) {
				root.then(Commands.literal(sign > 0 ? "add" : "remove").then(Commands.argument("who", StringArgumentType.word()).then(Commands.argument("n", LongArgumentType.longArg(0)).executes(c -> {
					if (!broken) {
						MONEY.merge(StringArgumentType.getString(c, "who"), sign * LongArgumentType.getLong(c, "n"), Long::sum);
					}
					return 1;
				}))));
			}
			dispatcher.register(root);
		});
	}
}
