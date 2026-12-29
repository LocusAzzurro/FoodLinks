package org.mineplugin.locusazzurro.foodlinks.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Objects;
import java.util.function.Consumer;

public class EffectorItem extends Item {

    private static final int DEFAULT_DURATION = 20 * 20; // 20 secs
    private final Consumer<Player> effects;
    // Effect whose mob_effect icon this item borrows as its item texture (see ModItemModelProvider).
    // Effectors are never held by players; they only show up as recipe outputs in recipe viewers, so reusing
    // the effect icon tells the player which effect a recipe activates without drawing new textures.
    private final MobEffect iconEffect;
    // Amplifier of iconEffect, shown as the level in the activation and fade messages
    private final int iconAmplifier;

    public EffectorItem(Consumer<Player> effects, MobEffect iconEffect) {
        this(effects, iconEffect, 0);
    }

    public EffectorItem(Consumer<Player> effects, MobEffect iconEffect, int iconAmplifier) {
        super(new Properties());
        this.effects = effects;
        this.iconEffect = iconEffect;
        this.iconAmplifier = iconAmplifier;
    }

    public void applyEffect(Player player){
        effects.accept(player);
    }

    /** Ends the effect if it came from an effector: those are ambient, unlike one from a mob or an arrow. */
    public void endEffect(Player player){
        MobEffectInstance instance = player.getEffect(iconEffect);
        if (instance != null && instance.isAmbient()) player.removeEffect(iconEffect);
    }

    public MobEffect getIconEffect(){
        return iconEffect;
    }

    /** The level of the effect this item gives, minus one. */
    public int getAmplifier(){
        return iconAmplifier;
    }

    /** The effector of this item's effect in a set that has one per effect (see EffectorMatch), at any level, or null. */
    @Nullable
    public EffectorItem sameEffectIn(Collection<Item> effectors){
        for (Item item : effectors){
            if (item instanceof EffectorItem effector && effector.iconEffect == iconEffect) return effector;
        }
        return null;
    }

    /** The effect's name with its level, in the effect's own color (also used by {@code /foodlinks inspect}). */
    public MutableComponent getEffectName(){
        MutableComponent name = Component.translatable(iconEffect.getDescriptionId());
        // Vanilla style: no numeral for level I. The numerals are the ones of the inventory's effect list, as
        // potion.potency.<amplifier> ends at VI
        if (iconAmplifier > 0) name.append(" ").append(getLevelNumeral());
        return name.withStyle(style -> style.withColor(iconEffect.getColor()).withItalic(false));
    }

    private MutableComponent getLevelNumeral(){
        return Component.translatable("enchantment.level." + (iconAmplifier + 1));
    }

    /**
     * Chat message for when this effector's effect drops to a lower level but goes on, naming both levels ("Strength III → II").
     * The flavor line is {@code foodlinks.message.drop.<namespace>.<path>}, with a generic English fallback.
     */
    public Component getDropMessage(EffectorItem lower){
        ResourceLocation effectId = Objects.requireNonNull(ForgeRegistries.MOB_EFFECTS.getKey(iconEffect));
        // Unlike getEffectName, level I gets its numeral here
        MutableComponent name = getEffectName().append(" → ").append(lower.getLevelNumeral());
        String key = "foodlinks.message.drop." + effectId.getNamespace() + "." + effectId.getPath();
        return Component.translatableWithFallback(key, "[%s] You feel some aura weaken, but it stays with you...", name)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
    }

    /**
     * Chat message for when this effector's combo starts ({@code apply}) or stops matching.
     * The flavor line is looked up per effect, as {@code foodlinks.message.<apply|fade>.<namespace>.<path>}
     * (for example {@code foodlinks.message.apply.minecraft.speed}), so all levels of an effect share one line.
     * Its {@code %s} is the effect name, drawn in the effect's own color (struck through when fading);
     * the line itself is gray italic. Effects without a line of their own fall back to a generic English one.
     */
    public Component getMessage(boolean apply){
        ResourceLocation effectId = Objects.requireNonNull(ForgeRegistries.MOB_EFFECTS.getKey(iconEffect));
        MutableComponent name = getEffectName();
        name.withStyle(style -> style.withStrikethrough(!apply));

        String key = "foodlinks.message." + (apply ? "apply." : "fade.") + effectId.getNamespace() + "." + effectId.getPath();
        String fallback = apply ? "[%s] You feel energized by some aura..." : "[%s] You feel some aura fading...";
        return Component.translatableWithFallback(key, fallback, name).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
    }

    /** Chat message for when a food in the list starts to hold this effector's matching combo back. */
    public Component getBlockedMessage(){
        MutableComponent name = getEffectName();
        name.withStyle(style -> style.withStrikethrough(true));
        return Component.translatable("foodlinks.message.blocked", name).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
    }

    public static EffectorItem withEffect(MobEffect effect, int amplifier){
        return new EffectorItem(player -> player.addEffect(new MobEffectInstance(effect, DEFAULT_DURATION, amplifier, true, true)), effect, amplifier);
    }

    // The first effect doubles as the icon when several effects are applied at once.
    public static EffectorItem withEffects(MobEffect... effects){
        return new EffectorItem(player -> {
            for (MobEffect effect : effects){
                player.addEffect(new MobEffectInstance(effect, DEFAULT_DURATION, 0, true, true));
            }
        }, effects[0]);
    }

}
