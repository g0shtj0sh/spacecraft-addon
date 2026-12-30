package fr.scaddons.creatif.client.depanneur;

import com.spacecraft.client.ship.ClientShipState;
import com.spacecraft.client.ship.ShipCameraFrame;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipManager;
import com.spacecraft.ship.ShipRaycast;
import com.spacecraft.ship.attach.ShipAttachable;
import fr.scaddons.creatif.depanneur.Famille;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Decollage;
import fr.scaddons.creatif.depanneur.Outil;
import fr.scaddons.creatif.depanneur.Paquets;
import fr.scaddons.creatif.depanneur.Paquets.LigneVol;
import fr.scaddons.creatif.depanneur.Paquets.VueVol;
import fr.scaddons.creatif.depanneur.Paquets.Action;
import fr.scaddons.creatif.depanneur.Paquets.Etat;
import fr.scaddons.creatif.depanneur.Paquets.Geste;
import fr.scaddons.creatif.depanneur.Paquets.Phase;
import fr.scaddons.creatif.depanneur.Paquets.Reponse;
import fr.scaddons.creatif.depanneur.Paquets.VuePanne;
import fr.scaddons.creatif.depanneur.Paquets.VuePose;
import fr.scaddons.creatif.depanneur.Paquets.VueRemede;
import fr.scaddons.creatif.depanneur.Textes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Le Dépanneur côté joueur : ses gestes, le dernier rapport reçu et ce qui est ouvert. Le serveur décide de tout. */
public final class DepanneurClient {
	private DepanneurClient() {}

	enum Ouvert { VOL, FICHE, RIEN, OPTIONS, REFUS, REPARE }
	/** Une réparation ou une annulation envoyée, dont on attend le nouveau rapport. */
	private record Attente(Action action, @Nullable VuePanne panne, Set<String> avant) {}

	/** Le serveur laisse 8 ticks entre deux gestes et oublie les autres. */
	private static final int ENTRE_DEUX = 9, PATIENCE = 400, RELANCE = 60, PORTEE = 96;

	static @Nullable Etat rapport;
	static boolean enCours, detail, guide, copie;
	/** Le joueur a demandé à voir les remarques, jusqu'à la prochaine vérification. */
	private static boolean remarques;
	private static List<Integer> vues = List.of();
	private static List<Dessin.Op> dessinEcran = List.of();
	private static int dessinTick = -1;
	static int avance, annulables, choisie = -1, confirme, defil;
	static @Nullable Ouvert ouvert;
	private static @Nullable Component refus;
	private static String refusTitre = "interface.refus_titre";
	private static @Nullable VuePanne reparee;
	/** La dernière réparation s'annule : « Annuler » sur la carte « Réparé » ne défait jamais celle d'avant. */
	private static boolean reparationAnnulable;
	private static @Nullable Attente attente;
	private static @Nullable Geste aEnvoyer, dernier;
	/** Un rapport plus ancien que ce numéro répond à une demande remplacée. */
	private static int attendue;
	/** Le bloc mis dans la main pour le guidage, une seule fois chacun. */
	private static @Nullable Item donne;
	private static @Nullable ClientLevel niveau;
	private static int version, horloge, dernierEnvoi = -100, depuisEnvoi, avantReprise;
	private static boolean enMain, poseFaite, outilRange, droitServi, dit;
	/** Instants (ms) pour l'aide, le balayage et la ligne passagère. */
	static long aideDepuis, balayageDepuis, messageDepuis;
	static @Nullable String message;

	static String t(String cle, Object... a) { return Textes.t(cle, a).getString(); }
	static long maintenant() { return net.minecraft.util.Util.getMillis(); }

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(Etat.TYPE, (e, c) -> recevoir(e));
		ClientPlayNetworking.registerGlobalReceiver(Reponse.TYPE, (r, c) -> repondu(r));
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> { oublier(); dit = false; niveau = null; }));
		ClientTickEvents.END_CLIENT_TICK.register(DepanneurClient::tick);
		DepanneurHud.init();
		DepanneurMonde.init();
	}

	private static void oublier() {
		rapport = null; vues = List.of(); dessinTick = -1; enCours = detail = guide = copie = poseFaite = enMain = remarques = false; ouvert = null; refus = null; reparee = null; attente = null; aEnvoyer = dernier = null; message = null; donne = null; attendue = 0;
		choisie = -1; version = avance = annulables = confirme = defil = 0; aideDepuis = balayageDepuis = 0; dernierEnvoi = -100;
	}

	// ---- ce que les affichages lisent

	static boolean permis(@Nullable LocalPlayer p) { return p != null && !p.isSpectator() && (p.isCreative() || p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)); }
	/** Dépanneur en main, chez quelqu'un qui a le droit de s'en servir. */
	public static boolean enMain(Minecraft mc) { return permis(mc.player) && Outil.enMain(mc.player); }
	static boolean serveur() { return ClientPlayNetworking.canSend(Geste.TYPE); }
	/** Nos affichages ont quelque chose à montrer : outil en main, ou joueur qu'on guide. */
	static boolean actif(Minecraft mc) { return mc.level != null && (enMain(mc) || guide && permis(mc.player)); }

	private static List<Choix.P> faits(List<VuePanne> l) { return l.stream().map(p -> new Choix.P(p.cle(), p.sujet(), p.grille(), p.gravite() == Gravite.NOTE)).toList(); }
	/** Numéros des pannes montrées, relevés une fois par rapport. */
	static List<Integer> visibles() { return vues; }
	/** Remarques reçues mais pas montrées : à dire, sinon « aucune panne » ferait croire que tout va bien. */
	static List<VuePanne> cachees() {
		if (rapport == null) return List.of();
		List<VuePanne> l = new ArrayList<>();
		for (int i = 0; i < rapport.pannes().size(); i++) if (!vues.contains(i)) l.add(rapport.pannes().get(i));
		return l;
	}
	/** « Aucune panne », et les remarques s'il y en a. */
	static String sansPanne() {
		int n = cachees().size();
		String s = t(annulables > 0 ? "interface.plus_de_panne" : "interface.aucune");
		if (rapport != null && !rapport.nonControlees().isEmpty()) return t(rapport.nonControlees().size() == 1 ? "interface.partiel" : "interface.partiels", s, rapport.nonControlees().size());
		return n == 0 ? s : t(n == 1 ? "interface.avec_remarque" : "interface.avec_remarques", s, n);
	}
	/** Réponse de « Décollage » reçue. */
	static @Nullable VueVol vol() { return rapport == null ? null : rapport.vol().orElse(null); }
	/** On regarde le verdict, pas une panne : aucun dessin dans le monde. */
	static boolean enVol() { return vol() != null && (ouvert == Ouvert.VOL || ouvert == null && !guide && !enCours); }
	static String verdict(VueVol v) { return t("decollage." + v.verdict().name().toLowerCase(Locale.ROOT)); }
	static String icone(VueVol v) { return switch (v.verdict()) { case PRET -> "ok"; case BLOQUE -> "non"; case PARTIEL -> "q"; default -> "mais"; }; }
	static int couleur(VueVol v) { return switch (v.verdict()) { case PRET -> Dessin.VERT; case BLOQUE -> Dessin.ROUGE; default -> Dessin.ORANGE; }; }

	static @Nullable VuePanne montree() { return rapport != null && !enVol() && visibles().contains(choisie) ? rapport.pannes().get(choisie) : null; }
	static int couleur(VuePanne p) { return switch (p.gravite()) { case PANNE -> Dessin.ROUGE; case ATTENTION -> Dessin.ORANGE; case NOTE -> Dessin.ETEINT; }; }
	static String icone(Famille f) { return f.name().toLowerCase(Locale.ROOT); }

	/** La case d'une grille dans le monde, à cette image. null : vaisseau pas là. */
	static @Nullable Repere repere(int grille, float pt) {
		if (grille < 0) return v -> v;
		Minecraft mc = Minecraft.getInstance();
		ShipEntity s = mc.level == null ? null : ShipManager.get(mc.level).byId(grille);
		if (s == null) return null;
		var pose = s.getClientExtension() instanceof ClientShipState e ? e.renderTransform(pt) : s.getTransform();
		return pose::toWorld;
	}
	interface Repere { Vec3 monde(Vec3 local); }

	/** Ce qu'il y a dans la case d'une grille ; null : vaisseau pas là. */
	static @Nullable BlockState etat(int grille, BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		if (grille < 0) return mc.level.getBlockState(pos);
		ShipEntity s = ShipManager.get(mc.level).byId(grille);
		return s == null ? null : s.getBlockState(pos);
	}

	static String distance(VuePanne p) {
		Repere r = repere(p.grille(), 1);
		LocalPlayer j = Minecraft.getInstance().player;
		return r == null || j == null ? "" : t("interface.metres", Math.round(j.getEyePosition().distanceTo(r.monde(Vec3.atCenterOf(p.cible())))));
	}

	/** Le remède qui pose des blocs : ceux qu'on montre en bleu. */
	static List<VuePose> poses(@Nullable VuePanne p) {
		if (p != null) for (VueRemede r : p.remedes()) if (!r.poses().isEmpty()) return r.poses();
		return List.of();
	}

	static String texteGuide() {
		List<VuePose> poses = poses(montree());
		if (poseFaite) return t("interface.reprendre");
		return poses.size() == 1 ? t("interface.guide.un", poses.getFirst().etat().getBlock().getName()) : t("interface.guide.plusieurs", poses.size());
	}

	// ---- gestes

	private static boolean libre(Minecraft mc) { return mc.gui.screen() == null && enMain(mc); }

	private static boolean sansServeur(Minecraft mc) {
		if (serveur()) return false;
		if (!dit && mc.player != null) mc.player.sendSystemMessage(Textes.t("interface.sans_serveur"));
		dit = true;
		return true;
	}

	/** Vrai : clic pris ici, avant l'action du bloc. */
	public static boolean clicDroit(Minecraft mc) {
		if (!libre(mc) || sansServeur(mc)) return false;
		if (!droitServi) {
			droitServi = true;
			if (mc.hasShiftDown()) ouvrir(Ouvert.OPTIONS);
			else verifier(mc, Paquets.TOUT);
		}
		return true;
	}

	/** Vrai : clic pris ici. Outil en main, le clic gauche ne casse jamais rien. */
	public static boolean clicGauche(Minecraft mc) {
		if (!libre(mc)) return false;
		if (sansServeur(mc)) return true;
		if (guide) guide = poseFaite = false;
		else if (enVol()) ouvrir(Ouvert.VOL);
		else if (rapport != null && !enCours) ouvrir(montree() != null ? Ouvert.FICHE : Ouvert.RIEN);
		return true;
	}

	/** Vrai : crans pris ici (Maj + molette, la case de la barre ne change pas). */
	public static boolean molette(int crans) {
		Minecraft mc = Minecraft.getInstance();
		// Pendant une vérification aussi : le cran ne doit pas faire lâcher l'outil.
		if (!libre(mc) || !mc.hasShiftDown() || rapport == null || visibles().isEmpty()) return false;
		tourner(crans < 0 ? 1 : -1);
		return true;
	}

	static void tourner(int sens) {
		if (rapport == null || enCours) return;
		boolean verdict = enVol();
		int i = Choix.tourner(visibles(), choisie, sens);
		if (i < 0) return;
		choisie = i; detail = guide = poseFaite = false; confirme = defil = 0;
		if (ouvert != null || verdict) ouvert = Ouvert.FICHE;
		montrer();
	}

	private static @Nullable Geste viser(Minecraft mc, int famille) {
		LocalPlayer p = mc.player;
		Vec3 oeil = ShipAttachable.isAttached(p) ? ShipCameraFrame.eyePosition(p, 1.0F, p.getEyeHeight()) : p.getEyePosition();
		ShipRaycast.Hit hit = ShipManager.get(p.level()).raycast(oeil, oeil.add(p.getViewVector(1).scale(PORTEE))).orElse(null);
		HitResult monde = p.pick(PORTEE, 1, false);
		if (monde instanceof BlockHitResult b && monde.getType() != HitResult.Type.MISS && (hit == null || monde.getLocation().distanceTo(oeil) <= hit.distance()))
			return new Geste(Action.VERIFIER, -1, b.getBlockPos(), famille, 0, 0, 0);
		return hit == null ? null : new Geste(Action.VERIFIER, hit.ship().getId(), hit.localPos(), famille, 0, 0, 0);
	}

	static void verifier(Minecraft mc, int famille) {
		Geste g = viser(mc, famille);
		// Choisi dans les options sans rien viser : la construction déjà vérifiée.
		if (g == null && famille != Paquets.TOUT && rapport != null) g = new Geste(Action.VERIFIER, rapport.grille(), rapport.pos(), famille, 0, 0, 0);
		ouvert = null;
		if (g == null) { message = t("interface.vise"); messageDepuis = maintenant(); montrer(); return; }
		remarques = false;
		enCours = true; avance = 0; attente = null; reparee = null; refus = null; message = null; guide = poseFaite = detail = false; confirme = defil = 0;
		balayageDepuis = maintenant();
		attendue = version + 1;
		envoyer(g);
		montrer();
	}

	private static void envoyer(Geste g) {
		depuisEnvoi = 0;
		dernier = g;
		if (horloge - dernierEnvoi < ENTRE_DEUX) { aEnvoyer = g; return; }
		dernierEnvoi = horloge; aEnvoyer = null;
		ClientPlayNetworking.send(g);
	}

	private static void ouvrir(Ouvert o) {
		ouvert = o; detail = copie = guide = poseFaite = false; confirme = defil = 0;
		montrer();
	}

	/** Ouvre ou ferme la carte à l'écran selon l'état. */
	static void montrer() {
		Minecraft mc = Minecraft.getInstance();
		boolean carte = mc.gui.screen() instanceof CarteEcran;
		if (ouvert != null && !carte) {
			if (mc.gui.screen() == null && enMain(mc)) mc.gui.setScreen(new CarteEcran());
			else ouvert = null;
		} else if (ouvert == null && carte) mc.gui.setScreen(null);
	}

	static void fermer() { ouvert = null; detail = false; confirme = defil = 0; montrer(); }

	/** Un bouton de la carte. */
	static void agir(String action) {
		Minecraft mc = Minecraft.getInstance();
		VuePanne p = montree();
		int deux = action.indexOf(':'), n = deux < 0 ? 0 : Integer.parseInt(action.substring(deux + 1));
		switch (deux < 0 ? action : action.substring(0, deux)) {
			case "fermer" -> fermer();
			case "detail" -> { detail = !detail; defil = 0; }
			case "famille" -> verifier(mc, n);
			case "decollage" -> verifier(mc, Paquets.DECOLLAGE);
			case "point" -> { choisie = n; ouvrir(Ouvert.FICHE); }
			case "retour" -> { choisie = -1; reparee = null; ouvrir(Ouvert.VOL); }
			case "assembler" -> { choisie = n; ouvrir(Ouvert.FICHE); confirme = 1; }
			case "remede" -> { confirme = n + 1; detail = false; defil = 0; }
			case "non" -> { confirme = 0; defil = 0; if (vol() != null && vol().verdict() == Decollage.Verdict.A_ASSEMBLER && choisie == vol().assembler()) agir("retour"); }
			case "oui" -> {
				if (p == null || confirme < 1 || enCours) return;
				envoyer(new Geste(Action.REPARER, rapport.grille(), rapport.pos(), rapport.famille(), rapport.version(), choisie, confirme - 1));
				attente = new Attente(Action.REPARER, p, Set.of()); enCours = true; avance = 0; confirme = defil = 0; detail = false;
				balayageDepuis = maintenant();
			}
			case "annuler" -> {
				if (rapport == null || enCours) return;
				envoyer(new Geste(Action.ANNULER, rapport.grille(), rapport.pos(), rapport.famille(), version, 0, 0));
				attente = new Attente(Action.ANNULER, p, faits(rapport.pannes()).stream().map(Choix.P::cle).collect(Collectors.toSet()));
				enCours = true; avance = 0; reparee = null; ouvert = Ouvert.FICHE; confirme = defil = 0; detail = false;
			}
			case "guide" -> { ouvert = null; guide = true; donne = null; poseFaite = outilRange = detail = false; confirme = 0; montrer(); }
			case "suivante" -> { ouvert = Ouvert.FICHE; reparee = null; detail = false; confirme = defil = 0; }
			case "remarques" -> {
				if (rapport == null || enCours) return;
				remarques = true;
				vues = Choix.visibles(faits(rapport.pannes()), rapport.famille(), true);
				choisie = vues.isEmpty() ? -1 : vues.getFirst();
				reparee = null;
				ouvrir(choisie < 0 ? Ouvert.RIEN : Ouvert.FICHE);
			}
			case "copier" -> { mc.keyboardHandler.setClipboard(texteRapport()); copie = true; }
			default -> {}
		}
	}

	// ---- réponses du serveur

	private static void recevoir(Etat e) {
		if (Choix.perime(Math.max(version, attendue), e.version())) return;
		version = e.version(); annulables = e.annulables(); depuisEnvoi = 0;
		if (e.phase() == Phase.EN_COURS) { enCours = true; avance = e.avance(); return; }
		String avant = montree() == null ? "" : montree().cle();
		Attente a = attente;
		rapport = e; enCours = guide = poseFaite = copie = detail = false; attente = null; confirme = defil = 0; reparee = null;
		List<Choix.P> pannes = faits(e.pannes());
		List<Integer> v = vues = e.vol().isPresent() ? e.vol().get().lignes().stream().map(LigneVol::panne).toList() : Choix.visibles(pannes, e.famille(), remarques);
		if (a != null && a.action != Action.ANNULER && a.panne != null) {
			Choix.Suite s = Choix.apresReparation(pannes, v, faits(List.of(a.panne)).getFirst());
			choisie = s.index();
			if (s.repare()) reparee = a.panne;
			ouvert = s.repare() ? Ouvert.REPARE : Ouvert.FICHE;
			// Assemblé : ce que le joueur attend, c'est le nouveau verdict.
			if (s.repare() && e.vol().isPresent() && a.panne.code().equals("assem.pas_assemble")) { choisie = -1; reparee = null; ouvert = Ouvert.VOL; }
		} else if (a != null) {
			choisie = Choix.apresAnnulation(pannes, v, a.avant, a.panne == null ? "" : a.panne.cle());
			ouvert = choisie < 0 ? Ouvert.RIEN : Ouvert.FICHE;
			if (e.vol().isPresent()) { choisie = -1; ouvert = Ouvert.VOL; }
		} else {
			choisie = e.vol().isPresent() ? -1 : Choix.garder(pannes, v, avant);
			ouvert = e.vol().isPresent() ? Ouvert.VOL : v.isEmpty() ? Ouvert.RIEN : null;
			aideDepuis = maintenant();
		}
		montrer();
	}

	private static void repondu(Reponse r) {
		annulables = r.annulables();
		if (r.action() == Action.REPARER) reparationAnnulable = r.annulable();
		if (r.refus().isEmpty()) return;
		// Le geste est passé, seule la vérification qui suit est refusée.
		refusTitre = r.action() == Action.VERIFIER && attente != null ? "interface.pas_reverifie" : "interface.refus_titre";
		refus = r.refus().get(); enCours = false; attente = null; guide = poseFaite = false; attendue = 0;
		ouvrir(Ouvert.REFUS);
		if (ouvert == null) { message = refus.getString(); messageDepuis = maintenant(); }
	}

	// ---- à chaque tick

	private static void tick(Minecraft mc) {
		horloge++;
		if (mc.level != niveau) { niveau = mc.level; oublier(); }
		if (mc.player == null || mc.level == null) return;
		if (!mc.options.keyUse.isDown()) droitServi = false;
		boolean main = enMain(mc);
		if (main && !enMain) {
			// Reprendre l'outil arrête le guidage, sauf si c'est nous qui le remettons en main après la pose.
			if (guide && outilRange && !poseFaite) guide = false;
			aideDepuis = maintenant();
			sansServeur(mc);
		}
		if (!main) { if (guide) outilRange = true; else confirme = 0; detail = false; ouvert = null; }
		enMain = main;
		if (mc.gui.screen() != null && !(mc.gui.screen() instanceof CarteEcran)) { ouvert = null; confirme = 0; detail = false; }
		montrer();
		if (aEnvoyer != null) envoyer(aEnvoyer);
		// Réponse jamais venue : on ne reste pas bloqué.
		else if (enCours) {
			depuisEnvoi++;
			// Le serveur oublie un geste trop rapproché quand il rame : une vérification se redemande sans risque.
			if (depuisEnvoi == RELANCE && dernier != null && (dernier.action() == Action.VERIFIER || dernier.action() == Action.REVERIFIER)) ClientPlayNetworking.send(dernier);
			if (depuisEnvoi > PATIENCE) { enCours = false; attente = null; attendue = 0; message = t("interface.sans_reponse"); messageDepuis = maintenant(); }
		}
		if (guide) guider(mc);
	}

	private static void guider(Minecraft mc) {
		VuePanne p = montree();
		List<VuePose> poses = poses(p);
		if (poses.isEmpty()) { guide = false; return; }
		if (!poseFaite) {
			if (horloge % 4 != 0) return;
			ShipEntity s = p.grille() < 0 ? null : ShipManager.get(mc.level).byId(p.grille());
			if (p.grille() >= 0 && s == null) return;
			for (VuePose pose : poses) {
				var etat = s == null ? mc.level.getBlockState(pose.pos()) : s.getBlockState(pose.pos());
				if (etat.isAir() || etat.canBeReplaced()) { donner(mc, pose.etat().getBlock().asItem()); return; }
				// Posé en squelette à l'outil de construction : attendre la soudure avant de reprendre l'outil.
				if (etat.is(pose.etat().getBlock()) && !com.spacecraft.grid.construction.BuildStage.isOperational(etat)) return;
			}
			poseFaite = true; avantReprise = 30;
			return;
		}
		if (avantReprise > 0) {
			// L'outil revient en main tout seul ; le serveur refuse de revérifier sans lui, et laisse le jeu recalculer.
			if (avantReprise-- == 30 && mc.gui.screen() == null) for (int i = 0; i < 9; i++) if (Outil.est(mc.player.getInventory().getItem(i))) { mc.player.getInventory().setSelectedSlot(i); break; }
			return;
		}
		if (!enMain(mc)) return;
		envoyer(new Geste(Action.REVERIFIER, rapport.grille(), rapport.pos(), rapport.famille(), version, 0, 0));
		attente = new Attente(Action.REVERIFIER, p, Set.of()); enCours = true; avance = 0; guide = poseFaite = false; ouvert = Ouvert.FICHE;
		balayageDepuis = maintenant();
		montrer();
	}

	/** En créatif, le bloc à poser arrive dans la main, comme au clic molette ; rien n'est écrasé. */
	private static void donner(Minecraft mc, Item bloc) {
		LocalPlayer j = mc.player;
		if (bloc == donne || bloc == Items.AIR || mc.gui.screen() != null || mc.gameMode == null || !j.isCreative()) return;
		donne = bloc;
		Inventory sac = j.getInventory();
		int ici = -1;
		for (int i = 0; i < 9 && ici < 0; i++) if (sac.getItem(i).is(bloc)) ici = i;
		if (ici >= 0) { sac.setSelectedSlot(ici); return; }
		for (int i = 0; i < 9 && ici < 0; i++) if (sac.getItem((sac.getSelectedSlot() + i) % 9).isEmpty()) ici = (sac.getSelectedSlot() + i) % 9;
		if (ici < 0) {
			// Barre pleine : la case voisine de l'outil part dans le sac ; sac plein aussi, on ne touche à rien.
			int range = sac.getFreeSlot();
			if (range < 0) return;
			ici = (sac.getSelectedSlot() + 1) % 9;
			ItemStack ancien = sac.getItem(ici).copy();
			sac.setItem(range, ancien);
			mc.gameMode.handleCreativeModeItemAdd(ancien, range);
		}
		ItemStack pile = new ItemStack(bloc);
		sac.setItem(ici, pile);
		mc.gameMode.handleCreativeModeItemAdd(pile, 36 + ici);
		sac.setSelectedSlot(ici);
	}

	// ---- la carte

	static CarteMise.@Nullable Carte carte() {
		if (ouvert == null) return null;
		List<CarteMise.Par> corps = new ArrayList<>(), plus = new ArrayList<>();
		List<CarteMise.Bouton> boutons = new ArrayList<>();
		var fermer = new CarteMise.Bouton(t("interface.fermer"), "fermer", false);
		if (ouvert == Ouvert.OPTIONS) {
			Set<Famille> mal = rapport == null ? Set.of() : rapport.pannes().stream().filter(p -> p.gravite() != Gravite.NOTE).map(VuePanne::famille).collect(Collectors.toSet());
			return new CarteMise.Carte("q", Dessin.CYAN, t("interface.options"), null, List.of(), List.of(), null, List.of(), List.of(),
				java.util.Arrays.stream(Famille.values()).map(f -> new CarteMise.Fam(icone(f), f.nom().getString(), mal.contains(f))).toList()).avec(new CarteMise.Bandeau(t("decollage.nom"), t("decollage.question")));
		}
		if (ouvert == Ouvert.REFUS) {
			corps.add(new CarteMise.Par(refus == null ? "" : refus.getString(), CarteMise.Genre.REFUS));
			return simple("q", Dessin.ORANGE, t(refusTitre), corps, List.of(fermer));
		}
		VuePanne p = montree();
		if (enCours) {
			corps.add(new CarteMise.Par(avance > 0 ? t("interface.verification", avance) : t("interface.attente"), CarteMise.Genre.SUR));
			return simple(p == null ? "q" : icone(p.famille()), p == null ? Dessin.CYAN : couleur(p), p == null ? t("interface.attente") : p.titre().getString(), corps, List.of(fermer));
		}
		if (rapport == null) return null;
		if (ouvert == Ouvert.VOL && vol() != null) return carteVol(vol());
		boolean retour = vol() != null;
		var annuler = new CarteMise.Bouton(t("interface.annuler"), "annuler", false);
		var defaire = new CarteMise.Bouton(t("interface.defaire"), "annuler", false);
		if (ouvert == Ouvert.REPARE && reparee != null) {
			corps.add(new CarteMise.Par(reparee.texteRepare().map(Component::getString).orElseGet(() -> t("interface.repare_texte")), CarteMise.Genre.TEXTE));
			boutons.add(retour ? new CarteMise.Bouton(t("decollage.nom"), "retour", true) : p != null ? new CarteMise.Bouton(t("interface.suivante"), "suivante", true) : new CarteMise.Bouton(t("interface.termine"), "fermer", true));
			if (annulables > 0 && reparationAnnulable) boutons.add(annuler);
			return simple("ok", Dessin.VERT, reparee.titreRepare().map(Component::getString).orElseGet(() -> t("interface.repare")), corps, boutons);
		}
		String lien = detail ? t("interface.moins") : t("interface.plus");
		if (ouvert == Ouvert.RIEN || p == null) {
			Famille f = rapport.famille() < 0 ? null : Famille.values()[rapport.famille()];
			boolean controle = !rapport.controlees().isEmpty();
			List<VuePanne> notes = cachees();
			corps.add(new CarteMise.Par(!controle ? t("interface.rien_du_tout") : notes.isEmpty() ? t("interface.rien") : t(notes.size() == 1 ? "interface.rien_remarque" : "interface.rien_remarques", notes.size()), CarteMise.Genre.TEXTE));
			for (VuePanne n : notes.subList(0, Math.min(3, notes.size()))) corps.add(new CarteMise.Par("- " + n.titre().getString(), CarteMise.Genre.SUR));
			for (var n : rapport.nonControlees()) corps.add(new CarteMise.Par(t("interface.pas_controle", Famille.values()[n.famille()].nom(), n.raison()), CarteMise.Genre.REFUS));
			if (notes.isEmpty()) corps.add(new CarteMise.Par(t(f == null ? "interface.rien_geste" : "interface.rien_autres"), f == null ? CarteMise.Genre.GESTE : CarteMise.Genre.SUR));
			if (!notes.isEmpty()) boutons.add(new CarteMise.Bouton(t("interface.voir_remarques"), "remarques", true));
			boutons.add(new CarteMise.Bouton(t(copie ? "interface.copie" : "interface.copier"), "copier", notes.isEmpty()));
			if (annulables > 0) boutons.add(defaire);
			boutons.add(fermer);
			if (detail) { plus.add(new CarteMise.Par(t("interface.rapport.sans"), CarteMise.Genre.SUR)); plus.add(new CarteMise.Par(texteRapport(), CarteMise.Genre.SUR)); }
			return new CarteMise.Carte(f == null ? controle ? "ok" : "q" : icone(f), controle ? Dessin.VERT : Dessin.ORANGE, f == null ? t("interface.rien_titre") : f.nom().getString(),
				lien, corps, List.of(), detail ? plus : null, List.of(), boutons, null);
		}
		if (confirme > 0 && confirme <= p.remedes().size()) {
			VueRemede r = p.remedes().get(confirme - 1);
			corps.add(new CarteMise.Par(r.question().getString(), CarteMise.Genre.TEXTE));
			String suite = r.suite().map(Component::getString).orElse("");
			if (suite.isEmpty() && !r.poses().isEmpty()) suite = t(Minecraft.getInstance().player.isCreative() ? "interface.gratuit" : "interface.payant");
			if (!suite.isEmpty()) corps.add(new CarteMise.Par(suite, CarteMise.Genre.SUR));
			boutons.add(new CarteMise.Bouton(t("interface.oui", r.bouton().getString().toLowerCase(Locale.ROOT)), "oui", true));
			boutons.add(new CarteMise.Bouton(t("interface.non"), "non", false));
			return new CarteMise.Carte(icone(p.famille()), couleur(p), p.titre().getString(), null, corps, r.code(), null, List.of(), boutons, null).avecRetour(retour);
		}
		corps.add(new CarteMise.Par(p.cause().getString(), CarteMise.Genre.TEXTE));
		p.geste().ifPresent(g -> corps.add(new CarteMise.Par(g.getString(), CarteMise.Genre.GESTE)));
		for (int i = 0; i < p.remedes().size(); i++) {
			boutons.add(new CarteMise.Bouton(p.remedes().get(i).bouton().getString(), "remede:" + i, i == 0));
			if (i == 0 && !poses(p).isEmpty()) boutons.add(new CarteMise.Bouton(t("interface.guider"), "guide", false));
		}
		if (annulables > 0) boutons.add(defaire);
		int notes = retour ? 0 : cachees().size();
		boolean aDetail = p.detail().isPresent() || rapport.coupees() > 0 || notes > 0 || !rapport.nonControlees().isEmpty();
		if (detail) {
			p.detail().ifPresent(d -> plus.add(new CarteMise.Par(d.getString(), CarteMise.Genre.SUR)));
			if (notes > 0) plus.add(new CarteMise.Par(t(notes == 1 ? "interface.aussi_remarque" : "interface.aussi_remarques", notes), CarteMise.Genre.SUR));
			for (var n : rapport.nonControlees()) plus.add(new CarteMise.Par(t("interface.pas_controle", Famille.values()[n.famille()].nom(), n.raison()), CarteMise.Genre.REFUS));
			if (rapport.coupees() > 0) plus.add(new CarteMise.Par(t("interface.coupees", rapport.coupees()), CarteMise.Genre.SUR));
		}
		return new CarteMise.Carte(icone(p.famille()), couleur(p), p.titre().getString(), aDetail ? lien : null, corps, List.of(), detail ? plus : null, p.programme(), boutons, null).avecRetour(retour);
	}

	private static CarteMise.Carte carteVol(VueVol v) {
		boolean pret = v.verdict() == Decollage.Verdict.PRET, base = v.verdict() == Decollage.Verdict.A_ASSEMBLER, partiel = v.verdict() == Decollage.Verdict.PARTIEL;
		List<CarteMise.PointVol> lignes = new ArrayList<>();
		if (partiel) for (Component c : v.nonVus()) lignes.add(new CarteMise.PointVol("q", Dessin.ORANGE, c.getString(), null));
		for (LigneVol l : v.lignes()) lignes.add(new CarteMise.PointVol(l.bloque() ? "non" : "mais", l.bloque() ? Dessin.ROUGE : Dessin.ORANGE, rapport.pannes().get(l.panne()).titre().getString(), base && l.panne() == v.assembler() ? null : "point:" + l.panne()));
		// Bloqué, et une partie pas lue : le dire aussi, il peut manquer un point.
		if (!partiel) for (Component c : v.nonVus()) lignes.add(new CarteMise.PointVol("q", Dessin.ORANGE, c.getString(), null));
		String phrase = partiel ? t(v.chiffres().isEmpty() ? "decollage.reste_lu.sans_poussee" : "decollage.reste_lu") : base ? t(suitePrete(v) ? "decollage.ensuite.pret" : "decollage.ensuite.mais") : "";
		List<String> bons = new ArrayList<>();
		for (int i = 0; i < v.points().size(); i++) if (v.points().get(i) == Decollage.Etat.BON) bons.add(t("decollage.point." + Decollage.Point.values()[i].name().toLowerCase(Locale.ROOT)));
		List<CarteMise.Nombre> nombres = partiel ? List.of() : v.chiffres().stream().map(c -> new CarteMise.Nombre(c.nom().getString(), c.valeur().getString(), c.ton() == 1 ? Dessin.ROUGE : c.ton() == 2 ? Dessin.ORANGE : Dessin.TEXTE)).toList();
		String reste = pret || partiel || bons.isEmpty() ? "" : t(bons.size() == 1 ? "decollage.autre_bon" : "decollage.autres_bons", bons.size());
		List<CarteMise.Bouton> boutons = new ArrayList<>();
		if (base && v.assembler() >= 0 && !rapport.pannes().get(v.assembler()).remedes().isEmpty()) boutons.add(new CarteMise.Bouton(rapport.pannes().get(v.assembler()).remedes().getFirst().bouton().getString(), "assembler:" + v.assembler(), true));
		if (annulables > 0) boutons.add(new CarteMise.Bouton(t("interface.defaire"), "annuler", false));
		return simple(icone(v), couleur(v), verdict(v), List.of(), boutons).avec(new CarteMise.Vol(lignes, phrase, partiel ? Dessin.GRIS : suitePrete(v) ? Dessin.VERT : Dessin.ORANGE, pret ? bons : List.of(), nombres, reste));
	}

	/** Base à assembler : rien d'autre à revoir ensuite. */
	private static boolean suitePrete(VueVol v) { return v.lignes().size() <= 1; }

	private static EcranMise.Vue ecranVol(VueVol v) {
		int bloque = (int) v.lignes().stream().filter(LigneVol::bloque).count(), n = v.lignes().size(), non = v.nonVus().size();
		String dessous = switch (v.verdict()) {
			case PRET -> "";
			case MAIS -> t(n == 1 ? "decollage.ecran.mais_un" : "decollage.ecran.mais_des", n);
			case BLOQUE -> t(bloque == 1 ? "decollage.ecran.un" : "decollage.ecran.des", bloque);
			case A_ASSEMBLER -> t(suitePrete(v) ? "decollage.ecran.puis_pret" : "decollage.ecran.puis_mais");
			case PARTIEL -> t(non == 1 ? "decollage.ecran.partie" : "decollage.ecran.parties", non);
		};
		return new EcranMise.Vol(t("decollage.ecran.titre"), icone(v), couleur(v), t("decollage.ecran." + v.verdict().name().toLowerCase(Locale.ROOT)), dessous);
	}

	private static CarteMise.Carte simple(String icone, int couleur, String titre, List<CarteMise.Par> corps, List<CarteMise.Bouton> boutons) {
		return new CarteMise.Carte(icone, couleur, titre, null, corps, List.of(), null, List.of(), boutons, null);
	}

	private static String version(String mod) { return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?"); }

	/** À envoyer à l'auteur : ni pseudo, ni position, ni nom donné par un joueur. */
	static String texteRapport() {
		List<String> l = new ArrayList<>();
		l.add(t("interface.rapport.tete", version("sc_creatif"), version("spacecraft"), version("minecraft")));
		if (rapport == null) return Choix.rapport(l);
		for (Component c : rapport.chiffres()) l.add(c.getString());
		if (vol() != null) l.add(t("decollage.nom") + " : " + verdict(vol()));
		if (rapport.pannes().isEmpty()) l.add(t("interface.rapport.aucune"));
		for (VuePanne p : rapport.pannes()) l.add(t("interface.rapport.panne", p.titre(), p.code()));
		l.add(t("interface.rapport.controle", rapport.controlees().size(), rapport.controlees().stream().map(i -> Famille.values()[i].nom().getString()).collect(Collectors.joining(", "))));
		for (var n : rapport.nonControlees()) l.add(t("interface.pas_controle", Famille.values()[n.famille()].nom(), n.raison()));
		return Choix.rapport(l);
	}

	// ---- l'écran de l'outil

	/** Refait une fois par tick au plus, pas à chaque image. */
	static List<Dessin.Op> dessinEcran() {
		if (dessinTick != horloge) { dessinTick = horloge; dessinEcran = EcranMise.placer(ecran(), Minecraft.getInstance().font::width); }
		return dessinEcran;
	}

	private static EcranMise.Vue ecran() {
		String nom = t("interface.ecran.nom");
		int titre = 0xffc9f6ff;
		if (!serveur()) return new EcranMise.Message(nom, titre, t("interface.ecran.pas_sur"), Dessin.ORANGE, 30, t("interface.ecran.ce_serveur"), 30);
		if (enCours) return new EcranMise.Avance(t("interface.ecran.verification"), avance);
		if (rapport == null) return new EcranMise.Message(nom, titre, t("interface.clic_droit"), Dessin.CYAN, 32, t("interface.tout_verifier"), 28);
		if (enVol()) return ecranVol(vol());
		List<Integer> v = visibles();
		VuePanne p = montree();
		if (v.isEmpty()) {
			if (rapport.controlees().isEmpty()) return new EcranMise.Message(nom, titre, t("interface.clic_gauche"), Dessin.CYAN, 32, t("interface.solution"), 28);
			if (!rapport.nonControlees().isEmpty()) return new EcranMise.Message(nom, titre, t("interface.ecran.controle"), Dessin.ORANGE, 32, t("interface.ecran.incomplet"), 28);
			int notes = cachees().size();
			return new EcranMise.Saine(t(reparee != null ? "interface.ecran.toutes" : "interface.ecran.aucune"), notes == 0 ? "" : t(notes == 1 ? "interface.ecran.compte_remarque" : "interface.ecran.compte_remarques", notes));
		}
		boolean notes = v.stream().allMatch(i -> rapport.pannes().get(i).gravite() == Gravite.NOTE);
		if (rapport.famille() >= 0 && v.size() == 1 && p != null)
			return new EcranMise.Une(p.court().getString().toUpperCase(Locale.ROOT), icone(p.famille()), couleur(p), t(notes ? "interface.ecran.compte_remarque" : "interface.ecran.compte_une", 1), distance(p));
		return new EcranMise.Liste(t(notes ? v.size() > 1 ? "interface.ecran.remarques" : "interface.ecran.remarque" : v.size() > 1 ? "interface.ecran.des" : "interface.ecran.une", v.size()), titre,
			v.stream().map(i -> rapport.pannes().get(i)).map(q -> new EcranMise.Rang(icone(q.famille()), couleur(q), q.court().getString(), distance(q))).toList(), v.indexOf(choisie));
	}
}
