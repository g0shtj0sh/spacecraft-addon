package fr.spaceradar.mixin;

import com.spacecraft.space.Asteroid;
import com.spacecraft.space.AsteroidMaterial.Ore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Les gisements d'un astéroïde, dans son repère (x, y, z, rayon²), et de quoi revenir dans le monde. */
@Mixin(value = Asteroid.class, remap = false)
public interface AsteroidAccessor {
	@Accessor("deposits") double[] spaceradar$deposits();
	@Accessor("depositOres") Ore[] spaceradar$ores();
	@Accessor("invAxisX") double spaceradar$invX();
	@Accessor("invAxisY") double spaceradar$invY();
	@Accessor("invAxisZ") double spaceradar$invZ();
	@Accessor("m00") double spaceradar$m00();
	@Accessor("m01") double spaceradar$m01();
	@Accessor("m02") double spaceradar$m02();
	@Accessor("m10") double spaceradar$m10();
	@Accessor("m11") double spaceradar$m11();
	@Accessor("m12") double spaceradar$m12();
	@Accessor("m20") double spaceradar$m20();
	@Accessor("m21") double spaceradar$m21();
	@Accessor("m22") double spaceradar$m22();
}
