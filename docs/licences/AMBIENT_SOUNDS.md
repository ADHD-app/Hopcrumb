# Room sounds: sources and licences

Four 60-second loops for Focus (docs/plans/FOCUS_COMPANION.md C7). All are **CC0 1.0** (public domain dedication),
so no attribution is required; Hopcrumb credits them on the Licences screen anyway. Licences were checked on each
source page on 2026-11-16 (the only licence linked was `creativecommons.org/publicdomain/zero/1.0`).

| App file | Source | Author | Licence | Segment used |
|---|---|---|---|---|
| `hc_ambient_rain` | [Rain Falling On The Greenhouse](https://freesound.org/s/725603/) | WhiteNoiseSleeper | CC0 1.0 | 167–231 s |
| `hc_ambient_cafe` | [140812_Vienna_CafeZentral_R.wav](https://freesound.org/s/252704/) | blaukreuz | CC0 1.0 | 9–73 s |
| `hc_ambient_library` | [Quiet library ambience](https://freesound.org/s/620683/) | xkeril | CC0 1.0 | 247–311 s |
| `hc_ambient_brown` | Generated (FFmpeg `anoisesrc=color=brown`, seed 7, low-pass 900 Hz) | Hopcrumb | CC0 1.0 | — |

Files: `platform/src/androidMain/res/raw/hc_ambient_*.ogg` (Opus 64 kb/s, gapless with `MediaPlayer` looping) and
`iosApp/iosApp/Sounds/hc_ambient_*.m4a` (AAC 96 kb/s for `AVAudioPlayer`).

## How the loops were made
`scripts/make-ambient-loop.sh` from the Freesound "hq" previews (MP3), choosing the steadiest 64-second window (lowest
spread of per-second loudness and no transient more than ~20 dB over the typical level): resample to 48 kHz stereo,
high-pass (and a gentle compressor for café and library), normalise to −26 LUFS, then cross-fade the last 4 s into
the first 4 s so the loop has no seam.

```
scripts/make-ambient-loop.sh rain.mp3 167 hc_ambient_rain "highpass=f=50"
scripts/make-ambient-loop.sh cafe.mp3 9 hc_ambient_cafe "highpass=f=80,acompressor=threshold=-28dB:ratio=3:attack=5:release=250"
scripts/make-ambient-loop.sh library.mp3 247 hc_ambient_library "highpass=f=60,acompressor=threshold=-30dB:ratio=3:attack=5:release=200"
scripts/make-ambient-loop.sh brown 0 hc_ambient_brown "lowpass=f=900,highpass=f=30"
```

Replacing a sound: keep it CC0 (or commissioned with a written licence), update this table and `LicenceCatalog`.
