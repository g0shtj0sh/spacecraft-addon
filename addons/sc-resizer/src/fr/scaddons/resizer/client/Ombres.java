package fr.scaddons.resizer.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Un pack de shaders est-il allumé ? Iris est facultatif : sans lui, la réponse est non. */
final class Ombres {
    private static final MethodHandle ALLUMEES = chercher();

    private Ombres() {}

    static boolean actives() {
        if (ALLUMEES == null) return false;
        try {
            return (boolean) ALLUMEES.invokeExact();
        } catch (Throwable e) {
            return false;
        }
    }

    private static MethodHandle chercher() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            return MethodHandles.publicLookup().findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(iris);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }
}
