package com.spacecraftcombat.client;

import com.spacecraftcombat.content.CombatContent;
import com.spacecraftcombat.data.CombatConfig;
import com.spacecraftcombat.data.WeaponDef;
import com.spacecraftcombat.sim.WeaponCycle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Fiches d'arme calculées depuis les paramètres en service, jamais recopiées à la main. */
public final class WeaponSheet {
	private WeaponSheet() {
	}

	private static String n(double value) {
		String text = String.format(Locale.FRANCE, "%.2f", value);
		return text.contains(",") ? text.replaceAll("0+$", "").replaceAll(",$", "") : text;
	}

	private static Component tr(String key, Object... args) {
		return Component.translatable("gui.spacecraft_combat.sheet." + key, args);
	}

	public static List<Component> lines(WeaponDef def) {
		WeaponCycle.Spec spec = def.spec();
		List<Component> lines = new ArrayList<>();
		lines.add(tr("type", Component.translatable("gui.spacecraft_combat.type." + def.type().id()), n(100 * def.shieldMultiplier()), n(100 * def.hullMultiplier())));
		lines.add(def.projectiles() > 1 ? tr("damage_many", def.projectiles(), n(def.damage())) : tr("damage", n(def.damage())));
		lines.add(tr("rate", n(def.rate()), n(def.sustainedDps())));
		if (spec.seriesSize() > 1) {
			lines.add(tr("series", spec.seriesSize(), n(spec.seriesReloadTicks() / 20.0)));
		}
		if (spec.holdTicks() > 0) {
			lines.add(tr("hold", n(spec.holdTicks() / 20.0)));
		}
		lines.add(def.hitscan() ? tr("range_instant", n(def.range())) : tr("range", n(def.range()), n(def.speed())));
		lines.add(tr("power", n(spec.powerKw()), n(spec.energyPerShotKj())));
		if (def.explosive()) {
			lines.add(tr("blast", n(def.blastRadius())));
		}
		if (def.maxBlocks() > 1) {
			lines.add(tr("pierce", def.maxBlocks()));
		}
		if (def.coneHalfAngleDeg() > 0) {
			lines.add(tr("cone", n(def.coneHalfAngleDeg())));
		}
		if (def.empPoints() > 0) {
			lines.add(tr("emp", n(def.empPoints()), n(def.empRadius())));
		}
		if (def.disrupts()) {
			lines.add(tr("disrupt", n(CombatConfig.catalog().disruption().pauseTicks() / 20.0)));
		}
		CombatContent.Ammo ammo = CombatContent.ammo(def.id());
		if (def.usesAmmo() && ammo != null) {
			lines.add(tr("ammo", ammo.item().getName(ammo.item().getDefaultInstance())));
		}
		return lines;
	}

	static void initialize() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
			if (!id.getNamespace().equals(CombatContent.id("x").getNamespace())) {
				return;
			}
			List<Component> added = new ArrayList<>();
			String key = "tooltip.spacecraft_combat." + id.getPath();
			added.add(Component.translatable(key));
			if (CombatConfig.catalog().weapons().containsKey(id.getPath())) {
				added.addAll(lines(CombatConfig.catalog().weapon(id.getPath())));
			}
			int at = Math.min(1, lines.size());
			for (Component line : added) {
				lines.add(at++, line.copy().withStyle(ChatFormatting.GRAY));
			}
		});
	}

}
