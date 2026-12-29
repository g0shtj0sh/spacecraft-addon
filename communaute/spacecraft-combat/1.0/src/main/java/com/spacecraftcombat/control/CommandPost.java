package com.spacecraftcombat.control;

import com.spacecraft.content.blockentity.SEBlockEntity;
import com.spacecraft.seat.SeatSession;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.defense.AntiEmpBlockEntity;
import com.spacecraftcombat.net.CombatNet;
import com.spacecraftcombat.net.CommandPayload;
import com.spacecraftcombat.net.HudSender;
import com.spacecraftcombat.weapon.CombatArm;
import com.spacecraftcombat.weapon.WeaponCore;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Ordres reçus d'un poste déjà validé. Les réglages portés par un bloc demandent en plus le droit natif de le configurer. */
public final class CommandPost {
	private static final double ORIGIN_SLACK = 32;

	private CommandPost() {
	}

	public static boolean handle(ServerLevel level, Domain domain, SeatSession session, ServerPlayer player, CommandPayload payload) {
		ShipPrefs prefs = domain.prefs();
		int a = payload.a();
		int b = payload.b();
		switch (payload.op()) {
			case TRIGGER -> {
				domain.hold(player, a == 1);
				return true;
			}
			case FORCE -> {
				domain.force(player, a == 1);
				return true;
			}
			case RELEASE -> {
				domain.designate(player, null);
				return true;
			}
			case DESIGNATE -> {
				return designate(level, domain, session, player, payload);
			}
			case DAMAGE -> {
				HudSender.damage(player, domain);
				return true;
			}
			case FLAG -> {
				prefs.flip(a);
				domain.changed();
				return true;
			}
			case GROUP_TOGGLE, GROUP_MODE, GROUP_MOVE, GROUP_WEIGHT, GROUP_NAME, TRACK, REFERENCE -> {
				if (a < 0 || a >= WeaponCore.GROUPS) {
					return false;
				}
				switch (payload.op()) {
					case GROUP_TOGGLE -> prefs.toggle(a);
					case GROUP_MODE -> prefs.mode(a, b);
					case GROUP_MOVE -> prefs.move(a, b == 0 ? -1 : 1);
					case GROUP_WEIGHT -> prefs.weight(a, b);
					case GROUP_NAME -> prefs.rename(a, payload.text());
					case TRACK -> prefs.track(a);
					default -> prefs.reference(a, payload.id());
				}
				domain.changed();
				return true;
			}
			case GROUP_NEXT -> {
				return nextGroup(domain);
			}
			case COMPUTER -> {
				prefs.computer(a == 1 ? nextComputer(domain) : payload.id());
				domain.changed();
				return true;
			}
			case ARM_GROUP, ARM_SECONDARY -> {
				CombatArm arm = arm(level, domain, payload.id());
				if (arm == null || !CombatNet.mayConfigure(player, arm.combat$block()) || a < 0 || a >= WeaponCore.GROUPS) {
					return false;
				}
				if (payload.op() == CommandPayload.Op.ARM_GROUP) {
					arm.combat$core().setGroups(arm.combat$core().groups() ^ 1 << a);
				} else {
					arm.combat$core().setSecondary(!arm.combat$core().secondary());
				}
				return true;
			}
			case ANTI_EMP -> {
				boolean changed = false;
				for (SEBlockEntity block : HudSender.blocks(domain)) {
					if (block instanceof AntiEmpBlockEntity turret && CombatNet.mayConfigure(player, turret)) {
						turret.setMode(a);
						changed = true;
					}
				}
				return changed;
			}
			case RELAY, RELAY_ORDER -> {
				DeviceBlockEntity relay = relay(domain);
				if (relay == null || !CombatNet.mayConfigure(player, relay)) {
					return false;
				}
				if (payload.op() == CommandPayload.Op.RELAY) {
					relay.setShedding(a == 1);
				} else {
					relay.setOrder(a);
				}
				return true;
			}
			case PROFILE, WEIGHT, RESERVE -> {
				DeviceBlockEntity distributor = domain.power().distributor();
				if (distributor == null || !distributor.isPowered() || !CombatNet.mayConfigure(player, distributor)) {
					return false;
				}
				switch (payload.op()) {
					case PROFILE -> distributor.setProfile(a);
					case RESERVE -> distributor.setReserve(a);
					default -> {
						return distributor.setWeight(a, b);
					}
				}
				return true;
			}
		}
		return false;
	}

	/** Passe à l'arme suivante : un seul groupe actif, parmi ceux qui ont une arme à bord. */
	static boolean nextGroup(Domain domain) {
		int armed = 0;
		for (SEBlockEntity block : HudSender.blocks(domain)) {
			if (block instanceof CombatArm arm && arm.combat$active()) {
				armed |= arm.combat$core().groups();
			}
		}
		if (!domain.prefs().next(armed)) {
			return false;
		}
		domain.changed();
		return true;
	}

	/** Relais en état de ce vaisseau ; éteint par son interrupteur, il reste réglable depuis le poste. */
	public static @Nullable DeviceBlockEntity relay(Domain domain) {
		DeviceBlockEntity best = domain.power().relay();
		if (best != null && best.isPowered()) {
			return best;
		}
		best = null;
		for (SEBlockEntity block : HudSender.blocks(domain)) {
			if (block instanceof DeviceBlockEntity device && device.isRelay() && device.isWorking() && (device.isPowered() || !device.shedding())
				&& (best == null || device.blockId() < best.blockId())) {
				best = device;
			}
		}
		return best;
	}

	/** Ordinateur en état qui suit celui en service, dans l'ordre stable des blocs ; 0 rend le choix automatique après le dernier. */
	private static long nextComputer(Domain domain) {
		long current = domain.prefs().computer();
		long next = 0;
		for (SEBlockEntity block : HudSender.blocks(domain)) {
			if (block instanceof DeviceBlockEntity device && device.computer() != null && device.isWorking() && device.blockId() > current
				&& (next == 0 || device.blockId() < next)) {
				next = device.blockId();
			}
		}
		return next;
	}

	private static @Nullable CombatArm arm(ServerLevel level, Domain domain, long id) {
		for (SEBlockEntity block : HudSender.blocks(domain)) {
			if (block instanceof CombatArm arm && arm.combat$active() && block.blockId() == id) {
				return arm;
			}
		}
		return null;
	}

	private static boolean designate(ServerLevel level, Domain domain, SeatSession session, ServerPlayer player, CommandPayload payload) {
		Vec3 origin = payload.origin();
		Vec3 direction = payload.direction();
		ShipEntity ship = session.ship();
		if (domain.computer() == null || ship == null || !Double.isFinite(origin.lengthSqr()) || !Double.isFinite(direction.lengthSqr())
			|| Math.abs(direction.length() - 1) > 1e-3) {
			return false;
		}
		Vec3 seat = session.context().toWorld(Vec3.atCenterOf(session.seat()));
		if (origin.distanceTo(seat) > ship.getBoundingRadius() + ORIGIN_SLACK) {
			return false;
		}
		Designation target = Designation.find(level, session, domain.root(), origin, direction);
		if (target == null || !target.visible(level, session, domain.root())) {
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.spacecraft_combat.no_target"));
			return false;
		}
		domain.designate(player, target);
		return true;
	}
}
