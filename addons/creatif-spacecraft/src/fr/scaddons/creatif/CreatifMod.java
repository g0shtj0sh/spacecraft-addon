package fr.scaddons.creatif;

import com.spacecraft.grid.construction.MultiCellBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.marque.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import com.spacecraft.content.blockentity.CargoContainerBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.registry.ModItems;
import java.util.LinkedHashSet;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import com.spacecraft.blueprint.BlueprintItem;
import com.spacecraft.registry.ModDataComponents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;

public final class CreatifMod implements ModInitializer {
    public static final ResourceKey<CreativeModeTab> TAB_KEY =
        ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.fromNamespaceAndPath(Creatif.MOD_ID, "main"));

    /** Violet des blocs créatifs : envoi aux joueurs et reprise au chargement. */
    private static void marques() {
        MarquesMonde.init();
        PayloadTypeRegistry.clientboundPlay().registerLarge(VaisseauPayload.TYPE, VaisseauPayload.CODEC, 16 * 1024 * 1024);
        EntityTrackingEvents.START_TRACKING.register((e, joueur) -> {
            if (e instanceof ShipEntity ship) MarquesVaisseau.envoyerA(joueur, ship);
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, neuf) -> Soin.chunk(level, chunk));
        ServerEntityEvents.ENTITY_LOAD.register((e, level) -> {
            if (e instanceof ShipEntity ship) Soin.vaisseau(ship);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> Soin.vider());
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            Soin.tick();
            MarquesVaisseau.envoyerChangements();
        });
    }

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, TAB_KEY, FabricCreativeModeTab.builder()
            .title(Component.literal("SpaceCraft Créatif"))
            .icon(Creatif::planCreatif)
            .build());
        CreativeModeTabEvents.modifyOutputEvent(TAB_KEY).register(out -> Creatif.all().forEach(out::accept));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> onUse(player, player.getItemInHand(hand)));
        UseItemCallback.EVENT.register((player, level, hand) -> onUse(player, player.getItemInHand(hand)));
        ServerTickEvents.END_SERVER_TICK.register(PlanCreatif::tick);
        fr.scaddons.creatif.plans.PlansPayloads.register();
        marques();
        fr.scaddons.creatif.baton.Baton.register();
        fr.scaddons.creatif.depanneur.Depanneur.enregistrer();
        fr.scaddons.creatif.plans.PlansServeur.register();
        ServerTickEvents.END_SERVER_TICK.register(Banc::tick);

        // clic sur « [clique ici…] » : ouvert à qui peut poser un Blueprint créatif, et seulement pour un plan qui vient de lui être proposé
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, sel) -> dispatcher.register(
            Commands.literal("sccreatifplan").then(Commands.argument("plan", net.minecraft.commands.arguments.UuidArgument.uuid()).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                boolean ok = Creatif.allowed(p) && fr.scaddons.creatif.reglages.Confiance.confirmer(p.getUUID(),
                    net.minecraft.commands.arguments.UuidArgument.getUuid(c, "plan"));
                p.sendSystemMessage(ok
                    ? Component.translatableWithFallback("message.sc_creatif.plan.confirmed", "Plan reconnu comme le tien. Repose-le : tout reviendra.")
                    : Component.translatableWithFallback("message.sc_creatif.plan.confirm_none", "Aucun plan à confirmer. Pose-le d'abord avec le Blueprint créatif."));
                return ok ? 1 : 0;
            }))));

        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, sel) -> dispatcher.register(
            Commands.literal("sccreatif").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    for (ItemStack s : Creatif.all()) p.getInventory().add(s);
                    c.getSource().sendSuccess(() -> Component.literal("SpaceCraft Créatif : objets donnés"), false);
                    return 1;
                })
                .then(Commands.literal("plan").executes(c -> {
                  try {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    ItemStack hand = p.getMainHandItem();
                    if (BlueprintItem.ref(hand) == null || Creatif.is(hand)) hand = premier(p, false); // sinon : 1er plan écrit normal du sac
                    if (BlueprintItem.ref(hand) != null && !Creatif.is(hand)) {
                        // Plan normal déjà écrit en main : il devient créatif (garde son plan).
                        ItemStack creatif = Creatif.planCreatif();
                        creatif.set(ModDataComponents.BLUEPRINT, BlueprintItem.ref(hand));
                        creatif.setCount(1);
                        String nom = BlueprintItem.ref(hand).name();
                        hand.shrink(1);
                        p.getInventory().add(creatif);   // add() peut vider `creatif` : lire le nom avant
                        c.getSource().sendSuccess(() -> Component.literal("Plan « " + nom + " » rendu créatif"), false);
                    } else {
                        p.getInventory().add(Creatif.planCreatif());
                    }
                    return 1;
                  } catch (RuntimeException e) {
                    StackTraceElement[] st = e.getStackTrace();
                    String w = st.length > 0 ? st[0].toString() : "";
                    c.getSource().sendFailure(Component.literal("Erreur plan : " + e + " @ " + w));
                    e.printStackTrace();
                    return 0;
                  }
                }))
                .then(Commands.literal("poser").executes(c -> {
                    // Même chose que le clic droit avec le Blueprint créatif en main (pour les tests par commande).
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    ItemStack plan = PlanCreatif.isWrittenPlan(p.getMainHandItem()) ? p.getMainHandItem() : premier(p, true);
                    if (!PlanCreatif.isWrittenPlan(plan)) {
                        c.getSource().sendFailure(Component.literal("Aucun Blueprint créatif écrit (main ou sac)"));
                        return 0;
                    }
                    return PlanCreatif.use(p, plan).consumesAction() ? 1 : 0;
                }))
                .then(Commands.literal("etat").then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(c -> {
                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
                    String msg = Etat.of(c.getSource().getLevel().getBlockEntity(pos));
                    c.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                })))
                .then(Commands.literal("verif").executes(c -> {
                    // Charge les classes visées par les mixins : une erreur de mixin se voit tout de suite.
                    StringBuilder sb = new StringBuilder("Mixins :");
                    for (String n : new String[]{"com.spacecraft.content.blockentity.BatteryBlockEntity",
                            "com.spacecraft.content.blockentity.power.ReactorBlockEntity",
                            "com.spacecraft.content.blockentity.life.GasTankBlockEntity",
                            "com.spacecraft.content.blockentity.SEContainerBlockEntity",
                            "com.spacecraft.grid.construction.ConveyorComponentSource",
                            "com.spacecraft.tools.ShipWelder"}) {
                        try {
                            Class.forName(n, true, CreatifMod.class.getClassLoader());
                            sb.append(' ').append(n.substring(n.lastIndexOf('.') + 1)).append(" OK");
                        } catch (Throwable t) {
                            sb.append(' ').append(n).append(" ERREUR ").append(t);
                        }
                    }
                    String msg = sb.toString();
                    c.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                }))
                .then(Banc.node())
                .then(VioletCmd.node())
                .then(Commands.literal("vider").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!(vise(p) instanceof CargoContainerBlockEntity cargo)) {
                        c.getSource().sendFailure(Component.literal("Vise un conteneur (au sol)"));
                        return 0;
                    }
                    cargo.clearContent();
                    cargo.setChanged();
                    c.getSource().sendSuccess(() -> Component.literal("Conteneur vidé"), false);
                    return 1;
                }))
                .then(Commands.literal("remplir").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!(vise(p) instanceof CargoContainerBlockEntity cargo)) {
                        c.getSource().sendFailure(Component.literal("Vise un conteneur (au sol, avant l'assemblage)"));
                        return 0;
                    }
                    int n = fill(cargo);
                    c.getSource().sendSuccess(() -> Component.literal(n + " sortes d'objets mises dans le conteneur"
                        + (Creatif.is(cargo) ? " (créatif : jamais vide)" : "")), false);
                    return n;
                }))));
    }

    /** Premier plan écrit du sac : créatif (true) ou normal (false) ; EMPTY sinon. */
    private static ItemStack premier(ServerPlayer p, boolean creatif) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (BlueprintItem.ref(s) != null && Creatif.is(s) == creatif) return s;
        }
        return ItemStack.EMPTY;
    }

    /** Côté client ET serveur : sur le client on répond SUCCESS pour que le clic parte au serveur. */
    private static InteractionResult onUse(Player player, ItemStack stack) {
        if (!PlanCreatif.isWrittenPlan(stack)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) return PlanCreatif.use(sp, stack);
        return InteractionResult.SUCCESS;
    }

    /** Entité du bloc visé au sol, quelle que soit la case touchée (blocs à la vraie taille de SpaceCraft 0.4.0). */
    private static BlockEntity vise(ServerPlayer p) {
        if (!(p.pick(8.0, 1.0F, false) instanceof BlockHitResult hit)) return null;
        BlockPos pos = hit.getBlockPos();
        return p.level().getBlockEntity(MultiCellBlock.owner(pos, p.level().getBlockState(pos), p.level()::getBlockState));
    }

    /** Une pile de chaque composant de construction + munitions + uranium, dans l'ordre des cases. */
    static int fill(CargoContainerBlockEntity cargo) {
        Set<Item> items = new LinkedHashSet<>();
        for (ConstructionDefinitions.Entry e : ConstructionDefinitions.declared())
            for (ConstructionDefinition.ComponentGroup g : e.definition().groups()) items.add(g.item());
        items.add(ModItems.GATLING_AMMO);
        items.add(ModItems.MISSILE);
        items.add(ModItems.refined(com.spacecraft.core.OreType.URANIUM));
        int slot = 0;
        for (Item it : items) {
            if (slot >= cargo.getContainerSize()) break;
            ItemStack s = new ItemStack(it);
            s.setCount(s.getMaxStackSize());
            cargo.setItem(slot++, s);
        }
        return slot;
    }
}
