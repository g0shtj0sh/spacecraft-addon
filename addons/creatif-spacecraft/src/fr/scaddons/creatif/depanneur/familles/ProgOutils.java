package fr.scaddons.creatif.depanneur.familles;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.Agent;
import com.spacecraft.logic.BlockActions;
import com.spacecraft.logic.Construct;
import com.spacecraft.logic.GridProperties;
import com.spacecraft.logic.TargetRights;
import com.spacecraft.logic.PropertyDef;
import com.spacecraft.logic.PropertyRegistry;
import com.spacecraft.script.ScriptHost;
import com.spacecraft.script.ScriptValue;
import fr.scaddons.creatif.depanneur.Ligne;
import fr.scaddons.creatif.depanneur.programme.Correction;
import fr.scaddons.creatif.depanneur.programme.Noms;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;

/** Hôte d'essai, noms connus d'un programme et extraits de son texte. */
final class ProgOutils implements Correction.Lexique {
	private final Construct construction;
	private final ServerLevel niveau;
	private final Agent agent;
	private boolean complet;
	private @Nullable Iterator<Construct.Located> aLire;
	private @Nullable TargetRights droits;
	private final Set<String> noms = new LinkedHashSet<>(), groupes = new LinkedHashSet<>();
	private final Set<Block> sortes = new LinkedHashSet<>();
	private final Set<BlockEntityType<?>> genres = new LinkedHashSet<>();
	private static @Nullable Constructor<?> constructeur;

	ProgOutils(Construct construction, ServerLevel niveau, SEBlockEntity programme) {
		this.construction = construction; this.niveau = niveau; this.agent = new Agent.BlockAgent(programme);
	}

	/** L'hôte du jeu, neuf à chaque essai (il garde les noms cherchés). Null : SpaceCraft a changé, pas d'essai à blanc. */
	static @Nullable ScriptHost hote(GridContext ctx, SEBlockEntity programme) {
		try {
			if (constructeur == null) {
				Constructor<?> c = Class.forName("com.spacecraft.logic.program.BlockScriptHost").getDeclaredConstructor(GridContext.class, SEBlockEntity.class);
				c.setAccessible(true);
				constructeur = c;
			}
			return (ScriptHost) constructeur.newInstance(ctx, programme);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	/** Relève les blocs que le propriétaire du programme peut commander, en s'arrêtant à {@code fin} ; vrai quand la liste est complète. */
	boolean relever(long fin) {
		if (complet) return true;
		if (aLire == null) {
			// Une copie : le vaisseau peut changer entre deux ticks. Un seul jeu de droits : il garde ses réponses.
			List<Construct.Located> tous = new ArrayList<>();
			for (Construct.Member m : construction.members()) for (SEBlockEntity be : m.grid().blockEntities()) tous.add(new Construct.Located(m, be));
			aLire = tous.iterator(); droits = new TargetRights(agent, niveau);
		}
		while (aLire.hasNext()) {
			Construct.Located l = aLire.next();
			if (!l.blockEntity().isRemoved() && droits.allows(l.context(), l.blockEntity())) lire(l);
			if (System.nanoTime() >= fin && aLire.hasNext()) return false;
		}
		complet = true;
		return true;
	}

	private void lire(Construct.Located l) {
		SEBlockEntity be = l.blockEntity();
		if (!be.customName().isEmpty() && noms.add(be.customName())) Noms.preparer(be.customName());
		for (String g : be.groups()) if (groupes.add(g)) Noms.preparer(g);
		sortes.add(be.getBlockState().getBlock());
		genres.add(be.getType());
	}
	private void toutLire() { relever(Long.MAX_VALUE); }

	@Override public Collection<String> blocs() { toutLire(); return noms; }
	@Override public Collection<String> groupes() { toutLire(); return groupes; }
	@Override public Collection<String> types() {
		toutLire();
		return sortes.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath()).distinct().toList();
	}
	@Override public Collection<String> proprietes(ScriptValue.Ref bloc) {
		Construct.Located l = construction.find(bloc.id());
		return l == null ? List.of() : PropertyRegistry.of(l.blockEntity().getType()).stream().map(PropertyDef::id).toList();
	}
	@Override public Collection<String> proprietesVaisseau() { return GridProperties.all().stream().map(GridProperties.Def::id).toList(); }
	@Override public Collection<String> actions(ScriptValue.@Nullable Ref bloc) {
		Set<BlockEntityType<?>> l = new LinkedHashSet<>();
		if (bloc == null) { toutLire(); l.addAll(genres); } else if (construction.find(bloc.id()) instanceof Construct.Located v) l.add(v.blockEntity().getType());
		Set<String> noms = new LinkedHashSet<>();
		for (BlockEntityType<?> g : l) BlockActions.of(g).forEach(a -> { if (!BlockActions.isPlayerOnly(g, a.id())) noms.add(a.id()); });
		return noms;
	}

	/** De 5 à 12 lignes autour de la faute ({@code fautive}) et de l'endroit où l'erreur sort ({@code erreur}, 0 : le même). */
	static List<Ligne> extrait(String source, int fautive, int erreur) {
		String[] lignes = source.split("\n", -1);
		int n = lignes.length, f = Math.clamp(fautive, 1, n), e = erreur <= 0 ? f : Math.clamp(erreur, 1, n);
		int de = Math.min(f, e) - 2, a = Math.max(f, e) + 2;
		if (a - de > 11) { de = f - 5; a = f + 6; }
		de = Math.max(1, de); a = Math.min(n, Math.max(a, de + 4));
		de = Math.max(1, Math.min(de, a - 4));
		List<Ligne> l = new ArrayList<>();
		for (int i = de; i <= a; i++) l.add(new Ligne(i, lignes[i - 1], i == f ? Ligne.Style.FAUTIVE : i == e ? Ligne.Style.ERREUR : Ligne.Style.NORMALE));
		return l;
	}
}
