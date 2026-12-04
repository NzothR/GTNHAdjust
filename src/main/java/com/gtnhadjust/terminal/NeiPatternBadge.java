package com.gtnhadjust.terminal;

/** Limits the AE2 badge offset to ingredient drawing in the GTNR recipe screen. */
public final class NeiPatternBadge {

    private static final ThreadLocal<Boolean> INGREDIENT = new ThreadLocal<>();

    private NeiPatternBadge() {}

    public static void drawIngredient(Runnable draw) {
        Boolean previous = INGREDIENT.get();
        INGREDIENT.set(true);
        try {
            draw.run();
        } finally {
            if (previous == null) INGREDIENT.remove();
            else INGREDIENT.set(previous);
        }
    }

    public static int iconX(int x) {
        // AE2 places the badge 10 GUI pixels to the right and renders at 40% scale.
        return Boolean.TRUE.equals(INGREDIENT.get()) ? x - 25 : x;
    }
}
