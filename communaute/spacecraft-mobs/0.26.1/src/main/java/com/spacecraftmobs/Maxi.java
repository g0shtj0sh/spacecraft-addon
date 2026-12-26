package com.spacecraftmobs;

import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.LoopType;
import com.spacecraft.ship.ShipEntity;
import com.spacecraftmobs.compat.Hulls;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mangeur maxi, 130 blocs de long. Sur une planète il fonce au sol en détruisant tout, et bondit sur les vaisseaux qui volent ;
 * il ne vole qu'après un bond. Dans l'espace il nage lentement, avec de brusques accélérations vers sa proie.
 * <p>Deux repères : au sol, le modèle est posé sur sa position ; ailleurs, tout son corps est orienté le long de {@link #way} autour de son centre.
 * <p>Sa donnée {@code animation} (commande /data) force une animation et l'arrête sur place.
 */
public class Maxi extends SpaceMob implements Enemy {
	// --- Dimensions, en blocs, à la taille normale (échelle 4) ---
	/** Hauteur du centre du corps au-dessus de sa position : posé au sol, puis dans l'axe. */
	private static final double LOW = 9.25, HIGH = 15;
	/** Distance du centre à la gueule et au bout de la queue, et rayon du corps. */
	public static final double MOUTH = 49, TAIL = 62, GIRTH = 9.5;

	// --- Réglages ---
	public static final double SIGHT = 640, PLAYER_SIGHT = 96;
	/** Hauteur maximale d'un bond au-dessus du sol. */
	public static final double MAX_JUMP = 250;
	/** Blocs détruits entre deux pontes, œufs par ponte, et limites pour ne pas noyer le monde. */
	public static final int LAY_EVERY = 10_000, CLUTCH = 5, MAX_EGGS = 30, LAY_REST = 60 * 20;
	/** Points de dégâts à chaque bloc de vaisseau pris dans la gueule, et nombre de blocs au plus par coup. */
	public static final float BITE = 700;
	private static final int BITE_BLOCKS = 55, RAM_BLOCKS = 35;
	/** Blocs de terrain qu'il avale par tick sans ralentir ; au-delà, il force et avance moins vite, jusqu'à {@link #STRAIN} de sa vitesse. */
	private static final double APPETITE = 80, STRAIN = 0.18;
	/** Blocs de terrain avalés au plus par tick : par la gueule à l'air libre, par la gueule sous terre, et par le reste du corps. */
	private static final int GULP_OPEN = 700, GULP_BODY = 1000, GULP_FREE = 3500;
	/** Rayon de ce qu'il efface, et profondeur du sillon qu'il laisse. */
	private static final double FURROW = 3;
	/** Vitesses en blocs par tick (x20 = blocs par seconde). */
	private static final double RUN = 1.8, WALK = 0.5, GLIDE = 1.1, SWIM = 0.22, BURST = 2.2;
	private static final double GRAVITY = 0.06;

	/** Ce qu'il fait ; chaque état a son animation. */
	public enum Act {
		IDLE("idle", true), WALK("marche", true), RUN("course", true), CROUCH("saut_haut", false), RISE("ascension", true), LUNGE("saut_attaque", false), FLY("vol", true), FALL("chute", true),
		DIG("forage", true), SWIM("vol", true), BURST("acceleration", false), SNAP("morsure_vol", false), BITE("morsure", false), GULP("engloutir", false), WHIP("fouet", false), DEAD("mort", false);

		private final RawAnimation animation;

		Act(String name, boolean loop) {
			this.animation = RawAnimation.begin().then("animation.mangeur_de_coque_maxi." + name, loop ? LoopType.LOOP : LoopType.HOLD_ON_LAST_FRAME);
		}

		/** Modèle posé au sol, plutôt qu'orienté le long de sa course. */
		public boolean grounded() {
			return this == IDLE || this == WALK || this == RUN || this == CROUCH || this == BITE || this == GULP || this == WHIP || this == DEAD;
		}
	}

	private static final EntityDataAccessor<String> SHOWN = SynchedEntityData.defineId(Maxi.class, EntityDataSerializers.STRING);
	/** Relief sous le corps, de l'avant vers l'arrière : 16 hauteurs par rapport à sa position, en demi-blocs, un octet chacune. */
	private static final EntityDataAccessor<Long> RELIEF_FRONT = SynchedEntityData.defineId(Maxi.class, EntityDataSerializers.LONG), RELIEF_REAR = SynchedEntityData.defineId(Maxi.class, EntityDataSerializers.LONG);
	private static final int STATIONS = 16;
	/** Le terrain est lu là, devant les défenses, avant que la gueule ne l'entame. */
	private static final double AHEAD = 88;
	private static final double FIRST = 56, SPACING = 8;
	private static final EntityDataAccessor<Byte> ACT = SynchedEntityData.defineId(Maxi.class, EntityDataSerializers.BYTE);
	private static final Map<String, RawAnimation> ANIMATIONS = new LinkedHashMap<>();
	private static final Act[] ACTS = Act.values();

	static {
		for (String name : new String[] {"idle", "marche", "course", "vol", "morsure", "engloutir", "fouet", "saut", "mort", "saut_haut", "saut_attaque", "ascension", "chute", "forage", "acceleration", "morsure_vol"})
			ANIMATIONS.put(name, RawAnimation.begin().then("animation.mangeur_de_coque_maxi." + name, name.equals("mort") ? LoopType.HOLD_ON_LAST_FRAME : LoopType.LOOP));
	}

	private final Wrecker wrecker = new Wrecker();
	/** Direction du corps et vitesse le long de celle-ci. */
	private Vec3 way = new Vec3(0, 0, 1);
	private double speed;
	private int clock, destroyed, layRest, jumpRest = 60, biteRest, burstRest = 60, attackRest = 60, wander, bodyPart;
	private boolean clutch;
	/** Blocs avalés par tick, moyenne récente. */
	private double chewing;
	/** Vitesse pendant une chute. */
	private Vec3 falling = Vec3.ZERO;
	/** Hauteur du sol où il va retomber. */
	private double landing;
	private @Nullable ShipEntity ship;
	private @Nullable LivingEntity victim;
	private Vec3 roam = Vec3.ZERO;
	/** Bloc de vaisseau visé, et le vaisseau et l'instant où il a été choisi. */
	private @Nullable BlockPos meal;
	private @Nullable ShipEntity mealShip;
	private int mealTick;

	/** Client : courbure du corps dans les virages (radians par anneau), au tick précédent et à celui-ci. */
	private float bendYaw, bendYawO, bendPitch, bendPitchO;

	public Maxi(EntityType<? extends SpaceMob> type, Level level, MobKind kind) {
		super(type, level, kind);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(SHOWN, "");
		builder.define(ACT, (byte)0);
		builder.define(RELIEF_FRONT, 0L);
		builder.define(RELIEF_REAR, 0L);
	}

	@Override
	protected boolean inert() {
		return false;
	}

	public Act act() {
		return ACTS[this.entityData.get(ACT)];
	}

	/** Animation imposée par la commande, ou "" . */
	public String shown() {
		String asked = this.entityData.get(SHOWN);
		return ANIMATIONS.containsKey(asked) ? asked : "";
	}

	public int destroyed() {
		return this.destroyed;
	}

	private void start(Act act) {
		if (act() != act) {
			// Le centre du corps ne saute pas quand on change de repère.
			double shift = (act().grounded() ? LOW : HIGH) - (act.grounded() ? LOW : HIGH);
			this.entityData.set(ACT, (byte)act.ordinal());

			if (shift != 0)
				setPos(getX(), getY() + shift * size(), getZ());
		}

		this.clock = 0;
	}

	/** 1 à la taille normale. */
	private double size() {
		return getScale() / kind().scale();
	}

	/** Centre du corps. */
	public Vec3 core() {
		return position().add(0, (act().grounded() ? LOW : HIGH) * size(), 0);
	}

	public Vec3 mouth() {
		return ring(MOUTH);
	}

	/** Direction du corps, des deux côtés. */
	private Vec3 heading() {
		return level().isClientSide() ? calculateViewVector(getXRot(), getYRot()) : this.way;
	}

	/** Centre du corps à {@code along} blocs devant (ou derrière) son milieu : relief et virage compris. */
	public Vec3 ring(double along) {
		Vec3 way = heading();
		double curve = this.bendYaw / 6.5 * along * along / 2 * size();
		Vec3 flat = way.multiply(1, 0, 1), side = flat.lengthSqr() < 1e-4 ? Vec3.ZERO : new Vec3(-flat.z, 0, flat.x).normalize().scale(curve);

		if (act().grounded() && flat.lengthSqr() > 0.2)
			return position().add(flat.normalize().scale(along * size())).add(side).add(0, relief(along, 1) + LOW * size() * (along < -30 ? 0.6 : 1), 0);

		return core().add(way.scale(along * size())).add(side);
	}

	// --- Relief -------------------------------------------------------------------------------------------

	/** Fond du sillon le long du chemin de la tête : le corps repose dessus. Distance parcourue et hauteur. */
	private final java.util.ArrayDeque<double[]> furrow = new java.util.ArrayDeque<>();
	private double travelled, gap;
	private final float[] ground = new float[STATIONS], groundO = new float[STATIONS];

	/** Repart du terrain tel qu'il est sous lui : apparition ou retombée. */
	private void settle(ServerLevel level) {
		this.furrow.clear();
		Vec3 flat = this.way.multiply(1, 0, 1).normalize();
		double last = footing(level, getX(), getZ(), getY());

		for (double along = -92; along <= AHEAD; along += 4) {
			double height = footing(level, getX() + flat.x * along * size(), getZ() + flat.z * along * size(), getY());
			last = along == -92 ? height : last + Mth.clamp(height - last, -3, 3);
			this.furrow.addLast(new double[] {this.travelled + along, last});
		}
	}

	/** Avance de {@code step} : lit le terrain encore intact devant la gueule et y creuse son sillon. */
	private void plough(ServerLevel level, Vec3 flat, double step) {
		if (this.furrow.isEmpty())
			settle(level);

		this.travelled += step / size();
		double front = this.travelled + AHEAD;

		if (front - this.furrow.peekLast()[0] >= 1.5) {
			double at = AHEAD, last = this.furrow.peekLast()[1], run = front - this.furrow.peekLast()[0];
			double height = footing(level, getX() + flat.x * at * size(), getZ() + flat.z * at * size(), last);

			// Un puits (souvent le sien) ou une crevasse : son corps de 130 blocs l'enjambe. Au-delà de 125 blocs de vide, c'est une vraie pente.
			this.gap = height < last - 25 * size() ? this.gap + run : 0;

			if (this.gap > 0 && this.gap < 125)
				height = last;

			// Pente douce : il monte et descend les collines, et traverse ce qui est plus raide.
			this.furrow.addLast(new double[] {front, last + Mth.clamp(height - last, -0.55 * run, 0.45 * run)});
		}

		while (this.furrow.size() > 2 && this.furrow.peekFirst()[0] < this.travelled - 100)
			this.furrow.removeFirst();
	}

	/** Hauteur du sillon à {@code along} blocs devant le milieu du corps. */
	private double furrowAt(double along) {
		double at = this.travelled + along;
		double[] before = null;

		for (double[] point : this.furrow) {
			if (point[0] >= at)
				return before == null ? point[1] : Mth.lerp((at - before[0]) / Math.max(1e-6, point[0] - before[0]), before[1], point[1]);

			before = point;
		}

		return before == null ? getY() : before[1];
	}

	/** Où le corps repose vraiment, station par station : le sillon, ou plus bas si le terrain se creuse. */
	private final double[] rest = new double[STATIONS];

	private void settleBody(ServerLevel level) {
		int middle = (int)(FIRST / SPACING);

		for (int i = 0; i < STATIONS; i++) {
			double along = FIRST - SPACING * i;
			Vec3 at = ring(along);
			int[] heights = new int[5];
			int count = 0;

			for (int k = 0; k < 5; k++) {
				BlockPos pos = BlockPos.containing(at.x + (k == 1 ? 4 : k == 2 ? -4 : 0), 0, at.z + (k == 3 ? 4 : k == 4 ? -4 : 0));

				if (level.hasChunkAt(pos))
					heights[count++] = level.getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ());
			}

			Arrays.sort(heights, 0, count);
			double furrow = furrowAt(along), under = count == 0 ? furrow : heights[count / 2];
			this.rest[i] = under < furrow - 25 * size() ? furrow : Math.min(furrow, under);
		}

		// Il enjambe un trou trop étroit ou trop raide pour lui.
		double steep = SPACING * 0.8 * size();

		for (int i = 1; i < STATIONS; i++)
			this.rest[i] = Math.max(this.rest[i], this.rest[i - 1] - steep);

		for (int i = STATIONS - 2; i >= 0; i--)
			this.rest[i] = Math.max(this.rest[i], this.rest[i + 1] - steep);

		advance(new Vec3(0, Mth.clamp(this.rest[middle] - getY(), -1.6, 1.6), 0));
	}

	private void shareRelief() {
		long front = 0, rear = 0;

		if (act().grounded() && !this.furrow.isEmpty()) {
			for (int i = 0; i < STATIONS; i++) {
				long value = Mth.clamp(Math.round((this.rest[i] - getY()) * 2), -127, 127) & 0xFF;

				if (i < 8)
					front |= value << 8 * i;
				else
					rear |= value << 8 * (i - 8);
			}
		}

		this.entityData.set(RELIEF_FRONT, front);
		this.entityData.set(RELIEF_REAR, rear);
	}

	/** Suit le relief reçu, en douceur. */
	private void smoothRelief() {
		for (int i = 0; i < STATIONS; i++) {
			float height = (byte)((i < 8 ? this.entityData.get(RELIEF_FRONT) : this.entityData.get(RELIEF_REAR)) >> 8 * (i & 7)) / 2f;
			this.groundO[i] = this.ground[i];
			this.ground[i] = Mth.lerp(level().isClientSide() ? 0.4f : 1, this.ground[i], height);
		}
	}

	/** Hauteur du sol, par rapport à sa position, sous un point du corps. */
	public double relief(double along, float partialTick) {
		double place = Mth.clamp((FIRST - along) / SPACING, 0, STATIONS - 1.001);
		int i = (int)place;
		return Mth.lerp(place - i, Mth.lerp(partialTick, this.groundO[i], this.ground[i]), Mth.lerp(partialTick, this.groundO[i + 1], this.ground[i + 1]));
	}

	// --- Hitbox -------------------------------------------------------------------------------------------

	private final MaxiPart[] parts = new MaxiPart[MaxiPart.PLACES.length];

	/** Huit boîtes le long du corps, recréées si besoin. */
	private void carryParts(ServerLevel level) {
		for (int i = 0; i < this.parts.length; i++) {
			if (this.parts[i] == null || this.parts[i].isRemoved()) {
				this.parts[i] = new MaxiPart(SpaceCraftMobs.MAXI_PART, level);
				this.parts[i].bind(this, i);
				level.addFreshEntity(this.parts[i]);
			}

			this.parts[i].follow(this);
		}
	}

	/** Boîte à frapper : autour du centre du corps, pas dessous. */
	@Override
	protected AABB makeBoundingBox(Vec3 position) {
		AABB box = super.makeBoundingBox(position);
		return this.entityData == null || act().grounded() ? box : box.move(0, (HIGH - LOW) * size(), 0);
	}

	// --- Vie --------------------------------------------------------------------------------------------

	/** Ni Nether, ni End : il n'y apparaît pas et n'y entre pas. */
	private static boolean forbidden(Level level) {
		return level.dimension() == Level.NETHER || level.dimension() == Level.END;
	}

	@Override
	public boolean canUsePortal(boolean allowPassengers) {
		return false;
	}

	/** Ticks avant de vérifier de nouveau qu'il est bien le seul. */
	private int census;

	@Override
	public void tick() {
		if (level() instanceof ServerLevel level && forbidden(level)) {
			if (level.getNearestPlayer(this, 256) instanceof Player player)
				player.sendOverlayMessage(Component.translatable("message.spacecraft_mobs.maxi_dimension"));

			discard();
			return;
		}

		if (level() instanceof ServerLevel level && isAlive() && --this.census <= 0) {
			this.census = 40;
			MaxiCensus.Entry other = MaxiCensus.claim(level, this);

			if (other != null) {
				if (level.getNearestPlayer(this, 256) instanceof Player player)
					player.sendOverlayMessage(Component.translatable("message.spacecraft_mobs.maxi_unique", other.pos().getX(), other.pos().getY(), other.pos().getZ()));

				discard();
				return;
			}
		}

		super.tick();

		if (isRemoved())
			return;

		if (level() instanceof ServerLevel level) {
			if (isAlive() && !isNoAi())
				live(level);

			shareRelief();
			smoothRelief();
			curve();
			carryParts(level);
		}
		else {
			smoothRelief();
			curve();
		}
	}

	private void live(ServerLevel level) {
		if (!shown().isEmpty()) {
			setDeltaMovement(Vec3.ZERO);
			return;
		}

		boolean space = Hulls.inSpace(level);
		this.clock++;
		this.layRest--;
		this.jumpRest--;
		this.biteRest--;
		this.burstRest--;
		this.attackRest--;

		if ((this.tickCount + getId()) % 10 == 0 || this.ship != null && !Hulls.alive(this.ship))
			seek(level);

		Vec3 before = position();

		if (space)
			space(level);
		else
			planet(level);

		// Il se déplace lui-même : rien ne l'arrête.
		setDeltaMovement(Vec3.ZERO);
		this.fallDistance = 0;
		setYRot((float)Math.toDegrees(Math.atan2(-this.way.x, this.way.z)));
		setXRot((float)-Math.toDegrees(Math.asin(Mth.clamp(this.way.y, -1, 1))));
		this.yBodyRot = this.yHeadRot = getYRot();
		wreck(level, before);
		lay(level, space);
	}

	/** Les vaisseaux passent avant tout : un joueur n'est chassé que s'il n'y en a aucun à la ronde. */
	private void seek(ServerLevel level) {
		this.ship = level.getGameRules().get(GameRules.MOB_GRIEFING) ? Hulls.quarry(level, core(), SIGHT, this.ship) : null;
		this.victim = this.ship != null || level.getDifficulty() == Difficulty.PEACEFUL ? null
				: level.getNearestPlayer(getX(), getY(), getZ(), PLAYER_SIGHT, found -> found instanceof Player player && !player.isCreative() && !player.isSpectator() && player.isAlive());
	}

	/** Bloc à mordre : pas le coin le plus proche, mais 6 blocs plus loin vers le cœur du vaisseau, là où la gueule en prend le plus. */
	private @Nullable BlockPos heart(ShipEntity ship, Vec3 from) {
		BlockPos edge = Hulls.closest(ship, from);

		if (edge == null)
			return null;

		Vec3 hull = ship.getTransform().toWorld(Vec3.atCenterOf(edge)), in = ship.getWorldBounds().getCenter().subtract(hull);
		return Hulls.closest(ship, hull.add(in.scale(Math.min(1, 6 / Math.max(1, in.length())))));
	}

	/** Point visé, ou null. */
	private @Nullable Vec3 target() {
		return this.ship != null ? this.ship.getWorldBounds().getCenter() : this.victim != null ? this.victim.getBoundingBox().getCenter() : null;
	}

	/** Point de la coque le plus proche de {@code from} (boîte du vaisseau), ou la proie. */
	private @Nullable Vec3 nearest(Vec3 from) {
		if (this.ship == null)
			return target();

		// Le vaisseau se troue au fil des morsures : on revise un bloc qui existe encore.
		if (this.meal == null || this.mealShip != this.ship || this.tickCount - this.mealTick > 15 || this.ship.getBlockState(this.meal).isAir()) {
			this.meal = heart(this.ship, from);
			this.mealShip = this.ship;
			this.mealTick = this.tickCount;
		}

		return this.meal == null ? target() : this.ship.getTransform().toWorld(Vec3.atCenterOf(this.meal));
	}

	/** Tourne le corps vers {@code wanted}, de {@code degrees} au plus. */
	private void steer(Vec3 wanted, double degrees) {
		if (wanted.lengthSqr() < 1e-6)
			return;

		Vec3 to = wanted.normalize();
		double angle = Math.acos(Mth.clamp(this.way.dot(to), -1, 1)), max = Math.toRadians(degrees);

		if (angle < 1e-4)
			return;

		if (angle <= max) {
			this.way = to;
			return;
		}

		Vec3 side = to.subtract(this.way.scale(this.way.dot(to)));

		// Demi-tour exact : il part sur le côté.
		if (side.lengthSqr() < 1e-6)
			side = Math.abs(this.way.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(-this.way.z, 0, this.way.x);

		this.way = this.way.scale(Math.cos(max)).add(side.normalize().scale(Math.sin(max))).normalize();
	}

	/** Amène la gueule sur {@code prey} en {@code ticks}, au plus à {@code top} blocs par tick : la morsure tombe toujours sur ce qu'il visait. */
	private void home(Vec3 prey, int ticks, double top) {
		Vec3 gap = prey.subtract(mouth().add(this.way.scale(4 * size()))).scale(1.0 / Math.max(1, ticks));
		// Avec la vitesse du vaisseau en plus : il arrive où sa proie sera, pas où elle était.
		advance((gap.length() > top ? gap.normalize().scale(top) : gap).add(drift(6)));
	}

	/** Vitesse du vaisseau visé, plafonnée. */
	private Vec3 drift(double most) {
		Vec3 with = this.ship == null || !Hulls.alive(this.ship) ? Vec3.ZERO : Hulls.velocity(this.ship);
		return with.length() > most ? with.normalize().scale(most) : with;
	}

	private void advance(Vec3 motion) {
		Vec3 next = position().add(motion);

		// Bord des chunks actifs : s'il le passait, il resterait figé là. Il tourne sur place vers les joueurs.
		if (level() instanceof ServerLevel level && !level.isPositionEntityTicking(BlockPos.containing(next)) && level.isPositionEntityTicking(blockPosition())) {
			this.wander = 0;
			wander(level);
			steer(this.roam, 4);
			setPos(getX(), next.y, getZ());
			return;
		}

		setPos(next);
	}

	// --- Sur une planète ----------------------------------------------------------------------------------

	/** Hauteur du terrain autour d'un point : une valeur basse, pour passer à travers arbres, murs et maisons au lieu de les escalader. */
	private double ground(ServerLevel level, double x, double z) {
		int[] heights = new int[9];
		int count = 0;

		for (int i = -1; i <= 1; i++)
			for (int j = -1; j <= 1; j++) {
				BlockPos pos = BlockPos.containing(x + i * 8, 0, z + j * 8);

				if (level.hasChunkAt(pos))
					heights[count++] = level.getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ());
			}

		if (count == 0)
			return getY();

		Arrays.sort(heights, 0, count);
		return heights[count / 4];
	}

	/** Au-delà de cette hauteur de roche au-dessus de lui, il est « dans une mine » : il ne remonte pas et avance à sa hauteur. */
	private static final int ROOF = 20;

	/**
	 * Niveau où il passe à cet endroit, en venant de la hauteur {@code from} : à la surface, le terrain moins son sillon ;
	 * sous une montagne ou dans une mine, sa propre hauteur, ou le fond de la galerie si elle descend.
	 */
	private double footing(ServerLevel level, double x, double z, double from) {
		double surface = ground(level, x, z);

		if (surface <= from + ROOF * size())
			return surface - FURROW * size();

		int[] floors = new int[5];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int top = Mth.floor(from), lowest = Math.max(top - 30, level.getMinY() + 6);

		for (int k = 0; k < 5; k++) {
			int px = Mth.floor(x + (k == 1 ? 5 : k == 2 ? -5 : 0)), pz = Mth.floor(z + (k == 3 ? 5 : k == 4 ? -5 : 0)), y = top;

			while (y > lowest && level.hasChunkAt(pos.set(px, y - 1, pz)) && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty())
				y--;

			floors[k] = y;
		}

		Arrays.sort(floors);
		return floors[2] == top ? from : floors[2];
	}

	/** Temps passé sous terre avant de remonter, et vitesse de la remontée à travers la roche. */
	public static final int BURIED_LIMIT = 60 * 20;
	private static final double ERUPT = 1;
	private int buried;
	private boolean erupting, leaping;
	/** Puits percé par sa dernière remontée. */
	private @Nullable Vec3 pit;
	/** Hauteur de la surface à atteindre, relevée au départ : sa gueule perce ensuite un puits qui fausserait la mesure. */
	private double exit;

	/** Compte le temps passé sous terre ; au bout d'une minute, il se tasse puis jaillit. Rien sous un plafond de bedrock (Nether). */
	private void surface(ServerLevel level) {
		if (!act().grounded() || level.dimensionType().hasCeiling())
			return;

		this.buried = ground(level, getX(), getZ()) > getY() + ROOF * size() ? this.buried + 1 : Math.max(0, this.buried - 4);

		if (this.buried >= BURIED_LIMIT && (act() == Act.WALK || act() == Act.RUN || act() == Act.IDLE)) {
			this.erupting = true;
			this.exit = roof(level);
			this.pit = position();
			start(Act.CROUCH);
			level.playSound(null, getX(), getY(), getZ(), MobSounds.MAXI_RUGIT, SoundSource.HOSTILE, 8, 0.9f);
		}
	}

	/** Point le plus haut du terrain au-dessus de lui et un peu devant. */
	private double roof(ServerLevel level) {
		Vec3 flat = this.way.multiply(1, 0, 1).normalize();
		double top = getY();

		for (int i = 0; i <= 5; i++) {
			BlockPos pos = BlockPos.containing(getX() + flat.x * i * 10, 0, getZ() + flat.z * i * 10);

			if (level.hasChunkAt(pos))
				top = Math.max(top, level.getHeight(Heightmap.Types.OCEAN_FLOOR, pos.getX(), pos.getZ()));
		}

		return top;
	}

	/** Remonte tout droit en brisant la roche, puis bondit hors du trou. */
	private void erupt(ServerLevel level) {
		Vec3 flat = this.way.multiply(1, 0, 1);
		flat = flat.lengthSqr() < 1e-3 ? new Vec3(0, 0, 1) : flat.normalize();
		steer(flat.scale(0.35).add(0, 1, 0), 5);
		this.speed = Mth.lerp(0.2, this.speed, ERUPT);
		advance(this.way.scale(this.stuck ? this.speed * 0.4 : this.speed));
		Vec3 core = core();

		if (this.clock % 12 == 0)
			level.playSound(null, core.x, core.y, core.z, MobSounds.MAXI_CREUSE, SoundSource.HOSTILE, 7, 1.1f);

		// Le milieu du corps est dehors : le reste est un vrai bond. La limite de temps évite toute remontée sans fin.
		if (core.y > this.exit + 4 || this.clock > 400) {
			burstOut(level);
			this.erupting = false;
			this.buried = 0;
			// Un grand bond vers l'avant : droit en l'air, il retomberait dans son propre puits.
			this.speed = 2.4;
			start(Act.FALL);
			this.falling = flat.scale(1.8).add(0, 1.7, 0);
			this.leaping = true;
		}
	}

	private void planet(ServerLevel level) {
		surface(level);

		switch (act()) {
			case IDLE, WALK, RUN -> run(level);
			case CROUCH -> crouch(level);
			case RISE, LUNGE -> rise(level);
			case FLY, SNAP -> glide(level);
			case FALL -> fall(level);
			case BITE, GULP, WHIP -> strike(level);
			// Relu d'une ancienne sauvegarde alors qu'il creusait : il repart de là où il est.
			case DIG -> start(Act.RUN);
			// Arrivé de l'espace : il tombe.
			default -> start(Act.FALL);
		}
	}

	private boolean flying(ServerLevel level) {
		return this.ship != null && this.ship.getWorldBounds().minY - ground(level, this.ship.getX(), this.ship.getZ()) > 12;
	}

	private void run(ServerLevel level) {
		// Il court vers l'endroit où le vaisseau sera.
		Vec3 target = target();

		if (target != null && this.ship != null)
			target = target.add(drift(3).scale(Math.min(50, target.distanceTo(mouth()) / RUN)));

		double ground = footing(level, getX(), getZ(), getY());

		// Rien dessous (bord du monde, trou creusé) : il tombe.
		if (getY() - ground > 40 && unsupported(level, 58) && unsupported(level, -58)) {
			start(Act.FALL);
			return;
		}

		if (target != null) {
			Vec3 to = target.subtract(core());
			double flat = to.horizontalDistance(), above = this.ship == null ? 0 : this.ship.getWorldBounds().getCenter().y - ground;

			if (this.jumpRest <= 0 && flying(level) && flat < 130 && above < MAX_JUMP) {
				start(Act.CROUCH);
				level.playSound(null, getX(), getY(), getZ(), MobSounds.MAXI_RUGIT, SoundSource.HOSTILE, 8, 1);
				return;
			}

			// Au contact d'une proie posée : une de ses trois attaques.
			boolean ahead = to.multiply(1, 0, 1).normalize().dot(this.way.multiply(1, 0, 1).normalize()) > 0.75;

			if (this.attackRest <= 0 && !flying(level) && (ahead ? flat > 30 && flat < 74 : this.ship == null && this.buried == 0 && flat < 60)) {
				// Sous la roche, seulement la morsure : les deux autres le feraient passer à travers les murs.
				start(this.buried > 0 ? Act.BITE : !ahead && this.ship == null ? Act.WHIP : this.random.nextInt(3) == 0 ? Act.GULP : Act.BITE);
				return;
			}

			// Vaisseau posé à portée : il reste dessus, se retourne ou recule pour l'avoir devant la gueule, et mord encore.
			if (this.ship != null && !flying(level) && flat < 74) {
				steer(this.way.multiply(1, 0, 1), 7);
				steer(new Vec3(to.x, 0, to.z), 3.5);
				Vec3 along = this.way.multiply(1, 0, 1).normalize();
				this.speed = Mth.lerp(0.15, this.speed, flat < 40 ? -0.7 : 0);
				advance(along.scale(this.speed));
				settleBody(level);

				if (act() != Act.WALK)
					start(Act.WALK);

				return;
			}

			steer(new Vec3(to.x, this.way.y, to.z), turn(flat < 60 && !ahead ? 0.4 : 1));
		}
		else {
			wander(level);
			steer(this.roam, 1.6);
		}

		// Il contourne le puits d'où il est sorti, sauf pour un vaisseau : sinon il y retombe et repart pour une minute sous terre.
		if (this.pit != null && this.ship == null) {
			Vec3 out = position().subtract(this.pit).multiply(1, 0, 1);

			if (out.length() < 130 && out.dot(this.way) < out.length() * 0.35) {
				Vec3 along = this.way.multiply(1, 0, 1).normalize(), away = out.lengthSqr() < 1 ? along : out.normalize();
				steer(away.add(along.scale(0.4)), 3.4);
			}
		}

		boolean fast = target != null || this.wander % 160 > 30;
		this.speed = Mth.lerp(0.08, this.speed, (fast ? RUN : WALK) * strain());
		// Retombé en biais : il se remet à plat, puis son corps épouse le sillon.
		steer(this.way.multiply(1, 0, 1), 7);
		Vec3 flat = this.way.multiply(1, 0, 1).normalize();
		plough(level, flat, this.speed);
		advance(new Vec3(flat.x * this.speed, 0, flat.z * this.speed));
		settleBody(level);
		Act wanted = this.speed > 0.6 ? Act.RUN : Act.WALK;

		if (act() != wanted)
			start(wanted);

		if (this.tickCount % 30 == 0)
			level.playSound(null, getX(), getY(), getZ(), MobSounds.MAXI_CREUSE, SoundSource.HOSTILE, 4, 0.9f + this.random.nextFloat() * 0.2f);
	}

	/** Le sol se dérobe-t-il de plus de 30 blocs à cet endroit, devant ou derrière lui ? */
	private boolean unsupported(ServerLevel level, double along) {
		Vec3 flat = this.way.multiply(1, 0, 1).normalize();
		double x = getX() + flat.x * along * size(), z = getZ() + flat.z * along * size();
		return level.hasChunkAt(BlockPos.containing(x, 0, z)) && getY() - footing(level, x, z, getY()) > 30;
	}

	/** Change de cap de temps en temps, sans trop s'éloigner des joueurs : hors des chunks actifs, il se figerait. */
	private void wander(ServerLevel level) {
		this.wander--;

		if (this.wander > 0 && this.tickCount % 10 != 0)
			return;

		Vec3 back = null;

		for (Player player : level.players()) {
			Vec3 to = player.position().subtract(position()).multiply(1, 0, 1);

			if (back == null || to.lengthSqr() < back.lengthSqr())
				back = to;
		}

		// Trop loin et il s'éloigne encore : demi-tour sans attendre.
		if (this.wander > 0 && (back == null || back.length() < 90 || back.normalize().dot(this.roam) > 0.5))
			return;

		this.wander = 60 + this.random.nextInt(120);
		double angle = this.random.nextDouble() * Mth.TWO_PI;
		this.roam = back != null && back.length() > 70 ? back.normalize() : new Vec3(Math.cos(angle), 0, Math.sin(angle));
	}

	/** Part de sa vitesse qui lui reste : plus il y a de matière devant lui, plus il peine. */
	private double strain() {
		return this.stuck ? 0.05 : Mth.clamp(APPETITE / Math.max(1, this.chewing), STRAIN, 1);
	}

	/** Rayon de virage tenable pour un corps de 130 blocs. */
	private double turn(double factor) {
		return Mth.clamp(2.6 * factor, 0.8, 3);
	}

	private void burstOut(ServerLevel level) {
		Vec3 head = mouth();

		// Un cratère à la taille du corps.
		if (destroys(level, head))
			this.destroyed += this.wrecker.carve(level, head, 16 * size(), level.getMinY(), 9000);

		level.playSound(null, head.x, head.y, head.z, MobSounds.MAXI_JAILLIT, SoundSource.HOSTILE, 9, 0.95f + this.random.nextFloat() * 0.1f);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, head.x, head.y, head.z, 3, 6, 3, 6, 0);
		level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true, head.x, head.y, head.z, 60, 9, 4, 9, 0.05);
	}

	/** Se tasse 12 ticks, face au vaisseau, puis part. */
	private void crouch(ServerLevel level) {
		if (this.erupting) {
			this.speed = 0;

			if (this.clock >= 12) {
				this.furrow.clear();
				start(Act.RISE);
			}

			return;
		}

		if (this.ship == null) {
			start(Act.WALK);
			return;
		}

		if (!this.furrow.isEmpty())
			settleBody(level);

		steer(target().subtract(core()).multiply(1, 0, 1), 4);
		this.speed = 0;

		if (this.clock >= 12)
			launch(level);
	}

	/** Bond : assez de vitesse pour dépasser le vaisseau, quelle que soit sa hauteur (jusqu'à {@link #MAX_JUMP}). */
	private void launch(ServerLevel level) {
		double height = Math.max(20, target().y - core().y);
		this.furrow.clear();
		start(Act.RISE);
		this.speed = Math.sqrt(2 * GRAVITY * (height + 30));
		this.jumpRest = 130 + this.random.nextInt(60);
		burstOut(level);
	}

	private void rise(ServerLevel level) {
		if (this.erupting) {
			erupt(level);
			return;
		}

		Vec3 target = target(), core = core();

		if (target != null && act() == Act.RISE) {
			// En l'air, il se déplace avec le vaisseau : il lui suffit alors de viser droit dessus.
			Vec3 aim = nearest(mouth());
			steer(aim.subtract(core), 9);
		}

		Vec3 prey = act() == Act.LUNGE && this.clock <= 7 ? nearest(mouth()) : null;

		if (prey != null) {
			steer(prey.subtract(core), 12);
			home(prey, 8 - this.clock, 6);
		}
		else
			advance(this.way.scale(act() == Act.LUNGE && this.ship != null ? Math.min(this.speed, 0.4) : this.speed).add(drift(5).scale(Math.min(1, this.clock / 8.0 + (act() == Act.LUNGE ? 1 : 0)))));

		this.speed = Math.max(0.05, this.speed - GRAVITY * Math.max(0.15, this.way.y));

		if (act() == Act.RISE) {
			// Il ouvre la gueule 7 ticks avant le contact ; la morsure tombe pile dessus.
			Vec3 near = nearest(mouth());

			if (near != null && near.subtract(mouth()).dot(this.way) < this.speed * 7 + 5 && near.distanceTo(mouth()) < this.speed * 7 + 22)
				start(Act.LUNGE);
			else if (this.speed < 0.35 || target == null || this.clock > 120)
				start(this.ship != null ? Act.FLY : Act.FALL);
		}
		else {
			if (this.clock == 7)
				bite(level, 11);
			else if (this.clock == 13 || this.clock == 18)
				bite(level, 9);

			if (this.clock >= 28)
				start(this.ship != null ? Act.FLY : Act.FALL);
		}
	}

	/** Après un bond seulement : il vole encore 8 secondes vers sa proie. */
	private int airTime;

	private void glide(ServerLevel level) {
		Vec3 near = nearest(mouth());

		if (act() == Act.FLY && this.clock == 1 && this.airTime <= 0)
			this.airTime = 160;

		this.airTime--;

		if (near == null || this.airTime <= 0 && act() == Act.FLY || near.distanceTo(core()) > 130) {
			this.airTime = 0;
			start(Act.FALL);
			return;
		}

		hunt(level, near, GLIDE, 3.2);
	}

	/** Vol vers la proie, dans les airs ou dans l'espace, et morsure dès que la gueule la touche. */
	private void hunt(ServerLevel level, Vec3 near, double top, double turn) {
		double gap = near.distanceTo(mouth());

		if (act() == Act.SNAP) {
			if (this.clock == 12)
				bite(level, 10);

			this.speed = Mth.lerp(0.2, this.speed, this.clock < 12 ? 0.35 : 0.05);

			if (this.clock >= 36) {
				start(Hulls.inSpace(level) ? Act.SWIM : Act.FLY);
				this.biteRest = 14;
			}
		}
		else {
			if (gap < 13 && this.biteRest <= 0 && act() != Act.BURST) {
				start(Act.SNAP);
				level.playSound(null, near.x, near.y, near.z, MobSounds.MAXI_RUGIT, SoundSource.HOSTILE, 5, 1.2f);
			}

			this.speed = Mth.lerp(0.12, this.speed, gap < 5 ? 0 : top);
		}

		steer(near.subtract(core()), turn);

		if (act() == Act.SNAP && this.clock <= 12) {
			home(near, 13 - this.clock, 1.3);
			return;
		}

		// Trop près sur le côté : il recule pour se remettre la proie devant la gueule.
		double distance = near.distanceTo(core());
		Vec3 motion = this.way.scale(distance < MOUTH * size() * 0.8 && act() != Act.SNAP ? -0.35 : this.speed);

		// Tout près, il suit le vaisseau.
		boolean space = Hulls.inSpace(level);

		if (this.ship != null && gap < (space ? 40 : 130))
			motion = motion.add(drift(space ? 1.6 : 4));

		advance(motion);
	}

	private void fall(ServerLevel level) {
		if (this.clock <= 1 && !this.leaping)
			this.falling = this.way.scale(this.speed);

		this.leaping = false;

		// Sa chute ne dépend pas de l'orientation de son corps, qu'il redresse en l'air.
		this.falling = this.falling.multiply(0.99, 1, 0.99).add(0, -GRAVITY * 1.3, 0);
		Vec3 velocity = this.falling.length() > 3.5 ? this.falling.normalize().scale(3.5) : this.falling;
		this.speed = velocity.length();
		Vec3 core = core();

		// Le point de chute est lu de haut puis gardé : son corps creuse le sol en arrivant, et il s'enfoncerait en le poursuivant.
		if (this.clock <= 1 || core.y - this.landing > 45 * size())
			this.landing = footing(level, core.x, core.z, core.y - LOW * size());

		double ground = this.landing, above = core.y - ground - LOW * size();
		// Il se redresse avant de toucher : il s'écrase sur le ventre au lieu de se planter la tête en bas.
		double dip = Mth.clamp(above / (MOUTH * size()), 0, 0.95);
		Vec3 nose = velocity.normalize();
		steer(new Vec3(nose.x, Math.max(nose.y, -dip), nose.z).add(this.way.multiply(0.3, 0, 0.3)), 9);
		advance(velocity);
		core = core();

		if (this.clock > 5 && core.y < ground + LOW && velocity.y < 0) {
			burstOut(level);
			this.speed = Math.min(velocity.horizontalDistance(), RUN);
			start(Act.RUN);
			settle(level);
		}
	}

	/** Attaque sur place : le coup tombe à l'image où l'animation touche. */
	private void strike(ServerLevel level) {
		if (this.furrow.isEmpty())
			settle(level);

		steer(this.way.multiply(1, 0, 1), 7);
		settleBody(level);
		Act act = act();
		int hit = act == Act.BITE ? 20 : act == Act.GULP ? 42 : 27, length = act == Act.BITE ? 52 : act == Act.GULP ? 100 : 64;
		Vec3 target = target();
		this.speed = 0;

		if (target != null && this.clock < hit - 6 && act != Act.WHIP)
			steer(target.subtract(core()).multiply(1, 0, 1), 2.2);

		if (this.clock == hit) {
			if (act == Act.WHIP) {
				// La queue balaie le côté droit et l'arrière.
				Vec3 side = new Vec3(-this.way.z, 0, this.way.x);

				for (int i = 0; i < 4; i++) {
					Vec3 at = core().add(side.scale((12 + i * 14) * size())).add(this.way.scale((-34 + i * 6) * size())).subtract(0, 4, 0);
					strikeAt(level, at, 8, i == 0);
				}
			}
			else {
				Vec3 at = mouth().add(this.way.scale(14 * size())).subtract(0, 3, 0), prey = this.ship == null ? null : nearest(mouth());

				// Il referme la gueule sur le vaisseau, pas à côté.
				if (prey != null && prey.distanceTo(at) < 48 * size())
					at = prey;

				strikeAt(level, at, act == Act.GULP ? 13 : 10, true);
			}
		}

		if (this.clock >= length) {
			this.attackRest = this.ship != null ? 40 : 100 + this.random.nextInt(60);
			start(Act.WALK);
		}
	}

	// --- Dans l'espace ------------------------------------------------------------------------------------

	private void space(ServerLevel level) {
		if (act() != Act.SWIM && act() != Act.BURST && act() != Act.SNAP)
			start(Act.SWIM);

		Vec3 near = nearest(mouth());

		if (near == null) {
			if (--this.wander <= 0) {
				this.wander = 200 + this.random.nextInt(200);
				this.roam = new Vec3(this.random.nextGaussian(), this.random.nextGaussian() * 0.35, this.random.nextGaussian()).normalize();
			}

			if (act() != Act.SWIM)
				start(Act.SWIM);

			this.speed = Mth.lerp(0.05, this.speed, SWIM * 0.6);
			steer(this.roam, 0.6);
			advance(this.way.scale(this.speed));
			return;
		}

		Vec3 to = near.subtract(core());

		if (act() == Act.BURST) {
			// Contraction de 6 ticks, puis la détente : il rattrape même un vaisseau qui fuit.
			if (this.clock == 6)
				level.playSound(null, getX(), getY(), getZ(), MobSounds.MAXI_ACCELERE, SoundSource.HOSTILE, 8, 1);

			steer(to, 2.4);
			double gap = near.distanceTo(mouth()), push = this.clock < 6 ? 0.05 : this.clock < 26 ? BURST + gap / 25 : 0.6;
			this.speed = Mth.lerp(0.35, this.speed, Math.min(push, Math.max(0, gap / 5)));
			// Il ajoute la vitesse du vaisseau à la sienne : fuir en ligne droite ne suffit pas.
			Vec3 with = this.ship == null || this.clock < 6 ? Vec3.ZERO : Hulls.velocity(this.ship);
			advance(this.way.scale(this.speed).add(with.length() > 4 ? with.normalize().scale(4) : with));

			if (this.clock >= 32 || gap < 8) {
				start(Act.SWIM);
				this.burstRest = 45 + this.random.nextInt(50);
			}

			return;
		}

		if (act() == Act.SWIM && this.burstRest <= 0 && near.distanceTo(mouth()) > 22 && this.way.dot(to.normalize()) > 0.8) {
			start(Act.BURST);
			return;
		}

		hunt(level, near, SWIM, 1.7);
	}

	// --- Destruction --------------------------------------------------------------------------------------

	private void bite(ServerLevel level, double radius) {
		strikeAt(level, mouth().add(this.way.scale(5 * size())), radius, true);
	}

	/** Un coup : blocs de vaisseau, terrain et êtres vivants. */
	private void strikeAt(ServerLevel level, Vec3 at, double radius, boolean sound) {
		radius *= size();

		if (destroys(level, at)) {
			this.destroyed += Hulls.crush(level, at, radius, BITE, BITE_BLOCKS).destroyed();
			this.destroyed += this.wrecker.carve(level, at, radius, level.getMinY(), 4000);
		}

		for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 2 * radius, 2 * radius, 2 * radius), this::prey))
			harm(level, near, 40);

		level.sendParticles(ParticleTypes.EXPLOSION, true, true, at.x, at.y, at.z, 12, radius / 2, radius / 2, radius / 2, 0);

		if (sound)
			level.playSound(null, at.x, at.y, at.z, MobSounds.MAXI_MORD, SoundSource.HOSTILE, 7, 0.92f + this.random.nextFloat() * 0.16f);
	}

	private static boolean destroys(ServerLevel level, Vec3 at) {
		return level.getGameRules().get(GameRules.MOB_GRIEFING) && Hulls.mayBreak(level, at);
	}

	/** Blesse ; une créature qui n'y survivrait pas est avalée d'un coup, sans rien laisser. */
	private boolean harm(ServerLevel level, LivingEntity other, float amount) {
		if (!(other instanceof Player) && !other.isInvulnerable() && other.getHealth() <= amount) {
			level.sendParticles(ParticleTypes.POOF, other.getX(), other.getY(0.5), other.getZ(), 8, 0.4, 0.4, 0.4, 0.05);
			other.discard();
			return false;
		}

		return other.hurtServer(level, damageSources().mobAttack(this), amount);
	}

	private boolean prey(LivingEntity other) {
		return other != this && other.isAlive() && !(other instanceof HullDweller) && !(other instanceof Maxi) && !(other instanceof Player player && (player.isCreative() || player.isSpectator()));
	}

	/**
	 * Place prise par le corps, mesurée sur ses animations : tous les 12 blocs de l'avant (72) à l'arrière (-84), ondulations et épaves comprises.
	 * Chaque ligne : moitié de la largeur, hauteur au-dessus et au-dessous du centre du corps.
	 */
	private static final double[][] CRAWLING = {{16, 16, 12}, {19, 21, 14}, {21, 21, 14}, {21, 20, 14}, {21, 18, 14}, {25, 19, 16}, {26, 23, 16}, {25, 27, 16}, {26, 29, 16}, {23, 31, 16}, {19, 18, 14}, {13, 10, 12}, {12, 8, 12}, {12, 8, 12}},
			REARED = {{13, 15, 12}, {19, 25, 14}, {24, 32, 14}, {26, 33, 14}, {25, 34, 14}, {25, 34, 14}, {24, 33, 14}, {27, 33, 16}, {33, 37, 16}, {29, 40, 16}, {20, 31, 14}, {16, 16, 12}, {22, 12, 12}, {13, 12, 12}},
			STRETCHED = {{17, 17, 18}, {20, 19, 20}, {20, 20, 20}, {17, 17, 17}, {18, 19, 18}, {21, 22, 20}, {24, 26, 18}, {25, 33, 18}, {25, 41, 18}, {22, 40, 17}, {18, 26, 17}, {14, 16, 16}, {12, 13, 14}, {11, 12, 13}};
	/** Tranches de 6 blocs, de 78 blocs devant à 84 derrière. */
	private static final int SLICES = 28;
	private int walled = SLICES;
	/** Encore largement pris dans la roche : il n'avance presque plus tant qu'il ne s'est pas dégagé. */
	private boolean stuck;

	/** Vide la tranche {@code slice} de tout bloc, à l'endroit exact où ce morceau du corps est affiché. */
	private int hollow(ServerLevel level, int slice, int budget) {
		double along = 78 - 6 * slice, place = Mth.clamp((72 - along) / 12, 0, 12.999);
		Act act = act();
		boolean onGround = act.grounded();
		double[][] room = !onGround ? STRETCHED : act == Act.WALK || act == Act.RUN ? CRAWLING : REARED;
		double[] a = room[(int)place], b = room[(int)place + 1];
		double mix = place - (int)place, size = size();
		Vec3 center = ring(along), dir = this.way;

		if (onGround)
			dir = dir.multiply(1, 0, 1);

		if (dir.lengthSqr() < 1e-4)
			return 0;

		dir = dir.normalize();
		// Vertical : la largeur se mesure dans la direction où il regardait, comme son modèle.
		double yaw = Math.toRadians(getYRot());
		Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
		side = side.subtract(dir.scale(side.dot(dir))).normalize();
		Vec3 top = side.cross(dir);

		if (top.y < 0 || onGround)
			top = top.y < 0 ? top.scale(-1) : top;

		if (!Hulls.mayBreak(level, center))
			return 0;

		// À l'arrière, ring() abaisse le centre ; au sol, on part toujours du sillon.
		double floor = onGround ? (this.furrow.isEmpty() ? getY() : furrowAt(along)) : act == Act.FALL ? this.landing : level.getMinY();

		if (onGround)
			center = new Vec3(center.x, getY() + relief(along, 1) + LOW * size, center.z);

		return this.wrecker.slice(level, center, dir, side, top, 3.8 * size, Mth.lerp(mix, a[0], b[0]) * size, Mth.lerp(mix, a[1], b[1]) * size, Mth.lerp(mix, a[2], b[2]) * size, floor, budget);
	}

	/** Tout ce que la tête puis le corps traversent disparaît. */
	private void wreck(ServerLevel level, Vec3 before) {
		double girth = GIRTH * size();

		if (destroys(level, mouth())) {
			Vec3 now = mouth();
			// Devant : la place de tout ce qui suit, gueule ouverte comprise.
			int broken = hollow(level, 0, GULP_OPEN) + hollow(level, 1, GULP_OPEN) + hollow(level, 2, GULP_OPEN);

			// Puis le reste du corps, quelques tranches par tick ; plus vite quand il est encore pris dans la roche.
			int room = this.stuck || this.tickCount < 200 ? GULP_FREE : GULP_BODY, left = room;

			for (int i = 0; i < (room == GULP_FREE ? 7 : this.walled > 0 ? 5 : 2) && left > 0; i++) {
				this.bodyPart = this.bodyPart >= SLICES - 1 ? 3 : this.bodyPart + 1;
				int cleared = hollow(level, this.bodyPart, left);
				left -= cleared;
				broken += cleared;
				this.walled = cleared > 0 ? SLICES : Math.max(0, this.walled - 1);
			}

			this.stuck = room - left > GULP_BODY * 0.8;
			this.destroyed += broken;
			this.chewing = Mth.lerp(0.2, this.chewing, broken);

			if (broken > 20 && this.tickCount % 3 == 0 && this.wrecker.last != null)
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, this.wrecker.last), true, true, now.x, now.y, now.z, 40, 5, 5, 5, 0.3);

			// Il passe à travers les vaisseaux au lieu de les contourner.
			if (this.tickCount % 10 == 0 && act() != Act.SNAP && act() != Act.SWIM && act() != Act.LUNGE)
				this.destroyed += Hulls.crush(level, now, girth, BITE, RAM_BLOCKS).destroyed();
		}

		// Une plante qui perd son support peut encore tomber toute seule : son objet disparaît aussi. Ceux des joueurs restent.
		if (this.tickCount % 5 == 0 && destroys(level, mouth())) {
			for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(mouth(), 40, 40, 40), item -> item.tickCount < 12 && item.getOwner() == null
					&& item.getItem().getCount() == 1 && item.getItem().getItem() instanceof BlockItem))
				item.discard();
		}

		if (this.tickCount % 5 == 0) {
			Vec3 tail = core().subtract(this.way.scale(TAIL * size())), line = mouth().subtract(tail);

			for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, new AABB(tail, mouth()).inflate(girth), this::prey)) {
				Vec3 middle = near.getBoundingBox().getCenter();
				double part = Mth.clamp(middle.subtract(tail).dot(line) / line.lengthSqr(), 0, 1);

				if (middle.distanceTo(tail.add(line.scale(part))) < girth && harm(level, near, part > 0.85 ? 24 : 8)) {
					Vec3 away = middle.subtract(tail.add(line.scale(part))).normalize();
					near.push(away.x * 1.2, 0.6, away.z * 1.2);
					near.hurtMarked = true;
				}
			}
		}
	}

	/** Plus de 10 000 blocs détruits : 5 œufs d'un coup, dès qu'il est à l'air libre. */
	private void lay(ServerLevel level, boolean space) {
		if (this.destroyed > LAY_EVERY) {
			this.destroyed = 0;
			this.clutch = true;
		}

		if (!this.clutch || this.layRest > 0 || !space && !act().grounded())
			return;

		int eggs = 0;

		for (Entity entity : level.getAllEntities())
			if (entity instanceof HullEgg)
				eggs++;

		this.layRest = 100;

		if (eggs + CLUTCH > MAX_EGGS)
			return;

		this.clutch = false;
		this.layRest = LAY_REST;
		Vec3 from = core().subtract(this.way.scale(40 * size()));

		for (int i = 0; i < CLUTCH; i++) {
			double angle = Mth.TWO_PI * (i + this.random.nextDouble() * 0.5) / CLUTCH;
			HullEgg egg = new HullEgg(SpaceCraftMobs.TYPES.get(MobKind.MANGEUR_OEUF), level, MobKind.MANGEUR_OEUF);
			egg.snapTo(from.x + Math.cos(angle) * 5, from.y, from.z + Math.sin(angle) * 5, this.random.nextFloat() * 360, 0);
			egg.setDeltaMovement(Math.cos(angle) * 0.25, 0.3, Math.sin(angle) * 0.25);
			level.addFreshEntity(egg);
		}

		level.playSound(null, from.x, from.y, from.z, MobSounds.POND, SoundSource.HOSTILE, 5, 0.6f);
	}

	/** Mort, tué par commande ou retiré : la place se libère. Un simple déchargement de chunk la garde. */
	@Override
	public void onRemoval(RemovalReason reason) {
		super.onRemoval(reason);

		if (level() instanceof ServerLevel level) {
			if (reason.shouldDestroy())
				MaxiCensus.release(level, this);
			else
				MaxiCensus.claim(level, this);
		}
	}

	// --- Mort ---------------------------------------------------------------------------------------------

	/** Il convulse 7 secondes ; tué en l'air sur une planète, il tombe d'abord. */
	@Override
	protected void tickDeath() {
		if (level() instanceof ServerLevel level) {
			boolean space = Hulls.inSpace(level);

			if (!space && !act().grounded()) {
				if (act() != Act.FALL)
					start(Act.FALL);

				if (this.falling == Vec3.ZERO)
					this.falling = this.way.scale(this.speed);

				this.falling = this.falling.multiply(0.98, 1, 0.98).add(0, -GRAVITY * 1.3, 0);
				advance(this.falling.length() > 3.5 ? this.falling.normalize().scale(3.5) : this.falling);
				steer(new Vec3(this.way.x, this.way.y * 0.9 - 0.02, this.way.z), 3);
				double ground = footing(level, getX(), getZ(), getY());

				if (core().y > ground + LOW && ++this.clock < 400) {
					rotateToWay();
					return;
				}

				start(Act.DEAD);
				setPos(getX(), ground, getZ());
			}

			if (act() != Act.DEAD)
				start(Act.DEAD);

			steer(this.way.multiply(1, 0, 1), 4);
			rotateToWay();
		}

		this.deathTime++;

		if (this.deathTime >= 165 && !level().isClientSide() && !isRemoved()) {
			level().broadcastEntityEvent(this, (byte)60);
			remove(RemovalReason.KILLED);
		}
	}

	private void rotateToWay() {
		setYRot((float)Math.toDegrees(Math.atan2(-this.way.x, this.way.z)));
		setXRot((float)-Math.toDegrees(Math.asin(Mth.clamp(this.way.y, -1, 1))));
		this.yBodyRot = this.yHeadRot = getYRot();
	}

	// --- Affichage ----------------------------------------------------------------------------------------

	/** Le corps suit le chemin de la tête : on mesure la rotation par bloc parcouru et on la répartit sur les anneaux. */
	private void curve() {
		this.bendYawO = this.bendYaw;
		this.bendPitchO = this.bendPitch;
		double moved = Math.max(0.35, position().distanceTo(new Vec3(this.xo, this.yo, this.zo)));
		float limit = (float)Math.toRadians(13), ring = (float)(6.5 * size() / moved);
		float yaw = (float)Math.toRadians(Mth.wrapDegrees(getYRot() - this.yRotO)) * ring, pitch = (float)Math.toRadians(this.xRotO - getXRot()) * ring;
		boolean still = act() == Act.CROUCH || act() == Act.DEAD || act() == Act.BITE || act() == Act.GULP || act() == Act.WHIP;
		this.bendYaw = Mth.lerp(0.18f, this.bendYaw, still ? 0 : Mth.clamp(yaw, -limit, limit));
		this.bendPitch = Mth.lerp(0.18f, this.bendPitch, still ? 0 : Mth.clamp(pitch, -limit, limit));
	}

	/**
	 * Tangage à donner à chaque os pour que le corps épouse le relief : inclinaison du torse, puis de chaque anneau par rapport au précédent.
	 * @param joints places des articulations, en blocs devant le milieu
	 */
	public float[] drape(double[] joints, float torso, float partialTick) {
		float[] angles = new float[joints.length - 1];
		float previous = torso;

		for (int i = 0; i < angles.length; i++) {
			float slope = slope(joints[i], joints[i + 1], partialTick);
			angles[i] = Mth.clamp(slope - previous, -0.3f, 0.3f);
			previous += angles[i];
		}

		return angles;
	}

	/** Pente entre deux points du corps, positive si l'avant est plus haut. */
	public float slope(double a, double b, float partialTick) {
		double front = Math.max(a, b), rear = Math.min(a, b);
		return (float)Math.atan((relief(front, partialTick) - relief(rear, partialTick)) / ((front - rear) * size()));
	}

	public float bendYaw(float partialTick) {
		return Mth.lerp(partialTick, this.bendYawO, this.bendYaw);
	}

	public float bendPitch(float partialTick) {
		return Mth.lerp(partialTick, this.bendPitchO, this.bendPitch);
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<Maxi>("corps", 8, test -> {
			String asked = shown();
			Act act = act();
			// Les coups partent vite, sinon la morsure tomberait avant l'image.
			test.controller().setTransitionTicks(act == Act.LUNGE || act == Act.SNAP || act == Act.BITE || act == Act.GULP || act == Act.WHIP || act == Act.BURST || act == Act.CROUCH ? 2 : act == Act.RISE ? 4 : 8);
			// Le corps ondule à la vitesse où il avance.
			double moved = Math.hypot(getX() - this.xo, getZ() - this.zo) / size();
			test.controller().setAnimationSpeed(!asked.isEmpty() ? 1 : act == Act.RUN ? Math.clamp(moved / 2.29, 0.5, 1.3) : act == Act.WALK ? Math.clamp(moved / 0.75, 0.5, 1.6) : 1);
			return test.setAndContinue(asked.isEmpty() ? act.animation : ANIMATIONS.get(asked));
		}));
	}

	// --- Divers -------------------------------------------------------------------------------------------

	@Override
	public boolean isInWall() {
		return false;
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	protected @Nullable SoundEvent getAmbientSound() {
		return MobSounds.MAXI_RUGIT;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 300;
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return MobSounds.MAXI_BLESSE;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return MobSounds.MAXI_MORT;
	}

	@Override
	protected float getSoundVolume() {
		return 5;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putString("animation", this.entityData.get(SHOWN));
		output.putDouble("sortie", this.exit);
		output.putInt("sous_terre", this.buried);
		output.putInt("blocs_detruits", this.destroyed);
		output.putBoolean("ponte_prete", this.clutch);
		output.putByte("etat", this.entityData.get(ACT));
		output.store("cap", Vec3.CODEC, this.way);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		this.entityData.set(SHOWN, input.getStringOr("animation", ""));
		this.buried = input.getIntOr("sous_terre", 0);
		this.exit = input.getDoubleOr("sortie", 0);
		this.erupting = this.entityData.get(ACT) == Act.RISE.ordinal() && this.buried >= BURIED_LIMIT;
		this.destroyed = input.getIntOr("blocs_detruits", 0);
		this.clutch = input.getBooleanOr("ponte_prete", false);
		this.entityData.set(ACT, (byte)Mth.clamp(input.getByteOr("etat", (byte)0), 0, ACTS.length - 1));
		this.way = input.read("cap", Vec3.CODEC).filter(cap -> cap.lengthSqr() > 0.5).orElse(this.way);

	}
}
