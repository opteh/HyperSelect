# HyperSelect для HyperOS 1.0 и LSPosed 1.10.2

Форк [Yilink1/HyperSelect](https://github.com/Yilink1/HyperSelect), переведённый с libxposed API 102 на старый Xposed API и доработанный под меню «Поделиться» HyperOS 1.0. Vector не нужен.

**[Скачать APK (v1.4.0-legacy)](https://github.com/opteh/HyperSelect/releases/tag/v1.4.0-legacy)** · [описание оригинала](README.upstream.md)

## На чём проверено

| Параметр | Значение |
|---|---|
| Устройство | Redmi Note 14 Pro (24116RACCG, `obsidian`) |
| SoC | MediaTek MT6789, arm64-v8a |
| Android | 14 (SDK 34) |
| HyperOS | OS1.0.7.0.UOFMIXM |
| Патч безопасности | 2025-04-01 |
| Ядро | 5.10.209-android12-9-00019-g4ea09a298bb4-ab12292661 |
| Root | Magisk 29.0 (29000) |
| Фреймворк | zygisk-LSPosed 1.10.2 |

## Что проверено (22.12.2026)

- Сортировка меню выделения текста: работает.
- Сортировка меню «Поделиться» для файлов (`MiuiChooserActivity`): работает.
- Скрытие приложений в меню «Поделиться», «Открыть с помощью», плитки и остальные функции оригинала: отдельно не проверялись.
- Другие устройства и прошивки не проверялись.

## Своё меню (с v1.4.0, на устройстве ещё не проверено)

HyperSelect появляется в «Поделиться» и «Открыть с помощью», а хук ставит его первым. Внутри — отдельные списки по типам файлов и, по желанию, по расширениям. Долгое нажатие: «Наверх», «Выше», «Ниже», «Скрыть». «Показать все» выводит скрытые и остальные приложения.

## Установка

1. Если стоит другая сборка HyperSelect, экспортируй настройки и удали её (подпись отличается).
2. Установи APK.
3. В LSPosed включи модуль и отметь «Системный фреймворк» (`system`), «IntentResolver» (`com.android.intentresolver`) и «Система Android» (`android`). Последний пункт виден при показе системных приложений.
4. Перезагрузи телефон и настрой порядок в HyperSelect.

Если телефон уйдёт в бутлуп, при загрузке зажми «громкость вниз»: Magisk отключит модули.

## Что изменено

- `Compat.kt`: прослойка, повторяющая нужную часть libxposed поверх `XposedBridge`.
- `LegacyEntry.kt`: точка входа для LSPosed; метаданные модуля переписаны под старый формат.
- `MainHook.kt`: хуки списка добавлены для `com.android.internal.app.*`.

## Особенности HyperOS 1.0

- `cmd package resolve-activity` показывает `com.android.intentresolver`, но меню файлов на деле открывает `android/com.android.internal.app.MiuiChooserActivity`.
- Это меню работает в процессе `android:ui`. LSPosed передаёт для него `packageName=system`, поэтому процесс определяется по `/proc/self/cmdline`.
- Строки `Failed to hook ...` для классов других версий HyperOS в логе ожидаемы.

## Диагностика

```sh
grep -rhE 'HyperSelect: (entry|loaded|apply|Failed)' /data/adb/lspd/log/ | tail -30
```

`loaded in android:ui` означает, что модуль попал в процесс меню; `apply [...] rules=true` означает, что правила применяются.

## Сборка

GitHub Actions (`.github/workflows/build.yml`): тег `v*` собирает APK и создаёт релиз. Ключ подписи, если не задан в секретах, каждый раз новый.

## Лицензия

GPL-3.0, как у оригинала. Автор оригинального модуля: [Yilink1](https://github.com/Yilink1).
