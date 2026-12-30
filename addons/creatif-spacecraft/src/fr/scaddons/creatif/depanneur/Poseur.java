package fr.scaddons.creatif.depanneur;

import com.spacecraft.grid.construction.MultiCellBlock;
import com.spacecraft.core.definition.ConstructionDefinition;
import com.spacecraft.core.definition.ConstructionDefinitions;
import com.spacecraft.grid.GridContext;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraft.grid.construction.ConstructionService;
import com.spacecraft.grid.construction.PlayerComponentSource;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.interact.ShipProtection;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * Pose les blocs montrés en bleu, tout ou rien, par la pose de SpaceCraft : masse, air, tubes et courant sont recalculés par le jeu.
 * En créatif rien n'est pris ; un opérateur en survie paie chaque composant, et les retrouve s'il annule.
 */
public final class Poseur {
	private Poseur() {}
	public static final int MAX = 64;
	private static final float TOUT = 1.0e9F;

	/** Refus avant d'avoir touché à quoi que ce soit ; null : la pose est possible maintenant. */
	public static @Nullable Component refus(ServerPlayer joueur, Vue vue, List<Remede.Pose> poses) {
		Component non = Droits.outil(joueur);
		if (non != null) return non;
		if (!vue.valable()) return Textes.t("refus.disparu");
		if (poses.isEmpty() || poses.size() > MAX || !joueur.mayBuild()) return Textes.t("refus.pose");
		GridContext ctx = vue.ctx;
		if (ctx.ship().orElse(null) instanceof ShipEntity s && !com.spacecraft.ship.ShipOwnership.mayModify(joueur, s)) return com.spacecraft.ship.ShipOwnership.deniedMessage(s);
		Set<BlockPos> prises = new HashSet<>();
		List<BlockPos> monde = new ArrayList<>();
		for (Remede.Pose p : poses) {
			ConstructionDefinition def = ConstructionDefinitions.get(p.etat());
			if (def == null || !MultiCellBlock.mainOf(p.etat(), p.pos()).equals(p.pos())) return Textes.t("refus.pose");
			if (Droits.loin(joueur, ctx, p.pos())) return Textes.t("refus.loin");
			List<MultiCellBlock.Cell> toutes = new ArrayList<>(MultiCellBlock.secondaries(p.etat(), p.pos()));
			toutes.add(new MultiCellBlock.Cell(p.pos(), p.etat()));
			for (MultiCellBlock.Cell c : toutes) {
				if (!prises.add(c.pos()) || !ctx.isLoaded(c.pos()) || !(ctx.isShip() ? ctx.getBlockState(c.pos()).isAir() : ctx.getBlockState(c.pos()).canBeReplaced())) return Textes.t("refus.case_prise");
				if (!ctx.isShip() && (ctx.level().isOutsideBuildHeight(c.pos()) || !ctx.level().getWorldBorder().isWithinBounds(c.pos()))) return Textes.t("refus.hors_monde");
				if (ctx.isObstructed(c.pos(), c.state().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) return Textes.t("refus.quelquun");
				if (!ShipProtection.allowUseOnCell(joueur, ctx, c.pos(), InteractionHand.MAIN_HAND)) return Textes.t("refus.protege");
				monde.add(BlockPos.containing(ctx.toWorld(net.minecraft.world.phys.Vec3.atCenterOf(c.pos()))));
			}
		}
		if (ShipProtection.firstDeniedPlacement(joueur, ctx.level(), monde) != null) return Textes.t("refus.protege");
		if (!joueur.hasInfiniteMaterials()) return manque(joueur, poses);
		return null;
	}

	/** En survie : le premier composant qui manque, avec les nombres. */
	private static @Nullable Component manque(ServerPlayer joueur, List<Remede.Pose> poses) {
		PlayerComponentSource sac = new PlayerComponentSource(joueur);
		for (Map.Entry<Item, Integer> e : composants(poses).entrySet()) {
			int a = sac.count(e.getKey());
			if (a < e.getValue()) return Textes.t("refus.composant", e.getValue(), Component.translatable(e.getKey().getDescriptionId()), a);
		}
		return null;
	}

	static Map<Item, Integer> composants(List<Remede.Pose> poses) {
		Map<Item, Integer> total = new LinkedHashMap<>();
		for (Remede.Pose p : poses) { ConstructionDefinition def = ConstructionDefinitions.get(p.etat()); if (def != null) for (ConstructionDefinition.ComponentGroup g : def.groups()) total.merge(g.item(), g.count(), Integer::sum); }
		return total;
	}

	static Remede.Resultat poser(ServerPlayer joueur, Vue vue, List<Remede.Pose> poses) {
		Component non = refus(joueur, vue, poses);
		if (non != null) return Remede.Resultat.refus(non);
		GridContext ctx = vue.ctx;
		List<Remede.Pose> faites = new ArrayList<>();
		PlayerComponentSource sac = new PlayerComponentSource(joueur);
		for (Remede.Pose p : poses) {
			ConstructionService.PlaceResult r = ConstructionService.placeFrame(ctx, p.pos(), p.etat(), sac, joueur, joueur.getMainHandItem());
			if (r.placed()) {
				faites.add(p);
				if (!BuildStage.isComplete(ctx.getBlockState(p.pos()))) ConstructionService.weld(ctx, p.pos(), sac, TOUT);
				sac.commit();
			}
			if (!r.placed() || !BuildStage.isComplete(ctx.getBlockState(p.pos()))) {
				retirer(joueur, ctx, faites);
				return Remede.Resultat.refus(r.refused() != null ? r.refused() : r.missing() != null ? Textes.t("refus.composant", 1, Component.translatable(r.missing().getDescriptionId()), 0) : Textes.t("refus.pose_monde"));
			}
		}
		Integer vaisseau = vue.vaisseau == null ? null : vue.vaisseau.getId();
		return Remede.Resultat.fait(j -> annuler(j, (ServerLevel) ctx.level(), vaisseau, List.copyOf(faites)));
	}

	private static @Nullable Component annuler(ServerPlayer j, ServerLevel niveau, @Nullable Integer vaisseau, List<Remede.Pose> faites) {
		Component non = Droits.outil(j);
		if (non != null) return non;
		if (j.level() != niveau) return Textes.t("refus.loin");
		GridContext ctx = vaisseau == null ? com.spacecraft.grid.staticgrid.StaticGridManager.get(niveau).contextAt(faites.getFirst().pos()) : niveau.getEntity(vaisseau) instanceof ShipEntity s && !s.isRemoved() ? s.gridContext() : null;
		if (ctx == null) return Textes.t("refus.disparu");
		for (Remede.Pose p : faites) {
			BlockState ici = ctx.getBlockState(p.pos());
			if (!ici.is(p.etat().getBlock()) || !BuildStage.isComplete(ici)) return Textes.t("annuler.change");
			if (Droits.loin(j, ctx, p.pos())) return Textes.t("refus.loin");
			if (!com.spacecraft.logic.LogicPermissions.mayConfigure(j, ctx, p.pos())) return Textes.t("refus.droit");
		}
		retirer(j, ctx, faites);
		return null;
	}

	private static void retirer(ServerPlayer j, GridContext ctx, List<Remede.Pose> faites) {
		PlayerComponentSource sac = new PlayerComponentSource(j);
		for (Remede.Pose p : faites.reversed()) {
			if (sac.infinite()) ConstructionService.remove(ctx, p.pos(), j);
			else ConstructionService.grind(ctx, p.pos(), sac, TOUT, j);
		}
	}

	/** Finir de souder ou réparer des blocs déjà là, tout ou rien. Un opérateur en survie paie les composants qui manquent ; annuler les lui rend. */
	static Remede.Resultat souder(ServerPlayer joueur, Vue vue, List<BlockPos> cases) {
		Component non = Droits.outil(joueur);
		if (non != null) return Remede.Resultat.refus(non);
		if (!vue.valable()) return Remede.Resultat.refus(Textes.t("refus.disparu"));
		GridContext ctx = vue.ctx;
		PlayerComponentSource sac = new PlayerComponentSource(joueur);
		Map<Item, Integer> total = new LinkedHashMap<>();
		record Avant(BlockPos pos, net.minecraft.world.level.block.Block bloc, com.spacecraft.grid.construction.ConstructionState etat) {}
		List<Avant> avant = new ArrayList<>();
		for (BlockPos c : new java.util.LinkedHashSet<>(cases.stream().map(p -> MultiCellBlock.owner(ctx, p)).toList())) {
			BlockState etat = ctx.getBlockState(c);
			ConstructionDefinition def = ConstructionDefinitions.get(etat);
			if (def == null) return Remede.Resultat.refus(Textes.t("refus.disparu"));
			if (BuildStage.isComplete(etat)) continue;
			if (Droits.loin(joueur, ctx, c)) return Remede.Resultat.refus(Textes.t("refus.loin"));
			if (!com.spacecraft.logic.LogicPermissions.mayConfigure(joueur, ctx, c)) return Remede.Resultat.refus(Textes.t("refus.droit"));
			var lu = ConstructionService.read(ctx, c);
			if (lu == null) return Remede.Resultat.refus(Textes.t("refus.disparu"));
			for (int u = lu.mounted(); u < def.unitCount(); u++) total.merge(def.unit(u), 1, Integer::sum);
			avant.add(new Avant(c, etat.getBlock(), lu));
		}
		if (!joueur.hasInfiniteMaterials()) for (Map.Entry<Item, Integer> e : total.entrySet()) { int a = sac.count(e.getKey()); if (a < e.getValue()) return Remede.Resultat.refus(Textes.t("refus.composant", e.getValue(), Component.translatable(e.getKey().getDescriptionId()), a)); }
		for (Avant a : avant) ConstructionService.weld(ctx, a.pos, sac, TOUT);
		sac.commit();
		boolean paye = !joueur.hasInfiniteMaterials();
		return Remede.Resultat.fait(j -> {
			if (!vue.valable()) return Textes.t("refus.disparu");
			for (Avant a : avant) {
				if (!ctx.getBlockState(a.pos).is(a.bloc) || !BuildStage.isComplete(ctx.getBlockState(a.pos))) return Textes.t("annuler.change");
				if (Droits.loin(j, ctx, a.pos)) return Textes.t("refus.loin");
				if (!com.spacecraft.logic.LogicPermissions.mayConfigure(j, ctx, a.pos)) return Textes.t("refus.droit");
			}
			for (Avant a : avant) ConstructionService.set(ctx, a.pos, a.etat);
			if (paye) total.forEach((o, n) -> j.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(o, n)));
			return null;
		});
	}
}
