package fr.scaddons.upscaler;

import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.scaddons.upscaler.moteur.Accord;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.NVXGPUMemoryInfo;

/** Lu une fois, à l'ouverture du conseil. Ce qui n'est pas lisible reste inconnu, jamais deviné. */
final class Materiel {
    private Materiel() {
    }

    static DeviceInfo carte() {
        return RenderSystem.getDevice().getDeviceInfo();
    }

    /** Mo de la carte, 0 si inconnu : seules les cartes NVIDIA disent leur total en OpenGL. */
    static int memoire() {
        if (Accord.vulkan() || !GL.getCapabilities().GL_NVX_gpu_memory_info) return 0;
        return Math.max(0, GL11.glGetInteger(NVXGPUMemoryInfo.GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX) / 1024);
    }

    /** Vrai seulement si le système dit que le portable n'est pas branché. */
    static boolean batterie() {
        try {
            return Accord.WINDOWS ? windows() : linux(Path.of("/sys/class/power_supply"));
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean windows() throws Throwable {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment f = SymbolLookup.libraryLookup("kernel32", a).find("GetSystemPowerStatus").orElseThrow();
            MemorySegment etat = a.allocate(12, 4);   // SYSTEM_POWER_STATUS : 1er octet 0 = débranché, 2e octet 128 = pas de batterie
            int ok = (int) Linker.nativeLinker().downcallHandle(f, FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)).invokeExact(etat);
            return ok != 0 && etat.get(ValueLayout.JAVA_BYTE, 0) == 0 && (etat.get(ValueLayout.JAVA_BYTE, 1) & 0x80) == 0;
        }
    }

    static boolean linux(Path dossier) throws java.io.IOException {
        if (!Files.isDirectory(dossier)) return false;
        boolean prise = false;
        try (var s = Files.newDirectoryStream(dossier)) {
            for (Path p : s) {
                if (!Files.isReadable(p.resolve("type")) || !Files.readString(p.resolve("type")).trim().equals("Mains")) continue;
                if (Files.readString(p.resolve("online")).trim().equals("1")) return false;
                prise = true;
            }
        }
        return prise;
    }
}
