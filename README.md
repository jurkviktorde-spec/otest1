# Симулятор производителя смартфонов

Офлайн-игра для Android: руководишь реальным брендом или своим, выпускаешь телефоны, обновления и следишь за каждым проданным устройством. Kotlin, Jetpack Compose, только 2D.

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
