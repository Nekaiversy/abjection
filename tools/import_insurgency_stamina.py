"""Import only user-provided Insurgency NoMask stamina Ogg Vorbis clips.

Run with Python -I from a trusted directory, passing archive and project paths.
Only verified OGG bytes enter a fresh external tempfile.mkdtemp staging directory.
No executable, module, configuration or other archive member is extracted.
"""

import argparse
from collections import Counter, defaultdict
from dataclasses import dataclass
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import stat
import struct
import subprocess
import sys
import tempfile
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


VOICES = {
    "InsArabMale1": ("InsArabMale1", 42),
    "InsArabMale2": ("InsArabMale1", 42),
    "InsMercMale1": ("SecArabMale1", 47),
    "SecAmericanMale1": ("SecAmericanMale1", 44),
    "SecArabMale1": ("SecArabMale1", 47),
    "SecArabFemale1": ("SecArabFemale1", 57),
}
INTENSITIES = ("Light", "Medium", "Heavy")
PHASES = ("Inhale", "Exhale")
SOURCE_ROOT = ("03_Breathing_and_Cough", "Stamina", "NoMask")
ASSETS = Path("src/main/resources/assets/abjection")
SUBTITLE = "abjection.subtitle.stamina_breath"
EXPECTED_COUNT = 279
MAX_CLIP_BYTES = 1024 * 1024
UNKNOWN_GRANULE = (1 << 64) - 1


@dataclass(frozen=True)
class Clip:
    source: str
    voice: str
    intensity: str
    phase: str
    number: str

    @property
    def resource_path(self):
        return f"stamina/{self.voice}/{self.intensity}/{self.phase}_{self.number}"

    @property
    def event(self):
        return f"stamina.{self.voice}.{self.intensity}.{self.phase}_{self.number}"


def parse_member(info):
    """Select the exact NoMask subtree; reject ambiguous or unsafe candidates."""
    raw = info.orig_filename
    candidate = ("/" + raw.replace("\\", "/")).lower()
    if "/stamina/nomask/" not in candidate or not candidate.endswith(".ogg"):
        return None
    parts = raw.split("/")
    if (raw != info.filename or "\\" in raw or PurePosixPath(raw).is_absolute()
            or any(part in ("", ".", "..") or ":" in part for part in parts)):
        raise ValueError(f"Unsafe archive member: {raw!r}")
    if len(parts) != 7 or tuple(parts[:3]) != SOURCE_ROOT:
        raise ValueError(f"Unexpected NoMask location: {raw!r}")
    intensity, phase, folder, filename = parts[3:]
    voice = folder[3:] if folder.startswith("VO_") else ""
    if voice not in VOICES or intensity not in INTENSITIES or phase not in PHASES:
        raise ValueError(f"Unexpected NoMask group: {raw!r}")
    source_voice = VOICES[voice][0]
    match = re.fullmatch(
        re.escape(f"{source_voice}_Stamina_Breath_{phase}_{intensity}_")
        + r"([0-9]+)\.ogg", filename)
    if not match or int(match[1]) <= 0:
        raise ValueError(f"Unexpected filename (including masked audio): {raw!r}")
    mode = info.external_attr >> 16
    if (info.is_dir() or stat.S_IFMT(mode) not in (0, stat.S_IFREG)
            or info.flag_bits & 1 or info.compress_type not in (ZIP_STORED, ZIP_DEFLATED)
            or not 0 < info.file_size <= MAX_CLIP_BYTES):
        raise ValueError(f"Unsupported archive member: {raw!r}")
    return Clip(raw, voice.lower(), intensity.lower(), phase.lower(), match[1])


def crc_table():
    table = []
    for byte in range(256):
        value = byte << 24
        for _ in range(8):
            value = ((value << 1) ^ (0x04C11DB7 if value & 0x80000000 else 0)) & 0xFFFFFFFF
        table.append(value)
    return tuple(table)


CRC_TABLE = crc_table()


def ogg_crc(page):
    value = 0
    for position, byte in enumerate(page):
        if 22 <= position < 26:
            byte = 0
        value = ((value << 8) & 0xFFFFFFFF) ^ CRC_TABLE[(value >> 24) ^ byte]
    return value


def inspect_ogg(data):
    """Validate one complete, unchained mono Vorbis stream and its exact length."""
    if not data.startswith(b"OggS"):
        raise ValueError("Missing OggS signature")
    offset = 0
    sequence = 0
    serial = None
    packet_count = 0
    pending = bytearray()
    sample_rate = None
    final_granule = None
    previous_granule = 0
    eos = False
    while offset < len(data):
        if len(data) - offset < 27:
            raise ValueError("Truncated Ogg page header")
        header = data[offset:offset + 27]
        if header[:4] != b"OggS" or header[4] != 0 or header[5] & ~7:
            raise ValueError("Invalid Ogg page header")
        flags = header[5]
        granule, page_serial, page_sequence, checksum = struct.unpack_from("<QIII", header, 6)
        segments = header[26]
        lacing = data[offset + 27:offset + 27 + segments]
        end = offset + 27 + segments + sum(lacing)
        if len(lacing) != segments or end > len(data):
            raise ValueError("Truncated Ogg page")
        page = data[offset:end]
        if ogg_crc(page) != checksum:
            raise ValueError("Ogg page checksum mismatch")
        if page_sequence != sequence or (serial is not None and page_serial != serial):
            raise ValueError("Chained, multiplexed or out-of-order Ogg stream")
        if bool(flags & 2) != (sequence == 0) or bool(flags & 1) != bool(pending):
            raise ValueError("Invalid Ogg beginning/continuation flags")
        serial = page_serial
        sequence += 1
        if granule != UNKNOWN_GRANULE:
            if granule < previous_granule:
                raise ValueError("Non-monotonic Ogg granule")
            previous_granule = granule
        position = 27 + segments
        for size in lacing:
            pending.extend(page[position:position + size])
            position += size
            if size == 255:
                continue
            packet = bytes(pending)
            pending.clear()
            if packet_count == 0:
                if len(packet) != 30 or packet[:7] != b"\x01vorbis":
                    raise ValueError("Not an Ogg Vorbis identification packet")
                version = struct.unpack_from("<I", packet, 7)[0]
                channels = packet[11]
                sample_rate = struct.unpack_from("<I", packet, 12)[0]
                short, long = packet[28] & 15, packet[28] >> 4
                if (version != 0 or channels != 1 or not 0 < sample_rate <= 384000
                        or not 6 <= short <= long <= 13 or packet[29] != 1):
                    raise ValueError("Expected valid mono Vorbis identification header")
            elif packet_count < 3:
                signature = b"\x03vorbis" if packet_count == 1 else b"\x05vorbis"
                if not packet.startswith(signature) or len(packet) <= len(signature):
                    raise ValueError("Missing Vorbis comment/setup header")
            elif not packet or packet[0] & 1:
                raise ValueError("Invalid Vorbis audio packet")
            packet_count += 1
        if flags & 4:
            if end != len(data) or pending or granule in (0, UNKNOWN_GRANULE):
                raise ValueError("Invalid Ogg end-of-stream granule or trailing bytes")
            eos = True
            final_granule = granule
        offset = end
    if not eos or pending or packet_count <= 3 or sample_rate is None:
        raise ValueError("Incomplete Vorbis stream")
    # Exact ceil(seconds * 20), without floating-point rounding or truncation.
    duration_ticks = (final_granule * 20 + sample_rate - 1) // sample_rate
    return sample_rate, final_granule, duration_ticks


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate JSON key: {key}")
        result[key] = value
    return result


def read_json(data):
    return json.loads(data.decode("utf-8"), object_pairs_hook=unique_object)


def append_events(original, events):
    """Insert only missing event members, retaining all existing JSON bytes."""
    existing = read_json(original)
    if not isinstance(existing, dict):
        raise ValueError("sounds.json must be an object")
    if any(key.startswith("stamina.") and key not in events for key in existing):
        raise ValueError("Unexpected pre-existing stamina sound event")
    additions = {}
    for event, value in events.items():
        if event in existing:
            if existing[event] != value:
                raise ValueError(f"Existing sound event conflicts: {event}")
        else:
            additions[event] = value
    if not additions:
        return original
    closing = len(original.rstrip(b" \t\r\n")) - 1
    if original[closing:closing + 1] != b"}":
        raise ValueError("Invalid sounds.json closing brace")
    insertion = len(original[:closing].rstrip(b" \t\r\n"))
    newline = b"\r\n" if b"\r\n" in original else b"\n"
    whitespace = original[insertion:closing]
    if not whitespace:
        whitespace = newline
    members = (",".encode() + newline).join(
        ("  " + json.dumps(key) + ": "
         + json.dumps(value, separators=(",", ":"))).encode("utf-8")
        for key, value in additions.items())
    updated = (original[:insertion] + (b"," if existing else b"") + whitespace
               + members + newline + original[closing:])
    if read_json(updated) != {**existing, **additions}:
        raise ValueError("Appending sound events changed existing content")
    return updated


def require_neku(project):
    branch = subprocess.run(
        ["git", "-C", str(project), "branch", "--show-current"],
        check=True, capture_output=True, text=True).stdout.strip()
    if branch != "neku":
        raise ValueError(f"Only branch neku is allowed; current branch: {branch!r}")


def owned_path(project, relative):
    path = project / relative
    current = project
    for part in relative.parts:
        current /= part
        if current.is_symlink():
            raise ValueError(f"Refusing symlink in output path: {current}")
    if path.resolve() != path or not path.resolve().is_relative_to(project):
        raise ValueError(f"Output path escapes its project location: {path}")
    return path


def sha256_file(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def documentation(archive, archive_sha, records, audio_info, total_bytes):
    groups = defaultdict(list)
    for clip in records:
        groups[(clip["voice"], clip["intensity"], clip["phase"])].append(clip["index"])
    rows = []
    for voice in VOICES:
        key = voice.lower()
        count = sum(clip["voice"] == key for clip in records)
        rows.append(f"| `{voice}` / `{key}` | {'female' if 'Female' in voice else 'male'} | {count} |")
    indices = []
    for (voice, intensity, phase), numbers in sorted(groups.items()):
        indices.append(f"| `{voice}` | {intensity} | {phase} | "
                       + ", ".join(map(str, sorted(numbers))) + " |")
    rates = ", ".join(map(str, sorted({rate for rate, _, _ in audio_info})))
    ticks = [clip["durationTicks"] for clip in records]
    seconds = [granule / rate for rate, granule, _ in audio_info]
    unique_count = len({clip["sha256"] for clip in records})
    return f"""# Stamina audio: Insurgency NoMask

Источник: **provided user** — архив `{archive.name}`, переданный пользователем.
Исходный путь: `{archive.as_posix()}`.
SHA-256 архива: `{archive_sha}`.
Классификация NoMask взята из точного поддерева `03_Breathing_and_Cough/Stamina/NoMask/`.
GasMask, кашель, реплики смерти и остальные материалы архива не импортируются.
Факт предоставления архива и этот импорт не устанавливают и не предоставляют права на распространение записей.

Импортировано **{len(records)} OGG**, {total_bytes} байт, без перекодирования и изменения аудиоданных.
Все клипы: Ogg Vorbis, mono (1 канал), sample rate {rates} Hz.
В источнике {unique_count} различных SHA-256 на {len(records)} клипов: одинаковые байты
в разных исходных группах сохранены как отдельные ресурсы и события.

| Исходная группа / voice в manifest | Группа | Клипов |
| --- | --- | ---: |
{chr(10).join(rows)}

`inhale` — вдох, `exhale` — выдох. `light`, `medium`, `heavy` — исходные уровни
выраженности дыхания для лёгкой, средней и высокой нагрузки. Отдельные клипы
предназначены для последовательного выбора фазы и уровня нагрузки потребителем.

Голос определяется каталогом `VO_<voice>`. В предоставленном архиве файлы
`VO_InsArabMale2` имеют префикс `InsArabMale1`, а `VO_InsMercMale1` — `SecArabMale1`.
Это несоответствие исходника сохранено при отнесении к исходным каталогам;
группы не объединяются и дополнительные клипы не создаются.

## Ресурсы, события и metadata

- OGG: `src/main/resources/assets/abjection/sounds/stamina/<voice>/<intensity>/<phase>_<originalnumber>.ogg`.
- Ключ события в `sounds.json`: `stamina.<voice>.<intensity>.<phase>_<originalnumber>`;
  полный идентификатор для воспроизведения: `abjection:stamina.<voice>.<intensity>.<phase>_<originalnumber>`.
- Каждый event ссылается ровно на один `name: abjection:stamina/<voice>/<intensity>/<phase>_<originalnumber>`
  без `.ogg`, с `stream: false` и `subtitle: abjection.subtitle.stamina_breath`.
- Старые записи и форматирование `sounds.json` сохранены, новые события дописаны в конец объекта.
- Компактный JSON array: `docs/stamina_audio_manifest.json`.
- Идентичная побайтовая копия для classpath: `src/main/resources/assets/abjection/stamina_audio_manifest.json`
  (resource location `abjection:stamina_audio_manifest.json`).
- У каждой записи ровно поля `voice`, `intensity`, `phase`, `index`, `event`, `resource`,
  `durationTicks`, `sha256`. `voice`/`intensity`/`phase` — lowercase, `index` — исходное целое число,
  `event` — ключ `sounds.json` без namespace, `resource` — namespaced sound name без `.ogg`.
- Номер в имени ресурса и события сохранён буквально, включая ведущие нули; `index` числовой.
  Пропуски не заполняются: доступные номера надо брать из manifest, а не из диапазона `1..N`.
- `sha256` относится к точным исходным и импортированным OGG-байтам.

Длительность полного клипа берётся из финального EOS granule единственного Ogg stream
и sample rate Vorbis identification header. `durationTicks = ceil(finalGranule / sampleRate * 20)`;
используется точная целочисленная формула `(finalGranule * 20 + sampleRate - 1) // sampleRate`.
Обрыв, chaining/multiplexing, stereo, нарушенные sequence/CRC или отсутствие EOS приводят к отказу импорта.
Диапазон длительностей: {min(seconds):.6f}–{max(seconds):.6f} с, {min(ticks)}–{max(ticks)} ticks.
Для предотвращения наложения потребитель выдерживает минимум `durationTicks` до следующего клипа,
включая смену фазы/интенсивности; округление вверх не сокращает исходный клип.

## Доступные исходные номера

| voice | intensity | phase | index |
| --- | --- | --- | --- |
{chr(10).join(indices)}

## Воспроизводимый импорт и проверка

Из доверенного каталога запустить изолированный Python, передав оба пути аргументами:

```powershell
python -I "C:/Users/Dima/Desktop/projects/abjection/tools/import_insurgency_stamina.py" "{archive.as_posix()}" "C:/Users/Dima/Desktop/projects/abjection"
```

Скрипт требует ветку `neku`. Для каждого запуска `tempfile.mkdtemp` создаёт собственный новый
пустой staging-каталог вне проекта; его путь выводится в итоговом JSON. Скрипт расположен
в доверенном `tools`, не в staging. Архивные пути не используются как пути вывода:
проверяются абсолютные пути, traversal, обратные слеши, альтернативные потоки Windows,
symlink и коллизии. Из ZIP читаются только выбранные OGG, с лимитом размера; в staging
попадают только байты после проверки `OggS`, mono Vorbis, страниц, CRC и полной длительности.
Ничего из архива не исполняется; `extract`/`extractall` и сторонние модули не используются.

До изменения проекта проверяются все {len(records)} клипов и все целевые пути. Импорт не перезаписывает
несовпадающие существующие OGG или manifest/docs. Повторный запуск с тем же архивом
проверяет уже импортированные данные без изменения совпадающих файлов. После записи
повторно проверяются SHA-256, mono, длительности, {len(records)} индивидуальных событий и их ссылки,
полный набор файлов stamina и равенство обоих manifest. Сборка проекта для импорта не нужна.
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
    require_neku(project)
    if not project.is_dir() or not archive.is_file():
        raise ValueError("Expected archive file and project directory")
    staging = Path(tempfile.mkdtemp(prefix="abjection-stamina-")).resolve()
    if staging.is_relative_to(project) or any(staging.iterdir()):
        raise ValueError("Staging must be a new empty directory outside the project")
    print(json.dumps({"staging": str(staging)}, separators=(",", ":")), flush=True)
    records = []
    audio_info = []
    outputs = {}
    with ZipFile(archive) as bundle:
        selected = []
        seen = set()
        for info in bundle.infolist():
            clip = parse_member(info)
            if clip is None:
                continue
            identity = (clip.voice, clip.intensity, clip.phase, int(clip.number))
            if identity in seen:
                raise ValueError(f"Duplicate clip or original number: {clip.source}")
            seen.add(identity)
            selected.append((clip, info))
        counts = Counter(clip.voice for clip, _ in selected)
        expected = {voice.lower(): count for voice, (_, count) in VOICES.items()}
        groups = {(clip.voice, clip.intensity, clip.phase) for clip, _ in selected}
        if len(selected) != EXPECTED_COUNT or counts != expected or len(groups) != 36:
            raise ValueError(f"Expected 279 NoMask clips in all 36 groups: {dict(counts)}")
        for clip, info in sorted(selected, key=lambda item: (
                item[0].voice, item[0].intensity, item[0].phase, int(item[0].number))):
            with bundle.open(info) as source:
                data = source.read(MAX_CLIP_BYTES + 1)
            if len(data) != info.file_size or len(data) > MAX_CLIP_BYTES:
                raise ValueError(f"Unexpected decompressed size: {clip.source}")
            rate, granule, ticks = inspect_ogg(data)
            relative = ASSETS / "sounds" / (clip.resource_path + ".ogg")
            staged = staging / (clip.resource_path + ".ogg")
            if not staged.resolve().is_relative_to(staging):
                raise ValueError("Staging traversal")
            staged.parent.mkdir(parents=True, exist_ok=True)
            with staged.open("xb") as destination:
                destination.write(data)
            outputs[relative] = data
            audio_info.append((rate, granule, ticks))
            records.append({
                "voice": clip.voice, "intensity": clip.intensity, "phase": clip.phase,
                "index": int(clip.number), "event": clip.event,
                "resource": "abjection:" + clip.resource_path, "durationTicks": ticks,
                "sha256": hashlib.sha256(data).hexdigest(),
            })
    events = {clip["event"]: {"subtitle": SUBTITLE, "sounds": [
        {"name": clip["resource"], "stream": False}]} for clip in records}
    sounds_relative = ASSETS / "sounds.json"
    sounds_path = owned_path(project, sounds_relative)
    original_sounds = sounds_path.read_bytes()
    updated_sounds = append_events(original_sounds, events)
    manifest = (json.dumps(records, ensure_ascii=True, separators=(",", ":")) + "\n").encode("utf-8")
    outputs[Path("docs/stamina_audio_manifest.json")] = manifest
    outputs[ASSETS / "stamina_audio_manifest.json"] = manifest
    outputs[Path("docs/STAMINA_AUDIO.md")] = documentation(
        archive, sha256_file(archive), records, audio_info,
        sum(len(data) for relative, data in outputs.items() if relative.suffix == ".ogg"))
    for relative, data in outputs.items():
        target = owned_path(project, relative)
        if target.exists() and (not target.is_file() or target.read_bytes() != data):
            raise ValueError(f"Refusing to overwrite conflicting output: {target}")
    stamina = owned_path(project, ASSETS / "sounds/stamina")
    expected_files = {project / relative for relative in outputs if relative.suffix == ".ogg"}
    if stamina.exists() and any(path not in expected_files for path in stamina.rglob("*") if path.is_file()):
        raise ValueError("Unexpected files already exist in sounds/stamina")
    require_neku(project)
    if sounds_path.read_bytes() != original_sounds:
        raise ValueError("sounds.json changed during import; retry after reviewing it")
    created = 0
    for relative, data in outputs.items():
        target = owned_path(project, relative)
        if not target.exists():
            target.parent.mkdir(parents=True, exist_ok=True)
            with target.open("xb") as destination:
                destination.write(data)
            created += 1
    if updated_sounds != original_sounds:
        sounds_path.write_bytes(updated_sounds)
    actual_sounds = read_json(sounds_path.read_bytes())
    for clip in records:
        target = project / ASSETS / "sounds" / (clip["resource"].split(":", 1)[1] + ".ogg")
        data = target.read_bytes()
        if (hashlib.sha256(data).hexdigest() != clip["sha256"]
                or inspect_ogg(data)[2] != clip["durationTicks"]
                or actual_sounds.get(clip["event"]) != events[clip["event"]]):
            raise ValueError(f"Imported clip, duration or event mismatch: {target}")
    for relative, data in outputs.items():
        if (project / relative).read_bytes() != data:
            raise ValueError(f"Written output differs: {relative}")
    if {path for path in stamina.rglob("*") if path.is_file()} != expected_files:
        raise ValueError("Imported stamina file set differs from manifest")
    require_neku(project)
    print(json.dumps({
        "branch": "neku", "clips": len(records), "events": len(events),
        "voices": dict(counts), "mono": True, "sampleRates": sorted({r for r, _, _ in audio_info}),
        "durationTicksMin": min(clip["durationTicks"] for clip in records),
        "durationTicksMax": max(clip["durationTicks"] for clip in records),
        "uniqueSha256": len({clip["sha256"] for clip in records}),
        "createdFiles": created, "preservedSoundEvents": len(read_json(original_sounds)),
        "manifest": str(project / "docs/stamina_audio_manifest.json"),
        "runtimeManifest": str(project / ASSETS / "stamina_audio_manifest.json"),
        "manifestSha256": hashlib.sha256(manifest).hexdigest(), "staging": str(staging),
    }, ensure_ascii=True, separators=(",", ":")))


if __name__ == "__main__":
    main()
