# Decisions

## D-001 — Vanilla health is a presentation mirror, not the source of truth
Region health is authoritative. Each tick the aggregate (head 5, chest 5, 2.5 per
limb) is written back to `player.setHealth` so the bar and other mods read
something sane. Vanilla is never the input to a decision.

Direct consequence: because any damaged region makes `health < maxHealth`, vanilla
natural regeneration would fire. It is neutralised via `LivingHealEvent`, verified
`@Cancelable` inside `LivingEntity.heal(float)` in Forge 1.20.1-47.0.19.

## D-002 — Six regions, not eight
HEAD, CHEST, and four limbs. Feet are not separate health pools; "sprained ankle"
is a wound location within a leg. Only HEAD and CHEST are lethal; a limb at 0 is a
fracture that zeroes the limb's contribution to the aggregate.

## D-003 — First Aid is explicitly not supported
Regional health here is an independent implementation. First Aid is GPLv3, so
none of its code or textures may be copied into this MIT project. Its API is
LGPL v2.1 and may legally be called, but we do not: accepting the conflict when
both mods are installed is a deliberate scope decision, not an oversight.

## D-004 — Phase truth is the daemon, not `docs/PHYSIOLOGY_PLAN.md`
That file is pre-doctrine and its central claim — that every system plugs into the
`KinesisModifiers` seam and the tick loop never changes — is false for wounds,
nutrition, age and atmosphere. It is not edited into compliance; phase truth lives
in the daemon and this vault.

## D-006 — The body does not survive death
A respawn heals every region, clears fractures and closes wounds. Dying is a real
reset. The alternative — a broken leg following you through the respawn screen — was
proposed and vetoed. `Injury.copyFrom` still exists for other transfer cases, but
`CapabilityEvents#onPlayerClone` deliberately does not call it.

Consequence: death is a valid escape from a lethal injury. That is a real trade-off
against the realism thesis, accepted knowingly.

## D-007 — No item heals. Ever.
Golden apples do not heal, food does not heal, healing potions do not heal. Healing
is endogenous only: nutrition is spent on tissue repair over time.

This *replaces* the earlier heal-point-queue design, which banked whatever
`LivingHealEvent` reported and spent it slowly. That is now wrong — it would have
let a golden apple heal slowly, which the user rejected. `LivingHealEvent` becomes a
flat cancel, and our own repair path writes region health directly (never through
`LivingEntity.heal`, so we do not cancel ourselves).

`LivingHealEvent` is verified `@Cancelable` inside `LivingEntity.heal(float)` in
Forge 1.20.1-47.0.19 — the single funnel for both natural regeneration and food
healing, which is why one cancel covers both.

## D-008 — Death must not be reachable by starvation-free grind
Follows from D-007. Once nothing heals instantly, the only repair route is nutrition,
so nutrition must be obtainable enough that a player is never permanently stuck at
zero health with no way back. Watch for a death spiral where low health -> no
nutrition -> no healing -> lower health.

## D-009 — Injury persistence on death is a config, defaulting to reset
D-006 established that a respawn heals. The user then asked for it to be switchable,
so `injuriesPersistOnDeath` (default `false`) now gates the clone copy in
`CapabilityEvents`. Default stays `false` — the reset is the design, the carry-over is
the opt-in. `enableTrauma` gates the new trauma system.

## D-010 — Absorption is musculature-derived and hard-capped
Absorption is the reward for training a region, and its capacity is a function of that
region's musculature clamped to a cap. Uncapped it would erase the premise of the mod.
Absorbed damage does not remove region health, and (open) may or may not leave a
contusion.

## D-011 — Hospital content ships IN the main artifact; the requirement is code/content decoupling
First proposed a config toggle, then a separate Gradle module. **Both rejected.** The
user's actual meaning of "modular so it can be ripped out" is that the code and the
content must be cleanly decoupled — easy to separate later if a reason appears — not
that the content is gated at runtime or published as a second jar.

So: one artifact, no `enableHospitalContent` flag, no second module. What is actually
required is a **layering constraint**:

- Core physiology (regions, wounds, nutrition, trauma) must not reference a single
  block, item, or screen. It is the thing that would be reused.
- Hospital content (surgery table, examination table, monitor, 94 items, disease
  model) sits in one package, talks to the sim only through its public surface, and
  owns all the content registration.
- Content blocks implement an interface (e.g. a treatment station) that the sim
  defines. The sim never learns the concrete block types — otherwise the coupling runs
  the wrong way and extraction becomes a rewrite.

This is enforced by package layout, not by a flag. A flag would have let the coupling
rot in silently while still looking "modular" from the outside.

## D-012 — Attribution is the entire obligation, and it will be honoured
The user's position: MIT means take whatever you want and attribute. Agreed, that is
what MIT is. Recorded so it is not re-litigated.

Action: Health & Disease is by `JEDIGD`, generated with **MCreator**. Both must appear
in this repo's CREDITS, and the MIT permission notice has to travel with the copied
assets — the upstream jar ships no LICENSE file, so the notice is taken from
CurseForge's listing and written out in full rather than assumed.

First Aid (GPLv3 main, LGPL API) and Thin Air (MIT code, All-Rights-Reserved assets)
are unchanged: still no copy, API reference only.

## D-013 — Region health shares were WRONG (RESOLVED by D-016)
Found by the new sim tests, not by inspection. The shares could not all be true at once:

- six regions, **total 20 HP** (vanilla parity), and
- a destroyed limb leaving the aggregate at **17.5**

17.5 means a limb is worth 2.5 HP. But 4 limbs x 2.5 = 10, so head+chest must total
**10** — not the declared 10 + 10. With the declared shares (HEAD 10, CHEST 10, limbs
5) the total was **40 HP** and a destroyed limb left **35**.

40 was not cosmetic. `syncAggregate()` writes the aggregate into vanilla health, which
clamps to max health 20 — so a full-health player read **half a bar**, and a fractured
limb still read full. The health bar was broken until D-016 landed.

Options weighed:
- **A) Vanilla parity.** total 20. HEAD 6, CHEST 6, limbs 2.0 -> destroyed limb = 18.0.
- **B) Keep 17.5.** total 20, limbs 2.5, head+chest 10.
- **C) Keep HEAD 10 / CHEST 10.** total 30, breaking vanilla parity.

**The user chose**: HEAD 4, CHEST 6, limbs 2.5 — see D-016. The shares are now correct
and both halves of the intent are pinned by tests.

## D-014 — Damage is hooked at LivingDamageEvent, not LivingHurtEvent
The spec said LivingHurtEvent. Verified against Forge 1.20.1-47.0.19 that this is wrong:
LivingHurtEvent fires with the **incoming** amount before any mitigation, so routing
through it would have removed armour, resistance and absorption from the damage model
entirely — a netherite chestplate would stop protecting the chest at all.

LivingDamageEvent fires from `LivingEntity#actuallyHurt` / `Player#actuallyHurt` with the
**final** post-mitigation amount; armour durability and absorption hearts are already
spent by then (Forge's own javadoc says so). The six regions therefore inherit the
vanilla mitigation model and only decide *where* damage lands.

## D-015 — 1.20.1 has NO weapon damage tags; item class is load-bearing
Verified by disassembling `DamageTypeTags` from the 1.20.1 SRG jar. Its complete tag set
is `is_fire`, `is_projectile`, `is_explosion`, `is_fall`, `is_drowning`, `is_freezing`,
`is_lightning`, and seven `bypasses_*` tags. There is no `IS_SWORD`, `IS_PICKAXE` or
`IS_BLADE` — those arrive in 1.20.5.

So the spec's damage-tag rung **cannot** classify weapons on this version. Any cascade
leaning on tags for weapon wounds silently does nothing. Item class is the only reliable
weapon signal, and modded weapons (TACZ, GSW) have neither a vanilla class nor a useful
tag, so the config override is the only route for them — not a nicety.

## D-005 — Age is config, not a capability
Per explicit instruction. A static scalar read at the point of use. In-game aging
over time would be a new capability and a new decision.

## D-016 — Region shares settled: HEAD 4 / CHEST 6 / limbs 2.5 (RESOLVES D-013)
The user made the call. Total 20 HP, destroyed limb leaves 17.5, and the chest is the
tankiest region because it holds the heart and lungs — physiology 101. A head hit is
therefore survivable-but-costly (2 hearts) rather than a coin flip.

`BodyRegion` now declares HEAD 4, CHEST 6, four limbs at 2.5. The `aggregateTotalIsPinned`
test asserts 20 and a second test asserts the 17.5 figure explicitly, so both halves of
the original intent are now pinned rather than one being derived. `syncAggregate()` no
longer clamps a half-full player to a full bar.

## D-017 — Freezing stacks as a per-region accumulator; lightning wounds twice
Both requirements came from the user and neither fits the single-wound model the pipeline
was built with.

- **Freezing does not wound, it accumulates.** A `DamageProfile.cold(...)` banks exposure
  on the struck region; crossing `BodyDamage.FROSTBITE_THRESHOLD` leaves a `FROSTBITE`
  wound. Stored as a real NBT field on `RegionState`, not recomputed, so frostbite survives
  a reload instead of quietly resetting because nothing ticked it.
- **Lightning is two wounds at once.** `DamageProfile` now carries a `Set<WoundType>`
  rather than one wound, because a bolt burns the surface and scrambles the nerves in the
  same instant and modelling it as either/or is a fiction the player notices.
- `IS_FREEZING` is evaluated before every other tag in `byDamageTag`, because it is the
  only tag whose meaning is partly about what it must NOT wound — a cold arrow has to
  freeze, not puncture.

**Deliberately not implemented here:** the actual effects of `NEUROLOGICAL` (reduced
strength, slowed movement, a lowered ceiling on attribute growth). Those belong to the
physical-development and neurology features, neither of which exists yet. The pipeline
records that the injury happened and how hard; inventing attribute modifiers now would
mean building against musculature state that does not exist. `FROSTBITE_THRESHOLD` is
calibrated by guess (three full-region-worths of cumulative cold) and should be retuned
against the body-temperature feature, which is the thing that should really be deciding
how cold you are.

## D-018 — Melee hit location is a look-ray intersection, not eye height
The original resolver mapped the *attacker's eye position* height onto the victim's box.
That is wrong in a way that is not subtle: two players on the same ground have eyes at
~1.62, which is 0.9 of the victim's 1.8 height, so **every sword fight in the game landed
on the head**. Clamping the box would fix the arithmetic and still be a lie — the height
of a strike has nothing to do with the height of the attacker.

Melee now shoots the attacker's actual line of sight (`getLookAngle`) at the victim's AABB
and uses where it lands, which is the same question the client answers when it renders the
hit. If the ray misses the victim entirely the answer is CHEST, the documented
"unmeasurable damage is still lethal" default, not a lucky one.

Also fixed in the same pass: projectiles were measured from `getEntity()` (the *shooter*)
rather than `getDirectEntity()` (the arrow in flight), and falls consulted
`victim.getLastDamageSource()` — the *previous* hit — so fall damage read whatever landed
before it. `resolve()` now takes the whole `DamageSource` and routes falls to a leg
explicitly.

## D-019 — The feature spec's Goals own the todo subtask text AND state
Discovered by fighting the daemon, not by reading docs. `PUT .../vault/todo.md` is
accepted, but the daemon rewrites any subtask line from the owning feature spec's
`## Goals` block: the text after the `<Feature> — ` prefix AND the checkbox are both
spec-owned.

Editing only `todo.md` therefore fails silently-ish: the write returns 200 and the daemon
reverts your wording on the next read, re-checking the item if the text no longer matches.
The symptom that cost the most: the factually wrong `LivingHurtEvent` was reasserted by the
daemon after D-014 had already corrected it, because the goal text in the spec still said
`LivingHurtEvent`.

**Rule: to change a goal, change it in `features/<slug>.md` first, then push specs, then
push `todo.md`.** Specs must land first because the todo is derived from them.

Two other daemon contracts worth knowing:
- `## Tasks` in `todo.md` is reserved for plain bullets and is also counted as a phase
  header, so it breaks the phase skeleton (`foundation`, `core feature`, `features`,
  `hardening`, `ship`). Use `## Notes` for scratch questions. A `422` on write names both
  violations.
- A `GET` on a vault file returns JSON whose `raw` field is the content, not the body
  itself. Saving the response verbatim gives you JSON, not markdown.

## D-020 — Blocks ship inert; the menu is deferred, not forgotten
A hospital block that places, faces, breaks and drops, and opens no screen, is the
correct state of this content layer today. Not a stub to be finished "later" by
whoever touches it next — a deliberate hold.

Reason: a block that opens a screen needs a `MenuProvider`, a `MenuType`, and a data
source to display. The data source for every one of these screens is the nutrition and
disease model, and that model does not exist yet (Phase 3, `nutrition-and-healing`).
Guessing the menu shape now bakes an interface into the content layer that the sim then
has to be bent to fit, which is D-011's layering violation arriving from the other
direction.

So: content registers and renders now, behaviour lands with the feature that gives it
something to show. The `open` flag on `IHGeoBlockEntity` is kept precisely so the first
screen has state to drive.

**This decision was being cited by `IHBlock` and `ModBlocks` before it existed.** Both
javadocs said "See D-020" and the log stopped at D-019. A rule enforced in code and
justified by a decision nobody wrote is indistinguishable from a rule nobody made, and
the next session read it as a bug. Recorded now; if the hold is wrong, amend this entry
rather than deleting the reference.

### AMENDED — lifted for analysis only, by D-025

The hold's stated condition was "that model does not exist yet (Phase 3)". For
**analysis** that condition is now met: `sim/BloodPanel` reports real macronutrient,
micronutrient and starvation-phase numbers, so the pathological examination table has
something true to show. D-025 lifts the hold for that one screen.

The hold is lifted **no further**. Two things remain true and are the reason for the limit:

- **The `open` flag drives nothing on this block.** The original entry kept `open` on
  `IHGeoBlockEntity` "precisely so the first screen has state to drive". The examination
  table was registered with `openAnimation = null, closeAnimation = null`, so there is no
  lid animation to play and `setOpen` changes nothing a player can see. The flag is still
  there; it is not load-bearing yet, and this entry should not be cited as if it were.
- **Slots imply a block inventory.** The menu that now exists has zero slots on purpose.
  When this table needs real inventory, that belongs on the block entity as a
  `MenuProvider`, not as raw NBT on the block state — which is D-011's rejected model.

Six of the seven geo blocks remain inert and still `PASS` the click through.
## D-021 — Content assets are extracted mechanically, never transcribed
The first content pass hand-transcribed the Health & Disease port and produced five
fabricated `.geo.json` files (`box2`, `box3`, `medibox2`, `powder2`, `store2`) that do
not exist upstream, wired `purifybox_2` to a `store2.png` that does not exist anywhere,
gave three particle models the wrong parent, dropped `displaysettings/oneblock.item`
outright, and dropped the entire `animations/` directory — 20 files, including the lid
lift that makes a medicalbox a medicalbox.

Every one of those was invisible to review because the javadoc around them asserted the
values had been "extracted from the binary, not guessed". Two of those assertions were
demonstrably false.

**Rule: the asset tree is copied out of the upstream jar by script, namespace-rewritten,
and verified by resolving the whole model -> parent -> texture and geo -> animation
graph.** No value that a human typed by hand. Where a table is needed in prose (the
geo/tex/anim map), it is generated from the jar and checked against the classes, not
remembered.

A wrong value here renders silently as a valid-looking model of the wrong object, which
is materially worse than a missing one: a missing texture is obvious in-game, a wrong
one is not. That asymmetry is the whole reason for the rule.

## D-022 — Health & Disease is NOT the host mod; do not decompile and re-base on it
Proposed and rejected. Recorded so it does not get re-proposed as a workaround for the
first content pass having been done badly.

The proposal was: instead of porting H&D into this mod, decompile H&D, rename the mod,
re-attribute JEDIGD, and build the immersive-health systems on top of its code. The
motivation was a real one — the port had produced broken blocks, and re-basing looks
like it would fix them by construction.

It would not, and it costs the architecture:

- **Scale.** Upstream is 1178 classes, 720 of them `*Procedure`. The defects D-021
  describes are roughly forty lines of asset data. This is a 1178-class re-base to fix a
  forty-line problem.
- **It reinstates the rejected state model.** `*Procedure` classes keep block state in
  raw NBT on the block entity with no capability layer — the exact thing D-011 and
  `ModBlocks` rejected, because it creates a second state model competing with
  `capabilities/Injury` for the same facts.
- **It inverts D-011's layering.** Today core physiology references no block, item or
  screen, and content reaches the sim only through an interface the sim defines. Make
  H&D the host and the sim becomes the guest; the dependency arrow points the wrong way
  and extraction — the entire purpose of "modular" — stops being possible.

The premise behind it was also factually wrong: the blocks not opening menus on
right-click is D-020, a deliberate hold, not a symptom; and the blocks rendering wrong
was D-021, an extraction failure, not an argument for a different architecture.

What was actually wanted — H&D's content, built on our sim — is already what this mod
does. Only the port was incomplete.
### AMENDED — H&D UI may be ported as a consumer; H&D still must not be the host

**License clears the legal question.** `mods.toml` in
`sample mods/health_and_disease-1.4.2-forge-1.20.1.jar` declares
`license="MIT License"`. Reuse and modification are permitted provided the copyright and
permission notice travel with it. So the objection below is not licensing.

**What still stands, unchanged.** Every reason in this entry: H&D does not become the host
mod, the sim is not built on `*Procedure`, no raw-NBT-on-block-entity state model competes
with `capabilities/Injury`, and the dependency arrow stays content -> sim so extraction
survives. All of it.

**What is now permitted.** Porting H&D's screens as *UI consumers*, attributed, with the
data source being our capability layer via `sim/BloodPanel`. Layout and field set may be
taken from `NutrientScreen` / `ScanScreen` as a design reference.

**What must NOT be carried over: `guistate`.** Both target screens are MCreator output and
read a field declared as:

    private static final java.util.HashMap<java.lang.String, java.lang.Object> guistate;

That is a process-global mutable map keyed by untyped strings, populated by server sync — the
screens do not read the block entity at all. Adopting it would be the *same* second-state-model
objection as `*Procedure`, in a worse form: it bypasses D-011's interface entirely and is not
serializable, not per-player-safe, and not testable.

So the port is a **reimplementation against `BloodPanel`**, not a byte copy. Measured cost of
copying instead: the classes are obfuscated (`m_88315_` render, `m_7286_` renderBg,
`m_280003_` renderLabels), MCreator-generated with hardcoded pixel offsets, and the transitive
chain is Screen -> Menu -> BlockEntity + Procedure across 138 menu/container and 720
`*Procedure` classes. The screen cannot be separated from the menu that feeds it.

### RESOLVED — native reimplementation; no adapter, no runtime dependency

The choice was between shipping their classes (or requiring H&D installed) and writing our
own. Resolved as **native reimplementation**: `client/PathologicalExamScreen` reads
`sim/BloodPanel` and imports no H&D class. Nothing to ship, nothing to depend on, and the
arrow stays content -> sim.

**The cost I originally quoted for reimplementing was wrong, and the correction matters.**
The port was argued to be expensive on the grounds that the screen is inseparable from its
menu. That is true of *copying*, and irrelevant to *writing*. Measuring the assets before
choosing produced a simpler answer than the one I had been defending:

- `assets/health_and_disease/textures/gui` is **empty**. There is no panel texture to
  extract, no nine-slice to match, no pixel offsets to preserve. MCreator drew the whole
  screen with `GuiGraphics.fill()`.
- Therefore there was never an asset-extraction question. The reusable part was vocabulary
  and field selection only, which costs nothing to re-derive.

**Field set differs and ours is the better one.** H&D shows nine gauges: PHYSICAL, DIETARY
FIBER, FATS AND OIL, INORGANIC SALT, MOISTURE CONTENT, ALIENATION, PROTEIN, SACCHARIDES,
VITAMIN. Two of those are not nutrients ("ALIENATION" is a diagnostic impression; "PHYSICAL"
is a category), three are not tracked by this sim (fibre, salt, moisture), and "VITAMIN" is a
single collapsed bar for four distinct deficiencies we model separately. So this is a
vocabulary reference, not a layout to match.

Attribution obligation stands: MIT requires the notice travel with any reused material.

## D-023 — The blood panel shows Nutrition composition, not blood volume

Settles the blocking question from the hospital-content work: what the pathological
examination table reads when a sample is put on it.

**Composition — protein, carbohydrate and fat, straight off the `Nutrition`
capability.** Not blood volume.

**Why this and not volume.** Blood *volume* is a quantity that does not exist anywhere in
the data model. Nothing tracks it, nothing depletes it, and adding it means a new field
plus a decision about what drains it — which is a real modelling question with its own
balance surface, not a readout. Deferring it is what lets the needle ship now: the item
already exists as an inert staged registration (`ModItems.BLOODTAKINGNEEDLE`), its models
and lang keys already resolve, and composition needs no new state at all.

**Consequence, and it is the point.** Blood volume is *not* modelled, so **drawing blood
must have no cost.** A needle that drains a player is not available until that quantity
exists; a needle that yields a sample for free is a sample item, not a wound. If volume is
wanted later it arrives as a capability field with its own decision, and the needle's
behaviour changes then — not retrofitted.

### The panel is a value object, and it has two consumers

The composition must be assembled by a **sim-side value object with no `Item` or `Block`
reference**, and rendered by whatever surface wants it. The pathological examination table
is one consumer; the Phase 4 body-part HUD is the other.

This is D-011's layering constraint, applied, and the grep that actually expresses it
is narrower than it first looks. hospital-content's stated DoD — "grep the `sim` package
for `Block`/`Item`/screen should come empty" — misses the real violation: a
`ModBlocks.BLOOD_PANEL` reference dropped into `Nutrition.java` is outside `sim`, so it
passes that grep while still coupling a capability to a registered block.

**Corrected DoD, verified against the tree:**

> grep `capabilities/`, `damage/`, `nutrition/`, `physiology/`, `sim/` for
> `immersiveHealth.content` — i.e. `ModItems`, `ModBlocks`, `ModBlockEntities`,
> `ModMenus` — and the result is empty. Five packages. `events/` is **excluded**: it is
> the layer where Minecraft item intake legitimately enters, and `NutritionEvents` maps
> `ItemStack` to nutrition by design.

Two things that DoD deliberately does **not** assert, because the tree shows them false:

- **Not "no `Item`/`Block` anywhere."** `DamageSourceClassifier` imports `SwordItem`,
  `AxeItem`, `HoeItem`, `ShearsItem`, `ShovelItem`, `TridentItem`, `ItemStack` — it
  classifies tool hits. `NutritionValues` imports `Items` and `BuiltInRegistries` — it is
  the food composition table. A blanket `Item` grep flags both and would demand gutting
  working classification code.
- **Not "no `net.minecraft`."** `Nutrition` itself imports `CompoundTag` and
  `INBTSerializable`, unavoidably, for a Forge capability.

What the constraint really forbids is the **registry layer**: core logic reaching for
`immersiveHealth.content` to name a registered Item, Block, BlockEntity or Menu. That is
precisely the coupling that would make Phase 3 content block Phase 4 HUD work.

As of this entry the layering **holds** — across all eight non-client packages, only
`client/` (4 files: `ClientSetup`, `IHGeoModel`, `IHGeoBlockRenderer`, `IHGeoItemModel`)
imports `immersiveHealth.content`. `sim` is the only package with no `net.minecraft`
import at all. This DoD is a guard against regression, not a description of existing debt.

Without the shared value object, the examination table becomes a Phase 3 nutrition readout
that Phase 4 cannot reuse and will duplicate — which is precisely the coupling D-011
exists to prevent.

### Still undecided, and it gates the panel

**Whether vanilla `FoodData` mirrors or is ignored.** Today they are two independent hunger
systems with no sync and no stated policy: a player can starve on `FoodData` while holding a
full Nutrition tank, or hold an empty tank while `FoodData` says they are fine. The panel
cannot be written until this is settled, because it decides whether the panel reads the
capability alone or has to reconcile two sources. This is why it stays ahead of the blood
content in the queue.

## D-024 — Nutrition persists across death; respawning full is a death loop

`Nutrition.copyFrom` runs on `PlayerEvent.Clone`, so macronutrient stores survive death.
`Injury` does not (D-006), and `Injury.copyFrom` still exists only for other transfer cases.

Reason: nutrition is a metabolic state, not a wound. A body does not respawn with a full
nutrient store, and letting it would make death a **free refill of the exact resource that
gates repair** — a player out of protein and out of food could press respawn and come back
able to heal. That is a D-008 dead end reachable by dying on purpose.

The obvious objection is the food-loss side, and it is the same shape as thirst: dying drops
your food, so you wake at zero protein. Protein is animals and crops, not a one-visit cache,
so that is a bad twenty minutes rather than a dead end.

**Not playtested.** See `.steward/todo.md`.

### Referenced from

`Nutrition#copyFrom`, `CapabilityEvents#onPlayerClone`. Renumbered from a draft that
collided with D-018 (melee hit location) — two `Nutrition.java` / `CapabilityEvents.java`
javadoc citations pointed at D-018 for this rule, which is a different decision entirely.

## D-025 — The examination table shows a server-built snapshot; `sim` holds no Minecraft types

`PathologicalExamMenu` has **zero slots**. It holds no items, moves nothing, and cannot be
looted, because the table analyses the *player*, not itself. The only thing crossing the
network is a `BloodPanel` built server-side at open time.

**The panel is a snapshot, not a view.** `BloodPanel.from(capabilities…)` copies every
number out and holds no reference to either capability. If the menu read the capability per
frame it would be reading server state on the client thread, and a body that changed while the
screen was open would make the reading unattributable — you could not say *whose* blood that
was. `BloodPanelTest.snapshotDoesNotAlias` pins this.

**`sim/BloodPanel` deliberately imports nothing from Minecraft, not even `CompoundTag`.**
`BloodPanelCodec` in the content layer owns the `FriendlyByteBuf` translation. This is the
whole reason the codec is a separate class rather than a method on the value object: the
moment `sim` reaches for a wire type, the examination table can serialise the panel directly
and the sim stops being extractable. `sim` remains the only package in this mod with zero
`net.minecraft` imports, and that is now load-bearing rather than incidental.

**Rows carry a translation key, not a `Component`,** because of the same constraint — `sim`
cannot hold a Minecraft type. `Row.note` (the deficiency syndrome) is deliberately *not*
translated: a syndrome name is clinical vocabulary, and letting a translator rename it means
the label stops naming the thing it names.

**Why the screen draws itself.** `textures/gui` is empty upstream, so there was no art to
extract; this mod has no GUI texture yet either, and hand-drawing with `fill()` means the
panel is not blocked on an artist. Native reimplementation per D-022.

Cost of getting this wrong: a client-side panel would leak capability state to a client with
no business holding it, and would happily display numbers the server never computed.

## D-026 — Unmodelled nutrition data is `NOT_MODLED`, not zero

`NutritionValues.Values` carries micronutrient columns that are `Double.NaN` when a food has
no row for them, and intake **skips** a `NaN` rather than crediting nothing.

Zero and unknown are different claims. Bread genuinely contains no protein, so `0` is *true*
of it. A food I have not researched does **not** contain no iron — writing `0` there converts
an incomplete table into the gameplay fact "bread has no micronutrients", and players will
act on it. The distinction is the difference between a data gap and a lie.

`SPIDER_EYE` is the one row where zero is a true claim rather than an omission, and it is
asserted as such.

Corollary, recorded because it was discovered the hard way: **this table was not unit
testable at all before now.** It was written as `put(Items.BEEF, …)`, and
`net.minecraft.world.item.Items` cannot class-initialise outside a bootstrapped Minecraft
registry, so touching the class from JUnit threw `ExceptionInInitializerError`. That is why
it had zero coverage. It is now keyed by registry path with a `byKey(String)` accessor:
`lookup(Item)` is unchanged for callers, the whole table is assertable in plain JUnit, and a
datapack can supply a row for a modded item without this class ever naming it — which is what
the original `key()` comment was already aspiring to.

## D-027 — Radiation damage accumulates and is irrecoverable; the Fester Blocker is a second repair route

Reinterprets H&D's `label_degree_of_physical_alienation` ("ALIENATION") as **accumulated
ionising radiation damage**. That reading is better than calling it a diagnostic impression: it
is a *degree* readout, and this sim has a body to measure.

**Dose and damage are two numbers.** A body absorbs dose; only dose above
`EFFECT_THRESHOLD` becomes tissue destruction. Collapsing them would make radiation a slow damage
counter, indistinguishable from starvation, and this system would not need to exist.

**Committed damage lives on each region as a portion of its deficit** —
`0 <= radiationDamage <= maxHealth - health`. Not a separate pool: two pools drift out of
agreement and you get a body that reports itself half irradiated and fully healed at once.
Not a `WoundType` either — `TissueRepair` clears all wounds at full health, which would have
silently erased radiation damage the moment a region was topped up.

**Nutrition cannot repair it.** `TissueRepair` is now bounded by
`RegionState.getRecoverableDeficit()` instead of the raw deficit. A body whose deficit is
entirely irradiation does not heal however much protein it eats. Without this the whole model
is redundant with starvation and the gauge measures nothing.

**This amends D-008.** D-008 said "the only repair route is nutrition". That is now false — the
Fester Blocker (`festerblockerspringe`) is a second route. The invariant that survives is the
real one: **every lethal state must have at least one reachable, non-grind route back.** D-008
is not weakened; it was stated too narrowly, and radiation is what exposed it.

**Dose does not decay.** Deliberately unphysical: gamma and much beta radiation has half-lives
of years to millennia, so honest decay means a player eventually recovers from any exposure,
the only viable strategy becomes waiting, and inaction becomes correct. Dose leaves the body only
by treatment; committed damage never leaves at all.

**D-028's threshold, not a dice roll.** Below the threshold the body shrugs dose off entirely.
Real radiation is *stochastic* below its deterministic threshold. That is not modelled, because a
hidden random chance is not something a player can reason about or avoid. A simplification that
is honest beats a model that misleads.

## D-028 — Nutrition data is a datapack; auto-derivation is a generation step, not runtime logic

**The datapack is authoritative; the Java table is the fallback.** `NutritionDataLoader` reads
`data/<ns>/nutrition/<item>.json` via `SimpleJsonResourceReloadListener`, registered on the MOD
bus in `AddReloadListenerEvent` (the Forge bus is the classic reason one of these silently never
fires).

**Every field is optional and omission means NOT MODELLED, not zero** — D-026's contract
enforced at the parsing boundary, so no hand-authored or generated file can quietly convert
"unknown" into "none". `Values.NONE` was carrying **zeroed macros**, which made
`knowsAnything()` true for every unmeasured item in the game and would have put "Protein: 0.0 g"
on a block. Caught by test; `NONE` is now all-NaN.

**Auto-calculation is a generator, not a runtime sum.** The request was to derive a Farmer's
Delight meal's nutrition from its ingredients'. Deriving it is possible; deriving it *correctly*
is not, and three reasons decide the shape:

1. **FD meals are substitution recipes.** A skillet dish is produced by many ingredient
   combinations (`IConditionalRecipe`). "The ingredients" is a set of *alternatives*, so
   summing inflates the result by every alternative. Mean or maximum is an editorial choice, not
   a derivation — so it must be a declared policy, recorded in the output.
2. **Cooking changes composition.** Water loss concentrates nutrients, so a cooked meal is not
   the sum of its raw parts even by mass.
3. **Reverse inference is fiction.** Walking recipes would derive nutrition for a bed
   (planks + wool). Harmless, but it pollutes the dataset with nonsense.

So the generator walks `RecipeManager`, indexes recipes by output item, applies a declared
policy, and writes JSON carrying `derived_from` (recipe id) and `derivation` (policy). The game
reads the file and never reasons about recipes. Those two fields are not read by the game at
all — they exist so a generated number is **auditable in a diff** rather than trusted, which is
the difference between a dataset a reviewer can check and one they have to believe.

**The payoff is that Farmer's Delight needs no compile-time dependency.** We never import
`farmerdelight`; a pack supplies JSON. Same for any future mod: run the generator, ship a
datapack, no code change and no version coupling.

**Colours are one shared vocabulary.** `client/NutrientPalette` is used by both the item tooltip
and the blood panel — otherwise the player learns the mapping twice and the panel cannot be used
to interpret what a food does. Macronutrients warm, micronutrients cool, so the two families are
distinguishable without reading the label; labels are always drawn too, because colour is
reinforcement and never the only signal.

**Still to do:** the generator itself is not written. The format and the loader are, so the
remaining work is confined to one task that reads recipes and emits files.

---

## D-029 — Blood sample is a consumed item, drawn for a protein cost

**Date:** 2026-10-02

**Context.** The examination loop needs the sample to be a real object rather than a click. H&D
makes it one: `BloodscanProcedure` ends in `setStackInSlot(0, ItemStack.EMPTY)`, so a scan
destroys the sample it reads. Mirroring that shape costs nothing and buys a real gate.

**Decision.** The loop is `needle (use) -> sample -> table (insert) -> BloodPanel screen`, with
two rules:

1. **The sample is consumed on scan.** Without this the table is a free diagnostic and the needle
   is decorative. H&D enforces it in `BloodscanProcedure`; we enforce it in `createMenu`.
2. **A draw costs 1.5 g protein.** Free sampling means a button press returns a full readout of
   the player's own body, which is exactly the information the table exists to make them work
   for. Blood is protein-bearing tissue and protein is already a tracked pool, so the cost lands
   there instead of inventing a second resource. A draw that cannot be covered in full is
   **refused**, not partially charged — `Nutrition.spendProteinForHealing` clamps and would
   otherwise sell half-price scans to malnourished players.

The needle is reusable, not durable. A needle needing repair every ten seconds reads as a chore to
route around; a body that costs something to sample is a reason to batch your checks.

**Deliberately not modelled:** blood volume (D-023). Charging protein is the honest approximation
until volume is a real feature — inventing a local volume would create a second, contradictory
answer to "how much blood does a player have".

**Placement.** The rules live in `sim.BloodDraw` with 8 tests; `BloodTakingNeedleItem` is a thin
adapter, and the table side is in `PathologicalExamMenu.Provider`.

**Corrects:** the table previously opened its menu on any right-click. It now requires a sample,
which means `IHBlock.use` had to actually call `player.openMenu` — it had not been, so the menu
never opened at all despite registering cleanly. That is fixed.

**Still to do:** no click-through has been played. The needle's behaviour, the refusal message,
and the sample-consuming scan are all compile-verified and unit-tested at the rules layer, but the
item and block have never been used in a running game.

---

## D-030 — Panel rows map to a clinical 0-100 scale, not raw store capacity

**Date:** 2026-10-04

**The bug this fixes.** `NutrientScreen.levels()` multiplied `Row.fraction()` by 100. H&D's bar
rule paints `bar4` — a solid red 140px bar — at `v >= 90`. So a **completely full** protein store
rendered as solid red, indistinguishable from a body in toxic excess. The port was faithful to
the sprite thresholds and faithless to the physiology: it assumed 0-100 meant "fill level", where
the original meant "wellness", where 50 is healthy and *both* ends are wrong.

**The scale.** Each row carries two fractions of its own capacity: a **safe floor** and a **safe
ceiling**. With `f = level / capacity`:

```
f <= floor        display = 10 * f / floor                                  -> 0..10   red
floor < f <= ceil display = 30 + 40 * (f - floor) / (ceil - floor)          -> 30..70  white
f > ceil          display = 70 + 30 * min(1, (f - ceil) / (1 - ceil))       -> 70..100 red
```

Three consequences worth stating, because each one is a decision rather than an arithmetic detail:

- **A full store lands at 70, not 100.** Capacity is the top of the *safe* range, so hitting it
  is excellent and never red. This is the whole fix.
- **`redWhenHigh` is not a flag.** It is `ceiling < 1.0`, and a separate boolean could disagree
  with the number that drives the colour. Water-soluble vitamins (folate, B12, B1, C) carry
  `ceiling = 1.0`, so their bar cannot go red at the top and the "only the low end is red"
  behaviour falls out of the arithmetic instead of being asserted alongside it.
- **Sodium is the only row that uses the top branch**, and it needs no new machinery: its ceiling
  is a fraction of its own capped store, so the same three-branch formula covers a bounded
  macro, a bounded water-soluble vitamin and a two-sided mineral without a special case.

Pure arithmetic, no Minecraft types, so it lives in `sim` and is testable in plain JUnit —
`NutritionDisplayTest` pins the three anchors (full store is not red, floor maps to 10, ceiling
maps to 70) and a regression test pins that no row can reach red at `f == 1.0` with
`ceiling == 1.0`.

## D-031 — Sodium is two-sided, and the deficiency ramp is generalised to allow it

**Date:** 2026-10-04

`Micronutrients` was built deficiency-only: `DEFICIENCY_ONSET = 0.2` and a one-directional
`deficiencySeverity` that is flat 0 above onset and ramps to 1 as the store empties. That is
correct for iron, folate, B12 and thiamin — all four are deficiency-only, because being *too
much* of them is either impossible or harmless.

Sodium is not. Hyponatraemia and hypernatraemia are both real, both dangerous, and they are
diagonal opposites — so a store that is "full" is genuinely worse than one that is merely
adequate. Dropping `SODIUM` into the enum unchanged would have inherited a ramp that only knows
how to punish emptiness, and the panel would have shown a lethal hypernatraemia as a healthy bar.

**Decision:** keep sodium in `Micronutrients` — it is a mineral, that is where mineral stores
live — and give each enum entry an optional **toxicity ceiling** as a fraction of capacity,
defaulting to `1.0` (non-toxic). `excessSeverity(n)` is additive and returns 0 for every existing
nutrient, so the four current values and their tests are untouched. Sodium carries a ceiling
around `0.6`.

**Why not a separate capability.** Two capabilities for two minerals would split mineral state
across a boundary nothing else cares about, and would give the panel two lookups for what is one
question. Page membership is a display concern and is decided in `sim`, not by where the number
lives.

## D-032 — Fibre is a rolling intake average, not a body store

**Date:** 2026-10-04

Fibre is not absorbed. There is no tissue pool of it, so "fibre body store" has no referent —
and a tank that drains on a timer while every food in the unresearched majority of the table
credits nothing would show a false deficiency to nearly every player.

**Decision:** a 3-day exponentially-weighted rolling mean of daily intake, in grams/day, read
against a configured target (25 g/day, the commonly-cited adult figure). Eating 30 g today does
not "fill" it; it raises the average. That is what a rolling window means and it is why the
number is honest where a store would not be.

The decay constant matches the idiom already used for the micronutrient drains: a
pool/72000-tick figure, because 72000 ticks is three Minecraft days and the target *is* a
three-day mean. Arithmetic goes in `sim` as pure functions; the field lives on `Nutrition`
because it must persist per-player and round-trip NBT.

**Category defaults, and the D-026 problem with them.** The built-in table covers 15 vanilla
foods, so a strict table leaves the reading near zero for almost every meal. The user's answer
was tag-derived defaults — vegetable, fruit, grain or legume gets a default, the table holds only
overrides — which fixes coverage and creates a new hazard: **a tag default is an estimate, not a
measurement, and rendering it identically to a real row is precisely what D-026 forbids.** D-026's
entire argument is that "we did not research this" and "this food contains none" are different
claims.

So estimates carry an `estimated` flag end to end. They are *not* `NaN` — that would discard the
coverage that motivated them — but they are marked, the bar is drawn in the `NOT_MODELLED` grey,
and the tooltip prefixes the figure with `≈`. A measured row and an estimated row are visibly
different claims.

Caveat recorded: vanilla 1.20.1 ships `ItemTags.VEGETABLES` and `ItemTags.FRUITS` but has **no
grain or legume tag**, so those two categories need a tag this mod ships.

## D-033 — Radiation takes the alienation gauge; atrophy takes the protein tooltip

**Date:** 2026-10-04

**Amends D-027**, which reinterpreted H&D's "degree of physical alienation" gauge as accumulated
radiation dose and reported it on the blood panel.

The gauge keeps that meaning. Radiation is a **harm-accumulation** quantity — more is worse,
monotonically — and it was being considered for a bar, which is wrong: H&D's bar rule paints
90+ red as a bad extreme, so it would flag a *healthy* muscle mass of 100 as red and a body with
no radiation at all as fine. The bar rule only makes clinical sense for quantities that are bad
at **both** ends. Radiation is not one of those.

Its original inputs — tumour, cancer, parasite, enderosion — are exactly the accumulating-harm
kind, so the gauge's four icons take radiation tiers and the label becomes "Radiation". Dose below
`EFFECT_THRESHOLD` lights nothing, which is the same threshold `RadiationExposure` already uses.

**Atrophy goes on the protein row's tooltip**, not a bar. It is a *consequence* of protein and
energy deficiency, not an independent quantity — a body with high atrophy and adequate protein
does not exist. Giving it its own bar would let it be high for reasons the player is not being
shown, which is the "display a number with no cause" failure D-019's note about
`isProteinDeficient` already warns about.

**Consequence for the page split.** With atrophy and radiation off the bars, page 1 is five
nutrition rows plus sodium, and the seventh slot stays **empty** rather than being filled with an
unmodelled quantity. A glycogen row was considered and rejected: `Nutrition` has no separate
glycogen pool — `Starvation.phaseOf` keys off `getCarbohydrateFraction() > 0.01`, so carbohydrate
*is* the glycogen reserve and a second bar would show the same number twice.

**Two tabs, not a new layout.** The panel keeps H&D's 1:1 320x210 layout and its seven row slots.
Each page uses all seven; H&D happened to order macros first and micros last, so the tab split
falls out of the existing geometry rather than requiring a redesign. The four LED sprites already
drawn along the top act as the page indicator — light one for bulk, two for trace. That
interaction is genuinely new; the original has no tabs.

## D-034 — Symptom strength is a threshold, not a scale

`symptomStrength` (0..1) scales the whole dehydration ladder; `confusionStrength` (0..1) scales
only the queasiness and multiplies with it. 0 disables the effects but **not** the dehydration —
the panel still reads SEVERELY DEHYDRATED, you just stop feeling sick. The two are split because
nausea is the tier players blame on the mod, while dizziness and weakness read as "I need
water", so they are worth being able to keep.

The uncomfortable part: **`MobEffectInstance` amplitude is an integer at whole levels.** There is
no 40% nausea. Encoding a 0..1 slider by scaling magnitude would either collapse everything below
1.0 to amplitude 0 (a dead slider) or shorten durations, which is a different thing wearing the
same name. So strength decides *whether a tier is reached*, amplitude-1 effects dropping out
before amplitude-0 ones. The slider has fewer distinct steps than it appears to; that is stated in
`SymptomScaling`'s javadoc and pinned by tests so nobody "fixes" it into a lie.

`openWater` sickness and drink-item sickness both route through `DrinkEffects.applyIllness`. They
were two inline blocks, and leaving the open-water one ungated meant the slider could not stop
nausea from pond water — you could only stop being sick while parched.

## D-035 — Drinks are a configured list; capacity is a per-stack charge count

`drinkItems` is a flat `id;key=value` list so a pack author can add a drink without touching
Java (Forge's `defineList` is strings, not objects; a variable number of config sections is not
expressible in a `ForgeConfigSpec`).

**Capacity is read as charges on the stack, not as a multiplier.** The alternative — a per-item
constant scaling one drink — cannot express a canteen you have to refill, and it leaves water
purification nothing to act on. See D-036.

Two parsing decisions worth keeping: an **unknown key is an error, not a warning**, because
silently ignoring `hydrtion=30` leaves a config that looks applied and a game where it is not; and
a **bad entry is skipped individually** rather than failing the list, because one typo must not
delete every drink in the pack.

**`potion=` is mandatory on `minecraft:potion`.** Every drinkable potion in 1.20.1 is that one
item id with the variant in NBT, so an entry without it matches water, healing and night vision
alike and hands out water for all three. Refusing to parse is the only safe reading of an
ambiguous intent.

`waterBottleHydration` was **removed** rather than left in place: once `drinkItems` exists it is a
second config for the same value that silently does nothing.

## D-036 — Water purification: groundwork only, purity is a config value

`DrinkDefinition.purity` (0..1) already drives the illness roll as `base * (1 - purity)`, and
`purity=1.0` skips the roll entirely rather than merely making it unlikely. That is enough for a
pack author to ship a "boiled water" item today.

What is **not** built, in order of what has to come next:

1. per-stack purity in NBT alongside `charges` — untreated water travels with the container;
2. a treatment action (boiling over a fire, a filter, a still) that writes it and costs fuel;
3. source and weather dependence — stagnant < running < rain < boiled;
4. disease that outlives the drink (a waterborne illness with its own incubation), which is the
   actual payoff: purification currently only removes an immediate nausea roll.

Deliberately linear in impurity rather than multiplicative against the base chance, so "how risky
is untreated water" and "how treated is this item" stay independently readable.

## D-037 — The nutrient screen maps rows by translation key, not by list index

The screen reads a `BloodPanel` snapshot whose macro list is **not fixed length**: `BloodPanel.from`
appends the hydration row only when it was handed a `Thirst`. So fibre and sodium are at indices 4
and 5 in a sample with hydration and 3 and 4 in one without. Index-based mapping reads the wrong
quantity in one of those cases, which is worse than reading nothing — a bar labelled FIBRE showing
sodium is a fabricated result.

Each `BloodPanel.Row` already carries its own translation key, so the screen builds a
key→row map and each page slot declares which key it reads via `panelKeyFor`. `PAGES` stays purely
presentational; a slot with no key (vitamin C/D) stays `NaN` and draws an empty track.

Consequence: page 1's MOISTURE, DIETARY FIBER and INORGANIC SALT rows, previously left blank
because only macros 0–2 were wired, now fill in. That is data flowing into the existing layout, not
a geometry change.

Separately, a not-modelled row and a real `0` reading are different states and must stay
distinguishable: NaN draws no bar and a muted label, 0 draws the red low bar. Rendering an absent
store as zero is the "fabricated result" failure `BloodPanel` already avoids on the record.

## D-038 — The nutrient panel is three pages; unmodelled nutrients render as placeholders

**Date:** 2026-10-06. **Amends D-033**, which specified two tabs.

The screen is now three pages of seven slots, matching a requested taxonomy:

1. **Macronutrients, hydration and electrolytes** — protein, saccharides, fats and oil,
   moisture, sodium, dietary fibre, energy.
2. **Minerals and trace elements** — iron, magnesium, potassium, calcium, phosphorus, zinc,
   iodine.
3. **Vitamins** — thiamin, folate, B12, vitamin C, vitamin A, vitamin D, vitamin E.

The two-tab decision was overturned deliberately, not by drift. Page membership remains a display
concern decided here, exactly as D-031 and D-033 said; this only changes how many pages there are.

**The placeholders, and why they are not fake bars.** `Micronutrients` still tracks five stores
(iron, folate, B12, thiamin, sodium). Ten of the twenty-one rows above name a nutrient with **no
store, no unit, no capacity, no drain and no food-source column**. There are only two ways to draw
them and one is a lie:

- a bar reads as "this body has a store of X". These bodies do not. Drawing a full or zero bar
  would fabricate a measurement, which is the exact failure D-026 and D-037 forbid.
- Therefore every unmodelled nutrient resolves to `NaN` and renders as **not modelled** — empty
  track, muted label, `not modelled` tooltip. `panelKeyFor` returns the key for every row; a key no
  `BloodPanel.Row` carries simply misses the map.

This leaves the gap **visible instead of hidden**. A nutrient graduates out of placeholder state
only when its **store and its food-source column land in the same slice** — a store that drains
with nothing crediting it makes every player deficient, which is worse than the honest gap.

**Energy is derived, not stored.** It is `4 kcal/g protein + 4 kcal/g carbohydrate + 9 kcal/g fat`,
computed in `BloodPanel.from` at snapshot time, with capacity the same sum over the maxima. It is
not a capability field: a separate energy store would immediately disagree with the three macros it
is summed from, and this model's carbohydrate pool *is* its energy reserve (D-033), so there is
nothing a fourth store could add.

**Disease-model direction (target, not built).** The point of these nutrients is that *diseases
result from their deficiencies*. The current `Micronutrient` carries one syndrome string per
nutrient, so iron, folate and B12 each hand-name anaemia independently — a flat shape that cannot
express a shared, multi-cause, compounding syndrome. The target is a **syndrome entity that
nutrient deficiencies feed**, with severity aggregated across causes. That is recorded now so the
next nutrient is not scattered across the wrong model; building it is its own slice.

**Icons are reused, not generated.** Only `vitamin.png` and `inorganic_salt.png` are reusable at
25x25; there is no art for the new minerals and vitamins, and energy borrows the saccharides glyph
because carbohydrate is the energy reserve. Generating recognisable mineral glyphs by hand is a
content task, not a code one; real art lands separately. See `NutrientScreenResourcesTest`, which
pins that every reused sprite exists.

## D-039 — Vitamin C is the first nutrient to graduate out of placeholder state

**Date:** 2026-10-06. **Applies D-038's graduation rule:** a nutrient leaves the placeholder rows
only when its store and its food-source column land in the same slice. Vitamin C is that slice.

**Why vitamin C and not calcium.** Asked to graduate one of the two, calcium lost on a concrete
basis: its only plausible vanilla source is `minecraft:milk_bucket`, which the food composition
table does not row (it is a *drink*, routed through `DrinkParser`'s config list). Graduating
calcium would have meant either landing a store with no food column — the exact trap D-038's
exit condition exists to prevent — or expanding every milk-consuming path in the same slice.
Vitamin C's sources (apple, melon, sweet berries, glow berries, cactus, potato, golden apple,
golden carrot, plus measured zeros on every meat, egg and grain) are all rows the composition
table already carries, so the store, the column and the panel row land together. It also supplies
genuine `0.0` measurements — the D-026 distinction the new column exists to make visible — and
its syndrome (scurvy) needs no disease entity.

**What landed.** One commit, one nutrient:

- `Micronutrients.VITAMIN_C` — one milligram store (`DEFAULT_MAX_VITAMIN_C = 90`, the adult
  RDA, sized by the same pool/72000 three-day drain convention as the other micronutrients).
- A per-nutrient `drain(Micronutrient, double)` replacing the five-argument positional
  `drainBase`, which could not absorb a sixth nutrient without a middle-of-the-list swap
  hazard; the call sites now name the nutrient.
- Config pair (`maxVitaminC`, `vitaminCDrainPerTick`) next to the thiamin pair.
- The food column: `NutritionValues.Values` widened from ten to eleven values, with **one
  full-row shape** — no overload that silently defaults the new column, because two overloads
  differing by one double in the middle of the argument list is exactly how sodium gets read as
  vitamin C.
- Datapack key `vitamin_c` on the loader; the tooltip, palette and drink-DSL keys; the panel row
  in `MICRONUTRIENT_ORDER` and lang; the blood-test scan now reads its vitamin LED by
  translation key instead of list index so a future mineral row can never feed it.

**Measurement rules the column pins.** Muscle meat, egg, bread and grain record `0.0` vitamin C —
a measurement, because the composition tables say so — while `pumpkin_pie` stays `NOT_MODELLED`
even though every other baked good records zero: its pumpkin is a real source and baking destroys
an unknown fraction, so zero would be an assertion nobody measured. `GLOW_BERRIES` carries
`sweet_berries`' figure, and golden apple/carrot inherit their base produce, matching what their
sodium and fibre rows already do.

**What this does not decide.** B12's `unit()`-vs-stored-amount mismatch (it reports `µg` while
the store is milligrams) was noticed and left out of scope — fixing it changes displayed values
and formatting tests beyond this slice. The syndrome-entity disease model D-038 records as target
is still not built; vitamin C's syndrome string is data, same as the other five.

## D-040 — Vitamin A is the second nutrient to graduate out of placeholder state

**Date:** 2026-10-06. **Applies D-038's graduation rule and D-039's template:** store + food
column + panel row in one slice. Vitamin A is the second slice.

**Why vitamin A and not D or E.** Asked for a second graduation, the other vitamins lost on
concrete grounds. Vitamin D's real source is sunlight, which this mod does not simulate — a store
that drains indoors with no daylight mechanic would pressure every player anywhere, and adding the
sun mechanic is a feature, not a row. Vitamin E's only plausible vanilla source with a real figure
is wheat germ, which the composition table does not row at a meaningful serving. Vitamin A's
sources (carrot, golden carrot, melon, pumpkin pie, egg, salmon, cod, beetroot) are all rows the
table already carries, and carrot is the icon source for the examination table's labels.

**Units: milligrams of RAE.** The adult RDA is 900 µg retinol activity equivalents; the store is
`DEFAULT_MAX_VITAMIN_A = 0.9` mg, `0.9 / 72000` drain — the same three-game-day convention as
every other pool, with the fat-soluble storage documented in the constant's javadoc rather than
hidden. The food table converts its published µg figures to mg at the boundary, so the panel and
tooltip read "mg" like the other vitamins and no fourth unit enters the model. That conversion is
the same table-side shape B12 uses; B12's *displayed-unit* wart (reported `µg` against an mg
store) remains out of scope.

**Why no excess ceiling.** Hypervitaminosis A symptoms require preformed retinol (liver, organ
meats); every vitamin A source in vanilla is provitamin-A carotene, which is not the toxic form —
and the mod's only ceiling today is sodium's toxicity ceiling (D-031). The store is therefore
deficiency-only, exactly like the other five milligram stores. A modded retinol-rich source would
need the ceiling path, not the other way round; none exists in vanilla.

**Measurement rules the column pins.** Muscle meat, white potato, wheat, bread and baked goods
record `0.0` — the composition tables say so. Egg, salmon, cod and beetroot carry small real
figures (`0.01`–`0.04`). Produce whose A is real but below the table's `0.01` mg rounding (apple,
sweet/glow berries, cactus, golden apple) stays `NOT_MODELLED` rather than asserting a zero that
is merely small — the D-026 discipline, one column later. `GOLDEN_CARROT` inherits carrot's 500 µg
exactly as it inherits sodium and fibre. **Pumpkin pie is the row where A and C part ways:**
unmodelled for C in D-039 because baking destroys an unknown fraction of it, modelled for A here
because cooking *liberates* carotene — the pie finally has a vitamin in this table.

**What landed, and the comment fix.** Sixth milligram store (seventh overall with gram-stored
sodium), config pair (`maxVitaminA`, `vitaminADrainPerTick`), `Values` widened to twelve fields
with the same one-full-row-shape rule, loader key `vitamin_a`, tooltip/palette/drink-DSL keys,
`MICRONUTRIENT_ORDER` now six micronutrient rows, and the scan LED key set. The RDA comment block
on the constants — which mis-stated the iron, thiamin and vitamin A daily figures — was corrected
in the same edit; it had shipped wrong in the original placeholder slice and should have been
caught at D-039.

**What this does not decide.** The syndrome-entity disease model (D-038) is still not built; the
deficiency-only shape is data. A retinol-rich modded food would need a ceiling decision, deferred
until one exists.

## D-041 — Vitamin D graduates on a sunlight mechanic; vitamin E graduates early, flagged berries-only

**What was asked.** After D-039 (C) and D-040 (A), the user ordered the third and fourth
graduations in one slice: "add d and its sunlight mechanic, add e anyways, flag no vanilla
source, and note down that compatibility with farmers delight and butchery mod should cover
this" — then amended "and the berries as a source of vitamin e".

**Why D graduates on sunlight, not food.** Real vitamin D is a hormone made in the skin from
UVB; diet is a minority contributor, and the vanilla table cannot honestly carry it — every
real food-D figure except oily fish is below the table's `0.01` mg rounding. So D becomes the
first store whose source column is not the food table: `NutritionEvents` credits
`vitaminDSunlightPerTick` (default `3 * drain`, so half a day outdoors balances a full day's
drain, a full day tops the store) whenever the player is in day, under open sky, and not in
rain — `level.isDay() && !level.isRaining() && level.canSeeSky(position)`. Night, clouds and
ceiling each block the dose. The store is magnesium-scale small (`0.015` mg = 15 µg RDA) but
uses the same pool/72000 three-day drain convention; the realistically-wrong timescale (real D
is fat-soluble and lasts weeks) is documented on the constant rather than built around. The
sunlight path is server-tick integration, not JUnit-testable, and is recorded as such.

**Why E graduates at all.** E has no vanilla food supply worth naming — sweet/glow berries are
the pair (0.6 mg per serving, a blueberry-class figure), the only rows that survive the table's
rounding. The user said to graduate it anyways with the source flagged, and the flag is
structural: every other row stays `NOT_MODELLED` for E rather than asserting a zero (D-026),
so a diet without berries reads deficient in E by design. The deliberate-deficiency trade is
the point — an E store that never dipped would be dead UI.

**The Farmer's Delight / butchery compatibility note.** The user's instruction is recorded as a
decision: when FD/butchery compat packs land, their foods are expected to carry D and E through
datapack `nutrition` files (oily fish, egg yolk, and plant-oil-heavy foods for E), where the
table's NM state means any datapack value is a net positive rather than a correction of a wrong
zero. No compat work is scheduled in this slice; the loader keys `vitamin_d` and `vitamin_e`
already exist for it.

**What landed.** Eighth and ninth stores (seventh and eighth milligram stores), config pairs
(`maxVitaminD`, `vitaminDDrainPerTick`, `vitaminDSunlightPerTick`, `maxVitaminE`,
`vitaminEDrainPerTick`), `Values` widened to fourteen fields with the same one-full-row-shape
rule, loader keys, tooltip/palette/drink-DSL keys, `MICRONUTRIENT_ORDER` now eight micronutrient
rows, the scan LED key set, and every page-3 vitamin row on the screen now resolves to a real
store. Food data: D = salmon/cooked salmon `0.01` mg only; E = sweet/glow berries `0.6` mg only.

**What this does not decide.** The syndrome-entity disease model (D-038) is still not built;
deficiency strings remain data. The deliberate E deficiency needs gameplay encouragement (berry
farming) that is content, not model. A retinol-style excess ceiling for E remains out of scope
for the same reason as D-040: not reachable by eating vanilla food.

## D-042 — The six minerals graduate in one slice; iodine is flagged like E, calcium is the hard mineral

**What was asked.** After D-039 (C), D-040 (A) and D-041 (D+E), the user ordered the remaining
six placeholder mineral stores to graduate together: "add the minerals" — magnesium, potassium,
calcium, phosphorus, zinc and iodine, the last page-2 rows.

**Why one slice for six.** The minerals are the same shape as C and A — plain food-column stores
with no mechanic (the D exception) and no flag (the E exception) — so there is nothing to
sequence; they graduate as a set and close the placeholder era entirely, which both the screen
javadoc and the two scan LED key sets (vitamin vs mineral) had been anticipating since the
keyed-read fix in D-039.

**Iodine is flagged like E, not guessed.** Terrestrial iodine is a soil story — a table figure
would be asserting a regional soil chemistry that vanilla has no place to express. So the iodine
column carries only sea fish (cod/cooked cod `0.1` mg, salmon/cooked salmon `0.03` mg) and egg
(`0.02` mg); every other row stays `NOT_MODELLED`, the D-026 discipline applied structurally
exactly as E in D-041 — including spider_eye, whose all-zero row keeps real zeros for the legacy
measured columns (C, A, Mg, K, Ca, P, Zn) and goes NM for the flagged column (D, E, I). A
fish-free, egg-free vanilla diet credits no iodine and reads deficient by design. The
FD/butchery compatibility note from D-041 extends here: iodized foods, seaweed and dairy are
expected to carry iodine through datapack files.

**Potassium is deficiency-only, not excess-only.** The fourteen milligram stores get no excess
ceiling (see `excessSeverity`): their real-world excesses — hyperkalaemia, hypercalcaemia,
nephrocalcinosis — are clinical-state conditions that vanilla food cannot reach, whereas the
body's own capacity clamps the store. Potassium's RDA is the largest default (`3400` mg), which
is why its config cap is `10000.0` rather than the `1000.0` used by zinc and iodine and the
pre-D-042 caps. Deficiency still matters and still flags: the ramp begins at 20% of the pool, so
one potato (12.4% of the K RDA) sits below onset without being diseased, one apple (3.1%) is
diseased.

**Calcium is the hard mineral.** One egg is 6% of the 1000 mg RDA; no vanilla single serving
comes close to crossing the 20% onset, so calcium deficiency lights early and thrives on a
no-dairy, no-fish vanilla diet. That is the honest reading of the table, not a balance bug — and
it is the strongest compatibility argument yet for the datapack channel: dairy, bones and
leafy-greens compat foods are expected to be the calcium fix.

**What landed.** Stores ten through fifteen (fourteen milligram stores plus sodium), the last six
constant/javadoc/enum triplets (all deficiency-only syndromes, alphabetical order Mg/I/K/P/Zn
between thiamin and vitamin C), six config pairs with the caps above — which closes the
placeholder era: every row on both nutrient-screen pages and both scan LED key sets now resolves
to a real store, the `Inorganicsalt` LED aggregates the seven mineral rows and the `Vitamin` LED
the seven vitamin rows, and `None`/3-arg rows still carry no claim. Food data: published
magnesium/potassium/calcium/phosphorus/zinc figures on all 31 rows (wheat 126 mg Mg, potato 421
mg K, egg 56 mg Ca, beef 194 mg P, cooked beef 7 mg Zn as the coordinated highs), iodine only on
the five flagged rows.

**What this does not decide.** The syndrome-entity disease model (D-038) remains unbuilt;
deficiency strings stay data. The clinically-named excesses are documented as future clinical-state
work, not store ceilings. Dairy in vanilla remains undecided — the datapack channel is the
intended route, as with D-041.

## D-043 — ImmersiveHealth depends on ImmersiveCore; the dependency is mavenLocal, not composite

**What was asked.** Uncommitted in-flight work made this mod consume the sibling
ImmersiveCore project — bleeding publishing on Core's event bus, the stamina provider
registration bridge, the capability-token shim, and a port of 16 Survival Instinct
medical items. The tree did not compile (22 errors). The user's order: finish everything
— land the ImmersiveCore migration green, THEN build the micronutrient syndrome entity
this record's heading implies.

**Why the sibling repo had to be touched at all.** Core's gradle.properties was a copy
of the ImmersiveGear scaffold: `mod_id=immersivegear`, version `0.0.1`, group
`com.haephestus.immersivegear`, a Day44 license comment pointing at a THIRD_PARTY file
that does not exist and an ADR that lives in another repo's vault. The Java side declared
`MOD_ID = "immersivecore"`, so the built mod would have registered as the wrong mod id
against a mods.toml that demanded `immersivecore` — a runtime dependency failure waiting
for the first `runClient`. Core also contained an ImmersiveIds class that had never
compiled: a record header with accessor-style syntax (`record IdRecord(String modId(), String name())`),
a 3-arg constructor that discarded the Type so validation silently skipped everything
(404-class bug: the whole feature existed but never validated), LOGGER.fatal on an slf4j
Logger (no such method), and — the loader — a subclass of DeferredRegister whose
constructors are private in Forge 47, so the tracking-in-register design was
architecturally impossible, not just unfinished. All fixed in the Core repo (commit
7fa652d) because nothing in IH could make Core compile.

**Why mavenLocal and not a composite build.** `includeBuild` with a nested multi-module
layout was necessary for `project(':name')` to resolve; an included build's ROOT project
is not addressable by name, and Core has no subprojects. The documented root-project
substitution (`substitute module(...) using project(':')`) fails differently and worse:
FG's deobf pipeline chases the substituted project's own minecraft dependency
(`forge:1.20.1-47.0.19_mapped_official_1.20.1`) into IH's remap resolution — Core's
entire FG environment leaks into IH's build. `mavenLocal` + `fg.deobf("com.haephestus.immersivecore:immersivecore:0.1.0")`
is the classic sibling-mod route: Core publishes (new `maven-publish` block), IH consumes.
Cost: a Core change needs `publishToMavenLocal` before IH sees it — acceptable at this
stage, noted in both build files.

**Why the 16 items are not left as staged shells.** The port added 16 `staged(...)`
registry entries AND 16 `content.instinct` item classes — the classes were dead code,
with the four food items (chocolate_bar, milk, tomato_soup, orange) carrying real
`Foods.*` nutrition that never appeared in the game. "Port the items" means the items in
the registry ARE those classes; wired via a new `instinct(name, Supplier)` helper.
The 61 pre-existing staged items keep their documented no-behaviour stance; the 16
ported items now instantiate their real classes, and the ModItems class comment now says
"remaining 50 gameplay items".

**How the compile errors fell.** One root cause (no Core on the classpath) plus three
self-inflicted wounds in the in-flight work: 17 new files declared package
`com.haephestus.immersivehealth` (lowercase h) where the project uses
`com.haephestus.immersiveHealth` — indistinguishable in a Windows checkout, a different
package on Linux, which is why `content.Foods` "could not be found" for its importers —
fixed to the project casing; a `event.player instanceof Player player` pattern on an
already-typed `Player` (javac rejects APT): now a plain assignment; and missing Players
import. HealthApi's two "method does not override" errors were the same missing-package
cascade (IStaminaProvider unresolvable), not signature mismatches — Core's
`registerStaminaProvider(IStaminaProvider, String)` and `declareProvider(String, Capability<?>)`
match the calls exactly.

**What landed.** IH: `implementation fg.deobf("com.haephestus.immersivecore:immersivecore:0.1.0")`
+ mavenLocal repo; bleeding publish (`ImmersiveEventBus.post(new BleedingEvent(player, bleeding, intensity))`)
on the Forge bus each END tick with intensity as the fraction of bleeding-capable wounds;
stamina provider + capability-shim registration in commonSetup; the three registries
constructed via `ImmersiveIds.register(...)`; the 16 items wired; mods.toml's mandatory
`immersivecore [0.1.0,)` dependency now resolvable. Full suite: 180 tests, 0 failures.
Core: identity fixed, ImmersiveIds compiles and actually validates (Type now carried;
enum values carry their registry key; unvalidated registries are skipped explicitly),
publish block added, commit 7fa652d.

**What this does not decide.** `ImmersiveCapabilities.declareProvider("immersivehealth", STAMINA)`
records an intent mapping that nothing in the family reads yet; the real cross-mod
capability exposure — registering Core's STAMINA token on players, so
`ImmersiveCapabilities.get(player, STAMINA, "immersivehealth")` returns IH's stamina — is
a later slice. Core's `itemLocation`/`blockLocation`/etc. hardcode the `"immersive"`
namespace (the register helper is modid-correct, the lookup helpers are not); not
exercised by IH, left for a Core slice. The Gear-stale `mod_id` was fixed, but Core's
mods.toml description still describes soft-dep probing and the movement/stamina pipeline
generously — this repo does not depend on those claims. FG's `reobfJar` produced no
mapping change for 1.20.1 official-mapped output, so the mavenLocal artifact is the raw
official-mapped jar and `fg.deobf` remaps it consumer-side; if a release ever ships
Core's jar, that question gets revisited with a real mapping pipeline.

## D-044 — Micronutrient deficiencies act on the body as syndromes, aggregated by fuzzy-OR

**What was asked.** D-038 named four un-wired malnutrition consequences — muscle
weakness, metabolic depression, anaemia/hypoxia and B1 neuropathy — and recorded them
as data-only: the panel could read "iron deficient" but nothing in the sim changed
behaviour because of the deficiency. This record wires the acting layer.

**Why a syndrome entity rather than per-store effects.** Each store's own syndrome
string names a consequence (iron = "anaemia", folate = "anaemia", B12 = "anaemia and
neuropathy", magnesium = "cramps, fatigue"), so the same body condition is produced by
several stores at once. A per-store effect would apply two 0.5-severity anaemias as two
separate effects; a max() would hear only the loudest store and ignore that the body has
two failing systems. The entity aggregates its causes first (fuzzy-OR,
`1 - product(1 - s_i)` over the per-store `deficiencySeverity` ramps — bounded at 1,
never sums past it, never ignores a quieter cause) and then maps the aggregate to exactly
one effect. Three syndromes exist: WEAKNESS (Mg, K, P — salts whose strings all name
weakness → vanilla WEAKNESS), METABOLIC_DEPRESSION (thiamin → MOVEMENT_SLOWDOWN: a body
running down), and ANEMIA (iron, folate, B12 — anaemia is anaemia → MOVEMENT_SLOWDOWN:
hypoxia is lethargy and pallor).

**Why only three, and why honest proxies.** The D-038 todo named four consequences; the
fourth, B1 neuropathy, has no honest vanilla proxy — no effect in vanilla is nerve
damage — and borrowing one would be the D-026 lie this mod has already refused to tell.
The other eleven stores stay display-data on purpose, per store: scurvy (C), rickets (D),
goitre (iodine), osteoporosis (calcium), poor healing (zinc), night blindness (A) and
ataxia (E) are not "a slow player" or "a weak player". No other vanilla effect is an
honest proxy either. Those are clinical-state work (Tier C), not effect-borrowing.

**Why the sim holds lazy effect suppliers.** `MobEffects` values only exist after the
game bootstraps its registries — true in a running game, never in the unit-test
environment (the first run proved it: `Attributes.register` throws
`Not bootstrapped` at enum-clinit). The sim layer is deliberately registry-free at
class-load time — that is exactly why the suite's pure-sim tests never needed a
bootstrap. The enum declares the mapping as a `Supplier<MobEffect>` and resolves on
first use, so the entity stays unit-testable without dragging the whole registry into
the tests.

**How severity becomes an effect.** Mirroring the thirst ladder: syndrome severity →
amplifier (0 below 0.5, 1 at 0.5+) → `MobEffectInstance(effect, 200 ticks, amplifier)`
re-applied every tick in `NutritionEvents.onPlayerTick` (a fixed duration means recovery
is automatic — the pass simply stops renewing), gated by `SymptomScaling.applies` so a
new `micronutrientSymptomStrength` slider behaves exactly like `symptomStrength`: 0.0
disables the effects entirely while stores keep draining and the panel keeps reading;
any positive strength keeps the amplifier-0 tier; amplifier 1 needs full strength.
One slider, not three — the original D-038 intent.

**What landed.** `sim/NutritionSyndromes` (the entity: severity, amplifier, worstSeverity
readout), the three syndrome constants with their causes/effects/200-tick durations, the
`micronutrientSymptomStrength` config, the symptom pass in `NutritionEvents`
server-side END tick, and 7 tests pinning the boundaries: full body silent, single-cause
depletion to 1.0, fuzzy-OR 0.5∪0.5→0.75 not 0.5 or 1.0, onset-exclusive no-op, the 0.488
vs 0.68 amplifier boundary, unwired stores leaking nothing, worstSeverity as the max.
Suite: 187 tests, 0 failures.

**What this does not decide.** Notification of the loudest syndrome on the examination
panel is not wired (the panel is drawn by hand pending art; `worstSeverity` exists for
the future sneak-readout). Neuropathies (B1, B12) stay data-only. Toxicity/excess
syndromes remain future clinical-state work (D-042's excess story is separate). Sodium,
with its two-sided deficiency/excess story, still has no syndrome row. The slider's
balance (a full 1.0 default) is the first balance pass, not the last.

## D-045 — The dev client cannot consume the raw Core jar; dev runs stage the mapped artifact into run/mods

**Symptom.** `runClient` dies before the main menu with `NoSuchMethodError:
net.minecraft.commands.Commands.m_82127_(java.lang.String)` thrown from
`ImmersiveCoreCommands.register`. `m_82127_` is the SRG name for `Commands.literal`; the
runtime `Commands` class is named (`literal`), so the caller was SRG-named. Reproduced on
every attempt, single-handedly blocking the D-043 integration from being playable.

**Root cause.** FG6's dev client loads mavenLocal mod jars RAW — there is no
classpath-replacement to the deobf artifact for local repositories (that replacement
exists for central coordinates, which is why GeckoLib never exhibits this). The load-time
class transformer FG registers for dev runs does NOT remap SRG→named for such jars. This
was verified exhaustively:
- classpath delivery (`implementation` raw): raw jar loaded, transform no-op, crash.
- `--refresh-dependencies`: m2 content replaced with the mapped jar; runtime STILL loaded
  an SRG-referencing class (`#181` dedup label, stale resolution), crash.
- mods-folder delivery (`compileOnly` + raw SRG jar in `run/mods`): the folder transformer
  also no-ops on the SRG refs, crash.
- The mapped jar (produced by consumer-side `fg.deobf` into the deobf dependency cache)
  loads fine — the class references `literal`, the transform is a harmless no-op, the
  client boots. That is the fix.

**Decision.** ImmersiveCore's published artifact stays RAW (SRG) — production form,
D-043 untouched: the mystery of "what should consumers receive" is settled by
"exactly what Core publishes, unchanged". The dev-run problem is solved entirely on the
consumer side, in IH:
- `compileOnly fg.deobf(...)` gives javac/tests the dev-named classes (FG derives the
  mapped artifact in IH's own cache) while keeping the RAW jar off every runtime path.
- A `stageCoreRuntimeJar` Copy task copies that same mapped artifact into `run/mods/` and
  all dev runs (`runClient`, `runServer`, `gameTestServer`) depend on it.
- run/mods now holds a NON-production artifact. That file is a dev staging area and must
  not be committed; any consumer that wants the same dev-runtime treatment for Core
  repeats the same two lines.

**Why not fix Core instead.** The in-Core approach (publish a deobf'd artifact) fails
twice: file-based `fg.deobf(files(jar.archiveFile))` mutates FG's bundled deobf repo,
which is locked by FG's own configuration in the same build (`Cannot mutate content
repository descriptor BUNDLED_* after repository has been used`) — module-coordinate
deobf does not have this conflict, file-based does. And a separate remap pipeline in Core
would duplicate what every consumer's `fg.deobf` already does for free. Consumer-side
staging is fewer moving parts and keeps Core's publication honest.

**What this does not decide.** The production distribution pipeline for Core (central,
modrinth, or otherwise) remains D-043's "future concern" — when it exists, it ships the
raw jar through a proper reobf userdev flow. The run/mods jar being dev-mapped means a
Core change requires `publishToMavenLocal` (raw) then re-staging (automatic via the task
dependency) before dev runs pick it up — version bumps change nothing about this
mechanics, they only force consumers to re-resolve.

## D-046 — The 16 ported Survival Instinct items are reachable in the creative tabs; tab drift is now enforced at client setup

**Symptom.** The D-043 port registered the 16 Survival Instinct items (12 medical shells,
4 food) in the item registry, but no creative tab listed any of them. They existed only
via `/give` — invisible until a player reported a missing icon, exactly the failure
`IHContentChecks` was written to catch.

**Root cause.** The items were added to `ModItems` (the registry) but never to either tab's
`displayItems`. The working/staged split is maintained by hand — one line in ModItems, one
line in a tab list — and the guardrail that was supposed to catch that drift,
`IHContentChecks.verifyTabs`, had **no caller**. It was dead code from the start: nothing
invoked it, so "registered but in no tab" was never asserted.

**Decision.** Two parts, both on the client/display side — no registry changes:
- The 16 items join the tabs by the same rule as everything else. The four food items
  (chocolate_bar, milk, tomato_soup, orange) are consumable with real nutrition
  (`Foods.*`), so they are working content and go in the `hospital` tab. The twelve
  medical items carry real classes but no behaviour yet, so they are exactly the
  "not yet working" content `staged` exists for — they go there, and promote one by one
  as their effect wiring lands.
- `verifyTabs` is wired into client setup (behind `enqueueWork`, with the block/screen
  registrations), and its invariant now admits a `hidden` set: the two tab icons are
  registered items that exist only to be referenced by the tab icon stacks, never picked
  up, and the check must not flag them. The tab lists feed the check directly, so the
  check verifies the actual display contents rather than a second copy.

**Why hidden, not "just register fewer items".** A CreativeModeTab icon renders an
ItemStack; the tabs already use purpose-built icon sprites (`tab_icon_hospital`,
`tab_icon_staged`) and those must be registered items regardless of whether a player can
obtain them. Explicitly listing them in the check is the honest version of an exclusion.

**What this does not decide.** The four food items carry vanilla `Foods.*` nutrition; a
row in IH's own nutrient/hydration tables (`NutritionValues.byKey`, default drink items)
is a separate slice and deliberately out of scope here. The stale class comment claiming
`IHContentChecks` asserts lang keys was corrected — it asserts tab membership only.

## D-047 — The 16 ported Survival Instinct items get flat upstream item assets and lang keys

**Symptom.** After D-046 made the 16 ported items reachable, every one rendered as the
red/purple missing-model checkerboard in the creative tabs.

**Root cause.** The D-043 port registered the 16 items with **no item assets at all** — no
`models/item/*.json`, no `textures/item/*.png` — and no `item.immersivehealth.*` lang keys.
The items had real classes and (for the four food items) real `Foods.*` nutrition, but
nothing that resolves a sprite. They were invisible before D-046, so the gap had never been
visible; D-046 exposed it and the client's `ModelBakery` logged `Unable to load model:
'immersivehealth:<name>#inventory'` for all sixteen.

**Source of truth.** Upstream `survival_instinct-1.0.2-forge-1.20.1.jar`, present locally
in the Day44 modpack and in `ImmersiveGear/sample mods/`. Its item names match IH's registry
names (that was the point of the D-043 naming), so the assets port name-for-name.

**What upstream actually ships.** Three of the sixteen are plain `item/generated` models
(`orange`, `chocolate_bar`, `alcohol_wipes`). The other thirteen use MCreator
`custom/<name>` element models — extruded pseudo-3D shelf models, 4–9 KB of elements each,
built on `survival_instinct:block/*` textures. The sprite files also carry upstream naming
quirks: `antibiotic.png` (singular) for `antibiotics`, `medkit.png`/`medkit_survival.png`
for `medkit_bag`/`survival_medkit`, the `adrenaline_inyector.png` typo, and shared sprites
for `morphine_injector` (uses the syringe sprite) and `homemade_bandage` (uses `bandage`).

**Decision.** Port flat, house-consistent assets for all sixteen:
- `models/item/<name>.json` = `item/generated` with `layer0` at IH's own registry name.
  This is exactly the convention the 61 staged items already state ("all 61 use vanilla
  item/generated, no geo"), so the 16 now render the same way as the rest of the port.
- The sprite each model references is copied from upstream into
  `textures/item/<name>.png` under the IH registry name, duplicating shared sprites where
  upstream reused one (`morphine_injector`, `homemade_bandage`, `adrenaline_injector`).
- Display names are mirrored from upstream `en_us` (including "Disinfected Bandages" for
  `bandage` and "Painkiller" for `analgesic`) and added alphabetically to IH's `en_us.json`.

**Not ported: the MCreator `custom/*` models.** They depend on MCreator's custom model
loader classes shipped inside the upstream jar. Importing a mod's runtime model loader to
reproduce a pseudo-3D look is not something IH does; if the 3D presentation is ever wanted,
it belongs on IH's own GeckoLib pipeline (the same machinery the ported H&D blocks already
use), not on borrowed MCreator plumbing.

**What this does not decide.** 3D fidelity for these items (flat sprites for now); the
upstream `block/*` textures are unused; `zh_cn.json` is not populated for these sixteen —
a missing zh key falls back to `en_us` at runtime, matching the file's existing partial
translation coverage.

## D-048 — Water-borne is a route, not a cause; the disease owns its seed chance, not the nausea roll

**Context.** The disease framework needed its first route-specific diseases. The request was
cholera and dysentery — both caught from drinking contaminated water. The tempting shortcut is a
new `Cause.WATERBORNE`: "where you catch it from" feels like a reason to be treated a certain way.
It is not. A cause is the *agent* axis, and that is what decides treatment; two water-borne
diseases can be bacterial, viral or parasitic and answer to different treatments.

**Decision — the taxonomy.** Route and cause are separate axes:
- The route is `Exposure.Kind.CONTAMINATED_DRINK` (already declared in the enum). `accepts()` is
  where a disease says "this is a route that is mine."
- The cause stays the agent class. Cholera and bacillary dysentery are both `Cause.BACTERIAL`, so
  both inherit antibiotics + antiseptic with no special-casing. A future typhoid is likewise
  bacterial; hepatitis A and norovirus are `VIRAL`; giardia is `PARASITIC` — all on the same route.
- No `Cause.WATERBORNE` is added. Creating one would make "water-borne" and "bacterial" overlap,
  which is precisely the flat, un-reasonableable taxonomy the framework exists to replace.

**Decision — dysentery is bacillary, not amoebic.** It is modelled as `Cause.BACTERIAL`.
Amoebic dysentery belongs to `Cause.PARASITIC` and would need its own subclass and treatment
class. Adding it now would make one disease name answer to two causes at once, which the framework
cannot express and should not be bent to express. When `PARASITIC` gets its exemplar, an amoebic
variant is the natural one.

**Decision — the exposure is decoupled from the acute-nausea roll.** Both drink paths emit the
`contaminatedDrink` exposure and let the *disease's* `seedChance` decide, rather than gating the
emission on `DrinkEffects`' existing sickness roll. The first cut of this slice did gate on it;
that was wrong and was reverted. Rejected alternative and why: an earlier attempt had
`DrinkEffects.apply` return "the queasiness fired" and only then offered the drink to the disease
model. It is a footgun — a pack that sets `DIRTY_WATER_SICKNESS_CHANCE = 0` to silence the nausea
effect would *silently disable water-borne disease*, a hidden cross-system dependency. The
`ENABLE_DISEASES` switch is the intended way to turn disease off; the nausea slider must govern
only nausea. Consequences of the decoupling:
- A purified drink (`isClean()`) is skipped outright rather than left to a zero seed chance, so
  purity=1.0 stays a hard guarantee.
- A configured drink passes `1 - purity` as contamination; raw open water passes `1.0`. The disease
  scales its own chance by that, so a pond is riskier than a half-purified canteen without either
  disease knowing what was drunk.
- `magnitude` is 1.0 for one drink action on both paths for now; dosing (a sip vs a full canteen)
  is not modelled yet.

**What this does not decide.** The per-exposure seed chances (cholera 0.2, dysentery 0.25 of full
contamination) are balance numbers, untested against play. Whether a sip and a full charge should
carry different `magnitude` is open. The amoebic/`PARASITIC` exemplar remains unbuilt, as does any
viral water-borne disease.

## D-049 — Two fuels with a speed readout: endurance is the long reserve, stamina is the sprint budget, and fatigue is central and separate from muscle

**Context.** The shipped kinesis model treats stamina as the tank and endurance as a spill bucket
behind it: when stamina empties, overflow is dumped into endurance. The spill is *fractional* —
`KinesisEvents` multiplies by `enduranceSpillRatio = 0.4` — but `CombatEvents` and
`ParCoolActionHandler` each carry their own copy of the drain and ignore the ratio, so the same
effort costs different endurance depending on which code path counted it. That is a correctness
bug (three copies of one rule that disagree), and it is also the wrong *shape*: both pools behave
like short bars, so sprinting lasts ~10 s and the "long" renewable reserve lasts ~25 s. Nothing in
the model is an hours-long tank, which is what endurance is actually for.

**Decision — two fuels, one speed readout.**
- Both pools stay. Stamina is the fast anaerobic pool (ATP-PCr + glycolysis, fed by muscle
  glycogen via blood glucose); explosive work draws it, and it holds *true* sprint speed while any
  remains.
- Endurance is the slow aerobic reserve (beta-oxidation, fat). It is tapped once stamina is dry,
  and it does **not** stop the player — it drops the *speed ceiling* to a jog. This is a
  dominant-fuel / ceiling model, not a binary handoff; aerobic metabolism always contributes.
- **Drain stays sequential:** movement spends stamina first, and only the overflow is paid out of
  endurance. Endurance is not drained directly by movement. The previously divergent spill
  (`enduranceSpillRatio = 0.4` in `KinesisEvents`, full overflow in `CombatEvents` and
  `ParCoolActionHandler`) was a bug; the ratio becomes a parameter of the one shared helper, so
  the copies cannot disagree again. (Note the ratio is the *fraction of overflow actually
  charged* to endurance, matching the shipped intent that endurance is a deep, slow reserve.)
- Difference in speed is exposed as a `MOVEMENT_SPEED` attribute modifier, **not**
  `MobEffects.MOVEMENT_SLOWDOWN`. The modifier is precise, has no icon, and does not fight other
  effects. Shape: anaerobic `1.0`, aerobic `lerp(0.85, 0.97, conditioning)`, depleted `0.70`. The
  aerobic ceiling is deliberately below 1.0 even at elite — fat oxidation cannot match glycolysis
  for peak power, which is *why* it is a jog.

**Decision — endurance is unconditionally capped.** Fitness moves the endurance *duration*
between two configured endpoints (unfit ≈ 10 min of continuous jog, elite ≈ one Better Days day),
but it can never exceed `enduranceMaxSeconds`. No human jogs indefinitely; the real limiters
(glycogen depletion over ~90–120 min, tendon/joint overuse, hydration/electrolyte loss, mental
fatigue) apply regardless of training. Refuelling mid-run (carbohydrate + water) is the intended
way to extend a run — it makes distance a supply decision, not just a stats check.

**Decision — recovery is additive, never gated.** Stamina recovers from rest **plus** water
**plus** glucose; endurance from rest **plus** eating **plus** sleeping well. No single input is a
blocker, so a player who is fed but thirsty still recovers, just slower.

**Decision — fatigue is central, not per-muscle.** Fatigue is a body-wide system of its own: it
accumulates from sleep debt, insufficient rest, dehydration and sustained exertion, applies a
debuff, and does not clear by standing still. `ConditionTracker`'s existing body-wide `fatigue`
bucket is folded into it; `ConditionTracker.breathDebt` (fast, seconds) stays as acute oxygen
debt. `Musculature` (see [[features/physical-development]]) owns **conditioning and strength
only** — local adaptation — and no longer owns a fatigue meter. This resolves the previous
collision where two specs each put fatigue in a different place.

**Decision — one drain helper.** The three `drainStaminaThenEndurance` copies are collapsed into a
single shared implementation. This is a DRY fix, but the reason it is a *decision* rather than
cleanup is that the copies produced divergent rules in shipped behaviour; a single helper is what
makes "the spill ratio" a meaningful statement.

**What this does not decide.** Training rates (how many game-days of jogging to move conditioning
0→1, and the decay half-life) and whether the anaerobic pool is a derived read of
`Nutrition.carbohydrate` or a separate pool carbohydrate feeds. Current intent is a separate pool
with carbohydrate as one additive recovery contribution. Electrolyte modulation of recovery is
deferred to D-050's follow-up.

## D-050 — Hydration is total body water; thirst is a separate fast pool; rest cures neither

**Context.** The shipped `sim/Hydration` relaxes a single "thirst" value toward an
activity-dominated target (`thirstActivityGain = 0.55`, `thirstRelaxRatePerTick = 0.01`, τ ≈ 5 s),
with the reservoir deficit a weak floor. The visible bar therefore reports recent activity rather
than hydration state, and it snaps: a fight or sprint crosses the dry-throat threshold in seconds,
while the reservoir takes 7–11 min to reach the same deficit. The update-in-place `<1.0f`
attack-strength fix already in the tree removed the permanent-fighting form of the bug but not the
structural one.

**Decision — two pools.**
- `hydration` is **total body water** (ICF + ECF + plasma): slow, and homeostatic — its baseline
  drain falls as it empties (ADH; a dehydrated body defends itself).
- `thirst` is a **separate, fast, small pool**. Drinking fills it quickly; it then percolates into
  hydration on a slower cycle. Filling the fast pool is what produces the immediate sensation of
  relief, which is why a drink quenches in seconds while rehydration takes longer.
- The visible **drive/symptom is a consequence of hydration deficit** (osmolality), tempered by
  the fast pool's immediate relief. It is not itself the reservoir.
- **Rest does not move thirst or hydration at all.** Only drinking does. This removes the rest
  term from `sim/Hydration` entirely.

**Decision — electrolytes deferred.** Absorption rate is hydration/osmolality-driven for this
slice. Sodium/potassium and glucose modulation of absorption (the "if TBF is hypoosmotic,
hydration fills quicker" behaviour) is explicitly a follow-up slice, not part of this one.

**Decision — the reservoir does not live on the HUD.** `ThirstHudOverlay` shows the fast pool /
drive; the slow reservoir belongs on the nutrition panel's `MOISTURE` row.

**What this does not decide.** The exact percolation-rate shape and whether it saturates; whether
the fast pool has a maximum beyond which drinking is refused; the electrolyte/glucose absorption
factors (the next slice).
