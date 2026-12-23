package fr.scaddons.robotprinter;

import com.mojang.serialization.Codec;
import com.spacecraft.access.AccessRules;
import com.spacecraft.blueprint.BlueprintAccess;
import com.spacecraft.blueprint.BlueprintData;
import com.spacecraft.blueprint.BlueprintFiles;
import com.spacecraft.blueprint.BlueprintResolver;
import com.spacecraft.blueprint.BlueprintTransform;
import com.spacecraft.blueprint.GridCells;
import com.spacecraft.blueprint.ProjectedPlan;
import com.spacecraft.blueprint.ProjectionService;
import com.spacecraft.blueprint.ProjectorBlockEntity;
import com.spacecraft.blueprint.ProjectorIndex;
import com.spacecraft.blueprint.BlueprintPrinter;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.content.blockentity.SEContainerBlockEntity;
import com.spacecraft.core.definition.ConstructionDefinition.ComponentGroup;
import com.spacecraft.gps.GpsNames;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.GridMembership;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.ComponentSource;
import com.spacecraft.grid.construction.ConstructionAccess;
import com.spacecraft.grid.construction.ConstructionRules;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.ConstructionState;
import com.spacecraft.grid.construction.PlayerComponentSource;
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
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.Collections;
import net.minecraft.core.BlockPos;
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
public class StationBlockEntity extends SEContainerBlockEntity {
    private static final Set<StationBlockEntity> CHANTIERS = Collections.newSetFromMap(new WeakHashMap<>());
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
    // ---- vu par le client ----
    private List<Robot> vueRobots = List.of();
    private long[] vueCibles = new long[0];
    private Map<String, Integer> vueAmeliorations = Map.of();
    private Phase vuePhase = Phase.VIDE;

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
    public int faits() { return nbFaits; }
    public boolean montreHologramme() { return plan != null && (actif || hologramme); }

    private int bras() {
        return robots() > 0 ? robots() : Regles.IMPRIME_SANS_ROBOT ? 1 : 0;
    }

    private double vitesse() {
        return robots() > 0 ? Regles.VITESSE_ROBOT : Regles.VITESSE_SANS_ROBOT;
    }

    /** Lue une fois, relue quand le plan, le décalage ou le sens change. null = plan absent ou impossible (la raison est dans raison()). */
    public @Nullable Chantier chantier() {
        if (lu || plan == null || level == null) return chantier;
        BlockPos m = actif ? min : place();
        if (m == null) return null;
        lu = true;
        chantier = null;
        switch (Chantier.lire(plan, quarts, m)) {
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
        if (!gratuit && !prendre(suite ? null : joueur, cout)) return suite ? texte("refus.suite_materiaux", dispo(null).manque(cout)) : texte("refus.materiaux", dispo(joueur).manque(cout));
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
        paye = new Lot();
        imprime = false;
        phase = Phase.IMPRESSION;
        CHANTIERS.add(this);
        change();
        RobotPrinterMod.LOG.info("Impression lancée par {} : « {} », {} blocs, en {} ; pris : {}", proprioNom, plan.name(), plan.blockCount(), min.toShortString(), gratuit ? "rien (créatif)" : cout);
        return null;
    }

    /** Matériaux des blocs pas encore posés : rendus au joueur, le reste gardé en réserve par la station. */
    public void annuler(@Nullable ServerPlayer joueur) {
        if (!actif) {
            if (suite) { suite = false; relire(); }
            return;
        }
        recompterDAbord();
        RobotPrinterMod.LOG.info("Impression annulée ({} / {}) ; rendu : {}", nbFaits, chantier == null ? "?" : chantier.unites.size(), sequestre);
        terminer();
        hologramme = false;
        if (joueur != null) recuperer(joueur);
    }

    /** Ce que la station doit rendre : en créatif, le séquestre n'a rien coûté, sauf ce qu'un joueur en survie a payé. */
    private Lot rendu() {
        return creatif ? sequestre.moins(sequestre.moins(paye)) : sequestre;
    }

    private void terminer() {
        reserve.ajouter(rendu());
        sequestre = new Lot();
        paye = new Lot();
        recompter = false;
        manque = new Lot();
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
        if (!ici()) return texte("refus.deplacee");
        Chantier c = chantier();
        if (c == null) return raison;
        GridContext grille = StaticGridManager.get(monde).contextAt(gridPos());
        if (recompter && !recompte(grille, c)) return texte("refus.pas_charge");
        Lot besoin = besoin(grille, c);
        if (besoin == null) return texte("refus.pas_charge");
        Lot complement = besoin.moins(sequestre);
        if (!(creatif && joueur.hasInfiniteMaterials())) {
            if (!prendre(joueur, complement)) return texte("refus.materiaux", dispo(joueur).manque(complement));
            if (creatif) paye.ajouter(complement);
        }
        sequestre.ajouter(complement);
        manque = new Lot();
        refuse = false;
        prochainEssai = 0;
        Arrays.fill(pasAvant, 0);
        relireAvancement(grille, c);
        phase = Phase.IMPRESSION;
        raison = null;
        vueChangee = true;
        change();
        return null;
    }

    public void recuperer(ServerPlayer joueur) {
        for (ItemStack pile : reserve.piles()) {
            int avant = pile.getCount();
            Item item = pile.getItem();
            PlayerComponentSource.give(joueur, pile);
            reserve.retirer(item, avant - pile.getCount());
        }
        change();
    }

    /** robot : l'allure du robot à fabriquer, ou null pour agrandir le coffre. */
    public @Nullable Component ameliorer(ServerPlayer joueur, Robot.@Nullable Type type) {
        boolean robot = type != null;
        if (robot ? robots() >= Regles.ROBOTS_MAX : coffres() >= Regles.COFFRES_MAX) return texte("refus.maximum");
        Lot prix = Lot.de(robot ? Regles.prixRobot(robots() + 1) : Regles.prixCoffre(coffres() + 1));
        if (!joueur.hasInfiniteMaterials() && !prendre(joueur, prix)) return texte("refus.materiaux", dispo(joueur).manque(prix));
        if (robot) robots.add(new Robot(type, nomLibre(type)));
        else ameliorations.merge(COFFRES, 1, Integer::sum);
        vueChangee = true;
        change();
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

    /** joueur null : ce qu'il y a dans la station seulement. */
    private List<ItemStack> piles(@Nullable Player joueur) {
        List<ItemStack> piles = new ArrayList<>(items);
        if (joueur != null) {
            piles.addAll(joueur.getInventory().getNonEquipmentItems());
            piles.add(joueur.getOffhandItem());
        }
        piles.removeIf(s -> !depensable(s));
        return piles;
    }

    /** Un tonneau encore garni ne se dépense pas : son contenu serait perdu. */
    public static boolean depensable(ItemStack s) {
        return !s.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().iterator().hasNext();
    }

    public Dispo dispo(@Nullable Player joueur) {
        Lot l = reserve.copie();
        for (ItemStack s : piles(joueur)) if (!s.isEmpty()) l.ajouter(s.getItem(), s.getCount());
        return new Dispo(l);
    }

    /** Tout ou rien : réserve de la station, puis coffres, puis inventaire. */
    private boolean prendre(@Nullable Player joueur, Lot prix) {
        if (!prix.moins(dispo(joueur).lot()).vide()) return false;
        for (var e : prix.compte().entrySet()) {
            int reste = e.getValue() - reserve.retirer(e.getKey(), e.getValue());
            for (ItemStack s : piles(joueur)) {
                if (reste == 0) break;
                if (s.isEmpty() || !s.is(e.getKey())) continue;
                int n = Math.min(reste, s.getCount());
                s.shrink(n);
                reste -= n;
            }
            if (reste != 0) throw new IllegalStateException("Compte de matériaux faux : " + e.getKey());
        }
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

    /** Un joueur, une créature ou un vaisseau dans une des cases de l'unité. */
    private static boolean encombre(ServerLevel monde, GridContext grille, Chantier.Unite u) {
        if (grille.isObstructed(u.pos(), u.etat().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) return true;
        if (!ConstructionService.secondariesFree(grille, u.pos(), u.etat())) return true;
        for (long k : u.cases()) if (!ShipManager.get(monde).intersecting(new AABB(BlockPos.of(k)).deflate(0.05)).isEmpty()) return true;
        return false;
    }

    // ================= travail =================
    private enum Etat { FAIT, A_SOUDER, A_POSER, CONFLIT, PAS_CHARGE }

    /** Le cuivre vieillit pendant le chantier : c'est toujours le bloc payé. */
    private static boolean memeBloc(Block voulu, Block la) {
        for (Block b = voulu; b != null; b = WeatheringCopper.getNext(b).orElse(null)) if (b == la) return true;
        return false;
    }

    private static Etat etat(GridContext grille, Chantier.Unite u) {
        for (long k : u.cases()) if (!grille.level().isLoaded(BlockPos.of(k))) return Etat.PAS_CHARGE;
        BlockState la = grille.getBlockState(u.pos());
        // un bloc de Minecraft peut changer de forme avec ses voisins (escalier, vitre, barreaux) : seul ce qu'il a coûté compte
        if (u.fiche() == null && memeBloc(u.etat().getBlock(), la.getBlock()) && (!la.hasProperty(SlabBlock.TYPE) || la.getValue(SlabBlock.TYPE) == u.etat().getValue(SlabBlock.TYPE))) return Etat.FAIT;
        if (u.fiche() != null && la.getBlock() == u.etat().getBlock() && BlueprintData.matches(u.etat(), la)) return BuildStage.isComplete(la) ? Etat.FAIT : Etat.A_SOUDER;
        for (long k : u.cases()) if (!GridCells.freeInWorld(grille.getBlockState(BlockPos.of(k)))) return Etat.CONFLIT;
        return Etat.A_POSER;
    }

    /** Composants qu'il faut encore pour finir, d'après le monde ; null si une partie n'est pas chargée. */
    private static @Nullable Lot besoin(GridContext grille, Chantier c) {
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
        Phase avant = phase;
        if (!actif) repos(monde, t);
        else if (!isWorking()) phase = Phase.ATTENTE;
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
        if (!actif || !recompter || !(level instanceof ServerLevel monde) || !ici()) return;
        Chantier c = chantier();
        if (c == null) return;
        BoundingBox b = c.boite;
        for (int x = b.minX() >> 4; x <= b.maxX() >> 4; x++) for (int z = b.minZ() >> 4; z <= b.maxZ() >> 4; z++) monde.getChunk(x, z);
        recompte(StaticGridManager.get(monde).contextAt(gridPos()), c);
    }

    /**
     * SpaceCraft écrit le vaisseau sur disque dès l'assemblage. Sans cela, un arrêt brutal avant la sauvegarde suivante laisserait le vaisseau ET une
     * station qui se croit en plein chantier, ou un joueur qui n'a pas encore payé.
     */
    private void ecrireMaintenant(ServerLevel monde, ShipEntity ship) {
        try {
            ShipSaves.writeNow(ship);       // SpaceCraft l'a écrit avant son propriétaire, son nom et ses finitions
            var chunk = monde.getChunkAt(gridPos());
            monde.getChunkSource().chunkMap.write(chunk.getPos(), SerializableChunkData.copyOf(monde, chunk).write());
            monde.getServer().getPlayerList().saveAll();
        } catch (RuntimeException e) {
            RobotPrinterMod.LOG.warn("Station {} pas écrite tout de suite, elle le sera à la prochaine sauvegarde", gridPos().toShortString(), e);
        }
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
            if (nbFaits == c.unites.size()) { assembler(monde, c); return; }
        }
        if (t >= prochaineRonde) ronde(grille, c, t);
        for (int r = 0; r < cible.length; r++) {
            if (cible[r] == RIEN) {
                cible[r] = suivante(c, t);
                if (cible[r] == RIEN) continue;
                vol[r] = Regles.VOL;
                if (phase == Phase.IMPRESSION) vueChangee = true;
            }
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

    private void noterLeManque(GridContext grille, Chantier c) {
        Lot besoin = besoin(grille, c);
        if (besoin == null) return;
        manque = besoin.moins(sequestre);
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
        if (!perdu) return;
        tete = 0;
        version++;
        Lot besoin = besoin(grille, c);
        if (besoin != null) manque = besoin.moins(sequestre);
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
                raison = texte("refus.occupee", grille.getBlockState(u.pos()).getBlock().getName(), u.pos().toShortString());
                return Geste.BLOQUE;
            }
            case A_POSER -> {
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
                    effets(monde, u, true);
                    return Geste.FINI;
                }
                var agent = GridAgent.fakePlayer(monde, proprio, "Robot Printer");
                agent.setPos(Vec3.atCenterOf(gridPos()));
                ConstructionService.PlaceResult r = ProjectionService.place(grille, u.pos(), new ProjectionService.Buildable(fantome(monde, c), u.etat()), source, agent, ItemStack.EMPTY);
                setChanged();
                if (r.placed()) {
                    if (grille.getBlockEntity(u.pos()) instanceof SEBlockEntity be && proprio != null) be.setPlacer(proprio, proprioNom);
                    effets(monde, u, false);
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
                if (monde.getGameTime() % 4 == 0) effets(monde, u, false);
                if (r.outcome() != ConstructionRules.WeldOutcome.COMPLETE) return Geste.EN_COURS;
                effets(monde, u, true);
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
            fantome = new ProjectorIndex.Entry(p, null, gridPos(), new ProjectedPlan(c.plan, c.transform), 0);
        }
        return fantome;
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
        monterLesFinitions(ship, c);
        String nom = GpsNames.sanitize(c.plan.name());
        if (!nom.isEmpty()) ship.setCustomName(Component.literal(nom));
        RobotPrinterMod.LOG.info("Vaisseau « {} » assemblé : {} blocs, à {} ; reste au séquestre : {}", nom, ship.getStorage().blockCount(), proprioNom, sequestre);
        hologramme = false;
        terminer();
        finJusqua = monde.getGameTime() + 200;
        phase = Phase.FINI;
        imprime = true;
        if (!file.isEmpty()) {
            prendreLeSuivant();
            suite = true;
        }
        ecrireMaintenant(monde, ship);
    }

    /** Dans le même instant que l'assemblage : ce qui sort du séquestre est à bord, le reste y demeure et sera rendu. */
    private void monterLesFinitions(ShipEntity ship, Chantier c) {
        GridContext bord = ship.gridContext();
        if (c.finitions.isEmpty() || bord == null) return;
        int x = Integer.MAX_VALUE, y = x, z = x;        // SpaceCraft prend pour origine le coin des blocs qu'il a assemblés
        for (long k : c.cases.keySet()) { x = Math.min(x, BlockPos.getX(k)); y = Math.min(y, BlockPos.getY(k)); z = Math.min(z, BlockPos.getZ(k)); }
        for (Chantier.Unite u : c.finitions) {
            BlockPos p = u.pos().offset(-x, -y, -z);
            if (!bord.getBlockState(p).isAir()) continue;
            ship.setBlockState(p, u.etat());
            if (!bord.getBlockState(p).is(u.etat().getBlock())) continue;
            sequestre.retirer(u.objet(), u.nombre());
            bord.setPaint(p, c.plan.getPaint(c.transform.toPlan(u.pos())));
        }
    }

    private static void effets(ServerLevel monde, Chantier.Unite u, boolean fini) {
        Vec3 p = Vec3.atCenterOf(u.pos());
        monde.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, fini ? 8 : 3, 0.4, 0.4, 0.4, 0.05);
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
        l.ajouter(reserve);
        for (int i = 1; i <= robots(); i++) for (ComponentGroup g : Regles.prixRobot(i)) l.ajouter(g.item(), g.count());
        for (int i = 1; i <= coffres(); i++) for (ComponentGroup g : Regles.prixCoffre(i)) l.ajouter(g.item(), g.count());
        sequestre = new Lot();
        reserve.vider();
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
        if (!actif) return;
        o.putBoolean("actif", true);
        o.putBoolean("creatif", creatif);
        o.storeNullable("proprio", UUIDUtil.CODEC, proprio);
        o.putString("proprio_nom", proprioNom);
        o.storeNullable("dimension", Identifier.CODEC, dimension);
        o.store("min", BlockPos.CODEC, min);
        if (!sequestre.vide()) o.store("sequestre", Lot.CODEC, sequestre);
        if (!manque.vide()) o.store("manque", Lot.CODEC, manque);
        if (!paye.vide()) o.store("paye", Lot.CODEC, paye);
        if (recompter) o.putBoolean("recompter", true);
        o.store("session", UUIDUtil.CODEC, Session.courante());
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        if (in.getBooleanOr("vue", false)) {       // paquet pour l'affichage : rien d'autre dedans
            vueRobots = in.read("robots", Robot.CODEC.listOf()).orElse(List.of());
            vueAmeliorations = in.read("ameliorations", NIVEAUX).orElse(Map.of());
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
        plan = null;
        planOctets = null;
        in.read("plan", Codec.BYTE_BUFFER).ifPresent(b -> {
            byte[] octets = new byte[b.remaining()];
            b.duplicate().get(octets);
            planOctets = octets;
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
        session = in.read("session", UUIDUtil.CODEC).orElse(null);
        recompter = actif && (in.getBooleanOr("recompter", false) || Session.plantee(session));
        paye = in.read("paye", Lot.CODEC).orElseGet(Lot::new);
        if (actif && plan == null) {        // plan perdu : on ne garde pas les matériaux en otage
            reserve.ajouter(rendu());
            sequestre = new Lot();
            paye = new Lot();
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
            long p = cible[i] == RIEN || chantier == null || phase != Phase.IMPRESSION ? Long.MIN_VALUE : chantier.unites.get(cible[i]).pos().asLong();
            c[2 * i] = (int) (p >> 32);
            c[2 * i + 1] = (int) p;
        }
        t.putIntArray("cibles", c);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public List<Robot> vueRobots() { return vueRobots; }
    public int vueNiveau(String amelioration) { return vueAmeliorations.getOrDefault(amelioration, 0); }
    public Phase vuePhase() { return vuePhase; }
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
