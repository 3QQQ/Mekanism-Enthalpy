package dev.mekenthalpy.elemental;

public enum ElementKind {
    BASALZ("basalz", 0x625550, 0xB2A099, 8, 6, .28),
    BLITZ("blitz", 0x907D32, 0xE5CC68, 3, 5, .34),
    BLIZZ("blizz", 0x496D91, 0xA3DEF3, 7, 5, .28);

    public final String id;
    final int primaryColor;
    final int highlightColor;
    final double meleeDamage;
    final float boltDamage;
    final double speed;

    ElementKind(String id, int primaryColor, int highlightColor, double meleeDamage, float boltDamage, double speed) {
        this.id = id;
        this.primaryColor = primaryColor;
        this.highlightColor = highlightColor;
        this.meleeDamage = meleeDamage;
        this.boltDamage = boltDamage;
        this.speed = speed;
    }
}
