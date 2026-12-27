package fr.scaddons.utilities;
import com.spacecraft.content.block.SEBlock;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.conveyor.*;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Bouche : tire doucement les objets au sol vers elle, les range par les convoyeurs. Jamais les joueurs ni les vaisseaux. */
public class BoucheEntite extends SEBlockEntity {
    private static final double AVALE = 1.3; private boolean active; private long plein, tire = -100, prochain; private final Envois.Aspect aspect = new Envois.Aspect();
    public BoucheEntite(BlockPos p, BlockState s) { super(Utilities.T_BOUCHE, p, s); }
    /** 0 fermée, 1 attend, 2 aspire, 3 soute pleine. */
    int etat(long t) { return !active ? 0 : t < plein ? 3 : t - tire < 40 ? 2 : 1; }
    public boolean active() { return active; }
    @Override public void serverTick(GridContext c) { aspirer(c); aspect.maj(c, gridPos(), active ? 0 : 1); }
    private void aspirer(GridContext c) {
        Level l = c.level(); long t = l.getGameTime(); if (t < prochain && prochain - t <= 12 || (t + gridPos().hashCode()) % 4 != 0) return; prochain = t + 12;      // rien à aspirer : trois fois par seconde environ ; dès qu'un objet est là : tous les 4 ticks
        active = false; ConveyorNetwork n = c.grid().conveyorNetwork(gridPos()); if (n == null) return;
        AspirateurEntite a = null; for (ConveyorEndpoint e : n.endpoints()) if (e instanceof AspirateurEntite x) { x.voir(this, l.getGameTime()); if (a == null && x.marche()) a = x; }
        if (a == null || !isFunctional() || !isEnabled()) return; active = true; if (l.getGameTime() < plein) return;
        Vec3 devant = Vec3.atLowerCornerOf(SEBlock.facing(getBlockState()).getUnitVec3i()), bouche = c.toWorld(Vec3.atCenterOf(gridPos()).add(devant.scale(.6))), sens = c.toWorldDir(devant); int r = a.portee(); AspirateurEntite central = a;
        List<ItemEntity> objets = l.getEntitiesOfClass(ItemEntity.class, new AABB(bouche, bouche).inflate(r), e -> e.isAlive() && !e.hasPickUpDelay() && central.veut(e.getItem()));
        if (!objets.isEmpty()) prochain = t + 4;
        for (ItemEntity e : objets) {
            Vec3 o = e.position().add(0, e.getBbHeight() / 2, 0), v = bouche.subtract(o); double d = v.length();
            if (d > r || v.dot(sens) > .8) continue;                                     // derrière la grille
            if (d > AVALE) { if (l.clip(new ClipContext(o, bouche, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e)).getType() == HitResult.Type.MISS) { double f = .10 + .22 * (1 - d / r); e.setDeltaMovement(e.getDeltaMovement().scale(.6).add(v.scale(f / d))); e.needsSync = true; } tire = l.getGameTime(); continue; }
            ItemStack s = e.getItem(), reste = n.push(s, null, central);
            if (reste.getCount() == s.getCount()) { plein = l.getGameTime() + 40; continue; }          // soute pleine : on souffle deux secondes
            tire = l.getGameTime(); central.compter(s.getCount() - reste.getCount(), tire); if (reste.isEmpty()) e.discard(); else e.setItem(reste);
        }
    }
}
