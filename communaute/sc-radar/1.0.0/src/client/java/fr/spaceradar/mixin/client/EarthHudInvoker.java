package fr.spaceradar.mixin.client;

import com.spacecraft.client.hud.EarthHudElement;
import com.spacecraft.space.earth.EarthLayout;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Les lignes du panneau « Navigation » de SpaceCraft : le radar du cockpit se pose juste au-dessus. */
@Mixin(EarthHudElement.class)
public interface EarthHudInvoker {
	@Invoker("lines")
	static List<?> spaceradar$lines(int slice, Vec3 feet, EarthLayout layout) {
		throw new AssertionError();
	}
}
