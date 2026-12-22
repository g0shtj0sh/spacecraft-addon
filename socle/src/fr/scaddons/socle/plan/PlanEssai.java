package fr.scaddons.socle.plan;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import fr.scaddons.socle.Canal;
import fr.scaddons.socle.Marques;
import fr.scaddons.socle.SocleVaisseau;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Banc d'essai des plans (op) : /socle plan essai <quart de tour> <pos> = copie du vaisseau le plus proche en plan,
 * écrit en fichier (dossier du monde, socle_essai.nbt), relu, puis imprimé en pos ; /socle plan fichier <nom> …
 * = imprime un fichier .nbt posé dans le dossier du monde. Chaque étape donne le nombre de marques.
 */
public final class PlanEssai {
    private PlanEssai() {}

    public static void commandes(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("socle").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(Commands.literal("plan")
                .then(Commands.literal("essai").then(Commands.argument("quart", IntegerArgumentType.integer(0, 3))
                    .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(PlanEssai::essai)
                        .then(Commands.literal("pose").executes(PlanEssai::essai)))))
                .then(Commands.literal("projeter").then(Commands.argument("projecteur", BlockPosArgument.blockPos()).executes(PlanEssai::projeter)))
                .then(Commands.literal("construire").then(Commands.argument("projecteur", BlockPosArgument.blockPos())
                    .then(Commands.argument("creatif", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(PlanEssai::construire))))
                .then(Commands.literal("fichier").then(Commands.argument("nom", StringArgumentType.word())
                    .then(Commands.argument("quart", IntegerArgumentType.integer(0, 3))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(PlanEssai::fichier)))))));
    }

    private static int essai(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        ServerLevel level = src.getLevel();
        ShipEntity proche = null;
        double best = Double.MAX_VALUE;
        for (ShipEntity s : ShipManager.get(level).ships()) {
            double dd = s.position().distanceToSqr(src.getPosition());
            if (dd < best) { best = dd; proche = s; }
        }
        if (proche == null) { src.sendFailure(Component.literal("aucun vaisseau")); return 0; }
        try {
            BlueprintData plan = BlueprintData.capture(UUID.randomUUID(), "essai", null, "socle", System.currentTimeMillis(),
                proche.getStorage(), st -> false);
            Reglages.capturer(proche, plan);
            dire(src, "vaisseau " + proche.getId() + " : " + texte(SocleVaisseau.de(proche.getStorage())) + " -> plan : " + texte(Plans.de(plan)));
            byte[] bytes = BlueprintFiles.encodeTransfer(plan);
            Files.write(dossier(level).resolve("socle_essai.nbt"), bytes);
            return imprimer(c, BlueprintFiles.decodeTransfer(bytes).data(), "relu");
        } catch (Exception e) {
            src.sendFailure(Component.literal("échec : " + e));
            return 0;
        }
    }

    private static int fichier(CommandContext<CommandSourceStack> c) {
        try {
            Path f = dossier(c.getSource().getLevel()).resolve(StringArgumentType.getString(c, "nom") + ".nbt");
            return imprimer(c, BlueprintFiles.read(f).data(), f.getFileName().toString());
        } catch (Exception e) {
            c.getSource().sendFailure(Component.literal("échec : " + e));
            return 0;
        }
    }

    private static int imprimer(CommandContext<CommandSourceStack> c, BlueprintData plan, String quoi) {
        CommandSourceStack src = c.getSource();
        int[] nos = new int[1];
        plan.forEachBlock((x, y, z, st) -> { if (BuiltInRegistries.BLOCK.getKey(st.getBlock()).getNamespace().startsWith("sc_")) nos[0]++; });
        dire(src, quoi + " : " + plan.blockCount() + " blocs dont " + nos[0] + " à nous ; " + texte(Plans.de(plan)));
        Rotation r = Rotation.values()[IntegerArgumentType.getInteger(c, "quart")];
        BlockPos pos = BlockPosArgument.getBlockPos(c, "pos");
        var res = BlueprintPrinter.print(src.getLevel(), plan, new BlueprintPrinter.Placement(pos, BlueprintPrinter.yaw(r)),
            new BlueprintPrinter.Request(new UUID(0, 0), "socle", null, "socle", true));
        if (res instanceof BlueprintPrinter.Result.Printed p) {
            ShipEntity s = p.ship();
            s.setAnchored(true); // banc : il ne tombe pas
            if (c.getNodes().getLast().getNode().getName().equals("pose")) {
                var dis = com.spacecraft.ship.assembly.ShipDisassembler.disassemble(s);
                dire(src, "désassemblé tout de suite : " + dis.success());
            }
            dire(src, "imprimé : vaisseau " + s.getId() + " (" + s.getStorage().blockCount() + " blocs) : " + texte(SocleVaisseau.de(s.getStorage())));
            return 1;
        }
        src.sendFailure(Component.literal("impression refusée : " + res));
        return 0;
    }

    /** Met le plan socle_essai.nbt du monde dans le projecteur (au sol) en pos. */
    private static int projeter(CommandContext<CommandSourceStack> c) {
        try {
            BlockPos pos = BlockPosArgument.getBlockPos(c, "projecteur");
            if (!(c.getSource().getLevel().getBlockEntity(pos) instanceof com.spacecraft.blueprint.ProjectorBlockEntity be)) {
                c.getSource().sendFailure(Component.literal("pas de projecteur en " + pos.toShortString()));
                return 0;
            }
            BlueprintData plan = BlueprintFiles.read(dossier(c.getSource().getLevel()).resolve("socle_essai.nbt")).data();
            be.setPlan(plan);
            dire(c.getSource(), "projecteur " + pos.toShortString() + " : plan « " + plan.name() + " » (" + texte(Plans.de(plan)) + ")");
            return 1;
        } catch (Exception e) {
            c.getSource().sendFailure(Component.literal("échec : " + e));
            return 0;
        }
    }

    /** Construit toutes les cases constructibles de la projection (comme une soudeuse) ; creatif = matériaux infinis. */
    private static int construire(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        BlockPos pos = BlockPosArgument.getBlockPos(c, "projecteur");
        boolean creatif = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "creatif");
        if (!(src.getLevel().getBlockEntity(pos) instanceof com.spacecraft.blueprint.ProjectorBlockEntity be) || be.projection() == null || be.gridContext() == null) {
            src.sendFailure(Component.literal("pas de projection active en " + pos.toShortString()));
            return 0;
        }
        com.spacecraft.grid.construction.ComponentSource source = creatif ? com.spacecraft.grid.construction.ComponentSource.CREATIVE
            : new com.spacecraft.grid.construction.ComponentSource() {
                public boolean tryTake(net.minecraft.world.item.Item i) { return true; }
                public boolean canAccept(net.minecraft.world.item.Item i) { return true; }
                public void reserve(net.minecraft.world.item.Item i) {}
                public void commit() {}
                public boolean infinite() { return false; }
                public boolean receivesItems() { return false; }
            };
        var ctx = be.gridContext();
        int[] n = new int[3];
        StringBuilder sb = new StringBuilder();
        be.projection().forEachCell((g, cell) -> {
            var b = com.spacecraft.blueprint.ProjectionService.buildableAt(ctx, g);
            if (b == null) return;
            var r = com.spacecraft.blueprint.ProjectionService.place(ctx, g, b, source, null, net.minecraft.world.item.ItemStack.EMPTY);
            if (!r.placed()) return;
            n[0]++;
            int m = fr.scaddons.socle.SocleMonde.get(src.getLevel(), g);
            if (Canal.PEINTURE.lire(m) != 0) n[1]++;
            if (Canal.CREATIF.lire(m) != 0) n[2]++;
        });
        dire(src, "construit " + n[0] + " bloc(s) (" + (creatif ? "créatif" : "survie") + ") : " + n[1] + " peint(s), " + n[2] + " violet(s)");
        return n[0];
    }

    private static Path dossier(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT);
    }

    private static String texte(Marques m) {
        int[] n = new int[2];
        m.forEach((p, v) -> {
            if (Canal.PEINTURE.lire(v) != 0) n[0]++;
            if (Canal.CREATIF.lire(v) != 0) n[1]++;
        });
        return m.size() + " marques (" + n[0] + " peintes, " + n[1] + " violettes)";
    }

    private static void dire(CommandSourceStack src, String s) {
        src.sendSuccess(() -> Component.literal(s), false);
    }
}
