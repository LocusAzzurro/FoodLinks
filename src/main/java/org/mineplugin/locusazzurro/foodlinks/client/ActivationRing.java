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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A pixelated ward of light that rises around the player when a food combo starts, or sinks for harmful effects.
 * Client-only, with a quiet sound: it reads the food list the server already syncs and matches it against the
 * synced effector recipes, so there is no packet or server logic behind it. Only the local player sees their ring.
 */
@Mod.EventBusSubscriber(modid = FoodLinks.MODID, value = Dist.CLIENT)
public class ActivationRing {

    private static final int LIFETIME = 28;
    // Rings of combos that start together follow each other instead of overlapping
    private static final int STAGGER = 6;
    // A combo that breaks and is restored within this time gives no new ring. Matches the server's 200-tick
    // effect check, which doesn't notice such a gap either unless the player eats in between.
    private static final int RESTORE_GRACE = 200;
    // Same pixel size as blocks and player skins
    private static final float PIXEL = 1F / 16F;
    private static final float TOP = 1.8F;
    // In first person the ward stops below the eyes, so it only crosses the bottom of the view
    private static final float TOP_FIRST_PERSON = 1.1F;
    // Opacity of the leading pixel row and the trail behind it
    private static final float[] ROW_ALPHA = {0.75F, 0.5F, 0.36F, 0.24F, 0.15F, 0.08F};
    // Trail length per pixel column, repeated around the ward
    private static final int[] TRAIL = {6, 4, 3, 4, 6, 3, 2, 3};
    // Pixel edges around a rasterized circle, as {x0, z0, x1, z1}. Wider in first person, where a close-up
    // edge would show as a few huge pixels
    private static final List<int[]> OUTLINE = outline(12);
    private static final List<int[]> OUTLINE_FIRST_PERSON = outline(20);

    private static final ResourceLocation RISE_SOUND = new ResourceLocation(FoodLinks.MODID, "ward.rise");
    private static final ResourceLocation SINK_SOUND = new ResourceLocation(FoodLinks.MODID, "ward.sink");

    private static final List<Ring> RINGS = new ArrayList<>();
    private static final Map<Item, Long> BROKEN_AT = new HashMap<>();
    private static Set<Item> foodItems = Set.of();
    private static Set<Item> matched = Set.of();
    private static boolean slownessWarded;
    private static int seenRevision;
    // False until the first food list after login, which only sets the baseline
    private static boolean primed;
    private static long ticks;

    private record Ring(int color, boolean harmful, long start) {}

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
        for (Ring ring : RINGS) if (ring.start == ticks) playSound(mc, ring);
        RINGS.removeIf(ring -> ticks - ring.start >= LIFETIME);
        if (seenRevision != ClientActiveFoodsData.getRevision()) {
            seenRevision = ClientActiveFoodsData.getRevision();
            onFoodsSynced(mc.level);
        }
    }

    /**
     * Sounds are defined in assets/foodlinks/sounds.json and played by ID, so they need no registered sound event
     * and a resource pack can replace them.
     */
    private static void playSound(Minecraft mc, Ring ring) {
        // Relative to the listener with no attenuation: only this player hears it, at an even volume
        mc.getSoundManager().play(new SimpleSoundInstance(ring.harmful ? SINK_SOUND : RISE_SOUND, SoundSource.PLAYERS,
                1F, 1F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    private static void onFoodsSynced(ClientLevel level) {
        Set<Item> newItems = new LinkedHashSet<>();
        for (ActiveFoodEntry entry : ClientActiveFoodsData.getFoods()) newItems.add(entry.getFoodItem());
        // Most syncs only change charges
        boolean newWarded = ClientActiveFoodsData.isSlownessWarded();
        if (primed && newItems.equals(foodItems) && newWarded == slownessWarded) return;
        foodItems = newItems;
        slownessWarded = newWarded;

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
            // From the next tick, so the sound check in onClientTick sees every start
            long start = ticks + 1;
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
            Item effector = recipe.getResultItem(level.registryAccess()).getItem();
            if (!(slownessWarded && EffectorItem.givesSlowness(effector))) effectors.add(effector);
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
        pose.translate(offset.x, offset.y, offset.z);
        Matrix4f matrix = pose.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);

        boolean firstPerson = !event.getCamera().isDetached();
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Ring ring : RINGS) {
            float progress = (ticks - ring.start + partialTick) / LIFETIME;
            if (progress > 0F && progress < 1F) drawRing(buffer, matrix, ring, progress, firstPerson);
        }
        BufferUploader.drawWithShader(buffer.end());

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static void drawRing(BufferBuilder buffer, Matrix4f matrix, Ring ring, float progress, boolean firstPerson) {
        List<int[]> outline = firstPerson ? OUTLINE_FIRST_PERSON : OUTLINE;
        float eased = 1F - (1F - progress) * (1F - progress);
        float y = (ring.harmful ? 1F - eased : eased) * (firstPerson ? TOP_FIRST_PERSON : TOP);
        // The trail follows behind the leading row
        float rowStep = ring.harmful ? PIXEL : -PIXEL;
        // Quick fade in, long fade out
        float fade = Math.min(1F, progress / 0.15F) * Math.min(1F, (1F - progress) / 0.5F);
        int red = ring.color >> 16 & 255;
        int green = ring.color >> 8 & 255;
        int blue = ring.color & 255;
        for (int i = 0; i < outline.size(); i++) {
            int[] edge = outline.get(i);
            float x0 = edge[0] * PIXEL, z0 = edge[1] * PIXEL;
            float x1 = edge[2] * PIXEL, z1 = edge[3] * PIXEL;
            for (int row = 0; row < TRAIL[i % TRAIL.length]; row++) {
                float y0 = y + row * rowStep;
                // Rows still under the player's feet
                if (y0 < 0F) continue;
                float y1 = y0 + PIXEL;
                int alpha = (int) (ROW_ALPHA[row] * fade * 255F);
                // The leading row glows: halfway to white
                int r = row == 0 ? (red + 255) / 2 : red;
                int g = row == 0 ? (green + 255) / 2 : green;
                int b = row == 0 ? (blue + 255) / 2 : blue;
                buffer.vertex(matrix, x0, y0, z0).color(r, g, b, alpha).endVertex();
                buffer.vertex(matrix, x1, y0, z1).color(r, g, b, alpha).endVertex();
                buffer.vertex(matrix, x1, y1, z1).color(r, g, b, alpha).endVertex();
                buffer.vertex(matrix, x0, y1, z0).color(r, g, b, alpha).endVertex();
            }
        }
    }

    private static List<int[]> outline(int radius) {
        List<int[]> edges = new ArrayList<>();
        for (int x = -radius; x < radius; x++) {
            for (int z = -radius; z < radius; z++) {
                if (!inside(x, z, radius)) continue;
                if (!inside(x - 1, z, radius)) edges.add(new int[]{x, z, x, z + 1});
                if (!inside(x + 1, z, radius)) edges.add(new int[]{x + 1, z, x + 1, z + 1});
                if (!inside(x, z - 1, radius)) edges.add(new int[]{x, z, x + 1, z});
                if (!inside(x, z + 1, radius)) edges.add(new int[]{x, z + 1, x + 1, z + 1});
            }
        }
        // Order by angle, so the trail pattern runs around the ward
        edges.sort(Comparator.comparingDouble(edge -> Math.atan2(edge[1] + edge[3], edge[0] + edge[2])));
        return edges;
    }

    private static boolean inside(int x, int z, int radius) {
        double dx = x + 0.5, dz = z + 0.5;
        return dx * dx + dz * dz < radius * radius;
    }
}
