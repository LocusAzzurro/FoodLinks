package org.mineplugin.locusazzurro.foodlinks.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import org.mineplugin.locusazzurro.foodlinks.food.FoodEatTracker;
import org.mineplugin.locusazzurro.foodlinks.food.PlacedFoods;
import org.mineplugin.locusazzurro.foodlinks.food.PlayerActiveFoods;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds foods eaten from a placed block (cake, pies, feasts) to the active foods.
 * Such blocks feed the player directly and mostly never fire the item use event that normal eating does.
 * The whole click is watched, including Forge's right-click event, where some mods do the eating.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {

    @Unique
    private Block foodlinks$clickedBlock;
    @Unique
    private int foodlinks$foodLevelBefore;
    @Unique
    private int foodlinks$eventsBefore;

    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void foodlinks$beforeUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                     BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        // Read now: the last bite removes the block
        foodlinks$clickedBlock = level.getBlockState(hit.getBlockPos()).getBlock();
        foodlinks$foodLevelBefore = player.getFoodData().getFoodLevel();
        foodlinks$eventsBefore = PlayerActiveFoods.getEatEvents(player);
        ((FoodEatTracker) player.getFoodData()).foodlinks$resetEaten();
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void foodlinks$afterUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                    BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        Block block = foodlinks$clickedBlock;
        foodlinks$clickedBlock = null;
        if (block == null) return;
        FoodEatTracker tracker = (FoodEatTracker) player.getFoodData();
        // Some blocks raise the food level directly instead of calling eat
        if (!tracker.foodlinks$hasEaten() && player.getFoodData().getFoodLevel() <= foodlinks$foodLevelBefore) return;
        // Farmer's Delight pies do fire the item use event, so they are already counted
        if (PlayerActiveFoods.getEatEvents(player) != foodlinks$eventsBefore) return;
        Item food = tracker.foodlinks$getEatenItem();
        if (food != null) {
            PlayerActiveFoods.onFoodEaten(food.getDefaultInstance(), player);
            return;
        }
        food = PlacedFoods.getFoodItem(block);
        if (food == null) return;
        // The listed item may be the whole dish, so charge only what this bite restored. A block that raises the food
        // level directly gives no nutrition value: charge the item's own.
        int nutrition = tracker.foodlinks$hasEaten() ? tracker.foodlinks$getEatenNutrition() : Integer.MAX_VALUE;
        PlayerActiveFoods.onFoodEaten(food.getDefaultInstance(), player, nutrition);
    }
}
