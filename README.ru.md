<div align="center">

<img src="docs/icon.png" alt="Skyrule" width="192"/>

# Skyrule

<img src="https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%2026.1.2-62B47A?style=for-the-badge" alt="Minecraft 1.20.1, 1.21.1 и 26.1.2"/> <img src="https://img.shields.io/badge/%D0%9B%D0%BE%D0%B0%D0%B4%D0%B5%D1%80%D1%8B-Forge%20%C2%B7%20Fabric%20%C2%B7%20NeoForge-DF8A3A?style=for-the-badge" alt="Forge, Fabric и NeoForge"/> <a href="https://github.com/Delesk1JX/Skyrule/releases/tag/v0.1.1"><img src="https://img.shields.io/badge/Release-v0.1.1-2F80ED?style=for-the-badge" alt="Релиз v0.1.1"/></a> <img src="https://img.shields.io/badge/%D0%9B%D0%B8%D1%86%D0%B5%D0%BD%D0%B7%D0%B8%D1%8F-MIT-blue?style=for-the-badge" alt="MIT"/>

<a href="https://modrinth.com/mod/skyrule"><img src="https://img.shields.io/badge/Modrinth-00AF5C?style=for-the-badge" alt="Modrinth"/></a> <a href="https://www.curseforge.com/minecraft/mc-mods/skyrule"><img src="https://img.shields.io/badge/CurseForge-F16436?style=for-the-badge" alt="CurseForge"/></a>

<a href="README.md"><img src="https://img.shields.io/badge/English-98938F?style=for-the-badge" alt="English"/></a> <img src="https://img.shields.io/badge/%D0%A0%D1%83%D1%81%D1%81%D0%BA%D0%B8%D0%B9-3F3D42?style=for-the-badge" alt="Русский"/>

<h2>Правила погоды для сборок и серверов.</h2>

<h3>Skyrule решает, какая ванильная погода активна и когда она сменится. Правило можно описать в JSON внутри датапака или коротким скриптом на JavaScript: дождь после достижения, гроза на пять минут после смерти, вечно ясное небо в скайблоке.</h3>

</div>

> **Релиз 0.1.1 вышел.** Скачай jar для своей версии Minecraft и лоадера с [Modrinth](https://modrinth.com/mod/skyrule), [CurseForge](https://www.curseforge.com/minecraft/mc-mods/skyrule) или из [GitHub Releases](https://github.com/Delesk1JX/Skyrule/releases/tag/v0.1.1). В нём исправлены синхронизация личной погоды, `forever` в JSON и ещё несколько ошибок. Все шесть сборок проверены в dev-клиенте и на сервере. Релизные jar'ы 0.1.0 дополнительно проверены на production-серверах с NeoForge 1.21.1 и Fabric 26.1.2. В 26.1.2 погода общая на сервер — подробности ниже.

## Что делает мод

В Minecraft есть три состояния погоды: ясно, дождь и гроза. Skyrule ставит поверх них движок правил.

- **Погода по умолчанию.** Задаёт погоду, с которой начинается измерение, и держит её, пока что-то не изменит решение. Без неё ванильный цикл работает как раньше.
- **Погода на время.** Меняет погоду на заданный срок. Когда время выходит, возвращается предыдущая погода или ванильный цикл.
- **События и условия.** Правила срабатывают на достижения, смерти, возрождения, вход, сон, смену измерения, вход в биом, интервал или команду. Их можно ограничить измерением, биомом, текущей погодой, правами или тегами игрока, шансом и кулдауном.
- **Приоритеты.** Несколько правил могут хотеть разную погоду одновременно. Побеждает старшее по приоритету; когда оно истекает, в силу вступает следующее.
- **Две области.** Правила измерения меняют настоящую погоду и действуют на всех. Правила игрока меняют только то, что видит и слышит один игрок; погода сервера остаётся прежней.
- **Переживает перезапуск.** Активная погода и таймеры сохраняются вместе с миром.
- **Без блоков, предметов и GUI.** Правила лежат в датапаках и конфигах, у операторов есть команды.

Skyrule не добавляет свою погоду визуально. Мод управляет ванильными «ясно», «дождь» и «гроза»; снег остаётся дождём в холодных биомах. Погода общая на измерение, поэтому правило игрока только визуальное: оно не польёт чужие грядки и не вызовет молнию только над одним человеком.

## Правила

JSON-правила — это файлы датапака по пути `data/<namespace>/skyrule/rules/<name>.json`. Они перезагружаются командой `/reload`:

```json
{
  "trigger": {"type": "advancement", "id": "minecraft:story/enter_the_nether"},
  "action": {
    "type": "weather",
    "dimension": "minecraft:overworld",
    "weather": "thunder",
    "duration": "5m",
    "priority": 10
  }
}
```

Погода по умолчанию для измерения — это правило загрузки:

```json
{
  "trigger": "load",
  "action": {"type": "default", "dimension": "minecraft:overworld", "weather": "clear"}
}
```

Скрипты — JavaScript-файлы в `config/skyrule/scripts/`. Пример создаётся при первом запуске. Они выполняются в Rhino с небольшим погодным API и без доступа к Java-классам:

```js
PlayerEvents.advancement("minecraft:story/enter_the_nether", event => {
    Weather.set("minecraft:overworld", "thunder", { duration: "5m", priority: 10 });
});

PlayerEvents.death(event => {
    Weather.setForPlayer(event.player, "rain", { duration: "2m", priority: 10 });
});
```

Полные справочники на английском: [JSON-правила](docs/json-rules.md) и [скрипты](docs/scripts.md).

## Команды

Для `/skyrule` нужно право оператора уровня 2; уровень меняется в серверном конфиге.

| Команда | Что делает |
| --- | --- |
| `/skyrule status [измерение]` | Текущая погода и активные правила: источник, приоритет, остаток времени |
| `/skyrule weather <clear\|rain\|thunder> <длительность> [измерение] [приоритет]` | Задать погоду измерения. Приоритет по умолчанию — 100 |
| `/skyrule player <игрок> <clear\|rain\|thunder> <длительность> [приоритет]` | Задать личную погоду, только визуальную |
| `/skyrule clear [измерение]` | Снять активные правила измерения; значения по умолчанию остаются |
| `/skyrule clearplayer <игрок>` | Снять личную погоду игрока |
| `/skyrule trigger <id> [игрок]` | Вызвать триггер `command` |
| `/skyrule rules` | Показать загруженные правила, значения по умолчанию и ошибки загрузки |
| `/skyrule reload` | Перезагрузить датапаки и скрипты |

Длительность пишется как `30s`, `5m`, `2h`, `1d` или `forever`. Правило погоды без длительности держится, пока его не заменят или не снимут.

В серверном конфиге лежат включение личной погоды, уровень прав для команд и лимиты инструкций и глубины вызовов в скриптах. NeoForge хранит его в `config/skyrule-server.toml`, Fabric — в `config/skyrule-server.json` с теми же полями, а Forge 1.20.1 — в `world/serverconfig/skyrule-server.toml` (Forge держит серверные конфиги отдельно для каждого мира). Если личная погода выключена, новая личная погода не создаётся, а сохранённые личные правила остаются, но не применяются.

## Поддерживаемые версии

| Minecraft | Лоадеры | Статус |
| --- | --- | --- |
| 1.21.1 | NeoForge | Работает; проверено в dev-клиенте и на production-сервере с 0.1.0 |
| 1.21.1 | Fabric | Работает, проверено в dev-клиенте и на сервере |
| 1.20.1 | Forge | Работает, проверено в dev-клиенте и на сервере |
| 1.20.1 | Fabric | Работает, проверено в dev-клиенте и на сервере |
| 26.1.2 | NeoForge | Работает, проверено в dev-клиенте и на сервере |
| 26.1.2 | Fabric | Работает; проверено в dev-клиенте и на production-сервере с 0.1.0 |

## Сборка

Репозиторий — одна Gradle-сборка. Модулям 1.21.1 нужен JDK 21, модулям 1.20.1 — JDK 17 (Gradle находит оба через toolchain).

- `common/` — движок, правила, скрипты и команды без кода лоадеров;
- `neoforge/`, `fabric/` — точки входа, события, миксины и конфиг для 1.21.1;
- `fabric-1.20.1/`, `forge-1.20.1/` — точки входа, события, миксины и конфиг для 1.20.1.

```
./gradlew build
./gradlew "-Pmc=1.20.1" build
./gradlew :neoforge:runServer
./gradlew :neoforge:runClient
./gradlew :fabric:runServer
./gradlew :fabric:runClient
./gradlew :fabric-1.20.1:runServer "-Pmc=1.20.1" "-Ploader=fabric"
./gradlew :forge-1.20.1:runServer "-Pmc=1.20.1" "-Ploader=forge"
```

По умолчанию собирается 1.21.1 с двумя лоадерами. `-Pmc=1.20.1` переключает на 1.20.1 с Forge и Fabric, `-Ploader=forge` или `-Ploader=fabric` оставляет один лоадер. В Windows используй `gradlew.bat` и обязательно кавычки вокруг `-Pmc=...`: иначе PowerShell режет версию по точкам.

Minecraft 26.1.2 живёт в отдельной Gradle-сборке и требует JDK 25:

```
cd 26.1.2
./gradlew build
./gradlew :neoforge:runServer
./gradlew :fabric:runServer
```

В 26.1.2 ваниль сделала погоду одним состоянием на весь сервер, поэтому любое правило погоды меняет её для всего сервера; условие `dimension` по-прежнему проверяет, где находится игрок. Оба лоадера 26.1.2 используют `config/skyrule-server.json`.

Для релизных файлов запусти `./gradlew dist` в корне репозитория и в `26.1.2/`. Задача собирает по одному готовому jar на выбранную цель в папку `dist/`, все с одинаковыми именами:

- `skyrule-0.1.1+1.20.1-forge.jar`
- `skyrule-0.1.1+1.20.1-fabric.jar`
- `skyrule-0.1.1+1.21.1-neoforge.jar`
- `skyrule-0.1.1+1.21.1-fabric.jar`
- `skyrule-0.1.1+26.1.2-neoforge.jar`
- `skyrule-0.1.1+26.1.2-fabric.jar`

В каждом файле из `dist/` уже есть Rhino. `-all` jar, который Gradle оставляет в `forge-1.20.1/build/libs`, — та же Forge-сборка, просто копия в `dist/` получает общее имя.

## Лицензия

MIT. См. [LICENSE](LICENSE). Сторонние компоненты перечислены в [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
