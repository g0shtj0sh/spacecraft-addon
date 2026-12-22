package fr.scaddons.peinture;

import fr.scaddons.socle.construction.Fiches;
import fr.scaddons.socle.verre.FormesVerre;
import fr.scaddons.socle.verre.PaintColor;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.spacecraft.registry.ModCreativeTabs;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import fr.scaddons.peinture.glass.TintedGlassBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.Arrays;

/** Addon « Peinture » pour SpaceCraft : pistolet de peinture (couleur libre + matériau) + commande /paint. */
public final class Painter implements ModInitializer {
    public static final String MOD_ID = "sc_painter";
    public static Item PAINT_GUN;
    /** Vitre de SpaceCraft peinte (notre bloc). */
    public static TintedGlassBlock GLASS;

    private static final SimpleCommandExceptionType BAD_COLOR = new SimpleCommandExceptionType(Component.translatable("message.sc_painter.inconnue"));
    /** « <couleur> [matériau] » : propose la couleur, puis le matériau. */
    private static final SuggestionProvider<CommandSourceStack> COLORS = (ctx, b) -> {
        String r = b.getRemaining();
        int i = r.indexOf(' ');
        return i < 0 ? SharedSuggestionProvider.suggest(Arrays.stream(PaintColor.values()).map(PaintColor::getSerializedName), b)
            : SharedSuggestionProvider.suggest(Arrays.stream(Materiau.values()).map(m -> m.id), b.createOffset(b.getStart() + i + 1));
    };

    @Override
    public void onInitialize() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, "paint_gun"));
        PAINT_GUN = Registry.register(BuiltInRegistries.ITEM, key, new PaintGunItem(new Item.Properties().stacksTo(1).setId(key)));
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(out -> out.accept(PAINT_GUN));
        // Les vitres en formes sont dans l'addon SpaceCraft Glass. Sans lui, celles déjà posées restent en place (sans être proposées aux joueurs).
        if (!FabricLoader.getInstance().isModLoaded(FormesVerre.ADDON)) {
            FormesVerre.enregistrer(MOD_ID);
            System.out.println("[SpaceCraft Painter] SpaceCraft Glass absent : les vitres en formes déjà posées sont gardées ; l'addon SpaceCraft Glass permet d'en poser d'autres");
        }
        registerGlass();
        // Plans : nos vitres sont écrites dans le fichier sous forme de blocs SpaceCraft (lisible sans l'addon)
        fr.scaddons.socle.plan.Plans.ajouterSubstitut(st -> {
            if (st.getBlock() instanceof fr.scaddons.peinture.glass.TintedGlassBlock)
                return fr.scaddons.socle.plan.Plans.copierEtats(st, com.spacecraft.registry.ModBlocks.WINDOW_BLOCK.defaultBlockState());
            return null;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, sel) -> register(dispatcher));

        // Interface des couleurs (client) -> couleur du pistolet tenu en main (main droite d'abord, sinon main gauche)
        PayloadTypeRegistry.serverboundPlay().register(SetColorPayload.TYPE, SetColorPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SetColorPayload.TYPE, (payload, ctx) -> // joueur resté en 0.6
            regler(ctx.player(), Peinture.de(PaintColor.byOrdinal(payload.color())), -1));
        PayloadTypeRegistry.serverboundPlay().register(ReglerPayload.TYPE, ReglerPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ReglerPayload.TYPE, (payload, ctx) -> {
            Peinture p = payload.reglage();
            if (p != null) regler(ctx.player(), p, payload.secondaire());
        });
    }

    /** Règle le pistolet tenu en main (main droite d'abord) ; rien si le joueur n'en tient pas. */
    private static void regler(ServerPlayer player, Peinture p, int secondaire) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof PaintGunItem)) continue;
            PaintGunItem.setColor(stack, p, secondaire < 0 ? PaintGunItem.secondaire(stack) : secondaire);
            player.sendOverlayMessage(Component.translatable("message.sc_painter.couleur", p.nom()));
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4F, 1.6F);
            return;
        }
    }

    /** La vitre de SpaceCraft (window_block). */
    public static Block windowBlock() {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("spacecraft", "window_block"));
    }

    private static void registerGlass() {
        Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, "glass");
        ResourceKey<Block> bkey = ResourceKey.create(Registries.BLOCK, id);
        GLASS = Registry.register(BuiltInRegistries.BLOCK, bkey, new TintedGlassBlock(BlockBehaviour.Properties.of()
            .setId(bkey).mapColor(MapColor.NONE).noLootTable().noOcclusion().strength(3.0F, 300.0F).sound(SoundType.GLASS)
            .requiresCorrectToolForDrops().pushReaction(PushReaction.BLOCK) // comme la vitre de SpaceCraft
            .isValidSpawn((st, l, p, e) -> false).isRedstoneConductor((st, l, p) -> false)
            .isSuffocating((st, l, p) -> false).isViewBlocking((st, l, p) -> false)));
        ResourceKey<Item> ikey = ResourceKey.create(Registries.ITEM, id);
        Registry.register(BuiltInRegistries.ITEM, ikey, new BlockItem(GLASS, new Item.Properties().setId(ikey).useBlockDescriptionPrefix()));
        Fiches.ajouter(FormesVerre.pleinePeinte(GLASS)); // soudée et meulée au prix de la vitre de SpaceCraft
    }

    private static Peinture color(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return peinture(StringArgumentType.getString(ctx, "couleur").trim().split(" +"));
    }

    private static Peinture peinture(String[] mots) throws CommandSyntaxException {
        Peinture p = Peinture.couleur(mots[0]);
        Materiau m = mots.length < 2 ? Materiau.STANDARD : Materiau.parId(mots[1]);
        if (p == null || m == null || mots.length > 2) throw BAD_COLOR.create();
        return p.peinte() ? Peinture.de(p.rvb(), m) : m == Materiau.STANDARD ? p : Peinture.de(0xFFFFFF, m);
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("paint")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            // /paint couleur <c> : règle la couleur du pistolet tenu en main
            .then(Commands.literal("couleur").then(Commands.argument("couleur", StringArgumentType.greedyString()).suggests(COLORS)
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    ItemStack s = p.getMainHandItem();
                    if (!(s.getItem() instanceof PaintGunItem)) {
                        c.getSource().sendFailure(Component.literal("Tiens le pistolet de peinture en main"));
                        return 0;
                    }
                    Peinture col = color(c);
                    PaintGunItem.setColor(s, col);
                    c.getSource().sendSuccess(() -> Component.literal("Couleur : ").append(col.nom()), false);
                    return 1;
                })))
            // /paint bloc <pos> <c>
            .then(Commands.literal("bloc").then(Commands.argument("pos", BlockPosArgument.blockPos())
                .then(Commands.argument("couleur", StringArgumentType.greedyString()).suggests(COLORS).executes(c -> {
                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
                    boolean ok = PaintOps.paintWorld(c.getSource().getLevel(), pos, color(c));
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Bloc peint" : "Rien à peindre ici"), false);
                    return ok ? 1 : 0;
                }))))
            // /paint zone <de> <à> <c>
            .then(Commands.literal("zone").then(Commands.argument("de", BlockPosArgument.blockPos())
                .then(Commands.argument("a", BlockPosArgument.blockPos())
                .then(Commands.argument("couleur", StringArgumentType.greedyString()).suggests(COLORS).executes(c -> {
                    BlockPos a = BlockPosArgument.getLoadedBlockPos(c, "de");
                    BlockPos b = BlockPosArgument.getLoadedBlockPos(c, "a");
                    long vol = (long) (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1) * (Math.abs(a.getZ() - b.getZ()) + 1);
                    if (vol > 65536) {
                        c.getSource().sendFailure(Component.literal("Zone trop grande (65 536 blocs max)"));
                        return 0;
                    }
                    Peinture col = color(c);
                    ServerLevel level = c.getSource().getLevel();
                    int n = 0;
                    for (BlockPos p : BlockPos.betweenClosed(a, b)) {
                        if (PaintOps.paintWorld(level, p, col)) n++;
                    }
                    int fn = n;
                    c.getSource().sendSuccess(() -> Component.literal(fn + " bloc(s) peint(s)"), false);
                    return n;
                })))))
            // /paint vaisseau <c> [matériau] [id] : tout le vaisseau visé (ou celui de cet id)
            .then(Commands.literal("vaisseau").then(Commands.argument("couleur", StringArgumentType.greedyString()).suggests(COLORS)
                .executes(c -> {
                    String[] mots = StringArgumentType.getString(c, "couleur").trim().split(" +");
                    String fin = mots[mots.length - 1];
                    ShipEntity ship;
                    if (mots.length > 1 && fin.matches("[0-9]{1,9}")) {
                        ship = ShipManager.get(c.getSource().getLevel()).byId(Integer.parseInt(fin));
                        mots = Arrays.copyOf(mots, mots.length - 1);
                    } else {
                        ship = PaintOps.shipHit(c.getSource().getPlayerOrException(), 128.0).map(ShipRaycast.Hit::ship).orElse(null);
                    }
                    if (ship == null) {
                        c.getSource().sendFailure(Component.literal("Vaisseau introuvable (viser à moins de 128 m, ou donner son id)"));
                        return 0;
                    }
                    return paintShip(c, ship, peinture(mots));
                })))
            // /paint bloc-vaisseau <id> <x y z locaux> <c> : un bloc d'un vaisseau (tests)
            .then(Commands.literal("bloc-vaisseau").then(Commands.argument("id", IntegerArgumentType.integer())
                .then(Commands.argument("local", BlockPosArgument.blockPos())
                .then(Commands.argument("couleur", StringArgumentType.greedyString()).suggests(COLORS).executes(c -> {
                    ShipEntity ship = ShipManager.get(c.getSource().getLevel()).byId(IntegerArgumentType.getInteger(c, "id"));
                    if (ship == null) {
                        c.getSource().sendFailure(Component.literal("Vaisseau introuvable"));
                        return 0;
                    }
                    BlockPos local = BlockPosArgument.getBlockPos(c, "local");
                    boolean ok = PaintOps.paintShip(ship, local, color(c));
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Bloc du vaisseau peint" : "Rien à peindre ici"), false);
                    return ok ? 1 : 0;
                })))))
        );
    }

    private static int paintShip(CommandContext<CommandSourceStack> c, ShipEntity ship, Peinture col) {
        int n = PaintOps.paintWholeShip(ship, col);
        c.getSource().sendSuccess(() -> Component.literal("Vaisseau " + ship.getId() + " : " + n + " bloc(s) peint(s) en ").append(col.nom()), false);
        return n;
    }
}
