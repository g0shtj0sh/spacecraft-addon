package fr.scaddons.peinture;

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
import fr.scaddons.socle.Canal;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.Arrays;
import java.util.Optional;

/** Addon « Peinture » pour SpaceCraft : pistolet de peinture + commande /paint. Usage privé. */
public final class Painter implements ModInitializer {
    public static final String MOD_ID = "sc_painter";
    public static Item PAINT_GUN;
    /** Vitre de SpaceCraft peinte (notre bloc). */
    public static TintedGlassBlock GLASS;

    private static final SimpleCommandExceptionType BAD_COLOR =
        new SimpleCommandExceptionType(Component.literal("Couleur inconnue (none, white, orange, magenta, light_blue, yellow, lime, pink, gray, light_gray, cyan, purple, blue, brown, green, red, black)"));
    private static final SuggestionProvider<CommandSourceStack> COLORS = (ctx, b) ->
        SharedSuggestionProvider.suggest(Arrays.stream(PaintColor.values()).map(PaintColor::getSerializedName), b);

    @Override
    public void onInitialize() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MOD_ID, "paint_gun"));
        PAINT_GUN = Registry.register(BuiltInRegistries.ITEM, key, new PaintGunItem(new Item.Properties().stacksTo(1).setId(key)));
        CreativeModeTabEvents.modifyOutputEvent(ModCreativeTabs.MAIN_KEY).register(out -> out.accept(PAINT_GUN));
        fr.scaddons.peinture.glass.GlassShapes.register();
        registerGlass();
        // Plans : nos vitres sont écrites dans le fichier sous forme de blocs SpaceCraft (lisible sans l'addon)
        fr.scaddons.socle.plan.Plans.ajouterSubstitut(st -> {
            if (st.getBlock() instanceof fr.scaddons.peinture.glass.TintedGlassBlock)
                return fr.scaddons.socle.plan.Plans.copierEtats(st, com.spacecraft.registry.ModBlocks.WINDOW_BLOCK.defaultBlockState());
            if (st.getBlock() instanceof fr.scaddons.peinture.glass.GlassShapeBlock g)
                return fr.scaddons.socle.plan.Plans.copierEtats(st, com.spacecraft.registry.ModBlocks.armorShape(
                    com.spacecraft.content.block.armor.ArmorMaterial.LIGHT, g.shape()).defaultBlockState());
            return null;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, sel) -> register(dispatcher));

        // Menu radial (client) -> couleur du pistolet tenu en main (main droite d'abord, sinon main gauche)
        PayloadTypeRegistry.serverboundPlay().register(SetColorPayload.TYPE, SetColorPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SetColorPayload.TYPE, (payload, ctx) -> {
            ServerPlayer player = ctx.player();
            PaintColor c = PaintColor.byOrdinal(payload.color());
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = player.getItemInHand(hand);
                if (stack.getItem() instanceof PaintGunItem) {
                    PaintGunItem.setColor(stack, c);
                    player.sendOverlayMessage(Component.literal("Couleur : ").append(PaintGunItem.label(c)));
                    player.level().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4F, 1.6F);
                    return;
                }
            }
        });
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
            .isValidSpawn((st, l, p, e) -> false).isRedstoneConductor((st, l, p) -> false)
            .isSuffocating((st, l, p) -> false).isViewBlocking((st, l, p) -> false)));
        ResourceKey<Item> ikey = ResourceKey.create(Registries.ITEM, id);
        Registry.register(BuiltInRegistries.ITEM, ikey, new BlockItem(GLASS, new Item.Properties().setId(ikey).useBlockDescriptionPrefix()));
    }

    private static PaintColor color(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        PaintColor c = PaintColor.byId(StringArgumentType.getString(ctx, "couleur"));
        if (c == null) throw BAD_COLOR.create();
        return c;
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("paint")
            .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
            // /paint couleur <c> : règle la couleur du pistolet tenu en main
            .then(Commands.literal("couleur").then(Commands.argument("couleur", StringArgumentType.word()).suggests(COLORS)
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    ItemStack s = p.getMainHandItem();
                    if (!(s.getItem() instanceof PaintGunItem)) {
                        c.getSource().sendFailure(Component.literal("Tiens le pistolet de peinture en main"));
                        return 0;
                    }
                    PaintColor col = color(c);
                    PaintGunItem.setColor(s, col);
                    c.getSource().sendSuccess(() -> Component.literal("Couleur : ").append(PaintGunItem.label(col)), false);
                    return 1;
                })))
            // /paint bloc <pos> <c>
            .then(Commands.literal("bloc").then(Commands.argument("pos", BlockPosArgument.blockPos())
                .then(Commands.argument("couleur", StringArgumentType.word()).suggests(COLORS).executes(c -> {
                    BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
                    boolean ok = PaintOps.paintWorld(c.getSource().getLevel(), pos, color(c));
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Bloc peint" : "Rien à peindre ici"), false);
                    return ok ? 1 : 0;
                }))))
            // /paint zone <de> <à> <c>
            .then(Commands.literal("zone").then(Commands.argument("de", BlockPosArgument.blockPos())
                .then(Commands.argument("a", BlockPosArgument.blockPos())
                .then(Commands.argument("couleur", StringArgumentType.word()).suggests(COLORS).executes(c -> {
                    BlockPos a = BlockPosArgument.getLoadedBlockPos(c, "de");
                    BlockPos b = BlockPosArgument.getLoadedBlockPos(c, "a");
                    long vol = (long) (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getY() - b.getY()) + 1) * (Math.abs(a.getZ() - b.getZ()) + 1);
                    if (vol > 65536) {
                        c.getSource().sendFailure(Component.literal("Zone trop grande (65 536 blocs max)"));
                        return 0;
                    }
                    PaintColor col = color(c);
                    ServerLevel level = c.getSource().getLevel();
                    int n = 0;
                    for (BlockPos p : BlockPos.betweenClosed(a, b)) {
                        if (PaintOps.paintWorld(level, p, col)) n++;
                    }
                    int fn = n;
                    c.getSource().sendSuccess(() -> Component.literal(fn + " bloc(s) peint(s)"), false);
                    return n;
                })))))
            // /paint vaisseau <c> [id] : tout le vaisseau visé (ou celui de cet id)
            .then(Commands.literal("vaisseau").then(Commands.argument("couleur", StringArgumentType.word()).suggests(COLORS)
                .executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Optional<ShipRaycast.Hit> hit = PaintOps.shipHit(p, 128.0);
                    if (hit.isEmpty()) {
                        c.getSource().sendFailure(Component.literal("Aucun vaisseau visé (128 m)"));
                        return 0;
                    }
                    return paintShip(c, hit.get().ship());
                })
                .then(Commands.argument("id", IntegerArgumentType.integer()).executes(c -> {
                    ShipEntity ship = ShipManager.get(c.getSource().getLevel()).byId(IntegerArgumentType.getInteger(c, "id"));
                    if (ship == null) {
                        c.getSource().sendFailure(Component.literal("Vaisseau introuvable dans cette dimension"));
                        return 0;
                    }
                    return paintShip(c, ship);
                }))))
            // /paint bloc-vaisseau <id> <x y z locaux> <c> : un bloc d'un vaisseau (tests)
            .then(Commands.literal("bloc-vaisseau").then(Commands.argument("id", IntegerArgumentType.integer())
                .then(Commands.argument("local", BlockPosArgument.blockPos())
                .then(Commands.argument("couleur", StringArgumentType.word()).suggests(COLORS).executes(c -> {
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

    private static int paintShip(CommandContext<CommandSourceStack> c, ShipEntity ship) throws CommandSyntaxException {
        PaintColor col = color(c);
        int n = PaintOps.paintWholeShip(ship, col);
        c.getSource().sendSuccess(() -> Component.literal("Vaisseau " + ship.getId() + " : " + n + " bloc(s) peint(s) en ").append(PaintGunItem.label(col)), false);
        return n;
    }
}
