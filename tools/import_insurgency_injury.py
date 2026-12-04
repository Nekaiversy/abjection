"""Import the user-approved Insurgency injury Ogg Vorbis resources on branch neku.

Run with Python -I and explicit archive/project arguments from a trusted directory.
Only validated audio is staged in a fresh external directory; nothing from the ZIP
is executed. The trusted sibling stamina importer supplies the Ogg validator.
"""

import argparse
from collections import Counter, defaultdict
from dataclasses import dataclass
import hashlib
import importlib.util
import json
from pathlib import Path, PurePosixPath
import re
import stat
import sys
import tempfile
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


ASSETS = Path("src/main/resources/assets/abjection")
MAX_CLIP_BYTES = 1024 * 1024
EXPECTED_COUNT = 127
CATEGORIES = {
    "burn_death": ("01_Death", "BurnDeath", "FlameDeath"),
    "burn_pain": ("02_Pain_and_Injury", "BurnPain", "BurnPain"),
    "incapacitated_pain": ("02_Pain_and_Injury", "IncapacitatedPain", "IncapacitatedPain"),
}
VOICES = {
    "InsArabMale1": "InsArabMale1",
    "InsArabMale2": "InsArabMale2",
    "InsMercMale1": "InsRussianMale1",
    "SecAmericanMale1": "SecAmericanMale1",
    "SecArabFemale1": "SecArabFemale1",
    "SecArabMale1": "SecArabMale1",
}
# Counts in the provided ZIP, before the BurnPain-only exclusions, in category order.
SOURCE_COUNTS = {
    "InsArabMale1": (6, 5, 11),
    "InsArabMale2": (6, 4, 16),
    "InsMercMale1": (5, 5, 10),
    "SecAmericanMale1": (5, 6, 11),
    "SecArabFemale1": (7, 5, 12),
    "SecArabMale1": (5, 5, 13),
}
# Apply the confirmed exclusions only to BurnPain. An ALL exclusion is represented
# by None, so every present/future source number for that voice is excluded.
BURN_PAIN_EXCLUSIONS = {
    "InsArabMale1": None,
    "InsArabMale2": frozenset({"02"}),
    "InsMercMale1": frozenset({"04"}),
    "SecAmericanMale1": frozenset({"06"}),
    "SecArabFemale1": frozenset({"02"}),
    "SecArabMale1": frozenset({"01"}),
}
EXPECTED_CATEGORIES = {"burn_death": 34, "burn_pain": 20, "incapacitated_pain": 73}


@dataclass(frozen=True)
class Clip:
    source: str
    voice: str
    category: str
    number: str

    @property
    def resource_path(self):
        return f"injury/{self.voice.lower()}/{self.category}_{self.number}"

    @property
    def event(self):
        return f"injury.{self.voice.lower()}.{self.category}_{self.number}"

    @property
    def excluded(self):
        numbers = BURN_PAIN_EXCLUSIONS[self.voice]
        return self.category == "burn_pain" and (numbers is None or self.number in numbers)


def load_trusted_helpers(project):
    """Load only the existing project-owned script by absolute path, without pyc."""
    script = Path(__file__).resolve(strict=True)
    if script != project / "tools/import_insurgency_injury.py":
        raise ValueError("Run the injury importer from the target project's trusted tools directory")
    sibling = script.with_name("import_insurgency_stamina.py")
    if sibling.is_symlink() or sibling.resolve(strict=True) != sibling:
        raise ValueError("Refusing a redirected validator script")
    sys.dont_write_bytecode = True
    spec = importlib.util.spec_from_file_location("_abjection_trusted_stamina", sibling)
    if spec is None or spec.loader is None:
        raise ValueError("Cannot load the trusted stamina validator")
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    return module


def parse_member(info):
    """Accept only exact injury audio locations and known filename prefixes."""
    raw = info.orig_filename
    candidate = ("/" + raw.replace("\\", "/")).lower()
    if not candidate.endswith(".ogg") or not any(
            f"/{folder.lower()}/" in candidate for _, folder, _ in CATEGORIES.values()):
        return None
    parts = raw.split("/")
    if (raw != info.filename or "\\" in raw or PurePosixPath(raw).is_absolute()
            or any(part in ("", ".", "..") or ":" in part for part in parts)):
        raise ValueError(f"Unsafe archive member: {raw!r}")
    roots = {tuple(value[:2]): key for key, value in CATEGORIES.items()}
    if len(parts) != 4 or tuple(parts[:2]) not in roots:
        raise ValueError(f"Unexpected injury location: {raw!r}")
    category = roots[tuple(parts[:2])]
    folder, filename = parts[2:]
    voice = folder[3:] if folder.startswith("VO_") else ""
    if voice not in VOICES:
        raise ValueError(f"Unexpected injury voice: {raw!r}")
    tag = CATEGORIES[category][2]
    match = re.fullmatch(
        re.escape(f"{VOICES[voice]}_Chatter2_{tag}_") + r"([0-9]{2})\.ogg", filename)
    if match is None or int(match[1]) <= 0:
        raise ValueError(f"Unexpected injury filename: {raw!r}")
    mode = info.external_attr >> 16
    if (info.is_dir() or stat.S_IFMT(mode) not in (0, stat.S_IFREG)
            or info.flag_bits & 1 or info.compress_type not in (ZIP_STORED, ZIP_DEFLATED)
            or not 0 < info.file_size <= MAX_CLIP_BYTES):
        raise ValueError(f"Unsupported archive member: {raw!r}")
    return Clip(raw, voice, category, match[1])


def select_clips(bundle):
    selected, excluded = [], []
    seen = set()
    source_counts = Counter()
    for info in bundle.infolist():
        clip = parse_member(info)
        if clip is None:
            continue
        identity = (clip.voice, clip.category, int(clip.number))
        if identity in seen:
            raise ValueError(f"Duplicate clip or source number: {clip.source}")
        seen.add(identity)
        source_counts[(clip.voice, clip.category)] += 1
        if clip.excluded:
            excluded.append(clip)
        else:
            selected.append((clip, info))
    expected_source = {(voice, category): counts[i]
                       for voice, counts in SOURCE_COUNTS.items()
                       for i, category in enumerate(CATEGORIES)}
    expected_selected = Counter(expected_source)
    for voice, numbers in BURN_PAIN_EXCLUSIONS.items():
        key = (voice, "burn_pain")
        if numbers is None:
            del expected_selected[key]
        else:
            expected_selected[key] -= len(numbers)
    selected_counts = Counter((clip.voice, clip.category) for clip, _ in selected)
    category_counts = Counter(clip.category for clip, _ in selected)
    expected_numbered_exclusions = {(voice, "burn_pain", number)
                                    for voice, numbers in BURN_PAIN_EXCLUSIONS.items()
                                    if numbers is not None for number in numbers}
    actual_numbered_exclusions = {(clip.voice, clip.category, clip.number)
                                  for clip in excluded
                                  if BURN_PAIN_EXCLUSIONS[clip.voice] is not None}
    if (source_counts != expected_source or selected_counts != expected_selected
            or actual_numbered_exclusions != expected_numbered_exclusions):
        raise ValueError(f"Source or exclusions differ from the confirmed selection: "
                         f"source={dict(source_counts)}, selected={dict(selected_counts)}")
    if category_counts != EXPECTED_CATEGORIES or len(selected) != EXPECTED_COUNT:
        raise ValueError(
            f"Confirmed BurnPain exclusions leave {dict(category_counts)}, "
            f"{len(selected)} resources total; expected {EXPECTED_CATEGORIES}, "
            f"{EXPECTED_COUNT} total. No resource files have been written.")
    return sorted(selected, key=lambda item: (
        item[0].voice.lower(), item[0].category, int(item[0].number))), excluded


def documentation(archive, archive_sha, project, records, audio_info, excluded, total_bytes):
    counts = Counter((clip["voice"], clip["category"]) for clip in records)
    rows = [f"| `{voice}` / `{voice.lower()}` | "
            + " | ".join(str(counts[(voice.lower(), category)]) for category in CATEGORIES)
            + " |" for voice in VOICES]
    groups = defaultdict(list)
    for clip in records:
        groups[(clip["voice"], clip["category"])].append(clip["index"])
    indices = [f"| `{voice}` | `{category}` | "
               + ", ".join(f"{number:02d}" for number in numbers) + " |"
               for (voice, category), numbers in sorted(groups.items())]
    exclusions = [f"- `{clip.source}`" for clip in sorted(excluded, key=lambda clip: clip.source)]
    rates = ", ".join(map(str, sorted({rate for rate, _, _ in audio_info})))
    ticks = [clip["durationTicks"] for clip in records]
    seconds = [granule / rate for rate, granule, _ in audio_info]
    maximum = max(range(len(records)), key=lambda i: seconds[i])
    unique_count = len({clip["sha256"] for clip in records})
    return f"""# Injury audio: Insurgency

Source: **provided user** — `{archive.name}`.
Original path: `{archive.as_posix()}`.
Archive SHA-256: `{archive_sha}`.

Imported **{len(records)} OGG resources** without transcoding or changing source audio bytes:
**34 BurnDeath**, **20 BurnPain**, and **73 IncapacitatedPain**; {total_bytes} bytes.
All are complete mono Ogg Vorbis streams, with sample rates {rates} Hz.
There are {unique_count} distinct audio SHA-256 values across the {len(records)} resources.
Identical source bytes, if present, remain separate resources with their source identities.

| Source voice / manifest voice | burn_death | burn_pain | incapacitated_pain |
| --- | ---: | ---: | ---: |
{chr(10).join(rows)}

## Exact selection and source details

- Import every OGG from `01_Death/BurnDeath/VO_<voice>/` (34 clips).
  Its filenames use `<sourceVoice>_Chatter2_FlameDeath_<NN>.ogg`.
- Import every OGG from `02_Pain_and_Injury/IncapacitatedPain/VO_<voice>/` (73 clips).
- For `02_Pain_and_Injury/BurnPain/VO_<voice>/`, omit exactly the confirmed
  exclusions below. **InsArabMale1: ALL excluded**, including 01–05. These
  exclusions are never a whitelist and apply only to BurnPain. The ZIP contains
  30 BurnPain clips: excluding five InsArabMale1 clips and five numbered clips
  leaves 20 BurnPain and 127 resources total. The user reconfirmed these exclusions
  as the selection rule after the earlier 25/132 count conflict was identified.
{chr(10).join(exclusions)}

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
- The {len(records)} events are appended to `sounds.json`, preserving all existing 39 base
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
assumption**. The range is {min(seconds):.6f}–{max(seconds):.6f} seconds,
{min(ticks)}–{max(ticks)} ticks. The longest clip is `{records[maximum]['event']}`.
A consumer must allow the full `durationTicks` before replacing a clip if overlap
is unwanted. This import adds resources and metadata only; it adds no Java or
language files, runtime playback integration, or subtitle translations.

## Available source indices

| voice | category | indices |
| --- | --- | --- |
{chr(10).join(indices)}

## Reproducible import and validation

From a trusted working directory, pass both paths as arguments to isolated Python:

```powershell
python -I "{(project / 'tools/import_insurgency_injury.py').as_posix()}" "{archive.as_posix()}" "{project.as_posix()}"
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
entries, conflicting numbers, and output collisions cause refusal. All {len(records)} streams
must pass the existing validator: Ogg page/sequence/CRC, complete unchained mono
Vorbis, valid EOS without trailing bytes, and exact final-granule duration.

All planned output paths and existing contents are checked before project writes.
Conflicting existing OGG, manifests, documentation, or injury events are not
overwritten. Repeating the same invocation verifies matching outputs without
rewriting them. After import the script checks audio SHA-256 and durations,
individual event mappings, the entire injury file set, both manifests, and that
existing sound events remain intact. Resource validation does not build the project
or run its test suite, change version/branch, commit, or push.
""".encode("utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("project", type=Path)
    args = parser.parse_args()
    if not sys.flags.isolated:
        parser.error("Run with python -I from a trusted directory")
    archive = args.archive.resolve(strict=True)
    project = args.project.resolve(strict=True)
    if not archive.is_file() or not project.is_dir():
        raise ValueError("Expected an archive file and project directory")
    trusted = load_trusted_helpers(project)
    trusted.require_neku(project)
    staging = Path(tempfile.mkdtemp(prefix="abjection-injury-")).resolve()
    if staging.is_relative_to(project) or any(staging.iterdir()):
        raise ValueError("Staging must be a new empty directory outside the project")
    print(json.dumps({"staging": str(staging)}, separators=(",", ":")), flush=True)
    records, audio_info, outputs = [], [], {}
    with ZipFile(archive) as bundle:
        selected, excluded = select_clips(bundle)
        for clip, info in selected:
            with bundle.open(info) as source:
                data = source.read(MAX_CLIP_BYTES + 1)
            if len(data) != info.file_size or len(data) > MAX_CLIP_BYTES:
                raise ValueError(f"Unexpected decompressed size: {clip.source}")
            audio = trusted.inspect_ogg(data)
            relative = ASSETS / "sounds" / (clip.resource_path + ".ogg")
            staged = staging / (clip.resource_path + ".ogg")
            if not staged.resolve().is_relative_to(staging):
                raise ValueError("Staging traversal")
            staged.parent.mkdir(parents=True, exist_ok=True)
            with staged.open("xb") as destination:
                destination.write(data)
            outputs[relative] = data
            audio_info.append(audio)
            records.append({
                "voice": clip.voice.lower(), "category": clip.category,
                "index": int(clip.number), "event": clip.event,
                "resource": "abjection:" + clip.resource_path,
                "durationTicks": audio[2], "sha256": hashlib.sha256(data).hexdigest(),
            })
    events = {clip["event"]: {"subtitle": "abjection.subtitle." + clip["category"],
              "sounds": [{"name": clip["resource"], "stream": False}]} for clip in records}
    sounds_path = trusted.owned_path(project, ASSETS / "sounds.json")
    original_sounds = sounds_path.read_bytes()
    existing = trusted.read_json(original_sounds)
    if not isinstance(existing, dict):
        raise ValueError("sounds.json must be an object")
    if any(key.startswith("injury.") and key not in events for key in existing):
        raise ValueError("Unexpected pre-existing injury event")
    # The stamina append helper expects all existing stamina events in its input.
    # Passing their unchanged values preserves that guard while adding only injury.
    preserved_stamina = {key: value for key, value in existing.items() if key.startswith("stamina.")}
    updated_sounds = trusted.append_events(original_sounds, {**preserved_stamina, **events})
    manifest = (json.dumps(records, ensure_ascii=True, separators=(",", ":")) + "\n").encode("utf-8")
    outputs[Path("docs/injury_audio_manifest.json")] = manifest
    outputs[ASSETS / "injury_audio_manifest.json"] = manifest
    outputs[Path("docs/INJURY_AUDIO.md")] = documentation(
        archive, trusted.sha256_file(archive), project, records, audio_info, excluded,
        sum(len(data) for relative, data in outputs.items() if relative.suffix == ".ogg"))
    for relative, data in outputs.items():
        target = trusted.owned_path(project, relative)
        if target.exists() and (not target.is_file() or target.read_bytes() != data):
            raise ValueError(f"Refusing to overwrite conflicting output: {target}")
    injury = trusted.owned_path(project, ASSETS / "sounds/injury")
    expected_files = {project / relative for relative in outputs if relative.suffix == ".ogg"}
    if injury.exists() and any(path.is_symlink() or (path.is_file() and path not in expected_files)
                               for path in injury.rglob("*")):
        raise ValueError("Unexpected files or symlinks already exist in sounds/injury")
    trusted.require_neku(project)
    if sounds_path.read_bytes() != original_sounds:
        raise ValueError("sounds.json changed during import; retry after reviewing it")
    created = 0
    for relative, data in outputs.items():
        target = trusted.owned_path(project, relative)
        if not target.exists():
            target.parent.mkdir(parents=True, exist_ok=True)
            with target.open("xb") as destination:
                destination.write(data)
            created += 1
    if updated_sounds != original_sounds:
        sounds_path.write_bytes(updated_sounds)
    actual_sounds = trusted.read_json(sounds_path.read_bytes())
    if actual_sounds != {**existing, **events}:
        raise ValueError("Imported events differ or existing sound events changed")
    for clip in records:
        target = project / ASSETS / "sounds" / (clip["resource"].split(":", 1)[1] + ".ogg")
        data = target.read_bytes()
        if (hashlib.sha256(data).hexdigest() != clip["sha256"]
                or trusted.inspect_ogg(data)[2] != clip["durationTicks"]
                or actual_sounds.get(clip["event"]) != events[clip["event"]]):
            raise ValueError(f"Imported clip, duration or event mismatch: {target}")
    if any((project / relative).read_bytes() != data for relative, data in outputs.items()):
        raise ValueError("Written output differs from validated content")
    if {path for path in injury.rglob("*") if path.is_file()} != expected_files:
        raise ValueError("Imported injury file set differs from manifest")
    trusted.require_neku(project)
    print(json.dumps({
        "branch": "neku", "clips": len(records), "events": len(events),
        "categories": dict(Counter(clip["category"] for clip in records)),
        "voices": dict(Counter(clip["voice"] for clip in records)),
        "excludedBurnPain": [clip.source for clip in excluded],
        "mono": True, "sampleRates": sorted({rate for rate, _, _ in audio_info}),
        "durationTicksMin": min(clip["durationTicks"] for clip in records),
        "durationTicksMax": max(clip["durationTicks"] for clip in records),
        "durationSecondsMax": max(granule / rate for rate, granule, _ in audio_info),
        "longestClip": records[max(range(len(records)),
                                   key=lambda i: audio_info[i][1] / audio_info[i][0])]["event"],
        "uniqueSha256": len({clip["sha256"] for clip in records}), "createdFiles": created,
        "preservedSoundEvents": sum(not key.startswith("injury.") for key in existing),
        "totalSoundEvents": len(actual_sounds), "manifestSha256": hashlib.sha256(manifest).hexdigest(),
        "staging": str(staging),
    }, ensure_ascii=True, separators=(",", ":")))


if __name__ == "__main__":
    main()
