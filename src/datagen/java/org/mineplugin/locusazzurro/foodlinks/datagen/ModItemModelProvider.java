package org.mineplugin.locusazzurro.foodlinks.datagen;

import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.mineplugin.locusazzurro.foodlinks.FoodLinks;
import org.mineplugin.locusazzurro.foodlinks.item.EffectorItem;
import org.mineplugin.locusazzurro.foodlinks.registry.ItemRegistry;

import java.util.Objects;

public class ModItemModelProvider extends ItemModelProvider {


    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, FoodLinks.MODID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        ItemRegistry.ITEMS.getEntries().forEach(item -> {
            if (item.get() instanceof EffectorItem effector) effectorItem(item, effector);
            // Debug items have no texture of their own; they borrow vanilla icons
            else if (item == ItemRegistry.DEBUG_CLEAR_SLOTS) vanillaIconItem(item, "barrier");
            else if (item == ItemRegistry.WILDCARD_ITEM) vanillaIconItem(item, "structure_void");
            // Other items only get a model once their own texture exists; singleTexture throws on a missing texture.
            else if (existingFileHelper.exists(itemTexture(item), TEXTURE)) generatedItem(item);
        });
    }

    private ItemModelBuilder generatedItem(RegistryObject<Item> item){
        return singleTexture(name(item.get()), mcLoc("item/generated"), "layer0", itemTexture(item));
    }

    private ItemModelBuilder vanillaIconItem(RegistryObject<Item> item, String vanillaItem){
        return singleTexture(name(item.get()), mcLoc("item/generated"), "layer0", mcLoc("item/" + vanillaItem));
    }

    // Effectors reuse the icon of the effect they activate, e.g. minecraft:mob_effect/speed.
    // Those icons live in the mob_effects atlas, so assets/minecraft/atlases/blocks.json also stitches
    // the mob_effect folder into the blocks atlas, which is the one item models are drawn from.
    private ItemModelBuilder effectorItem(RegistryObject<Item> item, EffectorItem effector){
        ResourceLocation effectId = Objects.requireNonNull(ForgeRegistries.MOB_EFFECTS.getKey(effector.getIconEffect()));
        ResourceLocation icon = new ResourceLocation(effectId.getNamespace(), "mob_effect/" + effectId.getPath());
        return singleTexture(name(item.get()), mcLoc("item/generated"), "layer0", icon);
    }

    private ResourceLocation itemTexture(RegistryObject<Item> item){
        return modLoc("item/" + name(item.get()));
    }

    private static String name(Item item){
        return Objects.requireNonNull(ForgeRegistries.ITEMS.getKey(item)).getPath();
    }

}
