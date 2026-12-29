package org.mineplugin.locusazzurro.foodlinks.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.mineplugin.locusazzurro.foodlinks.client.FoodRowsLayout.Food;
import org.mineplugin.locusazzurro.foodlinks.client.FoodRowsLayout.Mark;
import org.mineplugin.locusazzurro.foodlinks.food.EffectorMatch;
import org.mineplugin.locusazzurro.foodlinks.food.EffectorTags;
import org.mineplugin.locusazzurro.foodlinks.item.EffectorItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The effects of the food HUD in their four groups, one column each. Colors must differ within a group. */
public final class EffectorGroups {

    private static final int AGI = 0, STR = 1, DEF = 2, UTI = 3;

    private record Link(MobEffect effect, TagKey<Item> effectors, Mark mark) {}

    private static final List<Link> LINKS = new ArrayList<>();
    private static final Map<MobEffect, Mark> MARKS = new HashMap<>();
    private static final Map<Mark, MobEffect> EFFECTS = new HashMap<>();

    static {
        add(AGI, MobEffects.MOVEMENT_SPEED, EffectorTags.SPEED_EFFECTORS, 0xFF33EBFF);
        add(AGI, MobEffects.JUMP, EffectorTags.JUMP_EFFECTORS, 0xFFFDFF84);
        add(AGI, MobEffects.MOVEMENT_SLOWDOWN, EffectorTags.SLOWNESS_EFFECTORS, 0xFF8BAFE0);
        // Foods of higher levels are in the level 1 tags as well
        add(STR, MobEffects.DAMAGE_BOOST, EffectorTags.STRENGTH_EFFECTORS_1, 0xFFFFD700);
        add(STR, MobEffects.WEAKNESS, EffectorTags.WEAKNESS_EFFECTORS_1, 0xFF8A928A);
        add(STR, MobEffects.DIG_SPEED, EffectorTags.HASTE_EFFECTORS_1, 0xFFD9C043);
        add(STR, MobEffects.DIG_SLOWDOWN, EffectorTags.FATIGUE_EFFECTORS_1, 0xFFC9A98C);
        add(DEF, MobEffects.DAMAGE_RESISTANCE, EffectorTags.RESISTANCE_EFFECTORS_1, 0xFFCD5CAB);
        add(DEF, MobEffects.REGENERATION, EffectorTags.REGENERATION_EFFECTORS_1, 0xFF8F45ED);
        add(DEF, MobEffects.HEALTH_BOOST, EffectorTags.HEALTH_EFFECTORS_1, 0xFFF87D23);
        add(UTI, MobEffects.NIGHT_VISION, EffectorTags.NIGHT_VISION_EFFECTORS, 0xFFC2FF66);
        add(UTI, MobEffects.WATER_BREATHING, EffectorTags.WATER_BREATHING_EFFECTORS, 0xFF98DAC0);
        add(UTI, MobEffects.FIRE_RESISTANCE, EffectorTags.FIRE_RESISTANCE_EFFECTORS, 0xFFFF9900);
    }

    private EffectorGroups() {}

    private static void add(int group, MobEffect effect, TagKey<Item> effectors, int color) {
        Mark mark = new Mark(effect.getDescriptionId(), group, color);
        LINKS.add(new Link(effect, effectors, mark));
        MARKS.put(effect, mark);
        EFFECTS.put(mark, effect);
    }

    public static MobEffect effectOf(Mark mark) {
        return EFFECTS.get(mark);
    }

    /** Works out the HUD for these slots from the synced tags and recipes. */
    public static FoodRowsLayout layout(List<Item> foods, ClientLevel level) {
        EffectorMatch match = EffectorMatch.of(foods, level);
        Set<Mark> linked = new HashSet<>();
        for (Set<Item> effectors : List.of(match.active(), match.blocked())) {
            for (Item effector : effectors) {
                // An effect outside the groups has no column
                if (effector instanceof EffectorItem item && MARKS.containsKey(item.getIconEffect()))
                    linked.add(MARKS.get(item.getIconEffect()));
            }
        }
        return FoodRowsLayout.of(foods.stream().map(EffectorGroups::food).toList(), linked);
    }

    private static Food food(Item item) {
        ItemStack stack = item.getDefaultInstance();
        List<Mark> gives = new ArrayList<>(), blocks = new ArrayList<>();
        for (Link link : LINKS) {
            if (stack.is(link.effectors)) gives.add(link.mark);
            TagKey<Item> blockers = EffectorTags.blockersOf(link.effect);
            if (blockers != null && stack.is(blockers)) blocks.add(link.mark);
        }
        return new Food(gives, blocks);
    }
}
