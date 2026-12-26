# Duskbrood

![Duskbrood](store/feature-1024x500.png)

A pixel-art swarm survival game for Android, built on its own engine. You steer and choose when to use your hero's skill. Your weapons fire by themselves while the brood closes in, and you try to last until dawn.

Kotlin and OpenGL ES 2.0. No game engine, no third-party libraries, no ads, no purchases, no internet access.

## The game

- 10-minute runs with three bosses. Each level-up offers three cards.
- 12 weapons. Each one evolves if you max it, hold its partner item and open a chest.
- 20 heroes, each with a starting weapon, a strength and a skill you tap to use.
- 35 permanent upgrades per hero: 10 of their own, 15 bought for each hero and 10 that help every hero. Refunds return 75% of the gold.
- 8 passive items, 3 stages and 20 goals.
- Gold is kept whether you win, lose or quit.
- Sound, music, vibration and screen shake can each be switched off.

<p>
<img src="store/screenshots/1.png" width="24%" alt="Main menu">
<img src="store/screenshots/2.png" width="24%" alt="Fighting the Weeping Widow in the Drowned Crypt">
<img src="store/screenshots/3.png" width="24%" alt="Choosing a level-up card">
<img src="store/screenshots/4.png" width="24%" alt="A chest evolving Ember Bolt into Inferno Volley">
</p>

## Build it

You need JDK 17 or newer and the Android SDK with platform 36.

```sh
./gradlew :sim:test               # game rules tests
./gradlew :app:installDebug       # install on a connected device
./gradlew :app:bundleRelease      # app/build/outputs/bundle/release/app-release.aab
```

A release build is signed only if `keystore.properties` exists in the project root:

```properties
storeFile=duskbrood.jks
storePassword=...
keyAlias=duskbrood
keyPassword=...
```

That file and the keystore are git-ignored.

## How it is put together

| Path | What it does |
|---|---|
| `sim/` | All game rules in plain Kotlin with no Android code, so they run in fast JVM tests |
| `app/.../Gfx.kt` | Sprite renderer: one texture atlas, one shader, batched quads, bitmap font |
| `app/.../Game.kt` | Main loop, touch input, screens and world drawing |
| `app/.../Audio.kt`, `Fx.kt`, `Save.kt` | Sound and music, particles and damage numbers, saved progress and goals |
| `tools/make_art.py` | Draws every sprite, the font and the icons |
| `tools/make_audio.py` | Synthesises every sound effect and both music tracks |

The simulation runs in fixed 1/60-second steps. Foes, shots and drops live in preallocated arrays, and a spatial grid handles collisions, so large swarms do not trigger garbage collection pauses.

To regenerate the assets you need Python 3 with Pillow and NumPy, plus ffmpeg for the audio.

## Design choices

Early levels come quickly, cards show which item evolves which weapon, and the results screen shows the next goal and the next affordable upgrade. There are no daily streaks, energy timers or paid random rewards.

## More

- [Publishing guide](docs/publishing.md)
- [Privacy policy](docs/privacy-policy.md)
- [Store listing](store/listing.md)

## Licence

No open-source licence has been chosen yet, so all rights are reserved.
