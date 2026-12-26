package org.mineplugin.locusazzurro.foodlinks.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.mineplugin.locusazzurro.foodlinks.food.FoodEatTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Records eating, so {@link ServerPlayerGameModeMixin} can tell whether a clicked block fed the player. */
@Mixin(FoodData.class)
public abstract class FoodDataEatMixin implements FoodEatTracker {

    @Unique
    private boolean foodlinks$eaten;
    @Unique
    private int foodlinks$eatenNutrition;
    @Unique
    private Item foodlinks$eatenItem;

    @Inject(method = "eat(IF)V", at = @At("HEAD"))
    private void foodlinks$onEat(int nutrition, float saturationModifier, CallbackInfo ci) {
        foodlinks$eaten = true;
        foodlinks$eatenNutrition += nutrition;
    }

    // Forge's own overload, so its name is not remapped; the vanilla (Item, ItemStack) one calls it
    @Inject(method = "eat(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)V",
            at = @At("HEAD"), remap = false)
    private void foodlinks$onEatItem(Item item, ItemStack stack, LivingEntity entity, CallbackInfo ci) {
        if (item.isEdible()) foodlinks$eatenItem = item;
    }

    @Override
    public void foodlinks$resetEaten() {
        foodlinks$eaten = false;
        foodlinks$eatenNutrition = 0;
        foodlinks$eatenItem = null;
    }

    @Override
    public boolean foodlinks$hasEaten() {
        return foodlinks$eaten;
    }

    @Override
    public int foodlinks$getEatenNutrition() {
        return foodlinks$eatenNutrition;
    }

    @Override
    public Item foodlinks$getEatenItem() {
        return foodlinks$eatenItem;
    }
}
