package org.mineplugin.locusazzurro.foodlinks.food;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Which food item a placed block counts as, for blocks that feed the player plain nutrition values.
 * Uses the block=item list of SOL Carrot Cake Counter's server config, so both mods share one list.
 * Without that mod the list is empty.
 */
public final class PlacedFoods {

    private static final String CONFIG_FILE = "sol_carrot_cake_counter-server.toml";
    private static final List<String> CONFIG_PATH = List.of("SOL Carrot Cake Counter Server Config", "foodList");

    private PlacedFoods() {}

    @Nullable
    public static Item getFoodItem(Block block) {
        Item item = lookup(block);
        // Candle cakes and other mods' cake variants (Amendments swaps in its own on the first bite) count as cake
        if (item == null && (block instanceof CakeBlock || block instanceof CandleCakeBlock)) item = lookup(Blocks.CAKE);
        return item;
    }

    @Nullable
    private static Item lookup(Block block) {
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(block);
        ModConfig config = ConfigTracker.INSTANCE.fileMap().get(CONFIG_FILE);
        if (blockId == null || config == null || config.getConfigData() == null) return null;
        if (!(config.getConfigData().get(CONFIG_PATH) instanceof List<?> pairs)) return null;
        for (Object pair : pairs) {
            String[] ids = String.valueOf(pair).split("=");
            if (ids.length != 2 || !ids[0].trim().equals(blockId.toString())) continue;
            ResourceLocation itemId = ResourceLocation.tryParse(ids[1].trim());
            if (itemId != null && ForgeRegistries.ITEMS.containsKey(itemId)) return ForgeRegistries.ITEMS.getValue(itemId);
        }
        return null;
    }
}
