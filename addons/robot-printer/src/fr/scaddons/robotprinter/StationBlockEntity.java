package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.spacecraft.access.AccessRules;
import com.spacecraft.blueprint.BlueprintAccess;
import com.spacecraft.blueprint.BlueprintCapture;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintResolver;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.blueprint.GridCells;
import com.spacecraft.blueprint.ProjectedPlan;
import com.spacecraft.blueprint.ProjectionLayers;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.blueprint.ProjectorIndex;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.SEContainerBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.gps.GpsNames;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.ItemSink;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.grid.GridMembership;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.ComponentSource;
import com.spacecraft.grid.construction.ConstructionAccess;
import com.spacecraft.grid.construction.ConstructionRules;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.PlayerComponentSource;
import com.spacecraft.grid.power.PowerConsumer;
import com.spacecraft.grid.power.PowerNetwork;
import com.spacecraft.grid.power.PowerPriority;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.logic.GridAgent;
import com.spacecraft.registry.ModBlocks;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipSaves;
import com.spacecraft.ship.ShipSettings;
import com.spacecraft.ship.assembly.ShipAssembler;
import com.spacecraft.ship.assembly.ShipOperationResult;
import com.spacecraft.ship.interact.ShipProtection;
import com.spacecraft.ship.limit.ShipLimits;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Collections;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * La station. Le serveur décide de tout.
 *
 * Matériaux : au clic sur Print, tous les composants passent dans « sequestre ». Chaque bloc est posé en cadre puis soudé par les services de
 * SpaceCraft, qui prennent les composants un par un dans le séquestre : à tout moment, séquestre + composants montés dans le monde = ce qui a été pris.
 * Rien n'est compté à part : l'avancement se relit toujours dans le monde (arrêt du serveur, bloc retiré par quelqu'un, etc.).
 */
public class StationBlockEntity extends SEContainerBlockEntity implements PowerConsumer {
    private static final Set<StationBlockEntity> CHANTIERS = Collections.newSetFromMap(new WeakHashMap<>());
    /** Vaisseaux en travaux depuis le démarrage du serveur, même quand leur station est déchargée. */
    static final Map<UUID, GlobalPos> ENGAGES = new HashMap<>();
    private static final int RIEN = -1;
    private static final int RELANCE = 20, RONDE = 60;
    private static final int FORMAT = 1;
    private static final String COFFRES = "coffres";
    private static final Codec<Map<String, Integer>> NIVEAUX = Codec.unboundedMap(Codec.STRING, Codec.INT);

    // ---- enregistré ----
    /** Niveaux par nom : « coffres », puis batterie, réparation, recyclage… Un nom inconnu (addon plus récent) est gardé tel quel. */
    private final Map<String, Integer> ameliorations = new TreeMap<>();
    /** Dans l'ordre des socles. */
    private final List<Robot> robots = new ArrayList<>();
    private final Lot reserve = new Lot();
    /** Matériaux posés d'avance par des joueurs, et ce qui leur revient : à eux seuls. */
    private final List<Apport> depots = new ArrayList<>();
    /** Chantier en cours : qui a mis quoi de sa poche. Vide pour un chantier d'avant la 0.3.0 : tout va alors à la réserve, comme avant. */
    private final List<Apport> apports = new ArrayList<>();
    /** Charge de la batterie, en MWh. */
    private double charge;
    private @Nullable BlueprintData plan;
    private byte @Nullable [] planOctets;
    private @Nullable UUID planDe;
    private int quarts;
    private BlockPos decalage = BlockPos.ZERO;
    private boolean actif, creatif, refuse;
    private @Nullable UUID proprio;
    private String proprioNom = "";
    private @Nullable Identifier dimension;
    private BlockPos min = BlockPos.ZERO;
    private Lot sequestre = new Lot(), manque = new Lot();
    /** Impression : composants en trop, parce qu'un joueur a posé ou soudé lui-même. Rendus à la fin. */
    private Lot surplus = new Lot();
    /** Chantier lancé en créatif : ce qu'un joueur en survie a payé pour le reprendre, seul rendu à la fin. */
    private Lot paye = new Lot();
    private @Nullable UUID session;
    private final List<Suivant> file = new ArrayList<>();
    /** Vrai : le plan vient de la file et part tout seul dès que c'est possible, au nom de « par ». */
    private boolean suite;
    private @Nullable UUID par;
    private String parNom = "";
    /** Le plan montré vient d'être imprimé : un plan ajouté à la file prend sa place. */
    private boolean imprime;
    /** Réparation ou recyclage en cours ; le plan montré n'y est pour rien et reste en place. */
    private @Nullable Mission mission;
    /** Vaisseaux entièrement recyclés : si un arrêt brutal en fait revenir un, ses matériaux ont déjà été rendus. */
    private final Map<UUID, UUID> effaces = new java.util.LinkedHashMap<>();

    // ---- déduit ----
    private @Nullable Chantier chantier;
    private @Nullable Component raison, impossible;
    private boolean lu, recompter, hologramme;
    private boolean[] faits = new boolean[0];
    private int nbFaits, tete;
    private long[] pasAvant = new long[0];
    private int[] cible = new int[0], vol = new int[0];
    private Phase phase = Phase.VIDE;
    private long finJusqua, prochainEssai, dernierProgres, prochaineRonde;
    /** Le pire refus depuis le dernier progrès : c'est lui qu'on affiche si plus rien n'avance. */
    private @Nullable Geste echec;
    private boolean vueChangee;
    private final Hologramme projecteur = new Hologramme(this);
    int version;
    /** Le plan, reconnu à son contenu : un dépôt ne sert qu'au plan pour lequel il a été fait. */
    private @Nullable UUID planCle;
    private double demande;
    private final Set<BlockEntity> touches = new HashSet<>();
    /** La session qui a enregistré « effaces » a planté : ces vaisseaux n'ont plus le droit d'exister. */
    private boolean revenants;
    private long chargeeA = -1;
    // ---- vu par le client ----
    private List<Robot> vueRobots = List.of();
    private long[] vueCibles = new long[0];
    private Map<String, Integer> vueAmeliorations = Map.of();
    private Phase vuePhase = Phase.VIDE;
    private int vueVaisseau = -1;
    /** Dernier tick où le vaisseau en travaux ne bougeait pas. */
    private long calme;
    /** Le vaisseau en travaux était chargé au dernier tick. */
    private boolean la;

    public StationBlockEntity(BlockPos pos, BlockState state) {
        super(RobotPrinterMod.STATION_ENTITE, pos, state, Regles.COFFRES_MAX * Regles.CASES_PAR_COFFRE);
    }

    // ================= état =================
    public int robots() { return robots.size(); }
    public List<Robot> equipe() { return List.copyOf(robots); }
    public int coffres() { return Math.clamp(ameliorations.getOrDefault(COFFRES, 0), 0, Regles.COFFRES_MAX); }
    public Lot reserve() { return reserve; }
    public Lot sequestre() { return sequestre; }
    public @Nullable BlueprintData plan() { return plan; }
    public int quarts() { return quarts; }
    public BlockPos decalage() { return decalage; }
    public boolean actif() { return actif; }
    public boolean creatif() { return creatif; }
    public Phase phase() { return phase; }
    public @Nullable Component raison() { return raison; }
    public int faits() { return mission != null && mission.recycle() ? mission.demontage == null ? 0 : Math.max(0, mission.total - mission.demontage.restants) : nbFaits; }
    public boolean montreHologramme() { return plan != null && mission == null && (actif || hologramme); }
    @Nullable Mission mission() { return mission; }
    /** Ce qui est déjà démonté du vaisseau en cours de recyclage ; rendu au joueur à la fin ou s'il annule. */
    public Lot recolte() { return mission == null ? new Lot() : mission.recolte; }

    /** Blocs du travail en cours. */
    public int total() {
        if (mission != null) return mission.total;
        Chantier c = chantier();
        return c == null ? 0 : c.unites.size();
    }

    private int bras() {
        return robots() > 0 ? robots() : Regles.IMPRIME_SANS_ROBOT ? 1 : 0;
    }

    private double vitesse() {
        return (robots() > 0 ? Regles.VITESSE_ROBOT : Regles.VITESSE_SANS_ROBOT) * (vite() ? Regles.BATTERIE_VITESSE : 1);
    }

    public boolean installe(String module) { return ameliorations.getOrDefault(module, 0) > 0; }
    public double charge() { return installe(Regles.BATTERIE) ? charge / Regles.BATTERIE_CAPACITE : -1; }
    /** La batterie donne un coup de pouce, jamais plus : vide, la station travaille à sa vitesse d'avant. */
    public boolean vite() { return installe(Regles.BATTERIE) && charge > 0; }

    // ================= batterie : un appareil de la grille, servi après tous les autres =================
    @Override
    public PowerPriority priority() { return PowerPriority.CHARGING; }

    @Override
    public double demand() {
        demande = !isWorking() || !installe(Regles.BATTERIE) ? 0 : Math.min(Regles.BATTERIE_CHARGE, Math.max(0, Regles.BATTERIE_CAPACITE - charge) / PowerNetwork.TICK_HOURS);
        return demande;
    }

    @Override
    public double maxDemand() { return installe(Regles.BATTERIE) ? Regles.BATTERIE_CHARGE : 0; }

    @Override
    public void onPowerSupplied(double satisfaction) {
        double recu = demande * Math.clamp(satisfaction, 0, 1) * PowerNetwork.TICK_HOURS;
        demande = 0;
        if (recu <= 0) return;
        charge = Math.min(Regles.BATTERIE_CAPACITE, charge + recu);
        if (level != null && (charge >= Regles.BATTERIE_CAPACITE || level.getGameTime() % 100 == 0)) setChanged();
    }

    /** Lue une fois, relue quand le plan, le décalage ou le sens change. null = plan absent ou impossible (la raison est dans raison()). */
    public @Nullable Chantier chantier() {
        if (lu || level == null || plan == null && mission == null) return chantier;
        BlockPos m = mission != null ? BlockPos.ZERO : actif ? min : place();
        if (m == null) return null;
        lu = true;
        chantier = null;
        if (mission != null) {
            chantier = mission.chantier();
            if (chantier == null && !mission.recycle()) raison = impossible = texte("refus.illisible");
        } else switch (Chantier.lire(plan, quarts, m)) {
            case Chantier.Bon b -> chantier = b.chantier();
            case Chantier.Impossible i -> raison = impossible = i.raison();
        }
        int n = chantier == null ? 0 : chantier.unites.size();
        faits = new boolean[n];
        pasAvant = new long[n];
        nbFaits = tete = 0;
        cible = new int[0];
        return chantier;
    }

    /** Coin du vaisseau devant la façade ; null si la station est couchée ou sur un vaisseau. */
    private @Nullable BlockPos place() {
        Direction d = getBlockState().getBlock() instanceof StationBlock ? StationBlock.devant(getBlockState()) : null;
        if (d == null || isHosted() || plan == null) return null;
        return BlueprintPrinter.minInFront(gridPos(), d, Chantier.taille(plan, quarts), Regles.ECART).offset(decalage);
    }

    private void change() {
        version++;
        setChanged();
    }

    private void relire() {
        lu = false;
        chantier = null;
        raison = impossible = null;
        prochainEssai = 0;
        change();
    }

    // ================= gestes du joueur =================
    private static Component texte(String cle, Object... args) {
        return Component.translatable("gui.sc_robot_printer." + cle, args);
    }

    /** « de » : le joueur qui a envoyé le fichier, ou null pour un plan tiré d'un objet. */
    public @Nullable Component choisir(@Nullable BlueprintData nouveau, @Nullable UUID de) {
        if (actif) return texte("refus.en_cours");
        if (nouveau == null) {
            suite = false;
            if (!file.isEmpty()) {
                prendreLeSuivant();
                hologramme = true;
                return null;
            }
            finJusqua = 0;
            plan = null;
            planOctets = null;
            planCle = null;
            planDe = null;
            relire();
            return null;
        }
        if (!BlueprintResolver.usable(nouveau)) return texte("refus.trop_gros", nouveau.blockCount());
        byte[] octets;
        try {
            octets = BlueprintFiles.encodeTransfer(nouveau);
        } catch (IOException | RuntimeException e) {
            return texte("refus.illisible");
        }
        if (suite && plan != null && par != null) {      // le plan de la file qui attendait son tour y retourne, en tête
            if (file.size() >= Regles.FILE_MAX) return texte("refus.file_pleine");
            file.addFirst(new Suivant(plan, planOctets, planDe, par, parNom));
        }
        finJusqua = 0;         // un nouveau choix efface le « Fini » affiché 10 s
        suite = false;
        poserPlan(nouveau, octets, de);
        hologramme = true;
        return null;
    }

    private void poserPlan(BlueprintData nouveau, byte[] octets, @Nullable UUID de) {
        plan = nouveau;
        planOctets = octets;
        planCle = UUID.nameUUIDFromBytes(octets);
        planDe = de;
        imprime = false;
        decalage = BlockPos.ZERO;
        Direction d = StationBlock.devant(getBlockState());
        quarts = d == null ? 0 : Chantier.quartsParDefaut(nouveau, d);
        relire();
    }

    // ================= file d'attente =================
    public List<String> fileNoms() { return file.stream().map(s -> s.plan.name()).toList(); }
    public List<Integer> fileMarques() { return file.stream().map(Suivant::marque).toList(); }
    public boolean suite() { return suite; }

    /** Aucun matériau n'est pris ici : ils le sont quand le tour du plan arrive. */
    public @Nullable Component ajouterALaFile(BlueprintData nouveau, @Nullable UUID de, ServerPlayer joueur) {
        if (plan == null || imprime && !actif && !suite && file.isEmpty()) return choisir(nouveau, de);
        if (!BlueprintResolver.usable(nouveau)) return texte("refus.trop_gros", nouveau.blockCount());
        byte[] octets;
        try {
            octets = BlueprintFiles.encodeTransfer(nouveau);
        } catch (IOException | RuntimeException e) {
            return texte("refus.illisible");
        }
        long poids = octets.length;
        for (Suivant s : file) poids += s.octets.length;
        if (file.size() >= Regles.FILE_MAX || poids > Regles.FILE_OCTETS_MAX) return texte("refus.file_pleine");
        file.add(new Suivant(nouveau, octets, de, joueur.getUUID(), joueur.getScoreboardName()));
        change();
        return null;
    }

    private boolean vise(int numero, int marque) {
        return numero >= 0 && numero < file.size() && file.get(numero).marque() == marque;
    }

    public void retirerDeLaFile(int numero, int marque) {
        if (!vise(numero, marque)) return;
        file.remove(numero);
        change();
    }

    public void monterDansLaFile(int numero, int marque) {
        if (numero < 1 || !vise(numero, marque)) return;
        Collections.swap(file, numero, numero - 1);
        change();
    }

    List<EtatPayload.Attente> attente(Lot dispo) {
        List<EtatPayload.Attente> l = new ArrayList<>();
        for (Suivant s : file) {
            Lot cout = s.cout();
            l.add(new EtatPayload.Attente(s.plan.name(), s.plan.blockCount(), s.parNom, cout == null ? -1 : cout.moins(dispo).compte().size(), s.marque()));
        }
        return l;
    }

    private void prendreLeSuivant() {
        Suivant s = file.removeFirst();
        par = s.par;
        parNom = s.parNom;
        poserPlan(s.plan, s.octets, s.de);
    }

    /** Le plan de la file part au nom de celui qui l'a ajouté, s'il est là, et ne se paie qu'avec ce qu'il y a dans la station. null = parti. */
    private @Nullable Component essayerLaSuite(ServerLevel monde) {
        if (bras() == 0) return texte("refus.sans_robot");
        ServerPlayer joueur = par == null ? null : monde.getServer().getPlayerList().getPlayer(par);
        if (joueur == null || joueur.level() != monde || joueur.isSpectator()) return texte("refus.suite_absent", parNom);
        if (!AccessRules.mayAccess(joueur, AccessRules.ownerOf(this), AccessRules.ownerNameOf(this))) return texte("refus.suite_droits", parNom);
        return lancer(joueur, true);
    }

    public void deplacer(int x, int y, int z) {
        int m = Regles.DECALAGE_MAX;
        BlockPos d = new BlockPos(Math.clamp(x, -m, m), Math.clamp(y, -m, m), Math.clamp(z, -m, m));
        if (actif || plan == null || d.equals(decalage)) return;
        suite = false;      // le joueur reprend la main : rien ne part pendant qu'il cherche la place
        decalage = d;
        hologramme = true;
        relire();
    }

    public void tourner(int q) {
        if (actif || plan == null || Math.floorMod(q, 4) == quarts) return;
        suite = false;
        quarts = Math.floorMod(q, 4);
        hologramme = true;
        relire();
    }

    public @Nullable Component imprimer(ServerPlayer joueur) {
        if (actif) return texte("refus.en_cours");
        if (plan == null) return texte("refus.sans_plan");
        if (bras() == 0) return texte("refus.sans_robot");
        relire();
        return lancer(joueur, false);
    }

    /** suite : plan de la file. Le joueur peut être loin, et rien n'est pris dans son inventaire sans qu'il ait cliqué. */
    private @Nullable Component lancer(ServerPlayer joueur, boolean suite) {
        Component non = refusPlace();
        Chantier c = chantier;
        if (non == null && c != null) non = refusJoueur(joueur, c, !suite);
        if (non != null || c == null) {
            raison = non;
            return non == null ? texte("refus.illisible") : non;
        }
        boolean gratuit = joueur.hasInfiniteMaterials();
        Lot cout = c.cout();
        apports.clear();
        if (!gratuit && !prendre(suite ? null : joueur, joueur, cout, apports)) return suite ? texte("refus.suite_materiaux", new Dispo(dispo(joueur, true)).manque(cout)) : texte("refus.materiaux", dispo(joueur).manque(cout));
        actif = true;
        this.suite = false;
        raison = null;
        creatif = gratuit;
        refuse = false;
        proprio = joueur.getUUID();
        proprioNom = joueur.getScoreboardName();
        dimension = joueur.level().dimension().identifier();
        min = new BlockPos(c.boite.minX(), c.boite.minY(), c.boite.minZ());
        sequestre = cout;
        manque = new Lot();
        surplus = new Lot();
        paye = new Lot();
        imprime = false;
        phase = Phase.IMPRESSION;
        CHANTIERS.add(this);
        change();
        RobotPrinterMod.LOG.info("Impression lancée par {} : « {} », {} blocs, en {} ; pris : {}", proprioNom, plan.name(), plan.blockCount(), min.toShortString(), gratuit ? "rien (créatif)" : cout);
        ecrireMaintenant(joueur.level(), null, null);
        return null;
    }

    /** Matériaux des blocs pas encore posés : rendus au joueur, le reste gardé en réserve par la station. */
    public @Nullable Component annuler(ServerPlayer joueur) {
        if (!actif) {
            if (suite) { suite = false; relire(); }
            return null;
        }
        recompterDAbord();
        if (mission != null) return annulerMission(joueur);
        RobotPrinterMod.LOG.info("Impression annulée ({} / {}) ; rendu : {}", nbFaits, chantier == null ? "?" : chantier.unites.size(), sequestre);
        BoundingBox boite = chantier == null ? null : chantier.boite;
        terminer();
        hologramme = false;
        rendre(joueur);
        if (level instanceof ServerLevel monde) ecrireMaintenant(monde, null, boite);
        return null;
    }

    /** Ce que la station doit rendre : en créatif, le séquestre n'a rien coûté, sauf ce qu'un joueur en survie a payé. */
    private Lot rendu() {
        return creatif ? sequestre.moins(sequestre.moins(paye)) : sequestre;
    }

    /** Chacun retrouve d'abord ce qu'il a mis de sa poche ; le reste (coffres, tubes) va à la réserve. */
    private void rembourser() {
        if (mission != null && mission.recycle()) {        // au joueur qui recycle son vaisseau, pas à la réserve commune
            if (proprio != null) (recompter ? mission.sur : mission.recolte).compte().forEach((item, n) -> Apport.noter(depots, proprio, proprioNom, null, item, n));
            else reserve.ajouter(mission.recolte);
        }
        reserve.ajouter(Apport.partager(apports, rendu(), depots));
        apports.clear();
        sequestre = new Lot();
        paye = new Lot();
        mission = null;
    }

    private void terminer() {
        if (mission != null) {
            ENGAGES.remove(mission.vaisseau);
            ShipEntity ship = level instanceof ServerLevel monde ? vaisseau(monde) : null;
            if (ship != null) Carnet.fermer(ship, mission.cle);
        }
        rembourser();
        recompter = false;
        manque = new Lot();
        surplus = new Lot();
        actif = false;
        refuse = false;
        creatif = false;
        cible = new int[0];
        CHANTIERS.remove(this);
        relire();
        vueChangee = true;
    }

    /** Un bloc posé a disparu : on redonne ce qui manque. Assemblage refusé : on réessaie. */
    public @Nullable Component reprendre(ServerPlayer joueur) {
        if (!actif || !(level instanceof ServerLevel monde)) return null;
        ShipEntity ship = null;
        if (mission != null) {
            ship = vaisseau(monde);
            int blocs = mission.blocs;
            mission.blocs = 0;      // « Reprendre » vaut accord pour les blocs arrivés depuis
            Component non = pause(monde, ship);
            mission.blocs = blocs;
            if (non != null) return non;
            if (mission.recycle()) {
                Component avant = Demontage.aViderAvant(ship, ship.gridContext());
                if (avant != null) return texte("refus.vider_avant", avant);
                mission.blocs = 0;
                mission.demontage = null;
                phase = Phase.IMPRESSION;
                raison = null;
                version++;
                return null;
            }
        } else if (!ici()) return texte("refus.deplacee");
        Chantier c = chantier();
        if (c == null) return raison;
        GridContext grille = ship != null ? ship.gridContext() : StaticGridManager.get(monde).contextAt(gridPos());
        if (recompter && mission == null && !recompte(grille, c)) return texte("refus.pas_charge");
        if (recompter && mission != null) recompterVaisseau(ship);
        Lot besoin = besoin(grille, c);
        if (besoin == null) return texte("refus.pas_charge");
        Lot complement = besoin.moins(sequestre);
        if (!(creatif && joueur.hasInfiniteMaterials())) {
            if (!prendre(joueur, joueur, complement, apports)) return texte("refus.materiaux", dispo(joueur).manque(complement));
            if (creatif) paye.ajouter(complement);
        }
        sequestre.ajouter(complement);
        if (mission != null) mission.depart.ajouter(complement);
        manque = new Lot();
        surplus = new Lot();
        refuse = false;
        prochainEssai = 0;
        Arrays.fill(pasAvant, 0);
        relireAvancement(grille, c);
        phase = Phase.IMPRESSION;
        raison = null;
        vueChangee = true;
        change();
        ecrireMaintenant(monde, ship, ship != null ? null : c.boite);
        return null;
    }

    public void recuperer(ServerPlayer joueur) {
        if (rendre(joueur)) ecrireMaintenant(joueur.level(), null, null);
    }

    /** Ses propres dépôts, puis la réserve commune. Jamais les dépôts d'un autre. */
    private boolean rendre(ServerPlayer joueur) {
        boolean donne = donner(joueur, reserve);
        for (Apport a : depots) if (a.qui().equals(joueur.getUUID())) donne |= donner(joueur, a.lot());
        depots.removeIf(a -> a.lot().vide());
        change();
        return donne;
    }

    private static boolean donner(ServerPlayer joueur, Lot lot) {
        boolean donne = false;
        for (ItemStack pile : lot.piles()) {
            int avant = pile.getCount();
            Item item = pile.getItem();
            PlayerComponentSource.give(joueur, pile);
            donne |= lot.retirer(item, avant - pile.getCount()) > 0;
        }
        return donne;
    }

    /** Ce que « Récupérer » donnerait à ce joueur. */
    Lot aRendre(Player joueur) {
        Lot l = reserve.copie();
        for (Apport a : depots) if (a.qui().equals(joueur.getUUID())) l.ajouter(a.lot());
        return l;
    }

    // ================= dépôts : plusieurs joueurs remplissent la même commande =================
    /** Ce qui est déposé pour le plan montré, par tout le monde. */
    Lot depose() {
        Lot l = new Lot();
        for (Apport a : depots) if (pourCePlan(a)) l.ajouter(a.lot());
        return l;
    }

    /** Tous les dépôts, y compris ce qui attend son propriétaire. */
    public Lot depots() {
        Lot l = new Lot();
        for (Apport a : depots) l.ajouter(a.lot());
        return l;
    }

    private boolean pourCePlan(Apport a) { return planCle != null && a.plan().isPresent() && a.plan().get().equals(planCle); }

    List<Etat2Payload.Depot> deposants() {
        return depots.stream().filter(this::pourCePlan).map(a -> new Etat2Payload.Depot(a.nom(), a.lot().total())).toList();
    }

    /** Ce que ce joueur a sur lui et qui sert encore au plan. */
    Lot aDeposer(ServerPlayer joueur, Lot dejaLa) {
        Chantier c = actif || joueur.hasInfiniteMaterials() ? null : chantier();
        Lot l = new Lot();
        if (c == null) return l;
        Lot manque = c.cout().moins(dejaLa), sac = inventaire(joueur);
        manque.compte().forEach((item, n) -> l.ajouter(item, Math.min(n, sac.de(item))));
        return l;
    }

    public @Nullable Component deposer(ServerPlayer joueur) {
        if (actif) return texte("refus.en_cours");
        if (plan == null) return texte("refus.sans_plan");
        Lot l = aDeposer(joueur, dispo(joueur, true));
        if (l.vide()) return texte("refus.rien_a_deposer");
        l.compte().forEach((item, n) -> Apport.noter(depots, joueur.getUUID(), joueur.getScoreboardName(), planCle, item, prendreSur(joueur, item, n)));
        joueur.getInventory().setChanged();
        change();
        ecrireMaintenant(joueur.level(), null, null);
        return null;
    }

    /** robot : l'allure du robot à fabriquer, ou null pour agrandir le coffre. */
    public @Nullable Component ameliorer(ServerPlayer joueur, Robot.@Nullable Type type) {
        boolean robot = type != null;
        if (robot ? robots() >= Regles.ROBOTS_MAX : coffres() >= Regles.COFFRES_MAX) return texte("refus.maximum");
        Lot prix = Lot.de(robot ? Regles.prixRobot(robots() + 1) : Regles.prixCoffre(coffres() + 1));
        if (!joueur.hasInfiniteMaterials() && !prendre(joueur, joueur, prix, null)) return texte("refus.materiaux", dispoAchat(joueur).manque(prix));
        if (robot) robots.add(new Robot(type, nomLibre(type)));
        else ameliorations.merge(COFFRES, 1, Integer::sum);
        vueChangee = true;
        change();
        ecrireMaintenant(joueur.level(), null, null);
        return null;
    }

    public @Nullable Component fabriquerModule(ServerPlayer joueur, String nom) {
        if (!Regles.MODULES.contains(nom)) return null;
        if (installe(nom)) return texte("refus.maximum");
        Lot prix = Lot.de(Regles.prixModule(nom));
        if (!joueur.hasInfiniteMaterials() && !prendre(joueur, joueur, prix, null)) return texte("refus.materiaux", dispoAchat(joueur).manque(prix));
        ameliorations.put(nom, 1);
        vueChangee = true;
        change();
        ecrireMaintenant(joueur.level(), null, null);
        return null;
    }

    private String nomLibre(Robot.Type type) {
        String base = type == Robot.Type.COSTAUD ? "Costaud" : "Boulon";
        for (int n = 1; ; n++) {
            String nom = base + " " + n;
            if (robots.stream().noneMatch(r -> r.nom().equals(nom))) return nom;
        }
    }

    public void nommer(int numero, String nom) {
        if (numero < 0 || numero >= robots.size()) return;
        Robot avant = robots.get(numero), apres = new Robot(avant.type(), nom);
        if (apres.nom().isEmpty() || apres.equals(avant)) return;
        robots.set(numero, apres);
        vueChangee = true;
        change();
    }

    // ================= matériaux =================
    /** Ce que ce joueur peut dépenser ici. */
    public record Dispo(Lot lot) {
        /** Phrase courte : « 12 x Plaque d'acier, … » de ce qui manque pour payer « prix ». */
        Component manque(Lot prix) {
            var r = Component.empty();
            int n = 0;
            for (var e : prix.moins(lot).compte().entrySet()) {
                if (n++ == 4) { r.append(" …"); break; }
                if (n > 1) r.append(", ");
                r.append(e.getValue() + " x ").append(new ItemStack(e.getKey()).getHoverName());
            }
            return r;
        }
    }

    /** Un tonneau encore garni ne se dépense pas : son contenu serait perdu. */
    public static boolean depensable(ItemStack s) {
        return !s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
    }

    /** Pour le plan : dépôts compris. */
    public Dispo dispo(Player joueur) {
        Lot l = dispo(joueur, mission == null);
        l.ajouter(inventaire(joueur));
        return new Dispo(l);
    }

    /** Pour une amélioration : les dépôts des autres n'y passent pas. */
    private Dispo dispoAchat(Player joueur) {
        Lot l = dispo(joueur, false);
        l.ajouter(inventaire(joueur));
        return new Dispo(l);
    }

    /** Ce que « qui » trouve sans rien sortir de sa poche : réserve, coffres, conteneurs reliés par des tubes, et dépôts si « plan ». */
    Lot dispo(@Nullable Player qui, boolean plan) {
        Lot l = reserve.copie();
        for (ItemStack s : items) if (!s.isEmpty() && depensable(s)) l.ajouter(s.getItem(), s.getCount());
        l.ajouter(Tubes.contenu(Tubes.relies(this, qui)));
        if (plan) l.ajouter(depose());
        return l;
    }

    private static List<ItemStack> sac(Player joueur) {
        List<ItemStack> piles = new ArrayList<>(joueur.getInventory().getNonEquipmentItems());
        piles.add(joueur.getOffhandItem());
        piles.removeIf(s -> s.isEmpty() || !depensable(s));
        return piles;
    }

    static Lot inventaire(Player joueur) {
        Lot l = new Lot();
        for (ItemStack s : sac(joueur)) l.ajouter(s.getItem(), s.getCount());
        return l;
    }

    /** Rend ce qui a vraiment été pris. */
    private static int prendreSur(Player joueur, Item item, int n) {
        return prendreDans(sac(joueur), item, n);
    }

    private static int prendreDans(List<ItemStack> piles, Item item, int n) {
        int reste = n;
        for (ItemStack s : piles) {
            if (reste == 0) break;
            if (s.isEmpty() || !s.is(item) || !depensable(s)) continue;
            int k = Math.min(reste, s.getCount());
            s.shrink(k);
            reste -= k;
        }
        return n - reste;
    }

    /**
     * Tout ou rien : dépôts, réserve, coffres, tubes, puis la poche de « joueur » (null : on n'y touche pas).
     * qui : ses droits ouvrent les conteneurs reliés. registre : paiement d'un plan, on y note ce que chacun a sorti de sa poche ; null pour une amélioration.
     */
    private boolean prendre(@Nullable Player joueur, Player qui, Lot prix, @Nullable List<Apport> registre) {
        boolean impression = registre != null && mission == null;      // un dépôt ne sert qu'à imprimer son plan
        Lot la = dispo(qui, impression);
        if (joueur != null) la.ajouter(inventaire(joueur));
        if (!prix.moins(la).vide()) return false;
        List<Tubes.Relie> relies = Tubes.relies(this, qui);
        for (var e : prix.compte().entrySet()) {
            Item item = e.getKey();
            int reste = e.getValue();
            if (impression) for (Apport a : depots) {
                if (reste == 0 || !pourCePlan(a)) continue;
                int n = a.lot().retirer(item, reste);
                Apport.noter(registre, a.qui(), a.nom(), null, item, n);
                reste -= n;
            }
            reste -= reserve.retirer(item, reste);
            reste -= prendreDans(items, item, reste);
            for (Tubes.Relie r : relies) for (int i = 0; reste > 0 && i < r.stock().getContainerSize(); i++) {
                if (!r.prenable(i) || !r.stock().getItem(i).is(item)) continue;
                reste -= r.stock().removeItem(i, Math.min(reste, r.stock().getItem(i).getCount())).getCount();
                touches.add(r.bloc());
            }
            if (joueur != null && reste > 0) {
                int n = prendreSur(joueur, item, reste);
                if (registre != null) Apport.noter(registre, joueur.getUUID(), joueur.getScoreboardName(), null, item, n);
                reste -= n;
            }
            if (reste != 0) throw new IllegalStateException("Compte de matériaux faux : " + item);
        }
        depots.removeIf(a -> a.lot().vide());
        if (joueur != null) joueur.getInventory().setChanged();
        setChanged();
        return true;
    }

    // ================= refus avant de prendre quoi que ce soit =================
    /** Place et plan, sans tenir compte du joueur. Appelé aussi pendant que l'interface est ouverte. */
    public @Nullable Component refusPlace() {
        if (!(level instanceof ServerLevel monde) || plan == null) return null;
        if (isHosted()) return texte("refus.vaisseau");
        if (StationBlock.devant(getBlockState()) == null) return texte("refus.couchee");
        if (!isWorking()) return texte("refus.eteinte");
        Chantier c = chantier();
        if (c == null) return impossible != null ? impossible : texte("refus.illisible");
        int blocs = plan.blockCount();
        if (!BlueprintResolver.usable(plan) || !ShipSettings.fitsShipLimit(blocs) || blocs > ShipSettings.assemblyLimit()) return texte("refus.trop_gros", blocs);
        if (BlueprintTransform.volume(c.boite) > Regles.VOLUME_MAX) return texte("refus.trop_etendu");
        for (BlockPos p : new BlockPos[] {new BlockPos(c.boite.minX(), c.boite.minY(), c.boite.minZ()), new BlockPos(c.boite.maxX(), c.boite.maxY(), c.boite.maxZ())})
            if (monde.isOutsideBuildHeight(p) || !monde.getWorldBorder().isWithinBounds(p)) return texte("refus.hors_monde");
        if (!charge(monde, c.boite)) return texte("refus.pas_charge");
        AABB boite = AABB.of(c.boite);
        for (StationBlockEntity autre : CHANTIERS)
            if (autre != this && !autre.isRemoved() && autre.level == level && autre.actif && autre.chantier != null && autre.chantier.boite.inflatedBy(1).intersects(c.boite))
                return texte("refus.autre_station");
        if (!ShipManager.get(monde).intersecting(boite.deflate(0.01)).isEmpty()) return texte("refus.vaisseau_present");
        GridContext grille = StaticGridManager.get(monde).contextAt(gridPos());
        for (long k : c.toutesLesCases()) {
            BlockPos p = BlockPos.of(k);
            BlockState s = monde.getBlockState(p);
            if (!GridCells.freeInWorld(s)) return texte("refus.occupee", s.getBlock().getName(), p.toShortString());
        }
        for (List<Chantier.Unite> l : List.of(c.unites, c.finitions)) for (Chantier.Unite u : l) if (encombre(monde, grille, u)) return texte("refus.entite", u.pos().toShortString());
        BlockPos colle = c.voisin(p -> monde.getBlockState(p).is(GridMembership.GRID_MEMBER));
        if (colle != null) return texte("refus.colle", monde.getBlockState(colle).getBlock().getName(), colle.toShortString());
        return null;
    }

    /** Droits du joueur : portée, protections du monde, limite de vaisseaux, plan protégé. */
    private @Nullable Component refusJoueur(ServerPlayer joueur, Chantier c, boolean pres) {
        ServerLevel monde = joueur.level();
        if (!joueur.mayBuild()) return texte("refus.protege", gridPos().toShortString());
        if (pres && AABB.of(c.boite).distanceToSqr(joueur.position()) > Regles.PORTEE_JOUEUR * Regles.PORTEE_JOUEUR) return texte("refus.trop_loin", (int) Regles.PORTEE_JOUEUR);
        Component limite = ShipLimits.refusalFor(monde.getServer(), joueur.getUUID(), ShipLimits.Reason.ASSEMBLE);
        if (limite != null) return limite;
        if (joueur.hasInfiniteMaterials() && !joueur.getUUID().equals(planDe) && BlueprintAccess.creativeBuildRefusal(joueur, plan) != null) return texte("refus.plan_protege");
        for (long k : c.toutesLesCases()) {
            BlockPos p = BlockPos.of(k);
            if (!monde.mayInteract(joueur, p)
                || !ShipProtection.allowBreakSimulated(joueur, monde, p, monde.getBlockState(p), monde.getBlockEntity(p))
                || !ShipProtection.allowUseAt(joueur, monde, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(p), Direction.UP, p, false)))
                return texte("refus.protege", p.toShortString());
        }
        return null;
    }

    private static boolean charge(ServerLevel monde, BoundingBox b) {
        for (int x = SectionPos.blockToSectionCoord(b.minX() - 1); x <= SectionPos.blockToSectionCoord(b.maxX() + 1); x++)
            for (int z = SectionPos.blockToSectionCoord(b.minZ() - 1); z <= SectionPos.blockToSectionCoord(b.maxZ() + 1); z++)
                if (!monde.isLoaded(new BlockPos(x << 4, b.minY(), z << 4))) return false;
        return true;
    }

    /** À bord : une case de l'unité tombe dans le terrain (vaisseau couché sur la place d'un train d'atterrissage arraché, par exemple). */
    /**
     * Vaisseau affaissé sur ses pieds cassés : le bloc remis pousse le sol et SpaceCraft relève la coque en douceur (chevauchement né d'une pose, sans choc).
     * Refusé seulement si le vaisseau ne peut pas sortir par le haut : enterré, contre un mur.
     */
    private static boolean dansLeSol(ServerLevel monde, GridContext bord, Chantier.Unite u) {
        for (long k : u.cases()) {
            BlockPos.MutableBlockPos p = BlockPos.containing(bord.toWorld(Vec3.atCenterOf(BlockPos.of(k)))).mutable();
            int n = 0;
            while (n <= Regles.RELEVE_MAX && !monde.getBlockState(p).getCollisionShape(monde, p).isEmpty()) { p.move(Direction.UP); n++; }
            if (n > Regles.RELEVE_MAX) return true;
        }
        return false;
    }

    /** Un joueur, une créature ou un vaisseau dans une des cases de l'unité. */
    private static boolean encombre(ServerLevel monde, GridContext grille, Chantier.Unite u) {
        if (grille.isObstructed(u.pos(), u.etat().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) return true;
        if (!ConstructionService.secondariesFree(grille, u.pos(), u.etat())) return true;
        if (grille.isShip()) return false;
        for (long k : u.cases()) if (!ShipManager.get(monde).intersecting(new AABB(BlockPos.of(k)).deflate(0.05)).isEmpty()) return true;
        return false;
    }

    // ================= travail =================
    enum Etat { FAIT, A_SOUDER, A_POSER, CONFLIT, PAS_CHARGE }

    /** Le cuivre vieillit pendant le chantier : c'est toujours le bloc payé. */
    private static boolean memeBloc(Block voulu, Block la) {
        for (Block b = voulu; b != null; b = WeatheringCopper.getNext(b).orElse(null)) if (b == la) return true;
        return false;
    }

    static Etat etat(GridContext grille, Chantier.Unite u) {
        if (!grille.isShip()) for (long k : u.cases()) if (!grille.level().isLoaded(BlockPos.of(k))) return Etat.PAS_CHARGE;
        BlockState la = grille.getBlockState(u.pos());
        // un bloc de Minecraft peut changer de forme avec ses voisins (escalier, vitre, barreaux) : seul ce qu'il a coûté compte
        if (u.fiche() == null && memeBloc(u.etat().getBlock(), la.getBlock()) && (!la.hasProperty(SlabBlock.TYPE) || la.getValue(SlabBlock.TYPE) == u.etat().getValue(SlabBlock.TYPE))) return Etat.FAIT;
        if (u.fiche() != null && la.getBlock() == u.etat().getBlock() && BlueprintData.matches(u.etat(), la)) return BuildStage.isComplete(la) ? Etat.FAIT : Etat.A_SOUDER;
        for (long k : u.cases()) if (!GridCells.freeInWorld(grille.getBlockState(BlockPos.of(k)))) return Etat.CONFLIT;
        return Etat.A_POSER;
    }

    /** La case prise : pas forcément la première d'une pièce qui en occupe plusieurs. */
    private static BlockPos genante(GridContext grille, Chantier.Unite u) {
        for (long k : u.cases()) if (!GridCells.freeInWorld(grille.getBlockState(BlockPos.of(k)))) return BlockPos.of(k);
        return u.pos();
    }

    /** Composants qu'il faut encore pour finir, d'après le monde ; null si une partie n'est pas chargée. */
    static @Nullable Lot besoin(GridContext grille, Chantier c) {
        Lot l = new Lot();
        for (Chantier.Unite u : c.finitions) u.coute(l);
        for (Chantier.Unite u : c.unites) {
            int montes = 0;
            switch (etat(grille, u)) {
                case PAS_CHARGE -> { return null; }
                case FAIT -> { continue; }
                case A_SOUDER -> {
                    BlockState la = grille.getBlockState(u.pos());
                    ConstructionState s = ConstructionAccess.read(u.fiche(), la, grille.constructionState(u.pos()));
                    montes = s.mounted();
                }
                default -> {}
            }
            if (u.fiche() == null) { u.coute(l); continue; }
            for (int i = montes; i < u.fiche().unitCount(); i++) l.ajouter(u.fiche().unit(i), 1);
        }
        return l;
    }

    private void relireAvancement(GridContext grille, Chantier c) {
        nbFaits = 0;
        for (int i = 0; i < c.unites.size(); i++) if (faits[i] = etat(grille, c.unites.get(i)) == Etat.FAIT) nbFaits++;
        tete = 0;
    }

    /** La station est dans le monde, dans la dimension du chantier et pas trop loin de lui. */
    private boolean ici() {
        return !isHosted() && level != null && level.dimension().identifier().equals(dimension) && min.distSqr(gridPos()) < 256 * 256;
    }

    @Override
    public void serverTick(GridContext context) {
        if (!(context.level() instanceof ServerLevel monde)) return;
        long t = monde.getGameTime();
        if (actif) CHANTIERS.add(this);
        if (chargeeA < 0) chargeeA = t;
        if (revenants && t % RELANCE == 0) chasserLesRevenants(monde);
        Phase avant = phase;
        if (!actif) repos(monde, t);
        else if (!isWorking()) {
            phase = Phase.ATTENTE;
            if (mission != null) rapprocher(monde, vaisseau(monde));
        }
        else if (mission != null) surVaisseau(monde, t);
        else if (!ici()) { phase = Phase.BLOQUE; raison = texte("refus.deplacee"); }
        else travailler(monde, context, t);
        if (phase != avant) { vueChangee = true; version++; }
        BlockState moi = context.getBlockState(gridPos());
        if (moi.getBlock() instanceof StationBlock)
            StationBlock.montrer(context, moi, gridPos(), isWorking() ? phase.voyant : Phase.Voyant.ARRET, coffres() > 0 ? Phase.Coffre.COFFRE : Phase.Coffre.AUCUN);
        projecteur.tick(monde, t);
        if (vueChangee && !isHosted()) {
            vueChangee = false;
            monde.sendBlockUpdated(gridPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void repos(ServerLevel monde, long t) {
        if (t < finJusqua) { phase = Phase.FINI; return; }
        if (plan == null) { phase = Phase.VIDE; raison = null; return; }
        if (t < prochainEssai) return;
        if (suite) {
            prochainEssai = t + RELANCE;
            Component r = isWorking() ? essayerLaSuite(monde) : texte("refus.eteinte");
            if (actif) return;
            if (!java.util.Objects.equals(r, raison)) version++;
            raison = r;
            phase = Phase.SUITE;
            return;
        }
        if (!regardee()) { phase = Phase.PRET; prochainEssai = t + RELANCE; return; }
        prochainEssai = t + RELANCE;
        Component r = refusPlace();
        if (!java.util.Objects.equals(r, raison)) version++;
        raison = r;
        phase = r == null ? Phase.PRET : Phase.REFUS;
    }

    private boolean regardee() {
        for (Player p : level.players()) if (p.containerMenu instanceof StationMenu m && m.blockEntity() == this) return true;
        return false;
    }

    /** Après un arrêt brutal, le séquestre enregistré peut dater d'avant les derniers blocs posés : on le déduit du monde. Faux : pas chargé. */
    private boolean recompte(GridContext grille, Chantier c) {
        Lot besoin = besoin(grille, c);
        if (besoin == null) return false;
        Lot juste = besoin.moins(manque);
        juste.ajouter(surplus);
        if (!juste.compte().equals(sequestre.compte())) {
            RobotPrinterMod.LOG.warn("Après un arrêt brutal, séquestre recompté en {} : {} -> {}", gridPos().toShortString(), sequestre, juste);
            sequestre = juste;
        }
        recompter = false;
        setChanged();
        return true;
    }

    /** Avant de rendre des matériaux : la station peut être éteinte ou le chantier pas chargé, on le charge. */
    private void recompterDAbord() {
        if (!actif || !recompter || !(level instanceof ServerLevel monde)) return;
        if (mission != null) {
            ShipEntity ship = vaisseau(monde);
            if (ship != null) recompterVaisseau(ship);
            return;
        }
        if (!ici()) return;
        Chantier c = chantier();
        if (c == null) return;
        BoundingBox b = c.boite;
        for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) monde.getChunk(x, z);
        recompte(StaticGridManager.get(monde).contextAt(gridPos()), c);
    }

    /**
     * Tout ce qu'un geste a touché part sur disque ensemble : la station, les joueurs, les conteneurs reliés, le vaisseau fini, le chantier. Sans cela,
     * un arrêt brutal laisserait un composant à deux endroits (dans la poche ET dans la station), ou nulle part.
     */
    private void ecrireMaintenant(ServerLevel monde, @Nullable ShipEntity ship, @Nullable BoundingBox chantier) {
        try {
            Set<ShipEntity> vaisseaux = new HashSet<>();
            Set<ChunkPos> morceaux = new HashSet<>();
            if (ship != null) vaisseaux.add(ship);       // SpaceCraft l'a écrit avant son propriétaire, son nom et ses finitions
            touches.add(this);
            for (BlockEntity b : touches) {
                if (!(b instanceof SEBlockEntity se && se.isHosted())) morceaux.add(ChunkPos.containing(b.getBlockPos()));
                else if (se.gridContext() != null && se.gridContext().ship().orElse(null) instanceof ShipEntity porteur) vaisseaux.add(porteur);
            }
            if (chantier != null) for (int x = chantier.minX() >> 4; x <= chantier.maxX() >> 4; x++) for (int z = chantier.minZ() >> 4; z <= chantier.maxZ() >> 4; z++) morceaux.add(new ChunkPos(x, z));
            if (ship != null && mission != null && !recompter) mission.sur = mission.recolte.copie();
            noterAuCarnet(ship);
            for (ShipEntity v : vaisseaux) ShipSaves.writeNow(v);
            for (ChunkPos p : morceaux) {
                var chunk = monde.getChunkSource().getChunkNow(p.x(), p.z());
                if (chunk != null) monde.getChunkSource().chunkMap.write(p, SerializableChunkData.copyOf(monde, chunk).write());
            }
            monde.getServer().getPlayerList().saveAll();
        } catch (RuntimeException e) {
            RobotPrinterMod.LOG.warn("Station {} pas écrite tout de suite, elle le sera à la prochaine sauvegarde", gridPos().toShortString(), e);
        }
        touches.clear();
    }

    private void travailler(ServerLevel monde, GridContext grille, long t) {
        Chantier c = chantier();
        if (c == null) { phase = Phase.BLOQUE; return; }
        if (recompter && !recompte(grille, c)) { phase = Phase.ATTENTE; return; }
        if (cible.length != bras()) {
            cible = new int[bras()];
            vol = new int[bras()];
            Arrays.fill(cible, RIEN);
            if (nbFaits == 0) relireAvancement(grille, c);
            dernierProgres = t;
            echec = null;
            vueChangee = true;
        }
        if (nbFaits == c.unites.size()) {
            if (t < prochainEssai || refuse) return;
            prochainEssai = t + RELANCE;
            relireAvancement(grille, c);        // un bloc a pu être retiré ou abîmé depuis
            if (nbFaits == c.unites.size()) {
                if (mission != null) finirReparation(monde, c);
                else assembler(monde, c);
                return;
            }
        }
        if (t >= prochaineRonde) ronde(grille, c, t);
        boolean vite = vite(), travaille = false;
        for (int r = 0; r < cible.length; r++) {
            if (cible[r] == RIEN) {
                cible[r] = suivante(c, t);
                if (cible[r] == RIEN) continue;
                vol[r] = vite ? (int) (Regles.VOL / Regles.BATTERIE_VITESSE) : Regles.VOL;
                if (phase == Phase.IMPRESSION) vueChangee = true;
            }
            travaille = true;
            if (vol[r]-- > 0) continue;
            int i = cible[r];
            Geste geste = agir(monde, grille, c, c.unites.get(i));
            switch (geste) {
                case EN_COURS -> progres(t);
                case FINI -> {
                    if (!faits[i]) { faits[i] = true; nbFaits++; }
                    version++;
                    lacher(r);
                    progres(t);
                }
                case BLOQUE, MANQUE, ABSENT -> {
                    pasAvant[i] = t + RELANCE;
                    if (echec == null || geste.ordinal() < echec.ordinal()) echec = geste;
                    lacher(r);
                }
            }
        }
        if (vite && travaille && phase == Phase.IMPRESSION) charge = Math.max(0, charge - Regles.BATTERIE_DEPENSE * PowerNetwork.TICK_HOURS);
        // d'autres blocs avancent peut-être encore : on ne s'arrête d'afficher « impression » que quand plus rien n'avance
        if (echec == null || t - dernierProgres < 2 * RELANCE) return;
        Phase avant = phase;
        phase = echec == Geste.MANQUE ? Phase.MANQUE : echec == Geste.BLOQUE ? Phase.BLOQUE : Phase.ATTENTE;
        if (phase == Phase.MANQUE && avant != phase) noterLeManque(grille, c);
    }

    private void progres(long t) {
        dernierProgres = t;
        echec = null;
        if (phase == Phase.IMPRESSION) return;
        phase = Phase.IMPRESSION;
        raison = null;
    }

    private void noterEcart(Lot besoin) {
        manque = besoin.moins(sequestre);
        surplus = sequestre.moins(besoin);
    }

    private void noterLeManque(GridContext grille, Chantier c) {
        Lot besoin = besoin(grille, c);
        if (besoin == null) return;
        noterEcart(besoin);
        if (!manque.vide()) raison = texte("refus.bloc_retire", new Dispo(sequestre).manque(besoin));
        setChanged();
    }

    /** Un bloc fini a pu être retiré : on le remarque en quelques secondes, et ce qui manque est noté avant la prochaine sauvegarde. */
    private void ronde(GridContext grille, Chantier c, long t) {
        prochaineRonde = t + RONDE;
        boolean perdu = false;
        for (int i = 0; i < faits.length; i++) {
            if (!faits[i]) continue;
            Etat e = etat(grille, c.unites.get(i));
            if (e == Etat.FAIT || e == Etat.PAS_CHARGE) continue;
            faits[i] = false;
            nbFaits--;
            perdu = true;
        }
        if (mission == null || perdu) {     // un joueur a pu aussi poser ou souder lui-même ; à bord d'un vaisseau, c'est le carnet qui compte
            Lot besoin = besoin(grille, c);
            if (besoin != null) noterEcart(besoin);
        }
        if (!perdu) return;
        tete = 0;
        version++;
        setChanged();
    }

    private void lacher(int r) {
        cible[r] = RIEN;
        if (phase == Phase.IMPRESSION) vueChangee = true;
    }

    private int suivante(Chantier c, long t) {
        while (tete < faits.length && faits[tete]) tete++;
        for (int i = tete; i < c.unites.size(); i++) {
            if (faits[i] || pasAvant[i] > t) continue;
            boolean prise = false;
            for (int x : cible) if (x == i) { prise = true; break; }
            if (!prise) return i;
        }
        return RIEN;
    }

    /** Les trois derniers : du plus au moins important à dire au joueur. */
    private enum Geste { EN_COURS, FINI, MANQUE, BLOQUE, ABSENT }

    private Geste agir(ServerLevel monde, GridContext grille, Chantier c, Chantier.Unite u) {
        ComponentSource source = sequestre;
        switch (etat(grille, u)) {
            case FAIT -> { return Geste.FINI; }
            case PAS_CHARGE -> { return Geste.ABSENT; }
            case CONFLIT -> {
                BlockPos gene = genante(grille, u);
                raison = texte("refus.occupee", grille.getBlockState(gene).getBlock().getName(), gene.toShortString());
                return Geste.BLOQUE;
            }
            case A_POSER -> {
                if (grille.isShip()) {
                    if (!Releve.accroche(grille, u)) { raison = texte("refus.sans_appui"); return Geste.BLOQUE; }
                    if (dansLeSol(monde, grille, u)) { raison = texte("refus.dans_le_sol", u.etat().getBlock().getName()); return Geste.BLOQUE; }
                }
                if (encombre(monde, grille, u)) { raison = texte("refus.entite", u.pos().toShortString()); return Geste.BLOQUE; }
                if (u.fiche() == null) {
                    if (sequestre.de(u.objet()) < u.nombre()) return Geste.MANQUE;
                    grille.setBlockState(u.pos(), u.etat(), Block.UPDATE_ALL);
                    if (etat(grille, u) != Etat.FAIT) { raison = texte("refus.occupee", grille.getBlockState(u.pos()).getBlock().getName(), u.pos().toShortString()); return Geste.BLOQUE; }
                    sequestre.retirer(u.objet(), u.nombre());
                    grille.setPaint(u.pos(), c.plan.getPaint(c.transform.toPlan(u.pos())));
                    SoundType son = u.etat().getSoundType();
                    grille.playSound(u.pos(), son.getPlaceSound(), (son.getVolume() + 1.0F) / 2.0F, son.getPitch() * 0.8F);
                    setChanged();
                    effets(monde, grille, u.pos(), true);
                    return Geste.FINI;
                }
                var agent = GridAgent.fakePlayer(monde, proprio, "Robot Printer");
                agent.setPos(Vec3.atCenterOf(gridPos()));
                ConstructionService.PlaceResult r = ProjectionService.place(grille, u.pos(), new ProjectionService.Buildable(fantome(monde, c), u.etat()), source, agent, ItemStack.EMPTY);
                setChanged();
                if (r.placed()) {
                    if (grille.getBlockEntity(u.pos()) instanceof SEBlockEntity be && proprio != null) be.setPlacer(proprio, proprioNom);
                    effets(monde, grille, u.pos(), false);
                    return BuildStage.isComplete(grille.getBlockState(u.pos())) ? Geste.FINI : Geste.EN_COURS;
                }
                if (r.refused() != null) raison = r.refused();
                return r.missing() != null ? Geste.MANQUE : Geste.BLOQUE;
            }
            case A_SOUDER -> {
                ConstructionRules.WeldResult r = ConstructionService.weld(grille, u.pos(), source, u.fiche().weldPerTick(vitesse()));
                setChanged();
                if (r == null) return Geste.BLOQUE;
                if (r.outcome() == ConstructionRules.WeldOutcome.MISSING) return Geste.MANQUE;
                if (monde.getGameTime() % 4 == 0) effets(monde, grille, u.pos(), false);
                if (r.outcome() != ConstructionRules.WeldOutcome.COMPLETE) return Geste.EN_COURS;
                effets(monde, grille, u.pos(), true);
                return Geste.FINI;
            }
        }
        return Geste.BLOQUE;
    }

    /**
     * Un projecteur qui n'est posé nulle part et inscrit nulle part : il sert seulement à dire à SpaceCraft (et au Core, qui remet les couleurs
     * et les réglages du plan) d'où vient le bloc et à qui il appartient.
     */
    private ProjectorIndex.Entry fantome(ServerLevel monde, Chantier c) {
        if (fantome == null || fantome.projection().plan() != c.plan || fantome.projection().transform() != c.transform) {
            ProjectorBlockEntity p = new ProjectorBlockEntity(gridPos(), ModBlocks.PROJECTOR.defaultBlockState());
            p.setLevel(monde);
            p.setPlan(c.plan);
            p.setPlacer(proprio, proprioNom);
            fantome = entree(p, mission == null ? null : vaisseau(monde), gridPos(), new ProjectedPlan(c.plan, c.transform));
        }
        return fantome;
    }

    /** Grille principale seule, toutes les couches montrées. */
    private static ProjectorIndex.Entry entree(ProjectorBlockEntity p, @Nullable ShipEntity ship, BlockPos pos, ProjectedPlan plan) {
        return new ProjectorIndex.Entry(p, ship, pos, ship, plan, ProjectionLayers.ALL.filter(plan), null);
    }

    private ProjectorIndex.@Nullable Entry fantome;

    private void assembler(ServerLevel monde, Chantier c) {
        Component non = null;
        BlockPos colle = c.voisin(p -> monde.getBlockState(p).is(GridMembership.GRID_MEMBER));
        if (!charge(monde, c.boite)) { phase = Phase.ATTENTE; raison = texte("refus.pas_charge"); return; }
        if (colle != null) non = texte("refus.colle", monde.getBlockState(colle).getBlock().getName(), colle.toShortString());
        if (non == null) non = ShipLimits.refusalFor(monde.getServer(), proprio, ShipLimits.Reason.ASSEMBLE);
        Lot reste = new Lot();
        GridContext sol = StaticGridManager.get(monde).contextAt(gridPos());
        for (Chantier.Unite u : c.finitions) {
            u.coute(reste);
            BlockState la = monde.getBlockState(u.pos());
            if (!GridCells.freeInWorld(la)) raison = texte("refus.occupee", la.getBlock().getName(), u.pos().toShortString());
            else if (encombre(monde, sol, u)) raison = texte("refus.entite", u.pos().toShortString());
            else continue;
            phase = Phase.BLOQUE;
            return;
        }
        if (!reste.moins(sequestre).vide()) { phase = Phase.MANQUE; noterLeManque(sol, c); return; }
        // SpaceCraft n'assemble que le cuivre neuf : celui qui a vieilli depuis sa pose reprend l'état du plan
        if (non == null) for (Chantier.Unite u : c.unites)
            if (u.fiche() == null && monde.getBlockState(u.pos()).getBlock() != u.etat().getBlock()) monde.setBlock(u.pos(), u.etat(), Block.UPDATE_ALL);
        ShipOperationResult r = non != null ? ShipOperationResult.failure(non) : ShipAssembler.assemble(monde, c.unites.getFirst().pos());
        ShipEntity ship = r.ship();
        if (!r.success() || ship == null) {
            phase = Phase.ASSEMBLAGE_REFUSE;
            raison = r.message();
            refuse = true;      // attend « Reprendre »
            setChanged();
            return;
        }
        ship.setOwner(proprio, proprioNom);
        BlockPos origine = coin(c);
        monterLesFinitions(ship, c, origine);
        String nom = GpsNames.sanitize(c.plan.name());
        if (!nom.isEmpty()) ship.setCustomName(Component.literal(nom));
        RobotPrinterMod.LOG.info("Vaisseau « {} » assemblé : {} blocs, à {} ; reste au séquestre : {}", nom, ship.getStorage().blockCount(), proprioNom, sequestre);
        if (planOctets != null && proprio != null) Memoire.retenir(new Reference(ship.getUUID(), proprio, nom, System.currentTimeMillis(), c.transform.rotation().index(),
            c.transform.toGrid(BlockPos.ZERO).subtract(origine), planOctets));
        hologramme = false;
        terminer();
        finJusqua = monde.getGameTime() + 200;
        phase = Phase.FINI;
        imprime = true;
        if (!file.isEmpty()) {
            prendreLeSuivant();
            suite = true;
        }
        ecrireMaintenant(monde, ship, c.boite);
    }

    /** L'origine du repère d'un vaisseau neuf : SpaceCraft prend le coin des blocs qu'il a assemblés. */
    private static BlockPos coin(Chantier c) {
        int x = Integer.MAX_VALUE, y = x, z = x;
        for (long k : c.cases.keySet()) { x = Math.min(x, BlockPos.getX(k)); y = Math.min(y, BlockPos.getY(k)); z = Math.min(z, BlockPos.getZ(k)); }
        return new BlockPos(x, y, z);
    }

    /** Dans le même instant que l'assemblage : ce qui sort du séquestre est à bord, le reste y demeure et sera rendu. */
    private void monterLesFinitions(ShipEntity ship, Chantier c, BlockPos origine) {
        GridContext bord = ship.gridContext();
        if (c.finitions.isEmpty() || bord == null) return;
        for (Chantier.Unite u : c.finitions) {
            BlockPos p = u.pos().subtract(origine);
            if (!bord.getBlockState(p).isAir()) continue;
            ship.setBlockState(p, u.etat());
            if (!bord.getBlockState(p).is(u.etat().getBlock())) continue;
            sequestre.retirer(u.objet(), u.nombre());
            bord.setPaint(p, c.plan.getPaint(c.transform.toPlan(u.pos())));
        }
    }

    private static void effets(ServerLevel monde, GridContext grille, BlockPos bloc, boolean fini) {
        Vec3 p = grille.toWorld(Vec3.atCenterOf(bloc));
        monde.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, fini ? 8 : 3, 0.4, 0.4, 0.4, 0.05);
    }

    // ================= réparer et recycler un vaisseau déjà là =================
    @Nullable ShipEntity vaisseau(ServerLevel monde) {
        return mission == null ? null : vaisseau(monde, mission.vaisseau);
    }

    static @Nullable ShipEntity vaisseau(ServerLevel monde, UUID id) {
        return monde.getEntity(id) instanceof ShipEntity s && !s.isRemoved() && !s.isStaleCopy() && !s.isUnreadable() && !s.getStorage().isEmpty() ? s : null;
    }

    double distance(ShipEntity ship) {
        return Math.sqrt(ship.getWorldBounds().distanceToSqr(Vec3.atCenterOf(gridPos())));
    }

    /** Les vaisseaux de ce joueur à portée, le plus proche d'abord. Jamais ceux d'un autre. */
    List<ShipEntity> vaisseauxDe(ServerPlayer joueur) {
        if (isHosted() || !(level instanceof ServerLevel monde)) return List.of();
        return ShipManager.get(monde).intersecting(new AABB(gridPos()).inflate(Regles.PORTEE_VAISSEAU)).stream()
            .filter(s -> joueur.getUUID().equals(s.owner()) && vaisseau(monde, s.getUUID()) == s && distance(s) <= Regles.PORTEE_VAISSEAU)
            .sorted(java.util.Comparator.comparingDouble(this::distance)).toList();
    }

    /** Ce qui empêche de commencer, avant même de regarder l'état du vaisseau. */
    private @Nullable Component refusVaisseau(ServerPlayer joueur, @Nullable ShipEntity ship, boolean recycle) {
        if (actif) return texte("refus.en_cours");
        if (!installe(recycle ? Regles.RECYCLAGE : Regles.REPARATION)) return texte("refus.module");
        if (isHosted()) return texte("refus.vaisseau");
        if (!isWorking()) return texte("refus.eteinte");
        if (bras() == 0) return texte("refus.sans_robot");
        if (ship == null) return texte("refus.vaisseau_absent");
        if (!joueur.getUUID().equals(ship.owner())) return texte("refus.vaisseau_autre");
        if (!joueur.mayBuild()) return texte("refus.protege", gridPos().toShortString());
        if (distance(ship) > Regles.PORTEE_VAISSEAU) return texte("refus.vaisseau_loin");
        for (StationBlockEntity autre : CHANTIERS)
            if (autre != this && !autre.isRemoved() && autre.actif && autre.mission != null && autre.mission.vaisseau.equals(ship.getUUID())) return texte("refus.autre_station");
        GlobalPos prise = ENGAGES.get(ship.getUUID());      // une station déchargée le garde aussi
        if (prise != null && !prise.equals(GlobalPos.of(ship.level().dimension(), gridPos()))) return texte("refus.autre_station");
        return recycle ? recyclable(ship) : null;
    }

    private static @Nullable Component recyclable(ShipEntity ship) {
        if (ship.dock().isDocked() || ship.dock().hasLinks()) return texte("refus.amarre");
        return occupe(ship) ? texte("refus.occupe") : null;
    }

    /** Quelqu'un est assis dedans, debout dessus ou à l'intérieur : son corps, à peine agrandi, touche un bloc du vaisseau. */
    private static boolean occupe(ShipEntity ship) {
        if (ship.seats().isOccupied() || !ship.getPassengers().isEmpty()) return true;
        AABB large = ship.getWorldBounds().inflate(1);
        for (Player p : ship.level().players()) {
            if (p.isSpectator() || !p.getBoundingBox().intersects(large)) continue;
            AABB b = com.spacecraft.ship.interact.ShipOccupancy.localBox(ship, p).inflate(0.15);
            for (BlockPos c : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY, b.minZ), BlockPos.containing(b.maxX, b.maxY, b.maxZ))) if (!ship.getBlockState(c).isAir()) return true;
        }
        return false;
    }

    /** Pourquoi les robots attendent ; null = au travail. */
    private @Nullable Component pause(ServerLevel monde, @Nullable ShipEntity ship) {
        if (isHosted()) return texte("refus.deplacee");
        if (ship == null || ship.gridContext() == null) return texte("refus.vaisseau_absent");
        if (proprio == null || !proprio.equals(ship.owner())) return texte("refus.vaisseau_autre");
        if (distance(ship) > Regles.PORTEE_TRAVAIL) return texte("refus.vaisseau_loin");
        if (ship.getVelocity().length() > Regles.IMMOBILE || ship.getAngularVelocity().length() > Regles.IMMOBILE) return texte("refus.vaisseau_bouge");
        if (mission == null || !mission.recycle()) return null;
        // un autre vaisseau y a fusionné, ou quelqu'un construit : pas sans l'accord du joueur
        int deplus = ship.getStorage().builtCount() - mission.blocs;
        return mission.blocs > 0 && deplus > 0 ? texte("refus.agrandi", deplus) : recyclable(ship);
    }

    /** plan : le joueur veut se servir du plan montré par la station. */
    Examen examiner(ServerPlayer joueur, UUID id, boolean recycle, boolean plan) {
        ShipEntity ship = joueur.level() instanceof ServerLevel monde ? vaisseau(monde, id) : null;
        Component non = refusVaisseau(joueur, ship, recycle);
        if (non == null && plan && this.plan == null) non = texte("refus.sans_plan");
        if (non != null) return new Examen(id, ship == null || !joueur.getUUID().equals(ship.owner()) ? "" : Examen.nom(ship), recycle, Examen.Source.AUCUNE, "", null, null, new Lot(), 0, 0, non);
        return recycle ? Examen.recycler(ship) : Examen.reparer(ship, joueur, plan ? this.plan : null, planOctets);
    }

    /** Le joueur a confirmé ce que montrait « vu ». Tout est réexaminé : si le vaisseau a changé entre-temps, rien n'est pris et il doit confirmer à nouveau. */
    @Nullable Component lancer(ServerPlayer joueur, Examen vu) {
        Examen e = examiner(joueur, vu.vaisseau(), vu.recycle(), vu.source() == Examen.Source.PLAN);
        if (e.refus() != null) return e.refus();
        ServerLevel monde = joueur.level();
        ShipEntity ship = vaisseau(monde, e.vaisseau());
        if (ship == null) return texte("refus.vaisseau_absent");
        if (e.marque() != vu.marque()) return texte("refus.a_change");
        Mission m;
        if (e.recycle()) {
            m = Mission.recycler(e.vaisseau(), e.nom(), e.lot());
            Demontage.toutVider(ship, ship.gridContext(), m.recolte);
            m.demontage = new Demontage(ship);
            m.total = m.demontage.restants;
            m.blocs = ship.getStorage().builtCount();
        } else {
            if (e.releve() == null || e.reference() == null || e.releve().aFaire() == 0) return texte("refus.rien_a_reparer");
            m = Mission.reparer(e.vaisseau(), e.nom(), e.reference(), e.releve().chantier(), e.lot());
        }
        boolean gratuit = joueur.hasInfiniteMaterials();
        mission = m;
        apports.clear();
        if (!m.recycle() && !gratuit && !prendre(joueur, joueur, e.lot(), apports)) {
            Component manque = texte("refus.materiaux", dispo(joueur).manque(e.lot()));
            mission = null;
            return manque;
        }
        if (e.source() == Examen.Source.FORME || e.source() == Examen.Source.PLAN) Memoire.retenir(e.reference());
        actif = true;
        raison = null;
        creatif = gratuit && !m.recycle();
        refuse = recompter = false;
        proprio = joueur.getUUID();
        proprioNom = joueur.getScoreboardName();
        dimension = monde.dimension().identifier();
        session = Session.courante();
        ENGAGES.put(e.vaisseau(), GlobalPos.of(monde.dimension(), gridPos()));
        sequestre = m.recycle() ? new Lot() : e.lot().copie();
        manque = new Lot();
        surplus = new Lot();
        paye = new Lot();
        phase = Phase.IMPRESSION;
        finJusqua = 0;
        prochaineRonde = 0;
        CHANTIERS.add(this);
        relire();
        RobotPrinterMod.LOG.info("{} de « {} » ({}) lancé par {} : {} blocs ; {}", m.recycle() ? "Recyclage" : "Réparation", e.nom(), e.vaisseau(), proprioNom, m.total, e.lot());
        ecrireMaintenant(monde, ship, null);
        return null;
    }

    /** La station apprend à quoi ce vaisseau doit ressembler, tel qu'il est. Refusé s'il est abîmé : elle ne saurait plus le réparer. */
    @Nullable Component memoriser(ServerPlayer joueur, UUID id) {
        ShipEntity ship = vaisseau(joueur.level(), id);
        Component non = refusVaisseau(joueur, ship, false);
        if (non != null) return non;
        GridContext bord = ship.gridContext();
        int[] coin = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, abimes = {0};
        ship.getStorage().forEachBlock((x, y, z, s) -> {
            BlockPos p = new BlockPos(x, y, z);
            if (!BuildStage.isComplete(s) || MultiCellBlock.isDebris(p, s, ship::getBlockState)) abimes[0]++;
            if (MultiCellBlock.isAttached(s)) return;
            coin[0] = Math.min(coin[0], x);
            coin[1] = Math.min(coin[1], y);
            coin[2] = Math.min(coin[2], z);
        });
        if (abimes[0] > 0) return texte("refus.abime", abimes[0]);
        BlueprintCapture.Prepared p = BlueprintCapture.prepare(joueur, ship, null);
        if (p.data() == null) return p.refusal();
        byte[] octets;
        try {
            octets = BlueprintFiles.encodeTransfer(p.data());
        } catch (IOException | RuntimeException e) {
            return texte("refus.illisible");
        }
        Reference r = new Reference(id, joueur.getUUID(), p.data().name(), System.currentTimeMillis(), 0, new BlockPos(coin[0], coin[1], coin[2]), octets);
        // relu comme il le sera au jour de la réparation : la référence doit décrire exactement ce vaisseau
        Releve l = r.plan() == null ? null : Releve.de(ship, bord, Chantier.abord(r.plan(), r.transform()));
        if (l == null || l.aFaire() + l.modifies() + l.isoles() > 0) return texte("refus.illisible");
        Memoire.retenir(r);
        RobotPrinterMod.LOG.info("Vaisseau « {} » ({}) mémorisé pour {} : {} blocs", r.nom, id, joueur.getScoreboardName(), ship.getStorage().blockCount());
        version++;
        return texte("memorise", r.nom);
    }

    private long viseDansLeMonde(int i) {
        if (mission == null) return chantier == null ? Long.MIN_VALUE : chantier.unites.get(i).pos().asLong();
        ShipEntity ship = level instanceof ServerLevel monde ? vaisseau(monde) : null;
        BlockPos p = mission.recycle() ? mission.demontage == null || i >= mission.demontage.pieces.size() ? null : mission.demontage.pieces.get(i).pos() : chantier == null ? null : chantier.unites.get(i).pos();
        return ship == null || p == null ? Long.MIN_VALUE : BlockPos.containing(ship.getTransform().toWorld(Vec3.atCenterOf(p))).asLong();
    }

    private void surVaisseau(ServerLevel monde, long t) {
        ShipEntity ship = vaisseau(monde);
        rapprocher(monde, ship);
        Component non = pause(monde, ship);
        if (non == null) calme = t;
        else if (phase == Phase.IMPRESSION && ship != null && t - calme < Regles.GRACE && non.equals(texte("refus.vaisseau_bouge"))) return;      // il se relève sur un bloc remis dessous
        if (non != null) {
            phase = Phase.ATTENTE;
            if (!non.equals(raison)) version++;
            raison = non;
            return;
        }
        if (recompter) { phase = Phase.BLOQUE; return; }
        if (phase == Phase.ATTENTE) progres(t);
        if (mission.recycle()) recycler(monde, ship, t);
        else travailler(monde, ship.gridContext(), t);
        noterAuCarnet(ship);
    }

    /**
     * Même en pause ou éteinte. Le vaisseau vient de partir, écrit avec son chunk : la station s'écrit aussi, pour rester du même instant que lui.
     */
    private void rapprocher(ServerLevel monde, @Nullable ShipEntity ship) {
        if (ship == null || ship.gridContext() == null) {
            if (la) ecrireMaintenant(monde, null, null);
            la = false;
            return;
        }
        la = true;
        ENGAGES.put(ship.getUUID(), GlobalPos.of(monde.dimension(), gridPos()));
        if (recompter) recompterVaisseau(ship);
        session = Session.courante();
    }

    /** Ce que les robots ont monté ou démonté jusqu'ici part avec le vaisseau, à la même sauvegarde que ses blocs. */
    private void noterAuCarnet(@Nullable ShipEntity ship) {
        if (mission != null && ship != null && !recompter) Carnet.noter(ship, mission.cle, mission.recycle() ? mission.recolte : mission.depart.moins(sequestre));
    }

    /** Après un arrêt brutal, vaisseau et station peuvent dater d'instants différents : le compte noté sur le vaisseau fait foi. */
    private void recompterVaisseau(ShipEntity ship) {
        Lot note = Carnet.lire(ship, mission.cle);
        Lot avant = mission.recycle() ? mission.recolte : sequestre, juste = mission.recycle() ? note : mission.depart.moins(note);
        if (!juste.compte().equals(avant.compte())) RobotPrinterMod.LOG.warn("Après un arrêt brutal, compte repris du vaisseau en {} : {} -> {}", gridPos().toShortString(), avant, juste);
        if (mission.recycle()) mission.recolte = juste;
        else sequestre = juste;
        mission.blocs = 0;       // un vaisseau revenu d'un instant plus ancien a plus de blocs, sans que personne n'en ait ajouté
        recompter = false;
        setChanged();
    }

    private void finirReparation(ServerLevel monde, Chantier c) {
        ShipEntity ship = vaisseau(monde);
        RobotPrinterMod.LOG.info("Réparation de « {} » finie : {} blocs ; reste au séquestre : {}", mission.nom, c.unites.size(), sequestre);
        terminer();
        finJusqua = monde.getGameTime() + 200;
        phase = Phase.FINI;
        ecrireMaintenant(monde, ship, null);
    }

    private void recycler(ServerLevel monde, ShipEntity ship, long t) {
        Mission m = mission;
        GridContext bord = ship.gridContext();
        boolean change = m.demontage == null || ship.getStorage().builtCount() != m.demontage.attendus;
        if (change) {
            int blocs = ship.getStorage().builtCount();
            m.blocs = blocs;
            m.demontage = new Demontage(ship);
            m.total = Math.max(m.total, m.demontage.restants);
            cible = new int[0];
        }
        Demontage d = m.demontage;
        if (cible.length != bras()) {
            cible = new int[bras()];
            vol = new int[bras()];
            Arrays.fill(cible, RIEN);
            vueChangee = true;
        }
        boolean vite = vite(), travaille = false;
        for (int r = 0; r < cible.length; r++) {
            if (cible[r] == RIEN) {
                cible[r] = d.suivante(cible);
                if (cible[r] == RIEN) continue;
                vol[r] = vite ? (int) (Regles.VOL / Regles.BATTERIE_VITESSE) : Regles.VOL;
                vueChangee = true;
            }
            travaille = true;
            if (vol[r]-- > 0) continue;
            Demontage.Piece p = d.pieces.get(cible[r]);
            progres(t);
            if (d.restants == 1) { finirRecyclage(monde, ship, p); return; }
            boolean parti = demonter(monde, ship, bord, p.pos());
            d.attendus = m.blocs = ship.getStorage().builtCount();
            setChanged();
            if (!parti) continue;
            d.retirer(cible[r]);
            version++;
            lacher(r);
        }
        if (vite && travaille) charge = Math.max(0, charge - Regles.BATTERIE_DEPENSE * PowerNetwork.TICK_HOURS);
        if (t % 600 == 0) ecrireMaintenant(monde, ship, null);
    }

    /** Un coup de meuleuse ; vrai quand la pièce est partie. Tout ce qui en sort va dans la récolte, au même instant. */
    private boolean demonter(ServerLevel monde, ShipEntity ship, GridContext bord, BlockPos p) {
        Lot recolte = mission.recolte;
        ItemSink contenu = s -> {
            if (!Demontage.simple(s)) return s;       // arrivé depuis le lancement : lâché au bloc, intact
            recolte.ajouter(s.getItem(), s.getCount());
            return ItemStack.EMPTY;
        };
        BlockState s = ship.getBlockState(p);
        Demontage.vider(bord, p, recolte);
        ConstructionDefinition fiche = ConstructionDefinitions.get(s);
        boolean parti;
        if (fiche != null) {
            ConstructionRules.GrindResult r = ConstructionService.grind(bord, p, recolte, fiche.weldPerTick(vitesse()), contenu);
            parti = r == null || r.outcome() == ConstructionRules.GrindOutcome.REMOVED;
        } else {
            List<ItemStack> butin = s.isAir() ? List.of() : Demontage.butin(ship, p, s);
            ConstructionService.remove(bord, p, contenu);
            for (ItemStack b : butin) {
                if (Demontage.simple(b)) recolte.ajouter(b.getItem(), b.getCount());
                else bord.dropOrGive(p, b, null);
            }
            parti = true;
        }
        if (parti || monde.getGameTime() % 4 == 0) effets(monde, bord, p, parti);
        return parti;
    }

    /** La dernière pièce : rendue et effacée dans le même instant que le vaisseau, puis tout est écrit. */
    private void finirRecyclage(ServerLevel monde, ShipEntity ship, Demontage.Piece p) {
        GridContext bord = ship.gridContext();
        while (!demonter(monde, ship, bord, p.pos())) if (!ship.getStorage().isEmpty() && ship.getBlockState(p.pos()).isAir()) break;
        for (long k : p.cases()) if (!ship.getBlockState(BlockPos.of(k)).isAir()) ship.setBlockState(BlockPos.of(k), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        if (ship.getStorage().builtCount() > 0) { mission.demontage = null; return; }       // un bloc est arrivé au même instant : on continue
        ship.discard();
        Memoire.oublier(mission.vaisseau);
        effaces.put(mission.vaisseau, Session.courante());
        while (effaces.size() > 8) effaces.remove(effaces.keySet().iterator().next());
        RobotPrinterMod.LOG.info("Recyclage de « {} » fini, à {} : {}", mission.nom, proprioNom, mission.recolte);
        terminer();
        finJusqua = monde.getGameTime() + 200;
        phase = Phase.FINI;
        ecrireMaintenant(monde, null, null);
    }

    private @Nullable Component annulerMission(ServerPlayer joueur) {
        ServerLevel monde = joueur.level();
        ShipEntity ship = vaisseau(monde);
        // après un arrêt brutal, le compte juste est à bord : on l'attend, mais pas pour toujours
        if (recompter && ship != null) recompterVaisseau(ship);
        if (recompter && ship == null && monde.getGameTime() - chargeeA < 6000) return texte("refus.vaisseau_absent");
        RobotPrinterMod.LOG.info("{} de « {} » annulé ({} / {}) ; rendu : {}", mission.recycle() ? "Recyclage" : "Réparation", mission.nom, faits(), mission.total, mission.recycle() ? recolte() : sequestre);
        terminer();
        rendre(joueur);
        ecrireMaintenant(monde, ship, null);
        return null;
    }

    private void chasserLesRevenants(ServerLevel monde) {
        for (Map.Entry<UUID, UUID> e : effaces.entrySet()) if (Session.plantee(e.getValue()) && monde.getEntity(e.getKey()) instanceof ShipEntity s && !s.isRemoved()) {
            UUID id = e.getKey();
            RobotPrinterMod.LOG.warn("Le vaisseau {} était entièrement recyclé avant l'arrêt brutal : retiré, ses matériaux sont déjà rendus", id);
            GridContext bord = s.gridContext();
            if (bord != null) Demontage.toutVider(s, bord, new Lot());
            s.discard();
            e.setValue(Session.courante());
            setChanged();
        }
    }

    // ================= coffre =================
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot < coffres() * Regles.CASES_PAR_COFFRE;
    }

    // ================= fin de vie =================
    /** Station retirée : elle rend tout (séquestre, réserve, améliorations). Les coffres sont vidés par SpaceCraft et Minecraft. */
    @Override
    public void onBlockRemoved() {
        Lot l = new Lot();
        recompterDAbord();
        l.ajouter(rendu());
        if (mission != null) {
            l.ajouter(recompter ? mission.sur : mission.recolte);
            ENGAGES.remove(mission.vaisseau);
        }
        mission = null;
        l.ajouter(reserve);
        for (Apport a : depots) l.ajouter(a.lot());
        for (String m : Regles.MODULES) if (installe(m)) l.ajouter(Lot.de(Regles.prixModule(m)));
        for (int i = 1; i <= robots(); i++) for (ComponentGroup g : Regles.prixRobot(i)) l.ajouter(g.item(), g.count());
        for (int i = 1; i <= coffres(); i++) for (ComponentGroup g : Regles.prixCoffre(i)) l.ajouter(g.item(), g.count());
        sequestre = new Lot();
        reserve.vider();
        depots.clear();
        apports.clear();
        charge = 0;
        ameliorations.clear();
        robots.clear();
        file.clear();
        suite = false;
        actif = false;
        CHANTIERS.remove(this);
        if (level != null && !level.isClientSide()) {
            GridContext hote = isHosted() ? gridContext() : null;
            for (ItemStack s : l.piles()) {
                if (hote != null) hote.dropOrGive(gridPos(), s, null);
                else Block.popResource(level, gridPos(), s);
            }
        }
        super.onBlockRemoved();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        CHANTIERS.remove(this);
        projecteur.fermer();
    }

    // ================= enregistrement =================
    @Override
    protected void saveAdditional(ValueOutput o) {
        super.saveAdditional(o);
        o.putInt("format", FORMAT);
        o.store("ameliorations", NIVEAUX, ameliorations);
        if (!robots.isEmpty()) o.store("robots", Robot.CODEC.listOf(), robots);
        if (!reserve.vide()) o.store("reserve", Lot.CODEC, reserve);
        if (!depots.isEmpty()) o.store("depots", Apport.CODEC.listOf(), depots);
        if (charge > 0) o.putDouble("charge", charge);
        if (planOctets != null) o.store("plan", Codec.BYTE_BUFFER, ByteBuffer.wrap(planOctets));
        o.storeNullable("plan_de", UUIDUtil.CODEC, planDe);
        o.putInt("quarts", quarts);
        o.store("decalage", BlockPos.CODEC, decalage);
        if (!file.isEmpty()) o.store("file", Suivant.Ecrit.CODEC.listOf(), file.stream().map(Suivant::ecrire).toList());
        if (imprime) o.putBoolean("imprime", true);
        if (suite) {
            o.putBoolean("suite", true);
            o.storeNullable("par", UUIDUtil.CODEC, par);
            o.putString("par_nom", parNom);
        }
        if (!effaces.isEmpty()) {
            o.store("effaces", UUIDUtil.CODEC.listOf(), List.copyOf(effaces.keySet()));
            o.store("effaces_sessions", UUIDUtil.CODEC.listOf(), List.copyOf(effaces.values()));
        }
        if (!actif) return;
        o.putBoolean("actif", true);
        if (mission != null) o.store("mission", Mission.CODEC, mission);
        o.putBoolean("creatif", creatif);
        o.storeNullable("proprio", UUIDUtil.CODEC, proprio);
        o.putString("proprio_nom", proprioNom);
        o.storeNullable("dimension", Identifier.CODEC, dimension);
        o.store("min", BlockPos.CODEC, min);
        if (!sequestre.vide()) o.store("sequestre", Lot.CODEC, sequestre);
        if (!manque.vide()) o.store("manque", Lot.CODEC, manque);
        if (!surplus.vide()) o.store("surplus", Lot.CODEC, surplus);
        if (!paye.vide()) o.store("paye", Lot.CODEC, paye);
        if (!apports.isEmpty()) o.store("apports", Apport.CODEC.listOf(), apports);
        if (recompter) o.putBoolean("recompter", true);
        // une mission garde la session où elle a vu son vaisseau pour la dernière fois : lui aussi date de là
        o.store("session", UUIDUtil.CODEC, mission != null && session != null ? session : Session.courante());
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        if (in.getBooleanOr("vue", false)) {       // paquet pour l'affichage : rien d'autre dedans
            vueRobots = in.read("robots", Robot.CODEC.listOf()).orElse(List.of());
            vueAmeliorations = in.read("ameliorations", NIVEAUX).orElse(Map.of());
            vueVaisseau = in.getIntOr("vaisseau", -1);
            vuePhase = Phase.values()[Math.clamp(in.getIntOr("phase", 0), 0, Phase.values().length - 1)];
            int[] c = in.getIntArray("cibles").orElse(new int[0]);
            vueCibles = new long[c.length / 2];
            for (int i = 0; i < vueCibles.length; i++) vueCibles[i] = (long) c[2 * i] << 32 | c[2 * i + 1] & 0xFFFFFFFFL;
            return;
        }
        super.loadAdditional(in);
        ameliorations.clear();
        in.read("ameliorations", NIVEAUX).ifPresent(ameliorations::putAll);
        robots.clear();
        in.read("robots", Robot.CODEC.listOf()).ifPresent(l -> robots.addAll(l.subList(0, Math.min(l.size(), Regles.ROBOTS_MAX))));
        reserve.vider();
        in.read("reserve", Lot.CODEC).ifPresent(reserve::ajouter);
        depots.clear();
        in.read("depots", Apport.CODEC.listOf()).ifPresent(depots::addAll);
        apports.clear();
        in.read("apports", Apport.CODEC.listOf()).ifPresent(apports::addAll);
        charge = Math.clamp(in.getDoubleOr("charge", 0), 0, Regles.BATTERIE_CAPACITE);
        plan = null;
        planOctets = null;
        planCle = null;
        in.read("plan", Codec.BYTE_BUFFER).ifPresent(b -> {
            byte[] octets = new byte[b.remaining()];
            b.duplicate().get(octets);
            planOctets = octets;
            planCle = UUID.nameUUIDFromBytes(octets);
            try {
                plan = BlueprintFiles.decodeTransfer(octets).data();
            } catch (IOException | RuntimeException e) {
                RobotPrinterMod.LOG.warn("Plan de la station {} illisible : {}", worldPosition.toShortString(), e.toString());
            }
        });
        planDe = in.read("plan_de", UUIDUtil.CODEC).orElse(null);
        quarts = Math.floorMod(in.getIntOr("quarts", 0), 4);
        decalage = in.read("decalage", BlockPos.CODEC).orElse(BlockPos.ZERO);
        file.clear();
        in.read("file", Suivant.Ecrit.CODEC.listOf()).ifPresent(l -> l.stream().limit(Regles.FILE_MAX).map(Suivant.Ecrit::lire).filter(java.util.Objects::nonNull).forEach(file::add));
        suite = plan != null && in.getBooleanOr("suite", false);
        par = in.read("par", UUIDUtil.CODEC).orElse(null);
        parNom = in.getStringOr("par_nom", "");
        actif = in.getBooleanOr("actif", false);
        creatif = in.getBooleanOr("creatif", false);
        proprio = in.read("proprio", UUIDUtil.CODEC).orElse(null);
        proprioNom = in.getStringOr("proprio_nom", "");
        dimension = in.read("dimension", Identifier.CODEC).orElse(null);
        min = in.read("min", BlockPos.CODEC).orElse(BlockPos.ZERO);
        sequestre = in.read("sequestre", Lot.CODEC).orElseGet(Lot::new);
        manque = in.read("manque", Lot.CODEC).orElseGet(Lot::new);
        surplus = in.read("surplus", Lot.CODEC).orElseGet(Lot::new);
        session = in.read("session", UUIDUtil.CODEC).orElse(null);
        recompter = actif && (in.getBooleanOr("recompter", false) || Session.plantee(session));
        paye = in.read("paye", Lot.CODEC).orElseGet(Lot::new);
        mission = in.read("mission", Mission.CODEC).orElse(null);
        effaces.clear();
        List<UUID> partis = in.read("effaces", UUIDUtil.CODEC.listOf()).orElse(List.of()), quand = in.read("effaces_sessions", UUIDUtil.CODEC.listOf()).orElse(List.of());
        // une session finie proprement a bien enregistré la disparition : plus rien à surveiller
        for (int i = 0; i < Math.min(partis.size(), quand.size()); i++)
            if (Session.plantee(quand.get(i)) || Session.courante().equals(quand.get(i))) effaces.put(partis.get(i), quand.get(i));
        revenants = effaces.values().stream().anyMatch(Session::plantee);
        if (actif && plan == null && mission == null) {        // plan perdu : on ne garde pas les matériaux en otage
            rembourser();
            actif = false;
        }
        imprime = in.getBooleanOr("imprime", false);
        lu = false;
        chantier = null;
        cible = new int[0];
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registres) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("vue", true);
        t.store("robots", Robot.CODEC.listOf(), robots);
        t.store("ameliorations", NIVEAUX, ameliorations);
        t.putInt("phase", (actif && !isWorking() ? Phase.ATTENTE : phase).ordinal());
        int[] c = new int[cible.length * 2];
        for (int i = 0; i < cible.length; i++) {
            long p = cible[i] == RIEN || phase != Phase.IMPRESSION ? Long.MIN_VALUE : viseDansLeMonde(cible[i]);
            c[2 * i] = (int) (p >> 32);
            c[2 * i + 1] = (int) p;
        }
        t.putIntArray("cibles", c);
        ShipEntity ship = mission != null && level instanceof ServerLevel monde ? vaisseau(monde) : null;
        if (ship != null) t.putInt("vaisseau", ship.getId());
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public List<Robot> vueRobots() { return vueRobots; }
    public int vueNiveau(String amelioration) { return vueAmeliorations.getOrDefault(amelioration, 0); }
    public Phase vuePhase() { return vuePhase; }
    /** Le vaisseau réparé ou recyclé, -1 sinon. */
    public int vueVaisseau() { return vueVaisseau; }
    public long[] vueCibles() { return vueCibles; }

    // ================= menu =================
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventaire, Player joueur) {
        return new StationMenu(id, inventaire, this);
    }

    boolean peutServir(ServerPlayer joueur) {
        return !joueur.isSpectator() && stillValid(joueur) && AccessRules.mayAccess(joueur, AccessRules.ownerOf(this), AccessRules.ownerNameOf(this));
    }
}
