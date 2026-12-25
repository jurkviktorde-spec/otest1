# Симулятор производителя смартфонов

Офлайн-игра для Android: руководишь реальным брендом или своим, выпускаешь телефоны, обновления и следишь за каждым проданным устройством. Kotlin, Jetpack Compose, только 2D.

## Установить на телефон
1. Открой на телефоне ссылку: [SmartphoneSimulator.apk](https://github.com/jurkviktorde-spec/otest1/raw/claude/project-thread-7555ec/release/SmartphoneSimulator.apk). Файл сразу начнёт скачиваться.
2. Открой скачанный файл. Android один раз спросит, можно ли ставить приложения из браузера: разреши.
3. Нажми «Установить». Нужен Android 10 или новее, около 30 МБ места. Интернет игре не нужен.

Новая версия ставится поверх старой, прогресс сохраняется.

## Где менять данные
Всё лежит обычным текстом в `simulation/src/main/resources/world`, одна строка — одна запись, поля через `|`, пояснение к полям в начале файла.

| Файл | Что внутри |
|---|---|
| `balance.txt` | числа баланса: спрос, наценки, гарантия, ставки |
| `brands.txt`, `models.txt`, `lines.txt` | бренды, реальные модели, линейки |
| `chips.txt`, `futurechips.txt`, `components.txt` | чипы и детали с ценой |
| `faults.txt`, `modules.txt`, `osversions.txt`, `shells.txt` | поломки, модули системы, версии ОС |
| `reviews.txt`, `press.txt`, `news.txt`, `events.txt` | тексты отзывов, слова изданий, новости, события |
| `countries.txt`, `cities.txt`, `map.txt`, `history.txt` | страны, города, карта, прошлые продажи |

После правки запусти тесты: они найдут битые строки.

## Собрать
Нужны JDK 21 и Android SDK 37.

```
export LC_ALL=C.UTF-8
./gradlew :simulation:test          # тесты симуляции
./gradlew :app:assembleDebug        # отладочная сборка
./gradlew :app:assembleRelease      # подписанная сборка
```

Для подписанной сборки рядом с проектом нужен файл `keystore.properties` (в git его нет): `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Без того же ключа новая версия не установится поверх старой.

## Устройство
- `simulation` — мир: рынок, поломки, обновления, события. Чистый Kotlin, часы передаются снаружи.
- `data` — сохранения.
- `app` — экраны, рисование телефонов, звук, уведомления.

Другие файлы: `SPEC.md` описание игры, `PROGRESS.md` состояние, `DECISIONS.md` решения, `DATA_SOURCES.md` источники.
