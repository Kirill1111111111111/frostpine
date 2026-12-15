package dev.frostpine;

import java.util.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public final class Trim {
    public static final int BRANCHES = 9, SLOTS = BRANCHES + 6, MAX_POINTS = 24;
    public static final Set<String> LIGHTS = Set.of("garland","multicolor","rgb");
    public static final List<Integer> RAINBOW = List.of(0xff415f,0xffce55,0x4ce289,0x59cbff,0xc888ff);
    private static final double[] RADII = {3, 5.3, 8, 11, 14};
    private static final int[] BRANCH = {0, 317700, 43700, 290500, 70500, 324280, 36280, 150450, 212250};

    public static String name(ItemStack stack) {
        return stack.getItem() instanceof FestiveItem item ? item.name : "";
    }

    public static boolean flexible(String name) {
        return LIGHTS.contains(name) || name.equals("tinsel") || name.equals("rain");
    }

    public static boolean ornament(String name) {
        return name.endsWith("_ornament") || name.endsWith("_trophy")
                || Set.of("bauble","star","pinecone","icicle").contains(name);
    }

    public static List<Integer> colors(ItemStack stack) {
        return stack.getOrDefault(Content.PALETTE.get(), switch (name(stack)) {
            case "rgb", "multicolor" -> RAINBOW;
            case "bauble" -> List.of(0xff394e);
            case "garland" -> List.of(0xffdf81);
            default -> List.of(0xffffff);
        });
    }

    // Store angle and relative height, so a decoration stays attached as the fir grows.
    public static int point(double degrees, double height) {
        return Math.floorMod((int)Math.round(degrees), 360) * 1000 + (int)Math.round(Math.clamp(height, .10, .93) * 1000);
    }

    public static boolean valid(int value) {
        return value >= 0 && value < 360000 && value % 1000 >= 100 && value % 1000 <= 930;
    }

    public static double radius(int stage, double height) {
        return RADII[stage] * (1.14 - 1.08 * height) + .5 + stage*.32;
    }

    public static Vec3 position(int stage, int key) {
        double angle = Math.toRadians(key / 1000);
        double t = key % 1000 / 1000.0, r = radius(stage, t);
        return new Vec3(Math.sin(angle)*r, 9 + (TreeRules.height(stage)-9)*t, -Math.cos(angle)*r);
    }

    public static Vec3 branch(int stage, int slot) {
        return slot == 0 ? new Vec3(0, TreeRules.height(stage)+.5, 0) : position(stage, BRANCH[slot]);
    }

    public static List<Vec3> trace(int stage, List<Integer> path) {
        List<Vec3> points = new ArrayList<>();
        if (path.isEmpty()) return points;
        points.add(position(stage, path.getFirst()));
        for (int i = 1; i < path.size(); i++) {
            int a = path.get(i-1), b = path.get(i);
            int angle = Math.floorMod(b/1000 - a/1000 + 180, 360) - 180;
            int n = Math.max(1, (int)Math.ceil(Math.abs(angle)/22.5));
            for (int j = 1; j <= n; j++) {
                double t = (double)j/n;
                points.add(position(stage, point(a/1000 + angle*t, ((a%1000)*(1-t)+(b%1000)*t)/1000)));
            }
        }
        return points;
    }

    public static int color(ItemStack stack, double ticks, int i) {
        List<Integer> colors = colors(stack);
        int rgb = colors.get(i % colors.size());
        if (!LIGHTS.contains(name(stack))) return rgb;
        double factor = switch (stack.getOrDefault(Content.MODE.get(), 0)) {
            case 1 -> ticks % 20 < 10 ? 1 : .10;
            case 2 -> .56 + .44*Math.sin(ticks*.14 - i*.7);
            case 3 -> Math.floorMod((int)(ticks/3)-i, 5) == 0 ? 1 : .14;
            default -> 1;
        };
        factor *= switch (name(stack)) {case "rgb" -> 1; case "multicolor" -> .87; default -> .74;};
        return (int)((rgb>>16)*factor)<<16 | (int)(((rgb>>8)&255)*factor)<<8 | (int)((rgb&255)*factor);
    }
}
