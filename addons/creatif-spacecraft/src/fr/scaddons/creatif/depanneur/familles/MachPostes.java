package fr.scaddons.creatif.depanneur.familles;

import static fr.scaddons.creatif.depanneur.Textes.t;

import com.spacecraft.content.block.ship.ControlSeat;
import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.registry.ModAttachments;
import com.spacecraft.survival.respawn.RespawnLink;
import com.spacecraft.survival.respawn.RespawnPoint;
import com.spacecraft.survival.respawn.RespawnService;
import fr.scaddons.creatif.depanneur.Gravite;
import fr.scaddons.creatif.depanneur.Remede;
import fr.scaddons.creatif.depanneur.Textes;
import fr.scaddons.creatif.depanneur.Vue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Sièges (tête et sortie) et point de réapparition. */
final class MachPostes {
	/** Rayon dans lequel le jeu cherche une sortie autour du siège. */
	private static final int SORTIE = 3;
	private final Vue vue;
	private final MachFiche fiches;
	private final List<BlockPos> tetes = new ArrayList<>(), bouches = new ArrayList<>(), sansPlace = new ArrayList<>();

	MachPostes(Vue vue, MachFiche fiches) { this.vue = vue; this.fiches = fiches; }

	void siege(BlockPos pos) {
		BlockState etat = vue.etat(pos);
		if (!ControlSeat.isOperationalSeat(etat)) return;
		boolean assis = ControlSeat.hasHeadroom(vue.ctx, etat, pos);
		if (!ControlSeat.isPassengerSeat(etat)) { if (assis) vue.postesLibres++; else vue.postesGenes++; }
		if (!assis) tetes.add(pos);
		else if (vue.vaisseau != null && !sortie(pos, etat)) bouches.add(pos);
	}

	private boolean vide(BlockPos p) { BlockState s = vue.etat(p); return s.isAir() || s.getCollisionShape(EmptyBlockGetter.INSTANCE, p).isEmpty(); }
	private boolean debout(BlockPos p) { return vide(p) && vide(p.above()); }

	private boolean sortie(BlockPos pos, BlockState etat) {
		if (ControlSeat.orDefault(etat).exitCandidates(pos, etat).stream().anyMatch(this::debout)) return true;
		for (BlockPos p : BlockPos.betweenClosed(pos.offset(-SORTIE, -SORTIE, -SORTIE), pos.offset(SORTIE, SORTIE, SORTIE))) if (debout(p) && !vide(p.below())) return true;
		return false;
	}

	void station(SEBlockEntity be) {
		if (!(be instanceof RespawnPoint point) || !point.isRespawnStation()) return;
		Vue.Muet muet = vue.muet(be);
		if (muet == Vue.Muet.INACHEVE || muet == Vue.Muet.ABIME) return;
		boolean mienne = RespawnService.isLinked(vue.joueur, be);
		if (point.respawnCell(vue.ctx) == null) {
			sansPlace.add(be.gridPos());
			if (mienne) fiches.ajouter("mach.reveil_place", "mach.reveil_place", "reveil", Gravite.ATTENTION, List.of(be.gridPos()), null, Textes.nom(be)).poids(7);
		} else if (mienne && muet == Vue.Muet.ETEINT) {
			fiches.ajouter("mach.reveil_eteint", "mach.reveil_eteint", "reveil", Gravite.ATTENTION, List.of(be.gridPos()),
				Remede.allumer(t("mach.reveil_eteint.question"), null, List.of(be)), Textes.nom(be)).poids(7);
		}
	}

	/** Le lien du joueur montre une place de ce vaisseau où il n'y a plus de station. */
	private void perdu() {
		if (vue.vaisseau == null) return;
		RespawnLink lien = ((net.fabricmc.fabric.api.attachment.v1.AttachmentTarget) (Object) vue.joueur).getAttached(ModAttachments.RESPAWN_LINK);
		if (lien == null || lien.ship().isEmpty() || !lien.ship().get().equals(vue.vaisseau.getUUID())) return;
		if (vue.ctx.getBlockEntity(lien.stationPos()) instanceof RespawnPoint p && p.isRespawnStation()) return;
		fiches.ajouter("mach.reveil_perdu", "mach.reveil_perdu", "reveil", Gravite.ATTENTION, List.of(lien.stationPos()), null).poids(7);
	}

	void conclure() {
		perdu();
		if (!tetes.isEmpty()) fiches.ajouter("mach.siege_tete", "mach.siege_tete", "sieges", Gravite.ATTENTION, tetes, null, tetes.size());
		if (!bouches.isEmpty()) fiches.ajouter("mach.siege_sortie", "mach.siege_sortie", "sieges", Gravite.NOTE, bouches, null, bouches.size());
		if (!sansPlace.isEmpty()) fiches.ajouter("mach.station_bouchee", "mach.station_bouchee", "stations", Gravite.NOTE, sansPlace, null, sansPlace.size())
			.cacheePar("mach.reveil_place");
	}
}
