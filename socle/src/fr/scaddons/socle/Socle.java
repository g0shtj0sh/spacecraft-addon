package fr.scaddons.socle;

import com.mojang.brigadier.CommandDispatcher;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import java.util.Optional;
import java.util.function.Consumer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * SC Addons Core : la base commune des addons pour SpaceCraft.
 * RÈGLE : aucun addon ne modifie les blocs, les états, les registres ni les données de SpaceCraft (sinon son
 * « empreinte de compatibilité » change et les serveurs SpaceCraft refusent le joueur). Ce qu'un addon veut retenir
 * sur un bloc de SpaceCraft (peinture, bloc créatif…) passe par les MARQUES du socle, rangées à part :
 * chunks du monde (SocleMonde) et vaisseaux (SocleVaisseau).
 */
public final class Socle implements ModInitializer {
    public static final String MOD_ID = "sc_addons_core";

    /** Posé par le client : remet les marques connues d'un vaisseau dans son nouveau stockage. */
    public static volatile Consumer<ShipEntity> CLIENT_RESTAURE;

    @Override
    public void onInitialize() {
        SocleMonde.init();
        PayloadTypeRegistry.clientboundPlay().registerLarge(VaisseauPayload.TYPE, VaisseauPayload.CODEC, 16 * 1024 * 1024);
        PayloadTypeRegistry.clientboundPlay().registerLarge(fr.scaddons.socle.plan.MarquesPlanPayload.TYPE, fr.scaddons.socle.plan.MarquesPlanPayload.CODEC, 16 * 1024 * 1024);
        ServerTickEvents.END_SERVER_TICK.register(s -> SocleVaisseau.envoyerChangements());
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof ShipEntity ship) SocleVaisseau.envoyerA(player, ship);
        });
        CommandRegistrationCallback.EVENT.register((d, ctx, sel) -> { commandes(d); fr.scaddons.socle.plan.PlanEssai.commandes(d); });
    }

    private static void commandes(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("socle")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            .then(Commands.literal("info").executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Vec3 eye = p.getEyePosition();
                Vec3 end = eye.add(p.getViewVector(1.0F).scale(64));
                Optional<ShipRaycast.Hit> hit = ShipManager.get(p.level()).raycast(eye, end);
                if (hit.isPresent()) {
                    ShipEntity ship = hit.get().ship();
                    BlockPos l = hit.get().localPos();
                    int m = SocleVaisseau.get(ship, l);
                    c.getSource().sendSuccess(() -> Component.literal("Vaisseau " + ship.getId() + " bloc local " + l.toShortString() + " : "
                        + ship.getBlockState(l) + " ; marques " + texte(m) + " ; marques du vaisseau : " + SocleVaisseau.de(ship.getStorage()).size()), false);
                    return 1;
                }
                HitResult h = p.pick(64, 1.0F, false);
                if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) {
                    BlockPos pos = b.getBlockPos();
                    int m = SocleMonde.get(p.level(), pos);
                    c.getSource().sendSuccess(() -> Component.literal("Monde " + pos.toShortString() + " : " + p.level().getBlockState(pos)
                        + " ; marques " + texte(m)), false);
                    return 1;
                }
                c.getSource().sendFailure(Component.literal("Rien de visé"));
                return 0;
            }))
            .then(Commands.literal("voir").then(Commands.argument("pos", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos()).executes(c -> {
                ServerLevel level = c.getSource().getLevel();
                BlockPos pos = net.minecraft.commands.arguments.coordinates.BlockPosArgument.getBlockPos(c, "pos");
                int m = SocleMonde.get(level, pos);
                c.getSource().sendSuccess(() -> Component.literal("Monde " + pos.toShortString() + " : " + level.getBlockState(pos) + " ; marques " + texte(m)), false);
                return m;
            })))
            .then(Commands.literal("vaisseaux").executes(c -> {
                ServerLevel level = c.getSource().getLevel();
                int n = 0;
                for (ShipEntity s : ShipManager.get(level).ships()) {
                    Marques m = SocleVaisseau.de(s.getStorage());
                    int[] parCanal = new int[2];
                    m.forEach((pos, v) -> {
                        if (Canal.PEINTURE.lire(v) != 0) parCanal[0]++;
                        if (Canal.CREATIF.lire(v) != 0) parCanal[1]++;
                    });
                    n++;
                    c.getSource().sendSuccess(() -> Component.literal("Vaisseau " + s.getId() + " à " + s.blockPosition().toShortString() + " : "
                        + s.getStorage().blockCount() + " blocs, " + parCanal[0] + " peint(s), " + parCanal[1] + " créatif(s)"), false);
                }
                return n;
            }))
            .then(Commands.literal("stats").executes(c -> {
                ServerLevel level = c.getSource().getLevel();
                int vaisseaux = 0, blocs = 0;
                for (ShipEntity s : ShipManager.get(level).ships()) {
                    int n = SocleVaisseau.de(s.getStorage()).size();
                    if (n > 0) {
                        vaisseaux++;
                        blocs += n;
                    }
                }
                int fv = vaisseaux, fb = blocs;
                c.getSource().sendSuccess(() -> Component.literal("SC Addons Core : " + fv + " vaisseau(x) marqué(s), " + fb + " bloc(s) ; reprise des anciens mondes : "
                    + Migration.BLOCS_REPRIS.get() + " bloc(s), " + Migration.SECTIONS_ILLISIBLES.get() + " section(s) illisible(s)"), false);
                return 1;
            })));
    }

    public static void log(String msg) {
        System.out.println("[SC Addons Core] " + msg);
    }

    public static String texte(int m) {
        return m == 0 ? "aucune" : "peinture=" + Canal.PEINTURE.lire(m) + " créatif=" + Canal.CREATIF.lire(m)
            + (Canal.PEINTURE.lire(m) > 16 ? String.format(" couleur=#%06X matière=%d", Canal.COULEUR_LIBRE.lire(m),
                Canal.PEINTURE.lire(m) - 17 + 15 * Canal.MATIERE_HAUT.lire(m)) : "");
    }
}
