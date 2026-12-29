# FoodLinks

FoodLinks is a Minecraft 1.20.1 Forge mod that grants status effects based on the combination of foods a player has eaten recently. It was written for the **MC Meshi** modpack, where it replaces potion brewing as the source of status effects, but it runs on its own and all of its food-to-effect links are data-driven through item tags and recipes.

- Mod ID: `foodlinks`
- Version: 0.30
- Minecraft 1.20.1, Forge 47.3.0 or newer

## How it works

### Active food slots

Each player has a short list of **active foods**, shown at the bottom-left of the HUD. Every time the player finishes eating an edible item, it enters the list:

- The list holds **3 slots** for now. The code supports 3 to 5 and stores the count per player; ways to unlock more slots are still in development, so every player currently has 3.
- Each entry has a number of **charges**: `nutrition × slot count` (so `nutrition × 3`).
- Eating from a **placed block** (cake, pie, feast) counts as eating its slice or serving. If the item is the whole dish, each bite adds only the charges for what it restored. Blocks that only give the player plain hunger values need a `<block id>=<item id>` entry in the config of [SOL Carrot Cake Counter](https://github.com/LocusAzzurro/SOL-Carrot-Cake-Counter) (optional), which both mods share.
- Eating a food that is already in the list does not take a new slot. It adds the same amount again, capped at twice the base value (`2 × nutrition × slot count`). While the player has Crock Pot's **Gnaw's Gift** (eat while full), the cap rises to `2.5 ×`: a glutton can overstuff a food before a trip. The extra charges stay after Gnaw's Gift ends and drain as usual.
- A dish **whole and in slices** is one food (see [below](#make-a-whole-and-its-slices-one-food)). The slot always shows the whole dish, and a slice adds its share: a quarter of a pie fills a quarter of the bar, and a whole pie after that brings it to one and a quarter. The cap is twice the whole dish.
- Eating a new food when the list is full removes the entry with the fewest charges.
- Foods in the `foodlinks:effector_skip` item tag are ignored entirely.

### Charges drain with hunger

On every tick in which the player's hunger bar drops, each entry loses one charge. An entry that reaches 0 charges leaves the list. Because charges are `nutrition × slot count`, a food runs out after roughly the hunger it restores times the number of slots, so a player who re-eats each food as it runs out keeps the hunger bar and the list in step.

The list survives dimension changes and logging out. It is cleared on death.

### Effects come from combinations

Every 10 seconds (200 ticks), and right after the player eats, the mod checks the active foods against all recipes of type `foodlinks:effector`. Each matching recipe gives one **effector**, and each effector applies its status effect for 20 seconds (ambient, with particles). Since the check repeats every 10 seconds, an effect stays up for as long as its combination is in the list, and wears off within 20 seconds after the combination breaks.

A recipe matches when every one of its ingredients is matched by a different active food. Slots the recipe does not mention can hold anything. Because each food occupies only one slot, a recipe that lists the same tag three times needs three **different** foods from that tag.

When combinations for several levels of one effect match, only the highest level counts. Moving to another level is one change: a rise shows the new level's start message, a drop shows a message naming both levels, for example *"[Strength III → II] The fire in your arms dims, but the embers stay warm."*, and the lower level takes over at once. The end message only appears when the effect really stops. Refreshing or changing Health Boost keeps the player's current health, up to the new maximum.

When an effect starts or stops, the player gets a chat message naming the effect (in the effect's color, struck through when it fades) with a flavor line, for example *"[Speed] Your stride lightens; the road ahead seems shorter."* Flavor lines are translatable per effect (see [Translations](#translations)).

### Activation ring

When a combination starts, a narrow, pixelated ward of light in the effect's color rises around the player from the feet to the head and fades within 1.5 seconds. Harmful effects sink from head to feet instead. It plays once per activation or rise in level, not on the 10-second refresh or a drop to a lower level, and in first person it stops below eye level, under the crosshair.

A soft swell (vanilla's enchanting sound, quiet and pitched up, or down for harmful effects) plays with each ward, on the Players volume slider. A resource pack can change it through `assets/foodlinks/sounds.json` (`ward.rise`, `ward.sink`).

The ring and its sound are client-side: the client works it out from the food list it already receives, so nothing extra is sent and only the player themself sees and hears it. Logging in with a combination already active shows no ring, and neither does restoring one within 10 seconds of it breaking.

### Built-in effectors

The mod ships 37 effector recipes. Each one needs the listed number of foods from its tag:

| Group | Effect | Recipe | Foods needed | Tag |
| --- | --- | --- | --- | --- |
| AGI | Speed I / II | `effector_speed_1` / `_2` | 2 / 4 | `foodlinks:speed_effectors` |
| AGI | Jump Boost I / II | `effector_jump_1` / `_2` | 2 / 4 | `foodlinks:jump_effectors` |
| AGI | Slowness I / II | `effector_slowness_1` / `_2` | 2 / 4 | `foodlinks:slowness_effectors` |
| STR | Strength I to VIII | `effector_strength_1` to `_8` | 3 each | `foodlinks:strength_effectors_1` to `_8` |
| STR | Weakness I / II | `effector_weakness_1` / `_2` | 3 / 3 | `foodlinks:weakness_effectors_1` / `_2` |
| STR | Haste I to III | `effector_haste_1` to `_3` | 3 each | `foodlinks:haste_effectors_1` to `_3` |
| STR | Mining Fatigue I / II | `effector_fatigue_1` / `_2` | 3 / 3 | `foodlinks:fatigue_effectors_1` / `_2` |
| DEF | Resistance I / II | `effector_resistance_1` / `_2` | 3 / 3 | `foodlinks:resistance_effectors_1` / `_2` |
| DEF | Regeneration I to III | `effector_regeneration_1` to `_3` | 3 each | `foodlinks:regeneration_effectors_1` to `_3` |
| DEF | Health Boost I to VIII | `effector_health_1` to `_8` | 3 each | `foodlinks:health_effectors_1` to `_8` |
| UTI | Night Vision | `effector_night_vision` | 3 | `foodlinks:night_vision_effectors` |
| UTI | Water Breathing | `effector_water_breathing` | 3 | `foodlinks:water_breathing_effectors` |
| UTI | Fire Resistance | `effector_fire_resistance` | 3 | `foodlinks:fire_resistance_effectors` |

Out of the box the tags are empty, except `foodlinks:speed_effectors`, which contains `minecraft:melon_slice`. A modpack is expected to fill them (see [For pack makers](#for-pack-makers)).

The four groups (AGI, STR, DEF, UTI) are the four gem columns of the HUD.

### Reading the HUD

Each food sits on a wooden board at the bottom-left, with one gem column per group (AGI, STR, DEF, UTI, always in this order):

- **Gem:** the food gives an effect of that group, in the effect's color (all levels look the same). A faint ring means nothing in that group.
- **Line:** the gems of a complete combination are joined, and the effect's icon appears above the column. If another gem is in between, the line runs beside the column.
- **Ring with a red slash:** the food blocks that effect (see [Blockers](#blockers)). Gems of a blocked effect are dimmed; if its combination is complete, the line has a red cut and the icon is slashed.
- **Two gems in one column:** the food has two effects of that group, or gives one and blocks another (the blocker is on top). Two is the most that is shown.
- **Bar under the food:** its charge. Full means one whole dish; a pale part shows what eating more added on top.

All of this is worked out on the client from the food list it already receives, and only when the foods change.

### Blockers

A food can also block an effect. While a food from an effect's blocker tag (for example `foodlinks:speed_blockers`) sits in a slot, no combination gives that effect, at any level. The block lasts exactly as long as the food keeps its slot:

- When a matching combination becomes blocked, the player gets one chat message (*"[Speed] Something you ate holds it back."*), and an effect the combination already gave ends at once. Effects from anything else (a mob, an arrow) are not touched.
- When the blocker leaves its slot and the combination still matches, the effect starts as usual.

A blocker takes a slot like any food and can be an effector for other effects as well. The blocker tags are empty out of the box.

### Nourishment costs hunger when you take damage

Farmer's Delight's **Nourishment** effect stops hunger from dropping, which would also freeze the charges. While a player has Nourishment, damage takes hunger directly instead: **1 hunger point per `max(1, maxHP / 20)` damage** (1 per HP at 20 max HP), using the final damage after armor and other mods. Smaller hits add up until they reach a whole point. Every active food loses the same number of charges. An empty hunger bar cannot drop further.

This only applies when Farmer's Delight is installed; the effect is looked up by ID (`farmersdelight:nourishment`), so FoodLinks has no hard dependency on it.

### Nourishment, Gnaw's Gift and Comfort with AsteorBar

Farmer's Delight shows Nourishment with gold hunger shanks and Comfort with frosty hearts, and Crock Pot has its own overlay for Gnaw's Gift, all drawn over the vanilla bars. AsteorBar cancels the vanilla bars, so none of them appears. When AsteorBar is installed, two client-only mixins restore them in AsteorBar's style:

- **Nourishment:** the food bar turns amber gold (`0xFFF0A020`) while the player has Nourishment. The Hunger effect's color still takes priority.
- **Gnaw's Gift** (Crock Pot): the food bar turns rose crimson (`0xFFC8506E`). Gnaw's Gift wins over Nourishment when both are active.
- **Comfort:** a pale frost shimmer scrolls across the health bar (2 px per tick, one glint per 90 px), like AsteorBar's pink Regeneration sweep. It shows under the same condition as Farmer's Delight's own overlay: Comfort, saturation 0, hurt, and no Regeneration.

The mixins are skipped when AsteorBar is absent, and they fail soft (`require = 0`) if a later AsteorBar version changes the methods.

### Natural regeneration scales with max HP

A mixin into vanilla `FoodData.tick` multiplies the two natural healing calls (saturation regeneration when the hunger bar is full, and slow regeneration at 18 hunger or more) by `maxHP / 20` when max HP is above 20. A player with 40 max HP heals 2 HP per regen tick instead of 1, so a larger health pool refills in the same time. The exhaustion each heal costs is unchanged. Other healing (the Regeneration effect, instant health, and so on) is not affected.

### Brewing is disabled

FoodLinks cancels every brewing stand brew and turns the potions in the stand into Mundane Potions, so status effects come from food instead.

### Debug items and command

Neither item is in a creative tab; get them with `/give` or a recipe viewer.

- `foodlinks:clear_slots` (barrier icon): right-click to clear your active foods and effects.
- `foodlinks:wildcard` (structure void icon): an ingredient placeholder that matches any slot in an effector recipe.

Debug command: `/foodlinks inspect [player]` (operators, permission level 2) lists the player's foods by charges as `charges / cap (base value)`, marks overstuffed slots, and shows the effects their combos triggered at the last check (every 10 seconds and on eating) and the ones a food blocked, hunger and saturation, Nourishment with its pending damage, and Gnaw's Gift.

The `foodlinks:effector_*` items are recipe outputs only. They use the effect's own icon so recipe viewers show which effect a combination activates.

## Configuration

FoodLinks has no config file. Everything a pack can change is data: the item tags and effector recipes below, and the translation keys.

## For pack makers

All of this is plain datapack content, so it works from a datapack, KubeJS's `data/` folder, or any other datapack loader.

### Give a food an effect

Add it to the matching tag, for example `data/foodlinks/tags/items/haste_effectors_1.json`:

```json
{
  "replace": false,
  "values": [
    "farmersdelight:beef_stew",
    "#c:cooked_meats"
  ]
}
```

For effects with numbered tags, nest each level in the one below (`haste_effectors_1` contains `#foodlinks:haste_effectors_2`, and so on), so that a food of a higher level also counts for the lower ones. The HUD reads the `_1` tags, so a food that is not in them, directly or nested, shows no gem.

### Exclude a food

Foods in `foodlinks:effector_skip` never enter the active list, so eating them neither takes a slot nor changes effects.

### Make a whole and its slices one food

Add one file per food under `data/foodlinks/same_food/`, with any file name, for example `same_food/apple_pie.json`:

```json
{
  "whole": "farmersdelight:apple_pie",
  "pieces": {
    "farmersdelight:apple_pie_slice": 4
  }
}
```

The number is how many of that piece make a whole. A piece adds charges for its own nutrition. The bar's length is the nutrition of the whole; if the whole can't be eaten directly, such as a pie, it is that of all its pieces (the first one listed). The slot holds the whole, so **the effect tags of the whole count**, not those of the slice.

### Make a food block an effect

Add it to the effect's blocker tag: `foodlinks:<effect>_blockers`, where `<effect>` is `speed`, `jump`, `slowness`, `strength`, `weakness`, `haste`, `fatigue`, `resistance`, `regeneration`, `health`, `night_vision`, `water_breathing` or `fire_resistance`. There is one tag for all levels of an effect.

### Write or replace an effector recipe

Recipes live in `data/<namespace>/recipes/` and use type `foodlinks:effector`. `items` takes 1 to 5 ingredients (vanilla ingredient syntax: `item` or `tag`), and `result` must be an effector item:

```json
{
  "type": "foodlinks:effector",
  "items": [
    { "tag": "foodlinks:haste_effectors_1" },
    { "tag": "foodlinks:haste_effectors_1" },
    { "item": "minecraft:golden_carrot" }
  ],
  "result": { "item": "foodlinks:effector_haste_1" }
}
```

To change a built-in combination, override the recipe at the same ID (for example `data/foodlinks/recipes/effector_speed_1.json`). Recipes with 4 or 5 ingredients that are not wildcards are meant for players with more slots; until slot unlocks exist they cannot match. This applies to the built-in `_2` recipes for Speed, Jump Boost and Slowness.

New effects need new effector items, which means code (`ItemRegistry`).

### Translations

- Item names: `item.foodlinks.effector_<name>` (shown in recipe viewers).
- Chat lines: `foodlinks.message.apply.<namespace>.<path>`, `foodlinks.message.fade.<namespace>.<path>` and `foodlinks.message.drop.<namespace>.<path>` (the effect goes on at a lower level; `%s` holds both levels), keyed by the effect's registry ID, for example `foodlinks.message.apply.minecraft.speed`. `%s` is replaced by the colored effect name. Effects without a line fall back to a generic English message.

The mod ships `en_us` and `zh_cn`.

## Dependencies

- Minecraft 1.20.1, Forge 47.3.0 or newer.
- Optional: [Farmer's Delight](https://www.curseforge.com/minecraft/mc-mods/farmers-delight), for the Nourishment damage rule.
- Optional: [Crock Pot](https://www.curseforge.com/minecraft/mc-mods/crock-pot), for the Gnaw's Gift overstuff cap.
- Optional: [AsteorBar](https://www.curseforge.com/minecraft/mc-mods/asteorbar), for the Nourishment and Gnaw's Gift food bar tints and Comfort health shimmer (built against 1.4.6).

## Building

Requires JDK 17 (newer JDKs will not run this ForgeGradle setup). Point Gradle at it if it is not your default Java:

```powershell
$env:JAVA_HOME = "<path to your JDK 17>"
.\gradlew.bat build
```

The jar is written to `build/libs/food_links-1.20.1-<version>.jar`. Note the two IDs: Gradle's `mod_id` property (`food_links`) only names the jar, while the runtime mod ID is `foodlinks` (in `FoodLinks.MODID` and `mods.toml`). Item models are generated with `.\gradlew.bat runData` into `src/generated/resources/`.

MC Meshi ships this jar as a local mod alongside its other packages.

## License

- **Code and data:** GNU AGPL, version 3, with an additional permission to combine it with Minecraft, Forge and other
  mods. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
- **Textures and models:** [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/).

## 中文简介

FoodLinks（食物链接）是 MC Meshi 整合包的自制模组：根据玩家最近吃过的食物组合给予状态效果，取代酿造台。

- **活跃食物栏**：玩家目前有 3 个活跃食物栏位（扩展栏位的方式仍在开发中），显示在屏幕左下角：每种食物一块木板，四列宝石对应四组效果，组合完成时宝石连线并显示效果图标，带红色斜线的空心宝石表示该食物阻挡此效果，食物下方的小条为剩余充能。吃下的食物进入栏位，获得 `饱食度 × 栏位数` 点充能；重复吃同一种食物会叠加充能，上限为基础值的 2 倍；栏位已满时，充能最少的食物被挤出。
- **充能消耗**：饥饿值每下降一次，每个食物扣 1 点充能，归零即离开栏位。死亡时清空栏位。
- **组合触发效果**：栏位中的食物满足某个“效果配方”（`foodlinks:effector` 类型，基于物品标签）时，获得对应状态效果，每 10 秒刷新一次，持续 20 秒。同一效果有多个等级的组合同时满足时，只有最高等级生效。效果开始或消失时，聊天栏会显示带效果名称的提示语。效果开始时，身边还会有一圈对应颜色的像素光环从脚下升到头顶并淡出（负面效果则从头顶降到脚下），并伴有轻柔的音效，仅自己可见可闻。
- **阻挡效果**：带有某效果阻挡标签（如 `foodlinks:speed_blockers`）的食物留在栏位中时，食物组合无法触发该效果（所有等级）；已触发的会立即结束，并在聊天栏提示一次。该食物离开栏位后恢复正常。
- **滋养效果**（农夫乐事）：拥有滋养时饥饿值不会自然下降，因此受到伤害会直接扣除饥饿值（每 `最大生命值 / 20` 点伤害扣 1 点）。拥有烹饪锅的「暴食的馈赠」时，可以把同一种食物吃到 2.5 倍的效果储量（平时为 2 倍），效果结束后多出的储量会保留。安装 AsteorBar 时，滋养期间饥饿条显示为金色，暴食的馈赠期间显示为玫红色；舒适生效时生命条上会有霜白色流光。
- **自然回血随最大生命值放大**：饱和回血和慢速回血的回复量乘以 `最大生命值 / 20`，生命上限越高，回满所需时间不变。
- **禁用酿造**：酿造台无法酿药，药水会变为“平凡的药水”。
- 整合包作者只需修改 `data/foodlinks/tags/items/` 下的物品标签即可为食物添加效果，无需配置文件。
