package org.mineplugin.locusazzurro.foodlinks.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.mineplugin.locusazzurro.foodlinks.FoodLinks;
import org.mineplugin.locusazzurro.foodlinks.capability.PlayerActiveFoodsProvider;
import org.mineplugin.locusazzurro.foodlinks.food.ActiveFoodEntry;
import org.mineplugin.locusazzurro.foodlinks.food.PlayerActiveFoods;
import org.mineplugin.locusazzurro.foodlinks.item.EffectorItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Debug command: {@code /foodlinks inspect [player]} (permission level 2) prints a player's food slots with their
 * charges and current cap, the effects their combos triggered at the last effect check, and the Nourishment /
 * Gnaw's Gift state. Output is plain English: it is a dev tool, not player-facing text.
 */
@Mod.EventBusSubscriber(modid = FoodLinks.MODID)
public class FoodLinksCommand {

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("foodlinks")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("inspect")
                        .executes(ctx -> inspect(ctx.getSource(), ctx.getSource().getPlayerOrException()))
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> inspect(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"))))));
    }

    private static int inspect(CommandSourceStack source, ServerPlayer player) throws CommandSyntaxException {
        PlayerActiveFoods cap = player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS).orElse(null);
        if (cap == null) {
            source.sendFailure(Component.literal("No FoodLinks data on " + player.getScoreboardName()));
            return 0;
        }
        List<Component> lines = new ArrayList<>();

        List<ActiveFoodEntry> foods = new ArrayList<>(cap.getFoods());
        foods.sort(Comparator.comparingInt(ActiveFoodEntry::getCharges).reversed());
        lines.add(Component.literal("[FoodLinks] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(player.getScoreboardName() + ": " + foods.size() + "/" + cap.getSlotCount() + " slots")
                        .withStyle(ChatFormatting.WHITE)));

        if (foods.isEmpty()) lines.add(Component.literal("  (no foods)").withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < foods.size(); i++) {
            ActiveFoodEntry entry = foods.get(i);
            ItemStack stack = entry.getFoodItem().getDefaultInstance();
            int value = cap.fullCharge(entry.getFoodItem(), player);
            int max = cap.chargeCap(entry.getFoodItem(), player);
            MutableComponent line = Component.literal("  " + (i + 1) + ". ").withStyle(ChatFormatting.GRAY)
                    .append(stack.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("  " + entry.getCharges()).withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" / " + max + " (base " + value + ")").withStyle(ChatFormatting.GRAY));
            // Above the normal 2x cap: overstuffed under Gnaw's Gift
            if (entry.getCharges() > value * 2)
                line.append(Component.literal("  overstuffed").withStyle(ChatFormatting.LIGHT_PURPLE));
            lines.add(line);
        }

        lines.add(effectLine("  Effects: ", cap.getActiveEffects()));
        if (!cap.getBlockedEffects().isEmpty()) lines.add(effectLine("  Blocked: ", cap.getBlockedEffects()));

        FoodData food = player.getFoodData();
        lines.add(Component.literal(String.format("  Hunger %d, saturation %.1f | Nourishment: %s (pending damage %.2f) | Gnaw's Gift: %s",
                food.getFoodLevel(), food.getSaturationLevel(),
                PlayerActiveFoods.hasNourishment(player) ? "yes" : "no", cap.getPendingDamage(),
                PlayerActiveFoods.hasGnawsGift(player) ? "yes" : "no")).withStyle(ChatFormatting.GRAY));

        for (Component line : lines) source.sendSuccess(() -> line, false);
        return foods.size();
    }

    private static Component effectLine(String label, Set<Item> effectors) {
        MutableComponent line = Component.literal(label).withStyle(ChatFormatting.GRAY);
        boolean any = false;
        for (Item item : effectors) {
            if (!(item instanceof EffectorItem effector)) continue;
            if (any) line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            line.append(effector.getEffectName());
            any = true;
        }
        if (!any) line.append(Component.literal("none").withStyle(ChatFormatting.WHITE));
        return line;
    }
}
