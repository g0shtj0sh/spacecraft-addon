package com.spacecraftcombat.bridge;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Accès aux quelques fonctions de SpaceCraft que le mod garde internes. Les types que l'addon ne peut pas nommer sont vus comme
 * {@link Object}. Une fonction absente ou changée arrête le démarrage avec son nom ({@link #check}), jamais en pleine partie.
 */
public final class Internals {
	private Internals() {
	}

	/** Résout tous les accès dès le lancement. */
	public static void check() {
		CombatBridge.resolve();
		ShieldBridge.resolve();
		ControlBridge.resolve();
	}

	@FunctionalInterface
	interface Search {
		MethodHandle find(MethodHandles.Lookup lookup) throws ReflectiveOperationException;
	}

	static Class<?> type(String name) {
		try {
			return Class.forName(name, false, Internals.class.getClassLoader());
		} catch (ClassNotFoundException exception) {
			throw changed(name, exception);
		}
	}

	/** Fonction ou champ de {@code owner}, vu avec la signature {@code seen}. */
	static MethodHandle find(Class<?> owner, String name, MethodType seen, Search search) {
		try {
			return search.find(MethodHandles.privateLookupIn(owner, MethodHandles.lookup())).asType(seen);
		} catch (ReflectiveOperationException exception) {
			throw changed(owner.getName() + "." + name, exception);
		}
	}

	static MethodHandle method(Class<?> owner, String name, MethodType real, MethodType seen) {
		return find(owner, name, seen, lookup -> lookup.findStatic(owner, name, real));
	}

	/** Accesseur sans argument d'un type interne. */
	static MethodHandle read(Class<?> owner, String name, Class<?> real, Class<?> seen) {
		return find(owner, name, MethodType.methodType(seen, Object.class), lookup -> lookup.findVirtual(owner, name, MethodType.methodType(real)));
	}

	private static IllegalStateException changed(String what, Exception cause) {
		return new IllegalStateException("SpaceCraft Combat : " + what + " a changé dans cette version de SpaceCraft, l'addon doit être adapté", cause);
	}

	/** Relance telle quelle l'erreur d'une fonction de SpaceCraft. */
	@SuppressWarnings("unchecked")
	static <T extends Throwable> RuntimeException rethrow(Throwable error) throws T {
		throw (T) error;
	}
}
