package com.spacecraftcombat.control;

import com.spacecraft.logic.ActionCall;
import com.spacecraft.logic.ActionDef;
import com.spacecraft.logic.ArgType;
import com.spacecraft.logic.BlockActions;
import com.spacecraft.logic.PropertyDef;
import com.spacecraft.logic.PropertyRegistry;
import com.spacecraft.registry.ModBlockEntities;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.weapon.CombatWeaponBlockEntity;
import com.spacecraftcombat.weapon.WeaponCore;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;

/** Actions et mesures offertes aux barres, au terminal et aux programmes du mod. */
public final class CombatActions {
	private CombatActions() {
	}

	private static ActionDef action(String id, Predicate<ActionCall> run) {
		return new ActionDef(id, "action.spacecraft_combat." + id, ArgType.NONE, false, run::test);
	}

	private static ActionDef weapon(String id, Predicate<CombatWeaponBlockEntity> run) {
		return new ActionDef(id, "action.spacecraft." + id, ArgType.NONE, false,
			call -> call.block() instanceof CombatWeaponBlockEntity weapon && run.test(weapon));
	}

	public static void initialize() {
		BlockActions.register(CombatContent.weaponType,
			List.of(weapon("shoot_toggle", weapon -> weapon.setContinuous(!weapon.isContinuous())), weapon("shoot_on", weapon -> weapon.setContinuous(true)),
				weapon("shoot_off", weapon -> weapon.setContinuous(false)), weapon("shoot_once", CombatWeaponBlockEntity::shootOnce)));
		PropertyRegistry.register(CombatContent.weaponType,
			List.of(PropertyDef.number("ammo", block -> block instanceof CombatWeaponBlockEntity weapon ? Math.max(0, weapon.rounds()) : 0)));

		List<ActionDef> seat = new ArrayList<>();
		for (int i = 0; i < WeaponCore.GROUPS; i++) {
			int group = i;
			seat.add(action("combat_group_" + (i + 1), call -> {
				Domain domain = domain(call);
				if (domain == null) {
					return false;
				}
				domain.prefs().toggle(group);
				domain.changed();
				return true;
			}));
		}
		seat.add(action("combat_group_next", call -> {
			Domain domain = domain(call);
			return domain != null && CommandPost.nextGroup(domain);
		}));
		seat.add(action("combat_profile_next", call -> {
			Domain domain = domain(call);
			DeviceBlockEntity distributor = domain == null ? null : domain.power().distributor();
			if (distributor == null || !distributor.isPowered()) {
				return false;
			}
			distributor.setProfile((distributor.profile() + 1) % (DeviceBlockEntity.CUSTOM + 1));
			return true;
		}));
		BlockActions.register(ModBlockEntities.COCKPIT, seat);
	}

	private static Domain domain(ActionCall call) {
		return call.context().level() instanceof ServerLevel level && call.context().ship().orElse(null) instanceof ShipEntity ship
			? FireControl.domain(level, ship) : null;
	}
}
