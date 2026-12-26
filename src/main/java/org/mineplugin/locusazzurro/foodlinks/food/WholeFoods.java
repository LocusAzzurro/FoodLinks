package org.mineplugin.locusazzurro.foodlinks.food;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.mineplugin.locusazzurro.foodlinks.FoodLinks;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;

/**
 * Which whole food a slice belongs to, from {@code data/<namespace>/same_food/*.json}:
 * {@code {"whole": "<item>", "pieces": {"<item>": <pieces in a whole>}}}.
 * Loaded with the server's data only; the client gets everything it shows in the sync packet.
 */
@Mod.EventBusSubscriber(modid = FoodLinks.MODID)
public class WholeFoods extends SimpleJsonResourceReloadListener {

    private static final Logger LOGGER = LogUtils.getLogger();

    private record Piece(Item item, int count) {}

    // Piece -> whole, and whole -> one of its pieces (for wholes that aren't edible themselves, such as pies)
    private static volatile Map<Item, Item> wholes = Map.of();
    private static volatile Map<Item, Piece> pieces = Map.of();

    private WholeFoods() {
        super(new Gson(), "same_food");
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new WholeFoods());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<Item, Item> newWholes = new HashMap<>();
        Map<Item, Piece> newPieces = new HashMap<>();
        files.forEach((id, json) -> {
            try {
                JsonObject object = GsonHelper.convertToJsonObject(json, "same_food");
                Item whole = item(GsonHelper.getAsString(object, "whole"));
                for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(object, "pieces").entrySet()) {
                    int count = GsonHelper.convertToInt(entry.getValue(), entry.getKey());
                    if (count < 1) throw new JsonParseException("Piece count has to be at least 1");
                    Item piece = item(entry.getKey());
                    newWholes.put(piece, whole);
                    newPieces.putIfAbsent(whole, new Piece(piece, count));
                }
            } catch (RuntimeException e) {
                LOGGER.error("Skipped same_food file {}: {}", id, e.getMessage());
            }
        });
        wholes = Map.copyOf(newWholes);
        pieces = Map.copyOf(newPieces);
    }

    private static Item item(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null || !ForgeRegistries.ITEMS.containsKey(id)) throw new JsonParseException("Unknown item " + name);
        return ForgeRegistries.ITEMS.getValue(id);
    }

    /** The whole food this item is a piece of, or the item itself. */
    public static Item wholeOf(Item item) {
        return wholes.getOrDefault(item, item);
    }

    /** What the whole food restores: its own nutrition, or that of all its pieces if it can't be eaten whole. */
    public static int fullNutrition(Item item, Player player) {
        int own = nutrition(item, player);
        if (own > 0) return own;
        Piece piece = pieces.get(item);
        return piece == null ? 0 : nutrition(piece.item, player) * piece.count;
    }

    private static int nutrition(Item item, Player player) {
        FoodProperties food = item.getFoodProperties(item.getDefaultInstance(), player);
        return food == null ? 0 : food.getNutrition();
    }
}
