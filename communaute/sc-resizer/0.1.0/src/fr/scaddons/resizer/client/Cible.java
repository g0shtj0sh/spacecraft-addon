package fr.scaddons.resizer.client;

import com.spacecraft.client.construction.ConstructionClient;
import com.spacecraft.content.block.armor.ArmorMaterial;
import com.spacecraft.content.block.armor.shape.ShapeOrientation;
import com.spacecraft.content.item.ConstructionSelection;
import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.attach.AttachFrames;
import com.spacecraft.ship.attach.ShipAttachable;
import com.spacecraft.ship.attach.ShipAttachment;
import com.spacecraft.ship.interact.ShipPlaceContext;
import com.spacecraft.ship.math.AxisRotation;
import fr.scaddons.resizer.Forme;
import fr.scaddons.resizer.Piece;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Endroit et sens où l'outil poserait la pièce : la case visée, l'orientation que SpaceCraft donnerait à un seul bloc, et de quel côté la pièce
 * s'étend. retourne[axe] : la pièce grandit vers le côté négatif de cet axe (0 longueur, 1 hauteur, 2 largeur).
 */
record Cible(ShipEntity vaisseau, BlockPos coin, Block bloc, Forme forme, ArmorMaterial materiau, ShapeOrientation sens, boolean[] retourne) {
    /** Bloc réglable choisi dans l'outil tenu, ou null. */
    static Block choisi(LocalPlayer j) {
        ItemStack outil = j.getMainHandItem();
        if (!(outil.getItem() instanceof ConstructionToolItem)) return null;
        Block b = ConstructionToolItem.selectedBlock(ConstructionClient.effectiveSelection(outil));
        return b == null || Piece.forme(b) == null ? null : b;
    }

    static Cible viser(Minecraft mc, float instant) {
        LocalPlayer j = mc.player;
        Block b = choisi(j);
        ConstructionClient.Aim vise = b == null ? null : ConstructionClient.aim(mc);
        if (vise == null) return null;
        ItemStack outil = j.getMainHandItem();
        ConstructionSelection choix = ConstructionClient.effectiveSelection(outil);
        Vec3 regard = regard(j, vise.ship(), instant);
        BlockPlaceContext c = vise.ship() == null
            ? new BlockPlaceContext(j, InteractionHand.MAIN_HAND, outil, new BlockHitResult(vise.hit(), vise.face(), vise.pos(), false))
            : new ShipPlaceContext(vise.ship(), j, InteractionHand.MAIN_HAND, outil, vise.pos(), vise.face(), vise.hit(), regard);
        MultiCellBlock.Cell place = c.canPlace() ? ConstructionToolItem.placement(b, c, choix) : null;
        if (place == null) return null;
        ShapeOrientation sens = Piece.sens(place.state());
        Direction devant = Direction.getApproximateNearest(regard.x, 0, regard.z);
        AxisRotation r = sens.rotation();
        boolean[] retourne = new boolean[3];
        for (int axe = 0; axe < 3; axe++) {
            int col = axe == 0 ? 2 : axe == 1 ? 1 : 0;
            Direction u = Direction.getApproximateNearest(r.get(0, col), r.get(1, col), r.get(2, col));
            // Du côté de la face cliquée, sinon vers le haut, devant le joueur ou à sa droite : jamais à travers le bloc visé.
            Direction vers = u.getAxis() == vise.face().getAxis() ? vise.face() : u.getAxis() == Direction.Axis.Y ? Direction.UP
                : u.getAxis() == devant.getAxis() ? devant : devant.getClockWise();
            retourne[axe] = vers != u;
        }
        return new Cible(vise.ship(), place.pos().immutable(), b, Piece.forme(b), Piece.materiau(b), sens, retourne);
    }

    private static Vec3 regard(LocalPlayer j, ShipEntity v, float instant) {
        if (v == null) return j.getViewVector(instant);
        ShipAttachment a = ShipAttachable.of(j);
        return a != null && a.shipId == v.getId() ? AttachFrames.viewVector(a.yaw, a.pitch) : Repere.pose(v, instant).toLocalDir(j.getViewVector(instant));
    }

    /** Œil du joueur dans le repère du vaisseau. */
    static Vec3 oeil(LocalPlayer j, ShipEntity v) {
        ShipAttachment a = ShipAttachable.of(j);
        return a != null && a.shipId == v.getId() ? a.feet.add(0, j.getEyeHeight(), 0) : Repere.pose(v, 1).toLocal(j.getEyePosition());
    }

    Piece piece(int[] t) {
        return new Piece(forme, materiau, t[0], t[1], t[2], sens);
    }

    /** Case d'origine de la pièce pour cette taille : la case visée ne bouge jamais. */
    BlockPos origine(int[] t) {
        return piece(new int[] {1, 1, 1}).place(coin, retourne[2] ? 1 - t[2] : 0, retourne[1] ? 1 - t[1] : 0, retourne[0] ? 1 - t[0] : 0);
    }

    Repere repere(int[] t, float instant) {
        return new Repere(piece(t), origine(t), Repere.pose(vaisseau, instant));
    }

    boolean memeEndroit(Cible c) {
        return c != null && vaisseau == c.vaisseau && coin.equals(c.coin) && bloc == c.bloc && sens == c.sens && java.util.Arrays.equals(retourne, c.retourne);
    }
}
