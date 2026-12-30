package fr.scaddons.creatif.depanneur;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.grid.GridContext;
import com.spacecraft.logic.LogicPermissions;
import com.spacecraft.ship.ShipEntity;
import com.spacecraft.ship.ShipOwnership;
import fr.scaddons.creatif.Creatif;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Tous les contrôles de droits, sur le serveur, refaits à chaque geste. null : permis. */
public final class Droits {
	private Droits() {}
	/** Aussi loin qu'on peut réparer ou poser. */
	public static final double PORTEE = 96;

	/** Créatif ou opérateur, comme le reste de Creatif. */
	public static @Nullable Component outil(ServerPlayer joueur) {
		return joueur.isAlive() && !joueur.isSpectator() && Creatif.allowed(joueur) ? null : Textes.t("refus.outil");
	}

	/** Regarder : son vaisseau, celui de son équipe, ou tout pour un opérateur. */
	public static @Nullable Component regarder(ServerPlayer joueur, GridContext ctx, BlockPos pos) {
		if (ctx.ship().orElse(null) instanceof ShipEntity s) return ShipOwnership.mayModify(joueur, s) ? null : ShipOwnership.deniedMessage(s);
		return LogicPermissions.mayConfigure(joueur, ctx, pos) ? null : Textes.t("refus.base");
	}

	/** Changer un bloc : il existe encore, à portée, et le joueur a le droit de le régler. */
	public static @Nullable Component bloc(ServerPlayer joueur, SEBlockEntity be) {
		GridContext ctx = be.isRemoved() ? null : be.gridContext();
		if (ctx == null || ctx.level() != joueur.level()) return Textes.t("refus.disparu");
		Component non = outil(joueur);
		if (non != null) return non;
		if (loin(joueur, ctx, be.gridPos())) return Textes.t("refus.loin");
		return LogicPermissions.mayConfigure(joueur, ctx, be.gridPos()) ? null : Textes.t("refus.droit");
	}

	public static @Nullable Component piloter(ServerPlayer joueur, ShipEntity vaisseau) {
		Component non = outil(joueur);
		return non != null ? non : vaisseau.isRemoved() || vaisseau.level() != joueur.level() ? Textes.t("refus.disparu") : ShipOwnership.mayPilot(joueur, vaisseau) ? null : ShipOwnership.deniedMessage(vaisseau);
	}

	/** Réservé aux opérateurs (libérer un vaisseau ancré…). */
	public static @Nullable Component operateur(ServerPlayer joueur) { Component non = outil(joueur); return non != null ? non : ShipOwnership.isOperator(joueur) ? null : Textes.t("refus.operateur"); }

	public static boolean loin(ServerPlayer joueur, GridContext ctx, BlockPos pos) { return ctx.toWorld(net.minecraft.world.phys.Vec3.atCenterOf(pos)).distanceToSqr(joueur.position()) > PORTEE * PORTEE; }
}
