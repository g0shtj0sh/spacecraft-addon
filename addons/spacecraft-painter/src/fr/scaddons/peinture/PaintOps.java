package fr.scaddons.peinture;

import fr.scaddons.socle.verre.PaintColor;
import com.spacecraft.content.block.ArmorBlock;
import com.spacecraft.content.block.WindowBlock;
import com.spacecraft.content.block.armor.ArmorShapeBlock;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import fr.scaddons.socle.verre.GlassShapeBlock;
import fr.scaddons.peinture.glass.TintedGlassBlock;
import fr.scaddons.socle.SocleMonde;
import fr.scaddons.socle.SocleVaisseau;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Peindre un bloc au sol ou dans un vaisseau SpaceCraft (0.4.0 : SANS toucher aux blocs de SpaceCraft).
 * - Armure de SpaceCraft : couleur et matériau sont une MARQUE du Core (voir Peinture), rangée à part du bloc.
 * - Vitres : la vitre de SpaceCraft peinte devient NOTRE bloc sc_painter:glass (et redevient window_block à la gomme) ;
 *   nos vitres portent dans leur état la couleur d'origine la plus proche, et une marque pour la couleur exacte.
 */
public final class PaintOps {
    private PaintOps() {
    }

    /** Armure de SpaceCraft (bloc plein léger/lourd + les formes), pas nos vitres en formes. */
    public static boolean armure(BlockState state) {
        Block b = state.getBlock();
        return (b instanceof ArmorBlock || b instanceof ArmorShapeBlock) && !(b instanceof GlassShapeBlock);
    }

    /** Vitre de SpaceCraft (window_block). */
    public static boolean vitreSpaceCraft(BlockState state) {
        return state.getBlock() instanceof WindowBlock && !(state.getBlock() instanceof TintedGlassBlock);
    }

    /** Une de nos vitres (couleur dans son état). */
    public static boolean vitreNous(BlockState state) {
        return state.hasProperty(PaintColor.PROPERTY);
    }

    public static boolean paintable(BlockState state) {
        return armure(state) || vitreSpaceCraft(state) || vitreNous(state);
    }

    public static Peinture colorWorld(Level level, BlockPos pos, BlockState state) {
        return lire(state, SocleMonde.get(level, pos));
    }

    public static Peinture colorShip(ShipEntity ship, BlockPos local, BlockState state) {
        return lire(state, SocleVaisseau.get(ship, local));
    }

    /** Peinture d'un bloc : sa marque ; pour une vitre sans marque, la couleur de son état. */
    public static Peinture lire(BlockState state, int marques) {
        if (!paintable(state)) return Peinture.AUCUNE;
        Peinture p = Peinture.lire(marques);
        return !p.peinte() && vitreNous(state) ? Peinture.de(state.getValue(PaintColor.PROPERTY)) : p;
    }

    /** Une vitre prend la couleur, jamais le matériau (il cacherait le verre). */
    private static Peinture pourVitre(Peinture p) {
        return p.peinte() ? Peinture.de(p.rvb(), Materiau.STANDARD) : p;
    }

    /** Marques d'une vitre : seulement si la couleur n'est pas une des 16, déjà dite par son état. */
    private static int marqueVitre(Peinture p, int marques) {
        return (p.exacte() == null ? p : Peinture.AUCUNE).ecrire(marques);
    }

    /** Nouvel état d'une VITRE peinte de cette couleur (le même état si rien à faire). */
    public static BlockState vitre(BlockState state, PaintColor color) {
        if (state.getBlock() instanceof TintedGlassBlock) {
            if (color == PaintColor.NONE) {
                return Painter.windowBlock().defaultBlockState().setValue(BuildStage.PROPERTY, state.getValue(BuildStage.PROPERTY));
            }
            return state.setValue(PaintColor.PROPERTY, color);
        }
        if (vitreNous(state)) return state.setValue(PaintColor.PROPERTY, color);
        if (vitreSpaceCraft(state) && color != PaintColor.NONE && BuildStage.isComplete(state)) {
            return Painter.GLASS.defaultBlockState().setValue(BuildStage.PROPERTY, state.getValue(BuildStage.PROPERTY))
                .setValue(PaintColor.PROPERTY, color);
        }
        return state;
    }

    /** Vrai si peindre ce bloc le changerait (même calcul que paintWorld et paintShip, sans rien toucher). */
    public static boolean changerait(BlockState state, int marques, Peinture p) {
        if (armure(state)) return p.ecrire(marques) != marques;
        if (!paintable(state)) return false;
        Peinture v = pourVitre(p);
        BlockState next = vitre(state, v.proche());
        return next != state || vitreNous(next) && marqueVitre(v, marques) != marques;
    }

    /** Peint un bloc du monde. Renvoie vrai si quelque chose a changé. */
    public static boolean paintWorld(Level level, BlockPos pos, Peinture p) {
        if (!(level instanceof ServerLevel sl)) return false;
        BlockState state = level.getBlockState(pos);
        if (armure(state)) return SocleMonde.setBrut(sl, pos, p.ecrire(SocleMonde.get(level, pos)));
        if (!paintable(state)) return false;
        Peinture v = pourVitre(p);
        BlockState next = vitre(state, v.proche());
        boolean change = false;
        if (next != state) {
            int flags = next.getBlock() == state.getBlock() ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL;
            change = level.setBlock(pos, next, flags);
        }
        if (vitreNous(next)) change |= SocleMonde.setBrut(sl, pos, marqueVitre(v, SocleMonde.get(level, pos)));
        return change;
    }

    /** Peint un bloc d'un vaisseau (coordonnées locales). */
    public static boolean paintShip(ShipEntity ship, BlockPos local, Peinture p) {
        BlockState state = ship.getBlockState(local);
        if (armure(state)) return SocleVaisseau.changer(ship, List.of(local), p::ecrire) > 0;
        if (!paintable(state)) return false;
        Peinture v = pourVitre(p);
        BlockState next = vitre(state, v.proche());
        if (next != state) ship.setBlockState(local, next);
        boolean marque = vitreNous(next) && SocleVaisseau.changer(ship, List.of(local), m -> marqueVitre(v, m)) > 0;
        return marque || next != state;
    }

    /** Peint tous les blocs peignables d'un vaisseau ; renvoie le nombre de blocs changés. */
    public static int paintWholeShip(ShipEntity ship, Peinture p) {
        List<BlockPos> armures = new ArrayList<>();
        List<BlockPos> vitres = new ArrayList<>();
        ship.getStorage().forEachBlock((x, y, z, state) -> {
            if (armure(state)) armures.add(new BlockPos(x, y, z));
            else if (vitreNous(state) || vitreSpaceCraft(state)) vitres.add(new BlockPos(x, y, z));
        });
        int n = SocleVaisseau.changer(ship, armures, p::ecrire);
        for (BlockPos v : vitres) {
            if (paintShip(ship, v, p)) n++;
        }
        return n;
    }

    /** Vaisseau visé par le joueur (même logique que SpaceCraft). */
    public static Optional<ShipRaycast.Hit> shipHit(Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(range));
        return ShipManager.get(player.level()).raycast(eye, end);
    }
}
