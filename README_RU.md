# <img src=".github/abjection.png" width="64" height="64" align="absmiddle" alt=""> Abjection

[English](README.md) · [Скачать для Minecraft 26.4.1](https://github.com/Nekaiversy/abjection/releases/latest) · [Все релизы](https://github.com/Nekaiversy/abjection/releases)

Abjection — мод на выживание для Minecraft с Fabric. Травмы затрагивают отдельные части тела и органы. Лечи раны, следи за состоянием персонажа и помогай другим игрокам.

## Установка

Понадобятся **Minecraft 26.4.1**, **Java 25** и **Fabric Loader 0.20.1 или новее**. Положи в папку `mods/` один JAR Abjection и [Fabric API](https://modrinth.com/mod/fabric-api) для этой версии игры. На сервере и у всех игроков должна стоять одна и та же сборка Abjection.

Abjection работает самостоятельно. Контент 18+ доступен только с отдельным аддоном [**NSFW|Addon**](https://github.com/Nekaiversy/nsfwaddon) от Nekaiversy. [Последний релиз аддона](https://github.com/Nekaiversy/nsfwaddon/releases/latest)

## Как играть

- Нажми **E**, чтобы осмотреть травмы и проверить показатели организма. Для лечения перетащи медицинский предмет на повреждённую часть тела.
- Наведи прицел на игрока рядом и нажми **E**, чтобы осмотреть его с разрешения. [Настройки доступа](docs/COOP.md)
- Рюкзак добавляет 27 ячеек. С включённым `keepInventory` ты получишь рюкзак и его содержимое обратно после возрождения. С выключенным они выпадут на месте смерти.
- TaCZ Fabric 1.1.8 может брать подходящие патроны из надетого рюкзака и со всех страниц чемоданов G-Man’а при тебе.
- После смерти присядь на пепельной равнине, чтобы найти фонарь. [Режим жизней и возрождение](docs/LIVES_RU.md)

## Команды

`/abjection status` показывает твоё состояние. `/suicide` вызывает смерть твоего персонажа. Команда `/heal` доступна операторам.

Только оператор с уровнем прав 2 или выше может указать другого игрока. Например, `/heal Alex`, `/suicide Alex`, `/abjection status Alex` и `/abjection set energy 80 Alex`. Ник можно поставить и сразу после `/abjection`, как в `/abjection Alex set energy 80`. Команда `/abjection Alex` показывает состояние Alex.

[Пример настроек сервера](docs/SURVIVAL_CONFIG_EXAMPLE.json) · [Лицензия на исходный код (MIT)](LICENSE)

Текстуры, иконки, звуки и другие материалы из *Casualties Unknown* принадлежат Orsoniks. Лицензия MIT на них не распространяется.
