package org.mineplugin.locusazzurro.foodlinks.client;

import org.mineplugin.locusazzurro.foodlinks.food.ActiveFoodEntry;

import java.util.List;

public class ClientActiveFoodsData {

    private static List<ActiveFoodEntry> foods = List.of();
    private static boolean slownessWarded;
    // Counts syncs, so a change can be noticed without comparing lists
    private static int revision;

    public static List<ActiveFoodEntry> getFoods() {
        return foods;
    }

    /** Whether a food is blocking the Slowness combos. */
    public static boolean isSlownessWarded() {
        return slownessWarded;
    }

    public static void setFoods(List<ActiveFoodEntry> foods, boolean slownessWarded) {
        ClientActiveFoodsData.foods = foods;
        ClientActiveFoodsData.slownessWarded = slownessWarded;
        revision++;
    }

    public static int getRevision() {
        return revision;
    }
}
