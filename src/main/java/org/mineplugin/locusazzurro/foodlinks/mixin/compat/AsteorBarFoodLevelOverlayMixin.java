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
 * This swaps AsteorBar's normal food bar color for gold while the local player has Nourishment.
 * The Hunger effect color still wins, because AsteorBar checks Hunger after reading the normal color.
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

    @Redirect(method = "renderOverlay",
            at = @At(value = "INVOKE", target = "Lcom/afoxxvi/asteorbar/config/ConfigAdapter;foodColorNormal()I"),
            require = 0)
    private int foodlinks$nourishedFoodColor(ConfigAdapter config) {
        int normal = config.foodColorNormal();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return normal;
        MobEffect nourishment = ForgeRegistries.MOB_EFFECTS.getValue(foodlinks$NOURISHMENT);
        if (nourishment == null || !player.hasEffect(nourishment)) return normal;
        return foodlinks$NOURISHED_COLOR;
    }
}
