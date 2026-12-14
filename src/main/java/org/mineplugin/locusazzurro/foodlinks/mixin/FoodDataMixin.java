package org.mineplugin.locusazzurro.foodlinks.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Scales vanilla natural regeneration with max HP, so a bigger HP pool refills in the same time.
 * <p>
 * Only the two heal calls inside {@link FoodData#tick} are touched: saturation regen (food 20, saturation > 0)
 * and slow regen (food >= 18). Other heals, such as the Regeneration effect or instant health, stay vanilla.
 * The exhaustion vanilla adds per heal is left alone, so a full bar of HP costs the same food at any max HP.
 */
@Mixin(FoodData.class)
public abstract class FoodDataMixin {

    @Redirect(method = "tick(Lnet/minecraft/world/entity/player/Player;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"),
            require = 2)
    private void foodlinks$scaleNaturalRegen(Player player, float healAmount) {
        float maxHealth = player.getMaxHealth();
        // At 20 max HP or less, regen stays vanilla
        if (maxHealth > 20) healAmount *= maxHealth / 20;
        player.heal(healAmount);
    }
}
