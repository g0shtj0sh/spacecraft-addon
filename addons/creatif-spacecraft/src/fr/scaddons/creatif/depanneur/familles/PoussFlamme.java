package fr.scaddons.creatif.depanneur.familles;

import com.spacecraft.combat.ThrusterFlames;
import com.spacecraft.content.blockentity.ship.ThrusterBlockEntity;
import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.ship.thrust.ThrusterFlame;
import static fr.scaddons.creatif.depanneur.Textes.t;

import fr.scaddons.creatif.depanneur.Forme;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Panne;
import fr.scaddons.creatif.depanneur.Rapport;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Blocs de la grille dans la zone dangereuse d'une flamme à pleine poussée. Seul l'axe de chaque bouche est suivi : pas de fausse alerte sur un bord. */
final class PoussFlamme {
	private final Vue vue;
	private final Set<BlockPos> brules = new LinkedHashSet<>();
	private final List<BlockPos> tuyeres = new ArrayList<>();
	private final boolean active;
	private int recul;

	PoussFlamme(Vue vue) { this.vue = vue; this.active = ThrusterFlames.enabled(vue.niveau); }

	void suivre(ThrusterBlockEntity p) {
		if (!active || !p.isFunctional()) return;
		BlockPos moi = p.gridPos();
		Direction sens = p.nozzle();
		for (ThrusterBlockEntity.FlameMouth m : p.flameMouths()) {
			double depart = m.start(), portee = depart + ThrusterFlame.dangerLength(p.thrusterType(), m.mouth().radius(), depart, 1.0);
			Vec3 de = new Vec3(m.mouth().x(), m.mouth().y(), m.mouth().z()), axe = Vec3.atLowerCornerOf(m.mouth().axis().getUnitVec3i()), a = de.add(axe.scale(portee));
			BlockPos avant = null;
			for (double d = 0; d <= portee; d += 0.25) {
				BlockPos pos = BlockPos.containing(de.add(axe.scale(Math.min(portee, d + 0.01))));
				if (pos.equals(avant)) continue;
				avant = pos;
				BlockState etat = vue.etat(pos);
				// Le sol sous une base ne part pas avec elle.
				if (vue.vaisseau == null && !vue.ctx.grid().contains(pos)) continue;
				if (etat.isAir() || MultiCellBlock.owner(vue.ctx, pos).equals(moi)) continue;
				var forme = etat.getCollisionShape(vue.niveau, pos);
				if (forme.isEmpty() || forme.clip(de, a, pos) == null) continue;
				brules.add(pos);
				if (!tuyeres.contains(moi)) tuyeres.add(moi);
				recul = Math.max(recul, (int) Math.ceil(portee - depart));
				break;
			}
		}
	}

	void conclure(Rapport rapport) {
		if (brules.isEmpty()) return;
		Panne p = PoussFiche.fiche("pouss.flamme", "blocs", Gravite.ATTENTION, brules.iterator().next(), brules.size())
			.texte(t("pouss.flamme.cause", brules.size()), t("pouss.flamme.geste", recul))
			.forme(Forme.boites(Forme.ROUGE, brules)).forme(Forme.boites(Forme.ORANGE, tuyeres)).poids(6);
		rapport.ajouter(vue, p);
	}
}
