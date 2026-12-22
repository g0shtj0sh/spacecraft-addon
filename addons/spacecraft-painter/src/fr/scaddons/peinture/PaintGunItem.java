package fr.scaddons.peinture;

import fr.scaddons.socle.verre.PaintColor;
import com.spacecraft.content.item.HandToolItem;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.interact.ShipTool;
import com.spacecraft.survival.SuitSettings;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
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
 * Interface des couleurs : touche CTRL (réglable dans Contrôles).
 * Clic droit sur un bloc d'armure ou une vitre (au sol ou sur un vaisseau) = peindre ; Maj + clic droit sur un bloc = pipette ;
 * clic droit dans le vide = rien.
 * Peindre (gomme comprise) prend l'énergie de la combinaison, au débit de la foreuse ; la pipette et l'interface sont gratuites.
 * Le réglage est rangé dans custom_model_data : floats = [couleur d'origine la plus proche (0 = gomme), matériau],
 * colors = [teinte de l'icône, couleur principale, couleur secondaire]. Un Painter 0.6 n'en lit que floats[0] et colors[0].
 */
public class PaintGunItem extends Item implements ShipTool {
    public PaintGunItem(Properties properties) {
        super(properties);
    }

    /** Clic droit maintenu : le jeu repose l'objet tous les 4 ticks. Un bloc peint coûte donc 4 ticks de foreuse. */
    private static final int TICKS_PAR_BLOC = 4;
    private static final int SECONDAIRE = 0xF9FFFE; // blanc d'origine

    public static Peinture color(ItemStack stack) {
        CustomModelData d = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        if (d == null || d.floats().isEmpty()) return Peinture.de(PaintColor.RED);
        if (d.floats().size() < 2 || d.colors().size() < 2) return Peinture.de(PaintColor.byOrdinal(Math.round(d.floats().get(0)))); // pistolet d'avant la 0.7
        Materiau m = Materiau.parNumero(Math.round(d.floats().get(1)));
        return Math.round(d.floats().get(0)) == 0 ? Peinture.AUCUNE : Peinture.de(d.colors().get(1), m == null ? Materiau.STANDARD : m);
    }

    public static int secondaire(ItemStack stack) {
        CustomModelData d = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        return d == null || d.colors().size() < 3 ? SECONDAIRE : d.colors().get(2) & 0xFFFFFF;
    }

    public static void setColor(ItemStack stack, Peinture p) {
        setColor(stack, p, secondaire(stack));
    }

    public static void setColor(ItemStack stack, Peinture p, int secondaire) {
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(
            List.of((float) p.proche().ordinal(), (float) p.materiau().ordinal()), List.of(), List.of(),
            List.of(p.peinte() ? p.argb() : 0xFFB0B0B0, p.argb(), 0xFF000000 | secondaire)));
    }

    @Override
    public boolean handlesShipClick(ItemStack stack, Player player) {
        return true; // SpaceCraft nous laisse le clic sur ses vaisseaux (on le traite dans use())
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable("item.sc_painter.paint_gun").append(" (").append(color(stack).nom()).append(")");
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
            () -> PaintOps.colorWorld(level, pos, state),
            c -> PaintOps.changerait(state, SocleMonde.get(level, pos), c), c -> PaintOps.paintWorld(level, pos, c));
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Optional<ShipRaycast.Hit> hit = PaintOps.shipHit(player, player.blockInteractionRange());
        if (hit.isEmpty()) return InteractionResult.PASS; // dans le vide : rien, pas même un geste du bras
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        ShipRaycast.Hit h = hit.get();
        // La pipette ne change rien : permise sur tous les vaisseaux. checkModify affiche à qui appartient celui-ci.
        if (!player.isSecondaryUseActive() && !ShipOwnership.checkModify(player, h.ship())) return InteractionResult.FAIL;
        BlockPos local = h.localPos();
        BlockState st = h.ship().getBlockState(local);
        apply(player, stack, st, player.isSecondaryUseActive(),
            () -> PaintOps.colorShip(h.ship(), local, st),
            c -> PaintOps.changerait(st, SocleVaisseau.get(h.ship(), local), c), c -> PaintOps.paintShip(h.ship(), local, c));
        return InteractionResult.SUCCESS_SERVER;
    }

    private interface Painter {
        boolean paint(Peinture peinture);
    }

    private static void apply(Player player, ItemStack stack, BlockState state, boolean pipette,
                              java.util.function.Supplier<Peinture> current,
                              java.util.function.Predicate<Peinture> changerait, Painter painter) {
        if (!PaintOps.paintable(state)) {
            player.sendOverlayMessage(Component.translatable("message.sc_painter.impossible"));
            return;
        }
        if (pipette) {
            Peinture c = current.get();
            setColor(stack, c);
            player.sendOverlayMessage(Component.translatable("message.sc_painter.pipette", c.nom()));
            return;
        }
        Peinture c = color(stack);
        if (!changerait.test(c)) return; // déjà peint ainsi : gratuit
        // Payé AVANT de peindre : SpaceCraft affiche « Combinaison à court d'énergie » et refuse ; gratuit en créatif.
        if (player instanceof ServerPlayer sp && !HandToolItem.drawEnergy(sp, TICKS_PAR_BLOC * SuitSettings.drillEnergyPerTick)) return;
        if (painter.paint(c)) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 0.5F, 1.4F);
        }
    }
}
