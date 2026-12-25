package org.mineplugin.locusazzurro.foodlinks.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.mineplugin.locusazzurro.foodlinks.FoodLinks;
import org.mineplugin.locusazzurro.foodlinks.food.ActiveFoodEntry;
import org.mineplugin.locusazzurro.foodlinks.item.EffectorItem;
import org.mineplugin.locusazzurro.foodlinks.recipe.EffectorRecipe;
import org.mineplugin.locusazzurro.foodlinks.registry.RecipeRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A soft ring of light that spreads over the ground from the player's feet when a food combo starts.
 * Purely visual and client-only: it reads the food list the server already syncs and matches it against the
 * synced effector recipes, so there is no packet or server logic behind it. Only the local player sees their ring.
 */
@Mod.EventBusSubscriber(modid = FoodLinks.MODID, value = Dist.CLIENT)
public class ActivationRing {

    private static final int LIFETIME = 30;
    // Rings of combos that start together follow each other instead of overlapping
    private static final int STAGGER = 6;
    // A combo that breaks and is restored within this time gives no new ring. Matches the server's 200-tick
    // effect check, which doesn't notice such a gap either unless the player eats in between.
    private static final int RESTORE_GRACE = 200;
    private static final float MIN_RADIUS = 0.4F;
    // Wide enough to clear the hotbar in first person, where the ground only shows from about 2.3 blocks on
    private static final float MAX_RADIUS = 4.5F;
    private static final float HALF_WIDTH = 0.14F;
    private static final float MAX_ALPHA = 0.6F;
    private static final float HEIGHT = 0.06F;
    private static final int SEGMENTS = 64;

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final Map<Item, Long> BROKEN_AT = new HashMap<>();
    private static Set<Item> foodItems = Set.of();
    private static Set<Item> matched = Set.of();
    private static int seenRevision;
    // False until the first food list after login, which only sets the baseline
    private static boolean primed;
    private static long ticks;

    private record Ring(int color, boolean inward, long start) {}

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        RINGS.clear();
        BROKEN_AT.clear();
        foodItems = Set.of();
        matched = Set.of();
        seenRevision = ClientActiveFoodsData.getRevision();
        primed = false;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        ticks++;
        RINGS.removeIf(ring -> ticks - ring.start >= LIFETIME);
        if (seenRevision != ClientActiveFoodsData.getRevision()) {
            seenRevision = ClientActiveFoodsData.getRevision();
            onFoodsSynced(mc.level);
        }
    }

    private static void onFoodsSynced(ClientLevel level) {
        Set<Item> newItems = new LinkedHashSet<>();
        for (ActiveFoodEntry entry : ClientActiveFoodsData.getFoods()) newItems.add(entry.getFoodItem());
        // Most syncs only change charges
        if (primed && newItems.equals(foodItems)) return;
        foodItems = newItems;

        Set<Item> newMatched = matchEffectors(newItems, level);
        for (Item effector : matched) {
            if (!newMatched.contains(effector)) BROKEN_AT.put(effector, ticks);
        }
        // Emptied on death or by clear_slots: the next combo is a fresh start
        if (newItems.isEmpty()) BROKEN_AT.clear();

        if (primed) {
            // Both levels of an effect can start at once; they share one ring
            Set<MobEffect> started = new LinkedHashSet<>();
            for (Item effector : newMatched) {
                if (matched.contains(effector) || !(effector instanceof EffectorItem effectorItem)) continue;
                Long brokenAt = BROKEN_AT.get(effector);
                if (brokenAt != null && ticks - brokenAt <= RESTORE_GRACE) continue;
                started.add(effectorItem.getIconEffect());
            }
            long start = ticks;
            for (Ring ring : RINGS) start = Math.max(start, ring.start + STAGGER);
            for (MobEffect effect : started) {
                RINGS.add(new Ring(effect.getColor(), effect.getCategory() == MobEffectCategory.HARMFUL, start));
                start += STAGGER;
            }
        }
        matched = newMatched;
        primed = true;
    }

    /** Same match as {@code PlayerActiveFoods.tickEffects}, on the client's copy of the foods and recipes. */
    private static Set<Item> matchEffectors(Set<Item> items, ClientLevel level) {
        if (items.isEmpty()) return Set.of();
        SimpleContainer container = new SimpleContainer(items.stream().map(Item::getDefaultInstance).toArray(ItemStack[]::new));
        Set<Item> effectors = new HashSet<>();
        for (EffectorRecipe recipe : level.getRecipeManager().getRecipesFor(RecipeRegistry.EFFECTOR.get(), container, level)) {
            effectors.add(recipe.getResultItem(level.registryAccess()).getItem());
        }
        return effectors;
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RINGS.isEmpty()) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) return;

        float partialTick = event.getPartialTick();
        Vec3 offset = player.getPosition(partialTick).subtract(event.getCamera().getPosition());
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(offset.x, offset.y + HEIGHT, offset.z);
        Matrix4f matrix = pose.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Ring ring : RINGS) {
            float progress = (ticks - ring.start + partialTick) / LIFETIME;
            if (progress > 0F && progress < 1F) drawRing(buffer, matrix, ring, progress);
        }
        BufferUploader.drawWithShader(buffer.end());

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void drawRing(BufferBuilder buffer, Matrix4f matrix, Ring ring, float progress) {
        // Beneficial effects spread outward, harmful ones close in; both ease out
        float eased = 1F - (1F - progress) * (1F - progress);
        float radius = Mth.lerp(ring.inward ? 1F - eased : eased, MIN_RADIUS, MAX_RADIUS);
        // Quick fade in, long fade out
        float alpha = MAX_ALPHA * Math.min(1F, progress / 0.15F) * Math.min(1F, (1F - progress) / 0.6F);
        band(buffer, matrix, ring.color, radius - HALF_WIDTH, 0F, radius, alpha);
        band(buffer, matrix, ring.color, radius, alpha, radius + HALF_WIDTH, 0F);
    }

    private static void band(BufferBuilder buffer, Matrix4f matrix, int color, float r0, float a0, float r1, float a1) {
        float red = (color >> 16 & 255) / 255F;
        float green = (color >> 8 & 255) / 255F;
        float blue = (color & 255) / 255F;
        for (int i = 0; i < SEGMENTS; i++) {
            float angle0 = Mth.TWO_PI * i / SEGMENTS;
            float angle1 = Mth.TWO_PI * (i + 1) / SEGMENTS;
            float x0 = Mth.cos(angle0), z0 = Mth.sin(angle0);
            float x1 = Mth.cos(angle1), z1 = Mth.sin(angle1);
            buffer.vertex(matrix, x0 * r0, 0F, z0 * r0).color(red, green, blue, a0).endVertex();
            buffer.vertex(matrix, x0 * r1, 0F, z0 * r1).color(red, green, blue, a1).endVertex();
            buffer.vertex(matrix, x1 * r1, 0F, z1 * r1).color(red, green, blue, a1).endVertex();
            buffer.vertex(matrix, x1 * r0, 0F, z1 * r0).color(red, green, blue, a0).endVertex();
        }
    }
}
