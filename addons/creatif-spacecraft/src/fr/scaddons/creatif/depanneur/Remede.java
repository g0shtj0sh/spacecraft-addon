package fr.scaddons.creatif.depanneur;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.ship.ShipEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Une réparation proposée par un bouton, faite seulement après « Oui ».
 *
 * @param bouton    un ou deux mots (« Rallumer »)
 * @param question  « Rallumer la bouche d'aération ? »
 * @param suite     ce qui change, ou ce qu'il faut savoir avant (« Le vaisseau peut rouler. »)
 * @param poses     blocs à poser, montrés en bleu ; vide pour un réglage
 * @param code      lignes avant / après, vide sauf pour un programme
 */
public record Remede(Component bouton, Component question, @Nullable Component suite, List<Pose> poses, List<Ligne> code, Action action) {
	/** Un bloc complet, déjà orienté ; pour un bloc à plusieurs cases, la case principale. */
	public record Pose(BlockPos pos, BlockState etat) {}

	/** Résultat : refus avec sa raison, ou de quoi annuler (null si cela ne s'annule pas, et la question doit alors l'avoir dit). */
	public record Resultat(@Nullable Component refus, @Nullable Annulation annulation, @Nullable Cible suivre, @Nullable Supplier<Cible> retour) {
		public static Resultat refus(Component raison) { return new Resultat(raison, null, null, null); }
		public static Resultat fait(@Nullable Annulation annulation) { return new Resultat(null, annulation, null, null); }
		/** La base est devenue un vaisseau : c'est lui qu'on vérifie ensuite, et {@code retour} dit où regarder une fois annulé. */
		public static Resultat change(Annulation annulation, Cible suivre, Supplier<Cible> retour) { return new Resultat(null, annulation, suivre, retour); }
	}

	/** Une construction, par une de ses cases : numéro du vaisseau, -1 pour une base au sol. */
	public record Cible(int grille, BlockPos pos) {}

	@FunctionalInterface public interface Action { Resultat agir(ServerPlayer joueur, Vue vue); }

	/** Écrit un réglage d'un bloc. Droits contrôlés avant et à l'annulation ; rien n'est écrasé si la valeur a bougé. */
	public static <T> Remede reglage(Component bouton, Component question, @Nullable Component suite, SEBlockEntity be, Supplier<T> lire, Consumer<T> ecrire, T voulu) {
		return reglages(bouton, question, suite, List.of(new Reglage<>(be, lire, ecrire, voulu)));
	}

	public record Reglage<T>(SEBlockEntity be, Supplier<T> lire, Consumer<T> ecrire, T voulu) {}

	/** Plusieurs réglages d'un coup (rallumer 4 propulseurs) : tout ou rien. */
	public static Remede reglages(Component bouton, Component question, @Nullable Component suite, List<? extends Reglage<?>> liste) {
		List<Object> vus = new ArrayList<>();
		for (Reglage<?> r : liste) vus.add(r.lire.get());
		return new Remede(bouton, question, suite, List.of(), List.of(), (joueur, vue) -> {
			for (int i = 0; i < vus.size(); i++) {
				Reglage<?> r = liste.get(i);
				Component refus = Droits.bloc(joueur, r.be);
				if (refus != null) return Resultat.refus(refus);
				if (!Objects.equals(r.lire.get(), vus.get(i))) return Resultat.refus(Textes.t("refus.perime"));
			}
			List<Annulation> faits = new ArrayList<>();
			for (Reglage<?> r : liste) faits.add(ecrire(r));
			return Resultat.fait(j -> {
				for (Reglage<?> r : liste) { Component refus = Droits.bloc(j, r.be); if (refus != null) return refus; if (!Objects.equals(r.lire.get(), r.voulu)) return Textes.t("annuler.change"); }
				for (Annulation a : faits) a.annuler(j);
				return null;
			});
		});
	}

	private static <T> Annulation ecrire(Reglage<T> r) { T avant = r.lire.get(); r.ecrire.accept(r.voulu); return j -> { r.ecrire.accept(avant); return null; }; }

	/** Allumer des blocs éteints. */
	public static Remede allumer(Component question, @Nullable Component suite, List<? extends SEBlockEntity> blocs) {
		return reglages(Textes.t("bouton.rallumer"), question, suite, blocs.stream().map(b -> new Reglage<>(b, b::isEnabled, b::setEnabled, true)).toList());
	}

	/** Réglage de pilotage du vaisseau (amortisseurs, frein) : il faut avoir le droit de le piloter. */
	public static <T> Remede pilotage(Component bouton, Component question, @Nullable Component suite, ShipEntity vaisseau, Supplier<T> lire, Consumer<T> ecrire, T voulu) {
		return new Remede(bouton, question, suite, List.of(), List.of(), (joueur, vue) -> {
			Component refus = Droits.piloter(joueur, vaisseau); if (refus != null) return Resultat.refus(refus);
			T avant = lire.get(); ecrire.accept(voulu);
			return Resultat.fait(j -> { Component non = Droits.piloter(j, vaisseau); if (non != null) return non; if (!Objects.equals(lire.get(), voulu)) return Textes.t("annuler.change"); ecrire.accept(avant); return null; });
		});
	}

	/** Poser les blocs montrés en bleu. */
	public static Remede poser(Component question, List<Pose> poses) {
		List<Pose> liste = List.copyOf(poses);
		return new Remede(Textes.t("bouton.poser"), question, null, liste, List.of(), (joueur, vue) -> Poseur.poser(joueur, vue, liste));
	}

	/** Finir de souder ou réparer des blocs déjà là. */
	public static Remede souder(Component question, List<BlockPos> cases, boolean gratuit) {
		List<BlockPos> liste = List.copyOf(cases);
		return new Remede(Textes.t("bouton.souder"), question, Textes.t(gratuit ? "interface.gratuit" : "interface.payant"), List.of(), List.of(), (joueur, vue) -> Poseur.souder(joueur, vue, liste));
	}

	/** Changer le texte d'un programme ou tout autre geste écrit par une famille ; elle contrôle elle-même les droits par {@link Droits}. */
	public static Remede libre(Component bouton, Component question, @Nullable Component suite, List<Ligne> code, Action action) {
		return new Remede(bouton, question, suite, List.of(), List.copyOf(code), action);
	}
}
