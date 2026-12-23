import java.lang.classfile.*;
import java.lang.reflect.AccessFlag;
import java.nio.file.*;
import java.util.jar.*;

/** Copies publiques de quelques classes de Minecraft, pour COMPILER seulement : en jeu, Fabric API ouvre les mêmes accès. */
public class Elargir {
    static final String[] CLASSES = {
        "net/minecraft/client/gui/screens/MenuScreens", "net/minecraft/client/gui/screens/MenuScreens$ScreenConstructor",
        "net/minecraft/world/inventory/MenuType", "net/minecraft/world/inventory/MenuType$MenuSupplier"};

    static int ouvrir(int f) {
        return f & ~(AccessFlag.PRIVATE.mask() | AccessFlag.PROTECTED.mask()) | AccessFlag.PUBLIC.mask();
    }

    public static void main(String[] a) throws Exception {
        try (JarFile jar = new JarFile(a[0])) {
            for (String nom : CLASSES) {
                ClassModel m = ClassFile.of().parse(jar.getInputStream(jar.getEntry(nom + ".class")).readAllBytes());
                byte[] b = ClassFile.of().transformClass(m, (cb, e) -> {
                    switch (e) {
                        case AccessFlags f -> cb.withFlags(ouvrir(f.flagsMask()));
                        case MethodModel mm -> cb.transformMethod(mm, (mb, me) -> {
                            if (me instanceof AccessFlags f) mb.withFlags(ouvrir(f.flagsMask())); else mb.with(me);
                        });
                        case java.lang.classfile.attribute.InnerClassesAttribute ic -> cb.with(java.lang.classfile.attribute.InnerClassesAttribute.of(
                            ic.classes().stream().map(i -> java.lang.classfile.attribute.InnerClassInfo.of(i.innerClass(), i.outerClass(), i.innerName(), ouvrir(i.flagsMask()))).toList()));
                        default -> cb.with(e);
                    }
                });
                Path p = Path.of(a[1], nom + ".class");
                Files.createDirectories(p.getParent());
                Files.write(p, b);
            }
        }
    }
}
