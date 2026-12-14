package org.mineplugin.locusazzurro.foodlinks.item;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import java.util.function.Consumer;

public class EffectorItem extends Item {

    private static final int DEFAULT_DURATION = 20 * 20; // 20 secs
    private final Consumer<Player> effects;
    // Effect whose mob_effect icon this item borrows as its item texture (see ModItemModelProvider).
    // Effectors are never held by players; they only show up as recipe outputs in recipe viewers, so reusing
    // the effect icon tells the player which effect a recipe activates without drawing new textures.
    private final MobEffect iconEffect;

    public EffectorItem(Consumer<Player> effects, MobEffect iconEffect) {
        super(new Properties());
        this.effects = effects;
        this.iconEffect = iconEffect;
    }

    public void applyEffect(Player player){
        effects.accept(player);
    }

    public MobEffect getIconEffect(){
        return iconEffect;
    }

    public static EffectorItem withEffect(MobEffect effect, int amplifier){
        return new EffectorItem(player -> player.addEffect(new MobEffectInstance(effect, DEFAULT_DURATION, amplifier, true, true)), effect);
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
