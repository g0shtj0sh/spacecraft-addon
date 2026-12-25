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
    private @Nullable Examen examen;
    private List<Etat2Payload.Vaisseau> vaisseaux = List.of();
    private int attenteVaisseaux;
    /** Côté client : dernier état reçu. */
    public @Nullable EtatPayload etat;
    /** Côté client : null si le serveur a une version d'avant la 0.3.0. */
    public @Nullable Etat2Payload etat2;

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
        Lot station = this.station.dispo(j, false);
        if (ServerPlayNetworking.canSend(j, EtatPayload.TYPE)) ServerPlayNetworking.send(j, etat(j, station));
        if (ServerPlayNetworking.canSend(j, Etat2Payload.TYPE)) ServerPlayNetworking.send(j, etat2(j, station));
    }

    private static Lot somme(Lot a, Lot b) {
        Lot l = a.copie();
        l.ajouter(b);
        return l;
    }

    /** achat : ce qu'il y a dans la station pour une amélioration, sans les dépôts, qui sont pour le plan. */
    private Etat2Payload etat2(ServerPlayer j, Lot achat) {
        StationBlockEntity s = station;
        Lot dispo = somme(achat, StationBlockEntity.inventaire(j));
        List<Etat2Payload.Module> modules = Regles.MODULES.stream()
            .map(m -> new Etat2Payload.Module(m, s.installe(m) ? List.of() : EtatPayload.Ligne.de(Lot.de(Regles.prixModule(m)), dispo, achat))).toList();
        return new Etat2Payload(containerId, s.charge() < 0 ? -1 : (int) Math.ceil(1000 * s.charge()), s.vite(), Tubes.relies(s, j).size(), modules, s.deposants(),
            s.aDeposer(j, somme(achat, s.depose())).total(), vaisseaux(j), Optional.ofNullable(examen).map(e -> new Etat2Payload.Examine(e.vaisseau(), e.nom(), e.recycle(), e.source().ordinal(), e.refNom(),
                e.releve() == null ? 0 : e.releve().manquants(), e.releve() == null ? 0 : e.releve().abimes(), e.releve() == null ? 0 : e.releve().modifies(), e.releve() == null ? 0 : e.releve().ajoutes(),
                e.releve() == null ? 0 : e.releve().isoles(), e.blocs(), e.marque(), EtatPayload.Ligne.de(e.lot(), dispo, achat), Optional.ofNullable(e.refus()))),
            Optional.ofNullable(s.mission()).map(m -> new Etat2Payload.EnCours(m.recycle(), m.nom)));
    }

    /** Relu toutes les 2 s, ou tout de suite après un geste sur un vaisseau. */
    private List<Etat2Payload.Vaisseau> vaisseaux(ServerPlayer j) {
        if (!station.installe(Regles.REPARATION) && !station.installe(Regles.RECYCLAGE)) return vaisseaux = List.of();
        int t = j.level().getServer().getTickCount();
        if (t < attenteVaisseaux) return vaisseaux;
        attenteVaisseaux = t + 40;
        return vaisseaux = station.vaisseauxDe(j).stream().limit(12).map(v -> new Etat2Payload.Vaisseau(v.getUUID(), Examen.nom(v), v.getStorage().blockCount(), (int) station.distance(v), aRefaire(v))).toList();
    }

    private static int aRefaire(com.spacecraft.ship.ShipEntity v) {
        Reference r = Memoire.de(v);
        return r == null || r.plan() == null || v.gridContext() == null ? -1 : Releve.de(v, v.gridContext(), Chantier.abord(r.plan(), r.transform())).aFaire();
    }

    // ================= réparer, recycler =================
    void examiner(ServerPlayer j, java.util.UUID vaisseau, long quoi) {
        examen = station.examiner(j, vaisseau, quoi == Action2Payload.RECYCLER, quoi == Action2Payload.REPARER_PLAN);
        dire(null);
    }

    /** Rien ne part sans l'examen que ce joueur a sous les yeux. */
    void lancer(ServerPlayer j, java.util.UUID vaisseau, long marque) {
        if (examen == null || examen.refus() != null || !examen.vaisseau().equals(vaisseau) || examen.marque() != marque) return;
        Component non = station.lancer(j, examen);
        examen = non == null ? null : station.examiner(j, vaisseau, examen.recycle(), examen.source() == Examen.Source.PLAN);
        attenteVaisseaux = 0;
        dire(non);
    }

    void memoriser(ServerPlayer j, java.util.UUID vaisseau) {
        examen = null;
        attenteVaisseaux = 0;
        dire(station.memoriser(j, vaisseau));
    }

    void oublierExamen() {
        examen = null;
        attente = 0;
    }

    private EtatPayload etat(ServerPlayer j, Lot achat) {
        StationBlockEntity s = station;
        Chantier c = s.chantier();
        Lot sac = StationBlockEntity.inventaire(j), station = somme(achat, s.depose()), dispo = somme(station, sac), dispoAchat = somme(achat, sac), cout = c == null ? new Lot() : s.actif() ? s.sequestre() : c.cout();
        Lot rendu = s.aRendre(j);
        Optional<EtatPayload.Plan> plan = Optional.empty();
        if (s.plan() != null) {
            Vec3i t = Chantier.taille(s.plan(), s.quarts());
            plan = Optional.of(new EtatPayload.Plan(s.plan().id(), s.plan().name(), s.plan().blockCount(), t, s.quarts(), s.decalage()));
        }
        return new EtatPayload(containerId, s.phase(), Optional.ofNullable(message != null ? message : s.raison()), s.equipe(), s.coffres(), plan,
            s.faits(), s.total(), EtatPayload.Ligne.de(cout, dispo, station),
            s.robots() >= Regles.ROBOTS_MAX ? List.of() : EtatPayload.Ligne.de(Lot.de(Regles.prixRobot(s.robots() + 1)), dispoAchat, achat),
            s.coffres() >= Regles.COFFRES_MAX ? List.of() : EtatPayload.Ligne.de(Lot.de(Regles.prixCoffre(s.coffres() + 1)), dispoAchat, achat),
            EtatPayload.Ligne.de(rendu, rendu, rendu), s.attente(achat));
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
