package fr.scaddons.peinture;

import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.interact.ShipTool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;

/**
 * Pistolet de peinture.
 * Menu radial : touche CTRL maintenue (réglable dans Contrôles).
 * Clic droit sur un bloc d'armure ou une vitre (au sol ou sur un vaisseau) = peindre ; Maj + clic droit sur un bloc = pipette ;
 * clic droit dans le vide = couleur suivante, Maj + clic droit dans le vide = couleur précédente.
 * La couleur choisie est rangée dans le composant custom_model_data (floats[0] = n°, colors[0] = teinte de l'icône).
 */
public class PaintGunItem extends Item implements ShipTool {
    public PaintGunItem(Properties properties) {
        super(properties);
    }

    public static PaintColor color(ItemStack stack) {
        CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        if (data == null || data.floats().isEmpty()) return PaintColor.RED;
        return PaintColor.byOrdinal(Math.round(data.floats().get(0)));
    }

    public static void setColor(ItemStack stack, PaintColor color) {
        int icon = color == PaintColor.NONE ? 0xFFB0B0B0 : color.argb();
        stack.set(DataComponents.CUSTOM_MODEL_DATA,
            new CustomModelData(List.of((float) color.ordinal()), List.of(), List.of(), List.of(icon)));
    }

    public static MutableComponent label(PaintColor color) {
        return Component.literal(color.frName()).withColor(color == PaintColor.NONE ? 0xFFFFFF : color.argb() & 0xFFFFFF);
    }

    @Override
    public boolean handlesShipClick(ItemStack stack, Player player) {
        return true; // SpaceCraft nous laisse le clic sur ses vaisseaux (on le traite dans use())
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.literal("Pistolet de peinture (").append(label(color(stack))).append(")");
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        apply(player, ctx.getItemInHand(), state, player.isSecondaryUseActive(),
            () -> PaintOps.colorWorld(level, pos, state), c -> PaintOps.paintWorld(level, pos, c));
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        Optional<ShipRaycast.Hit> hit = PaintOps.shipHit(player, player.blockInteractionRange());
        if (hit.isPresent()) {
            ShipRaycast.Hit h = hit.get();
            BlockPos local = h.localPos();
            BlockState st = h.ship().getBlockState(local);
            apply(player, stack, st, player.isSecondaryUseActive(),
                () -> PaintOps.colorShip(h.ship(), local, st), c -> PaintOps.paintShip(h.ship(), local, c));
        } else {
            PaintColor next = color(stack).next(player.isSecondaryUseActive() ? -1 : 1);
            setColor(stack, next);
            player.sendOverlayMessage(Component.literal("Couleur : ").append(label(next)));
            level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.4F, 1.6F);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    private interface Painter {
        boolean paint(PaintColor color);
    }

    private static void apply(Player player, ItemStack stack, BlockState state, boolean pipette,
                              java.util.function.Supplier<PaintColor> current, Painter painter) {
        if (!PaintOps.paintable(state)) {
            player.sendOverlayMessage(Component.literal("Ce bloc ne se peint pas (armure et vitres SpaceCraft seulement)"));
            return;
        }
        if (pipette) {
            PaintColor c = current.get();
            setColor(stack, c);
            player.sendOverlayMessage(Component.literal("Pipette : ").append(label(c)));
            return;
        }
        PaintColor c = color(stack);
        if (painter.paint(c)) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 0.5F, 1.4F);
        }
    }
}
