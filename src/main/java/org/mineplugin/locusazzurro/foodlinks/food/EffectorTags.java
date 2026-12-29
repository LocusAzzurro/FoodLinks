package org.mineplugin.locusazzurro.foodlinks.food;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import org.mineplugin.locusazzurro.foodlinks.FoodLinks;

import javax.annotation.Nullable;
import java.util.Map;

@SuppressWarnings("unused")
public class EffectorTags {

    public static final TagKey<Item> EFFECTOR_SKIP = createTag("effector_skip");

    // AGI
    public static final TagKey<Item> SPEED_EFFECTORS = createTag("speed_effectors");
    public static final TagKey<Item> JUMP_EFFECTORS = createTag("jump_effectors");
    public static final TagKey<Item> SLOWNESS_EFFECTORS = createTag("slowness_effectors");

    // STR
    public static final TagKey<Item> STRENGTH_EFFECTORS_1 = createTag("strength_effectors_1");
    public static final TagKey<Item> STRENGTH_EFFECTORS_2 = createTag("strength_effectors_2");
    public static final TagKey<Item> STRENGTH_EFFECTORS_3 = createTag("strength_effectors_3");
    public static final TagKey<Item> STRENGTH_EFFECTORS_4 = createTag("strength_effectors_4");
    public static final TagKey<Item> STRENGTH_EFFECTORS_5 = createTag("strength_effectors_5");
    public static final TagKey<Item> STRENGTH_EFFECTORS_6 = createTag("strength_effectors_6");
    public static final TagKey<Item> STRENGTH_EFFECTORS_7 = createTag("strength_effectors_7");
    public static final TagKey<Item> STRENGTH_EFFECTORS_8 = createTag("strength_effectors_8");
    public static final TagKey<Item> WEAKNESS_EFFECTORS_1 = createTag("weakness_effectors_1");
    public static final TagKey<Item> WEAKNESS_EFFECTORS_2 = createTag("weakness_effectors_2");
    public static final TagKey<Item> HASTE_EFFECTORS_1 = createTag("haste_effectors_1");
    public static final TagKey<Item> HASTE_EFFECTORS_2 = createTag("haste_effectors_2");
    public static final TagKey<Item> HASTE_EFFECTORS_3 = createTag("haste_effectors_3");
    public static final TagKey<Item> FATIGUE_EFFECTORS_1 = createTag("fatigue_effectors_1");
    public static final TagKey<Item> FATIGUE_EFFECTORS_2 = createTag("fatigue_effectors_2");

    // DEF
    public static final TagKey<Item> RESISTANCE_EFFECTORS_1 = createTag("resistance_effectors_1");
    public static final TagKey<Item> RESISTANCE_EFFECTORS_2 = createTag("resistance_effectors_2");
    public static final TagKey<Item> REGENERATION_EFFECTORS_1 = createTag("regeneration_effectors_1");
    public static final TagKey<Item> REGENERATION_EFFECTORS_2 = createTag("regeneration_effectors_2");
    public static final TagKey<Item> REGENERATION_EFFECTORS_3 = createTag("regeneration_effectors_3");
    public static final TagKey<Item> HEALTH_EFFECTORS_1 = createTag("health_effectors_1");
    public static final TagKey<Item> HEALTH_EFFECTORS_2 = createTag("health_effectors_2");
    public static final TagKey<Item> HEALTH_EFFECTORS_3 = createTag("health_effectors_3");
    public static final TagKey<Item> HEALTH_EFFECTORS_4 = createTag("health_effectors_4");
    public static final TagKey<Item> HEALTH_EFFECTORS_5 = createTag("health_effectors_5");
    public static final TagKey<Item> HEALTH_EFFECTORS_6 = createTag("health_effectors_6");
    public static final TagKey<Item> HEALTH_EFFECTORS_7 = createTag("health_effectors_7");
    public static final TagKey<Item> HEALTH_EFFECTORS_8 = createTag("health_effectors_8");

    // UTI
    public static final TagKey<Item> NIGHT_VISION_EFFECTORS = createTag("night_vision_effectors");
    public static final TagKey<Item> WATER_BREATHING_EFFECTORS = createTag("water_breathing_effectors");
    public static final TagKey<Item> FIRE_RESISTANCE_EFFECTORS = createTag("fire_resistance_effectors");

    // Foods that block an effect, at every level, while they sit in a slot
    private static final Map<MobEffect, TagKey<Item>> BLOCKERS = Map.ofEntries(
            Map.entry(MobEffects.MOVEMENT_SPEED, createTag("speed_blockers")),
            Map.entry(MobEffects.JUMP, createTag("jump_blockers")),
            Map.entry(MobEffects.MOVEMENT_SLOWDOWN, createTag("slowness_blockers")),
            Map.entry(MobEffects.DAMAGE_BOOST, createTag("strength_blockers")),
            Map.entry(MobEffects.WEAKNESS, createTag("weakness_blockers")),
            Map.entry(MobEffects.DIG_SPEED, createTag("haste_blockers")),
            Map.entry(MobEffects.DIG_SLOWDOWN, createTag("fatigue_blockers")),
            Map.entry(MobEffects.DAMAGE_RESISTANCE, createTag("resistance_blockers")),
            Map.entry(MobEffects.REGENERATION, createTag("regeneration_blockers")),
            Map.entry(MobEffects.HEALTH_BOOST, createTag("health_blockers")),
            Map.entry(MobEffects.NIGHT_VISION, createTag("night_vision_blockers")),
            Map.entry(MobEffects.WATER_BREATHING, createTag("water_breathing_blockers")),
            Map.entry(MobEffects.FIRE_RESISTANCE, createTag("fire_resistance_blockers"))
    );

    /** The tag of foods that block this effect, or null for an effect without one. */
    @Nullable
    public static TagKey<Item> blockersOf(MobEffect effect){
        return BLOCKERS.get(effect);
    }

    private static TagKey<Item> createTag(String path){
        return ItemTags.create(new ResourceLocation(FoodLinks.MODID, path));
    }

}
