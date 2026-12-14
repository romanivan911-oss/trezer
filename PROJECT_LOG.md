# Полный технический журнал проекта «Оберег» (Aegis Vault)

**Статус на момент фиксации:** Все **13 модулей** переведены на Android Gradle Plugin `8.7.3` + Kotlin `2.0.21` + Jetpack Compose, все юнит-тесты JUnit 5 зелёные (`321 actionable tasks`), собран и проверен `app-debug.apk` через архитектурный линтер `scripts/check.sh` (`aapt dump permissions`).

## 1. Архитектура и модель безопасности

- **Оффлайн-принцип:** В `AndroidManifest.xml` отсутствуют `INTERNET` и `ACCESS_NETWORK_STATE`; разрешены строго 2 права (`RECORD_AUDIO` и `CAMERA`).
- **Формат контейнера (`8192 Б` заголовок + чанки по `65536 Б`):**
  - `MAGIC = "AEGS"`, `VERSION = 2`, бакеты `16 / 64 / 256 МиБ`.
  - **4 слота ключей (`128..640`, по `128 Б`)**: Argon2id (`m >= 65536 КиБ`, `t >= 3`, `p >= 1`) + XChaCha20-Poly1305 (`AAD = 51 Б`). Слот может оборачивать `DEK` или 32-байтный `WipeMarker` (дуресс-слот, внешне неотличимый от обычного).
  - **Два суперблока (`SB_A` на `1024..1536`, `SB_B` на `1536..2048`)** с монотонным счётчиком `seq` и `SHA-256` индекса.
  - **Copy-on-Write (COW) коммит** и затирание освобождённых чанков криптошумом (`Garbage.fillFreeChunk`) до переключения активного суперблока.
  - **Анти-откат (`LastSeq`)**: сравнение `seq` с внешним монотонным хранилищем и плашка `stale` без блокировки чтения.
  - **Аварийное стирание (`VaultWiper`)**: флаг `WIPED` + перезапись слотов случайными байтами -> `fsync` -> перезапись всех чанков под одноразовым ключом с прогрессом -> `fsync` -> удаление файла.
- **Память и UI-изоляция:**
  - Секреты (фразы, PIN, ключи) хранятся в `CharArray` / `ByteArray` и затираются через `.fill(0)`.
  - Ввод фраз и PIN выполняется исключительно через изолированную Compose-клавиатуру `VaultKeyboard` и `ScreenPinLockOverlay` (3 слоя раскладки, долгий тап `е->ё` / `ь->ъ`, автодополнение, перемешивание цифр PIN), системный IME отключён (`stateAlwaysHidden`), установлено `FLAG_SECURE`.
  - Двухуровневая блокировка (`LockController`): 15 с простоя -> экранный PIN-замок (DEK в памяти); 5 мин на переднем плане или уход в фон (`onStop`) -> криптоблокировка с обнулением DEK, очисткой BM25-индекса в RAM и убийством процесса `:llm`.
  - Оффлайн-модель Gemma 4 вынесена в отдельный процесс `android:process=":llm"` (`exported="false"`), аудио передаётся через `SharedMemory` с авто-стопом на 30 секундах и обнулением.

## 2. Карта всех 13 модулей и файлов репозитория

### Модуль `core-crypto`
_Чистое криптоядро (JVM): KDF-интерфейс `Argon2`, `Aead` (`AesGcm`), `Digest` (`Sha256Digest`, HKDF, HMAC), `Nonce`, `RandomSource` (`Csprng`, `FixedRandom`), `Argon2Params`, `WordlistValidator` + генератор 7-словной мнемоники `Mnemonic`._

- `core-crypto/build.gradle.kts`
- `core-crypto/src/main/kotlin/app/aegis/vault/Aead.kt`
- `core-crypto/src/main/kotlin/app/aegis/vault/Digest.kt`
- `core-crypto/src/main/kotlin/app/aegis/vault/Kdf.kt`
- `core-crypto/src/main/kotlin/app/aegis/vault/Mnemonic.kt`
- `core-crypto/src/main/kotlin/app/aegis/vault/Params.kt`
- `core-crypto/src/main/kotlin/app/aegis/vault/RandomSource.kt`
- `core-crypto/src/test/kotlin/app/aegis/vault/AeadTest.kt`
- `core-crypto/src/test/kotlin/app/aegis/vault/KekTest.kt`
- `core-crypto/src/test/kotlin/app/aegis/vault/MnemonicTest.kt`

### Модуль `core-vault`
_Формат контейнера и транзакции (JVM): `Constants`, `Header`, `Superblock`, `Index` (`IndexCodec`), `Allocator`, `Garbage`, `Vault` (`open`, `commit`, `create`), `VaultInitializer`, `WipeMarker`, `Wipe` (`VaultWiper`), плюс полный набор crash/tamper/wipe тестов._

- `core-vault/build.gradle.kts`
- `core-vault/src/main/kotlin/app/aegis/vault/Allocator.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/ChunkIO.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Constants.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Garbage.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Header.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Index.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/KeySlot.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Nonce.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Superblock.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Vault.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/VaultInitializer.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/Wipe.kt`
- `core-vault/src/main/kotlin/app/aegis/vault/WipeMarker.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/AllocatorTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/CrashTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/GoldenHeaderTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/GrowTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/SuperblockIndexTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/TamperTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/UnlockTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/VaultInitializerTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/WipeCrashTest.kt`
- `core-vault/src/test/kotlin/app/aegis/vault/WipeTest.kt`

### Модуль `core-files`
_Модель документов и валидация (JVM): `FileDoc`, `Format` (`TXT`, `MD`), `NameRules` (защита от path traversal и спецсимволов), строгий декодер `Utf8`._

- `core-files/build.gradle.kts`
- `core-files/src/main/kotlin/app/aegis/vault/FileDoc.kt`
- `core-files/src/main/kotlin/app/aegis/vault/NameRules.kt`
- `core-files/src/main/kotlin/app/aegis/vault/Utf8.kt`
- `core-files/src/test/kotlin/app/aegis/vault/NameRulesTest.kt`

### Модуль `core-search`
_Поиск в оперативной памяти без записи на диск (JVM): морфологический стеммер `RuStemmer` и ранжирование `Bm25Index` с полным сбросом `clear()` при блокировке._

- `core-search/build.gradle.kts`
- `core-search/src/main/kotlin/app/aegis/vault/Bm25.kt`
- `core-search/src/main/kotlin/app/aegis/vault/RuStemmer.kt`
- `core-search/src/test/kotlin/app/aegis/vault/Bm25Test.kt`

### Модуль `platform-vault`
_Платформенная криптография и I/O (Android Library): `Argon2id` (BouncyCastle), `XChaCha20Poly1305` (HChaCha20 + ChaCha20-Poly1305), `FileChannelIO` с `fsync`, `AtomicRename`, `Crc32`._

- `platform-vault/build.gradle.kts`
- `platform-vault/src/main/kotlin/app/aegis/vault/Argon2id.kt`
- `platform-vault/src/main/kotlin/app/aegis/vault/AtomicRename.kt`
- `platform-vault/src/main/kotlin/app/aegis/vault/Crc32.kt`
- `platform-vault/src/main/kotlin/app/aegis/vault/FileChannelIO.kt`
- `platform-vault/src/main/kotlin/app/aegis/vault/XChaCha20Poly1305.kt`
- `platform-vault/src/test/kotlin/app/aegis/vault/PlatformVaultTest.kt`

### Модуль `platform-keyboard`
_Изолированная клавиатура (Android Library + Compose): `Key`, `KeyboardLayer`, `Layouts` (3 слоя + долгий тап `ё`/`ъ` + `shuffledDigits`), `Suggestions`, `SecureKeyBuffer`, `VaultKeyboard`, `SecurePhraseBox`._

- `platform-keyboard/build.gradle.kts`
- `platform-keyboard/src/main/kotlin/app/aegis/vault/Key.kt`
- `platform-keyboard/src/main/kotlin/app/aegis/vault/Layouts.kt`
- `platform-keyboard/src/main/kotlin/app/aegis/vault/Suggestions.kt`
- `platform-keyboard/src/main/kotlin/app/aegis/vault/TextEdits.kt`
- `platform-keyboard/src/main/kotlin/app/aegis/vault/VaultKeyboard.kt`
- `platform-keyboard/src/test/kotlin/app/aegis/vault/KeyboardSecurityTest.kt`

### Модуль `platform-audio`
_Голосовой ввод PTT (Android Library): `PttAudioBuffer` (16 кГц моно, лимит 30 с / 960 000 байт, авто-стоп, затирание в фоне) и `SharedMemoryPcmHolder`._

- `platform-audio/build.gradle.kts`
- `platform-audio/src/main/kotlin/app/aegis/vault/audio/PttRecorder.kt`
- `platform-audio/src/test/kotlin/app/aegis/vault/audio/AudioZeroingTest.kt`

### Модуль `platform-llm`
_Изолированный процесс `:llm` (Android Library): `GemmaService` (`exported="false"`, `android:process=":llm"`), `MemoryBudgetGuard` (размер модели + 400 МБ), `GemmaModelStore` (оффлайн-импорт файла без сети)._

- `platform-llm/build.gradle.kts`
- `platform-llm/src/main/AndroidManifest.xml`
- `platform-llm/src/main/kotlin/app/aegis/vault/llm/GemmaService.kt`
- `platform-llm/src/test/kotlin/app/aegis/vault/llm/GemmaIsolationTest.kt`

### Модуль `feature-onboarding`
_Сценарий первого запуска (Android Library + Compose): `OnboardingStateMachine` (`Welcome` -> пословный показ 7 слов -> проверка 3 слов -> второй слот -> создание контейнера), `OnboardingBack`, `OnboardingScreen`._

- `feature-onboarding/build.gradle.kts`
- `feature-onboarding/src/main/kotlin/app/aegis/vault/OnboardingBack.kt`
- `feature-onboarding/src/main/kotlin/app/aegis/vault/OnboardingScreen.kt`
- `feature-onboarding/src/test/kotlin/app/aegis/vault/OnboardingFlowTest.kt`

### Модуль `feature-unlock`
_Разблокировка и защита (Android Library + Compose): `QrCardCodec` (формат `AEGS1:` + CRC32), `MnemonicNormalizer`, `UnlockCoordinator`, `UnlockScreen` (включая прогресс дуресс-стирания) и `ScreenPinLockOverlay`._

- `feature-unlock/build.gradle.kts`
- `feature-unlock/src/main/kotlin/app/aegis/vault/MnemonicCreate.kt`
- `feature-unlock/src/main/kotlin/app/aegis/vault/QrCard.kt`
- `feature-unlock/src/main/kotlin/app/aegis/vault/UnlockScreen.kt`
- `feature-unlock/src/test/kotlin/app/aegis/vault/UnlockFeatureTest.kt`

### Модуль `feature-files`
_Управление документами и поиск (Android Library + Compose): `FilesCoordinator`, `RenameValidator`, `SearchCoordinator` (мост к `Bm25Index`) и `FilesScreen`._

- `feature-files/build.gradle.kts`
- `feature-files/src/main/kotlin/app/aegis/vault/FilesScreen.kt`
- `feature-files/src/main/kotlin/app/aegis/vault/Rename.kt`
- `feature-files/src/main/kotlin/app/aegis/vault/SearchCoordinator.kt`
- `feature-files/src/test/kotlin/app/aegis/vault/FilesFeatureTest.kt`
- `feature-files/src/test/kotlin/app/aegis/vault/SearchFeatureTest.kt`

### Модуль `feature-editor`
_Редактор документов (Android Library + Compose): `EditorCoordinator`, `MarkdownBlocks` (4 блочных стиля), `EditorScreen` (явное сохранение, защита от выхода с несохранёнными правками, кнопка удержания PTT)._

- `feature-editor/build.gradle.kts`
- `feature-editor/src/main/kotlin/app/aegis/vault/Autosave.kt`
- `feature-editor/src/main/kotlin/app/aegis/vault/EditorCoordinator.kt`
- `feature-editor/src/main/kotlin/app/aegis/vault/EditorScreen.kt`
- `feature-editor/src/test/kotlin/app/aegis/vault/EditorFeatureTest.kt`

### Модуль `app`
_Точка входа и сквозная оркестрация (Android Application + Compose): `MainActivity`, `LlmIpcClient`, `StartRouteResolver`, `LockController`, `LastSeq`, `AndroidManifest.xml`, `data_extraction_rules.xml`._

- `app/build.gradle.kts`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/kotlin/app/aegis/vault/LastSeq.kt`
- `app/src/main/kotlin/app/aegis/vault/LlmIpcClient.kt`
- `app/src/main/kotlin/app/aegis/vault/LockController.kt`
- `app/src/main/kotlin/app/aegis/vault/MainActivity.kt`
- `app/src/main/kotlin/app/aegis/vault/nav/StartRoute.kt`
- `app/src/main/res/xml/data_extraction_rules.xml`
- `app/src/test/kotlin/app/aegis/vault/LockControllerTest.kt`
- `app/src/test/kotlin/app/aegis/vault/nav/StartRouteTest.kt`

### Модуль `scripts`
_Автоматический архитектурный контроль: `scripts/check.sh` (запрет `INTERNET`, ровно 2 разрешения в манифесте и APK через `aapt`, запрет `android.*` в `core-*`, запрет биометрии/Keystore, запрет `String` для секретов и тестовых стабов в `src/main`, сверка констант со шпаргалкой)._

- `scripts/check.sh`

### Модуль `root`
_Конфигурация сборки Gradle (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`) и проектные спецификации (`01_АРХИТЕКТУРА.md`, `02_ПЛАН_ЗАДАЧ.md`, `03_ШПАРГАЛКА.md`, `PROJECT_LOG.md`)._

- `.aider.conf.yml`
- `.aiderignore`
- `.gitignore`
- `01_РљРђР РўРђ_РџР РћР•РљРўРђ.md`
- `02_РџР›РђРќ_Р—РђР”РђР§.md`
- `03_РЁ.md`
- `03_РЁРџРђР Р“РђР›РљРђ.md`
- `PROJECT_MAP.md`
- `TASK.md`
- `TamperTest.kt`
- `build.gradle.kts`
- `gradle.properties`
- `gradlew`
- `gradlew.bat`
- `night_worker.py`
- `settings.gradle.kts`

## 3. История коммитов Git

```text
2f39202 feat(audio-llm): wire PTT hold-to-dictate in EditorScreen with SharedMemory and :llm IPC
f31ddd4 feat(platform-audio): implement PttAudioBuffer, SharedMemoryPcmHolder and AudioZeroingTest
c143e69 feat(platform-llm): add isolated :llm GemmaService with MemoryBudgetGuard and offline model store
887c040 feat(core-vault): implement VaultInitializer and wire full onboarding container creation
637a30c feat(ui): implement Compose FilesScreen, EditorScreen and full user flow in MainActivity
6db1d01 feat(feature-unlock): implement Compose UnlockScreen, ScreenPinLockOverlay and wire LockController
ba2f8f3 feat(feature-onboarding): implement Compose OnboardingScreen and connect to MainActivity
83d4f8c feat(platform-keyboard): implement Compose VaultKeyboard, SecurePhraseBox and 3-layer layouts
56d33d8 build(android): configure AGP 8.7.3 + Compose and build verified app-debug.apk
3eb890f feat(core-crypto): implement WordlistValidator, 7-word Mnemonic generator and tests
1b53338 chore(lint): enforce test-stub ban in src/main and sync Constants with docs
f4a941c test(core-vault): add WipeCrashTest covering power loss and captured image
66f90c7 feat(core-vault): implement WipeMarker, VaultWiper and Duress/Wiped open states
92e4fad feat(feature-files): connect Bm25Index via SearchCoordinator with lock wipe
e401d96 feat(core-search): implement in-memory Bm25Index with RuStemmer and clear()
a0b2275 feat(feature-editor): implement EditorCoordinator, MarkdownBlocks and tests
44e21da feat(feature-files): implement FilesCoordinator, RenameValidator and strict Utf8 check
f5acb76 feat(feature-unlock): implement QrCardCodec, MnemonicNormalizer and UnlockCoordinator
bebaa92 feat(feature-onboarding): implement OnboardingStateMachine and BackAction flow
12e9096 feat(app): implement LockController with 15s screen lock, 5m TTL and pid guard
f1491a1 feat(app): implement StartRouteResolver with header CRC validation and tests
5918876 test(core-vault): add CrashTest verifying atomic COW commit under power loss
1ab4de1 test(core-vault): fix slot AAD offset in TamperTest and align GoldenHeaderTest
537bc80 feat(core-vault): integrate Superblock, IndexCodec and Allocator in Vault
ab9dfff feat(core-vault): implement Allocator with Garbage wipe on free and unit tests
1a7e8a9 test(core-vault): add SuperblockIndexTest for A/B selection, CRC32 and IndexCodec round-trip
a138cdc feat(core-vault): implement Superblock and Index serialization (Stage 7)
e30f125 test(core-vault): pass GoldenHeaderTest and freeze header layout
a93c39e docs: СЃРёРЅС…СЂРѕРЅРёР·Р°С†РёСЏ РїР»Р°РЅР° СЃ С„Р°РєС‚РёС‡РµСЃРєРёРј СЃРѕСЃС‚РѕСЏРЅРёРµРј СЏРґСЂР°
fbb8e6d feat(app): wire all 11 modules, add LastSeq and pass full test & security suite
```

## 4. Команды проверки и сборки

- **Запуск всех JVM и Android unit-тестов + сборка Debug APK:**
  `gradlew.bat testDebugUnitTest assembleDebug --console=plain`
- **Архитектурный аудит исходников и собранного APK:**
  `bash scripts/check.sh app/build/outputs/apk/debug/app-debug.apk`

## 5. Что осталось сделать перед финальным релизом (Этап 18)

1. Настроить релизную сборку в `app/build.gradle.kts` (`isMinifyEnabled = true`, `isShrinkResources = true`, правила `proguard-rules.pro` для BouncyCastle и Compose) и проверить `app-release.apk` через `scripts/check.sh`.
2. Подключить внешний проверенный словарь `wordlist_ru.txt` на **7 776** русских существительных через `WordlistValidator.validate(..., expectedCount = 7776)`.
3. Подключить нативный JNI-движок Gemma 4 внутри `GemmaService` (в изолированном процессе `:llm`) и добавить экран импорта локального файла модели в настройках.
4. Вынести настройку и смену сессионного 6-значного PIN-кода и резервных/дуресс-слотов (`Slot 1`, `Slot 2`) в UI параметров контейнера.
