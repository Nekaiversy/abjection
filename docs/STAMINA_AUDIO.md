# Stamina audio: Insurgency NoMask

Источник: **provided user** — архив `Insurgency_Sandstorm_Death_Sounds.zip`, переданный пользователем.
Исходный путь: `C:/Users/Dima/Documents/Codex/2026-11-29/new-chat/outputs/Insurgency_Sandstorm_Death_Sounds.zip`.
SHA-256 архива: `70cb89c7768e24c66ef532d51b29bdaf1303343d1fcc10f45180e432590848e9`.
Классификация NoMask взята из точного поддерева `03_Breathing_and_Cough/Stamina/NoMask/`.
GasMask, кашель, реплики смерти и остальные материалы архива не импортируются.
Факт предоставления архива и этот импорт не устанавливают и не предоставляют права на распространение записей.

Импортировано **279 OGG**, 1715474 байт, без перекодирования и изменения аудиоданных.
Все клипы: Ogg Vorbis, mono (1 канал), sample rate 48000 Hz.
В источнике 190 различных SHA-256 на 279 клипов: одинаковые байты
в разных исходных группах сохранены как отдельные ресурсы и события.

| Исходная группа / voice в manifest | Группа | Клипов |
| --- | --- | ---: |
| `InsArabMale1` / `insarabmale1` | male | 42 |
| `InsArabMale2` / `insarabmale2` | male | 42 |
| `InsMercMale1` / `insmercmale1` | male | 47 |
| `SecAmericanMale1` / `secamericanmale1` | male | 44 |
| `SecArabMale1` / `secarabmale1` | male | 47 |
| `SecArabFemale1` / `secarabfemale1` | female | 57 |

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
Диапазон длительностей: 0.396000–0.596000 с, 8–12 ticks.
Для предотвращения наложения потребитель выдерживает минимум `durationTicks` до следующего клипа,
включая смену фазы/интенсивности; округление вверх не сокращает исходный клип.

## Доступные исходные номера

| voice | intensity | phase | index |
| --- | --- | --- | --- |
| `insarabmale1` | heavy | exhale | 1, 3, 4, 5, 6, 7 |
| `insarabmale1` | heavy | inhale | 1, 2, 3, 4, 5, 6, 7 |
| `insarabmale1` | light | exhale | 1, 3, 4, 6, 8, 9, 10 |
| `insarabmale1` | light | inhale | 3, 4, 5, 6, 7, 8, 10 |
| `insarabmale1` | medium | exhale | 3, 4, 5, 6, 7, 9, 10 |
| `insarabmale1` | medium | inhale | 2, 3, 4, 6, 7, 8, 9, 10 |
| `insarabmale2` | heavy | exhale | 1, 3, 4, 5, 6, 7 |
| `insarabmale2` | heavy | inhale | 1, 2, 3, 4, 5, 6, 7 |
| `insarabmale2` | light | exhale | 1, 3, 4, 6, 8, 9, 10 |
| `insarabmale2` | light | inhale | 3, 4, 5, 6, 7, 8, 10 |
| `insarabmale2` | medium | exhale | 3, 4, 5, 6, 7, 9, 10 |
| `insarabmale2` | medium | inhale | 2, 3, 4, 6, 7, 8, 9, 10 |
| `insmercmale1` | heavy | exhale | 1, 2, 3, 5, 6, 7, 8 |
| `insmercmale1` | heavy | inhale | 1, 3, 4, 6, 7, 8 |
| `insmercmale1` | light | exhale | 2, 3, 5, 6, 7, 8, 9, 10 |
| `insmercmale1` | light | inhale | 1, 3, 4, 5, 6, 7, 8, 9, 10 |
| `insmercmale1` | medium | exhale | 1, 3, 4, 6, 7, 8, 9, 10 |
| `insmercmale1` | medium | inhale | 2, 3, 4, 5, 6, 7, 8, 9, 10 |
| `secamericanmale1` | heavy | exhale | 1, 2, 3, 4, 5, 6, 7, 8 |
| `secamericanmale1` | heavy | inhale | 1, 2, 3, 4, 5, 6, 7 |
| `secamericanmale1` | light | exhale | 1, 2, 3, 5, 6, 7 |
| `secamericanmale1` | light | inhale | 1, 2, 4, 5, 6, 8 |
| `secamericanmale1` | medium | exhale | 1, 2, 3, 4, 5, 6, 7, 8, 9, 10 |
| `secamericanmale1` | medium | inhale | 2, 3, 5, 6, 7, 8, 9 |
| `secarabfemale1` | heavy | exhale | 1, 2, 3, 4, 5, 6, 7, 9, 10, 11, 12, 13 |
| `secarabfemale1` | heavy | inhale | 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14 |
| `secarabfemale1` | light | exhale | 1, 2, 5, 6, 7, 9, 10 |
| `secarabfemale1` | light | inhale | 1, 2, 3, 4, 5, 6, 7, 9, 10 |
| `secarabfemale1` | medium | exhale | 1, 2, 4, 5, 6, 7, 8, 9 |
| `secarabfemale1` | medium | inhale | 1, 2, 3, 4, 5, 6, 8, 9, 10 |
| `secarabmale1` | heavy | exhale | 1, 2, 3, 5, 6, 7, 8 |
| `secarabmale1` | heavy | inhale | 1, 3, 4, 6, 7, 8 |
| `secarabmale1` | light | exhale | 2, 3, 5, 6, 7, 8, 9, 10 |
| `secarabmale1` | light | inhale | 1, 3, 4, 5, 6, 7, 8, 9, 10 |
| `secarabmale1` | medium | exhale | 1, 3, 4, 6, 7, 8, 9, 10 |
| `secarabmale1` | medium | inhale | 2, 3, 4, 5, 6, 7, 8, 9, 10 |

## Воспроизводимый импорт и проверка

Из доверенного каталога запустить изолированный Python, передав оба пути аргументами:

```powershell
python -I "C:/Users/Dima/Desktop/projects/abjection/tools/import_insurgency_stamina.py" "C:/Users/Dima/Documents/Codex/2026-11-29/new-chat/outputs/Insurgency_Sandstorm_Death_Sounds.zip" "C:/Users/Dima/Desktop/projects/abjection"
```

Скрипт требует ветку `neku`. Для каждого запуска `tempfile.mkdtemp` создаёт собственный новый
пустой staging-каталог вне проекта; его путь выводится в итоговом JSON. Скрипт расположен
в доверенном `tools`, не в staging. Архивные пути не используются как пути вывода:
проверяются абсолютные пути, traversal, обратные слеши, альтернативные потоки Windows,
symlink и коллизии. Из ZIP читаются только выбранные OGG, с лимитом размера; в staging
попадают только байты после проверки `OggS`, mono Vorbis, страниц, CRC и полной длительности.
Ничего из архива не исполняется; `extract`/`extractall` и сторонние модули не используются.

До изменения проекта проверяются все 279 клипов и все целевые пути. Импорт не перезаписывает
несовпадающие существующие OGG или manifest/docs. Повторный запуск с тем же архивом
проверяет уже импортированные данные без изменения совпадающих файлов. После записи
повторно проверяются SHA-256, mono, длительности, 279 индивидуальных событий и их ссылки,
полный набор файлов stamina и равенство обоих manifest. Сборка проекта для импорта не нужна.
