package fr.scaddons.creatif.depanneur;

import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.ConstructResolver;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;

/** Une vérification en cours : toutes les étapes de toutes les familles, faites l'une après l'autre, un peu à chaque tick. */
public final class Verification {
	/** Grilles regardées au plus (pièces mobiles, vaisseaux amarrés) ; au-delà, le rapport le dit. */
	public static final int GRILLES_MAX = 24;
	private record Travail(Vue vue, @Nullable Controle controle, @Nullable Etape etape) {}

	public final Rapport rapport = new Rapport();
	public final Vue principale;
	private final List<Vue> vues = new ArrayList<>();
	private final ArrayDeque<Travail> file = new ArrayDeque<>();
	private @Nullable Decollage decollage;
	private int total, faits;
	private long nanos, pire;

	public Verification(ServerPlayer joueur, GridContext ctx, BlockPos visee, @Nullable Famille seule) { this(joueur, ctx, visee, seule, false); }

	/** {@code decollage} : toutes les familles, puis « ce vaisseau peut-il partir ? ». */
	public Verification(ServerPlayer joueur, GridContext ctx, BlockPos visee, @Nullable Famille seule, boolean decollage) {
		long debut = System.nanoTime();
		Construct construction = ConstructResolver.resolve(ctx);
		// Visé par une pièce mobile, c'est quand même le vaisseau entier qui décolle.
		GridContext coque = decollage ? Decollage.coque(construction, ctx) : ctx;
		if (coque != ctx && Droits.regarder(joueur, coque, premiere(coque)) == null) { ctx = coque; visee = premiere(coque); }
		GridContext base = ctx;
		principale = new Vue(joueur, ctx, construction, visee, true, decollage);
		vues.add(principale);
		// Une grille par morceau : un gros assemblage ne se prépare pas d'un coup.
		file.add(new Travail(principale, null, Etape.pourChaque(construction::members, (Construct.Member m) -> {
			if (m.grid() != base.grid() && vues.size() < GRILLES_MAX && Droits.regarder(joueur, m.context(), premiere(m.context())) == null) vues.add(new Vue(joueur, m.context(), construction, premiere(m.context()), false, decollage));
		})));
		file.add(new Travail(principale, null, Etape.une(() -> preparer(construction, seule))));
		compter(debut);
	}

	private void preparer(Construct construction, @Nullable Famille seule) {
		if (construction.members().size() > GRILLES_MAX) for (Famille f : Famille.values()) rapport.impossible(f, Textes.t("trop_de_parties", GRILLES_MAX, construction.members().size()));
		if (vues.stream().anyMatch(v -> v.partielle)) for (Famille f : Famille.values()) rapport.impossible(f, Textes.t("partie_autrui"));
		for (Vue v : vues) file.add(new Travail(v, null, v.recenser()));
		for (Controle c : Controles.TOUS) if (seule == null || c.famille() == seule) for (Vue v : vues) file.add(new Travail(v, c, null));
		if (principale.decollage) {
			decollage = new Decollage(principale, vues, rapport);
			for (Etape e : decollage.etapes()) file.add(new Travail(principale, null, e));
		}
		// Ce qui est déjà fait : les vues, et cette étape-ci.
		total = faits + 1 + file.size();
	}

	private static BlockPos premiere(GridContext ctx) {
		for (var be : ctx.grid().blockEntities()) return be.gridPos();
		return BlockPos.ZERO;
	}

	/** Vrai quand tout est fini. Les étapes d'une famille sont créées juste avant de tourner : elles voient ce que les familles d'avant ont trouvé. */
	public boolean avancer(long fin) {
		while (!file.isEmpty()) {
			Travail t = file.poll();
			long debut = System.nanoTime();
			if (debut >= fin) { file.addFirst(t); return false; }
			try {
				if (t.etape == null) {
					List<Etape> etapes = t.controle.etapes(t.vue, rapport);
					for (Etape e : etapes.reversed()) file.addFirst(new Travail(t.vue, t.controle, e));
					rapport.controlee(t.controle.famille());
					faits++;
				} else if (!t.etape.avancer(fin)) { compter(debut); file.addFirst(t); return false; }
				else if (t.controle == null) faits++;
			} catch (RuntimeException | LinkageError e) {
				LoggerFactory.getLogger("sc_creatif").warn("Dépanneur : famille {} pas contrôlée", t.controle == null ? "relevé" : t.controle.famille(), e);
				if (t.controle == null) for (Famille f : Famille.values()) rapport.impossible(f, Textes.t("erreur_interne", e.getClass().getSimpleName()));
				else { rapport.impossible(t.controle.famille(), Textes.t("erreur_interne", e.getClass().getSimpleName())); file.removeIf(x -> x.controle == t.controle); }
			}
			compter(debut);
		}
		return true;
	}

	private void compter(long debut) { long d = System.nanoTime() - debut; nanos += d; pire = Math.max(pire, d); }
	public boolean valable() { return principale.valable(); }
	public int avance() { return total == 0 ? 100 : Math.min(99, 100 * faits / total); }
	/** Temps de calcul total et plus long morceau, en microsecondes (mesures). */
	public long micros() { return nanos / 1000; }
	public long pireMicros() { return pire / 1000; }
	public List<Panne> pannes() { return decollage == null ? rapport.trier() : rapport.couper(decollage.ordre()); }
	/** La réponse de « Décollage » ; null pour une vérification ordinaire. */
	public @Nullable Decollage decollage() { return decollage; }
	public java.util.Map<Famille, net.minecraft.network.chat.Component> nonControlees() { return rapport.nonControlees(); }
	public Vue vue(int grille) { return vues.stream().filter(v -> v.grille() == grille).findFirst().orElse(principale); }
}
