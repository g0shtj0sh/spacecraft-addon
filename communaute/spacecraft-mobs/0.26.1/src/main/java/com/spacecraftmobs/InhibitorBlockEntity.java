package com.spacecraftmobs;

import com.geckolib.animatable.GeoBlockEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import com.spacecraft.grid.construction.BuildStage;
import com.spacecraftmobs.compat.Inhibitors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Réserve et affichage de l'inhibiteur ; allumé ou non, c'est écrit dans le bloc. Les animations viennent de anim.py (atelier) ; la rotation du cristal
 * est calculée ici, pour qu'il revienne à sa place par le plus court chemin quand on l'éteint au milieu d'un tour.
 */
public final class InhibitorBlockEntity extends BlockEntity implements GeoBlockEntity, InhibitorTank {
	private static final RawAnimation START = RawAnimation.begin().thenPlay("animation.inhibiteur.active").thenLoop("animation.inhibiteur.allume");
	private static final RawAnimation LOOP = RawAnimation.begin().thenLoop("animation.inhibiteur.allume");
	private static final RawAnimation STOP = RawAnimation.begin().thenPlayAndHold("animation.inhibiteur.eteint");
	public static final String FUEL = "olivine", BURN = "reste";
	/** Degrés par seconde. */
	private static final double SPIN = 45;

	private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
	private boolean known, lit, returning;
	private double time, changed, spin, from, back;
	private float glow;
	private RawAnimation playing;
	private int fuel, burn;

	public InhibitorBlockEntity(BlockPos pos, BlockState state) {
		super(Olivine.INHIBITOR_ENTITY, pos, state);
	}

	void serverTick() {
		if (lit())
			Inhibitors.mark((ServerLevel)level, worldPosition, true);

		burnTick();
	}

	@Override
	public int fuel() {
		return fuel;
	}

	@Override
	public int burn() {
		return burn;
	}

	@Override
	public void store(int fuel, int burn) {
		this.fuel = fuel;
		this.burn = burn;
		setChanged();
	}

	@Override
	public boolean lit() {
		return getBlockState().getValue(Inhibitor.LIT);
	}

	@Override
	public void light(boolean on) {
		level.setBlock(worldPosition, getBlockState().setValue(Inhibitor.LIT, on), Block.UPDATE_ALL);
		Inhibitors.mark((ServerLevel)level, worldPosition, on);
	}

	@Override
	public boolean working() {
		return BuildStage.isOperational(getBlockState());
	}

	@Override
	public Level level() {
		return level;
	}

	@Override
	public Vec3 at() {
		return Vec3.atCenterOf(worldPosition);
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putInt(FUEL, fuel);
		output.putInt(BURN, burn);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		fuel = Mth.clamp(input.getIntOr(FUEL, 0), 0, MAX);
		burn = Mth.clamp(input.getIntOr(BURN, 0), 0, MINUTE);
	}

	/** Cassé : l'olivine en réserve tombe, sauf le cristal entamé. Pas appelé quand un vaisseau l'emporte. */
	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		super.preRemoveSideEffects(pos, state);

		if (level != null && fuel > 0) {
			Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Olivine.RAW, fuel));
			fuel = 0;
		}
	}

	/** Fait avancer la rotation et la lumière jusqu'à l'instant {@code now}, en secondes. À appeler avant chaque image. */
	public void advance(double now) {
		boolean on = getBlockState().getValue(Inhibitor.LIT);

		if (!known) {
			known = true;
			lit = on;
			glow = on ? 1 : 0;
			time = now;
			changed = now - 100;
			playing = on ? LOOP : null;
		}

		double step = Math.max(0, now - time);
		time = now;

		if (on != lit) {
			lit = on;
			changed = now;
			returning = !on;

			if (on)
				playing = START;
			else {
				from = Mth.positiveModulo(spin, 360);
				double left = from > 180 ? 360 - from : from;
				back = 0.1 + 0.6 * left / 180;
			}
		}

		double since = now - changed;

		if (lit) {
			spin = (spin + SPIN * step * Math.min(1, since / 1.25)) % 360;

			if (since > 0.3)
				glow = (float)Math.min(1, glow + step / 0.45);
		}
		else {
			if (since > 0.1)
				glow = (float)Math.max(0, glow - step / 0.5);

			if (returning) {
				double part = Math.min(1, since / back);
				part = part * part * (3 - 2 * part);
				spin = from + ((from > 180 ? 360 : 0) - from) * part;

				// Les cristaux ne se penchent à nouveau qu'une fois remis en face : sinon ils traverseraient les dents.
				if (since >= back) {
					returning = false;
					spin = 0;
					playing = STOP;
				}
			}
		}
	}

	/** Angle du cristal, en degrés. */
	public float spin() {
		return (float)spin;
	}

	/** Lumière, de 0 (éteint) à 1 (allumé). */
	public float glow() {
		return glow;
	}

	@Override
	public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
		controllers.add(new AnimationController<InhibitorBlockEntity>("etat", 4, state -> playing == null ? PlayState.STOP : state.setAndContinue(playing)));
	}

	@Override
	public AnimatableInstanceCache getAnimatableInstanceCache() {
		return cache;
	}
}
