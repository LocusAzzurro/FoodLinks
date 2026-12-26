package org.mineplugin.locusazzurro.foodlinks.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RecipesUpdatedEvent;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.mineplugin.locusazzurro.foodlinks.FoodLinks;
import org.mineplugin.locusazzurro.foodlinks.food.ActiveFoodEntry;
import org.mineplugin.locusazzurro.foodlinks.food.PlayerActiveFoods;

import java.util.List;

/**
 * The food slots at the bottom left: a wooden board per food with its charge and one gem column per effect group.
 * Client-only: everything beyond the synced foods and charges is worked out here, and only when the foods change.
 */
@Mod.EventBusSubscriber(modid = FoodLinks.MODID, value = Dist.CLIENT)
public class ActiveFoodsOverlay {

    private static final ResourceLocation BOARD = texture("food_board");
    private static final ResourceLocation SLOT_EMPTY = texture("effector_slot_empty");
    private static final ResourceLocation SLOT_FILLED = texture("effector_slot_filled");
    private static final ResourceLocation SLOT_BLOCKED = texture("effector_slot_blocked");
    private static final int BOARD_W = 68;
    private static final int BOARD_H = 17;
    // The gem textures are 6x16 with the gem in rows 5 to 10
    private static final int SLOT_TEX_H = 16;
    private static final int SLOT_TEX_Y = 5;
    private static final int ICON_SIZE = 9;
    private static final int CHARGE_W = 13;
    private static final int EXTRA_CHARGE_COLOR = 0xFFE8FFE8;
    private static final int SLASH_COLOR = 0xFFE83A3A;
    private static final int LEFT = 32;
    private static final int BOTTOM = 8;

    private static List<Item> items = List.of();
    private static FoodRowsLayout layout;
    private static int seenRevision = -1;
    // Tag updates also fire on the integrated server's thread
    private static volatile boolean stale = true;

    public static final IGuiOverlay GUI_OVERLAY = (gui, guiGraphics, partialTick, screenWidth, screenHeight) -> {
        List<ActiveFoodEntry> foods = ClientActiveFoodsData.getFoods();
        Minecraft mc = Minecraft.getInstance();
        if (foods.isEmpty() || mc.level == null || mc.player == null) return;
        updateLayout(foods, mc);

        PoseStack pose = guiGraphics.pose();
        pose.pushPose();
        pose.translate(LEFT, screenHeight - BOTTOM, 40);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        for (int row = 0; row < foods.size(); row++) {
            guiGraphics.blit(BOARD, -2, FoodRowsLayout.rowY(row) - 1, 0, 0, BOARD_W, BOARD_H, BOARD_W, BOARD_H);
        }
        // Items draw 150 above the current depth
        pose.pushPose();
        pose.translate(0, 0, 20 - 150);
        for (int row = 0; row < foods.size(); row++) {
            guiGraphics.renderItem(items.get(row).getDefaultInstance(), 0, FoodRowsLayout.rowY(row));
        }
        pose.popPose();

        pose.translate(0, 0, 40);
        for (int row = 0; row < foods.size(); row++) {
            drawCharge(guiGraphics, foods.get(row), foods.size(), mc.player, FoodRowsLayout.rowY(row));
        }
        for (FoodRowsLayout.Rect line : layout.lines()) drawRect(guiGraphics, line);
        // Fills leave blending off
        RenderSystem.enableBlend();
        for (FoodRowsLayout.Gem gem : layout.gems()) drawGem(guiGraphics, gem);
        for (FoodRowsLayout.Rect cut : layout.cuts()) drawRect(guiGraphics, cut);
        for (FoodRowsLayout.Icon icon : layout.icons()) drawIcon(guiGraphics, icon, mc);
        guiGraphics.setColor(1F, 1F, 1F, 1F);
        pose.popPose();
    };

    /** Most syncs only change charges, which don't move anything. */
    private static void updateLayout(List<ActiveFoodEntry> foods, Minecraft mc) {
        int revision = ClientActiveFoodsData.getRevision();
        if (!stale && revision == seenRevision) return;
        seenRevision = revision;
        List<Item> newItems = foods.stream().map(ActiveFoodEntry::getFoodItem).toList();
        if (!stale && newItems.equals(items)) return;
        stale = false;
        items = newItems;
        layout = EffectorGroups.layout(newItems, mc.level);
    }

    @SubscribeEvent
    public static void onRecipesUpdated(RecipesUpdatedEvent event) {
        stale = true;
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        stale = true;
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        stale = true;
    }

    /**
     * Like a durability bar: full after one helping, with a pale part for what re-eating added on top. The slot count
     * isn't synced; it is 3 for everyone so far, and more foods than that show a higher one.
     */
    private static void drawCharge(GuiGraphics guiGraphics, ActiveFoodEntry entry, int foodCount, LocalPlayer player, int y) {
        ItemStack stack = entry.getFoodItem().getDefaultInstance();
        FoodProperties food = entry.getFoodItem().getFoodProperties(stack, player);
        if (food == null || food.getNutrition() <= 0) return;
        float helpings = (float) entry.getCharges() / (food.getNutrition() * Math.max(PlayerActiveFoods.MIN_COUNT, foodCount));
        float filled = Mth.clamp(helpings, 0F, 1F);
        guiGraphics.fill(2, y + 14, 2 + CHARGE_W, y + 16, 0xFF000000);
        guiGraphics.fill(2, y + 14, 2 + Mth.ceil(CHARGE_W * filled), y + 15, 0xFF000000 | Mth.hsvToRgb(filled / 3F, 1F, 1F));
        if (helpings > 1F) {
            guiGraphics.fill(2, y + 14, 2 + Mth.ceil(CHARGE_W * Math.min(helpings - 1F, 1F)), y + 15, EXTRA_CHARGE_COLOR);
        }
    }

    private static void drawGem(GuiGraphics guiGraphics, FoodRowsLayout.Gem gem) {
        float alpha = gem.kind() == FoodRowsLayout.GemKind.EMPTY ? 0.35F : 1F;
        guiGraphics.setColor((gem.color() >> 16 & 255) / 255F, (gem.color() >> 8 & 255) / 255F, (gem.color() & 255) / 255F, alpha);
        drawSlot(guiGraphics, gem.kind() == FoodRowsLayout.GemKind.GIVES ? SLOT_FILLED : SLOT_EMPTY, gem);
        if (gem.kind() == FoodRowsLayout.GemKind.BLOCKS) {
            guiGraphics.setColor(1F, 1F, 1F, 1F);
            drawSlot(guiGraphics, SLOT_BLOCKED, gem);
        }
    }

    private static void drawSlot(GuiGraphics guiGraphics, ResourceLocation texture, FoodRowsLayout.Gem gem) {
        int size = FoodRowsLayout.GEM_SIZE;
        guiGraphics.blit(texture, gem.x(), gem.y(), 0, SLOT_TEX_Y, size, size, size, SLOT_TEX_H);
    }

    private static void drawIcon(GuiGraphics guiGraphics, FoodRowsLayout.Icon icon, Minecraft mc) {
        float shade = icon.blocked() ? 0.5F : 1F;
        guiGraphics.setColor(1F, 1F, 1F, 1F);
        guiGraphics.blit(icon.x(), icon.y(), 0, ICON_SIZE, ICON_SIZE,
                mc.getMobEffectTextures().get(EffectorGroups.effectOf(icon.mark())), shade, shade, shade, icon.blocked() ? 0.8F : 1F);
        if (!icon.blocked()) return;
        for (int i = 0; i < ICON_SIZE; i++) {
            int x = icon.x() + i, y = icon.y() + ICON_SIZE - 1 - i;
            guiGraphics.fill(x, y, x + 1, y + 1, SLASH_COLOR);
        }
    }

    private static void drawRect(GuiGraphics guiGraphics, FoodRowsLayout.Rect rect) {
        // Fills take the shader color too
        guiGraphics.setColor(1F, 1F, 1F, 1F);
        guiGraphics.fill(rect.x(), rect.y(), rect.x() + rect.w(), rect.y() + rect.h(), rect.color());
    }

    private static ResourceLocation texture(String name) {
        return new ResourceLocation(FoodLinks.MODID, "textures/gui/" + name + ".png");
    }
}
