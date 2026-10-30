# Body Sense Screen: build spec

Instructions for an agent (or a person) implementing the screen. Read all of it before writing code.
Starter code is in `src/main/java/com/example/bodysense/`. It compiles and runs against stub
Minecraft classes (see "Dev checks") and is meant to be built on, not thrown away.

An interactive mockup of the finished look was made alongside this spec. Everything in the mockup
uses the same coordinates, colours and wording as this document and the Java code.

---

## 1. What this screen is

A medical screen for a survival mod. The player clicks a limb, reads how it feels, and chooses a
treatment. It currently looks like vanilla buttons plus a skeleton sprite, with a debug stats line
printed across the bottom.

The goal is to make it distinct and to make it mean something:

- The skeleton is **the character's body sense**. It shows how the body feels, not what is wrong.
- The player is the diagnostician. The screen never says "fractured" or "infected".
- The debug stats line (`Stam`, `End`, `Water`, `Vasc`, `Osm`, `Body`) is **not part of this screen**.
  Keep it as a separate debug overlay behind a flag. Never draw it here.

## 2. Design rules (do not break these)

1. **Show sensation, not diagnosis.** Pain, throbbing, numbness, weakness, cold, fever, wetness.
   Never name an injury in this screen.
2. **Perception is unreliable on purpose.** Adrenaline and shock hide pain. Numb limbs report
   nothing. Bad arm or leg injuries can be felt in the chest. A serious injury can look mild.
3. **Never reveal whether a choice was right.** The log says what the player did, nothing more.
4. **All five treatments are always visible.** Hiding the irrelevant ones would give away the
   diagnosis. A wrong choice wastes the item.
5. **The truth leaks only through a risky action.** "Press on it" can reveal a hidden fracture,
   and it hurts. That is the trade.
6. **The world keeps running.** `isPauseScreen()` returns false. Bleeding and cold do not wait.
7. **No colour tells the truth alone.** The sensation palette is for feelings. Do not use clinical
   red and green.

## 3. Visual language

Stay on the pixel grid. Everything is drawn from filled rectangles. No textures are required.

### 3.1 Sensation palette

Colours are ARGB. Priority is top to bottom: when several sensations apply, the first listed is
dominant and sets the bone colour and the first sentence of the description.

| Sensation | Bone colour | Glow | Motion | Meaning |
|---|---|---|---|---|
| NUMB | `#6E7380` | none | none. Faded to 42%, dashed outline | Little or no information |
| PAIN | `#FFE3BD` | `#FF7A2F` | Brief flicker (alpha drops to 75% about every 1 s) | Sharp or deep pain |
| THROB | `#F0D2C0` | `#FF7A2F` | Slow pulse, limb scales up to 6% | Swelling, pulse, pressure |
| COLD | `#B8C2FF` | `#6A78FF` | none | Cold creeping inward |
| FEVER | `#FFD9A0` | `#FFB347` | Shimmer, alpha 0.8 to 1.0 | Heat, prickling |
| WEAK | `#D8D2C4` | none | Limb drawn 22% narrower | Heavy, thin, unreliable |
| (wet) | n/a | n/a | Dark red patch `#B3202C` with drips `#8A1520` | Warm wetness (aware bleeding) |

Default bone colour is `#D8D2C4`. Eye sockets and nose are drawn `#0B0A0F`.

Glow is drawn as three expanded copies of each bone behind it, with falling alpha. Glow size grows
with level (1 to 3).

### 3.2 Panels

- Dark bevelled panel: border `#050408` 2 px, fill `#141120` at ~90% opacity, 1 px light top and
  left inner edge, 1 px dark bottom and right inner edge. Same look as `drawPanel` in the screen.
- Text: description `#F0EADB`, labels `#9A94A8`, hints `#8F8A9C`, press result `#FF9A55`.
- Use the vanilla font. A pixel font through a resource pack is optional.

### 3.3 The body (stage space)

The stage is 220 x 360 pixels. The figure faces the viewer, so the character's **right** side is on
the **left** of the screen. Keep this convention in every label and sentence.

| Limb | Hit area (x, y, w, h) | Bones (x, y, w, h) |
|---|---|---|
| Head | 77, 1, 66, 52 | skull 86,8,48,36 · eyes 96,22,10,10 and 114,22,10,10 (dark) · nose 108,34,4,4 (dark) · jaw 94,44,32,8 |
| Chest | 85, 53, 50, 134 | spine 106,58,8,104 · ribs 88,66 / 88,80 / 88,94 / 88,108 each 44,6 · pelvis 90,164,40,16 |
| Right arm | 56, 55, 28, 122 | shoulder 66,60,16,8 · upper 66,64,8,46 · forearm 66,114,8,44 · hand 62,160,16,10 |
| Left arm | 136, 55, 28, 122 | shoulder 138,60,16,8 · upper 146,64,8,46 · forearm 146,114,8,44 · hand 142,160,16,10 |
| Right leg | 80, 181, 32, 166 | thigh 92,186,10,70 · knee 90,256,14,8 · shin 92,262,10,66 · foot 86,330,22,10 |
| Left leg | 112, 181, 30, 166 | thigh 118,186,10,70 · knee 116,256,14,8 · shin 118,262,10,66 · foot 112,330,22,10 |

These live in `Limb.java`. Change geometry there and nowhere else.

### 3.4 Screen-wide effects

The same sensations spill onto the whole view. Only one applies at a time, strongest first.

| Condition | Effect |
|---|---|
| Blood loss over 0.15, or any limb bleeding over 0.3 | Red edges pulsing like a heartbeat (double beat every 1.1 s) |
| Shock over 0.5 | Dark tunnel vision |
| Any limb cold over 0.4, or core temperature under 35.5 | Blue-violet edges |
| Core temperature over 38.3 | Warm amber edges that slowly swell |

Respect a "reduce motion" or accessibility option if your mod has one: freeze the pulses at their
mid value.

## 4. Layout

Computed in `BodySenseScreen.init()` so it scales with the GUI scale.

```
+----------------------+  +--------------------------------------+
|                      |  | LEFT ARM                             |
|     pixel body       |  | Felt description (wrapped)           |
|     (stage scaled)   |  | -------- after pressing -----------  |
|                      |  | Press result (orange)                |
|                      |  | Click a limb to feel it.             |
|                      |  +--------------------------------------+
|                      |  [Clotting][Splint ][Disinfect]
|                      |  [Bandage ][Tourniq][Press on it]
|                      |  +--------------------------------------+
+----------------------+  | Last action text                     |
                          +--------------------------------------+
```

- Scale: `clamp((screenHeight - 60) / 360, 0.7, 1.3)`.
- Body panel width is the scaled stage plus 40 px. Right column is at least 300 px.
- Whole layout is centred. Button grid is 3 columns x 2 rows, 24 px high, 4 px gaps.
- "Press on it" is the sixth cell. It is an examine action, not a treatment, so keep it in the
  grid but make it visibly different if you restyle the buttons (warm tint in the mockup).

## 5. Behaviour

1. Opening the screen selects the most noticeable limb (highest level). If nothing is noticeable
   it selects the chest.
2. Clicking a limb selects it, dashes an outline around it, and swaps the description. It also
   clears any previous press result.
3. The description comes from `FeltText.describe`. It states sensations only, two phrasings per
   sensation, chosen from a stable seed so text does not change on every refresh.
4. **Press on it:** shows `FeltText.press`. If it hurts (`FeltText.hurts`) the body shakes for
   400 ms and `TreatmentHandler.examine(limb, true)` is called so the real mod can apply a cost.
   Numb limbs give only "You feel pressure, but little else."
5. **Treatments:** each button shows its remaining count (`Splint  x1`). At zero it reads `none`
   and is disabled. Using one calls `TreatmentHandler.apply(limb, treatment)`, writes a log line
   such as "You bind a splint to your left arm.", and refreshes the feel.
6. The truth is re-read about twice a second (every 10 ticks), so symptoms change while the screen
   is open.
7. Escape closes the screen. The game does not pause.

## 6. Perception rules

Implemented in `PerceptionFilter`. It has no Minecraft imports so it is easy to unit test.
Inputs are 0..1 unless noted.

| Output | Rule |
|---|---|
| `dull` | `clamp(adrenaline * 0.7 + shock * 0.8, 0, 0.95)` |
| NUMB | `nerve > 0.5` or `cold > 0.75`. Replaces every other sensation on that limb |
| PAIN | `max(fracture, bruise * 0.5, infection * 0.6) * (1 - dull)` over 0.15 |
| THROB | `fracture > 0.3`, `bruise > 0.5` or `bleeding > 0.3`, and `dull < 0.7` |
| COLD | `cold > 0.3`. The chest also uses `chill = (36 - coreTemp) / 4` |
| FEVER | `max((coreTemp - 37.8) / 2.5, infection if > 0.5)` over 0.1 |
| WEAK | `nerve > 0.25`, leg with `fracture > 0.6`, head with blood loss > 0.3 or shock > 0.4 or chill > 0.3, chest with shock > 0.4 |
| Referred pain | Arm or leg with `fracture > 0.6` gives a 50% chance (fixed by `seed`) of pain 0.4 x (1 - dull) in the chest |
| Wet | `bleeding > 0.2` and the limb is not numb |
| Level | `ceil(strength * 3)` clamped 1..3, from the strongest signal |
| Pain level | `ceil(pain * 3)` clamped 1..3, used only for the pain wording |

Behaviours that must hold (they are tested in `CheckMain`):

- A badly broken leg under heavy shock and adrenaline shows **no pain**.
- Pressing on that leg still finds the fracture, because it is not numb.
- A very cold arm becomes numb.
- A numb bleeding limb does **not** feel wet.
- The same truth always gives the same feel. Nothing flickers between refreshes.

Tune thresholds in this one file.

## 7. Code map

| File | Role |
|---|---|
| `Limb` | Six regions, geometry, hit areas, labels |
| `Sensation` | The six sensations and their colours |
| `LimbFeel` | What one limb feels (record) |
| `TrueLimbState`, `BodyTruth` | The ground truth you supply. Never shown |
| `PerceptionFilter` | Truth to feel. All the unreliability lives here |
| `FeltText` | Sentences for describing and pressing |
| `Treatment`, `TreatmentHandler` | The five treatments and the bridge to gameplay |
| `BodySource` | Supplies a `BodyTruth` snapshot |
| `DebugBodySource` | Five sample bodies and a local item handler, for testing |
| `client/LimbRenderer` | Draws one limb with its effects |
| `client/ScreenFx` | Edge effects |
| `client/BodySenseScreen` | The screen: layout, input, drawing |

Package is `com.example.bodysense`. Rename it to your mod's package.

## 8. Integration steps

1. **Rename the package** and move the files into your mod. `client/` code must only load on the
   client. Keep the logic classes (`Limb`, `PerceptionFilter`, and so on) loader-free.
2. **Implement `BodySource`.** Read your injury system (on the client, from synced data) and fill a
   `BodyTruth`. Map your own injury model onto the six fields of `TrueLimbState`:
   `fracture`, `bleeding`, `bruise`, `infection`, `cold`, `nerve`. Set `adrenaline`, `shock`,
   `bloodLoss`, `coreTemp` from your body-wide state. Set `seed` to something stable for the
   current injury, such as a hash of the player UUID and the wound id.
3. **Implement `TreatmentHandler`.** `count` reads the inventory. `apply` and `examine` should send
   a packet to the server, which decides the outcome and consumes the item. The screen refreshes
   itself from your `BodySource` afterwards.
4. **Open the screen** from your existing trigger (keybind or item):
   `Minecraft.getInstance().setScreen(new BodySenseScreen(source, handler));`
5. **Replace the old screen.** Remove the old skeleton sprite and stat strip from this screen. If
   you still want the stats, move them to a debug overlay controlled by a config flag.
6. **Add a debug command** (optional) that opens the screen with `DebugBodySource` and cycles
   scenarios with `next()`. Use `DebugBodySource.DebugHandler` for items.
7. **Check each scenario** from section 9 in game.

## 9. Acceptance criteria

Open the screen with each debug scenario and confirm:

| Scenario | Must see |
|---|---|
| HARD_FALL | Left arm glows hot orange, flickers and swells. Level 3 wording. No word "fracture" anywhere. Pressing it reveals the grind and shakes the body |
| DEEP_CUT | Left leg pulses with a dark red patch and "warm and wet". Head feels weak. Red heartbeat edges |
| FREEZING | Right arm and right leg faded with dashed outlines. Left limbs blue-violet. Blue edges |
| SHOCK | Broken right leg shows **no pain**. Head and chest feel weak. Dark tunnel vision. Pressing the leg finds the fracture |
| FEVER | Every limb shimmers amber. Left leg adds a pain sentence. Amber edges |

Also confirm:

- All five treatment buttons are visible in every scenario.
- Counts drop by one on use, and a button at zero is disabled.
- The log never says whether a treatment helped.
- No debug stats appear on this screen.
- The layout holds at GUI scales 1 to 4 (the body shrinks, text wraps, nothing overlaps).
- Closing the screen with Escape works and the game was never paused.

## 10. Porting notes

The starter code targets **Minecraft 1.20.1, Java 17, Mojang mappings** (Forge 47.x, or Fabric
with official mappings). Other versions will need small changes:

- **Yarn mappings (Fabric default):** class names differ (`DrawContext` instead of `GuiGraphics`,
  `MatrixStack` instead of `PoseStack`, `ButtonWidget` instead of `Button`, `textRenderer` instead
  of `font`). The logic classes need no change.
- **1.19.x and earlier:** there is no `GuiGraphics`. Pass a `PoseStack` and use `GuiComponent.fill`
  and `Font.draw`. `Button.builder` becomes `new Button(x, y, w, h, text, onPress)`.
- **1.20.2 and later:** the signature of `renderBackground` changed and newer versions draw the
  background inside `Screen.render`. Check your mappings and remove the explicit call if the
  background is drawn twice.
- Dedicated servers: never call client classes from common code, and never trust the client's
  report of what treatment worked.

## 11. Dev checks

`dev-checks/` holds minimal stand-ins for the Minecraft classes the starter code uses, and
`CheckMain.java`, which prints the felt state of all five scenarios and asserts the behaviours in
section 6. Run it after changing `PerceptionFilter` or the renderer:

```
javac -d out $(find dev-checks/stubs -name '*.java') $(find src -name '*.java') dev-checks/check/CheckMain.java
java -cp out CheckMain
```

It should end with `ALL CHECKS PASSED`. This verifies logic and that the drawing code runs and
balances its pose stack. It does not show pixels, so look at the screen in game for the final check.

## 12. Ideas for later

- Sound per sensation: a dull thud for throb, a high ring for severe pain, muffling in shock.
- A short bandage and splint animation on the limb.
- Fingers and toes as separate hit areas for frostbite.
- A "listen to your body" idle state where the figure slowly breathes.
- Tooltips on treatments that describe the item, never the target.
