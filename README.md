# 🌹 Rose Schedule

Школьное расписание на главном экране: виджет для iOS и приложение с виджетом для Android. Профили Физмат и Соц-эко, время по Москве.

Обе версии берут расписание из одних и тех же файлов в этом репозитории, поэтому правка `RoseSchedule-data.json` обновляет и iPhone, и Android.

| | iOS | Android |
|---|---|---|
| Что это | Скрипт для [Scriptable](https://apps.apple.com/app/scriptable/id1405459188) | Нативное приложение (Kotlin, Material 3) |
| Установка | `RoseSchedule.js` в Scriptable | APK из [Releases](https://github.com/kait1x/rose-schedule/releases/latest) |
| Обновление кода | Само, по OTA через `manifest.json` | Из приложения, по кнопке «Обновить» |
| Требования | iOS 14+ | Android 8.0+ |

## 📱 iOS

1. Установи [Scriptable](https://apps.apple.com/app/scriptable/id1405459188).
2. Скопируй в него [`RoseSchedule.js`](RoseSchedule.js) и нажми «×» в правом верхнем углу Scriptable, чтобы сохранить скрипт. Затем запусти его один раз.
3. Добавь виджет Scriptable на экран и выбери в нём скрипт Rose Schedule.

Подробности про OTA-обновления в [README.txt](README.txt).

## 🤖 Android

1. Скачай `RoseSchedule-*.apk` из [последнего релиза](https://github.com/kait1x/rose-schedule/releases/latest) и открой его. Если Android спросит, разреши установку из этого источника.
2. Запусти Rose Schedule и выбери профиль.
3. Нажми «Добавить виджет» или добавь его через меню виджетов лаунчера.

Новые версии приложение предложит само. Сборка, выпуск релизов и остальное в [android/README.md](android/README.md).

## 🗂 Структура

```
├── RoseSchedule.js          iOS: загрузчик, ставится в Scriptable
├── RoseSchedule-core.js     iOS: код виджета, приходит по OTA
├── manifest.json            iOS: версия OTA
├── RoseSchedule-data.json   расписание Физмата (общее для iOS и Android)
├── soc-eco/                 то же для Соц-эко
├── android/                 Android-приложение
└── .github/workflows/       проверка и релизы Android
```

## ✏️ Как обновлять

- **Расписание:** правь `RoseSchedule-data.json` (или `soc-eco/RoseSchedule-data.json`). Обе платформы подхватят изменения при следующей синхронизации.
- **Код iOS:** сначала `RoseSchedule-core.js`, затем `version` в `manifest.json`. Папку `android/` это не затрагивает.
- **Android:** правки только внутри `android/`, затем тег `android-vX.Y.Z` — GitHub сам соберёт и выложит APK. iOS-виджет эту папку не читает.

> ⚠️ Формат `RoseSchedule-data.json` читают обе платформы. Если меняешь его структуру, а не просто данные, проверь и iOS, и Android.
