package org.mineplugin.locusazzurro.foodlinks.food;

import net.minecraft.tags.TagKey;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.mineplugin.locusazzurro.foodlinks.item.EffectorItem;
import org.mineplugin.locusazzurro.foodlinks.recipe.EffectorRecipe;
import org.mineplugin.locusazzurro.foodlinks.registry.RecipeRegistry;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Effectors whose combos match a list of foods: {@code active} ones give their effect, {@code blocked} ones are held
 * back by a food in the list (see {@link EffectorTags#blockersOf}). Used by the server and by the client's ring.
 * Foods of a higher level also count for the lower ones, so several levels of an effect can match at once; only the
 * highest is kept.
 */
public record EffectorMatch(Set<Item> active, Set<Item> blocked) {

    public static EffectorMatch of(Collection<Item> foods, Level level){
        EffectorMatch match = new EffectorMatch(new HashSet<>(), new HashSet<>());
        if (foods.isEmpty()) return match;
        ItemStack[] stacks = foods.stream().map(Item::getDefaultInstance).toArray(ItemStack[]::new);
        for (EffectorRecipe recipe : level.getRecipeManager().getRecipesFor(RecipeRegistry.EFFECTOR.get(), new SimpleContainer(stacks), level)){
            Item effector = recipe.getResultItem(level.registryAccess()).getItem();
            addHighest(isBlocked(effector, stacks) ? match.blocked : match.active, effector);
        }
        return match;
    }

    private static void addHighest(Set<Item> effectors, Item effector){
        if (effector instanceof EffectorItem effectorItem){
            EffectorItem other = effectorItem.sameEffectIn(effectors);
            if (other != null){
                if (other.getAmplifier() >= effectorItem.getAmplifier()) return;
                effectors.remove(other);
            }
        }
        effectors.add(effector);
    }

    private static boolean isBlocked(Item effector, ItemStack[] foods){
        if (!(effector instanceof EffectorItem effectorItem)) return false;
        TagKey<Item> blockers = EffectorTags.blockersOf(effectorItem.getIconEffect());
        if (blockers == null) return false;
        for (ItemStack food : foods){
            if (food.is(blockers)) return true;
        }
        return false;
    }
}
