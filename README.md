# AFK Zeah RC Helper

Blacks out the screen while mining dense runestone in the Arceuus dense essence mine,
and wakes it the instant the rock you're on actually depletes.

Dense runestone depletion isn't a timer -- each mining action independently has a chance
to deplete the rock. So the overlay shows an estimated average time instead of a real
countdown, and it quietly repeats that estimate if a rock outlasts it rather than
claiming a depletion that hasn't happened. The thing that actually wakes the screen is
reading the rock's real state every tick and reacting the instant it flips to depleted.

## Settings

- **Display Mode**: show estimated time remaining, ticks remaining, both, or neither.
- **Appearance**: blackout color/opacity, and an optional tick-cycle pie that fills up
  over each gather cycle and resyncs to your real Mining XP.
- **Font**: family, size, color, style.
- **Flash Alert**: flashes the text once the estimate has elapsed without a confirmed
  depletion yet.
- **Timing**: delay before the overlay shows up, and delay before it hides again once
  you stop mining altogether.

## Building / testing locally

```
./gradlew runClient
```

Requires a local RuneLite/plugin-hub Gradle setup (`net.runelite:client`) on the
classpath, same as any other external RuneLite plugin.

## Author

Sketti
