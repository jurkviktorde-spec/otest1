# Ход работы

Описание игры: `SPEC.md` (копия `smartphone-simulator-prompt.md`). Решения: `DECISIONS.md`. Источники данных: `DATA_SOURCES.md`. Ключ подписи: вне git, в файлах проекта `signing/`.

| Блок | Состояние |
|---|---|
| Данные, тексты, симуляция, сохранения | готово |
| Дизайн, рисование телефонов, экраны, живой телефон | готово |
| Уведомления, звук, вибрация | готово |
| Баланс | готово, проверен ботами и прогоном 20 миров по 10 лет |
| Подписанный APK 1.0 | готово |

## Проверки
| Команда | Что проверяет |
|---|---|
| `:simulation:test --tests '*SimTests*'` | суммы, доли, поломки, обновления, отключения, цели (30 секунд) |
| `:simulation:test --tests '*Long*'` | 20 миров по 10 лет (около 15 минут) |
| `:simulation:test --tests '*Strategy*'` | четыре тактики по году |
| `:simulation:test --tests '*SaveV1*'` | сохранение версии 1.0 открывается |
| `:data:testDebugUnitTest` | запись на диск, запасная копия, сброс |
| `:app:testDebugUnitTest --tests '*ScreensTest*'` | каждый экран и приложение открывается |
| `:app:testDebugUnitTest --tests '*Buttons*'` | каждая кнопка на каждом экране |
| `:app:testDebugUnitTest --tests '*SystemTest*'` | уведомления, сброс, звук, калькулятор |

Собирать с `LC_ALL=C.UTF-8`: у тестов русские имена. Снимки экранов: файл `app/build/shots.txt` со строками `dir=…`, `dark=0/1`, `scroll=n`, `only=…`, потом `ScreensTest`.

## Следующая версия
Увеличить `versionCode` и `versionName` в `app/build.gradle.kts`, собрать тем же ключом, положить в `release/SmartphoneSimulator.apk` и отправить: ссылка из README всегда отдаёт свежую версию. Если меняется формат сохранения: шаг переноса в `SaveCodec.steps`, новый образец рядом с `save-v1.bin`, старый не удалять.
