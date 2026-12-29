# FoodLinks: agent notes

In-house Forge 1.20.1 mod for the MC Meshi pack (food-combo status effects, no brewing, HP-scaled regen). Player-facing behaviour, the effector table and datapack usage are in `README.md`; this file is the code map, formulas and pitfalls, so the mod does not need re-analysing each session.

Persona, communication style and pack-wide rules live in the modpack instance's `CLAUDE.md`. Read it first. Machine-specific details (where that instance is, the local JDK path, deploy steps) are in `CLAUDE.local.md` next to this file: it is gitignored and loaded automatically alongside this file. If it is missing, ask rather than guess paths.

## Code map (`src/main/java/org/mineplugin/locusazzurro/foodlinks/`)

| File | Role |
| --- | --- |
| `FoodLinks.java` | `MODID = "foodlinks"`; registers items, recipe type, serializer |
| `food/PlayerActiveFoods.java` | The player capability **and** its Forge event handlers (eat, player tick, damage, join). Charges, slots, effect checks, NBT |
| `food/ActiveFoodEntry.java` | One slot: item + charges; sorts by charges |
| `food/EffectorMatch.java` | Matches a food list against the effector recipes and splits the result into active and blocked effectors, only the highest level of each effect; shared by `tickEffects` and the client's `ActivationRing` |
| `food/EffectorTags.java` | All `foodlinks:*_effectors*` tag keys and `effector_skip` |
| `food/WholeFoods.java` | Piece → whole food and its full nutrition, from `data/*/same_food/*.json` (server reload listener; the client map stays empty on a dedicated server) |
| `capability/PlayerActiveFoodsProvider.java` | Capability provider / NBT serializer |
| `event/CommonEventHandler.java` | Attach capability, copy on clone (clear list on death), brewing cancel (`PotionBrewEvent.Pre` → Mundane) |
| `event/ModCommonEventHandler.java`, `ClientEventHandler.java` | Mod-bus setup: register the network channel; register the HUD overlay (client) |
| `recipe/EffectorRecipe.java` | `foodlinks:effector` recipe: 1–5 ingredients, unused slots padded with wildcard predicates, matched with `RecipeMatcher.findMatches` |
| `item/EffectorItem.java` | Effector outputs: applies effect (20 s, ambient), icon effect, chat message keys |
| `item/ClearFoodListItem.java` | `clear_slots` debug item |
| `command/FoodLinksCommand.java` | Debug command `/foodlinks inspect [player]` (permission 2): slots sorted by charges with `charges / cap (base chargeValue)` and an `overstuffed` mark above 2x, effects active at the last check (`EffectorItem.getEffectName`), hunger/saturation, Nourishment + `pendingDamage`, Gnaw's Gift. Plain English output (dev tool, no lang keys) |
| `registry/ItemRegistry.java` | All items (`clear_slots`, `wildcard`, 37 effectors) |
| `registry/RecipeRegistry.java` | The `foodlinks:effector` recipe type and serializer |
| `mixin/FoodDataMixin.java` | Redirects both `Player.heal` calls in `FoodData.tick` |
| `mixin/ServerPlayerGameModeMixin.java`, `mixin/FoodDataEatMixin.java` | Placed foods: watch the whole `useItemOn` call and note whether `FoodData.eat` ran, and with which item (`food/FoodEatTracker.java` is the interface on `FoodData`) |
| `food/PlacedFoods.java` | Block → food item, read from SOL Carrot Cake Counter's server config (soft dep, by file name through `ConfigTracker`) |
| `mixin/compat/` | Optional compat mixins (`foodlinks.compat.mixins.json`, `required: false`, `CompatMixinPlugin` gates each by mod ID). `AsteorBarFoodLevelOverlayMixin`: client, redirects `ConfigAdapter.foodColorNormal()` in AsteorBar's `FoodLevelOverlay.renderOverlay` to amber `0xFFF0A020` under Nourishment, or rose crimson `0xFFC8506E` under Crock Pot's `crockpot:gnaws_gift` (Gnaw wins; Hunger still beats both). `AsteorBarPlayerHealthOverlayMixin`: client, injects into `PlayerHealthOverlay.draw` before `displayHealthText()` (right after AsteorBar's Regeneration sweep) and tiles `textures/gui/comfort_shimmer.png` (90x5) across the bar under FD's Comfort condition (Comfort, saturation 0, hurt, no Regeneration) |
| `network/` | `ModPacketHandler` (channel `foodlinks:main`); `ActiveFoodsS2CPacket` syncs the list to the client |
| `client/` | `ActiveFoodsOverlay` (HUD, bottom-left: draws boards, items, charge bars and the layout; rebuilds the layout only when the slotted items, recipes or tags change), `FoodRowsLayout` (pure geometry of gems, link lines, cuts and icons, no game classes, so it can be run outside the game), `EffectorGroups` (effect → group column and gem color; a new effect needs a line here, with a color unlike the others in its group), `ClientActiveFoodsData` (list plus a sync counter), `ActivationRing` (pixel ward that rises, or sinks for harmful effects, when a combo starts; client-only, no packet: re-matches the synced foods against the synced recipes, drawn as plain geometry in `RenderLevelStageEvent.AFTER_PARTICLES`. Sounds `ward.rise`/`ward.sink` are in `assets/foodlinks/sounds.json`, reuse vanilla files and are played by ID, not registered. First sync after login is the baseline; 200-tick grace for restored combos) |
| `src/datagen/.../ModItemModelProvider.java` | Item models: effectors use `mob_effect/<id>` textures; `clear_slots` → barrier, `wildcard` → structure_void |

## Mechanics (exact)

- Slots: `MIN_COUNT = 3`, `MAX_COUNT = 5`; per-player `slotCount` saved in NBT, starts at 3. `addSlotCount`/`subSlotCount` exist but nothing calls them yet, and there is no config file. Slot manipulation is WIP: the pack has not reached the point where slots unlock.
  - TODO: slot unlocks (how a player gains slots 4 and 5), once the pack's progression needs them (core_foodlinks)
  - The HUD bar needs no slot count: each synced entry carries its `fullCharge` (`PlayerActiveFoods.sync`)
- Charge on eat: `nutrition × slotCount`. Re-eat: `max(charges, min(charges + chargeValue, cap))`, `cap = 2 × chargeValue`, or `2.5 ×` (truncated) under Crock Pot's `crockpot:gnaws_gift` (looked up by ID, soft dep). Gnaw itself (eat while full) is Crock Pot's: `CrockPotEffectsEvent.onFoodRightClick` starts eating past `canEat`. Overstuffed charges persist after Gnaw ends; the `max` keeps a later normal re-eat from cutting them. Whole and pieces: the entry is always the whole (`WholeFoods.wholeOf`), a piece adds its own nutrition × `slotCount`, and the cap is 2× the whole's `fullCharge` (own nutrition, or count × piece for an inedible whole). Effects therefore use the whole's tags. Lists saved before 0.27 can hold a slice; it becomes the whole on the next bite. Full list: sort ascending, drop lowest-charge entry. `effector_skip` items are ignored.
- Placed foods (server only): after a block click, if the player was fed (`eat` ran, or the food level rose) and no item use event counted it already (`eatEvents`; Farmer's Delight pies fire one), the food is added like a normal eat. The item is the one passed to `eat`, else the block's entry in SOL Carrot Cake Counter's `foodList`; unlisted `CakeBlock`/`CandleCakeBlock` blocks use the `minecraft:cake` entry (Amendments swaps in its own cake on the first bite). A listed item can be the whole dish, so the charge added is the nutrition passed to `eat` × `slotCount`, at most the item's own charge value (the cap stays 2× the item's). No item found: nothing is added. Cutting with a knife does not feed the player, so it does not count.
- Drain: in `PlayerTickEvent` (END), if `lastFoodLevel > foodLevel`, every entry loses 1; `<= 0` removes it.
- Effect check: on eat and every 200 ticks (`lastEffectTick`). Recipes matched against the slotted items; each result `EffectorItem` applies `MobEffectInstance(effect, 400, amp, true, true)`. Chat message per effect that starts/stops: key `foodlinks.message.<apply|fade>.<ns>.<path>`, fallback English.
- Levels: tags nest, so a level VIII link also matches I to VII; `EffectorMatch` keeps the highest per icon effect. `tickEffects` compares with the last check by effect: rise = apply message, drop = `foodlinks.message.drop.<ns>.<path>` with both levels (`getDropMessage`) plus `endEffect`, so the lower level does not wait as vanilla's hidden effect. Numerals come from `enchantment.level.<n>` (`potion.potency` ends at VI).
- Blockers: an effector whose icon effect has a food in its `foodlinks:<effect>_blockers` tag in the list is blocked (`EffectorTags.blockersOf`, one tag per effect for all levels). `blockedEffects` is saved in NBT so the `foodlinks.message.blocked` line shows once. An effect that was active when it got blocked is removed if it is ambient (effectors are, mobs and arrows are not). Effects without a tag in `BLOCKERS` cannot be blocked; add new effects there. No packet: the client has the tags and the list.
- Nourishment (`farmersdelight:nourishment`, looked up by ID, soft dep): `LivingDamageEvent` at `LOWEST`; `damagePerHunger = max(1, maxHP / 20)`; `pendingDamage` accumulates (not saved); hunger loss capped at current food level; set via `setFoodLevel` (so the tick check does not see it) and charges ticked by the same amount directly.
- Regen mixin: `if (maxHealth > 20) heal *= maxHealth / 20`. Exhaustion untouched; other heals untouched.
- Clone: copies `slotCount` and foods; death clears foods. Active effects are not copied.

## Build and deploy

- JDK 17 is required; newer JDKs fail with this ForgeGradle setup. If the default `java` is not 17, set `JAVA_HOME` to a JDK 17 before running Gradle (the local path is in `CLAUDE.local.md`):
  `$env:JAVA_HOME = "<path to JDK 17>"; .\gradlew.bat build`
- Bump `mod_version` in `gradle.properties` for every shipped change (one bump per commit so far; currently 0.30).
- Output: `build/libs/food_links-1.20.1-<version>.jar` (Gradle `mod_id` = `food_links`, used only for the jar name).
- Deploy: the built jar replaces the previous FoodLinks jar in the modpack instance (keep only one). The exact folder, mod-list row and commit rules are in `CLAUDE.local.md`; the jar swap is committed in the instance repo, separately from this one.
- Datagen: `.\gradlew.bat runData` → `src/generated/resources/` (committed). The data run passes `--mod foodlinks` explicitly in `build.gradle`.
- Mixins: `foodlinks.mixins.json` (package `...foodlinks.mixin`, refmap `foodlinks.refmap.json`). The refmap comes from the `org.spongepowered.mixin` Gradle plugin plus the `mixin:0.8.5:processor` annotation processor; `MixinConfigs` is set in the jar manifest. Without the refmap, the mixin fails in production (obfuscated names) while working in dev.
- Compat mixins: second config `foodlinks.compat.mixins.json`, also listed in `MixinConfigs`. Targets in other mods use `@Mixin(..., remap = false)`; their jars are `compileOnly` from Curse Maven (`curse.maven:<slug>-<projectId>:<fileId>`), never bundled.
- Every mixin, with the target version it was written against, is listed in the instance's `dev_docs/data/mixins.csv`; update it when adding or changing one.

## Pitfalls already hit

- **Runtime mod ID vs Gradle `mod_id`.** Runtime is `foodlinks`; Gradle's `food_links` only names the jar. Passing `mod_id` to the data run made datagen generate nothing.
- **`Set.copyOf` is immutable.** `activeEffects` must stay a `HashSet`; storing `Set.copyOf(...)` made `clearEffects()` throw on `clear_slots` (fixed in 0.11).
- **Effector item icons need the blocks atlas.** Item models referencing `minecraft:mob_effect/<id>` only render because `assets/minecraft/atlases/blocks.json` adds the `mob_effect/` directory source. Remove it and effectors show the missing texture.
- **Items without a texture get no model from datagen** and show the missing-model icon; give every new item a texture or a vanilla icon in `ModItemModelProvider`.
- **Health Boost cuts health on every refresh.** Vanilla's `onEffectUpdated` removes and re-adds the modifier, and `HealthBoostMobEffect` clamps health to the unboosted max in between. `tickEffects` saves the health first and gives it back (fixed in 0.29; before, a boosted player dropped to the base max every 10 s).
- **`require = 2` on the heal redirect.** `FoodData.tick` has exactly two `Player.heal` calls (saturation regen and slow regen). The `require` makes loading fail loudly if a mapping or other mod changes that, instead of silently scaling only one.
- Regen scaling used to be a `LivingHealEvent` handler, which also scaled the Regeneration effect and doubled exhaustion. Keep it in the mixin.
- Built-in Speed/Jump/Slowness `_2` recipes need 4 foods. That is intended for later slot counts (WIP), not a bug; they cannot match until slot unlocks exist.

## Conventions

- Commits: `type(scope): description`, lowercase; scope is the pack block, usually `core_foodlinks` (`core_no_brewing` for brewing). Mention the new version in the body. Local commits only; never push unless asked.
- Trailer: Claude signs `Co-Authored-By: Saji (<model marketing name>) <noreply@anthropic.com>`, per the instance
  `CLAUDE.md`; Codex signs `Co-Authored-By: Salt (<model marketing name>) <noreply@openai.com>` and DeepSeek
  signs `Co-Authored-By: Shari (<model marketing name>) <noreply@deepseek.com>`, per the instance `AGENTS.md`.
- Lang changes go in both `en_us.json` and `zh_cn.json` (Chinese is the player-facing language).
- Keep `README.md` in sync when behaviour or formulas change.
