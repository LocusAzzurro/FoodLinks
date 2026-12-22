package org.mineplugin.locusazzurro.foodlinks.mixin.compat;

import com.afoxxvi.asteorbar.config.ConfigAdapter;
import com.afoxxvi.asteorbar.overlay.parts.FoodLevelOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * AsteorBar cancels the vanilla food overlay, so Farmer's Delight's gold Nourishment shanks never draw.
 * The same goes for Crock Pot's Gnaw's Gift overlay.
 * This swaps AsteorBar's normal food bar color for gold while the local player has Nourishment, and for
 * rose crimson while they have Gnaw's Gift (Gnaw wins when both are active, as the rarer of the two).
 * The Hunger effect color still wins over both, because AsteorBar checks Hunger after reading the normal color.
 * <p>
 * Client only, applied only when AsteorBar is loaded (see {@link CompatMixinPlugin}), and {@code require = 0}
 * so an AsteorBar update that changes the method only loses the tint instead of crashing.
 */
@Mixin(value = FoodLevelOverlay.class, remap = false)
public abstract class AsteorBarFoodLevelOverlayMixin {

    @Unique
    private static final ResourceLocation foodlinks$NOURISHMENT = new ResourceLocation("farmersdelight", "nourishment");

    // ARGB; AsteorBar's default normal color is 0xFFF4F24C (pale yellow), so this is a deeper amber gold
    @Unique
    private static final int foodlinks$NOURISHED_COLOR = 0xFFF0A020;

    @Unique
    private static final ResourceLocation foodlinks$GNAWS_GIFT = new ResourceLocation("crockpot", "gnaws_gift");

    // ARGB; rose crimson after Gnaw's Gift's red effect icon, kept apart from the health bar's red and Hunger's green
    @Unique
    private static final int foodlinks$GNAW_COLOR = 0xFFC8506E;

    @Redirect(method = "renderOverlay",
            at = @At(value = "INVOKE", target = "Lcom/afoxxvi/asteorbar/config/ConfigAdapter;foodColorNormal()I"),
            require = 0)
    private int foodlinks$effectFoodColor(ConfigAdapter config) {
        int normal = config.foodColorNormal();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return normal;
        if (foodlinks$has(player, foodlinks$GNAWS_GIFT)) return foodlinks$GNAW_COLOR;
        if (foodlinks$has(player, foodlinks$NOURISHMENT)) return foodlinks$NOURISHED_COLOR;
        return normal;
    }

    @Unique
    private static boolean foodlinks$has(LocalPlayer player, ResourceLocation effectId) {
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(effectId);
        return effect != null && player.hasEffect(effect);
    }
}
