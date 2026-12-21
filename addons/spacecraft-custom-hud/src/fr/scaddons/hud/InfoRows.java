package fr.scaddons.hud;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Infos que le joueur peut ajouter dans un panneau. */
public final class InfoRows {
    public static final List<String> ALL = List.of("xyz", "chunk", "direction", "speed", "altitude", "dimension", "biome", "time", "fps");

    private static Vec3 lastPos;
    private static double speed;

    private InfoRows() {
    }

    /** Vitesse mesurée d'un tick à l'autre (marche aussi à bord d'un vaisseau SpaceCraft). */
    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) {
            lastPos = null;
            return;
        }
        Vec3 pos = p.position();
        if (lastPos != null) {
            double d = pos.distanceTo(lastPos) * 20.0;
            speed = d > 2000 ? speed : speed * 0.6 + d * 0.4;
        }
        lastPos = pos;
    }

    public static String label(String id) {
        return Component.translatable("sc_custom_hud.info." + id).getString();
    }

    public static String value(String id) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return "—";
        try {
            return switch (id) {
                case "xyz" -> {
                    BlockPos b = p.blockPosition();
                    yield b.getX() + " " + b.getY() + " " + b.getZ();
                }
                case "chunk" -> p.chunkPosition().x() + " " + p.chunkPosition().z();
                case "direction" -> {
                    float yaw = ((p.getYRot() % 360F) + 360F) % 360F;
                    String dir = Component.translatable("sc_custom_hud.dir." + p.getDirection().getName()).getString();
                    yield String.format(Locale.ROOT, "%s %.0f°", dir, yaw);
                }
                case "speed" -> String.format(Locale.ROOT, "%.1f m/s", speed);
                case "altitude" -> String.format(Locale.ROOT, "%.0f m", p.getY());
                case "dimension" -> {
                    var key = mc.level.dimension().identifier();
                    yield key.getNamespace().equals("minecraft") ? key.getPath() : key.getPath() + " (" + key.getNamespace() + ")";
                }
                case "biome" -> mc.level.getBiome(p.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
                case "time" -> {
                    long t = Math.floorMod(mc.level.getOverworldClockTime() + 6000L, 24000L);
                    yield String.format(Locale.ROOT, "%02d:%02d", t / 1000, (t % 1000) * 60 / 1000);
                }
                case "fps" -> Integer.toString(mc.getFps());
                default -> "?";
            };
        } catch (Throwable e) {
            return "?";
        }
    }
}
