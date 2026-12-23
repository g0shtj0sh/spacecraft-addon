package fr.scaddons.robotprinter;

import com.spacecraft.content.menu.SEMenu;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Le menu ouvert : pas de cases d'objets, il envoie l'état de la station au joueur. */
public class StationMenu extends SEMenu {
    private static final int INTERVALLE = 10, MESSAGE = 80;
    private final @Nullable StationBlockEntity station;
    private final Player joueur;
    private int attente, versionVue = -1, finMessage;
    private @Nullable Component message;
    /** Côté client : dernier état reçu. */
    public @Nullable EtatPayload etat;

    public StationMenu(int id, Inventory inventaire) {
        this(id, inventaire, null);
    }

    StationMenu(int id, Inventory inventaire, @Nullable StationBlockEntity station) {
        super(RobotPrinterMod.MENU, id, inventaire, station);
        this.station = station;
        this.joueur = inventaire.player;
    }

    @Nullable StationBlockEntity station() {
        return station;
    }

    @Override
    public ItemStack quickMoveStack(Player joueur, int case_) {
        return ItemStack.EMPTY;
    }

    /** Montre un refus quelques secondes, à la place de la raison de la station. */
    void dire(@Nullable Component refus) {
        message = refus;
        finMessage = MESSAGE;
        attente = 0;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (station == null || !(joueur instanceof ServerPlayer j)) return;
        if (message != null && --finMessage <= 0) message = null;
        if (--attente > 0 && versionVue == station.version) return;
        attente = INTERVALLE;
        versionVue = station.version;
        if (ServerPlayNetworking.canSend(j, EtatPayload.TYPE)) ServerPlayNetworking.send(j, etat(j));
    }

    EtatPayload etat(ServerPlayer j) {
        StationBlockEntity s = station;
        Chantier c = s.chantier();
        Lot dispo = s.dispo(j).lot(), station = s.dispo(null).lot(), cout = c == null ? new Lot() : s.actif() ? s.sequestre() : c.cout();
        Optional<EtatPayload.Plan> plan = Optional.empty();
        if (s.plan() != null) {
            Vec3i t = Chantier.taille(s.plan(), s.quarts());
            plan = Optional.of(new EtatPayload.Plan(s.plan().id(), s.plan().name(), s.plan().blockCount(), t, s.quarts(), s.decalage()));
        }
        return new EtatPayload(containerId, s.phase(), Optional.ofNullable(message != null ? message : s.raison()), s.equipe(), s.coffres(), plan,
            s.faits(), c == null ? 0 : c.unites.size(), EtatPayload.Ligne.de(cout, dispo, station),
            s.robots() >= Regles.ROBOTS_MAX ? List.of() : EtatPayload.Ligne.de(Lot.de(Regles.prixRobot(s.robots() + 1)), dispo, station),
            s.coffres() >= Regles.COFFRES_MAX ? List.of() : EtatPayload.Ligne.de(Lot.de(Regles.prixCoffre(s.coffres() + 1)), dispo, station),
            EtatPayload.Ligne.de(s.reserve(), s.reserve(), s.reserve()), s.attente(station));
    }

    void ouvrirCoffre(ServerPlayer j, int numero) {
        if (station == null || numero < 0 || numero >= station.coffres()) return;
        Container coffre = new Coffre(station, numero);
        j.openMenu(new SimpleMenuProvider((id, inv, p) -> ChestMenu.sixRows(id, inv, coffre), Component.translatable("gui.sc_robot_printer.coffre", numero + 1)));
    }

    /** Une tranche de 54 cases du coffre de la station. */
    private record Coffre(StationBlockEntity station, int numero) implements Container {
        private int vraie(int i) { return numero * Regles.CASES_PAR_COFFRE + i; }
        @Override public int getContainerSize() { return Regles.CASES_PAR_COFFRE; }
        @Override public boolean isEmpty() {
            for (int i = 0; i < getContainerSize(); i++) if (!getItem(i).isEmpty()) return false;
            return true;
        }
        @Override public ItemStack getItem(int i) { return station.getItem(vraie(i)); }
        @Override public ItemStack removeItem(int i, int n) { return station.removeItem(vraie(i), n); }
        @Override public ItemStack removeItemNoUpdate(int i) { return station.removeItemNoUpdate(vraie(i)); }
        @Override public void setItem(int i, ItemStack s) { station.setItem(vraie(i), s); }
        @Override public void setChanged() { station.setChanged(); }
        @Override public boolean stillValid(Player p) {
            return !station.isRemoved() && numero < station.coffres() && p instanceof ServerPlayer j && station.peutServir(j);
        }
        @Override public boolean canPlaceItem(int i, ItemStack s) { return numero < station.coffres(); }
        @Override public void clearContent() { for (int i = 0; i < getContainerSize(); i++) setItem(i, ItemStack.EMPTY); }
    }
}
