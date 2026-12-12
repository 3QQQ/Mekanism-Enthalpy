package dev.mekenthalpy.recipe;

public record ByproductChance(int flatBonus, int relativeBonus) {
    public static final ByproductChance NONE = new ByproductChance(0, 0);
    private static final int UNIT = 10_000;

    public int apply(int weight) {
        int fraction = weight % UNIT;
        int bonus = flatBonus + fraction * relativeBonus / UNIT;
        return fraction == 0 ? weight : weight + Math.min(bonus, UNIT - fraction);
    }
}
