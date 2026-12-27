package fr.scaddons.utilities;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.power.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Base des machines : la demande d'un tick est servie au suivant, comme chez SpaceCraft. */
public abstract class ModuleEntite extends SEBlockEntity implements PowerConsumer, MenuProvider {
    private final SuppliedPower courant = new SuppliedPower(); protected double demande; private final Envois.Aspect aspect = new Envois.Aspect();
    protected ModuleEntite(BlockEntityType<?> t, BlockPos p, BlockState s) { super(t, p, s); }
    /** Part de la demande servie, 0 à 1. */
    protected final double servi() { return demande > 1e-6 && level != null ? courant.get(level.getGameTime()) : 0; }
    @Override public final void serverTick(GridContext c) { if (isFunctional() && isEnabled() && permis()) travailler(c); else { demande = 0; arreter(c); } aspect.maj(c, gridPos(), aspect(c)); }
    protected abstract ModuleMenu.Sorte sorte();
    /** Vrai : l'écran s'ouvre à tous, et la machine vérifie elle-même chaque geste. */
    protected boolean ouvert() { return false; }
    /** Ce que l'écran affiche, relu quatre fois par seconde tant qu'il est ouvert. */
    protected abstract void infos(CompoundTag t, ServerPlayer j);
    /** Un geste dans l'écran ; le menu a déjà vérifié la distance et le droit d'accès. */
    protected abstract void geste(ServerPlayer j, int quoi, int a, ItemStack objet, ModuleMenu m);
    @Override public Component getDisplayName() { return terminalName(); }
    @Override public ModuleMenu createMenu(int id, Inventory inv, Player j) { return new ModuleMenu(sorte(), id, inv, this); }
    /** Ce que la machine consomme vraiment, en MW ; et pourquoi elle ne marche pas : 0 rien, 1 arrêtée, 2 abîmée, 3 coupée par le serveur, 4 sans courant. */
    protected final double recu() { return demande * servi(); }
    protected final int panne() { return !permis() ? 3 : !isFunctional() ? 2 : !isEnabled() ? 1 : demande > 0 && servi() < .5 ? 4 : 0; }
    /** Lequel de ses modèles la machine montre, 0 = en marche. */
    protected abstract int aspect(GridContext c);
    protected final boolean marche(GridContext c) { return isWorking() && permis() && servi() >= .5; }
    /** Le réglage du serveur laisse-t-il marcher ce module ? */
    protected abstract boolean permis();
    protected abstract void travailler(GridContext c);
    protected void arreter(GridContext c) { }
    @Override public PowerPriority priority() { return PowerPriority.UTILITY; }
    @Override public double demand() { return isWorking() ? demande : 0; }
    @Override public double maxDemand() { return demande; }
    @Override public void onPowerSupplied(double s) { if (level != null) courant.set(s, level.getGameTime()); }
}
