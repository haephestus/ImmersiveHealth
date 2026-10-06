# Feature: Atmosphere, Acclimatization & Decompression

> Phase: features
> Status: todo
> Created: 2026-09-29

## Goals
- [ ] Air quality as a per-location function of altitude, replacing vanilla's flat model
- [ ] Oxygen partial pressure falls with altitude; hypoxia effects above a threshold
- [ ] Acclimatization: per-player state that raises the tolerated ceiling over days
- [ ] Nitrogen sickness / decompression sickness from ascent rate, with a decompression timer
- [ ] Works standalone; soft-compatible with Pollution of the Realms when present

## Scope
- In: air quality source, hypoxia, acclimatization state machine, decompression tracking.
- Out: gas mask items, oxygen canisters (not yet specified).

## Dependencies
- Requires: [[injury-data-model]] (new per-player capability).

## Notes
### Not a location query
ThinAir's model (verified from `fuzs.thinair.api.v1.AirQualityHelper`: `getAirQualityAtLocation(Level, Vec3) -> AirQualityLevel`) is a per-location lookup, and that shape is reusable — ThinAir is MIT for code. But **acclimatization and nitrogen sickness are not ThinAir features and are not lookups.** They are per-player state machines:
- acclimatization integrates time spent at altitude to raise the tolerated ceiling over days
- nitrogen sickness requires ascent-rate tracking, i.e. per-tick sampling of vertical velocity and depth history feeding a decompression-timer state

### Licensing
ThinAir is MIT for code but `LICENSE-ASSETS.md` reads "Copyright (c) 2024 @heyitsfuzs. All Rights Reserved" — **its textures are not reusable.** Take the approach, never the assets.

### Pollution of the Realms
Soft dependency, `mandatory=false`. Standalone air quality is computed from altitude; the mod's pollution data layers on top when present.
