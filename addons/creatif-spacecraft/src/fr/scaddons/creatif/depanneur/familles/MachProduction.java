package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.blockentity.MachineBlockEntity;
import com.spacecraft.content.blockentity.MachineKind;
import com.spacecraft.content.blockentity.MachineStatus;
import com.spacecraft.content.recipe.AssemblingRecipe;
import com.spacecraft.content.recipe.IngredientAllocation;
import com.spacecraft.content.recipe.MachineRecipes;
import fr.scaddons.creatif.depanneur.Droits;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jspecify.annotations.Nullable;

/** Kit de survie, raffinerie, assembleur : pourquoi le travail demandé ne se fait pas. */
final class MachProduction {
	private final Vue vue;
	private final MachFiche fiches;
	private final List<MachineBlockEntity> arretees = new ArrayList<>(), repos = new ArrayList<>(), seules = new ArrayList<>(), pleines = new ArrayList<>();

	MachProduction(Vue vue, MachFiche fiches) { this.vue = vue; this.fiches = fiches; }

	void noter(MachineBlockEntity m) {
		Vue.Muet muet = vue.muet(m);
		if (muet == Vue.Muet.ETEINT) { (travail(m) ? arretees : repos).add(m); return; }
		if (muet != Vue.Muet.NON) return;
		MachineStatus etat = m.status();
		if (etat == MachineStatus.MISSING_INGREDIENTS) manque(m);
		else if (etat == MachineStatus.BLOCKED) pleines.add(m);
		/* Kit de survie : rempli à la main, c'est son usage normal. */
		else if (etat == MachineStatus.IDLE && m.kind() != MachineKind.SURVIVAL_KIT && MachFiche.seule(vue, m.gridPos(), m)) seules.add(m);
	}

	/** Quelque chose attend : un ordre en file, ou du minerai déjà dedans. */
	private boolean travail(MachineBlockEntity m) {
		if (m.queueLength() > 0) return true;
		if (m.kind() == MachineKind.ASSEMBLER) return false;
		return MachineRecipes.isRefinable(vue.niveau, m.getItem(m.kind().layout().refineInput()));
	}

	private @Nullable RecipeHolder<AssemblingRecipe> tete(MachineBlockEntity m) {
		CompoundTag tag = m.saveWithoutMetadata(vue.niveau.registryAccess());
		String id = tag.getListOrEmpty("queue").getCompoundOrEmpty(0).getStringOr("recipe", "");
		return id.isEmpty() ? null : MachineRecipes.assembling(vue.niveau, ResourceKey.create(Registries.RECIPE, Identifier.parse(id)));
	}

	private void manque(MachineBlockEntity m) {
		RecipeHolder<AssemblingRecipe> recette = tete(m);
		if (recette == null) return;
		var liste = recette.value().ingredients();
		var layout = m.kind().layout();
		IngredientAllocation a = IngredientAllocation.of(m, layout.assemblyInFrom(), layout.assemblyInTo(), liste);
		List<Item> objets = new ArrayList<>(); List<Integer> nombres = new ArrayList<>();
		int commandes = Math.max(1, m.queueCount(0));
		for (int i = 0; i < liste.size(); i++) {
			if (a.missing(i) <= 0) continue;
			var premier = liste.get(i).ingredient().items().findFirst();
			if (premier.isEmpty()) return;
			objets.add(premier.get().value());
			nombres.add((int) Math.min(64, a.missing(i) + (long) liste.get(i).count() * (commandes - 1)));
		}
		if (objets.isEmpty()) return;
		int premierManque = 0; for (int i = 0; i < liste.size(); i++) if (a.missing(i) > 0) { premierManque = a.missing(i); break; }
		Component objet = new ItemStack(objets.getFirst()).getHoverName();
		boolean isolee = MachFiche.seule(vue, m.gridPos(), m);
		Remede remede = vue.joueur.getAbilities().instabuild ? fournir(m, objets, nombres) : null;
		fiches.ajouter("mach.manque_objet", isolee ? "mach.manque_isole" : "mach.manque_objet", "bloc:" + m.gridPos().asLong(), Gravite.PANNE, List.of(m.gridPos()), remede,
			Textes.nom(m), premierManque, objet, new ItemStack(recette.value().result().create().getItem()).getHoverName(), Math.max(0, m.queueLength() - 1)).poids(7);
	}

	/** Créatif seulement : les ingrédients viennent de nulle part, dans les cases d'entrée vides. */
	private Remede fournir(MachineBlockEntity m, List<Item> objets, List<Integer> nombres) {
		return Remede.libre(t("mach.bouton.fournir"), t("mach.manque_objet.question", Textes.nom(m)), t("mach.manque_objet.suite"), List.of(), (joueur, v) -> {
			Component non = Droits.bloc(joueur, m);
			if (non == null && !joueur.getAbilities().instabuild) non = t("mach.refus_creatif");
			if (non != null) return Remede.Resultat.refus(non);
			var layout = m.kind().layout();
			List<Integer> cases = new ArrayList<>(); List<ItemStack> donnes = new ArrayList<>();
			int libre = layout.assemblyInFrom();
			for (int i = 0; i < objets.size(); i++) {
				while (libre < layout.assemblyInTo() && !m.getItem(libre).isEmpty()) libre++;
				if (libre >= layout.assemblyInTo()) break;
				ItemStack pile = new ItemStack(objets.get(i));
				pile.setCount(Math.min(nombres.get(i), pile.getMaxStackSize()));
				donnes.add(pile.copy()); cases.add(libre);
				m.setItem(libre, pile);
			}
			if (cases.isEmpty()) return Remede.Resultat.refus(t("mach.refus_plein"));
			return Remede.Resultat.fait(j -> {
				Component n = Droits.bloc(j, m);
				if (n != null) return n;
				for (int i = 0; i < cases.size(); i++) {
					ItemStack reste = m.getItem(cases.get(i));
					if (!reste.isEmpty() && (!reste.is(donnes.get(i).getItem()) || reste.getCount() > donnes.get(i).getCount())) return Textes.t("annuler.change");
				}
				for (int c : cases) m.removeItemNoUpdate(c);
				m.setChanged();
				return null;
			});
		});
	}

	void conclure() {
		if (!arretees.isEmpty()) groupe("mach.machine_eteinte", Gravite.ATTENTION, arretees,
			Remede.allumer(t("mach.machine_eteinte.question", arretees.size()), null, arretees));
		if (!repos.isEmpty()) groupe("mach.machine_repos", Gravite.NOTE, repos, Remede.allumer(t("mach.machine_repos.question", repos.size()), null, repos));
		List<MachineBlockEntity> assembleurs = pleines.stream().filter(m -> m.queueLength() > 0).toList(), fours = pleines.stream().filter(m -> m.queueLength() == 0).toList();
		if (!pleines.isEmpty()) groupe("mach.sortie_pleine", assembleurs.isEmpty() ? Gravite.ATTENTION : Gravite.PANNE, assembleurs.isEmpty() ? fours : pleines, null);
		if (!seules.isEmpty()) groupe("mach.isolee", Gravite.NOTE, seules, null);
	}

	private void groupe(String code, Gravite gravite, List<MachineBlockEntity> l, @Nullable Remede remede) {
		fiches.ajouter(code, code, "machines", gravite, l.stream().map(MachineBlockEntity::gridPos).toList(), remede, l.size() == 1 ? Textes.nom(l.getFirst()) : t("mach.machines", l.size()), l.size());
	}

}
