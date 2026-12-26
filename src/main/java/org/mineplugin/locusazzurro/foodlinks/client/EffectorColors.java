package org.mineplugin.locusazzurro.foodlinks.client;

import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.mineplugin.locusazzurro.foodlinks.food.EffectorTags;

import java.util.List;

/** The four HUD bars of a food, one per effect group. */
public record EffectorColors(Bar agi, Bar str, Bar def, Bar uti) {

    /** A bar in the color of the effect the food gives, or blocks. Color 0: neither. */
    public record Bar(int color, boolean blocks) {}

    private record Link(TagKey<Item> effectors, MobEffect effect, int color) {}

    private static final List<Link> AGI = List.of(
            new Link(EffectorTags.SPEED_EFFECTORS, MobEffects.MOVEMENT_SPEED, 0xFF33EBFF),
            new Link(EffectorTags.JUMP_EFFECTORS, MobEffects.JUMP, 0xFFFDFF84),
            new Link(EffectorTags.SLOWNESS_EFFECTORS, MobEffects.MOVEMENT_SLOWDOWN, 0xFF8BAFE0));

    private static final List<Link> STR = List.of(
            new Link(EffectorTags.STRENGTH_EFFECTORS_1, MobEffects.DAMAGE_BOOST, 0xFFFFD700),
            new Link(EffectorTags.WEAKNESS_EFFECTORS_1, MobEffects.WEAKNESS, 0xFF484D48),
            new Link(EffectorTags.HASTE_EFFECTORS_1, MobEffects.DIG_SPEED, 0xFFD9C043),
            new Link(EffectorTags.FATIGUE_EFFECTORS_1, MobEffects.DIG_SLOWDOWN, 0xFF4A4217));

    private static final List<Link> DEF = List.of(
            new Link(EffectorTags.RESISTANCE_EFFECTORS_1, MobEffects.DAMAGE_RESISTANCE, 0xFFCD5CAB),
            new Link(EffectorTags.REGENERATION_EFFECTORS_1, MobEffects.REGENERATION, 0xFF8f45ed),
            new Link(EffectorTags.HEALTH_EFFECTORS_1, MobEffects.HEALTH_BOOST, 0xFFF87D23));

    private static final List<Link> UTI = List.of(
            new Link(EffectorTags.NIGHT_VISION_EFFECTORS, MobEffects.NIGHT_VISION, 0xFFC2FF66),
            new Link(EffectorTags.WATER_BREATHING_EFFECTORS, MobEffects.WATER_BREATHING, 0xFF98DAC0),
            new Link(EffectorTags.FIRE_RESISTANCE_EFFECTORS, MobEffects.FIRE_RESISTANCE, 0xFFFF9900));

    public static EffectorColors itemColors(ItemStack item){
        return new EffectorColors(bar(item, AGI), bar(item, STR), bar(item, DEF), bar(item, UTI));
    }

    // The last match in the list wins, and an effect the food gives goes before one it blocks
    private static Bar bar(ItemStack item, List<Link> links){
        int gives = 0, blocks = 0;
        for (Link link : links){
            if (item.is(link.effectors)) gives = link.color;
            TagKey<Item> blockers = EffectorTags.blockersOf(link.effect);
            if (blockers != null && item.is(blockers)) blocks = link.color;
        }
        return gives != 0 ? new Bar(gives, false) : new Bar(blocks, blocks != 0);
    }
}
