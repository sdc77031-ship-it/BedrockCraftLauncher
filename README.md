# BedrockCraft Launcher v2.0 — Multi-Version Android Launcher for Minecraft Bedrock Edition

Полноценный модульный Android-лаунчер для **Minecraft Bedrock Edition** (Kotlin, Jetpack Compose, NDK 28.2 C++ `libbcl_loader.so`, Apache-2.0 `:minecraft` JNI shim, WebRTC + Opus, Room, Retrofit, ARM64), построенный по принципу **LeviLauncher-Android**.

---

## Что реализовано в v2.0 (Мультиверсии и собственный механизм запуска)

1. **Импорт официальных APK без системной установки** (`:feature:versions`):
   - Поддержка `.apk`, `.apks`, `.xapk`, `.apkm`, `.zip` (base APK + split APKs).
   - Также поддерживается создание снимка (`Import Installed`) из уже установленного Minecraft Bedrock из Google Play.
   - Парсинг реального `AndroidManifest.xml` (`PackageManager.getPackageArchiveInfo()`), извлечение иконки, подсчёт размеров APK и данных.
   - Проверка **ELF64 / ARM64 / 16KB page alignment** бинарника `libminecraftpe.so` ([ElfHeaderParser.kt](core/model/src/main/kotlin/com/bedrockcraft/launcher/core/model/ElfHeaderParser.kt)).
   - Честная матрица совместимости (`1.21.0`, `1.21.50`, `1.21.80`, `1.21.130+`, `26.x / 1.26.70+`): неподдерживаемые версии (например, `< 1.21.0`, ARM32-only, неполные split-бандлы без `libminecraftpe.so`) отклоняются или помечаются с точной причиной.

2. **Полная изоляция экземпляров (Instances)**:
   Каждый импортированный экземпляр хранится в отдельной директории под `Android/media/<launcher_package>/minecraft/<instanceId>/` (без требования `MANAGE_EXTERNAL_STORAGE` на Android 11+):
   ```
   <instanceId>/
     apk/base.apk.bcl & splits/*.bcl    # read-only APK выбранной версии
     metadata/instance.json & icon.png  # профиль, версия, статус primary
     internal/                          # изолированный getFilesDir()
     external/games/com.mojang/         # изолированные миры, паки и options.txt
     data/databases/                    # изолированный getDataDir()
     cache/                             # изолированный getCacheDir()
     backups/worlds/                    # резервные копии миров (.mcworld)
   ```
   Извлечённые нативные библиотеки `.so` хранятся раздельно в `filesDir/minecraft_libs/<instanceId>/arm64/` с флагом `setReadOnly()` (требование Android 14+ W^X).

3. **Собственный хост запуска (`MinecraftHostActivity` + `libbcl_loader.so`)**:
   - Выделенный процесс `:minecraft` — переключение версий освобождает память предыдущей версии.
   - Переопределение `getAssets()` (кастомный `AssetManager` с `addAssetPath` для `base.apk` + splits), `getFilesDir()`, `getExternalFilesDir()`, `getDataDir()`, `getDatabasePath()`, `getCacheDir()`.
   - Нативный 16KB-выровненный загрузчик **`libbcl_loader.so`** ([bcl_loader.cpp](feature/versions/src/main/cpp/bcl_loader.cpp)), динамически загружающий граф библиотек выбранной версии (`libc++_shared.so`, `libfmod.so`, `libHttpClient.Android.so`, `libMediaDecoders_Android.so`, `libminecraftpe.so`) через `dlopen(..., RTLD_NOW | RTLD_GLOBAL)` и возвращающий реальную ошибку `dlerror()` в интерфейс при сбое.
   - Кнопка **PLAY** на главном экране запускает **именно выбранный (PRIMARY) экземпляр**, а не последнюю системную версию Minecraft.

4. **Вкладка `Versions`**:
   - Проверка лицензии Google Play (`PlayStoreValidator`: требуется легально установленный `com.mojang.minecraftpe` из `com.android.vending` — без обхода DRM).
   - Кнопки `Import APK`, `Import Installed`, `Play`, `Set Primary`, `Worlds & Backups` (`.mcworld` ZIP создание/восстановление/удаление), `Instance Profile` (имя, портретный запуск, голосовой оверлей, изолированный редактор `options.txt`), `Delete`.

5. **Voice Chat, Серверы, Аддоны, Социальная система**:
   - Полностью сохранены из v1.0: WebRTC + Opus (`stream-webrtc-android:1.3.10`), VAD/PTT, Foreground Service (`microphone`), опциональная плавающая панель поверх игры, комнаты/друзья/группы/ЛС, `voice-server/` (Node.js + WebSocket), `bedrock-bridge/` (Script API для настоящего Proximity Voice Chat), RakNet UDP пинг серверов, SAF-импорт аддонов.

---

## Честные технические ограничения (важно!)

- **Версии `>= 1.26.70` (`libMallocRedirect.so` / `libgxcore.so`)**: в `LiteLDev/LeviLauncher-Android` используется закрытый бинарный `libgxcore.so` (ссылающийся на `libdiscord_partner_sdk.so`). В этот открытый проект закрытые бинарники **не включены**; для версий `>= 1.26.70` лаунчер честно показывает предупреждение и выводит точную ошибку `dlopen`/`UnsatisfiedLinkError`, если не хватает хуков.
- **Лицензия Google Play**: как и в оригинальном LeviLauncher, запуск импортированных APK требует наличия легальной копии `com.mojang.minecraftpe` из Google Play.
- **Proximity Voice Chat**: требует установки `bedrock-bridge/voice-proximity-bridge-bp/` на Bedrock Dedicated Server (BDS); без моста голос работает в честном режиме *Group Mode*.
- **Обязательное тестирование на реальном ARM64-устройстве**: нативная загрузка `libminecraftpe.so` и работа `GameActivity` с вашим конкретным официальным APK должны проверяться на физическом смартфоне ARM64 (Android 9–16).

---

## Атрибуция и лицензии

Модуль совместимости `:minecraft` (`minecraft/`) адаптирован из открытого проекта **[LiteLDev/LeviLauncher-Android](https://github.com/LiteLDev/LeviLauncher-Android)** (Copyright © LeviMC and contributors) под лицензией **Apache License 2.0**. Полные тексты сохранены в [LICENSE-APACHE-2.0.txt](LICENSE-APACHE-2.0.txt) и [NOTICE](NOTICE).

---

## Сборка APK

### Требования
- JDK 17 или 21
- Android SDK (API 35, Build-Tools 35.0.0)
- **Android NDK `28.2.13676358`** и **CMake `3.22.1`** (для `libbcl_loader.so`)

### Команды
```bash
# Тесты версионного парсера, ELF64/16KB, RakNet, Opus и Proximity
./gradlew :core:model:test :core:network:testDebugUnitTest :feature:voice:testDebugUnitTest

# Сборка ARM64 Debug APK
./gradlew :app:assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

# Сборка Release APK (R8)
./gradlew :app:assembleRelease
```

### Установка
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
