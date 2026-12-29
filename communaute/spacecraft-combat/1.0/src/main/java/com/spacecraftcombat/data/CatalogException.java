package com.spacecraftcombat.data;

/** Erreur de configuration : le message contient le fichier et la clé fautive. */
public final class CatalogException extends RuntimeException {
	private static final long serialVersionUID = 1L;

	public CatalogException(String message) {
		super(message);
	}
}
