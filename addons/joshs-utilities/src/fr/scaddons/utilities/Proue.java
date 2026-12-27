package fr.scaddons.utilities;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.block.ship.ControlSeat;
import com.spacecraft.ship.storage.ShipBlockStorage;
import net.minecraft.core.*;
import net.minecraft.world.level.block.state.BlockState;

/** Où est l'avant d'un vaisseau : là où regarde son premier poste de pilotage ; sans poste, son plus grand axe. */
public record Proue(Direction avant, Direction haut) {
    public static final String[] COTES = {"proue", "poupe", "tribord", "babord", "dessus", "dessous"};
    public static Proue de(ShipBlockStorage v) {
        Direction[] d = {null}; v.forEachBlock((x, y, z, s) -> { if (d[0] == null && s.getBlock() instanceof ControlSeat) { Direction f = SEBlock.facing(s); if (f.getAxis() != Direction.Axis.Y) d[0] = f; } });
        if (d[0] == null) { var b = v.bounds(); d[0] = b != null && b.getXSpan() > b.getZSpan() ? Direction.EAST : Direction.NORTH; } return new Proue(d[0], Direction.UP);
    }
    /** Le côté touché, numéro dans COTES. */
    public int cote(ShipBlockStorage v, BlockPos p) {
        var b = v.bounds(); if (b == null) return 0; Direction droite = avant.getClockWise(); int mieux = 0; double max = -1e9; Direction[] d = {avant, avant.getOpposite(), droite, droite.getOpposite(), haut, haut.getOpposite()};
        for (int i = 0; i < 6; i++) { Direction.Axis a = d[i].getAxis(); double bas = a.choose(b.minX(), b.minY(), b.minZ()), haut = a.choose(b.maxX(), b.maxY(), b.maxZ()), demi = (haut - bas + 1) / 2, q = (p.get(a) - (bas + haut) / 2) * d[i].getAxisDirection().getStep() / demi; if (q > max) { max = q; mieux = i; } }
        return mieux;
    }
}
