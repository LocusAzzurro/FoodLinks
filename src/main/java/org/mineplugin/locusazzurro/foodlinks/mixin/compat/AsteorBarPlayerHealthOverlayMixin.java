package org.mineplugin.locusazzurro.foodlinks.mixin.compat;

import com.afoxxvi.asteorbar.overlay.parts.BaseOverlay;
import com.afoxxvi.asteorbar.overlay.parts.PlayerHealthOverlay;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * AsteorBar cancels the vanilla health overlay, so Farmer's Delight's frosty Comfort hearts never draw.
 * This draws a pale frost shimmer that scrolls across AsteorBar's health bar, in the style of AsteorBar's own
 * pink Regeneration sweep, while Comfort is actually healing the player.
 * <p>
 * The condition mirrors Farmer's Delight's {@code ComfortHealthOverlay}: the player has Comfort, saturation is 0,
 * the player is hurt, and the player does not have Regeneration (so the two sweeps never overlap).
 * <p>
 * Injected into {@code PlayerHealthOverlay.draw} right after the Regeneration sweep, before the health text.
 * Client only, applied only when AsteorBar is loaded (see {@link CompatMixinPlugin}), {@code require = 0}.
 */
@Mixin(value = PlayerHealthOverlay.class, remap = false)
public abstract class AsteorBarPlayerHealthOverlayMixin {

    @Unique
    private static final ResourceLocation foodlinks$COMFORT = new ResourceLocation("farmersdelight", "comfort");

    @Unique
    private static final ResourceLocation foodlinks$SHIMMER =
            new ResourceLocation("foodlinks", "textures/gui/comfort_shimmer.png");

    // Texture is one tileable glint, 90 x 5 px
    @Unique
    private static final int foodlinks$TILE_WIDTH = 90;
    @Unique
    private static final int foodlinks$BAR_HEIGHT = 5;
    // Pixels moved per GUI tick; a full tile passes every 45 ticks (Regeneration's sweep moves 6 px per tick)
    @Unique
    private static final int foodlinks$SPEED = 2;

    @Inject(method = "draw",
            at = @At(value = "INVOKE", target = "Lcom/afoxxvi/asteorbar/config/ConfigAdapter;displayHealthText()Z"),
            require = 0)
    private void foodlinks$drawComfortShimmer(GuiGraphics guiGraphics, int left, int top, int right, int bottom,
                                              boolean blink, int color, float health, float absorption,
                                              float maxHealth, float lowAlpha, int regenOffset, double appleSkinHeal,
                                              long guiTicks, boolean flip, CallbackInfo ci) {
        if (!foodlinks$isComforted()) return;

        int barX = left + 1;
        int barWidth = right - left - 2;
        if (barWidth <= 0) return;

        int phase = (int) ((guiTicks * foodlinks$SPEED) % foodlinks$TILE_WIDTH);
        // Scroll toward the bar's empty end, like the Regeneration sweep
        if (flip) phase = foodlinks$TILE_WIDTH - 1 - phase;

        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        for (int tileStart = phase - foodlinks$TILE_WIDTH; tileStart < barWidth; tileStart += foodlinks$TILE_WIDTH) {
            int from = Math.max(tileStart, 0);
            int to = Math.min(tileStart + foodlinks$TILE_WIDTH, barWidth);
            if (to <= from) continue;
            guiGraphics.blit(foodlinks$SHIMMER, barX + from, top, from - tileStart, 0,
                    to - from, foodlinks$BAR_HEIGHT, foodlinks$TILE_WIDTH, foodlinks$BAR_HEIGHT);
        }
        // AsteorBar expects its lightmap texture bound after the sweep
        RenderSystem.setShaderTexture(0, BaseOverlay.LIGHTMAP_TEXTURE);
    }

    @Unique
    private static boolean foodlinks$isComforted() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        MobEffect comfort = ForgeRegistries.MOB_EFFECTS.getValue(foodlinks$COMFORT);
        if (comfort == null || !player.hasEffect(comfort)) return false;
        return player.getFoodData().getSaturationLevel() == 0.0F
                && player.isHurt()
                && !player.hasEffect(MobEffects.REGENERATION);
    }
}
