package fr.scaddons.creatif.depanneur;

import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.staticgrid.StaticGridManager;
import com.spacecraft.ship.ShipEntity;
import fr.scaddons.creatif.depanneur.Paquets.Action;
import fr.scaddons.creatif.depanneur.Paquets.Etat;
import fr.scaddons.creatif.depanneur.Paquets.Geste;
import fr.scaddons.creatif.depanneur.Paquets.Phase;
import fr.scaddons.creatif.depanneur.Paquets.Reponse;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Le Dépanneur côté serveur : reçoit les gestes, vérifie un peu à chaque tick, répare, annule. Rien ne tourne sans clic. */
public final class Depanneur {
	private Depanneur() {}
	/** Par tick, pour tous les joueurs ensemble (règle de l'Optimiseur). */
	public static final long BUDGET = 500_000L;
	/** Après une réparation, laisser le jeu recalculer l'air, la masse et les réseaux avant de revérifier (ticks). */
	static final int ATTENTE = 24;
	private static final int ENTRE_DEUX = 8, ANNULATIONS_MAX = 16;

	private static final class Session {
		int grille; BlockPos pos; @Nullable Famille famille; boolean decollage;
		@Nullable Verification enCours;
		@Nullable Verification derniere;
		List<Panne> pannes = List.of();
		int version, dernierGeste = -100, reprise = -1, avanceDite;
		final ArrayDeque<Faite> annulations = new ArrayDeque<>();
		/** Seulement celles de la construction vérifiée : « Annuler » n'en touche jamais une autre. */
		@Nullable Faite aAnnuler() { for (Faite x : annulations) if (x.ici) return x; return null; }
		int annulables() { int n = 0; for (Faite x : annulations) if (x.ici) n++; return n; }
		void viser(Remede.Cible c) { grille = c.grille(); pos = c.pos(); for (Faite x : annulations) x.ici = false; }
		/** Les bases au sol portent toutes le numéro -1 : c'est la case réparée qui dit laquelle. */
		void trier(GridContext ctx) { for (Faite x : annulations) x.ici = x.cible.grille() == grille && (grille >= 0 || x.monde == ctx.level() && ctx.grid().contains(x.cible.pos())); }
	}
	private static final Map<UUID, Session> SESSIONS = new LinkedHashMap<>();
	private static int tour;

	public static void enregistrer() {
		Paquets.enregistrer();
		ServerPlayNetworking.registerGlobalReceiver(Geste.TYPE, (g, c) -> geste(c.player(), g));
		ServerTickEvents.END_SERVER_TICK.register(Depanneur::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> SESSIONS.remove(h.player.getUUID()));
		ServerLifecycleEvents.SERVER_STARTED.register(Prechauffe::jouer);
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> SESSIONS.clear());
	}

	/** La grille demandée, à portée et permise ; sinon la raison dans {@code refus}. */
	private static @Nullable GridContext grille(ServerPlayer j, int grille, BlockPos pos, Component[] refus) {
		GridContext ctx = null;
		if (grille >= 0) ctx = j.level().getEntity(grille) instanceof ShipEntity s && !s.isRemoved() ? s.gridContext() : null;
		else if (j.level().isLoaded(pos)) { ctx = StaticGridManager.get(j.level()).contextAt(pos); if (!ctx.grid().contains(pos)) ctx = null; }
		if (ctx == null) { refus[0] = Textes.t(grille >= 0 ? "refus.disparu" : "refus.rien_vise"); return null; }
		refus[0] = Droits.loin(j, ctx, pos) ? Textes.t("refus.loin") : Droits.regarder(j, ctx, pos);
		return refus[0] == null ? ctx : null;
	}

	/** Une réparation annulable et la construction où elle a été faite. */
	private static final class Faite {
		final Remede.Cible cible; final net.minecraft.world.level.Level monde; final Annulation annulation; final java.util.function.@Nullable Supplier<Remede.Cible> retour;
		/** C'est la construction vérifiée en ce moment. */
		boolean ici = true;
		Faite(Remede.Cible cible, net.minecraft.world.level.Level monde, Annulation annulation, java.util.function.@Nullable Supplier<Remede.Cible> retour) { this.cible = cible; this.monde = monde; this.annulation = annulation; this.retour = retour; }
	}

	private static void geste(ServerPlayer j, Geste g) {
		if (g.action() == Action.FERMER) { SESSIONS.remove(j.getUUID()); return; }
		Component non = Droits.outil(j);
		if (non == null && !Outil.enMain(j)) non = Textes.t("refus.en_main");
		if (non != null) { repondre(j, g.action(), "", non, 0); return; }
		Session s = SESSIONS.computeIfAbsent(j.getUUID(), k -> new Session());
		int maintenant = j.level().getServer().getTickCount();
		if (maintenant - s.dernierGeste < ENTRE_DEUX && maintenant >= s.dernierGeste) return;
		s.dernierGeste = maintenant;
		switch (g.action()) {
			case VERIFIER -> { s.viser(new Remede.Cible(g.grille(), g.pos())); s.famille = g.famille() < 0 || g.famille() >= Famille.values().length ? null : Famille.values()[g.famille()]; s.decollage = g.famille() == Paquets.DECOLLAGE; demander(s, maintenant); }
			case REVERIFIER -> { if (s.pos == null) repondre(j, g.action(), "", Textes.t("refus.perime"), 0); else demander(s, maintenant); }
			case REPARER -> {
				Panne p = g.version() == s.version && g.panne() >= 0 && g.panne() < s.pannes.size() ? s.pannes.get(g.panne()) : null;
				if (p == null || s.derniere == null || g.remede() < 0 || g.remede() >= p.remedes.size()) { repondre(j, g.action(), "", Textes.t("refus.perime"), s.annulables()); return; }
				Remede.Resultat r;
				try { r = p.remedes.get(g.remede()).action().agir(j, s.derniere.vue(p.grille)); }
				catch (RuntimeException e) { org.slf4j.LoggerFactory.getLogger("sc_creatif").warn("Dépanneur : réparation {} échouée", p.code, e); r = Remede.Resultat.refus(Textes.t("erreur_interne", e.getClass().getSimpleName())); }
				if (r.refus() == null) {
					// Assemblée, la base est recréée : ses réparations d'avant ne s'annulent plus, on ne les propose plus.
					if (r.suivre() != null) { s.annulations.removeIf(x -> x.ici); s.viser(r.suivre()); }
					if (r.annulation() != null) { s.annulations.push(new Faite(new Remede.Cible(s.grille, s.pos), j.level(), r.annulation(), r.retour())); if (s.annulations.size() > ANNULATIONS_MAX) s.annulations.removeLast(); }
					relancer(s, maintenant);
				}
				if (ServerPlayNetworking.canSend(j, Reponse.TYPE)) ServerPlayNetworking.send(j, new Reponse(g.action(), p.cle(), Optional.ofNullable(r.refus()), s.annulables(), r.annulation() != null));
			}
			case ANNULER -> {
				Faite f = s.aAnnuler();
				Annulation a = f == null ? null : f.annulation;
				Component refus = a == null ? Textes.t("annuler.rien") : a.annuler(j);
				// Trop loin ou droit perdu : l'annulation reste possible ; bloc changé ou disparu : elle ne le sera plus jamais.
				if (a != null && (refus == null || Textes.est(refus, "annuler.change") || Textes.est(refus, "refus.disparu"))) s.annulations.remove(f);
				if (refus == null) { if (f.retour != null) s.viser(f.retour.get()); relancer(s, maintenant); }
				repondre(j, g.action(), "", refus, s.annulables());
			}
			default -> {}
		}
	}

	private static void relancer(Session s, int maintenant) { s.enCours = null; s.pannes = List.of(); s.version++; s.reprise = maintenant + ATTENTE; }

	/** Le lancement se fait dans le tick, avec le même budget que le reste. */
	private static void demander(Session s, int maintenant) { s.enCours = null; s.reprise = maintenant; }

	private static void lancer(ServerPlayer j, Session s) {
		s.reprise = -1; s.enCours = null;
		Component[] refus = {null};
		GridContext ctx = grille(j, s.grille, s.pos, refus);
		if (ctx == null) { repondre(j, Action.VERIFIER, "", refus[0], s.annulables()); return; }
		s.trier(ctx);
		s.version++; s.pannes = List.of(); s.avanceDite = 0;
		s.enCours = new Verification(j, ctx, s.pos, s.famille, s.decollage);
		envoyer(j, s, Phase.EN_COURS);
	}

	private static void tick(MinecraftServer serveur) {
		if (SESSIONS.isEmpty()) return;
		long fin = System.nanoTime() + BUDGET;
		List<UUID> ids = new ArrayList<>(SESSIONS.keySet());
		int n = ids.size();
		tour++;
		boolean lance = false;
		for (int i = 0; i < n; i++) {
			UUID id = ids.get(Math.floorMod(tour + i, n));
			Session s = SESSIONS.get(id);
			ServerPlayer j = serveur.getPlayerList().getPlayer(id);
			if (j == null) { SESSIONS.remove(id); continue; }
			// Un seul lancement par tick : les autres joueurs passent au tick suivant.
			if (s.reprise >= 0 && serveur.getTickCount() >= s.reprise) { if (lance || System.nanoTime() >= fin) continue; lance = true; lancer(j, s); }
			if (s.enCours == null || System.nanoTime() >= fin) continue;
			if (!s.enCours.valable()) { s.enCours = null; s.reprise = serveur.getTickCount() + ATTENTE; continue; }
			if (s.enCours.avancer(fin)) {
				s.derniere = s.enCours; s.enCours = null; s.pannes = s.derniere.pannes();
				envoyer(j, s, Phase.FINI);
			} else if (s.enCours.avance() >= s.avanceDite + 10) { s.avanceDite = s.enCours.avance(); envoyer(j, s, Phase.EN_COURS); }
		}
	}

	private static void envoyer(ServerPlayer j, Session s, Phase phase) {
		if (!ServerPlayNetworking.canSend(j, Etat.TYPE)) return;
		Rapport r = phase == Phase.FINI ? s.derniere.rapport : null;
		ServerPlayNetworking.send(j, new Etat(phase, s.version, s.grille, s.pos, s.decollage ? Paquets.DECOLLAGE : s.famille == null ? Paquets.TOUT : s.famille.ordinal(), r == null ? s.enCours.avance() : 100, s.annulables(),
			s.pannes.stream().map(Paquets::vue).toList(), r == null ? 0 : r.coupees(), r == null ? List.of() : r.controlees().stream().map(Enum::ordinal).toList(),
			r == null ? List.of() : r.nonControlees().entrySet().stream().map(e -> new Paquets.NonControlee(e.getKey().ordinal(), e.getValue())).toList(), r == null ? List.of() : r.chiffres(),
			Optional.ofNullable(r == null ? null : s.derniere.decollage()).map(d -> Paquets.vue(d, s.pannes))));
	}

	private static void repondre(ServerPlayer j, Action action, String cle, @Nullable Component refus, int annulables) {
		if (ServerPlayNetworking.canSend(j, Reponse.TYPE)) ServerPlayNetworking.send(j, new Reponse(action, cle, Optional.ofNullable(refus), annulables, false));
	}
}
