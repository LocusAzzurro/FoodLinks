package org.mineplugin.locusazzurro.foodlinks.client;

import org.mineplugin.locusazzurro.foodlinks.food.ActiveFoodEntry;

import java.util.List;

public class ClientActiveFoodsData {

    private static List<ActiveFoodEntry> foods = List.of();
    // Counts syncs, so a change can be noticed without comparing lists
    private static int revision;

    public static List<ActiveFoodEntry> getFoods() {
        return foods;
    }

    public static void setFoods(List<ActiveFoodEntry> foods) {
        ClientActiveFoodsData.foods = foods;
        revision++;
    }

    public static int getRevision() {
        return revision;
    }
}
