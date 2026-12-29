package com.spacecraftcombat.client.render;

import java.util.Map;

/** Aspect d'un tir (§ 3) : couleurs ARVB sans transparence, dimensions en blocs. */
public record ShotLook(Form form, int color, int core, double length, double size, boolean smoke) {
	public enum Form {
		/** Trait en vol. */
		TRACER,
		/** Sphère lumineuse suivie d'une courte traîne. */
		BALL,
		/** Corps sombre, flamme et fumée. */
		MISSILE,
		/** Anneau. */
		RING,
		/** Flèche longue et fine. */
		ARROW,
		/** Trait instantané. */
		BEAM
	}

	private static final Map<String, ShotLook> LOOKS = Map.ofEntries(
		Map.entry("gatling", new ShotLook(Form.TRACER, 0xFFD23A, 0xFFF6C0, 6, 0.05, false)),
		Map.entry("heavy_machinegun", new ShotLook(Form.TRACER, 0xFF8A1E, 0xFFE0A0, 7, 0.07, false)),
		Map.entry("autocannon", new ShotLook(Form.TRACER, 0xFF7A1A, 0xFFD890, 9, 0.1, true)),
		Map.entry("heavy_cannon", new ShotLook(Form.TRACER, 0xFF4A1C, 0xFFC070, 11, 0.16, true)),
		Map.entry("flak", new ShotLook(Form.TRACER, 0xFFC94A, 0xFFF0B0, 3, 0.05, false)),
		Map.entry("ion_cannon", new ShotLook(Form.BALL, 0x3A8CFF, 0xCFE6FF, 3, 0.28, false)),
		Map.entry("heavy_ion", new ShotLook(Form.BALL, 0x1E5CFF, 0xB8F0FF, 4, 0.45, false)),
		Map.entry("light_plasma", new ShotLook(Form.BALL, 0x8CFF6A, 0xE4FFD0, 2.5, 0.25, false)),
		Map.entry("medium_plasma", new ShotLook(Form.BALL, 0x2FE04A, 0xC8FFC0, 3, 0.4, false)),
		Map.entry("heavy_plasma", new ShotLook(Form.BALL, 0x18C83A, 0xFFFFFF, 4, 0.6, false)),
		Map.entry("light_missile", new ShotLook(Form.MISSILE, 0xFFB050, 0xFFF0C0, 1.4, 0.12, true)),
		Map.entry("standard_missile", new ShotLook(Form.MISSILE, 0xFFA040, 0xFFF0C0, 2, 0.16, true)),
		Map.entry("heavy_missile", new ShotLook(Form.MISSILE, 0xFF8C1A, 0xFFF0B0, 2.8, 0.24, true)),
		Map.entry("torpedo", new ShotLook(Form.MISSILE, 0xFF5020, 0xFFD090, 4, 0.36, true)),
		Map.entry("artillery", new ShotLook(Form.TRACER, 0xFF7A20, 0xFFE0A0, 8, 0.2, true)),
		Map.entry("railgun", new ShotLook(Form.ARROW, 0x7FD8FF, 0xFFFFFF, 26, 0.12, false)),
		Map.entry("light_laser", new ShotLook(Form.BEAM, 0xFF2A2A, 0xFF8A8A, 0, 0.05, false)),
		Map.entry("heavy_laser", new ShotLook(Form.BEAM, 0xFF1A1A, 0xFFFFFF, 0, 0.13, false)),
		Map.entry("emp_cannon", new ShotLook(Form.BALL, 0xA24BFF, 0xF0D8FF, 3, 0.38, false)),
		Map.entry("disruptor", new ShotLook(Form.RING, 0x2FF0F0, 0xE0FFFF, 1.5, 0.45, false)));
	/** Intercepteur de la tourelle anti-IEM. */
	public static final ShotLook INTERCEPTOR = new ShotLook(Form.TRACER, 0xF0F6FF, 0xFFFFFF, 8, 0.06, false);

	public static ShotLook of(String weapon) {
		return LOOKS.getOrDefault(weapon, INTERCEPTOR);
	}
}
