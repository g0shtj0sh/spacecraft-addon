package com.spacecraftmobs.client;

import java.lang.reflect.Method;

/** Dit si Iris est en train de dessiner les ombres. Iris est facultatif, d'où l'appel indirect. */
final class ShadowPass {
	private static final Object API;
	private static final Method IN_SHADOW;

	static {
		Object api = null;
		Method method = null;

		try {
			Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			api = type.getMethod("getInstance").invoke(null);
			method = type.getMethod("isRenderingShadowPass");
		}
		catch (ReflectiveOperationException | LinkageError ignored) {
			// Pas d'Iris
		}

		API = api;
		IN_SHADOW = method;
	}

	private ShadowPass() {}

	static boolean active() {
		if (IN_SHADOW == null)
			return false;

		try {
			return (Boolean)IN_SHADOW.invoke(API);
		}
		catch (ReflectiveOperationException e) {
			return false;
		}
	}
}
