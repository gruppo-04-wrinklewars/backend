package com.wrinklewars.entities;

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
