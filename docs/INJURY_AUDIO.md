# Injury audio: Insurgency

Source: **provided user** — `Insurgency_Sandstorm_Death_Sounds.zip`.
Original path: `C:/Users/Dima/Documents/Codex/2026-11-29/new-chat/outputs/Insurgency_Sandstorm_Death_Sounds.zip`.
Archive SHA-256: `70cb89c7768e24c66ef532d51b29bdaf1303343d1fcc10f45180e432590848e9`.

Imported **132 OGG resources** without transcoding or changing source audio bytes:
**34 BurnDeath**, **25 BurnPain**, and **73 IncapacitatedPain**; 6877229 bytes.
All are complete mono Ogg Vorbis streams, with sample rates 48000 Hz.
There are 132 distinct audio SHA-256 values across the 132 resources.
Identical source bytes, if present, remain separate resources with their source identities.

| Source voice / manifest voice | burn_death | burn_pain | incapacitated_pain |
| --- | ---: | ---: | ---: |
| `InsArabMale1` / `insarabmale1` | 6 | 5 | 11 |
| `InsArabMale2` / `insarabmale2` | 6 | 3 | 16 |
| `InsMercMale1` / `insmercmale1` | 5 | 4 | 10 |
| `SecAmericanMale1` / `secamericanmale1` | 5 | 5 | 11 |
| `SecArabFemale1` / `secarabfemale1` | 7 | 4 | 12 |
| `SecArabMale1` / `secarabmale1` | 5 | 4 | 13 |

## Exact selection and source details

- Import every OGG from `01_Death/BurnDeath/VO_<voice>/` (34 clips).
  Its filenames use `<sourceVoice>_Chatter2_FlameDeath_<NN>.ogg`.
- Import every OGG from `02_Pain_and_Injury/IncapacitatedPain/VO_<voice>/` (73 clips).
- For `02_Pain_and_Injury/BurnPain/VO_<voice>/`, use every InsArabMale1 clip
  (01–05) and omit only the five numbered exclusions below for the other voices.
  These exclusions apply only to BurnPain, as confirmed by the user. The ZIP
  contains 30 BurnPain clips: excluding five numbered clips leaves 25 BurnPain
  and 132 resources total.
- `02_Pain_and_Injury/BurnPain/VO_InsArabMale2/InsArabMale2_Chatter2_BurnPain_02.ogg`
- `02_Pain_and_Injury/BurnPain/VO_InsMercMale1/InsRussianMale1_Chatter2_BurnPain_04.ogg`
- `02_Pain_and_Injury/BurnPain/VO_SecAmericanMale1/SecAmericanMale1_Chatter2_BurnPain_06.ogg`
- `02_Pain_and_Injury/BurnPain/VO_SecArabFemale1/SecArabFemale1_Chatter2_BurnPain_02.ogg`
- `02_Pain_and_Injury/BurnPain/VO_SecArabMale1/SecArabMale1_Chatter2_BurnPain_01.ogg`

Voice identity follows the `VO_<voice>` directory. In all three categories,
`VO_InsMercMale1` uses the source filename prefix `InsRussianMale1`; its imported
voice remains `insmercmale1`. This source naming mismatch is preserved explicitly.
Original numbers and gaps are retained; excluded BurnPain numbers remain present
in BurnDeath and IncapacitatedPain when the source provides them. No other material
from the ZIP is imported. Structural, CRC, mono, and full EOS validation passed for
all selected audio; clips are not shortened, padded, renumbered, or synthesized.

## Resources, events, and manifests

- OGG path: `src/main/resources/assets/abjection/sounds/injury/<voice>/<category>_<NN>.ogg`.
- Event key: `injury.<voice>.<category>_<NN>`; playback ID adds `abjection:`.
- Each event has exactly one sound with `name: abjection:injury/<voice>/<category>_<NN>`,
  no `.ogg` extension, `stream: false`, and `subtitle: abjection.subtitle.<category>`.
- Categories: `burn_death`, `burn_pain`, `incapacitated_pain`; voices are lowercase.
- The 132 events are appended to `sounds.json`, preserving all existing 39 base
  events and 279 stamina events, their values, ordering, and existing formatting.
- `docs/injury_audio_manifest.json` is a compact **JSON array** with a byte-identical
  classpath copy at `src/main/resources/assets/abjection/injury_audio_manifest.json`
  (resource location `abjection:injury_audio_manifest.json`).
- Every array entry has exactly `voice`, `category`, `index`, `event`, `resource`,
  `durationTicks`, `sha256`. `index` is the original integer; `event` omits namespace;
  `resource` includes the `abjection:` namespace and omits `.ogg`. `sha256` hashes
  the exact source/imported audio bytes. Read available indices from the manifest,
  including its gaps; do not assume a contiguous `1..N` range.

Duration uses the full final EOS granule and the Vorbis identification sample rate:
`durationTicks = (finalGranule * 20 + sampleRate - 1) // sampleRate`, exactly
`ceil(fullDurationSeconds * 20)`. There is **no 200-tick cap or maximum-duration
assumption**. The range is 0.401333–33.289333 seconds,
9–666 ticks. The longest clip is `injury.secarabmale1.incapacitated_pain_07`.
A consumer must allow the full `durationTicks` before replacing a clip if overlap
is unwanted. The importer adds resources and metadata only. Runtime playback and
subtitle translations are described in [BREATH_AND_INJURY_0.4.83-neku.4.md](BREATH_AND_INJURY_0.4.83-neku.4.md).

## Available source indices

| voice | category | indices |
| --- | --- | --- |
| `insarabmale1` | `burn_death` | 01, 02, 03, 04, 05, 06 |
| `insarabmale1` | `burn_pain` | 01, 02, 03, 04, 05 |
| `insarabmale1` | `incapacitated_pain` | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10, 11 |
| `insarabmale2` | `burn_death` | 01, 02, 03, 04, 05, 06 |
| `insarabmale2` | `burn_pain` | 01, 03, 04 |
| `insarabmale2` | `incapacitated_pain` | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10, 11, 12, 13, 14, 15, 16 |
| `insmercmale1` | `burn_death` | 01, 02, 03, 04, 05 |
| `insmercmale1` | `burn_pain` | 01, 02, 03, 05 |
| `insmercmale1` | `incapacitated_pain` | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10 |
| `secamericanmale1` | `burn_death` | 01, 02, 03, 04, 05 |
| `secamericanmale1` | `burn_pain` | 01, 02, 03, 04, 05 |
| `secamericanmale1` | `incapacitated_pain` | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10, 11 |
| `secarabfemale1` | `burn_death` | 01, 02, 03, 04, 05, 06, 07 |
| `secarabfemale1` | `burn_pain` | 01, 03, 04, 05 |
| `secarabfemale1` | `incapacitated_pain` | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10, 11, 12 |
| `secarabmale1` | `burn_death` | 01, 02, 03, 04, 05 |
| `secarabmale1` | `burn_pain` | 02, 03, 04, 05 |
| `secarabmale1` | `incapacitated_pain` | 01, 02, 03, 04, 05, 06, 07, 08, 09, 10, 11, 12, 13 |

## Reproducible import and validation

From a trusted working directory, pass both paths as arguments to isolated Python:

```powershell
python -I "C:/Users/Dima/Desktop/projects/abjection/tools/import_insurgency_injury.py" "C:/Users/Dima/Documents/Codex/2026-11-29/new-chat/outputs/Insurgency_Sandstorm_Death_Sounds.zip" "C:/Users/Dima/Desktop/projects/abjection"
```

The script requires branch `neku` before reading, before writing, and after import.
It loads the existing trusted sibling `tools/import_insurgency_stamina.py` by its
absolute path with bytecode writes disabled, reusing `inspect_ogg`, JSON parsing,
append preservation, path checks, and SHA-256 helpers. It never imports modules
from the ZIP, staging directory, or current working directory. No extracted code
is executed; `extract`/`extractall`, builds, and third-party decoders are not used.

Each invocation creates its own new, empty `tempfile.mkdtemp` directory outside
the project and separate from the trusted scripts, and reports its path as JSON.
Only selected OGG bytes that already passed validation enter that staging folder.
Archive names are validated but never used directly as destination paths. Absolute
paths, traversal, backslashes, Windows alternate streams, symlinks, unsupported ZIP
entries, conflicting numbers, and output collisions cause refusal. All 132 streams
must pass the existing validator: Ogg page/sequence/CRC, complete unchained mono
Vorbis, valid EOS without trailing bytes, and exact final-granule duration.

All planned output paths and existing contents are checked before project writes.
Conflicting existing OGG, manifests, documentation, or injury events are not
overwritten. Repeating the same invocation verifies matching outputs without
rewriting them. After import the script checks audio SHA-256 and durations,
individual event mappings, the entire injury file set, both manifests, and that
existing sound events remain intact. Resource validation does not build the project
or run its test suite, change version/branch, commit, or push.

## Runtime injury voices

`ServerPlayerVoice` uses the player's persistent voice choice and one shared voice
lane for injury clips and stamina breathing. A clip reserves its complete manifest
duration plus two ticks; a second clip never overlaps it.

Strong fire/lava activates `burn_death`. After each full clip another variant plays
while the living player remains on fire or immersed in lava, without requiring a
new damage event. Extinguishing, death, fire immunity, healing, respawn and disconnect
disarm repeats and cancel a queued burning reaction. A clip already broadcast is
allowed to finish, and healing keeps its remaining reservation. A later weak fire
does not inherit the previous strong-fire loop. Weak fire keeps the independent
15% `burn_pain` roll per actual damage event and does not start this loop.

`incapacitated_pain` plays only when a single actual injury raises effective pain
by at least 20 percentage points to 60% or more while the actor remains conscious.
Losing consciousness, entering a critical medical state, and amputation without
that effective-pain spike do not trigger it. Effective pain is
`0.5 * mean(limb pain) + 0.5 * max(limb pain)`,
after local anesthesia and systemic analgesia; one maximally painful limb in a
previously healthy six-part body produces only 58.33%. The 20-point rise distinguishes
an abrupt injury from chronic high pain or a gradual crossing of the 60% boundary.
Strong burning retains priority when both reactions qualify.

Unconscious, sleeping, dying, dead and Last Standing actors cannot emit injury
voices. Entering one of those states sends an actor-UUID cancellation to listeners:
only that actor's active and delayed injury/stamina/scream sounds and echoes are
stopped. Identical recordings from another actor keep playing. Waking enables new
voices without reviving cancelled recordings. An unconscious listener also hears
no nearby injury voices; internal heartbeat and ECG monitor cues remain available.
