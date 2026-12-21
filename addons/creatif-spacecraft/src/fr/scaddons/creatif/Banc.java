package fr.scaddons.creatif;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.control.PilotInput;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3dc;

/**
 * Banc d'essai sans joueur (console du serveur) :
 *   /sccreatif banc assembler x y z         assemble le vaisseau dont ce bloc fait partie
 *   /sccreatif banc vol <s> <avant> <lacet> <periode> fait voler TOUS les vaisseaux du monde, sans pilote, pendant s secondes
 *   /sccreatif banc stop                    coupe la poussée
 *   /sccreatif banc liste                   id, position, vitesse de chaque vaisseau
 *   /sccreatif banc pilote <id> <s> <droite> <haut> <avant> <tangage> <lacet> <roulis>
 *                                           pilote fantôme d'UN vaisseau (6 axes, -1..1) pendant s secondes (0.1.1)
 */
final class Banc {
    private static ServerLevel level;
    private static PilotInput input = PilotInput.ZERO;
    private static long finTick;
    private static final double AMPL = 30;
    private static final java.util.Map<Integer, Double> origine = new java.util.HashMap<>();
    private static long debutTick;
    private static int periode; // > 0 : > 0 : aller-retour asservi de période `periode` ticks (reste dans la zone chargée)

    /** pilotes fantômes par vaisseau : id -> (entrée, tick de fin) */
    private static final java.util.Map<Integer, Object[]> pilotes = new java.util.HashMap<>();
    private static ServerLevel levelPilote;

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, Float> axe(String nom,
            com.mojang.brigadier.builder.ArgumentBuilder<CommandSourceStack, ?> suite) {
        return Commands.argument(nom, FloatArgumentType.floatArg(-1, 1)).then(suite);
    }

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        var roulis = Commands.argument("roulis", FloatArgumentType.floatArg(-1, 1)).executes(c -> {
            int id = IntegerArgumentType.getInteger(c, "id");
            levelPilote = c.getSource().getLevel();
            PilotInput in = new PilotInput(FloatArgumentType.getFloat(c, "droite"), FloatArgumentType.getFloat(c, "haut"),
                FloatArgumentType.getFloat(c, "avant"), FloatArgumentType.getFloat(c, "tangage"),
                FloatArgumentType.getFloat(c, "lacet"), FloatArgumentType.getFloat(c, "roulis"));
            long fin = levelPilote.getGameTime() + 20L * IntegerArgumentType.getInteger(c, "secondes");
            boolean ok = false;
            for (ShipEntity s : ShipManager.get(levelPilote).ships()) if (s.getId() == id) ok = true;
            if (!ok) { c.getSource().sendFailure(Component.literal("vaisseau " + id + " introuvable")); return 0; }
            pilotes.put(id, new Object[]{in, fin});
            c.getSource().sendSuccess(() -> Component.literal("pilote " + id + " : " + in), false);
            return 1;
        });
        var pilote = Commands.literal("pilote").then(Commands.argument("id", IntegerArgumentType.integer())
            .then(Commands.argument("secondes", IntegerArgumentType.integer(1, 3600))
            .then(axe("droite", axe("haut", axe("avant", axe("tangage", axe("lacet", roulis))))))));
        return Commands.literal("banc")
            .then(pilote)
            .then(Commands.literal("assembler").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> {
                BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
                var r = ShipAssembler.assemble(c.getSource().getLevel(), pos);
                c.getSource().sendSuccess(() -> Component.literal("assembler " + pos.toShortString() + " : ").append(r.message()), false);
                return 1;
            })))
            .then(Commands.literal("vol")
                .then(Commands.argument("secondes", IntegerArgumentType.integer(1, 3600))
                .then(Commands.argument("avant", FloatArgumentType.floatArg(-1, 1))
                .then(Commands.argument("lacet", FloatArgumentType.floatArg(-1, 1))
                .then(Commands.argument("periode", IntegerArgumentType.integer(0, 2400)).executes(c -> {
                    periode = IntegerArgumentType.getInteger(c, "periode");
                    level = c.getSource().getLevel();
                    origine.clear();
                    debutTick = level.getGameTime();
                    input = new PilotInput(0, 0, FloatArgumentType.getFloat(c, "avant"), 0, FloatArgumentType.getFloat(c, "lacet"), 0);
                    finTick = level.getGameTime() + 20L * IntegerArgumentType.getInteger(c, "secondes");
                    int n = ShipManager.get(level).ships().size();
                    c.getSource().sendSuccess(() -> Component.literal("banc : " + n + " vaisseau(x) en vol"), false);
                    return n;
                }))))))
            .then(Commands.literal("stop").executes(c -> {
                finTick = 0;
                if (levelPilote != null) for (ShipEntity s : ShipManager.get(levelPilote).ships()) if (pilotes.containsKey(s.getId())) s.applyPilotInput(PilotInput.ZERO, false);
                pilotes.clear();
                return 1;
            }))
            .then(Commands.literal("liste").executes(c -> {
                StringBuilder sb = new StringBuilder("vaisseaux :");
                for (ShipEntity s : ShipManager.get(c.getSource().getLevel()).ships()) {
                    Vector3dc p = s.getTransform().position();
                    sb.append(String.format(Locale.ROOT, "\n id=%d pos=%.0f %.0f %.0f vitesse=%.1fm/s blocs=%d",
                        s.getId(), p.x(), p.y(), p.z(), s.getVelocity().length(), s.getStorage().blockCount()));
                }
                String msg = sb.toString();
                c.getSource().sendSuccess(() -> Component.literal(msg), false);
                return 1;
            }));
    }

    static void tick(MinecraftServer server) {
        if (levelPilote != null && !pilotes.isEmpty()) {
            long now = levelPilote.getGameTime();
            for (ShipEntity s : ShipManager.get(levelPilote).ships()) {
                Object[] p = pilotes.get(s.getId());
                if (p == null) continue;
                if (now >= (Long) p[1]) { s.applyPilotInput(PilotInput.ZERO, false); pilotes.remove(s.getId()); }
                else s.applyPilotInput((PilotInput) p[0], false);
            }
        }
        if (level == null || finTick == 0) return;
        if (level.getGameTime() >= finTick) {
            for (ShipEntity s : ShipManager.get(level).ships()) s.applyPilotInput(PilotInput.ZERO, false);
            finTick = 0;
            return;
        }
        if (periode <= 0) {
            for (ShipEntity s : ShipManager.get(level).ships()) s.applyPilotInput(input, false);
            return;
        }
        // Aller-retour asservi : la cible oscille en z (nord-sud) de ±AMPL m autour du point de départ,
        // période `periode` ticks ; correction PD sur la poussée avant (avant = nord = -z, cockpit north_up).
        long t = level.getGameTime() - debutTick;
        double w = 2 * Math.PI / periode;
        double zt = AMPL * Math.sin(w * t), vt = AMPL * w * 20 * Math.cos(w * t); // vt en m/s
        for (ShipEntity s : ShipManager.get(level).ships()) {
            Double z0 = origine.computeIfAbsent(s.getId(), k -> s.getTransform().position().z());
            double err = (z0 + zt) - s.getTransform().position().z();
            double verr = vt - s.getVelocity().z();
            float u = (float) Math.max(-1, Math.min(1, -(0.08 * err + 0.2 * verr)));
            s.applyPilotInput(new PilotInput(0, 0, u, 0, 0, 0), false);
        }
    }
}
