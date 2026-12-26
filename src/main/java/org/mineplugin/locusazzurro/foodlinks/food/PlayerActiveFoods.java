package org.mineplugin.locusazzurro.foodlinks.food;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.AutoRegisterCapability;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.mineplugin.locusazzurro.foodlinks.capability.PlayerActiveFoodsProvider;
import org.mineplugin.locusazzurro.foodlinks.item.EffectorItem;
import org.mineplugin.locusazzurro.foodlinks.network.ActiveFoodsS2CPacket;
import org.mineplugin.locusazzurro.foodlinks.network.ModPacketHandler;
import org.mineplugin.locusazzurro.foodlinks.recipe.EffectorRecipe;
import org.mineplugin.locusazzurro.foodlinks.registry.RecipeRegistry;

import java.util.*;

@Mod.EventBusSubscriber
@AutoRegisterCapability
public class PlayerActiveFoods {

    private int slotCount;
    private List<ActiveFoodEntry> foods;
    private Set<Item> activeEffects;
    private long lastEffectTick = 0;
    // Game time until which the Slowness combos are blocked (0: not at all)
    private long slownessWardEnd = 0;
    // Whether the ward held at the last effect check, to tell the client when it starts or ends; not saved
    private boolean slownessWarded = false;
    // Damage taken under Nourishment that hasn't yet added up to a whole hunger point; not saved
    private float pendingDamage = 0;
    // Item use events that ate a food, so a placed food that fires one isn't counted twice; not saved
    private int eatEvents = 0;
    public static final int MIN_COUNT = 3;
    public static final int MAX_COUNT = 5;
    // Farmer's Delight's Nourishment; looked up by ID so FoodLinks still runs without Farmer's Delight
    private static final ResourceLocation NOURISHMENT = new ResourceLocation("farmersdelight", "nourishment");
    // Crock Pot's Gnaw's Gift (eat while full); looked up by ID so FoodLinks still runs without Crock Pot
    private static final ResourceLocation GNAWS_GIFT = new ResourceLocation("crockpot", "gnaws_gift");
    // Re-eat cap in multiples of a food's charge value: normally 2x; under Gnaw's Gift the player can overstuff to 2.5x.
    // Charges above 2x are kept after Gnaw's Gift ends and just drain as usual.
    private static final float RECHARGE_CAP = 2.0F;
    private static final float GNAW_RECHARGE_CAP = 2.5F;
    // How long a food in foodlinks:slowness_wards blocks the Slowness combos: 5 minutes
    private static final int SLOWNESS_WARD_DURATION = 5 * 60 * 20;

    public PlayerActiveFoods(){
        slotCount = MIN_COUNT;
        foods = new ArrayList<>(MAX_COUNT);
        activeEffects = new HashSet<>();
    }

    public int getSlotCount(){
        return slotCount;
    }

    public void addSlotCount(){
        this.slotCount = Math.min(MAX_COUNT, ++slotCount);
    }

    public void subSlotCount(){
        this.slotCount = Math.max(MIN_COUNT, --slotCount);
    }

    @SuppressWarnings("ConstantConditions")
    public void addFoodEntry(ItemStack item, Player player){
        if (item.is(EffectorTags.EFFECTOR_SKIP)) return;
        Item addItem = item.getItem();
        // Charge scales with slot count: re-eating each slotted food as it runs out then refills exactly the hunger
        // burned meanwhile (slotCount x nutrition / (slotCount x nutrition) = 1 per hunger point), so the bar has room
        // for a food right when it runs out, whatever the slot count.
        int chargeValue = chargeValue(item, player);
        for (ActiveFoodEntry entry : this.foods){
            if (item.is(entry.getFoodItem())){
                int cap = chargeCap(item, player);
                // Never lower charges already above the cap (overstuffed earlier, Gnaw's Gift since ended)
                entry.setCharges(Math.max(entry.getCharges(), Math.min(entry.getCharges() + chargeValue, cap)));
                return;
            }
        }
        if (foods.size() >= slotCount){
            Collections.sort(foods);
            while (foods.size() >= slotCount){
                foods.remove(0);
            }
        }
        foods.add(new ActiveFoodEntry(addItem, chargeValue));
        tickEffects(player, player.level());
    }

    /** Charges a food gets when first eaten: nutrition x slot count. */
    public int chargeValue(ItemStack item, Player player){
        FoodProperties food = item.getItem().getFoodProperties(item, player);
        return food == null ? 0 : food.getNutrition() * slotCount;
    }

    /** Most charges re-eating can bring this food to right now: 2x its charge value, 2.5x under Gnaw's Gift. */
    public int chargeCap(ItemStack item, Player player){
        return (int) (chargeValue(item, player) * (hasEffect(player, GNAWS_GIFT) ? GNAW_RECHARGE_CAP : RECHARGE_CAP));
    }

    /** Effectors whose combos matched at the last effect check; read-only view. */
    public Set<Item> getActiveEffects(){
        return Collections.unmodifiableSet(activeEffects);
    }

    /** Ticks left in which the Slowness combos are blocked; 0 when they are not. */
    public long getSlownessWardLeft(Level level){
        return Math.max(0, slownessWardEnd - level.getGameTime());
    }

    /** Blocks the Slowness combos for a while and ends the Slowness they already gave. Other Slowness is left alone. */
    private void startSlownessWard(Player player){
        slownessWardEnd = player.level().getGameTime() + SLOWNESS_WARD_DURATION;
        // Effectors give ambient effects; an arrow or a mob doesn't
        MobEffectInstance slowness = player.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (slowness != null && slowness.isAmbient()) player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
    }

    /** The packet that syncs this list to its player. */
    public ActiveFoodsS2CPacket syncPacket(Level level){
        return new ActiveFoodsS2CPacket(foods, getSlownessWardLeft(level) > 0);
    }

    public float getPendingDamage(){
        return pendingDamage;
    }

    public boolean addEffect(Item item, Player player){
        return this.activeEffects.add(item);
    }

    public boolean removeEffect(Item item, Player player){
        return this.activeEffects.remove(item);
    }

    public boolean hasFoodInList(){
        return !foods.isEmpty();
    }

    /** Empties the slots and ends the Slowness ward (death, clear_slots). */
    public void clearFoodList(){
        this.foods.clear();
        this.slownessWardEnd = 0;
    }

    public void clearEffects(){
        this.activeEffects.clear();
    }

    public List<ActiveFoodEntry> getFoods(){
        return foods;
    }

    public void tickCharges(Player player, Level level) {
        tickCharges(player, level, 1);
    }

    public void tickCharges(Player player, Level level, int amount) {
        if (!level.isClientSide()) {
            for (var itr = this.foods.iterator(); itr.hasNext(); ) {
                ActiveFoodEntry entry = itr.next();
                entry.addCharges(-amount);
                if (entry.getCharges() <= 0) {
                    itr.remove();
                }
            }
            ModPacketHandler.sendToPlayer(syncPacket(level), (ServerPlayer) player);
        }
    }

    public void tickEffects(Player player, Level level) {
        if (!level.isClientSide()) {

            ItemStack[] itemStacks = new ItemStack[foods.size()];
            for (int i = 0; i < foods.size(); i++){
                itemStacks[i] = foods.get(i).getFoodItem().getDefaultInstance();
            }

            List<EffectorRecipe> recipes = level.getRecipeManager().getRecipesFor(RecipeRegistry.EFFECTOR.get(), new SimpleContainer(itemStacks), level);
            boolean warded = getSlownessWardLeft(level) > 0;
            Set<Item> newEffectorItems = Set.copyOf(recipes.stream().map(recipe -> recipe.getResultItem(level.registryAccess()).getItem())
                    .filter(item -> !(warded && EffectorItem.givesSlowness(item))).toList());
            if (warded != slownessWarded){
                slownessWarded = warded;
                ModPacketHandler.sendToPlayer(syncPacket(level), (ServerPlayer) player);
            }

            // One message per effect that stops or starts matching, naming the effect (see EffectorItem.getMessage)
            for (Item effect : activeEffects){
                if (!newEffectorItems.contains(effect) && effect instanceof EffectorItem effectorItem)
                    player.sendSystemMessage(effectorItem.getMessage(false));
            }
            for (Item effect : newEffectorItems){
                if (!activeEffects.contains(effect) && effect instanceof EffectorItem effectorItem)
                    player.sendSystemMessage(effectorItem.getMessage(true));
            }

            // Copy into a mutable set: Set.copyOf is immutable, and clearEffects() / addEffect() / removeEffect() modify it
            this.activeEffects = new HashSet<>(newEffectorItems);

            this.activeEffects.forEach(effect -> {
                if (effect instanceof EffectorItem effectorItem) effectorItem.applyEffect(player);
            });
            this.lastEffectTick = level.getGameTime();
        }
    }


    @SubscribeEvent
    public static void onConsumeFood(LivingEntityUseItemEvent.Finish event){
        ItemStack item = event.getItem();
        if (item.isEdible() && event.getEntity() instanceof Player player){
            player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS).ifPresent(cap -> cap.eatEvents++);
            onFoodEaten(item, player);
        }
    }

    /** Adds an eaten food to the player's list, checks effects and syncs. */
    public static void onFoodEaten(ItemStack item, Player player){
        if (!item.isEdible() || item.is(EffectorTags.EFFECTOR_SKIP)) return;
        player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS)
                .ifPresent(cap -> {
                    if (!player.level().isClientSide() && item.is(EffectorTags.SLOWNESS_WARDS)) cap.startSlownessWard(player);
                    cap.addFoodEntry(item, player);
                    cap.tickEffects(player, player.level());
                    if (!player.level().isClientSide())
                        ModPacketHandler.sendToPlayer(cap.syncPacket(player.level()), (ServerPlayer) player);
                });
    }

    /** How many times the player finished eating an item, by event; only for comparing before and after. */
    public static int getEatEvents(Player player){
        return player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS).map(cap -> cap.eatEvents).orElse(0);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event){
        if (event.phase != TickEvent.Phase.END) return;
        Player player = event.player;
        Level level = event.player.level();
        FoodData foodData = player.getFoodData();
        boolean foodChanged = foodData.getLastFoodLevel() > foodData.getFoodLevel();
        player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS).ifPresent(cap -> {
            if (cap.hasFoodInList() && foodChanged){
                cap.tickCharges(player, level);
            }
            if (level.getGameTime() - cap.lastEffectTick >= 200)
                cap.tickEffects(player, level);
        });
    }

    /**
     * Nourishment stops hunger loss, so while it lasts the hunger-based charge tick above never fires,
     * not even in combat. To keep damage costly, damage taken under Nourishment takes hunger directly:
     * 1 hunger point per maxHP/20 of health lost (1 per HP at 20 max HP), and every food loses the same number of
     * charges, keeping the list in step with the hunger bar.
     * Without Nourishment, damage already costs hunger through regen, so nothing extra happens.
     * Runs last so it sees the final damage after armor, absorption and other mods.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerDamaged(LivingDamageEvent event){
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide()) return;
        if (event.getAmount() <= 0) return;
        if (!hasEffect(player, NOURISHMENT)) return;
        player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS).ifPresent(cap -> {
            float damagePerHunger = Math.max(1, player.getMaxHealth() / 20);
            cap.pendingDamage += event.getAmount();
            int hungerLoss = (int) (cap.pendingDamage / damagePerHunger);
            if (hungerLoss <= 0) return;
            cap.pendingDamage -= hungerLoss * damagePerHunger;
            FoodData foodData = player.getFoodData();
            // Like normal hunger loss, an empty bar can't drop further and charges freeze with it
            hungerLoss = Math.min(hungerLoss, foodData.getFoodLevel());
            if (hungerLoss <= 0) return;
            foodData.setFoodLevel(foodData.getFoodLevel() - hungerLoss);
            // Set directly, so the lastFoodLevel check in onPlayerTick doesn't see this drop; tick charges here instead
            if (cap.hasFoodInList()) cap.tickCharges(player, player.level(), hungerLoss);
        });
    }

    public static boolean hasNourishment(Player player){
        return hasEffect(player, NOURISHMENT);
    }

    public static boolean hasGnawsGift(Player player){
        return hasEffect(player, GNAWS_GIFT);
    }

    private static boolean hasEffect(Player player, ResourceLocation effectId){
        MobEffect effect = ForgeRegistries.MOB_EFFECTS.getValue(effectId);
        return effect != null && player.hasEffect(effect);
    }

    @SubscribeEvent
    public static void onPlayerJoinWorld(EntityJoinLevelEvent event){
        if (event.getLevel().isClientSide) return;
        if (event.getEntity() instanceof ServerPlayer player){
            player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS).ifPresent(cap ->{
                ModPacketHandler.sendToPlayer(cap.syncPacket(event.getLevel()), player);
                cap.tickEffects(player, event.getLevel());
            });

        }
    }

    public void copyFrom(PlayerActiveFoods other){
        this.slotCount = other.slotCount;
        this.foods = new ArrayList<>(other.foods);
        this.slownessWardEnd = other.slownessWardEnd;
    }

    public void saveNBT(CompoundTag tag){
        tag.putInt("SlotCount", this.slotCount);
        ListTag listTag = new ListTag();
        for (ActiveFoodEntry food : this.foods){
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString("Food", getItemName(food.getFoodItem()));
            entryTag.putInt("Charges", food.getCharges());
            listTag.add(entryTag);
        }
        tag.put("Foods", listTag);
        ListTag listTag2 = new ListTag();
        for (Item effector : activeEffects){
            StringTag name = StringTag.valueOf(getItemName(effector));
            listTag2.add(name);
        }
        tag.put("Effects", listTag2);
        tag.putLong("SlownessWardEnd", this.slownessWardEnd);
    }

    public void loadNBT(CompoundTag tag){
        this.slotCount = tag.getInt("SlotCount");
        ListTag foods = tag.getList("Foods", 10);
        List<ActiveFoodEntry> foodList = new ArrayList<>();
        for (int i = 0; i < foods.size(); i++){
            CompoundTag foodEntry = foods.getCompound(i);
            foodList.add(new ActiveFoodEntry(parseItem(foodEntry.getString("Food")), foodEntry.getInt("Charges")));
        }
        this.foods = foodList;
        ListTag effectList = tag.getList("Effects", 8);
        Set<Item> effectItems = new HashSet<>();
        for (int j = 0; j < effectList.size(); j++){
            Item item = parseItem(effectList.getString(j));
            effectItems.add(item);
        }
        this.activeEffects = effectItems;
        this.slownessWardEnd = tag.getLong("SlownessWardEnd");
    }

    private String getItemName(Item item){
        return Objects.requireNonNull(ForgeRegistries.ITEMS.getKey(item)).toString();
    }

    private Item parseItem(String name){
        return ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(name));
    }

}
