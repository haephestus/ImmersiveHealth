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
coverage that motivated them — but they are marked, so a measured row and an estimated row are
visibly different claims. The mark rides the value, not the store: it is per-food and belongs to
the surface that shows a single food's composition, which is the **tooltip**, where an estimated
figure is prefixed with `≈` and drawn in the `NOT_MODELLED` grey (see `NutritionTooltipHandler`).

**Amendment (2026-10-13) — where the mark does *not* apply.** The original text said "the bar is
drawn in the `NOT_MODELLED` grey", meaning the blood panel's row. That assumed the panel renders a
per-food value; it does not. The panel reads `Nutrition#getFibreGramsPerDay`, the rolling mean,
which is a **blend** of measured and estimated intake from every meal in the window. Grey-ing the
row would mislabel the measured majority as a guess, and a rolling mean has no single
projected-food to attach a per-row mark to. So the panel's fibre row is drawn in the ordinary fibre
colour and left unmarked; the `≈`/grey distinction lives on the tooltip, which is the only surface
that shows one food's number. The estimate is still honest — it enters the mean and the mean is a
real reading of a real diet — the claim "this specific food's fibre is a guess" is simply not the
panel's to make.

Caveat recorded: vanilla 1.20.1 ships **none** of the four item tags this needs — `ItemTags` has
no `VEGETABLES`, `FRUITS`, `GRAIN`/`CROPS` or `LEGUME`; its only food-adjacent entries are the
mob-diet tags (`FOX_FOOD`, `PIGLIN_FOOD`, `SNIFFER_FOOD`), which say what a mob will eat, not what
a food contains. So all four categories ship as this mod's own tags — see `ModTags` and
`data/immersivehealth/tags/items/fibre_*.json` — which a pack can extend for its own foods.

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

## D-051 — Body water is two compartments; bleeding drains the vascular one

**Date:** 2026-10-10

**Context.** D-050 left hydration as a single reservoir plus a fast pool, and both D-023 and D-029
deliberately refused to model blood volume ("a quantity that does not exist anywhere in the data
model"). The consequence is that the model cannot tell two different patients apart: someone who
has *lost fluid* (haemorrhage, diarrhoea) and someone who has *lost water* (sweat, respiration,
fever). Both read as "the reservoir is down", so both are treated with a drink, and the mod's
first honest clinical distinction — volume versus concentration — is not representable. The user
asked for the correct one: compartmentalise total body water so that bleeding costs the
intravascular space first, and make the reporting say *which* thing is wrong.

**Decision — two fluid compartments, one solute scalar.**

- The body's water is split into **vascular** (intravascular; setpoint `5.0 L`) and **tissue**
  (interstitial + intracellular; setpoint `37.0 L`). Nominal total body water is `42 L`, matching
  the reference adult the mod already uses elsewhere.
- A third scalar, **solute** (osmoles, normalised so healthy plasma reads osmolality `1.0`), is
  tracked *separately from water*. Osmolality is therefore **derived** (`solute / total water`),
  never faked. This is the load-bearing part: it is what makes the next three bullets true at once.
- **Isotonic removal** (haemorrhage, urine) removes water *and* solute in the body's current ratio,
  so osmolality is **exactly preserved**. An acute bleed is a volume problem and only a volume
  problem.
- **Hypotonic loss** (sweat, respiration, insensible loss) removes water *without* solute, so the
  body **concentrates** — osmolality rises. Fever and exertion add to this.
- **Pure-water intake** adds water only, so it **dilutes**; intake carrying its own electrolytes
  preserves osmolality. This is the mechanical reason an ORS is not the same as a canteen (D-031).

**Decision — the body defends the vascular space, at the tissue's expense.** Redistribution pulls
fluid from tissue into vascular at a rate-limited exchange toward the vascular setpoint
(transcapillary refill). An acute bleed therefore drops vascular volume *immediately* (the wound is
in the intravascular space), the hypovolemia signal fires, and only then does compensation drain the
tissue reservoir. A `5 L` setpoint with a slower refill rate is what keeps a wound an emergency
rather than a tap the body silently closes.

**Decision — overdrinking is overload, not waste.** D-050 left "drinking refused at full pool"
undecided and wasted any overflow. The overload cause is now modelled instead: fluid above vascular
capacity produces a **hypervolemia** signal, and a pure-water load produces **dilution**. The
kidneys correct both over time (dilute diuresis — water-only excretion while osmolality is below
normal), so a water load is a *transient* error rather than a permanent state. Refusing the drink
was rejected: it hides the physiology and makes the ceiling a wall rather than a consequence.

**Decision — reporting is signals, not a hydration row.** In keeping with D-044 and the standing
ban on the panel speaking raw mechanisms (D-023), the model does **not** add a "hydration: 62 L"
row. It emits clinical readings — reduced perfusion (hypovolemia), raised osmolality
(concentration), vascular distension (overload) — to be aggregated into the existing
`Marker`/syndromes machinery by **fuzzy-OR** (D-044), so the volume model *adds* to
`OSMOTIC_PRESSURE` (already fed by cholera and wound infection) rather than overwriting it.

**Decision — recovery consumes existing resources.** Refilling the vascular space does not invent a
resource: it draws tissue water, and the integration layer charges that draw against water
(`Thirst`), sodium (`Micronutrients.SODIUM`, D-031) and protein (`Nutrition`). The pure model
exposes the draw (`before.tissue - after.tissue`); it does not spend anything itself.

**Supersedes / un-defers.**

- **D-023** ("blood volume is not modelled"): now it is. Drawing blood *may* now have a cost — the
  needle's free-sample rule is revisited, not silently kept.
- **D-029** ("draw costs 1.5 g protein instead of inventing a second resource"): the protein charge
  stays for now as a *draw fee*, but the reason it gave — that volume does not exist — no longer
  holds. The draw fee is now a balance decision, not a modelling necessity.
- **D-050** ("thirst is a separate fast pool"): the fast pool's *job* — immediate relief distinct
  from rehydration — is preserved by the vascular-first intake rule (a drink hits the intravascular
  space before it redistributes), but the two-pool plumbing is expected to fold into the two
  compartments. D-050's overflow-is-wasted clause is replaced by overload above.
- **[[features/injury-types-and-bleeding]]:** bleeding is un-deferred. The spec's "per-wound bleed
  rate, escalating severity" now has a substrate to drain: a wound subtracts `removeIsotonic` from
  the vascular space and escalates as the wound worsens.

**What this does not decide, and what landed.** The slice that lands here is the **pure `sim`
model only** — `sim/BodyVolumes` with its tests — plus this record. The `Thirst` capability,
`ThirstEvents`, the HUD, the panel and the injury wiring are **not** migrated by this slice; doing
so without the model pinned is how the last three water bugs shipped. Open: the exact setpoints and
rates (balance, first pass); whether the fast pool survives as a named concept or is folded into
vascular-first absorption; renal regulation beyond the single dilute-diuresis rule (concentrating
urine, aldosterone-mediated sodium retention); and how the four derived compartments the user named
(ICF/ECF/interstitial/plasma) would be *reported* from a two-compartment state without pretending
to track four.

**Update 2026-10-10 — the migration landed (Slice A).** With the model pinned and green, the wiring
followed in the same work:

- `Thirst` now stores the three doubles (`vascular`/`tissue`/`solute`) behind `BodyVolumes.State`,
  with `copyFrom` and an NBT load that reads the legacy `hydration` (0..100) key as an isotonic body
  and drops the old `thirst` fast pool. The capability's serialisation contract is unchanged.
- `sim/Hydration` reads the drive straight from the signals — the worse of dehydration and
  hypovolemia — and `hydrationDrain` is applied to total body water in litres via the
  100-units-to-42-L conversion. The fast pool and `PercolationTuning` are deleted; the config knob
  `hydrationPercolationRatePerTick` becomes `bodyShiftRatePerTick` + `bodyDiuresisRatePerTick`
  (`BodyVolumes.Tuning`). The drink `thirst=` key is accepted but ignored (deprecation, not removal,
  so pack configs keep parsing).
- **The draw cost is volume now, not protein** (settling D-029): `sim/BloodDraw` charges a 0.25 L
  isotonic removal from the vascular space and refuses below 70% total water. The protein stand-in
  is retired, because the reason it existed — "volume does not exist" — no longer holds.
- `BloodPanel`'s MOISTURE row reports real total body water in litres against `NOMINAL_TOTAL`,
  fixing a latent unit bug (the old row printed the 0..100 value labelled `"L"`).

**Still open from this decision:** the injury/bleeding wiring (a wound calling `removeIsotonic` and
escalating with severity) and the `Marker`/syndrome emission (hypovolemia / osmolality / overload
aggregated into `OSMOTIC_PRESSURE` by fuzzy-OR) are **not** done yet. They are the next slice. Also
still first-pass: the setpoints/rates are shipped defaults, not a balance pass.

**Update 2026-10-10 — bleeding is real state that drains the vascular space (Slice B, part 1).**
The substrate §"un-defers" described now exists.

- **Bleeding is stored, not derived.** `Injury.RegionState` gains a `bleeding` field (0..1), NBT key
  `"bleeding"` written only when non-zero, absent on every older save and read as `0`. It is its own
  field for the reason the spec ("per-wound bleed rate, escalating severity") and the medical-items
  feature force: a flag set of `WoundType` cannot tell a bandaged cut from an open one — same wound,
  same health — so the *rate* has to be state a bandage can later lower and a tourniquet can stop.
  `copyFrom` carries it; `healAll` clears it.
- **`sim/Bleeding`** holds the per-`WoundType` weights (CUT 1.0, PUNCTURE 0.8, INTERNAL 1.0,
  BLUNT 0.3, everything else 0; `BleedingTest` pins that a non-zero weight is exactly
  `WoundType.isBleedingType()`), and the drain. `lossPerTick` sums region severities × the rate;
  `tick` removes that many litres isotonically (`BodyVolumes.removeIsotonic`), so a bleed is a pure
  volume problem and osmolality is untouched.
- **`BodyDamage.apply`** sets it at the hit: `severity × worst-weight-of-the-wound-set`, added and
  saturating at 1, so a second slash on an already-bleeding region escalates it. **`TissueRepair`**
  clears it when the region fills, on the same event it closes the wound.
- **`BleedingEvents`** ticks the drain every player tick at `Phase.START`, before `ThirstEvents` runs
  the water model at `Phase.END` — so the bleed is applied *before* transcapillary refill, and the
  hypovolemia the tick sees is real rather than something compensation erased the same tick. New
  config `bleedRateLitresPerTick` (default `0.03`); its comment records that it must be read against
  `bodyShiftRatePerTick` (`0.01`): a bleed below the refill rate is compensated and shows only as
  total-water loss, a faster one causes uncompensated hypovolemia. The symptom the player feels is
  the existing **drive ladder** (dehydration-vs-hypovolemia → DIZZY/EXHAUSTED), which already reads
  the vascular space — no new symptom wiring.
- **Blood scent upgraded.** `ImmersiveHealth`'s `BleedingEvent` intensity was a wound-count proxy
  (fraction of regions carrying a bleeding-type flag, so a graze scored like a severed artery). It
  now reports the summed region bleed severity, normalised across the six regions.
- Tests: `BleedingTest` (9, new), `BodyDamageTest` +7, `TissueRepairTest` +2, `InjuryNbtTest` +2 —
  suite 278 → 298, green.

**Deliberately not in this slice, and why.** The `LIQUIDITY`/`OSMOTIC_PRESSURE` **markers** are not
emitted from the volume state yet. `Markers.toBiomarkers()` has no live consumer — the analyser's
marker tab is not wired — so a producer would be speculative; and the symptom half is already
covered by the drive ladder above. The `HAEMORRHAGIC` **syndrome** (which *does* have a live
mob-effect consumer, via `haemorrhagic.json`, but today only `Dysentery` feeds) is also deferred:
emitting it from an injury means a new host-driven contribution path in `DiseaseEngine`, and that is
not worth building before the presentation it would drive is actually wanted. Both are recorded here
so they are not mistaken for done. Note also: there is no natural clotting — a bleed stops only when
the region heals or a medical item stops it (the bandage/clotting/tourniquet feature).

## D-052 — Wound care is dressing state + one-shot chemistry; the wound is never overwritten

**Date:** 2026-10-10

**Context.** D-051 landed bleeding as stored per-region state and explicitly left the four medical
items (bandage / clotting agent / tourniquet / splint, from
[[features/injury-types-and-bleeding]]) unwired — "nothing can currently *stop* a bleed except the
region healing". The feature spec fixes the four items and their behaviours in a table; what the
spec does not fix is *how* stopping a bleed is represented. That is this decision.

**Decision — the wound and the dressing are separate state, and only the drain reads the dressing.**
`Injury.RegionState` gains `dressing` (`Dressing`: NONE / BANDAGE / TOURNIQUET; NBT `"dressing"`)
and `splinted` (`"splinted"`), both written only when non-default and read as the default on any
older save. `bleeding` stays exactly what D-051 made it — the wound's raw severity. Applying a
bandage does **not** lower `bleeding`; it changes what `Bleeding.lossPerTick` reads, via
`WoundCare.effectiveBleed`. This is the load-bearing choice: it makes a dressing removable without
information loss, which is what a bandage has to be ("the wound re-bleeds if you resume activity").
Overwriting `bleeding` on application, the obvious alternative, would make a bandage a one-way heal
and delete the re-bleed mechanic. One enum, not two booleans, so "bandaged *and* tourniqueted" is
unrepresentable.

**Decision — clotting is chemistry, not a dressing.** A clotting agent is consumed and mutates the
wound (it lowers `bleeding`); it sits nowhere on the body and cannot be taken off. It is therefore an
operation in `WoundCare`, not a `Dressing` value. It stops external bleeding outright but floors an
**internal** bleed at `CLOTTING_INTERNAL_FLOOR = 0.25` — a surface agent cannot reach a bleed under
the skin, which is the mechanical reason internal bleeding stays dangerous. Consumed on **any** use,
per the spec's "wrong wound wastes it"; the dressings and splint are consumed only when they actually
stick (`APPLIED`).

**Decision — the tourniquet's cost is charged through the ordinary damage path.** `WoundCareEvents`
(player tick, END) applies `tourniquetDamagePerSecond` (default `0.02`, once per second) to every
tourniqueted limb via `BodyDamage.apply(..., DamageProfile.NONE)`. Reusing `BodyDamage` means a limb
left clamped fractures by the *same rule* as any other limb death — no parallel "limb death" logic.
The same event clears all bandages when the player is sprinting or swimming (exertion), which is the
spec's re-bleed trigger; tourniquets do not come off this way.

**Decision — the splint is ordered behind the bleeding.** `applySplint` refuses a limb that is still
bleeding (`effectiveBleed > 0`), and a tourniquet counts as stopped, so a shattered, bleeding limb
can be clamped then splinted. That ordering ("stop the bleeding first, then splint") is the feature
the spec calls out, not friction.

**Balance constants (first pass, not a pass):** `BANDAGE_CAPACITY = 0.5` (a light cut reads ~0.3-0.4
and is covered; a deep one bleeds through); `CLOTTING_STRENGTH = 1.0` (stops any external bleed);
`CLOTTING_INTERNAL_FLOOR = 0.25`; `tourniquetDamagePerSecond = 0.02` (a 2.5 HP limb lasts a little
over two minutes).

**Decision — two new items, and the splint is the existing geo band.** The pack shipped neither a
`clotting_agent` nor a `tourniquet`, so both are registered new. `bonefixationbands` — already a geo
item — becomes the splint by moving its class from `IHGeoItem` to `SplintItem extends IHGeoItem`
(same name, same `bonefix` asset, so it renders unchanged). All five wound-care items move from the
STAGED tab to the working tab.

**Interim, explicitly not the destination.** There is no per-body-part treatment menu yet (that is the
spec's eventual UI and the menu is why treatment is per-region, D-051). Until it exists, each item
acts on the worst region it can treat (`WoundCare.worstBandageableRegion` / `worstBleedingRegion` /
`worstTourniquetableRegion` / `firstFracturedRegion`). When the menu lands, only the targeting
function changes; the model does not. **Art for the two new items is provisional** — temporary
`item/generated` models reusing existing sprites (clotting agent → `bandage`, tourniquet →
`homemade_bandage`), because no clean free sprite exists. They need dedicated textures before this
is finished content.

**Tests:** `WoundCareTest` (32, new) plus `InjuryNbtTest` +3 (dressing/splint round-trip, absent-key
legacy read, unknown-name fallback). Suite 298 → 333, green. The pure rules live in
`sim/WoundCare` and are tested without Minecraft; `content/instinct/Treatment` is the shared
item adapter and is untested by unit tests (it only touches `Player`/`Level`).

## D-053 — Four hospital blocks started opening screens against a hold none of them was recorded under
**Date:** 2026-10-10

**Context.** D-020 shipped the hospital blocks inert because the data source for "every one of
these screens" — the nutrition and disease model — did not exist, and guessing a menu shape then
would have baked an interface the sim had to bend to (D-011 arriving from the other direction).
D-025 lifted that hold for one screen: the pathological examination table, once `sim/BloodPanel`
reported real numbers. Since then four more blocks have started opening screens — the health
analyzer's nutrition panel, the two storage boxes, and now the disease information board — and
`IHBlock` and `ModBlocks` had already been edited to say "See D-020" about them, which is exactly
the failure D-020's own closing paragraph was written about, being re-run in the other direction:
code citing a decision that does not cover it. This entry closes that closure. It is recorded
late, on purpose and by request, so the history shows the rule and the departures from it rather
than a rule that quietly bent.

**Decision — the storage boxes are not a case of D-020 at all, and the javadocs no longer claim
they are.** D-020's stated condition is about a screen whose *data source is the nutrition and
disease model*. A medicalbox's data source is an item inventory it owns. The boxes are governed by
D-011 — a block inventory lives on a block entity as a `MenuProvider`, read and written through the
capability layer, not written into raw NBT on the block state — and by the `SidedInvWrapper` caps
that keep automation on the side faces. So `IHBlock` now says "five exceptions" and names them,
each with the decision that actually governs it, instead of hand-waving at D-020 twice.

**Decision — the disease information board is D-020's hold being satisfied for *reference*, and the
hold is still not lifted generally.** The board's data source is the disease and syndrome model,
which is what D-020 asked for and now exists: the disease set is static
(`DiseaseRegistry.predefined()`) and the syndrome set is datapack-loaded but resolves identically
on both sides. The screen is zero-slot, sends no network payload, and never reads the
player's `DiseaseState` — it is a field guide, not a diagnostic readout. Upstream's board ships a
page (`Infomation0Screen`) that reads the player's active syndrome; that page is deliberately not
built here, because showing a body's live state is the thing the model has to earn first, and it
has not yet. When it does, it lands with the feature that earns it, per D-020's own sequencing.

Two limits on this are worth writing down, because both are ways it could quietly become more than
a reference sheet:

- **No payload is a design constraint, not an omission.** The board reads the registries directly
  because both sides build them the same way. That is safe *only* because it shows the shared
  model. If a future edit has this screen report anything about the player, the no-payload
  property is lost that instant and the board needs the network path the blood panel uses.
- **Upstream's plate art does not fit.** The board's detail pane is variable-length text, so it is
  drawn natively with fills and font rather than blitted from a baked `infomation_*.png`. This is
  the D-022 judgement (native reimplementation, no `guistate`) applied to content that grew past
  the texture it shipped with; the `infomation_0..10.png` assets stay in the repo and unused.

**Decision — the disease *content* on the board is derived, never transcribed.** A disease's
presentations live in `contribute()` behind severity ladders, and its markers in `markers()` the
same way. A hand-kept table on the board would be a second copy of those rules that drifts the
first time a threshold moves. So `sim/disease/DiseaseProfile` "asks" the disease what it
presents: it calls the real hooks with capturing sinks, once per severity on a 0.05 grid from 0.05
to 1.00, and unions the result. The ladders are monotonic, so the union over a fine grid is
exactly the set reachable at some severity — the board shows what a disease *can* present, which
is more than it presents at any one severity. Zero-valued ramps are not enrolled, so a ladder that
fires exactly at its threshold does not list a syndrome it is not yet causing. `DiseaseProfile`
touches only sim types and no `net.minecraft`, so it is testable on the build server (D-044).

**Where this leaves the hold, and what this entry does not pretend.** Five blocks now open a
screen: `pathologicalexaminationtable` (zero-slot blood panel, D-025), `healthanalyzer`
(zero-slot nutrition panel), the two storage boxes (real slot inventories, D-011 territory), and
`disease_information_board` (zero-slot registry reference, above). Of the four, only the
examination table's was recorded at the time — the health analyzer's nutrient panel was built
under D-033/D-038, which decide the panel's *content* and say nothing about the block holding a
menu, and the two storage boxes arrived with no decision at all. This entry records all of them
rather than just its own contribution, because "three uncited screens and one cited" is the exact
shape D-020's closing paragraph warns about: a rule enforced in code and justified by a decision
that does not cover it. The remaining geo blocks stay inert: `extractor`, `grinder` and
`purifybox`. `grinder` is the anticipated next exception — it needs an inventory to grind into, so
it will be the second `IHContainer` and the clean test of this entry's reasoning.

**Tests:** `DiseaseProfileTest` (18, new) pins the derivation — escalation order, that no
severity-gated presentation is dropped, that the two water-borne diseases agree on cause and
differ on presentation, that bacterial and viral markers do not swap, and that every presentation
the model raises is resolvable in the syndrome registry. Suite 336 → 354, green.

## D-054 — The Health & Disease screens are ported as UI, with the sim's data behind them
**Date:** 2026-10-13

**Context.** D-053 recorded the disease information board as a model-only field guide and, in the
same breath, explicitly declined upstream's `Infomation0Screen` — the page that reads the player's
live syndrome. The user has overruled that. The board, and by extension the screen-opening content
generally, is to **reuse H&D's actual screens: pixels and behaviour**, with this mod's `sim/` as the
data source. This entry reopens D-053 and fixes the normal form of the port so the next session does
not re-litigate it.

**Decision — the screens are ported, not hand-drawn, and D-053's hold on the board is lifted.** The
`infomation_*.png` plates, `infomationboard.png` and the `atlas/imagebutton_*.png` set are already
in the repo (extracted under D-021), so this is a wiring job, not an art job. The board now blits
them at the upstream geometry instead of drawing fills: `Infopre1`/`Infopre2` as the paged list
(250×200, `imagebutton_buttom*` rows at x=9, 230×20, labels at x=16) and `Infomation0` as the detail
(300×160, `infomation_0.png` plus `infomationboard.png` drawn at −1,−20).

**Correction to D-053's premise, measured against the jar.** D-053 declined the detail page because
it "reads the player's active syndrome". That is not what the jar does. Decompiling all 554 classes
of `health_and_disease-1.4.2` and asking every writer of the `persistentData("disease")` key returns
exactly ten call sites — `Info1Procedure` … `Info10Procedure`, the list button clicks. Nothing else
in the mod writes it, and there is no engine class that could: H&D has no disease model, only ten
`*Procedure` classes over one scalar. So `"disease"` is the **board's selection**, not the player's
condition, and every reader of it (`DiseasenameProcedure`, `Labeldisplay1/2/3`, `Heatdisplay`,
`Hurtdisplay`, `Tireddisplay`, `Level2/3display`, `Infotips`) is rendering traits of the selected
catalogue entry. The board therefore reads **no** server-side state and needs **no payload**. The one
piece of real player state it consults is the `ItemdetectProcedure` inventory check, and a client
already holds its own inventory — so it stays client-side too. D-053's zero-payload property survives
the port after all; it was D-053's reading of *why* that was wrong, not its conclusion.

**Decision — D-022's amendment is refined, not reversed.** D-022 already permitted H&D screens as
*UI consumers*; everything it forbade still stands: H&D is not the host, there is no `*Procedure`,
there is no `guistate`, and the dependency arrow stays content → sim. What changes is the amendment's
"reimplementation against `BloodPanel`, not a byte copy" clause, which had been read to justify a
hand-drawn screen. Where that reading produced a native screen, it is superseded: "port as UI" means
the **actual plates, atlas and pixel geometry**. The byte-copy prohibition is unchanged, and it is a
fact about the jar rather than a preference — upstream's screen is inseparable from its menu and the
`*Procedure` classes that read H&D's own model, so there is no screen to lift without them.

**Decision — the content maps onto the sim structurally, and the mapping is measured, not invented.**
- The list is `DiseaseRegistry.all()`; a row's name is `Disease.display()`.
- The detail "requirement" labels are the disease's `Marker`s. Upstream's own abbreviations —
  `NEUT`, `LVMP`, `OSPR`, `IGG`, `CER`, `PARA`, `CBC`, `BAFO`, `HORM`, `FOMA` — are exactly this
  mod's twelve `Marker` constants, so the lines are a rendering of `DiseaseProfile.markers()`, not a
  transcription of H&D's hardcoded strings.
- The level pips are the presentation depth of the selected profile, capped at three
  (`clamp(presentations().size(), 1, 3)`), and the `heat`/`hurt`/`tired` icons ask the profile's
  presentations against the syndrome registry — fever ← `SYSTEMIC_INFLAMMATION`/`SEPSIS`, pain ←
  `MUSCULOSKELETAL`/`HAEMORRHAGIC`, fatigue ← `RESPIRATORY`/`ANAEMIA`/`WEAKNESS`/
  `METABOLIC_DEPRESSION`. Upstream hardcoded the same trait as a set of disease indices; the registry
  membership is the model's analogue of that set.
- The three medicine slots show the items that deliver the disease's `treatableBy()` classes.
  Upstream hardcoded one item per disease in `InfoNProcedure` and bound the slots to the block
  entity; here it is derived from the treatment model, and the slots are read-only, as upstream had
  them (`mayPlace`/`mayPickup` both false).
- `ItemdetectProcedure`'s "you do / do not carry the medicine" is reimplemented as an inventory check
  against those items.

**What is NOT carried over.** The `guistate` maps, `Info1..8Procedure` / `To2Procedure`,
`Infopre{1,2}ButtonMessage` and the `persistentData("disease")` integer are all rejected (D-011,
D-022). Selection is menu state, never a scalar written onto the player.

**Owed next.** The same treatment — plates + atlas + geometry, sim behind — is owed to every other
screen-opening block under the user's "for all items": `extract`, `thickenergui`, `purify`, `boxgui`,
`medi`, `chairbox`, `scan`, `nutrient`, `tube`. The disease board is first; the rest are not done
here.

**Landed (2026-10-13).** `DiseaseBoardScreen` rewritten as the ported index (`Infopre1Screen`:
250×200, `imagebutton_buttom{2,21..27}` rows at x=9 230×20, labels at x=16) and a new
`DiseaseDetailScreen` as the ported page (`Infomation0Screen`: `infomation_0.png` +
`infomationboard.png` at −1,−20, symptom icons, level pips, two nav buttons). Rows are
`DiseaseProfile.catalogue(DiseaseRegistry.all())`; the detail reads `display()`, `markers()`,
`presentations()` and `treatableBy()`. Two mapping decisions taken here: one new content class,
`DiseaseMedicine`, binds each `TreatmentClass` to a representative item (the (a) the user chose) —
`ANTIPARASITIC`/`RADIOPROTECTANT` left unmapped rather than guessed; and the detail's medicine
panel and player inventory are **drawn, not slotted**, so the page stays a client-side reference
and adds no menu type or packet. The one behaviour not ported, recorded above: items cannot be
moved from the detail page. Because the ten `InfoNProcedure` write no shared state, nothing here
touches the sim or the network.

Second pass on the detail page, per user request: the native screen's information depth is restored
as a **field-guide footer** below the plate (screen 300×250; the plate keeps its exact 300×160 top
frame). Left column: cause, treatment classes, retained-on-death, carrier-state, blood markers.
Right column: the full presentation ladder with each syndrome's vanilla effects, clipped to the
panel. The symptom icons are kept at their exact upstream offsets and hidden/shown by a footer
toggle button (default shown). The footer is the one non-upstream piece of the page — deliberate,
and it lives below the frame so no upstream pixel changes. Superseded the same day by the third
pass directly below.

Third pass, same day, on the user's clarification of "show symptoms": the icons are the disease's
**felt read** — whether its presentations would make a patient feverish, painful or fatigued — so a
player sees the symptoms at a glance without reading the tables, the way one feels symptoms in real
life. Consequences: (a) the icons are always drawn, exactly as upstream drew them, and the
show/hide toggle is removed; (b) the field-guide detail (cause, treatment, retention, carrier,
markers, presentation ladder) leaves the plate and moves into a new hand-rolled **in-game guide
book** — `DiseaseGuideScreen`, a plain payload-free `Screen` over the same derived registry data,
with prev/next entry arrows and Esc back to the detail page: the counterpart of H&D's Patchouli
manual without the Patchouli dependency (D-007); (c) the detail page returns to its upstream
300×160 frame, so it no longer clips the default 240-unit GUI height the way the 250-tall footer
screen did; (d) a "Guide" button (our one addition) sits at the plate's top right beside the pips;
(e) the moved keys are renamed `disease_board.*` → `guide.*` and `symptoms_show/hide` are deleted.

**Tests:** `DiseaseBoardScreenResourcesTest` (6) guards the board's asset contract — the three
plate lang keys, the eleven guide keys, the block title, and all sixteen sprite references (eight
row sprites, two nav buttons, six plates/icons) — the same shield `NutrientScreenResourcesTest`
puts on the nutrition screen. Suite 354 → 360, green.

## D-055 — The felt-symptom icons are a HUD over a server-pushed snapshot, never a client capability read

**Status:** Landed (2026-10-13).

**Context.** The user asked for the three felt-symptom icons (heat/hurt/tired) to show at the
bottom-left of the player's screen in-world — "whether in survival or not", with a config switch
per gamemode. The board already draws the same icons per disease (D-054's third pass); the ask here
is the body's live read: which of the three symptoms the player feels right now.

**Why a snapshot at all.** The disease state lives in the `Ailments` capability, which only the
server ticks — `DiseaseEvents` returns early on `isClientSide`. The capability is nonetheless
attached on the client, so a client read renders a permanently healthy player: real-looking numbers
that never change. That lie is already documented for water (`ClientHydration`/`ThirstHudOverlay`),
and the solution is the same one those use: the server computes the read and pushes it. The client
never touches the capability.

**What is sent.** `SymptomPacket`, message id 2 on `IHNetwork` (after panel id 0 and hydration id
1), three doubles — fever, pain, fatigue. Rate: a fixed 1 Hz per-player cadence, the same rationale
as `ThirstEvents`' sync map: severities move every tick and a delta check can miss a slow crossing;
a snapshot that is occasionally stale but never true-only-once is the honest choice for icons.

**How the read is derived (server-side).** The two symptom sources are folded exactly as the
appliers fold them — seeded syndromes scaled by `diseaseSymptomStrength`, deficiency syndromes
scaled by `micronutrientSymptomStrength` — merged strongest-wins per syndrome, then read through
`FeltSymptoms.of(...)`. A source with strength 0 contributes nothing, so the icon stays dark when
the body would not get the effect: the HUD cannot show a symptom the model does not apply. This is
the same per-disease bucket mapping the board uses (`Syndromes.FEVER/PAIN/FATIGUE`), extracted into
shared constants so a syndrome moving buckets changes every surface at once — the board answers
"would this disease feel X?", the HUD "is this body feeling X now?".

**Gamemode mapping.** Survival and Adventure answer to `showSymptomHudSurvival`, Creative to its
own `showSymptomHudCreative` (defaults true); a spectator never sees it — a spectator has no body
state to feel anything. Both switches sit in the disease section of `IHConfig`; if both are off,
the server stops sending the packet and the client clears the snapshot on logout
(`ClientLifecycleEvents`).

**Why not a menu flag or a board screen.** The icons are a world-read HUD, not a screen: they must
survive inventory/Screen changes and read the player's own live state. They are deliberately the
cheapest possible rendering — icons drawn in the bottom-left corner, alpha by severity — and carry
no interaction.

**Tests.** `FeltSymptomsTest` (8) pins the bucket mapping (each syndrome lands in exactly one felt
read), strongest-per-bucket semantics (never a sum), null-as-absent, and empty-body-feels-nothing.
Suite 360 → 368, green.

**Second pass on the HUD display, per user request — greyed base, filled with colour.**

**What the user saw.** All three icons are now always on the HUD — healthy play shows three greyed
icons, not nothing — and each fills bottom-up with colour as its severity rises. This replaces the
alpha model above (drawn only when felt, faded by severity): the grey base is an empty
level-track, the colour fill is the level bar, and the two readouts the original kept separate are
now one readout on one icon set.

**Why this is the mod's own language, verified against the original.** The user remembered the
icons "starting greyed and filling with colour", and asked to verify it. The decompiled original
does not do that on the icons: `HeatdisplayProcedure`/`HurtdisplayProcedure`/`TireddisplayProcedure`
are binary presence checks over the player's `disease` NBT index, the board draws the coloured
texture or nothing, and there are no grey-variant icon textures anywhere in the assets (searched;
none exist). The grey→colour readout is a separate severity bar — `level.png` (16×60, pixel-verified
100% grey) as the track and `level2.png` (8×14, pixel-verified 100% coloured) as the fill — used on
the scan screen (track + three pips) and the board (three pips, first always on). There is no HUD
overlay in the original at all. So the fill behaviour is ours to place, with live severities the
original never had; the implementation keeps the original's textures and its level-bar semantics
(grey base, colour fill) rather than inventing new art.

**How.** A first pass drew the colour as a scissor-clipped band rising from the icon's bottom,
height ⌊severity×16⌋; the user's clarification ("full colour means full symptom onslaught, shades of
grey in between to mark severity") replaced it the same session with a single-blit tint: each icon
shades linearly from a 0.35 brightness multiplier at zero severity to 1.0 at a full onslaught, so
the <em>whole icon</em> is the gauge and every grey shade between marks severity. One texture, one
blit, no new art. The board's icons are unchanged — upstream drew them binary, and the board is a
per-disease reference, not an accumulator.

**Third pass (2026-10-13) — the grey base is a desaturated copy, not a dark tint, per user request.**

The user reported that at rest the three icons still read *saturated* — "too saturated when the
individual is healthy; I want them almost b&w". The 0.35 multiplier above cannot deliver the
"shades of grey" the previous pass promised: `GuiGraphics`'s `setColor` is a multiply, and a
multiply scales R, G and B by the same factor, so it darkens a hue without removing it — a dimmed
`heat.png` is dark *red*, still fully saturated. Desaturation is a cross-channel operation (luma),
which neither a tint nor a fixed-function blend can express. So this pass reverses the "no new art"
stance above, minimally. Each of the three icons gains a **derived** greyscale twin —
`heat_grey.png`, `hurt_grey.png`, `tired_grey.png` — built from the original by replacing each
pixel's colour with its luma (`round(0.2126R + 0.7152G + 0.0722B)`), **alpha untouched**, so the
transparent corners stay transparent and the silhouette is byte-identical. The HUD now blits twice
per icon: the greyscale twin at brightness 0.5 as the inert base, then the true-colour icon over it
at `alpha = severity`. At zero severity only grey shows; at a full onslaught the colour is opaque
and the icon is exactly upstream's; in between it is partially desaturated. One derived texture per
icon, still nothing *invented* — the greys are the originals, colourless. The twins are mechanical
derivatives; regenerate them from the colour icons if an original is ever redrawn. The board and the
detail plate are untouched (binary / at-would-feel references, not accumulators).

## D-056 — The five machine screens are ported as plates + real containers; process overlays and the chair's sit are the deliberate omissions

**Status:** Landed (2026-10-13).

**Context.** D-054's "Owed next" named nine remaining screens under the user's "for all items". The
storage boxes (`boxgui`, `medi`) were already done as D-053's fifth entry; this entry does the five
machine screens: `extract`, `thickenergui`, `purify`, `tube` and `chairbox`. Unlike the board and the
boxes — whose upstream menus bind an `ItemStackHandler` to a block entity that upstream itself
provides — four of these five screens sit on top of a small machine (an extraction timer, a fluid
tank, a purification process) that this mod does not model. That is what makes them a different kind
of port from the board: the question is not how to fill the screen, but what to do with the parts of
it that report machine state we have no machine to produce.

**Decision — the screens port as plates plus real slot inventories.** Each machine screen blits the
upstream plate(s) at the upstream geometry and opens a real, hopper-capable container on a block
entity, exactly as the storage boxes do. Slot tables are the upstream menus' `customSlots.put`
tables; coordinates, slot counts and the player-row heights are decoded from the bytecode, not
measured. The purifier's "purifying" label is kept — it is a static string, not machine state — at its
upstream position and colour. The other four screens draw no label, and none of the five draws a
title: all five upstream screens override `renderLabels` without calling `super`, so reproducing them
means the port does too (this is fidelity, not a dropped feature).

**Decision — the dynamic process overlays are omitted, not faked.** The extractor draws five
extraction lights gated on `Extract{1..5}Procedure` reading a per-block `extracttime`; the thickener
draws a tank-state sprite (`thankstate`/`tankstate2..5`) and a level/capacity text row from
`Tankcheck*`/`Tanklevel`/`Tankcap`, all of which read a `FLUID_HANDLER` capability at the opening
player's remembered `tankx/tanky/tankz`. These are machine logic: the same reason D-011/D-022 reject
`guistate` and raw-NBT reads applies. There is no extraction timer and no fluid handler on these
blocks, so the overlays are left out rather than driven by invented state. The plates already carry
the empty sockets the overlays would fill. When a machine slice exists, each overlay is a small
addition over the same `ContainerMenu` — the ports do not need re-cutting.

**Decision — the implant chair is wired to its own menu.** Upstream ships `ChairboxMenu`, a
`ChairboxScreen` and a 25-slot `ImplantchairBlockEntity`, but `ImplantchairBlock`'s right-click runs
`ChairsitProcedure` (a seat) and never opens the menu — the screen and its inventory are dead content
upstream. This mod has no sit model, so the port points the chair at the Chairbox menu (25 slots:
one breathmask slot, twelve large-toolkit slots, twelve radiation-bottle slots). This is recorded as
a divergence from upstream behaviour, chosen because the alternative — porting a screen no block can
open — is dead code.

**Decision — one menu class and one screen class, not five of each.** The five upstream menus differ
only by slot count, slot positions and per-slot item filters; the five screens differ only by plate
list, image height and an optional label. Both are data. `ContainerMenu` and `ContainerPlateScreen`
are single classes parameterised by `MachineLayouts` and `MachineScreens`; a `MenuType` per machine
supplies its own layout (the type is passed into the menu because a generic class cannot know which
type built it — resolved lazily, after registration). Five copy-pasted classes would be five places
for the bind/move/stillValid logic to drift.

**Decision — a second block-entity type for vanilla-model containers.** `IHContainerBlock` extends
`IHGeoBlock`, so it only serves blocks drawn by a GeckoLib renderer. The thickener, thermostatic
holder and chair render through vanilla JSON, so `VanillaContainerBlock` + `VanillaContainerBlockEntity`
are their container shell (a plain `BlockEntity`, no lid). The extractor and purifier box *are* geo,
so they join the two storage boxes under the existing `IH_CONTAINER` type. The container-boilerplate
duplication between the two entities is deliberate: Java has no multiple inheritance across
`BlockEntity` and `IHGeoBlockEntity`, and a composition helper would cost more indirection than the
one-line `ContainerHelper` delegations it replaced.

**The one item-gate deviation.** Upstream gates the thickener's input slot on the
`health_and_disease:protoplasm` item tag. This mod has the protoplasm *fluids* but no protoplasm
*item*, so that tag is empty here and a faithful predicate would make the slot permanently dead. The
guard is omitted (the slot accepts anything) rather than shipping a dead input; every other gate —
the purifier's contaminated/high-dose syringes, the tube's blood samples, the chair's three item
types, the extractor's glow-berry and empty-tube slots and its five rejects-everything output slots —
is reproduced.

**Tests.** `MachineMenuLayoutTest` (5) locks the slot geometry of all five menus (the irregular
extractor/tub/chair tables, the purifier's two 2x4 grids, and each menu's player-row heights), the
same shield `StorageMenuLayoutTest` puts on the boxes; item filters are not asserted because
evaluating them would drag the item registries into a pure test. `MachineScreenResourcesTest` (2)
guards the six plate textures and the purifier label key. Suite 368 → 375, green.

**D-054 owed-list, updated.** Of the nine screen-opening blocks it named: the storage boxes
(`boxgui`, `medi`) were done in D-053, the board in D-054, and the `scan` (blood panel /
examination table) and `nutrient` (health analyzer) screens were already ported as real plates
before this pass. `extract`, `thickenergui`, `purify`, `tube` and `chairbox` are done here, which
completes D-054's "for all items" list. The machine *logic* behind the omitted overlays remains
unbuilt and is a separate slice.

## D-057 — A drink's electrolytes decide whether its water is held; sugar is the carrier, not an osmole

**Date:** 2026-10-14

**Context.** D-051 gave the body a `solute` scalar separate from its water, so that intake can
*dilute* while an electrolyte-carrying drink does not. The machinery was inert: every drink path
passed `solute = 0.0` — `Hydration.drink` hard-coded it and `DrinkDefinition` carried no load — so a
plain water bottle, milk and a sports drink all diluted identically. The hydration spec recorded the
gap as its one open goal ("Electrolyte (sodium/potassium) and glucose modulation is DEFERRED to a
follow-up") and its Dependency ("Reads the same `Micronutrients` sodium/potassium stores later, when
electrolytes land"). This is that follow-up, done the small way: the drink's own composition is
computed into a solute load, not a new gut-absorption stage.

**Decision — the drink's solute load comes from its composition.** `sim/Electrolytes` converts a
drink's sodium and potassium (grams, the `Micronutrients` store units) into `BodyVolumes` solute
units. The unit is one litre of body water held (42 units over 42 L; plasma's ~290 mOsm/L), so 1 g
sodium ≈ 0.30 units, and potassium rides at 0.6 of sodium's per gram (larger molecule, fewer
osmoles). `Hydration.drink` gains a `solute` overload that passes it to `BodyVolumes.drink`;
`DrinkDefinition.soluteUnits()` derives it from the drink's own fields; `DrinkEffects.apply` passes
it. A drink with no electrolytes returns 0.0 and behaves exactly as it did before.

**Decision — sugar is the carrier, not an osmole.** Sodium is absorbed by the SGLT1 cotransporter,
which takes glucose with it; without sugar most of a salty drink's sodium is never absorbed (the
mechanism behind seawater's dehydration). So a drink's carbohydrate scales how much of its sodium
reaches the body water — a 0.25 passive floor rising to saturation at 8 g sugar per g sodium (the
ORS molar ratio). Sugar is deliberately **not** added as solute of its own: glucose is metabolised,
and adding it would raise osmolality permanently in a model that never corrects that.

**The scale caveat, recorded rather than hidden.** The conversion is physical osmoles, so the
electrolyte term is small beside the shipped drink magnitudes. The default water bottle restores 30
units (≈12.6 L); holding that isotonically needs ≈42 g of sodium, past the 36 g toxicity ceiling and
most of the 60 g store. So on ordinary drinks the correct outcome (dilution, then dilute diuresis) is
unchanged, and the mechanism only bites for a strongly electrolyte-replete drink or a smaller drink
volume. What the model actually exposes is **osmolality, not volume**: an electrolyte drink preserves
concentration where plain water lowers it, and at a realistic ~0.84 L drink the difference is total —
plain water is excreted back to nominal, an isotonic one is kept. Making it bite on normal drinks is
a balance call (drink volume, or `Electrolytes.UNITS_PER_GRAM_SODIUM`), not a change to the maths.

**Tests.** `ElectrolytesTest` (11) pins the conversion, the sugar coupling (floor, saturation,
monotonicity), the plain-water-versus-ORS osmolality and retention difference, and that a plain drink
contributes no solute. Suite 402 → 413, green.

**Not done / next.** The spec's other Open items (the percolation shape, a thirst-pool maximum) remain;
D-051's recovery draw still charges nothing against sodium or protein at any caller; and no default
drink is electrolyte-replete, so the mechanic is dormant in the shipped config until a pack — or a
balance pass — adds one.

## D-058 — Internal bleeding is read off the wound set, not a stored figure; it presents as HAEMORRHAGIC

**Date:** 2026-10-14

**Context.** Injury Types had two goals left, and this is the first. D-051 landed bleeding as stored
state and explicitly deferred internal bleeding's presentation: "`HAEMORRHAGIC` currently only fed
by `Dysentery`, needs a host-driven contribution path" — the exact task this slice is. The data model
already supported it (`WoundType.INTERNAL` is documented as "bleeding with no external wound to
see… the only evidence is the deterioration of symptoms", and `isExternalBleeder()` is false for it),
and `BLUNT` was already the live producer of an inward bleed (shovel, explosion, generic hit). What
was missing was only the presentation path.

**Decision — the occult figure is inferred from the wound set.** `WoundCare.hasInternalBleed` /
`occultBleed` read internal-ness off the region's wounds: a region carrying `INTERNAL` or `BLUNT`
with no opening bleeds where the player cannot see, so its whole effective bleed is occult. This goes
through `effectiveBleed`, so a tourniquet silences it (the limb is cut off from the body) and a
clotting agent only slows it to `CLOTTING_INTERNAL_FLOOR` — the same answer every other treatment
gives an occult bleed. `Bleeding.occultSeverity` sums it and saturates at 1, because a severity map is
0..1 by contract and a body with two inward bleeds is not worse-presenting than one.

**Decision — host-driven contribution, mirroring the atmosphere's.** `DiseaseEvents.applyInjurySymptoms`
is the same shape as `applyAtmosphereSymptoms`: read the capability, scale the severity, hand the
syndrome to the shared applier. It is gated on `enableInjuries` and its own
`injurySymptomStrength`, independently of `enableDiseases` — a wound must still present when the
infection model is off — and it folds into `syncSymptomsToClient` so the HUD's pain icon reads what
the body actually applies. **External** bleeding does not come through here: a cut bleeds out of a
wound the player can see, and its consequence is the volume loss driving the thirst ladder.

**Why the field was not split.** `WoundCare`'s own comment called splitting `bleeding` into external
and internal "the natural home of the internal-bleeding feature… not done here because nothing that
consumes the split exists yet." A consumer now exists, but only for the *presentation*, and the wound
set already carries the distinction for every region except the both-wounds corner — where "the
visible wound is what presents" is a defensible answer rather than a gap. Splitting the field would
cost a NBT migration, a second setter in `BodyDamage` and a rebalancing of the drain for a
distinction no consumer needs yet. The class comment now records that reasoning, including when to
revisit it.

**Tests.** `WoundCareTest` +6 and `BleedingTest` +4: INTERNAL and BLUNT read as occult, a CUT does
not, the both-wounds corner reads as visible, the tourniquet silences it, clotting floors it, occult
severity saturates, and — load-bearing — a visible cut still drains the body while presenting no
occult bleed. Suite 413 → 423, green.

**Not done / next.** The occult figure is a presentation only; it is not surfaced anywhere the player
can read directly (the board lists a syndrome, not its severity by cause), so a player learns they are
bleeding from the symptoms and not much else. That is the spec's stated intent ("nothing tells the
player they have it"), but it means the first feedback is weakness, not a readout. Splitting the
stored bleed figure, if a consumer needs the two numbers independently of the wound set.

## D-059 — A fracture unites only while it is held and fed, on a curve, and it is its own pass

**Date:** 2026-10-14

**Context.** The second of Injury Types' two remaining goals. Before this slice nothing in the
simulation ever cleared a fracture: `TissueRepair.healPass` skips fractured regions by design
("a flat protein-gated tick would heal a compound fracture as fast as a paper cut"), so the only
exit was `Injury.healAll()` on respawn. A broken limb was permanent, which made the tourniquet's
limb-cost and the splint's ordering bookkeeping rather than a road into recovery.

**Decision — a second, separate pass, with three gates.** `sim/BoneHealing.healPass` runs next to
`TissueRepair` over the same protein pool (called from `NutritionEvents.healRegions`, which
accumulates both returns so one mirror sync covers whichever changed something). It advances only
when (1) the limb is **splinted** — immobilization, the spec's "stop the bleeding, then splint, then
wait" ordering, and the reason the splint is a tool rather than a formality; (2) protein is available;
(3) the region is in fact fractured. Any gate missing costs nothing. That is what makes this healing
something other than a timer: the same fracture mends slowly or barely at all depending on whether the
limb is held and whether the body is fed.

**Decision — the curve is two-phase.** Callus forms fast; consolidation is the slow deposition that
dominates the total. So the rate is `fractureProgressPerPass` for the first half of the union and
that divided by `CONSOLIDATION_SLOWDOWN` (4.0) for the rest, and `BoneHealing.progressPerPassFor`
converts a configured "hours to unite" into the callus rate against the curve rather than beside it —
raise the slowdown and no configured total moves. At the shipped 0.001/pass on a one-second cadence a
splinted, fed fracture takes ~2 game-days to unite, against ~6.7 minutes for a full soft-tissue
repair: deliberately and visibly slower.

**Decision — progress is stored, health is restored on union.** `Injury.RegionState.fractureHealing`
(0..1, NBT `"fractureHealing"`, written only when non-default, absent on old saves) is the healing that
happens *behind* the fracture. The fracture itself stays a clean binary and clears exactly on union,
which keeps `getAggregateHealth`'s invariant ("a fractured region contributes 0, because its health
is 0") true and stops a broken limb reading as half-healed while still broken. Union restores the
limb to full and closes its wounds and bleeding, for the reason `TissueRepair` gives: intact tissue
cannot bleed.

**Charging follows the retained amount.** `TissueRepair` charges for HP the region actually received,
not the HP the pass aimed at; `BoneHealing` does the same, and it matters more here because the
accumulator is a float and the union pass is clamped at 1.0. Charging the aimed progress billed a bone
for union it never stored (measured: 12.0005 g against a 12.0 g price). The test pins the total to
1e-9 rather than 1e-6 for exactly that reason.

**Deliberately not done — the calcium / vitamin D coupling.** Bone healing is genuinely gated on
calcium, phosphorus and vitamin D, and `Micronutrients` already carries those stores with the right
syndromes ("Rickets and osteomalacia", "Osteoporosis and pathological fractures"). They are not read
here: `Micronutrients`' own comment records that no consumer of its stores exists yet and that those
consumers are the next slices. Making fracture repair that consumer would build the nutrition
feature inside injury repair and make bone healing depend on a store whose food column is deliberately
incomplete. The seam is there — the rate is an argument — so the coupling is a small later edit, and
it is listed in the feature spec rather than dropped.

**Tests.** `BoneHealingTest` (13) pins the gates, the curve as a *ratio* (the union accumulator is a
float, so the callus half stops a hair past 0.5 and exact pass counts are not the property), partial
protein buying a partial step (D-008), union completing and reporting its HP restoration, the protein
total, and that bone repair and tissue repair stay separate passes. `InjuryNbtTest` +2 for the
progress round-trip and the absent-key reading. Suite 423 → 439, green.

**Not done / next.** Protein is charged flat per unit of union, so a hand and a femur cost the same —
recorded as balance, not physiology. The unsplinted fracture pauses rather than causing a malunion.
And the calcium/vitamin D rate coupling above, which belongs with the micronutrient consumers when
they land.

## D-060 — Syndromes compose named debuffs; a central ledger sums them, clamped at 1

**Date:** 2026-10-14

**Context.** A syndrome's presentation is a flat ladder of raw effect ids —
`SyndromeDef(syndrome, display, List<SymptomTier>)`, `SymptomTier(threshold, effectId, amplifier,
duration)` (D-044). That is not a composition: the same vanilla effect (`weakness`) is named
independently by nine syndrome files, each with its own threshold, and the "stacking" between them
is whatever vanilla does when two `MobEffectInstance`s of the same effect are added in the same
tick. There is no single place that decides the body's final debuff state, and two causes of the
same presentation cannot be reasoned about together.

**Decision — a debuff is an atom, a syndrome composes them, flat.**
- `Debuff` is a named key; `DebuffDef(id, effectId, List<DebuffTier>)` owns the effect and *its own*
  threshold→amplifier ladder. The first-party vocabulary is Java (`sim/disease/Debuffs`), not JSON,
  because a debuff must resolve to a registered `MobEffect` and a data file that names nothing is
  the silent failure this mod keeps refusing (D-026). A pack tunes a ladder through its syndrome
  data, not by inventing effects vanilla cannot register.
- `SyndromeDef(syndrome, display, List<Debuff>)` — a **flat set** of debuffs, no nesting, no
  per-contribution threshold. `gastrointestinal -> {confusion, hunger}`. `neurological -> {}` stays
  the tracked-but-silent case.

**The ledger.** `sim/disease/DebuffLedger` is the one place the stacking math lives. It folds every
active syndrome into `Map<Debuff, Double>` — each syndrome adds its severity to each debuff it
composes — then **clamps every debuff at 1.0**. Summing raw then clamping is associative, so the
result does not depend on iteration order. Two failing systems at 0.6 read as one saturated 1.0,
not 1.2 and not a max that ignores the quieter cause.

**Two aggregation layers, deliberately different.** Causes -> syndrome stays **fuzzy-OR**
(`DeficiencyDisease.fuzzyOr`, D-044: iron and folate both cause anaemia, and two half-empty causes
are one 0.75 presentation). Syndromes -> debuff is the new **saturating sum**. The layers answer
different questions: fuzzy-OR answers "how anaemic is this body", the sum answers "how much
`slowed_motion` is this body under from every cause at once".

**Known behaviour change, not silently absorbed.** Sepsis mixes ladders:
`poison amp0 @0.0`, `weakness amp1 @0.5`. A debuff owns one canonical ladder, so `weakness` becomes
`{0.0->amp0, 0.5->amp1}` for every composer, and sepsis at severity 0.1–0.4 now presents a mild
weakness where it previously presented none. Accepted: the old ladder was an artefact of effects
being copied per syndrome, and "weakness is weakness" is the more honest reading. It is recorded
here rather than discovered in a diff.

**Corrects an earlier claim.** The symptom HUD does **not** have to fold to the debuff layer. Its
three icons (fever, pain, fatigue) read syndrome *keys* through `Syndromes.FEVER/PAIN/FATIGUE`, not
effects, so the HUD and the body cannot disagree about a debuff — they are not measuring the same
thing. `FeltSymptoms` is unchanged.

**Consequences.** `SymptomTier`'s flat per-syndrome `effectId` is replaced by the debuff's own
`DebuffTier(threshold, amplifier, duration)`; the syndrome JSON's `effects:[{threshold, effect,
amplifier, duration}]` becomes `debuffs:["immersivehealth:slowed_motion", ...]` and each debuff
carries its ladder. `DiseaseGuideScreen.effectLine` reads the composed debuffs. **Knowing behaviour
change, recorded rather than silent:** sepsis's weakness now presents at lower severities (above).
This entry does not decide macro-nutrition or body composition; those are D-061 onward.

## D-061 — Calories are derived; body mass is an injected attribute, not derived; BMI follows mass

**Date:** 2026-10-14

**Context.** The request was to give the player a monitorable food model and to consider "calories"
and "BMI" as replacements for the abstract "energy" reading. The three macro pools are already in
**grams**, so calories already exist as `4*protein + 4*carbohydrate + 9*fat` — a readout, exactly as
`getProteinFraction()` is.

**Decision — calories are a derived readout, never a store.** A calorie tank beside the three pools
is a third currency that will disagree with the macros the first time a drain rate changes. The
number is computed for the panel and named in kcal; it is not persisted.

**Decision — body mass is an injected attribute, not derived.** The gap the calorie question was
really pointing at is *balance over time*: the pools are capacity, not surplus/deficit. That is body
composition, and its central quantity is **body-fat fraction** — the one new stored field. But mass
itself is deliberately **not** derived from composition, because a genetics system or a
character-creation model is the intended future owner of a character's base mass. IH owns only the
**delta** (fat gained/lost, lean gained/lost) written against a base it does not own — the same
shape as D-043's registry seam: the state has an owner, and IH is a contributor.

**Decision — BMI is `mass / height^2`,** read from the injected mass and a height the body carries.
Fat mass comes from body-fat fraction; lean mass reads `Musculature`. Surplus trends fat up; deficit
burns fat to a floor, past which it catabolises lean via the existing `Starvation` atrophy path —
which already models exactly this for the pathological case. The panel shows mass and BMI; both are
readouts of the composition field and the injected mass.

**Consequence.** One new stored scalar (body-fat fraction) plus an injectable base mass; no new
currency. A future genetics/creation mod supplies mass through the seam; today nothing does, so the
injected value defaults to a well-fed adult baseline.

## D-062 — Macro malnutrition joins the disease framework as deficiency diseases (amends D-038, D-044)

**Date:** 2026-10-14

**Context.** D-038 recorded four malnutrition consequences (muscle weakness, metabolic depression,
anaemia/hypoxia, B1 neuropathy) as data-only placeholders. D-044 wired an acting layer, but only for
**micronutrients** — and it says explicitly that "the other eleven stores stay display-data on
purpose". Macro deficiency was never wired: `Nutrition.isProteinDeficient()` /
`isCarbohydrateDepleted()` / `isFatDepleted()` have zero callers, and nothing in the sim slows a
starving-but-not-yet-catabolising body. This amends D-038 and D-044's display-data clause **for the
macro half**, and it does **not** touch D-024 (which is about nutrition persisting across death).

**Decision — macro malnutrition joins the disease framework; it is not a parallel system.**
`DeficiencyDisease` is already "a disease that *is* the absence of something" (`Anaemia`,
`Beriberi`, `MineralWeakness` are subclasses, severity from the body each tick, treated by
`TreatmentClass.NUTRITIONAL`). Protein and carbohydrate depletion become subclasses the same way,
so they join the **one** applier (`DiseaseEvents`) and the **one** ledger (D-060). The dead
predicates become the deficiency's own severity read, not a separate effect path.

**Decision — the macro presentations, as debuffs.** The requested consequences map to debuffs:
reduced movement -> `slowed_motion`; reduced strength -> `weakness`; impaired healing -> the
existing protein gate on `TissueRepair` (an input, not a debuff). **Reduced energy is not a debuff**
— it is an input to `KinesisModifiers` (stamina drains faster / regenerates slower), because
"energy" is `Stamina`/`Endurance` and has no mob effect that honestly represents it.

**Consequences.** The three uncalled `Nutrition` predicates gain their consumer; a starved body's
speed and strength follow from the same ledger that runs every other presentation. The starvation
phases (`sim/Starvation`) remain the terminal path and are unchanged.

**Amendment (fat).** The first implementation wired only protein and carbohydrate, which
under-delivered this decision — all three dead predicates were to gain their consumer. Fat
depletion is the third subclass (`fat_deficiency`). It presents `DERMATOLOGICAL` (a failing skin
barrier and impaired wound healing, the hallmark of the essential-fatty-acid shortage) and
`ENDOCRINE` (hormonal and mood disturbance) — the two presentations that had no causing disease.
Its onset sits **below** the other two (`FAT_DEFICIENCY_ONSET = 0.05`) so symptoms appear while the
reserve still holds a floor, ahead of `Starvation`'s terminal phase; the deficiency band is not the
lethal phase, which is the whole reason fat depletion needs a graded presentation and not only the
terminal path. The fat-soluble vitamin knock-on (A/D/E) is **not** a fourth presentation — it is
emergent, through D-063's absorption gate feeding the existing vitamin diseases. `isFatDepleted()`
is replaced by `fatDeficiencySeverity()` on the same ramp shape as the other two macros.

## D-063 — Micronutrient deficiency is "silent hunger": it slows macro absorption

**Date:** 2026-10-14

**Context.** The stores in `Micronutrients` are drained, persisted and displayed but "read but not
yet acted on" (their own class comment). D-044 gave the micronutrient deficiencies three syndromes
(WEAKNESS, METABOLIC_DEPRESSION, ANEMIA) through the disease framework. The request is a second,
quieter consequence: a body can eat enough calories and still not recover, because the cofactors
that let it use them are missing.

**Decision — extend D-010's absorption cap with a micronutrient factor.** D-010 made absorption
musculature-derived and hard-capped. The cap now also carries a micronutrient-cofactor factor, so a
deficient body absorbs a smaller fraction of what it eats. This is the "silent" half: the macro
pools look adequately fed, but the effective intake is not.

**Decision — the loud half stays the syndrome.** Anaemia (endurance cap), B1 (strength), etc. remain
`DeficiencyDisease` presentations folded into the D-060 ledger. "Stacking onto debuffs" *is* the
ledger fold; no second mechanism is introduced.

**Consequences.** `D-010` is amended (the cap gains an input, it does not change shape). The
micronutrient stores finally acquire a behavioural consumer, closing the "read-only numbers" state.
Sliders that mute symptoms (`micronutrientSymptomStrength`) do **not** mute absorption — muting a
presentation must not feed the body better, the same promise every other symptom slider makes.

**Amendment (where the gate actually sits).** The paragraph above points at "D-010's absorption
cap", and that cross-reference is wrong. D-010's absorption is *damage* absorption — a
musculature-derived, hard-capped combat quantity: what a hit soaks up. Wiring it to micronutrients
would couple the gut to a combat stat and would not produce the stated consequence at all, since
absorbing a blow is not eating. The consequence this decision describes — "absorbs a smaller
fraction of what it eats" — is *nutrient* absorption, so the gate sits on the intake path
(`NutritionEvents.detectIntake` → `Nutrition.addNutrition`) and only the *shape* is borrowed from
D-010: a derived factor, hard-bounded rather than open-ended, with the balance number supplied by
config as every other pure read in `capabilities`/`sim` does.

Four things the implementation fixes that this text left open:

- **The factor reads `Micronutrients.worstDeficiency()`.** Not a curated "metabolic cofactor" list:
  such a list would be a second, unvalidated estimate of a quantity the class already computes, and
  it is the number the panel's summary line reports. Any hole in the diet leaks, which is the honest
  reading of "the cofactors that let it use them are missing" — a no-salt diet is a malnourished one
  even though sodium does not metabolise carbohydrate.
- **Macronutrients only.** The micronutrient credit is deliberately *not* scaled. A body short of
  thiamin has to be able to fix that by eating thiamin; scaling the credit by the deficiency would
  make the shortfall self-sealing, and would break D-008's "eating is never blocked" promise by
  starving the store that was meant to be refilled.
- **A separate knob.** `macroAbsorptionDrag` (default 0.3, range 0..1, 0 disables) is the config
  value; it is not `micronutrientSymptomStrength` and is not muted by it, which is the physiology-
  vs-presentation split this decision already claimed but had no setting for.
- **The factor is applied to the meal, not inside the store.** `addNutrition` stays a pure store;
  being short of a cofactor is a property of the *eater*, so the scaling is the caller's. The
  surplus-to-adipose path (D-065) is downstream of it and needs no separate treatment: a meal that
  lands short is a meal with less overflow.

## D-064 — Respiration is lung health; accumulated lung damage sets the respiration rate

**Date:** 2026-10-14

**Context.** Physical development names "lungs" as a trainable capacity (longer runs). The question
was whether that is a new Musculature-style axis or the existing `Respiration`.

**Decision — lungs are `Respiration`, and it is a health axis, not a new stat.** `Respiration`
already carries lung damage and presents it as `Syndromes.RESPIRATORY` (D-044's one-applier note).
Accumulated lung damage determines the respiration rate; there is no second "lung capacity" number
beside it. Conditioning lowers the rate at which damage accumulates and how fast it clears, but it
does not get a separate pool — the same "one capability, read by consumers" rule as D-063.

**Not decided here.** Whether elite conditioning should raise an *effective* capacity above the
healthy baseline, or only improve damage recovery, is left to the physical-development spec; the
decision is only that the axis is `Respiration` and not a new one.

## D-065 — Body composition is a capability, and both BMI extremes are its consequences

**Date:** 2026-10-14

**Context.** D-061 settled the reading — body mass is *injected*, BMI is mass/height², and body-fat
fraction is the one scalar composition stores — but nothing implemented it, and the whole question
was still open when the request arrived: does nutrition have a downside at all, and if a body eats
more than it can use, does that mean anything. The request answered both in one pass: yes, there is
a body-composition capability; surplus is unhealthy (fat gain, cardiometabolic risk) and so is a
BMI below the normal band; and the numbers should be visible.

**Decision — a third composition capability, with the fat-free base as the injected half.**
`BodyComposition` holds three doubles: `fatFreeMassKg` (54.6 default = a 70 kg adult at 22% body
fat), `bodyFatFraction` (the stored scalar, 0.22 default), and `heightMeters`. Total mass and BMI
derive from those, so overeating raises measured mass instead of leaving it fixed while only the
split moves. This reads D-061 faithfully: the frame is the part IH cannot derive, the adiposity is
the part gameplay moves, and neither belongs in `Nutrition` — a tank of fuel is not the shape of the
body carrying it.

**Decision — both directions move, at one conversion.** Surplus is the energy past the macro pools'
capacity, which is why `Nutrition.addNutrition` now *returns* it instead of letting it vanish at the
top of the tank; deficit is the fat a tick actually spent (the pool drop, glycogen already gone).
Both convert at `KCAL_PER_KG_BODY_FAT = 7700`, so maintenance does not drift, and adiposity clamps
to a survivable band (3%–65%) rather than emptying or running past physical plausibility.

**Decision — the BMI consequences are two more `DeficiencyDisease` subclasses, not a new mechanism.**
`Underweight` (BMI below 18.5, ramping to full severity at 15) presents `WEAKNESS`; `Obesity` (BMI
above 25, full at 40) presents `ENDOCRINE` and `METABOLIC_DEPRESSION`. They subclass
`DeficiencyDisease` because that is mechanically what they are — derived from the body every tick,
not caught, answered by diet — even though "obesity" is a poor fit for the word *deficiency*; the
class's behaviour, not its name, is what the engine sees. This keeps the promise of D-062: one
applier, one ledger, no parallel path for composition. The syndrome vocabulary has no cardiac
syndrome, so the cardiometabolic half lands on ENDOCRINE + METABOLIC_DEPRESSION rather than
inventing one; a cardiovascular condition remains possible later as its own disease.

**Decision — mass and BMI are readings on the sample, drawn beside the plate.** Both are appended
to `BloodPanel`'s macro rows when a composition is present — the same conditional shape as the
hydration row, so an older sample omits them rather than printing a fabricated body — and the
nutrient screen draws them to the right of the plate, not as an eighth slot: the seven slots are
nutrient tracks, and a body's mass is not a nutrient. The needle captures composition at the draw,
because a reading cannot be reconstructed after the fact; the codec already serialises rows
generically, so no wire change is needed.

**Consequences.** Nutrition finally has a downside below zero as well as above, which closes the
long-standing "nothing starves you" gap (D-024's adjacent question, now answered). Composition
persists across death with the other life-story state, `deficiencyHost` now requires the capability
before it will claim a body, and the panel's BMI row carries the worse of the two severities so an
out-of-band reading is visible where it is already read.

**Not decided here.** Who injects height and frame size (a future genetics/creation mod), and
whether a chronic cardiovascular condition should eventually present its own syndrome, are both
left open — this decision is that composition is a capability, that both BMI extremes act through
the existing ledger, and that the numbers are shown.

## D-066 — Absorption is consumed at the damage pipeline, sized by the region's better axis

D-010 settled that absorption is musculature-derived and hard-capped. This is the implementation
that makes it real, and it settles the four things D-010's text left to the code.

**Decision — the pool is stored, the ceiling is not.** `Injury.RegionState.absorption` is the
*spent* part (`"absorption"` NBT, written only when non-zero, like bleeding and coldExposure);
capacity is derived every time it is needed from the region's own musculature. A body that loses
conditioning loses the ceiling with it, with no migration and no stale number saved from when it was
fit. The mirror-image of the composition split in D-065 — store what gameplay moved, derive what the
body's shape implies.

**Decision — consumption lives on the damage pipeline, not inside `BodyDamage`.** This is the part
that would have been tempting to get wrong, because `BodyDamage.apply` *is* the whole damage model
for a region. It is also the path that starvation (`NutritionEvents`) and tourniquet necrosis
(`WoundCare`) run through, and neither is impact: no amount of muscle soaks up your own tissue dying
for want of blood or food. So absorption is spent in `DamageEvents.onLivingDamage` before the region
is touched, and `BodyDamage` stays exactly as it was, with no caller churn and one place per concern.
A hit the pool entirely soaks is short-circuited there — it must not reach `BodyDamage`, or the
profile's wounds would be stamped onto tissue the blow never opened and wound exposure would be
reported to the disease model for a hit that broke no skin.

**Decision — a region reads its own group's *better* axis, and the head reads nothing.** Only one
axis is ever trained per group today: running raises CHEST and LEGS conditioning, melee raises ARMS
strength. Reading a named axis would leave half the groups permanently at zero, so capacity reads
`Musculature.toughness`, the greater of a group's conditioning and strength. CORE stays the reserved
group the spec describes rather than being spent on a region it does not describe, and HEAD reads no
group at all — there is no muscle group for a skull, and inventing one (or quietly pointing the head
at CORE, which is trunk stability) would be a fabrication the rest of the sim would have to honour.

**Decision — zero training is zero absorption.** `capacityBase` defaults to 0, so an untrained
body's damage is exactly vanilla and every point of the pool is earned — the same "training is a
reward, never a debt" reading as the melee-damage coupling landed alongside it (`sim.CombatForce`).
The cap is a knob
independent of the per-toughness rate on purpose: a mistuned rate cannot lift a limb past the
ceiling, which is what stops "crazy levels of absorption" from being one config edit away. It is
spent before health and trickles back at `regenPerSecond`, and recovery is never gated, like every
other recovery in the mod.

**Still open, from D-010.** Whether an absorbed hit leaves a visible contusion. Absorption here is
silent — matching the user's own description of it as "resistant to damage" — and the measurements a
bruise would need (how much was soaked, on which region) are all still on the table at the call
site, so the answer stays a caller's choice rather than something baked into the pool.

## D-067 — Training buys endurance, age gates potential: drain efficiency anchors at the untrained body, and age is a scalar with a switch

The musculature couplings had two `// musculature stub` comments standing in the code, and the Age
goal had none of its consumers. This lands both and pins the anchor points, because both are the
kind of curve where the *reference* choice matters more than the endpoint.

**Decision — drain efficiency is anchored at the untrained body, not at fitness.** The javadoc stub
proposed `0.6 + 0.4 * conditioning`, so an untrained player drained at 0.6 and training bought 0.4 of
headroom. That reads the pool backwards: it makes the untrained body a penalty and training the
absence of one, which is the "debt" shape this project has repeatedly rejected. Implemented instead
as `1.0` untrained easing to `0.6` elite (`sim.Kinesis.drainEfficiency`, gain
`KinesisModifiers.CONDITIONING_DRAIN_EFFICIENCY = 0.4`). Same elite endpoint, reference point moved
to zero training: vanilla balance is preserved exactly, and every point below elite is something a
body earned rather than something it was spared. This is the same reading as the melee coupling
landed beside it — *training is a reward, never a debt*.

**Decision — the musculature-to-regen stub was deleted, not implemented.** `staminaRegenMultiplier`
no longer multiplies by a fitness term. Fitness buys a cheaper stride (drain), not a faster tank
(regen); stacking both compounds into a trained player who can neither tire quickly nor stay tired,
which is the failure where conditioning stops being a trade. No spec goal names musculature → regen,
so nothing is owed; restore only if a goal asks for it.

**Decision — Age is a scalar, not a capability, and it is switchable.** No in-game aging unless a
world asks for it. `sim/Age` is pure and config-free: `musculatureCeiling(years, gating)` ramps a
child `0.5 → 1.0` at 18, holds flat to 40, then `-1%/yr` floored at 0.4; `regenFactor(years, gating)`
holds to 40 then `-0.5%/yr` floored at 0.7. `physicalDevelopment.enableAge` (default true) is the
master switch and `ageYears` (default 30, range 0..100) is the input; `gating=false` forces both
factors to 1.0.

**Decision — Age is a scalar, not a capability, and it is switchable.** No in-game aging unless a
world asks for it. `sim/Age` is pure and config-free: `musculatureCeiling(years, gating)` ramps a
child `0.5 → 1.0` at 18, holds flat to 40, then `-1%/yr` floored at 0.4; `regenFactor(years, gating)`
holds to 40 then `-0.5%/yr` floored at 0.7. `physicalDevelopment.enableAge` (default true) is the
master switch and `ageYears` (default 30, range 0..100) is the input; `gating=false` forces both
factors to 1.0.

**Decision — the default changes nothing, and the ceiling caps potential rather than granting it.**
The default age, 30, sits inside the 18-40 peak window where both factors are exactly 1.0, so a
default-configured world is bit-for-bit the world before this decision. The ceiling is enforced at
the write (`Musculature#train(..., ceiling)`) *and* by `Musculature#cap`, because it is config-driven
and can fall between sessions: a body trained to full under `ageYears=30` is above the ceiling the
moment the config says 60, and strength does not decay on its own. The regen factor scales the
**rate only, never the ceiling** — an old body still banks the pool its musculature justifies; it
just takes longer to refill. Both floors are reached exactly at `MAX_YEARS = 100`, so neither is
decorative.

## D-068 — DisplayScale formula continuity: 10..70 band, not 30..70

Per D-030, each row carries its own safe floor and safe ceiling, and `DisplayScale.toReadout`
maps fraction → readout 0–100 with three zones: red (≤ floor), white (floor, ceiling), red (≥ ceiling).
The bar's colour thresholds are: readout ≤ 10 red, 10–90 white, ≥ 90 red. With the default floor
of 0.1 and ceiling 1.0 a store at 10% reads 10 (red), at 55% reads 50 (white), at 100% reads 70
(white). A full store can never be red at ceiling 1.0. This continuity (10 at floor, 70 at ceiling,
not 30 at floor) ensures the red zone at the low end stays detectable while a full store is always safe.

Decision recorded 2026-10-15.

## D-069 — FoodData policy: eaten-detection cursor only

Vanilla `FoodData` is kept solely as the **eating-detection cursor** — the tick that advances when
the player successfully eats an item. All downstream uses (sleep quality, saturation endurance, any
future hunger-linked mechanic) read from the mod's own fuel pools (`Nutrition`). This means a player's
vanilla hunger bar is decorative and does not drive any ImmersiveHealth mechanic. The decision is
deliberate: it makes the mod's nutrition system the single source of truth and avoids the double-accounting
bug where vanilla hunger would silently disagree with the mod's tanks.

Decision recorded 2026-10-15.

## D-070 — BloodPanel.row safe bands now carry per-row floor/ceiling

The `BloodPanel.Row` record now carries `safeFloor` and `safeCeiling` fields (introduced in D-030,
fully wired in BloodPanel.from() and BloodPanelCodec). Every macronutrient row maps onto a clinical
0-100 scale via its own per-row safe floor and safe ceiling: a full store renders at 70 (white), never
red, and sodium is the only row that can legitimately go red at the top with its ceiling of ~0.6. This
is enforced by the three-branch `DisplayScale.toReadout(fraction, safeFloor, safeCeiling)` formula and
carried through the NBT wire format in BloodPanelCodec. The codec write/read handles absent keys with
defaults (ceiling 1.0, floor 0.1).

Decision recorded 2026-10-15.

## D-071 — Medication is unified into a NBT-driven container

**Status:** superseded by D-072 | **Date:** 2026-10-16 | **Phase:** features

**Context:** Health & Disease shipped ~94 medicines as many individual items (syringes, bottles, pills). Porting and maintaining 94+ classes, each with its own use/tooltip logic, is a layering liability. The staged-items design (register many, graduate one-by-one) was appropriate initially (D-020). However, once effects are driven by the capabilty/Nutrition/Disease model, physical form (tablet/capsule/bottle/syringe/oral liquid) and chemistry (MedicationType) are orthogonal.

**Decision:** The unified `MedicationContainerItem` (NBT: `Medication`, `Form`, `DoseMg`, `Remaining`) is the canonical way forward. 
- Form determines presentation (geo, tint target, consumption semantics).
- MedicationType determines pharmacology (supplement vs drug; effect couplings).
- Use() dispatches by type/category rather than per-item class.

**Consequences:**
- The staged item registrations that are covered by this migration are retired. The upstream names still need to resolve (lang/assets may be remapped) — the specific mapping is handled in the implementation, but the direction is "one container class, many NBT variants".
- Geo items may be reused; tinting is applied based on MedicationType.color at render time for the relevant geo shapes.
- Modularity: sim remains free of block/item references (treatments feed sim capabilities). Core sim package has no block/item references (hospital DoD #7).

## D-072 — Medication is one item per substance (reverses D-071)

**Status:** accepted | **Date:** 2026-10-16 | **Phase:** features | **Supersedes:** D-071

**Context:** D-071 unified every medication into a single NBT-driven `medication` item. In
implementation the design did not hold up against the shipped assets:

- The item's tooltip and message lang keys (`medication.tooltip`, `medication.supplement.taken`, …)
  were never added, so the item rendered raw translation keys.
- `MedicationContainerItem.create()`, the only creative-tab entry point, built a **new, unregistered**
  `MedicationContainerItem` per stack — stacks the item registry would not recognise.
- The `Form` → geo map sends `TABLET`/`CAPSULE` to a `powder` geo for which **no `powder.png` texture
  exists**, so the unified item could not render most of its own declared forms.
- The upstream art is per-substance, not per-form: `ibuprofen`/`ibuprofenbottle`,
  `lamivudine`/`lamivudinebottles`/`lamivudinepowder`, `morphine_syringe`/`morphine_injector`,
  `ribavirinsyringe`/`ribavirininjection`, and so on. One item cannot select among them.

**Decision:** Medication is one item per substance. Each promoted substance is a real registered item —
`content.medication.MedicationItem` (static model) or `GeoMedicationItem` (geo model) — carrying its
`Form` (always) and `MedicationType` (where the substance has one; `null` for generic containers such
as `medibottle` and `alcohol`). The item identity is the medication: no stack tag and no shared
registry to resolve it through. `content.medication.Medication` is the marker interface that
`MedicalItems.isMedical` tests, so both renderers are covered without enumerating concrete classes.

**Consequences:**

- `MedicationContainerItem`, `MedicationRegistry` and `ClientMedicationTint` are deleted, along with
  `ModItems.MEDICATION` and `models/item/medication.json`.
- `MedicationType` and `Form` remain as the pharmacology vocabulary and per-item metadata; they are no
  longer a stack-NBT lookup.
- The 34 promoted substances moved from the STAGED tab into the working HOSPITAL tab. The remaining
  staged items are the inert reagents, empties and instruments (blood samples/needle, breath mask,
  empty/broken containers, tool kit, the four protoplasm items, statedetector, surgicalinstruments,
  cans, dp).
- `use()` is still a shell — consume one dose and report it; refillable forms (bottle/tub/tube) are
  left in place. Pharmacology, effects and doses-per-container remain the overhaul phase.
- Medication item stack size is 1 (discrete vials, ampoules, boxes).
- The modularity guardrail from D-071 still holds and still matters: the sim package stays free of
  block/item references.

Decision recorded 2026-10-16.

## D-073 — Medication asset ownership: one PNG per item id

**Status:** accepted | **Date:** 2026-10-16 | **Phase:** features | **Supersedes:** (none)

**Context:** Medications were mixed — static items borrowed generic textures (flu, flu2, ib, maop, sprout, in) and geo items borrowed numbered variants (bottle2–7, inject2–4, oral2–3, the brinject/cbrinject family). This makes it impossible to treat each substance's icon as distinct without forking displaysettings in confusing ways and blocks the "one item per substance, own art" direction.

**Decision:** Every medication item (the 34 per-substance items) owns `textures/item/<item_id>.png`. 
- Static items: model `layer0` = `immersivehealth:item/<id>`.
- Geo items: displaysettings GUI `perspectives.gui.textures.layer0` = `immersivehealth:item/<id>`; base/3D textures unchanged. The 3D shape texture remains the geo family texture (the geo model still points at its canonical shape texture); the GUI tab icon is the item-id texture.
- Temporarily copy existing art into those filenames so assets remain loadable (foundation only). Real art can replace copied PNGs later.

**Consequences:** asset files now 1:1 with item id; easier to swap art per substance; the prior "share a base texture + tint later" is still possible. No runtime logic change except asset paths.

Decision recorded 2026-10-16.

## D-074 — An antiseptic is topical prevention, not a class-wide cure

**Status:** accepted | **Date:** 2026-10-16 | **Phase:** features | **Supersedes:** (none)

**Context:** Wiring the medication system (D-072/D-073) made the disease model's `treat()` reachable
for the first time. `Cause.BACTERIAL` listed both `ANTIBIOTIC` and `ANTISEPTIC` as cures, so a dose of
`ANTISEPTIC` — and, once the disinfecting tape was wired to the model, a wipe on *any* wound — cleared
every bacterial condition on the body: a wound infection, but also cholera and dysentery, which are
water-borne and systemic. `treat()` is class-gated by cause and body-wide, so it cannot be aimed at one
disease or one region. A wound dressing curing dysentery reads as broken.

The taxonomy had already said what an antiseptic is: `TreatmentClass.ANTISEPTIC`'s own doc reads
"Cleans and protects a wound before or instead of a systemic antibiotic." The bug was that
`Cause.BACTERIAL` also listed it as a cure class.

**Decision:** An antiseptic is topical and preventive, and the model now says so, in three parts.

1. **Topical prevention is its own primitive, not `treat`.** `DiseaseEngine.prevent(state, disease, region)`
   removes cases of one named disease that are still *incubating* and sit on the *exact* region.
   Region is identity (a case elsewhere is out of a topical agent's reach); phase is the gate (a
   presenting infection has taken and a lotion does not reach it); disease is by identity (one
   disease, not its cause). Content reaches it through `DiseaseFramework.preventWoundInfection(player, region)`,
   which names `WoundInfection`.
2. **Wound care calls it on success.** `Treatment.disinfect(player, injury[, region])` runs the
   wound-care operation and, on `APPLIED`, prevents a wound infection on the cleaned region. Both the
   held-item flow (`DisinfectionTapesItem`) and the panel flow (`ApplyTreatmentToRegionPacket`) go
   through it. This is the first per-disease targeting in the model.
3. **`ANTISEPTIC` is removed from `Cause.BACTERIAL`.** It stays a `TreatmentClass` so the concept has
   an identity — as `SYMPTOMATIC` does — but no cause lists it, so it is never a class-wide cure and
   the information board never offers the tape as medicine. `DiseaseMedicine` drops its `ANTISEPTIC`
   map entry. Antibiotics remain the cure for a bacterial infection, established or not.

**Consequences:**

- A wound infection caught from a dirty cut can be prevented by disinfecting that region before it
  presents, and cured — once presented — only by an antibiotic. The two are no longer the same action.
- Cholera and dysentery can no longer be cleared by a wound-care item under any path.
- `TreatmentClass.ANTISEPTIC` now mirrors `SYMPTOMATIC`: a named class that no cause treats, realized
  through a non-`treat` path (topical prevention rather than presentation relief).
- The public `Treatment.apply` adapter is unchanged (still a pure `Injury -> Outcome` function); the
  player-aware disinfect is passed as a lambda, since the operation now reaches the disease model.
- If a future disease is genuinely curable by an antiseptic applied as a course, that is a new,
  deliberate decision — it must add the class to its cause and re-introduce a `DiseaseMedicine` entry,
  not lean on this one.

Decision recorded 2026-10-16.

## D-075 — Meal nutrition is derived from recipe ingredients; directed rows only cover the substrate

### Context

The food table stated vanilla; Farmer's Delight and Butchery foods were a "datapack or nothing" case:
live with FoodData, no nutrition. The user asked for built-in values covering both mods AND a general
formula that computes a meal's nutrition from its raw recipe ingredients.

Two facts made a hand-authored-everything response unattractive. Butchery alone declares ~120
raw/cooked cut pairs — writing every cooked variant would mean the same grams in four places
(row, datapack file, future mod version, addon). And FD's meals are dozens of
pot/shapeless recipes whose outputs are assembled foods; a static table ages out the moment any pack
edits a recipe.

### Decision

1. **Meals derive; substrate is hand-written.** A new pure core (`nutrition.MealDeriver`) computes a
   meal row from the rows of the recipe's food ingredients: macros sum × counts ÷ servings; vitamin C
   scale ×0.7 for heat-processed outputs; any micronutrient column any contributor does not model
   stays NOT_MODELLED; an ingredient with no row at all voids the meal. The runtime half
   (`nutrition.DerivedNutrition`) finds recipes per handled type (crafting, smelting, smoking,
   campfire, `farmersdelight:cooking` by registry string — no compile dependency), resolves tag
   ingredients to a candidate row (vanilla preferred), excludes containers (bowl, bottle: no row +
   no FoodProperties), and caches per item.
2. **Rows for raw inputs, not cooked variants.** Built-in rows hand-write the FD substrate (crops,
   dough, pasta, bacon, cuts, milk bottle, pie crust, salt-free broth) and Butchery's offal +
   undocumented-recipe items (heart, liver, kidney, intestines, lungs, stomach, tongue, sausage,
   blood sausage, minces, plus macro-only rows for the exotic fauna). Cooked FD variants and all
   Butchery `cooked_*` pairs are deliberately NOT hand rows: they derive from their shipped
   smelting/smoking/campfire/pot recipes.
3. **Precedence is datapack > built-in table > derived.** `Values.lookup` consults derivation ONLY
   when no row exists anywhere. `Values` gains a `derived` flag; derived rows are marked
   (`nutrient.tooltip.derived`) and never claim measurement authority (D-026 discipline).
4. **Bound and invalidated at every resource reload** (AddReloadListenerEvent): recipe edits must
   change derivation, never survive on a stale answer.
5. **Rows marked in the ledger, not in code comments only**: USDA analogue attribution lives in the
   table's comments; microns unmodelled rather than guessed on exotic meat.

### Consequences

- FD meals (stews, sandwiches, noodle dishes, pies) get full nutrition at zero datapack cost when FD
  is installed; FD addons and Butchery cooked cuts derive for free.
- An unmeasured ingredient in a meal makes that column, or the whole meal, disappear — visible
  omission, not silent mis-nutrition.
- Ingredient basis is "one item as the mods serve it"; recipes mass-checked against table rows inherit
  the vanilla wheat-vs-bread basis quirk documented in the table (datapatch can correct per food).

Decision recorded 2026-10-20.

## D-075a — Derivation recursion, binding self-heal, and pot-type registry resilience (amends D-075)

First live-world test (user screenshots: FD foods with no nutrition block at all) showed three
failures the original D-075 shape allowed:

1. **One level of derivation was not enough.** FD's sandwiches demand `forge:cooked_bacon` — an
   intermediate with deliberately no hand row (it should derive from its smoking recipe). The
   ingredient resolver read only static rows, so every meal one step below the substrate voided as
   "food with no data". Amended: an edible candidate with no static row is derived recursively, with
   a per-thread in-flight guard (a recipe graph that re-enters an in-flight item treats that
   ingredient as unknown and voids, rather than looping).
2. **A bind that fires before the server handle is reachable stayed null forever.** `onServerReload`
   runs at every resource reload, but the very first datapack load can precede the server hook;
   `lookup` now retries the bind on demand and logs a clear WARN when it has never bound — a tooltip
   that shows nothing must be attributable to a cause in the log.
3. **The FD cooking-pot RecipeType may live in either registry.** Looked up from
   `BuiltInRegistries.RECIPE_TYPE` and then `ForgeRegistries.RECIPE_TYPES` (DeferredRegister backing
   registries have differed across Forge versions); the outcome is logged at bind, so "pot meals
   have no derived rows" is visible rather than silent.

Also confirmed against the FD 1.3.4 jar: `beef_patty` (smelting from `minced_beef`) and
`bacon_sandwich` (bread + `forge:cooked_bacon` + cabbage + tomato) both derive once recursion and a
bound manager exist; if the user's screenshots still show a bare tooltip after these fixes, the
prime suspect becomes "the running jar predates the deriver" and the checked logs settle it.

Decision recorded 2026-10-20.


## D-075b — The cutting board is a recipe type; the voiding edibles get rows (amends D-075)

Second live-world test (user screenshot: ten FD items bare — gleaming_salad,
rice_roll_medley_block, roast_chicken, stuffed_pumpkin, honey_glazed_ham(_block), shepherds_pie,
noodle_soup, kelp_roll, kelp_roll_slice). Three distinct causes, one fix class: the substrate and
the scanner were both incomplete.

1. **FD's cutting board is a real JSON recipe type**, not block code. Feast slicing (kelp_roll →
   3 slices, cake/pie portioning) and meat carving (vanilla chicken → 2 chicken_cuts + bone meal,
   ham → porkchops) are `farmersdelight:cutting` recipes. Without scanning that type, every
   serving/slice item had no derivation path at all. Decompiled FD 1.3.4
   (`CuttingBoardRecipe.m_8043_`, i.e. `getResultItem(RegistryAccess)`) returns exactly
   `results.get(0)` — the PRIMARY result — so the existing single-result match picks the food and
   correctly ignores by-products (bone/bone_meal). `rollResults` randomness never touches the
   tooltip path; derived rows carry the recipe's nominal yields. The cutting type joins the pot
   type in the dual-registry lookup (`BuiltInRegistries` then `ForgeRegistries`) with outcome
   logging.
2. **Four vanilla/FD edibles had no row, and an edible with no row voids every recipe it touches**
   (D-026 discipline applied against the table itself): `minecraft:dried_kelp` and `minecraft:kelp`
   voided the entire kelp/noodle roll family; raw `minecraft:chicken` was the only vanilla meat
   with no row (every chicken-cutting recipe needs the parent); `minecraft:cooked_mutton` would
   have voided shepherds_pie. Rows added with measured values (kelp feared for iodine, modelled).
3. **`farmersdelight:ham` is produced by LOOT MODIFIERS** (cleaver-butchered pigs/hoglins:
   `scavenging_ham_from_*.json`), never by a recipe — derivation cannot see looting, so ham gets a
   macro hand row as the anchor of the smoked_ham → honey_glazed_ham chain.
4. **`minecraft:honey_bottle` upgraded from macro-only to a full measured row**: honey is a real
   macro-bearing ingredient, and its macro-only row was voiding every micronutrient column of any
   recipe it sweetened — a dictionary that turns known ingredients into unknowns is an omission
   that behaves like a bug.

Expected after this cut: kelp_roll_slice, gleaming_salad and the feast servings derive from their
 feast blocks via cutting; rice_roll_medley_block derives via the now claimable kelp_roll_slice;
 smoked_ham derives via smoking (ham → smoked_ham); ham chains covered end to end.

Decision recorded 2026-10-20.

## D-075c — Cooking: a per-column heat matrix, not a downward factor (informs D-075)

The user asked how "cooked food reads higher than raw" squares with cooking science (published
retention/bioavailability sources consulted). The apparent paradox is a basis confusion, and the
matrix now names both effects instead of only vitamin C:

- **Macros go UP when cooked — genuinely, not as a modelling trick.** Heat drives off water; the
  served portion is concentrated. Real composition tables (USDA-old-style) read cooked meat
  higher than raw per serving, and vanilla's own rows follow the same basis. A downward macro
  "cooking factor" would invert measured reality; macros stay unscaled.
- **Water-soluble, heat-labile vitamins go DOWN**: vitamin C ×0.7 (kept), thiamin ×0.8, folate
  ×0.7. Published true-retention ranges: C 60–85%, thiamin 60–90% (higher for dry-heat cooking),
  folate the steepest loss of the tracked Bs (heat + strong leaching). Midpoint factors, biased
  high where this model's outputs skew bake/grill/pot rather than long boil.
- **Vitamin A goes UP ×1.15** — not retention but bioavailability: heat softens plant cell walls
  and measurably raises carotenoid absorption. Caveat documented in the constant: RAE cannot
  separate preformed retinol (cooking does not help) from provitamin carotene (it helps a lot),
  and a ~15% systematic over-credit for retinol sources is the accepted price.
- **Minerals are NOT scaled, deliberately**: leaching into discarded liquid is the real loss
  path, but this model's cooked meals serve their liquid — the stew carries the broth.
- A column is only ever derived when every contributor models it, so the matrix applies only
  where the pre-cooking column existed; `scaleIfModelled` passes NOT_MODELLED through untouched
  (pinned by test — plain multiplication would produce NaN-void columns pretending to be values,
  but the guard is explicitly asserted so a "simplification" cannot land).

Tests: `MealDeriverTest` gained four matrix tests (full heat-labile scaling, vitamin-A uplift,
minerals-and-macros-untouched, NaN passthrough). Suite: 585, 0 failures.

Decision recorded 2026-10-20.


## D-076 — Meals are attributed by LivingEntityUseItemEvent.Finish, not by a hunger cursor

User report after the D-075b/c live test: eaten food moved neither macro pools nor micronutrient
stores (`NutritionEvents#detectIntake` did nothing). Root cause found in the attribution mechanism,
not the credit code: intake was detected by a vanilla hunger-cursor increase (`FoodData.foodLevel`
rising between ticks) and the meal identified as *whatever the main hand holds on that tick* — but
`Item#finishUsingItem` shrinks the stack BEFORE the END-phase tick observes it. A meal eaten as the
last unit in hand (every FD serving, bowl stew, feast item) was attributed to `Items.AIR`, whose
lookup is void, and silently credited nothing; offhand meals were invisible for the same reason the
cursor never looks there.

Replaced with the same hook the drink path already trusted and the user has working:
`LivingEntityUseItemEvent.Finish`, posted from `LivingEntity#completeUsingItem` with the consumed
item regardless of hand or remaining count (verified in the 47.3.0 patched bytecode: the forge
patch invokes `ForgeEventFactory.onItemUseFinish` inside `completeUsingItem`, after
`finishUsingItem`). One meal, one server-side event, correct item.

Guards, in order: server-side only; `ENABLE_NUTRITION`; living player; `Item#getFoodProperties` !=
null so bow draws, pearls and shields never touch the derived-row cache; and
`DrinkEffects.forStack != null` → skip, because configured drinks are credited by the hydration
path and a drink fed both paths would be double-chewed.

The cursor (field, getter/setter, copyFrom exception note, and the two NBT tests probing it) is
deleted as dead code — no attribute-by-guessing fallback remains to keep honest. The chemistry
(creditMeal: D-063 absorption gate → pools, surplus → adipose, D-032 fibre, micronutrient skip
discipline) is unchanged, moved verbatim.

Decision recorded 2026-10-21.


## D-077 — Zombification: the packet seeds the case, the antiserum is the only cure

Feature request: ImmersiveZombies infects through Core's `PlayerInfectedEvent`; IH presents the
three-day sickness and owns the cure. Design decisions, made against the existing framework rather
than beside it:

1. **IH does not run a second zombify timer.** Core's `incubationTicks` is THE clock. IH's
   `PlayerInfectedEvent` handler sets it to the configured value (`zombificationIncubationDays`,
   default 3.0 -> 72,000 ticks) and seeds an IH-side case to the same number, so both clocks agree
   to the tick. The Zombification condition overrides vitality stretching off
   (`incubationTicks` returns the base) because a host-body multiplier would desync the packet.
   The actual transformation stays ImmersiveZombies' business; IH only gets the body to the door.
2. **Severity IS the clock on the IH side.** `progress()` re-derives presenting severity from
   `incubationProgress()` every tick (`p(0.35 + 0.65p)` — slow day 1, steep day 3). This makes
   grind-down prescriptions of other classes provably pointless: whatever `treat` scratches off,
   the next tick re-derives it. The course presents through incubation (`active()` = true
   always): day 1 a flu shell, day 2 collapse, day 3 neuro-erosion — syndromes existing ones
   (WEAKNESS, SYSTEMIC_INFLAMMATION, GASTROINTESTINAL, NEUROLOGICAL), no new vocabulary.
3. **The cure is pathogen-derived (user's own default, confirmed): the zombie-flesh powder
   injection, NOT the pharmacy's stock.** Reasons: (a) the framework's whole point is that the
   cause names the answer shape — an uncharacterised agent resists synthetic ANTIBIOTIC/ANTIVIRAL
   by construction, and giving ribavirin a zombification cure would make the scariest disease a
   one-pill problem; (b) reusing antibiotics/antivirals as cures also flattens them into a
   universal answer to every viral infection that comes after. New `TreatmentClass.ANTIDOTE`
   ("biological derived from the pathogen itself") — the first disease-declared treatment class
   (no `Cause` lists it; `MedicationTreatmentTest` documents the exception alongside
   SYMPTOMATIC). Antibiotic and antiviral vs zombification are honest framework-enforced no-ops.
4. **The cure chain closes the zombie content loop**: 3x rotten_flesh -> `zombifiedfleshpowder`
   (null-type POWDER stock; eliminates an accidental eat-to-cure path) -> powder + high-dose
   syringe + glass bottle -> `zombicideantiserumsyringe` (`MedicationType.ZOMBICIDE_ANTISERUM`,
   Category.VACCINE -> ANTIDOTE). Recipes are datapack JSON, so modpack authors can retune them —
   that is the "configurable how to make it" ask, honoured through the system recipes already
   have, not a new DSL.
5. **The antiserum cures BOTH halves.** Core's `IDiseaseCapability` carries the countdown that
   fires the terminal bell; a bare engine treat would clear the physique and leave the timer
   running ("took the cure, turned that night"). `DiseaseFramework.cureZombification` removes
   the case and calls Core's `cure()` in one place; `MedicationBehaviour#deliver` routes ANTIDOTE
   doses there. `ZombificationEvents` additionally cancels Core's terminal `InfectionEvent` for
   any body IH's own model knows as non-infectable (cured or never seeded) — defensive, because
   two writers resetting the same state must not be load-bearing order.
6. **Pathogen id is config, not a guess** (`zombificationPathogens`, default
   `immersivehealth:infection` — the id Core's convenience constructor sends when ImmersiveZombies
   does not name one). If IZ names its own id, a pack author adds the line; IH does not silently
   claim diseases it did not build.

Items: two registrations follow existing factories (medication() null-type powder,
geoMedication() syringe with an existing inject geo + colour tint — no new model needed). Tests
six new pure Zombification pins; registry-count and board-order pins updated for the addition.

Decision recorded 2026-10-21.


## D-078 — The two D-077 open items: bottle dose metering, and the Core-reset gate

Two loose ends from the zombification slice, both now closed:

1. **Refillable medication containers meter doses (`MedicationBehaviour.use`).** The bug was a
   doc/code mismatch worse than the doc: the javadoc claimed refillables "deliver nothing" while
   the code delivered a full treatment on every use and never decremented anything — a bottle
   WAS an unlimited cure. The fix wires the existing dose layer in: refillable + typed
   medications spend doses through `ContainerDoses` (capacity 4, one constant), the drained
   container fails with an "is empty" message and acts on nothing, and the tooltip shows the
   count (`%d / %d`) so the shelf state is inspectable. The subtlety worth writing down:
   medication containers read an **absent tag as full** (shelf/creative/recipe bottles carry no
   tag), while the coagulant pipeline's `read()` keeps absent-means-zero. Same integer tag, two
   shipped states, two reads — `ContainerDoses` now carries both (`readOrFull`/
   `decrementOrFull`) and the doc says exactly why. Generic null-type containers (medibottle)
   still deliver nothing and never burn doses — a prop stays a prop. Not unit-tested the
   usual way: `new ItemStack` is a registry-bootstrap landmine in the test JVM (probe
   confirmed, probe removed), so this lives on the pure-sim seam being unable to reach it
   honestly; the logic is a 10-line gate.

2. **The `immersivecore` provider id is no longer an assumption — verified against the jar.**
   `ImmersiveCapabilities.get(player, cap, providerModId)` decompiled: the third argument is
   just `ModList.isLoaded(modId)` gating a plain capability resolve — no per-capability
   provider registry. Core's `META-INF/mods.toml` declares `modId="immersivecore"`, so the
   string IH passes is correct by construction. The remaining risk was never a wrong id; it
   was silence: an IH cure that cannot resolve Core's capability would half-cure without a
   trace. `DiseaseFramework.cureZombification` now warns (with the player named) when it
   removes an IH case but cannot reach `IDiseaseCapability` — the "took the serum, turned
   that night" scenario is now nameable in the log instead of being an unobservable race.
   IZ's actual `cure()` implementation is not in the deobf Core jar and no IZ jar is
   available; that is fine — the API contract is the surface IH must trust, and it says
   `cure(Player)`.

Decision recorded 2026-10-21.


## D-079 — Bleeding now has a clinical shape: the shock ladder, and a death it owns

The audit finding that started this: blood loss never killed anyone. The thirst ladder only
applies reversible effects, `BodyMirror` sets vanilla health from the regional pools, and
"gunshot, dead" was region damage zeroing chest/head — the drain itself was cosmetic at
worst and a sprint at best (the old default emptied the 5 L vascular space in ~8 s). Two
problems, one model change.

**The model.** `sim.Hemorrhage` is a pure shock ladder over the ATLS classes: Class I
compensated (to 15% of blood volume, free — the window to stop the bleed), Class II
(15-30%, 0.4 HP/s), Class III (30-40%, 1.0 HP/s — the majority-death window), Class IV
(>40%, 3.0 HP/s). Thresholds are on *volume lost*, not time; the ladder is reversible
while the volume is, which is what makes field resuscitation (drink + stop the bleed) a
real mechanic rather than a timer. Damage lands on chest and head first (vitals before
limbs — the old 6-region spread died in ~1 s at Class IV) and death goes through the
same authority as starvation: region pools, `Injury#isDead`, vanilla's `player.hurt`.

**The honest reading.** The ladder reads *total body water deficit* (nominal 42 L minus
actual), not the vascular space: the tissue reservoir refills the vascular space at
0.2 L/s, so any realistic bleed is compensated and shows only as falling total. The
documented consequence: severe dehydration now also climbs the ladder. That is intended —
"the body no longer has this volume" is the one number that does not lie about either
cause — and it makes water both the treatment and the contested resource.

**The recalibration.** `bleedRateLitresPerTick` 0.03 → 0.0012 (0.024 L/s at severity 1.0):
Class II near 30 s, III near 60 s, IV near 83 s, full drain ~3.5 min, all untreated.
The calibration comment now explains the rate against the refill rate instead of
pretending a fast bleed outpaces it. **Caveat that must reach the user:** existing config
files keep the old 0.03 — a changed default does not migrate a written toml. `shockSpend`
runs every tick, including when nothing bleeds — a stabilised body still spends down its
deficit. The kill spend respects `hemorrhageMortality` (default on) and the per-class
rates are three new config knobs. Defaults live in `Hemorrhage` as constants (the
Nutrition convention: defaults belong to the sim, IHConfig's builder references them), and
`HemorrhageTest` pins the boundaries, the ladder's monotonicity, the free compensation
window, the pure dispatch, and the timeline the calibration comment promises — 596 green.

Decision recorded 2026-10-28.


## D-080 — Dirty dressings wash clean; the plaster joins the wound-care set

**Washing.** `BloodiedBandageItem` is no longer inert: right-click a wash station with one
in hand and the stack loses one bloodied bandage and gains one clean one (dropped at the
feet, so a full inventory is handled by the world, not lost). A wash station is, in order:
a block in the new `immersivehealth:wash_stations` tag (datapack hook — ships preloaded
with all 52 Refurbished Furniture kitchen sinks and baths, generated from the RF source,
not from memory), a cauldron holding water (level read from `BlockStateProperties.LEVEL_
CAULDRON`, lava cauldrons excluded by class), or any block whose fluid state is water.
Right-click was chosen over drop-in-water detection on purpose: a dropped item inside a
cauldron is ambiguous (washed or lost?) and the item-in-block query is noisy against
hoppers and frames; the gesture should be visible. In the air the item says what it wants,
so the interaction is discoverable.

**The plaster.** A new `Dressing.PLASTER` on the same dressing model as the bandage but
consumed on use: 0.3 L-worth of absorbency against the bandage's 0.5, single-use, nothing
to wash. Recipe: paper + 2 string → 3 plasters. **The lesson the tests enforced:** the
first cut of `applyDressing` refused any bleed above the dressing's capacity — that broke
two pinned WoundCare tests, and they were right: a dressing covers what it can and the
rest bleeds through (`bandaged()` already said so); it does not refuse a wound too deep
for it. The refusal is gone, the capacity lives entirely on the read side
(`bandagedPlaster`), and plaster targeting no longer skips heavy bleeds. The plaster's
niche is consumption and absorbency, not eligibility.

**Stacks.** Bandage, bloodied bandage, tourniquet and plaster all stack to 16 (from 64) —
wound care is a belt item, not a bulk commodity. The three wound items gained
`Item.Properties` constructors; ModItems passes the stack size at registration, so the
items stay property-agnostic.

API notes taken the hard way (compile errors, not guesses): 1.20.1 `Item.useOn` is
`useOn(UseOnContext)` — one argument, player/pos/stack all from the context; `TagKey`
is the tag handle (`BlockTags.create` returns it, `state.is(TagKey)` reads it), not a
nested `Tag` type; `ResourceLocation` lives in `net.minecraft.resources` and has no
`fromNamespaceAndPath` until 1.21; the cauldron level property is
`BlockStateProperties.LEVEL_CAULDRON`, not a field on `CauldronBlock`. Every signature was
verified against `javap` on the mapped jar after the first round of guesses failed —
that is the cheap way to get 1.20.1 right.

Decision recorded 2026-10-28.

## D-081 — limb damage redone: two paths (flesh vs skeletal) — Phase 1 complete (2026-10-28)

**The problem.** Zombie attacks both drained tiny pools AND fractured limbs; two
chest/head hits killed. One pool per region was doing three jobs — bleeding, breaking,
dying — and none of them well.

**The model.** Every region now has a flesh pool and a bone pool. Flesh damage bleeds →
shock ladder → death (unchanged). Bone damage cracks and fractures. The rules:
- Pools: HEAD 10/6, CHEST 15/8, limbs 8/6 each (flesh 57 total, bone 38). The old
  20-HP vanilla partition is dead; the health bar is now proportional
  (`BodyMirror`: aggregate / aggregateMax × vanilla max).
- `DamageProfile.boneScale` (0..1) splits each hit: sword 0.1, axe 0.35, pickaxe/trident
  0.2, shovel 0.5, fall 0.7, explosion 0.9, **mob/player melee 0.1** (the zombie rule),
  puncture 0.15/0.2, burn/fire 0. Overkill is not redistributed flesh↔bone.
- Fracture = bone at 0, anywhere (ribs and skull included — not lethal by itself).
- Maim = limb flesh at 0 with intact bone (derived, no flag): out of the aggregate,
  heavy bleed risk, cannot push (FracturePenalties now pays the full unsplinted leg
  penalty for a maimed leg). Maim and fracture are mutually exclusive by definition.
- Skull exception: ONE blow carrying ≥ 2/3 of the skull's bone (SKULL_FATAL_FRACTION
  0.67) kills outright. Ten small hits = concussion, not death. Death goes through
  `Result.isLethal()` — the event layer's job; `Injury.isDead()` stays flesh-derived.
- Bone stress (worsening with use): `sim.BoneStress` — pure roll/effect split. A cracked
  bone deepens 0.2 of the pool per bad roll (2% per use); a fracture compounds (5% per
  use): +0.3 bleed severity, half the callus lost. A crack deepened to zero IS the
  fracture — the flag transition completes in `worsen` (addBoneDamage alone left the
  bone in a state no rule read; the BoneStressTest caught it). Wiring:
  `events.BoneStressEvents` — landed swing → main-hand arm; sprint → one roll per leg
  per 20 ticks. Config: boneStressCrackChance / boneStressCompoundChance.
- Bone healing: `BoneHealing` — vital fractures (skull/ribs) heal unsplinted at 0.25×
  rate with the same material charging; limbs still require a splint. `unite()` restores
  the BONE, closes wounds/bleeding, does NOT restore flesh (tissue repair's job) — the
  return is the flesh contribution coming back (a mirror-sync signal, not a union
  signal; a return-based loop is an infinite loop on a flesh-drained limb, learned the
  hard way twice).
- Tourniquet necrosis now MAIMS (starvation kills flesh, not bone).
- Panel wire: `BodyInjurySnapshot.Limb` carries boneHealth/boneMaxHealth; maim derives
  on the client from (health, fractured, vitality) — same rule, no extra flag.

**Core routing (user question 2).** Decompiled ImmersiveCore 0.1.0: its gates
(`hands/HandSlotGuardMixin`, `ItemPickupMixin`, `parcool/ParCoolHandGate`) are
inventory-driven — no injury input, no plug point as-is. Routing arm consequences
through Core needs a Core-side extension (separate repo). Phase 3 enforces identical
outcomes IH-side: `EntityItemPickupEvent` cancel for pickup, `ParCoolActionEvent.
TryToStart` cancel for climb/hang/vault (IH already has the ParCool compileOnly dep),
held-item drop on fracture/maim. **The genuine Core hook is `CoreApi.
registerLoadProvider(ILoadProvider, String)` — a public slot currently at NONE**: IH
registering full-inventory+armor weight (user question 3) IS Core routing, and is
Phase 2. Carry On has no jar/dep on disk — its gate is unverified, do not promise it.

**Tests.** 605 green. New: bone-path pins in BodyDamageTest (bone-zero fractures with
flesh standing, vital bone fracture ≠ death, skull exception both sides of 0.67),
BoneStressTest (6: immunity, deepening fraction, convergence, compounding, stack-
quietly, chances-as-arguments). Updated pins: aggregate 57/38, maim-not-fracture
everywhere the old model zeroed flesh, union restores bone not flesh, severity math
now derives from pool fractions (cutLimb/internalWound take fractions, not HP — the
rule is pinned, the calibration is not), full-repair economy ratio (largest pool
governs pass count — that was always the real rule, the 120 pin hid it).

**Phases remaining (approved):** Phase 2 = load path (register IH as Core's
ILoadProvider, stress accumulator on legs+chest). Phase 3 = limb enforcement (held-item
drop, pickup cancel, ParCool gates), Carry On jar verification first.
