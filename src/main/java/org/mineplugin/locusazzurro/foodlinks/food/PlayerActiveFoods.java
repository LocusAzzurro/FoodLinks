package org.mineplugin.locusazzurro.foodlinks.food;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.effect.MobEffect;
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

import java.util.*;

@Mod.EventBusSubscriber
@AutoRegisterCapability
public class PlayerActiveFoods {

    private int slotCount;
    private List<ActiveFoodEntry> foods;
    private Set<Item> activeEffects;
    // Effectors whose combos match but are held back by a blocker food
    private Set<Item> blockedEffects;
    private long lastEffectTick = 0;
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

    public PlayerActiveFoods(){
        slotCount = MIN_COUNT;
        foods = new ArrayList<>(MAX_COUNT);
        activeEffects = new HashSet<>();
        blockedEffects = new HashSet<>();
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

    /**
     * The slot always holds the whole food; a slice or bite adds its share of the whole's charges.
     * @param nutrition what this meal restored, for a bite of a placed dish whose item is the whole dish
     */
    @SuppressWarnings("ConstantConditions")
    public void addFoodEntry(ItemStack item, Player player, int nutrition){
        if (item.is(EffectorTags.EFFECTOR_SKIP)) return;
        Item addItem = WholeFoods.wholeOf(item.getItem());
        // Charge scales with slot count: re-eating each slotted food as it runs out then refills exactly the hunger
        // burned meanwhile (slotCount x nutrition / (slotCount x nutrition) = 1 per hunger point), so the bar has room
        // for a food right when it runs out, whatever the slot count.
        int chargeValue = (int) Math.min(chargeValue(item, player), (long) nutrition * slotCount);
        int slot = -1;
        int charges = 0;
        for (int i = foods.size() - 1; i >= 0; i--){
            ActiveFoodEntry entry = foods.get(i);
            if (WholeFoods.wholeOf(entry.getFoodItem()) != addItem) continue;
            charges = Math.max(charges, entry.getCharges());
            // A slice, or more than one entry, only in lists saved before the whole food took the slot
            if (slot >= 0) foods.remove(slot);
            slot = i;
        }
        if (slot >= 0){
            int cap = chargeCap(addItem, player);
            // Never lower charges already above the cap (overstuffed earlier, Gnaw's Gift since ended)
            foods.set(slot, new ActiveFoodEntry(addItem, Math.max(charges, Math.min(charges + chargeValue, cap))));
            return;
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

    /** Charges eating this item adds: nutrition x slot count. */
    public int chargeValue(ItemStack item, Player player){
        FoodProperties food = item.getItem().getFoodProperties(item, player);
        return food == null ? 0 : food.getNutrition() * slotCount;
    }

    /** Charges of a slotted food eaten whole: the length of its bar. */
    public int fullCharge(Item food, Player player){
        return WholeFoods.fullNutrition(food, player) * slotCount;
    }

    /** Most charges eating can bring a slotted food to right now: 2x its full charge, 2.5x under Gnaw's Gift. */
    public int chargeCap(Item food, Player player){
        return (int) (fullCharge(food, player) * (hasEffect(player, GNAWS_GIFT) ? GNAW_RECHARGE_CAP : RECHARGE_CAP));
    }

    /** Effectors whose combos matched at the last effect check; read-only view. */
    public Set<Item> getActiveEffects(){
        return Collections.unmodifiableSet(activeEffects);
    }

    /** Effectors whose combos matched at the last effect check but were blocked by a food; read-only view. */
    public Set<Item> getBlockedEffects(){
        return Collections.unmodifiableSet(blockedEffects);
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

    public void clearFoodList(){
        this.foods.clear();
    }

    public void clearEffects(){
        this.activeEffects.clear();
        this.blockedEffects.clear();
    }

    public List<ActiveFoodEntry> getFoods(){
        return foods;
    }

    /** Sends the list to the player's client, with the full charge of each food for its bar. */
    public void sync(ServerPlayer player){
        for (ActiveFoodEntry entry : foods) entry.setFullCharge(fullCharge(entry.getFoodItem(), player));
        ModPacketHandler.sendToPlayer(new ActiveFoodsS2CPacket(foods), player);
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
            sync((ServerPlayer) player);
        }
    }

    public void tickEffects(Player player, Level level) {
        if (!level.isClientSide()) {

            EffectorMatch match = EffectorMatch.of(foods.stream().map(ActiveFoodEntry::getFoodItem).toList(), level);

            // Vanilla takes Health Boost's modifier off and puts it back on every refresh or level change, which cuts
            // health down to the max without the boost; given back below
            float health = player.getHealth();

            // One message per effect that stops, gets blocked or starts, naming the effect (see EffectorItem.getMessage).
            // A higher level counts as a start; a lower one has its own message, naming both levels
            for (Item effect : activeEffects){
                if (!(effect instanceof EffectorItem effectorItem) || effectorItem.sameEffectIn(match.blocked()) != null) continue;
                EffectorItem now = effectorItem.sameEffectIn(match.active());
                if (now != null && now.getAmplifier() >= effectorItem.getAmplifier()) continue;
                player.sendSystemMessage(now == null ? effectorItem.getMessage(false) : effectorItem.getDropMessage(now));
                // The lower level takes over at once instead of waiting behind the higher one
                if (now != null) effectorItem.endEffect(player);
            }
            for (Item effect : match.blocked()){
                if (!(effect instanceof EffectorItem effectorItem)) continue;
                if (effectorItem.sameEffectIn(blockedEffects) == null) player.sendSystemMessage(effectorItem.getBlockedMessage());
                // A blocked effect ends at once instead of running out
                if (effectorItem.sameEffectIn(activeEffects) != null) effectorItem.endEffect(player);
            }
            for (Item effect : match.active()){
                if (!(effect instanceof EffectorItem effectorItem)) continue;
                EffectorItem before = effectorItem.sameEffectIn(activeEffects);
                if (before == null || before.getAmplifier() < effectorItem.getAmplifier())
                    player.sendSystemMessage(effectorItem.getMessage(true));
            }

            this.activeEffects = match.active();
            this.blockedEffects = match.blocked();

            this.activeEffects.forEach(effect -> {
                if (effect instanceof EffectorItem effectorItem) effectorItem.applyEffect(player);
            });
            // setHealth stops at the current max, so a lower or ended boost still takes its share
            if (player.getHealth() < health) player.setHealth(health);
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
        onFoodEaten(item, player, Integer.MAX_VALUE);
    }

    /** @param nutrition what this meal restored, if less than the item's own nutrition: one bite of a placed dish */
    public static void onFoodEaten(ItemStack item, Player player, int nutrition){
        if (!item.isEdible() || item.is(EffectorTags.EFFECTOR_SKIP)) return;
        player.getCapability(PlayerActiveFoodsProvider.PLAYER_ACTIVE_FOODS)
                .ifPresent(cap -> {
                    cap.addFoodEntry(item, player, nutrition);
                    cap.tickEffects(player, player.level());
                    if (!player.level().isClientSide())
                        cap.sync((ServerPlayer) player);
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
                cap.sync(player);
                cap.tickEffects(player, event.getLevel());
            });

        }
    }

    public void copyFrom(PlayerActiveFoods other){
        this.slotCount = other.slotCount;
        this.foods = new ArrayList<>(other.foods);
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
        tag.put("Effects", saveItems(activeEffects));
        tag.put("BlockedEffects", saveItems(blockedEffects));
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
        this.activeEffects = loadItems(tag.getList("Effects", 8));
        this.blockedEffects = loadItems(tag.getList("BlockedEffects", 8));
    }

    private ListTag saveItems(Set<Item> items){
        ListTag list = new ListTag();
        for (Item item : items) list.add(StringTag.valueOf(getItemName(item)));
        return list;
    }

    private Set<Item> loadItems(ListTag list){
        Set<Item> items = new HashSet<>();
        for (int i = 0; i < list.size(); i++) items.add(parseItem(list.getString(i)));
        return items;
    }

    private String getItemName(Item item){
        return Objects.requireNonNull(ForgeRegistries.ITEMS.getKey(item)).toString();
    }

    private Item parseItem(String name){
        return ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(name));
    }

}
