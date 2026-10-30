# Feature: Atmosphere, Acclimatization & Decompression

> Phase: features
> Status: done
> Created: 2026-09-29

## Goals
- [x] Air quality as a per-location function of altitude, replacing vanilla's flat model
- [x] Oxygen partial pressure falls with altitude; hypoxia effects above a threshold
- [x] Acclimatization: per-player state that raises the tolerated ceiling over days
- [x] Nitrogen sickness / decompression sickness from ascent rate, with a decompression timer
- [x] Works standalone; soft-compatible with Pollution of the Realms when present

## Scope
- In (ImmersiveHealth): the body's response — the `Respiration` capability (acclimatization, lung damage, nitrogen load, decompression timer), the hypoxia effects, the respiratory presentation of lung damage, and the bends.
- Out (other mods): the air column is ImmersiveCore's (`atmosphere/AirColumn`, `AirSample`, the `Atmosphere` config section); the gas mask and air tank are ImmersiveGear's (`IBreathing`). Health reads both and depends on neither directly — they meet through `CoreApi`.

## Dependencies
- Requires: ImmersiveCore (the air column, and `CoreApi.breathing()`), already a hard dependency.
- Optional: ImmersiveGear (the `IBreathing` provider). Absent, the protection fractions read 0 and the body takes the column unprotected — `IBreathing.NONE` is "no help", not "no system".
- Optional: Pollution of the Realms (`adpother`), soft. `compat/PollutionCompat` reads local pollution by reflection, verified against AdPother 1.20.1-8.1.49.0.

## Notes
### What shipped (the ImmersiveHealth half)
- `capabilities/Respiration` — four fields, three lifetimes: acclimatization is a life-story stat (kept through death), lung damage is a wound (NBT only, not carried through death), nitrogen and the decompression timer are session state (neither saved nor copied). Storage and clamping only.
- `sim/RespirationModel` — the pure arithmetic (deficit, acclimatization rate, nitrogen delta, the bends trigger, the effect amplifier), kept in `sim` so it is testable without Forge, exactly like `SymptomScaling`.
- `events/AtmosphereEvents` — reads the Core air at eye height and the Gear apparatus, integrates the capability, and applies hypoxia (slowness + mining fatigue, scaled by the oxygen deficit). Nitrogen builds below sea level and off-gasses always, so shallow depth never loads; a fast ascent out of a loaded tissue starts the bends (nausea + slowness, optional damage).
- Lung damage is presented through the existing `RESPIRATORY` syndrome, as a third source in the single syndrome applier in `events/DiseaseEvents` — the framework already used `mining_fatigue` for respiratory illness. No new symptom path.
- `config/IHConfig` — an `atmosphere` section and an `enableAtmosphere` master switch. Two rates for acclimatization: `acclimatizeDaysHealthy` (3) and `acclimatizeDaysUnhealthy` (7, when `lungDamage > lungUnhealthyThreshold`).
- The bends are gated on the column applying, so an exempt dimension (the Nether/End) never loads or bends.

### Not a location query
ThinAir's model (verified from `fuzs.thinair.api.v1.AirQualityHelper`: `getAirQualityAtLocation(Level, Vec3) -> AirQualityLevel`) is a per-location lookup, and that shape is reusable — ThinAir is MIT for code. But **acclimatization and nitrogen sickness are not ThinAir features and are not lookups.** They are per-player state machines:
- acclimatization integrates time spent at altitude to raise the tolerated ceiling over days
- nitrogen sickness requires ascent-rate tracking, i.e. per-tick sampling of vertical velocity and depth history feeding a decompression-timer state

### Licensing
ThinAir is MIT for code but `LICENSE-ASSETS.md` reads "Copyright (c) 2024 @heyitsfuzs. All Rights Reserved" — **its textures are not reusable.** Take the approach, never the assets.

### Pollution of the Realms
Soft dependency, `mandatory=false`. Standalone air quality is computed from altitude; the mod's pollution data layers on top when present. The reading is `WorldData.getEntityPollution(Entity) -> AbstractPollution.getInfos() -> PollutionInfo.getFraction()`, summed across pollutants and clamped to 0..1, then added to the column's toxicity before the mask's filtration is applied.
