package com.wrinklewars.entities;

/**
 * Defines a gameplay faction identifier.
 */
public enum Faction {
    WISE,
    GRUMBLERS,
    NOSTALGIC,
    FORGETFUL;

    public boolean beats(Faction other) {
        return (this == WISE && other == GRUMBLERS)
                || (this == GRUMBLERS && other == NOSTALGIC)
                || (this == NOSTALGIC && other == FORGETFUL)
                || (this == FORGETFUL && other == WISE);
    }
}
