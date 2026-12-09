package dev.mekenthalpy.recipe;

final class ByproductChance {
    private static final int UNIT = 10_000;

    private ByproductChance() {
    }

    static int addBonus(int weight, int bonus) {
        int fraction = weight % UNIT;
        return fraction == 0 ? weight : weight + Math.min(bonus, UNIT - fraction);
    }
}
