package fr.scaddons.resizer;

import com.spacecraft.content.item.ConstructionToolItem;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.PlayerComponentSource;
import com.spacecraft.remote.RemoteBodyGuard;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import com.spacecraft.ship.ShipSaves;
import com.spacecraft.ship.interact.ShipInteractionService;
import com.spacecraft.ship.interact.ShipOccupancy;
import com.spacecraft.ship.interact.ShipProtection;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Pose d'une pièce entière. Le serveur ne croit rien du client : il refait la pièce, puis passe par la pose normale de SpaceCraft, case par case. */
public final class Pose {
    /** Vrai pendant qu'on pose les cases suivantes d'une même pièce : un seul bruit de pose par pièce. */
    public static boolean muet;
    /** Comme SpaceCraft : au-delà, une position locale de vaisseau n'a pas de sens. */
    private static final int LOIN = 30_000;

    private Pose() {}

    static void recue(ServerPlayer j, PosePayload p) {
        ItemStack outil = j.getMainHandItem();
        if (!(outil.getItem() instanceof ConstructionToolItem) || !j.mayBuild() || j.isSpectator() || j.getCooldowns().isOnCooldown(outil)) return;
        if (!j.isAlive() || j.isSleeping() || !Double.isFinite(p.tic()) || RemoteBodyGuard.frozen(j)) return;
        Block choisi = ConstructionToolItem.selectedBlock(outil);
        Forme f = choisi == null ? null : Piece.forme(choisi);
        if (f == null || !f.permise(p.l(), p.h(), p.w()) || p.sens() < 0 || p.sens() >= 24) return;
        var sens = com.spacecraft.content.block.armor.shape.ShapeOrientation.byOrdinal(p.sens());
        if (f == Forme.ESCALIER && sens.up() != Direction.UP) return;
        ShipEntity vaisseau = p.vaisseau() >= 0 && j.level().getEntity(p.vaisseau()) instanceof ShipEntity s ? s : null;
        if (p.vaisseau() >= 0 && (vaisseau == null || vaisseau.isRemoved() || vaisseau.isUnreadable() || Math.abs(p.origine().getX()) > LOIN
            || Math.abs(p.origine().getY()) > LOIN || Math.abs(p.origine().getZ()) > LOIN)) return;
        GridContext grille = vaisseau == null ? StaticGridManager.get(j.level()).contextAt(p.origine()) : vaisseau.gridContext();
        if (grille == null) return;
        Map<BlockPos, BlockState> cases = new Piece(f, Piece.materiau(choisi), p.l(), p.h(), p.w(), sens).cases(p.origine());
        if (!aPortee(j, vaisseau, cases, p.tic()) || !appuyee(j.level(), vaisseau, cases)) {
            dire(j, Component.translatable("message.spacecraft.construction.cannot_place"));
            return;
        }
        // Le vaisseau d'un autre joueur ne se modifie pas : même règle et même message que SpaceCraft.
        if (vaisseau != null && !ShipOwnership.checkModify(j, vaisseau)) return;
        for (Map.Entry<BlockPos, BlockState> c : cases.entrySet())
            if (!libre(j.level(), vaisseau, j, c.getKey(), c.getValue()) || !permis(j, grille, c.getKey())) {
                dire(j, Component.translatable("message.spacecraft.construction.cannot_place"));
                return;
            }
        PlayerComponentSource source = new PlayerComponentSource(j);
        if (!source.infinite()) {
            // Une pièce se pose entière ou pas du tout : la première plaque de chaque case doit être dans l'inventaire.
            Map<Item, Integer> il = premieres(cases);
            for (Map.Entry<Item, Integer> e : il.entrySet()) if (source.count(e.getKey()) < e.getValue()) {
                dire(j, Component.translatable("message.sc_resizer.missing", e.getValue(), Component.translatable(e.getKey().getDescriptionId()), source.count(e.getKey())));
                return;
            }
        }
        // Vaisseau et inventaire s'écrivent ensemble si le joueur part juste après.
        if (vaisseau != null) ShipSaves.touchedBy(j, vaisseau);
        try {
            for (Map.Entry<BlockPos, BlockState> c : cases.entrySet()) {
                ConstructionService.PlaceResult r = ConstructionService.placeFrame(grille, c.getKey(), c.getValue(), source, j, outil);
                if (r.refused() != null) {
                    dire(j, r.refused());
                    return;
                }
                muet |= r.placed();
            }
        } finally {
            muet = false;
        }
    }

    private static void dire(ServerPlayer j, Component texte) {
        j.sendOverlayMessage(texte);
    }

    /** Première unité à fournir par case, comme le demande la pose de SpaceCraft ; le reste vient à la soudure. */
    public static Map<Item, Integer> premieres(Map<BlockPos, BlockState> cases) {
        Map<Item, Integer> il = new HashMap<>();
        for (BlockState s : cases.values()) il.merge(ConstructionDefinitions.get(s).unit(0), 1, Integer::sum);
        return il;
    }

    /** Une case au moins à portée de main, mesurée comme SpaceCraft. */
    private static boolean aPortee(ServerPlayer j, ShipEntity vaisseau, Map<BlockPos, BlockState> cases, double tic) {
        for (BlockPos p : cases.keySet())
            if (vaisseau == null ? j.isWithinBlockInteractionRange(p, 1) : ShipInteractionService.isWithinReach(j, vaisseau, p, tic)) return true;
        return false;
    }

    /** Au moins une case touche un bloc déjà posé : rien ne se construit dans le vide. */
    private static boolean appuyee(Level monde, ShipEntity vaisseau, Map<BlockPos, BlockState> cases) {
        for (BlockPos p : cases.keySet()) for (Direction d : Direction.values()) {
            BlockPos q = p.relative(d);
            if (!cases.containsKey(q) && !(vaisseau == null ? monde.getBlockState(q) : vaisseau.getBlockState(q)).canBeReplaced()) return true;
        }
        return false;
    }

    private static boolean permis(ServerPlayer j, GridContext grille, BlockPos p) {
        Vec3 centre = grille.toWorld(Vec3.atCenterOf(p));
        BlockPos monde = BlockPos.containing(centre);
        return j.level().mayInteract(j, monde) && ShipProtection.allowUseAt(j, j.level(), InteractionHand.MAIN_HAND, new BlockHitResult(centre, Direction.UP, monde, false));
    }

    /** Case libre pour cet état : ni bloc, ni joueur, dans les limites du monde. Le client pose la même question pour l'aperçu. */
    public static boolean libre(Level monde, ShipEntity vaisseau, Player j, BlockPos p, BlockState s) {
        if (vaisseau != null) return vaisseau.getBlockState(p).canBeReplaced() && !ShipOccupancy.blocksPlayer(vaisseau, p, s);
        return !monde.isOutsideBuildHeight(p) && monde.getBlockState(p).canBeReplaced() && ConstructionToolItem.canPlaceInWorld(monde, j, p, s);
    }
}
