package fr.spacecrash.wreck;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Les modèles d'épaves, dessinés par le code : chaque épave est tirée au hasard
 * (taille, coque, ailes, cargaison), donc deux épaves ne se ressemblent jamais tout à fait.
 */
public final class Designs {
	public static final String SUPPLIES = "spacecrash:wreck/supplies";
	public static final String TECH = "spacecrash:wreck/tech";
	public static final String RARE = "spacecrash:wreck/rare";
	public static final String ORES = "spacecrash:wreck/ores";
	public static final String MILITARY = "spacecrash:wreck/military";
	public static final String SURVIVAL = "spacecrash:wreck/survival";

	public static final List<String> KINDS = List.of("fighter", "shuttle", "freighter", "station", "debris",
		"probe", "pod", "miner", "corvette", "outpost");

	private Designs() {
	}

	public static Wreck create(String kind, RandomSource random) {
		return switch (kind) {
			case "fighter" -> fighter(random);
			case "shuttle" -> shuttle(random);
			case "freighter" -> freighter(random);
			case "station" -> station(random);
			case "probe" -> probe(random);
			case "pod" -> pod(random);
			case "miner" -> miner(random);
			case "corvette" -> corvette(random);
			case "outpost" -> outpost(random);
			default -> debris(random);
		};
	}

	/** Le nom affiché d'un modèle. */
	public static String label(String kind) {
		return switch (kind) {
			case "fighter" -> "Chasseur";
			case "shuttle" -> "Navette";
			case "freighter" -> "Cargo";
			case "station" -> "Station";
			case "probe" -> "Sonde";
			case "pod" -> "Capsule de survie";
			case "miner" -> "Foreuse";
			case "corvette" -> "Corvette";
			case "outpost" -> "Avant-poste";
			default -> "Débris";
		};
	}

	// ---------------------------------------------------------------- coques

	/** Ce que la coque a laissé : utile pour poser l'intérieur et les moteurs. */
	private record Hull(int length, float halfWidth, float halfHeight, int centerY, BlockState skin, BlockState accent) {
	}

	/**
	 * Une coque fuselée le long de X. power règle la forme : 2 = ronde, 4 = presque carrée.
	 * noseShare : la part de la longueur qui s'affine vers le nez.
	 */
	private static Hull hull(Wreck wreck, int length, float halfWidth, float halfHeight, float power, float noseShare, RandomSource random) {
		boolean heavy = random.nextFloat() < 0.35F;
		BlockState skin = heavy ? Parts.heavyArmor() : Parts.lightArmor();
		BlockState accent = heavy ? Parts.lightArmor() : Parts.heavyArmor();
		int centerY = Mth.ceil(halfHeight) + 1;
		wreck.length = length;
		for (int x = 0; x < length; x++) {
			float t = x / (float) (length - 1);
			float shape = t > 1.0F - noseShare ? (1.0F - t) / noseShare : 1.0F;
			shape = (float) Math.sqrt(Math.max(shape, 0.0F));
			if (t < 0.1F) {
				shape *= 0.88F + t;
			}
			float hw = Math.max(0.6F, halfWidth * shape);
			float hh = Math.max(0.6F, halfHeight * shape);
			int reachZ = Mth.ceil(hw) + 1;
			int reachY = Mth.ceil(hh) + 1;
			boolean thin = hw < 1.5F || hh < 1.5F;
			for (int y = centerY - reachY; y <= centerY + reachY; y++) {
				for (int z = -reachZ; z <= reachZ; z++) {
					double outer = Math.pow(Math.abs(z) / (hw + 0.5), power) + Math.pow(Math.abs(y - centerY) / (hh + 0.5), power);
					if (outer > 1.0) {
						continue;
					}
					double inner = thin ? 2.0 : Math.pow(Math.abs(z) / (hw - 0.5), power) + Math.pow(Math.abs(y - centerY) / (hh - 0.5), power);
					boolean shell = inner > 1.0 || x == 0 || x == length - 1;
					if (!shell) {
						wreck.air(x, y, z);
						continue;
					}
					BlockState state = x % 6 == 3 ? accent : skin;
					if (t > 0.66F && t < 0.97F && y > centerY && !thin) {
						state = Parts.window();
					}
					wreck.put(x, y, z, state);
				}
			}
		}
		return new Hull(length, halfWidth, halfHeight, centerY, skin, accent);
	}

	/** Le plancher (premier air au-dessus de la coque) et le plafond, colonne z = 0. */
	private static int floorAt(Wreck wreck, int x, int fromY) {
		for (int y = 0; y < fromY + 8; y++) {
			Wreck.Part part = wreck.get(x, y, 0);
			if (part != null && part.isAir()) {
				return y;
			}
		}
		return Integer.MIN_VALUE;
	}

	private static int ceilingAt(Wreck wreck, int x, int fromY) {
		for (int y = fromY + 8; y >= 0; y--) {
			Wreck.Part part = wreck.get(x, y, 0);
			if (part != null && part.isAir()) {
				return y;
			}
		}
		return Integer.MIN_VALUE;
	}

	/** Lumières au plafond et conteneurs sur le plancher. */
	private static void interior(Wreck wreck, Hull hull, int containers, float from, float to, String[] loot, boolean large, RandomSource random) {
		for (int x = 1; x < hull.length - 1; x++) {
			int ceiling = ceilingAt(wreck, x, hull.centerY);
			if (ceiling != Integer.MIN_VALUE && x % 4 == 2 && wreck.solidAt(x, ceiling + 1, 0)) {
				wreck.put(x, ceiling, 0, Parts.light());
			}
		}
		int start = Math.max(1, (int) (hull.length * from));
		int end = Math.max(start + 1, (int) (hull.length * to));
		int placed = 0;
		for (int tries = 0; tries < containers * 6 && placed < containers; tries++) {
			int x = start + random.nextInt(end - start);
			int z = random.nextInt(3) - 1;
			int floor = -1;
			for (int y = 0; y < hull.centerY + 2; y++) {
				Wreck.Part below = wreck.get(x, y - 1, z);
				Wreck.Part here = wreck.get(x, y, z);
				if (here != null && here.isAir() && below != null && !below.isAir()) {
					floor = y;
					break;
				}
			}
			if (floor < 0) {
				continue;
			}
			wreck.put(x, floor, z, Parts.cargo(large && random.nextBoolean()), Wreck.Stage.COMPLETE, loot[random.nextInt(loot.length)]);
			placed++;
		}
		if (placed == 0 && containers > 0) {
			// Coque trop fine pour avoir un intérieur : le conteneur est encastré dans le bas de la coque.
			int x = Math.max(1, (start + end) / 2);
			for (int y = 0; y <= hull.centerY; y++) {
				if (wreck.solidAt(x, y, 0)) {
					wreck.put(x, y, 0, Parts.cargo(false), Wreck.Stage.COMPLETE, loot[random.nextInt(loot.length)]);
					break;
				}
			}
		}
	}

	/** Les tuyères à l'arrière : un anneau de blindage lourd autour d'un trou. */
	private static void nozzle(Wreck wreck, int centerY, int z, boolean big) {
		int reach = big ? 2 : 1;
		for (int dy = -reach; dy <= reach; dy++) {
			for (int dz = -reach; dz <= reach; dz++) {
				boolean ring = Math.max(Math.abs(dy), Math.abs(dz)) == reach;
				if (ring) {
					wreck.put(-1, centerY + dy, z + dz, Parts.heavyArmor());
					if (big && Math.abs(dy) + Math.abs(dz) < reach * 2) {
						wreck.put(-2, centerY + dy, z + dz, Parts.heavyArmor());
					}
				} else {
					wreck.air(-1, centerY + dy, z + dz);
				}
			}
		}
	}

	private static void wings(Wreck wreck, Hull hull, int span, int y, float from, float to, BlockState tip) {
		int start = (int) (hull.length * from);
		int end = Math.max(start + 2, (int) (hull.length * to));
		int root = Mth.ceil(hull.halfWidth);
		for (int x = start; x <= end; x++) {
			float along = (x - start) / (float) (end - start);
			int reach = Math.max(1, Math.round(span * (1.0F - along * 0.7F)));
			for (int side = -1; side <= 1; side += 2) {
				for (int i = 0; i <= reach; i++) {
					BlockState state = i == reach ? tip : hull.skin;
					wreck.putIfEmpty(x, y, side * (root + i), state);
				}
			}
		}
	}

	// ---------------------------------------------------------------- modèles

	private static Wreck fighter(RandomSource random) {
		Wreck wreck = new Wreck("fighter");
		int length = 9 + random.nextInt(5);
		Hull hull = hull(wreck, length, 1.6F + random.nextFloat() * 0.5F, 1.3F + random.nextFloat() * 0.4F, 2.0F, 0.45F, random);
		wings(wreck, hull, 4 + random.nextInt(4), hull.centerY - 1, 0.18F, 0.6F, hull.accent);
		// Dérive verticale à l'arrière.
		int top = hull.centerY + Mth.ceil(hull.halfHeight);
		for (int x = 0; x < 3; x++) {
			for (int y = top; y <= top + 3 - x; y++) {
				wreck.putIfEmpty(x, y, 0, hull.skin);
			}
		}
		wreck.put(1, top + 4, 0, Parts.facing("antenna", Direction.UP));
		nozzle(wreck, hull.centerY, 0, false);
		interior(wreck, hull, 1, 0.25F, 0.6F, new String[] {TECH, SUPPLIES}, false, random);
		return wreck;
	}

	private static Wreck shuttle(RandomSource random) {
		Wreck wreck = new Wreck("shuttle");
		int length = 13 + random.nextInt(5);
		Hull hull = hull(wreck, length, 2.6F + random.nextFloat() * 0.6F, 2.3F + random.nextFloat() * 0.5F, 2.4F, 0.35F, random);
		wings(wreck, hull, 2 + random.nextInt(2), hull.centerY - 1, 0.2F, 0.45F, hull.accent);
		int top = hull.centerY + Mth.ceil(hull.halfHeight);
		wreck.put(length / 2, top + 1, 0, Parts.facing("antenna", Direction.UP));
		int offset = Math.max(1, Mth.floor(hull.halfWidth) - 1);
		nozzle(wreck, hull.centerY - 1, -offset, false);
		nozzle(wreck, hull.centerY - 1, offset, false);
		interior(wreck, hull, 2 + random.nextInt(2), 0.15F, 0.62F, new String[] {SUPPLIES, SUPPLIES, TECH}, false, random);
		return wreck;
	}

	private static Wreck freighter(RandomSource random) {
		Wreck wreck = new Wreck("freighter");
		int length = 20 + random.nextInt(7);
		Hull hull = hull(wreck, length, 3.5F + random.nextFloat(), 3.0F + random.nextFloat() * 0.8F, 4.0F, 0.22F, random);
		int top = hull.centerY + Mth.ceil(hull.halfHeight);
		// Conteneurs arrimés sur le dos.
		for (int x = 3; x < length * 0.7F; x += 3) {
			if (random.nextFloat() < 0.7F) {
				wreck.put(x, top + 1, -1, Parts.cargo(false), Wreck.Stage.COMPLETE, SUPPLIES);
				wreck.put(x, top + 1, 1, Parts.cargo(false), Wreck.Stage.COMPLETE, random.nextFloat() < 0.2F ? RARE : SUPPLIES);
			}
		}
		wreck.put(length - 5, top + 1, 0, Parts.facing("antenna", Direction.UP));
		int offset = Math.max(2, Mth.floor(hull.halfWidth) - 1);
		nozzle(wreck, hull.centerY, -offset, true);
		nozzle(wreck, hull.centerY, offset, true);
		interior(wreck, hull, 6 + random.nextInt(5), 0.1F, 0.72F, new String[] {SUPPLIES, SUPPLIES, TECH, RARE}, true, random);
		return wreck;
	}

	private static Wreck station(RandomSource random) {
		Wreck wreck = new Wreck("station");
		int half = 3 + random.nextInt(2);
		int center = half;
		// Le cœur : un cube creux en blindage lourd, une rangée de hublots au milieu.
		for (int x = -half; x <= half; x++) {
			for (int y = -half; y <= half; y++) {
				for (int z = -half; z <= half; z++) {
					boolean shell = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z))) == half;
					if (!shell) {
						wreck.air(x, center + y, z);
					} else if (y == 0 && !(Math.abs(x) == half && Math.abs(z) == half)) {
						wreck.put(x, center + y, z, Parts.window());
					} else {
						wreck.put(x, center + y, z, (x + y + z) % 4 == 0 ? Parts.lightArmor() : Parts.heavyArmor());
					}
				}
			}
		}
		wreck.put(0, center + half - 1, 0, Parts.light());
		for (int i = 0; i < 3 + random.nextInt(3); i++) {
			int x = random.nextInt(half * 2 - 1) - half + 1;
			int z = random.nextInt(half * 2 - 1) - half + 1;
			wreck.put(x, center - half + 1, z, Parts.cargo(false), Wreck.Stage.COMPLETE, random.nextFloat() < 0.25F ? RARE : TECH);
		}
		wreck.put(0, center + half + 1, 0, Parts.facing("antenna", Direction.UP));
		wreck.put(0, center + half + 2, 0, Parts.facing("antenna", Direction.UP));
		// Les bras, avec des panneaux solaires de chaque côté.
		Direction[] arms = {Direction.EAST, Direction.WEST, Direction.NORTH, Direction.SOUTH};
		int count = 2 + random.nextInt(3);
		for (int a = 0; a < count; a++) {
			Direction arm = arms[a];
			Direction side = arm.getClockWise();
			int length = 8 + random.nextInt(8);
			for (int i = half + 1; i <= half + length; i++) {
				int x = arm.getStepX() * i;
				int z = arm.getStepZ() * i;
				wreck.put(x, center, z, Parts.lightArmor());
				if ((i - half) % 2 == 0 && i < half + length - 2) {
					for (int s = 1; s <= 3; s++) {
						for (int sign = -1; sign <= 1; sign += 2) {
							wreck.put(x + side.getStepX() * s * sign, center, z + side.getStepZ() * s * sign, Parts.solarPanel(Direction.UP, arm));
						}
					}
				}
			}
			// Un petit module au bout du bras.
			int ex = arm.getStepX() * (half + length + 2);
			int ez = arm.getStepZ() * (half + length + 2);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						wreck.put(ex + dx, center + dy, ez + dz, dx == 0 && dy == 0 && dz == 0
							? Parts.cargo(false) : Parts.heavyArmor(), Wreck.Stage.COMPLETE,
							dx == 0 && dy == 0 && dz == 0 ? SUPPLIES : null);
					}
				}
			}
		}
		wreck.length = 0;
		return wreck;
	}

	/** Une sonde : un petit cœur blindé, deux grandes ailes de panneaux solaires, des antennes. */
	private static Wreck probe(RandomSource random) {
		Wreck wreck = new Wreck("probe");
		int c = 2;
		for (int x = -1; x <= 1; x++) {
			for (int y = -1; y <= 1; y++) {
				for (int z = -1; z <= 1; z++) {
					wreck.put(x, c + y, z, x == 0 && y == 0 && z == 0 ? Parts.cargo(false) : Parts.heavyArmor(),
						Wreck.Stage.COMPLETE, x == 0 && y == 0 && z == 0 ? TECH : null);
				}
			}
		}
		// Le conteneur doit rester accessible : une face ouverte.
		wreck.air(0, c, -1);
		int span = 6 + random.nextInt(4);
		for (int side = -1; side <= 1; side += 2) {
			wreck.put(0, c, side * 2, Parts.lightArmor());
			for (int i = 3; i <= span + 2; i++) {
				for (int x = -1; x <= 1; x++) {
					wreck.put(x, c, side * i, x == 0 && i % 3 == 0 ? Parts.lightArmor() : Parts.solarPanel(Direction.UP, Direction.EAST));
				}
			}
		}
		for (int y = 1; y <= 3; y++) {
			wreck.put(0, c + 1 + y, 0, Parts.facing("antenna", Direction.UP));
		}
		wreck.put(2, c, 0, Parts.facing("antenna", Direction.EAST));
		wreck.put(-2, c, 0, Parts.facing("oxygen_tank", Direction.WEST));
		wreck.length = 4;
		return wreck;
	}

	/** Une capsule de survie : petite, ronde, avec des réserves pour tenir. */
	private static Wreck pod(RandomSource random) {
		Wreck wreck = new Wreck("pod");
		Hull hull = hull(wreck, 6 + random.nextInt(2), 2.0F, 2.0F, 2.0F, 0.5F, random);
		wreck.put(0, hull.centerY, 0, Parts.facing("hydrogen_tank", Direction.WEST));
		wreck.put(-1, hull.centerY, 0, Parts.heavyArmor());
		int top = hull.centerY + Mth.ceil(hull.halfHeight);
		wreck.put(2, top + 1, 0, Parts.facing("antenna", Direction.UP));
		interior(wreck, hull, 2, 0.2F, 0.8F, new String[] {SURVIVAL, SURVIVAL, SUPPLIES}, false, random);
		return wreck;
	}

	/** Une foreuse minière : une coque trapue, des foreuses au nez, des soutes pleines de minerai. */
	private static Wreck miner(RandomSource random) {
		Wreck wreck = new Wreck("miner");
		int length = 14 + random.nextInt(5);
		Hull hull = hull(wreck, length, 2.6F + random.nextFloat() * 0.5F, 2.2F + random.nextFloat() * 0.4F, 3.0F, 0.15F, random);
		// Les foreuses, en carré devant le nez.
		for (int y = -1; y <= 1; y++) {
			for (int z = -1; z <= 1; z++) {
				if (Math.abs(y) + Math.abs(z) < 2 || random.nextFloat() < 0.5F) {
					wreck.put(length, hull.centerY + y, z, Parts.facing("ship_drill", Direction.EAST));
				}
			}
		}
		// Des bras de foreuse sur les côtés.
		int side = Mth.ceil(hull.halfWidth) + 1;
		for (int sign = -1; sign <= 1; sign += 2) {
			for (int x = length - 4; x < length; x++) {
				wreck.putIfEmpty(x, hull.centerY - 1, sign * side, hull.accent);
			}
			wreck.put(length, hull.centerY - 1, sign * side, Parts.facing("ship_drill", Direction.EAST));
		}
		int offset = Math.max(1, Mth.floor(hull.halfWidth) - 1);
		nozzle(wreck, hull.centerY, -offset, false);
		nozzle(wreck, hull.centerY, offset, false);
		interior(wreck, hull, 4 + random.nextInt(3), 0.1F, 0.7F, new String[] {ORES, ORES, ORES, SUPPLIES}, true, random);
		return wreck;
	}

	/** Une corvette : blindage lourd, canons sur les ailes, lance-missiles sur le dos. */
	private static Wreck corvette(RandomSource random) {
		Wreck wreck = new Wreck("corvette");
		int length = 16 + random.nextInt(5);
		Hull hull = hull(wreck, length, 2.6F + random.nextFloat() * 0.5F, 1.9F + random.nextFloat() * 0.4F, 2.5F, 0.4F, random);
		// La coque d'une corvette est toujours en blindage lourd.
		for (var entry : wreck.parts.long2ObjectEntrySet()) {
			if (entry.getValue().state().is(Parts.lightArmor().getBlock())) {
				entry.setValue(new Wreck.Part(Parts.heavyArmor(), entry.getValue().stage(), null));
			}
		}
		int root = Mth.ceil(hull.halfWidth);
		int span = 3 + random.nextInt(2);
		int start = (int) (length * 0.25F);
		int end = (int) (length * 0.55F);
		for (int x = start; x <= end; x++) {
			for (int sign = -1; sign <= 1; sign += 2) {
				for (int i = 0; i <= span; i++) {
					wreck.putIfEmpty(x, hull.centerY, sign * (root + i), Parts.heavyArmor());
				}
			}
		}
		for (int sign = -1; sign <= 1; sign += 2) {
			wreck.put(end + 1, hull.centerY, sign * (root + span), Parts.facing("gatling_gun", Direction.EAST));
			wreck.put(end + 1, hull.centerY, sign * (root + span - 1), Parts.facing("gatling_gun", Direction.EAST));
		}
		int top = hull.centerY + Mth.ceil(hull.halfHeight);
		wreck.put(length / 2, top + 1, -1, Parts.facing("missile_launcher", Direction.EAST));
		wreck.put(length / 2, top + 1, 1, Parts.facing("missile_launcher", Direction.EAST));
		wreck.put(length / 3, top + 1, 0, Parts.facing("antenna", Direction.UP));
		int offset = Math.max(1, Mth.floor(hull.halfWidth) - 1);
		nozzle(wreck, hull.centerY, -offset, true);
		nozzle(wreck, hull.centerY, offset, true);
		interior(wreck, hull, 2 + random.nextInt(2), 0.2F, 0.6F, new String[] {MILITARY, MILITARY, TECH}, false, random);
		return wreck;
	}

	/** Un avant-poste : un module d'habitation posé sur ses pieds, abandonné. */
	private static Wreck outpost(RandomSource random) {
		Wreck wreck = new Wreck("outpost");
		int hx = 4 + random.nextInt(2);
		int hz = 3 + random.nextInt(2);
		int floor = 3;
		int height = 5;
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				for (int y = 0; y < height; y++) {
					boolean shell = Math.abs(x) == hx || Math.abs(z) == hz || y == 0 || y == height - 1;
					if (!shell) {
						wreck.air(x, floor + y, z);
					} else if ((y == 2 || y == 3) && (Math.abs(x) == hx) != (Math.abs(z) == hz) && (x + z) % 2 == 0) {
						wreck.put(x, floor + y, z, Parts.window());
					} else {
						wreck.put(x, floor + y, z, y == 0 || y == height - 1 ? Parts.heavyArmor() : Parts.lightArmor());
					}
				}
			}
		}
		// Le sas : une ouverture sur une face.
		wreck.air(-hx, floor + 1, 0);
		wreck.air(-hx, floor + 2, 0);
		// Les pieds, terminés par un train d'atterrissage.
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				int x = sx * (hx - 1);
				int z = sz * (hz - 1);
				wreck.put(x, 1, z, Parts.heavyArmor());
				wreck.put(x, 2, z, Parts.heavyArmor());
				wreck.put(x, 0, z, Parts.facing("landing_gear", Direction.DOWN));
			}
		}
		// Le toit : panneaux solaires et antenne.
		int roof = floor + height;
		for (int x = -hx + 1; x <= hx - 1; x++) {
			for (int z = -hz + 1; z <= hz - 1; z++) {
				if ((x + hx) % 3 != 0) {
					wreck.put(x, roof, z, Parts.solarPanel(Direction.UP, Direction.EAST));
				}
			}
		}
		wreck.put(hx - 1, roof, hz - 1, Parts.facing("antenna", Direction.UP));
		wreck.put(hx - 1, roof + 1, hz - 1, Parts.facing("antenna", Direction.UP));
		wreck.put(hx + 1, floor + 1, 0, Parts.facing("oxygen_tank", Direction.UP));
		wreck.put(hx + 1, floor + 2, 0, Parts.facing("oxygen_tank", Direction.UP));
		// Dedans : lumières et réserves.
		wreck.put(0, floor + height - 2, 0, Parts.light());
		int containers = 3 + random.nextInt(3);
		for (int i = 0; i < containers; i++) {
			int x = random.nextInt(hx * 2 - 1) - hx + 1;
			int z = random.nextBoolean() ? hz - 1 : -hz + 1;
			wreck.put(x, floor + 1, z, Parts.cargo(false), Wreck.Stage.COMPLETE, i == 0 ? SURVIVAL : random.nextFloat() < 0.3F ? TECH : SUPPLIES);
		}
		wreck.length = 0;
		return wreck;
	}

	/** Des morceaux de coque arrachés, éparpillés. */
	private static Wreck debris(RandomSource random) {
		Wreck wreck = new Wreck("debris");
		int chunks = 4 + random.nextInt(4);
		for (int c = 0; c < chunks; c++) {
			int cx = random.nextInt(21) - 10;
			int cy = 4 + random.nextInt(9) - 4;
			int cz = random.nextInt(21) - 10;
			int size = 3 + random.nextInt(8);
			BlockState skin = random.nextBoolean() ? Parts.lightArmor() : Parts.heavyArmor();
			int x = cx;
			int y = cy;
			int z = cz;
			for (int i = 0; i < size; i++) {
				wreck.put(x, y, z, i == 2 && random.nextFloat() < 0.3F ? Parts.window() : skin);
				switch (random.nextInt(4)) {
					case 0 -> x += random.nextBoolean() ? 1 : -1;
					case 1 -> z += random.nextBoolean() ? 1 : -1;
					case 2 -> y += random.nextBoolean() ? 1 : -1;
					default -> x += 1;
				}
			}
			if (random.nextFloat() < 0.4F) {
				wreck.put(cx, cy + 1, cz, Parts.cargo(false), Wreck.Stage.COMPLETE, random.nextFloat() < 0.15F ? TECH : SUPPLIES);
			}
		}
		wreck.length = 0;
		return wreck;
	}
}
