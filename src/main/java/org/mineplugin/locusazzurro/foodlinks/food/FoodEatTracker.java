package org.mineplugin.locusazzurro.foodlinks.food;

import net.minecraft.world.item.Item;
import org.jetbrains.annotations.Nullable;

/** Implemented on {@link net.minecraft.world.food.FoodData} by a mixin: remembers whether anything was eaten since the last reset. */
public interface FoodEatTracker {

    void foodlinks$resetEaten();

    /** Whether any {@code eat} method ran since the last reset. */
    boolean foodlinks$hasEaten();

    /** Total nutrition passed to {@code eat} since the last reset. */
    int foodlinks$getEatenNutrition();

    /** The item passed to {@code eat}, or null if the caller only gave nutrition values. */
    @Nullable
    Item foodlinks$getEatenItem();
}
