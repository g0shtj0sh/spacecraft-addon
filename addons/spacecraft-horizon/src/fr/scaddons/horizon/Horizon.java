package fr.scaddons.horizon;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import fr.scaddons.horizon.lointain.Lointain;
import fr.scaddons.horizon.reseau.Paquets;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** SpaceCraft Horizon : les vaisseaux et les joueurs restent visibles bien au-delà de la portée des entités. */
public final class Horizon implements ModInitializer {
    public static final String ID = "sc_horizon";
    public static final Logger LOG = LoggerFactory.getLogger(ID);

    @Override
    public void onInitialize() {
        ReglagesServeur.charger();
        Paquets.enregistrer();
        ServiceHorizon.initialiser();
        Lointain.initialiser();
        CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(Commands.literal("horizon")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .executes(c -> dire(c.getSource(), ServiceHorizon.etat()))
            .then(Commands.literal("vaisseaux").then(Commands.argument("blocs", IntegerArgumentType.integer(0, ReglagesServeur.MAX))
                .executes(c -> regler(c.getSource(), () -> ReglagesServeur.get().distanceVaisseaux = IntegerArgumentType.getInteger(c, "blocs")))))
            .then(Commands.literal("joueurs").then(Commands.argument("blocs", IntegerArgumentType.integer(0, ReglagesServeur.MAX))
                .executes(c -> regler(c.getSource(), () -> ReglagesServeur.get().distanceJoueurs = IntegerArgumentType.getInteger(c, "blocs")))))
            .then(Commands.literal("pseudos").then(Commands.argument("oui", BoolArgumentType.bool())
                .executes(c -> regler(c.getSource(), () -> ReglagesServeur.get().pseudos = BoolArgumentType.getBool(c, "oui")))))
            .then(Commands.literal("endormis").then(Commands.argument("oui", BoolArgumentType.bool())
                .executes(c -> regler(c.getSource(), () -> ReglagesServeur.get().vaisseauxEndormis = BoolArgumentType.getBool(c, "oui")))))
            .then(Commands.literal("lointain").executes(c -> dire(c.getSource(), Lointain.etat()))
                .then(Commands.literal("on").executes(c -> reglerLointain(c.getSource(), () -> Lointain.regler(true))))
                .then(Commands.literal("off").executes(c -> reglerLointain(c.getSource(), () -> Lointain.regler(false))))
                .then(Commands.literal("seuil").then(Commands.argument("ms", IntegerArgumentType.integer(5, 50))
                    .executes(c -> reglerLointain(c.getSource(), () -> ReglagesServeur.get().lointainSeuilMs = IntegerArgumentType.getInteger(c, "ms")))))
                .then(Commands.literal("fils").then(Commands.argument("nombre", IntegerArgumentType.integer(1, 16))
                    .executes(c -> reglerLointain(c.getSource(), () -> ReglagesServeur.get().lointainFils = IntegerArgumentType.getInteger(c, "nombre")))))
                .then(Commands.literal("rayon").then(Commands.argument("chunks", IntegerArgumentType.integer(32, 4096))
                    .executes(c -> reglerLointain(c.getSource(), () -> ReglagesServeur.get().lointainRayon = IntegerArgumentType.getInteger(c, "chunks"))))))));
    }

    private static int reglerLointain(CommandSourceStack s, Runnable r) {
        r.run();
        ReglagesServeur.enregistrer();
        Lointain.appliquer();
        return dire(s, Lointain.etat());
    }

    private static int regler(CommandSourceStack s, Runnable r) {
        r.run();
        ReglagesServeur.enregistrer();
        return dire(s, ServiceHorizon.etat());
    }

    private static int dire(CommandSourceStack s, String texte) {
        s.sendSuccess(() -> Component.literal(texte), false);
        return 1;
    }
}
