package dev.frostpine;

public final class TreeRules {
    public static final long MATURITY = 240_000;
    private static final int[] HEIGHT = {15, 22, 29, 37, 46};

    public static int stage(long elapsed) {
        return (int)(Math.clamp(elapsed, 0L, MATURITY) / (MATURITY / 4));
    }

    public static int height(int stage) { return stage < 0 ? 10 : HEIGHT[stage]; }
    public static int blocks(int stage) { return (height(stage) + 15) / 16; }

    public static int level(int stage, int decorations) {
        return stage < 0 ? 0 : 1 + stage + Math.min(5, decorations);
    }

    public static double chance(int level) {
        return level <= 0 ? 0.0 : (5 + (Math.min(level,10) - 1) * 95.0 / 9) / 1000;
    }
}
