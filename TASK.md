## оработка ядра и проверок

un .*(password|pass|mnemonic|pin).*: String), — совпадение валит сборку.
- [x] Шаг 10:  файле core-crypto/.../Params.kt объявить data class Argon2Params(val mKib: Int, val t: Int, val p: Int); в init требовать mKib >= 65536, 	 >= 3, p >= 1, иначе IllegalArgumentException.
al DEFAULT = Argon2Params(65_536, 3, 4) и 
al SCREEN_LOCK = Argon2Params(8_192, 1, 1) — второй только для замка экрана, не для контейнера.
- [x] Шаг 12:  файле core-crypto/.../Kdf.kt объявить интерфейс Argon2 { fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray }; String в сигнатуре не допускается.
un kek(pass: CharArray, salt: ByteArray, params: Argon2Params, kdf: Argon2, hkdf: Hkdf): ByteArray — цепочка HKDF-SHA256(Argon2id(pass, salt), salt = saltGlobal, info = "vault-kek-v1", len = 32).
erify; подмена одного байта шифротекста ломает 
erify; openOrNull на чужом ключе возвращает 
ull, а не исключение.
extBucketFor(bytes: Long): Int.
lags(u8), 
eserved(u16), salt(32), m(u32), 	(u32), p(u32), 
once(24), ct(32), 	ag(16), добивка до 128.
ileCount(u32), itmapHash(32), 
eserved, crc32 в 508..512.
ree(i), snapshot(), 
reeCount; lloc выбирает случайный свободный индекс из списка через RandomSource, не первый.
ileCount, на файл 
ameLen(u16), 
ame(utf8), 
ormat(u8: 1=TXT, 2=MD), size(u64), chunkCount(u32), список chunkId varint, createdAt(u64), updatedAt(u64), sha256(32); затем битовая карта 	otalChunks/8 байт.
once(base: ByteArray, counter: Long): копия ase, счётчик записывается в последние 8 байт как big-endian XOR.
illFreeChunk(index): зашифровать случайный блок того же размера тем же ключом с тем же AAD.

# План задач — «Оберег» (зашифрованный контейнер)

Граница: ядро — `core-crypto`, `core-vault`, `core-files`, `core-search` (чистый Kotlin, JVM-тесты, без Android). Платформа — `platform-vault`, `platform-llm`, `platform-audio`, `platform-keyboard`, `platform-ui`. Экраны — `feature-*`. Подробности архитектуры и правила — в `01_КАРТА_ПРОЕКТА.md`, краткая суть — в `03_ШПАРГАЛКА.md`.

Порядок работ задан так, чтобы каждый этап проверялся до перехода к следующему, и чтобы этапы 1–5 не зависели ни от модели, ни от голоса, ни от клавиатуры.

## Этап 0. Подготовка

- [ ] Шаг 1: **РУЧНАЯ РАБОТА, до кода.** Составить `wordlist_ru.txt`: 7 776 русских существительных, 4–9 букв, нижний регистр, без диакритики, без дефисов и пробелов, каждое однозначно определяется первыми 4 буквами и не совпадает с другим по этому префиксу. Агент список не сочиняет: от него только форматирование и проверка.
- [ ]Шаг 8: В `scripts/check.sh` добавить grep по `core-crypto` и `core-vault` на `String` в сигнатурах функций, принимающих секрет (регэксп `fun .*(password|pass|mnemonic|pin).*: String`), — совпадение валит сборку.
- [ ]Шаг 9: Переименовать `DnevnikKeyboard` → `VaultKeyboard` и убрать слово «дневник» из имён, комментариев и строк; приложение называется контейнером, ложного ожидания создавать не нужно.

## Этап 1. core-crypto

- [ ]Шаг 10: В файле `core-crypto/.../Params.kt` объявить `data class Argon2Params(val mKib: Int, val t: Int, val p: Int)`; в `init` требовать `mKib >= 65536`, `t >= 3`, `p >= 1`, иначе `IllegalArgumentException`.
- [ ]Шаг 11: В файле `core-crypto/.../Params.kt` объявить `val DEFAULT = Argon2Params(65_536, 3, 4)` и `val SCREEN_LOCK = Argon2Params(8_192, 1, 1)` — второй только для замка экрана, не для контейнера.
- [ ]Шаг 12: В файле `core-crypto/.../Kdf.kt` объявить интерфейс `Argon2 { fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray }`; `String` в сигнатуре не допускается.
- [x] Шаг 13:  файле `core-crypto/.../Kdf.kt` объявить `fun kek(pass: CharArray, salt: ByteArray, saltGlobal: ByteArray, params: Argon2Params, kdf: Argon2): ByteArray` — цепочка `HKDF-SHA256(Argon2id(pass, salt), salt = saltGlobal, info = "vault-kek-v1", len = 32)` с затиранием промежуточного ключа `out.fill(0)`.
- [ ]Шаг 14: В файле `core-crypto/.../Kdf.kt` затирать выход `Argon2id` в `HKDF` сразу после использования: `out.fill(0)`.
- [ ]Шаг 15: В файле `core-crypto/.../Digest.kt` реализовать `sha256`, `hkdfSha256(ikm, salt, info, len)`, `hmacSha256`.
- [ ]Шаг 16: В файле `core-crypto/.../Aead.kt` объявить интерфейс `Aead { fun seal(key, nonce, plain, aad): ByteArray; fun verify(key, nonce, cipher, aad): Boolean; fun openOrNull(...): ByteArray? }`.
- [ ]Шаг 17: В файле `core-crypto/.../RandomSource.kt` объявить `interface RandomSource { fun bytes(n: Int): ByteArray }` и реализацию `Csprng`; в тестах — `FixedRandom(seed)`.

## Этап 2. core-vault — формат

- [x] Шаг 20: В файле `core-vault/.../Constants.kt` объявить `MAGIC = "AEGS"`, `VERSION = 2`, `CHUNK = 65_536`, `HEADER = 8_192`, `SLOT_COUNT = 4`, `SLOT_SIZE = 128`, `SB_SIZE = 512`, `SB_A_AT = 1024`, `SB_B_AT = 1536`, `CRC_AT = 8188`.
- [x] Шаг 21: В файле `core-vault/.../Constants.kt` объявить бакеты `BUCKETS_MIB = listOf(16, 64, 256)` и функцию `nextBucketFor(bytes: Long): Int`.
- [x] Шаг 22: В файле `core-vault/.../Header.kt` реализовать запись заголовка по смещениям: `0 magic(4)`, `4 version(u16)`, `6 flags(u16)`, `8 chunkSize(u32)`, `12 slotCount(u32)`, `16 bucketMiB(u32)`, `20 reserved(u32)`, `24 geomHash(32)`, `56 saltGlobal(32)`, `88 baseNonce(24)`, `112 argon2.m(u32)`, `116 argon2.t(u32)`, `120 argon2.p(u32)`, `124 reserved(u32)`, `128..640` — слоты, `8188 crc32`.
- [x] Шаг 23: В файле `core-vault/.../Header.kt` реализовать `geomHash = sha256(header[0..24) ‖ header[88..128))` — без `bucketMiB`, без слотов, без суперблоков, без CRC.
- [x] Шаг 24: В файле `core-vault/.../Header.kt` реализовать `crc32` по `header[0..8188)`; при несовпадении `open` возвращает `Corrupt`, а не бросает.
- [x] Шаг 25: В файле `core-vault/.../Header.kt` добавить тест: изменение `bucketMiB` не меняет `geomHash`; изменение `saltGlobal` меняет; изменение слота не меняет; изменение `baseNonce` меняет.
- [x] Шаг 26: В файле `core-vault/.../Header.kt` зарезервировать `screenLockSalt(32)` по смещению 2048 и `screenLockHash(32)` по 2080; оба входят в CRC заголовка, но **не** в `geomHash`.
- [x] Шаг 27: В файле `core-vault/.../Header.kt` добавить тест: смена кода экрана переписывает только `2048..2112` и CRC, `geomHash` не меняется, чанки не перешифровываются.
- [x] Шаг 28: В файле `core-vault/.../KeySlot.kt` реализовать раскладку слота: `method(u8)`, `flags(u8)`, `reserved(u16)`, `salt(32)`, `m(u32)`, `t(u32)`, `p(u32)`, `nonce(24)`, `ct(32)`, `tag(16)`, добивка до 128.
- [x] Шаг 29: В файле `core-vault/.../KeySlot.kt` реализовать `wrapAad(index) = magic ‖ version ‖ index(u8) ‖ m ‖ t ‖ p ‖ geomHash`; AAD не должен включать CRC заголовка (иначе циклическая зависимость).
- [x] Шаг 30: В файле `core-vault/.../KeySlot.kt` реализовать `tryUnwrap(kek): ByteArray?` — `null` при провале тега, без исключений и без логов.
- [x] Шаг 31: В файле `core-vault/.../Superblock.kt` реализовать раскладку: `seq(u64)`, `indexAt(u64)`, `indexLen(u32)`, `fileCount(u32)`, `bitmapHash(32)`, `reserved`, `crc32` в `508..512`.
- [x] Шаг 33: В файле `core-vault/.../Superblock.kt` реализовать `pickValid(a, b)`: валидными считаются оба CRC-корректных, выбирается больший `seq`; при одном валидном — он; при нуле — `Corrupt`.
- [x] Шаг 34: В файле `core-vault/.../Allocator.kt` реализовать битовую карту: `alloc()`, `free(i)`, `snapshot()`, `freeCount`; `alloc` выбирает **случайный** свободный индекс из списка через `RandomSource`, не первый.
- [x] Шаг 35: В файле `core-vault/.../Allocator.kt` добавить тест: 1 000 выделений не дают монотонно возрастающей последовательности индексов (проверка, что аллокатор не последовательный).
- [x] Шаг 36: В файле `core-vault/.../Allocator.kt` реализовать `alloc(): AllocResult` — `Free(index)` или `OutOfSpace`; при `freeCount == 0` исключение не бросается, цикл не крутится, вызов не повторяется.
- [x] Шаг 37: В файле `core-vault/.../Allocator.kt` добавить тест: заполнить карту полностью, проверить, что следующий `alloc` даёт `OutOfSpace`, а не зависание и не выход за границы.
- [x] Шаг 38: В файле `core-vault/.../Index.kt` реализовать кодирование: varint `fileCount`, на файл `nameLen(u16)`, `name(utf8)`, `format(u8: 1=TXT, 2=MD)`, `size(u64)`, `chunkCount(u32)`, список `chunkId` varint, `createdAt(u64)`, `updatedAt(u64)`, `sha256(32)`; затем битовая карта `totalChunks/8` байт.
- [x] Шаг 39: В файле `core-vault/.../Index.kt` зафиксировать размеры карты: 16 МиБ → 256 чанков (32 байта), 64 МиБ → 1 024 (128 байт), 256 МиБ → 4 096 (512 байт); добавить тест кодирования и декодирования карты на всех трёх размерах.
- [x] Шаг 40: В файле `core-vault/.../Index.kt` реализовать декодирование с отказом при выходе за границы; битый индекс — `Corrupt`, а не падение.

## Этап 3. core-vault — операции

- [x] Шаг 41: В файле `core-vault/.../ChunkIO.kt` объявить `interface ChunkIO { fun readChunk(i: Int): ByteArray; fun writeChunk(i: Int, b: ByteArray); fun fsync(); fun size(): Long }`.
- [x] Шаг 43: В файле `core-vault/.../Nonce.kt` реализовать `chunkAad(geomHash, index) = geomHash ‖ index(u64)`.
- [x] Шаг 45: В файле `core-vault/.../Vault.kt` при `create` перезаписывать `saltGlobal` и `baseNonce` случайными при каждом создании; повторное использование запрещено.
- [x] Шаг 52: В файле `core-vault/.../Vault.kt` запретить перестановку шагов ③/⑤/⑦: вынести их в один приватный метод `fixate()` с комментарием, что порядок обязателен.
- [x] Шаг 55: В файле `core-vault/.../Vault.kt` реализовать `grow(newBucketMiB)`: новый файл, перенос чанков **как есть** (без расшифровки), новый заголовок с тем же `geomHash`, `fsync`, `atomicRename`; только вверх, вниз запрещено.
- [x] Шаг 56: В файле `core-vault/.../Garbage.kt` реализовать `fillFreeChunk(index)`: зашифровать случайный блок того же размера тем же ключом с тем же AAD — чтобы чанк не отличался от данных ни размером, ни тегом.
- [x] Шаг 57: В файле `core-vault/.../Garbage.kt` добавить тест: после удаления файла его бывшие чанки проходят `verify` так же, как чанки с данными (то есть неотличимы).

## Этап 4. Тесты ядра (до любого UI)

- [x] Шаг 58: В файле `core-vault/src/test/.../UnlockTest.kt` проверить: верная фраза открывает; неверная даёт `NoLayer`; код слота 1 не открывает слот 2; пустая фраза даёт `NoLayer` без исключения.
- [x] Шаг 59: В файле `core-vault/src/test/.../UnlockTimingTest.kt` проверить: время `open` при несуществующем слоте отличается от времени при существующем менее чем на 15% на 100 прогонах (тест помечен как `@Tag("slow")`).
- [x] Шаг 60: В файле `core-vault/src/test/.../TamperTest.kt` проверить: перестановка двух чанков ломает `verify` (AAD содержит индекс); обрезка файла на один чанк ломает чтение; подмена `argon2.m` в заголовке ломает открытие слота.
- [x] Шаг 61: В файле `core-vault/src/test/.../CrashTest.kt` ввести `FailingIO`, падающий на вызове `N`; прогнать для каждого `N` от 1 до числа операций в `commit` и проверить, что после переоткрытия данные либо старые, либо новые, но никогда не битые.
- [x] Шаг 62: В файле `core-vault/src/test/.../CrashTest.kt` отдельно проверить обрыв **внутри** записи суперблока: порченный CRC не должен выбираться, берётся вторая копия.
- [x] Шаг 63: В файле `core-vault/src/test/.../PaddingTest.kt` проверить: контейнер с одним файлом в 10 байт и контейнер с 500 файлами имеют одинаковый размер и одинаковое распределение тегов по чанкам.
- [x] Шаг 65: В файле `core-vault/src/test/.../IndexTest.kt` проверить: два файла с одинаковым именем отклоняются при добавлении; имя в 300 байт отклоняется; имя с `..` отклоняется.

## Этап 5. platform-vault

- [x] Шаг 66: В файле `platform-vault/.../Argon2id.kt` подключить реализацию (JNI или проверенная библиотека); убедиться, что вход принимается как `CharArray` и не копируется в `String` внутри.
- [x] Шаг 67: В файле `platform-vault/.../Argon2id.kt` замерить на трёх устройствах: `m = 64 МиБ, t = 3, p = 4` — целевое время 0,5–1,0 с; если меньше 0,5 с — поднять `m` до 128 или 256 МиБ и зафиксировать в `Params`.
- [x] Шаг 68: В файле `platform-vault/.../XChaCha20Poly1305.kt` реализовать `Aead` на `ChaCha20Poly1305` с 24-байтным nonce (XChaCha-конструкция); проверить на векторах из RFC.
- [x] Шаг 71: В файле `platform-vault/.../FileChannelIO.kt` реализовать `preallocate(size)` через `setLength` + запись нулей не нужна: файл заполняется шифротекстом при создании.
- [x] Шаг 72: В файле `platform-vault/.../Crc32.kt` реализовать CRC-32 без `java.util.zip`, чтобы ядро оставалось JVM-совместимым.
- [x] Шаг 73: В файле `platform-vault/.../AtomicRename.kt` реализовать `rename` в пределах одного каталога (`noBackupFilesDir`) с последующим `fsync` каталога на API 26+.

## Этап 6. core-files

- [x] Шаг 74: В файле `core-files/.../FileDoc.kt` объявить `data class FileDoc(id, name, format, text, createdAt, updatedAt)` и `enum Format { TXT, MD }`.
- [x] Шаг 75: В файле `core-files/.../NameRules.kt` реализовать `validate(name): Result` — запрет `/`, `\`, `..`, управляющих символов `< 0x20`, длины > 255 байт UTF-8, пустого имени, имени из одних точек.
- [x] Шаг 76: В файле `core-files/.../Utf8.kt` реализовать строгий декодер: `CharsetDecoder` с `CodingErrorAction.REPORT`; невалидный ввод — отказ импорта с указанием байтового смещения.
- [x] Шаг 78: В файле `core-files/src/test/.../NameRulesTest.kt` проверить 12 запрещённых случаев и 5 разрешённых, включая «договор (копия).txt» и «записи 14.12.md».

## Этап 7. Первый запуск (контейнера ещё нет)

Условие входа: файла контейнера нет **или** заголовок не проходит CRC. Файл есть и читается — сразу экран замка, приветствие повторно не показывается.

- [x] Шаг 79: В файле `app/.../nav/StartRoute.kt` реализовать выбор стартового маршрута: `Onboarding`, если контейнера нет или заголовок невалиден; `Unlock`, если есть. Решение принимается до первой отрисовки, без мигания списка.
- [x] Шаг 87: В файле `feature-onboarding/.../OnboardingBack.kt` обработать «назад» на каждом шаге: возврат без потери показанной фразы; выход из приложения на шаге показа фразы — предупреждение, что фраза не сохранена.

## Этап 8. Экран списка (первый работающий срез)

- [x] Шаг 92: В файле `feature-files/.../Rename.kt` реализовать переименование с валидацией до записи.
- [ ] Шаг 95: Проверить вручную: создать контейнер, импортировать TXT, переименовать, удалить, перезапустить приложение, открыть снова — всё на месте; файл на диске меняет только те байты, что ожидались.

## Этап 9. Клавиатура

- [x] Шаг 96: В файле `platform-keyboard/.../Key.kt` объявить sealed-иерархию: `Ch`, `Alt`, `Shift`, `Backspace`, `Enter`, `Space`, `Mic`, `Layer`, `Tab`.
- [x] Шаг 97: В файле `platform-keyboard/.../Layouts.kt` задать раскладку 11/11/9: `йцукенгшщзх`, `фывапролджэ`, `⇧ ячсмитьбю ⌫`; `ё` на долгом нажатии `е`, `ъ` на долгом нажатии `ь`.
- [x] Шаг 103: В файле `platform-keyboard/.../TextEdits.kt` реализовать `insert(value, text)` с сохранением выделения и `erase(value)` с удалением суррогатной пары целиком.
- [x] Шаг 107: В файле `platform-keyboard/.../Suggestions.kt` при `secure = true` подсказки не строятся вообще (не пустой список, а отсутствие кода).

## Этап 10. Редактор

- [x] Шаг 118: В файле `feature-editor/.../Autosave.kt` автосохранение **не** делать: только явная кнопка, иначе COW-коммит на каждые 5 секунд изнашивает флеш и греет телефон.

## Этап 11. Мнемоника и экран замка

- [ ] Шаг 119: В файле `core-crypto/.../wordlist_ru.txt` собрать список 7 776 русских существительных: без диакритики, без дефисов, 4–9 букв, каждое однозначно определяется первыми 3–4 буквами.
- [x] Шаг 121: В файле `core-crypto/.../Mnemonic.kt` реализовать `generate(rnd: RandomSource): CharArrayArray`— шесть слов, выбранных равномерно из списка, соединённых пробелом.
- [x] Шаг 122: В файле `core-crypto/.../Mnemonic.kt` реализовать `normalize(input: CharArray): CharArray` — приведение к нижнему регистру, схлопывание пробелов, без Unicode-нормализации.

## Этап 12. Голос и модель

- [ ] Шаг 142: В файле `platform-llm/.../SmokeTest.kt` реализовать три пробы после импорта: текст → ответ, картинка → ответ, аудио 3 с → текст; замерить время и память, записать в профиль; при провале выбор не сохранять.
- [ ] Шаг 149: Проверить вручную: модель не импортирована → микрофон скрыт, остальное работает; модель импортирована → диктовка вставляет текст; сворачивание → `:llm` убит (проверить `adb shell ps`).

## Этап 13. Поиск

- [x] Шаг 151: В файле `core-search/.../RuStemmer.kt` реализовать лёгкий стеммер: отсечение падежных окончаний без словаря; проверить на 30 словах вручную.

## Этап 14. Приёмка

- [ ] Шаг 158: Замерить WER Gemma 4 на 50 своих фразах, 20 с именами и числами, 10 в шуме, 10 шёпотом; зафиксировать числа в `03_ШПАРГАЛКА.md`; при WER > 15% переписать обещания в описании приложения.
- [ ] Шаг 159: Замерить три устройства (4, 6, 8 ГБ): время Argon2id, время `commit` на 1 МБ, время диктовки 10 с, потребление RAM моделью; занести в таблицу в `03_ШПАРГАЛКА.md`.
## ???????? ???? ? ???????? (????????????? ??? ??????)

- [x] ??? 12:  ????? `core-crypto/.../Kdf.kt` ???????? ????????? `Argon2 { fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray }`; `String` ? ????????? ?? ???????????.
- [x] ??? 14:  ????? `core-crypto/.../Kdf.kt` ???????? ????? `Argon2id` ? `HKDF` ????? ????? ?????????????: `out.fill(0)`.
- [x] ??? 16:  ????? `core-crypto/.../Aead.kt` ???????? ????????? `Aead { fun seal(key, nonce, plain, aad): ByteArray; fun verify(key, nonce, cipher, aad): Boolean; fun openOrNull(...): ByteArray? }`.
- [x] ??? 18:  ????? `core-crypto/src/test/.../KekTest.kt` ?????????: ?????????? `(pass, salt, params)` ???? ?????????? `kek`; ?????? `saltGlobal` ??? ?????????? `Argon2id` ???? ?????? `kek`; ??????? `CharArray` ?? ???????? ????????.
- [x] ??? 19:  ????? `core-crypto/src/test/.../AeadTest.kt` ?????????: ??????? ?????? ????? `aad` ?????? `verify`; ??????? ?????? ????? ??????????? ?????? `verify`; `openOrNull` ?? ????? ????? ?????????? `null`, ? ?? ??????????.
- [x] ??? 21:  ????? `core-vault/.../Constants.kt` ???????? ?????? `BUCKETS_MIB = listOf(16, 64, 256)` ? ??????? `nextBucketFor(bytes: Long): Int`.
- [x] ??? 28:  ????? `core-vault/.../KeySlot.kt` ??????????? ????????? ?????: `method(u8)`, `flags(u8)`, `reserved(u16)`, `salt(32)`, `m(u32)`, `t(u32)`, `p(u32)`, `nonce(24)`, `ct(32)`, `tag(16)`, ??????? ?? 128.
- [x] ??? 29:  ????? `core-vault/.../KeySlot.kt` ??????????? `wrapAad(index) = magic ? version ? index(u8) ? m ? t ? p ? geomHash`; AAD ?? ?????? ???????? CRC ?????????.
- [x] ??? 31:  ????? `core-vault/.../Superblock.kt` ??????????? ?????????: `seq(u64)`, `indexAt(u64)`, `indexLen(u32)`, `fileCount(u32)`, `bitmapHash(32)`, `reserved`, `crc32` ? `508..512`.
- [x] ??? 33:  ????? `core-vault/.../Superblock.kt` ??????????? `pickValid(a, b)`: ????????? ????????? ??? CRC-??????????, ?????????? ??????? `seq`; ??? ????? ???????? ? ??; ??? ???? ? `Corrupt`.
- [x] ??? 34:  ????? `core-vault/.../Allocator.kt` ??????????? ??????? ?????: `alloc()`, `free(i)`, `snapshot()`, `freeCount`; `alloc` ???????? ????????? ????????? ?????? ?? ?????? ????? `RandomSource`, ?? ??????.
- [x] ??? 38:  ????? `core-vault/.../Index.kt` ??????????? ???????????: varint `fileCount`, ?? ???? `nameLen(u16)`, `name(utf8)`, `format(u8: 1=TXT, 2=MD)`, `size(u64)`, `chunkCount(u32)`, ?????? `chunkId` varint, `createdAt(u64)`, `updatedAt(u64)`, `sha256(32)`; ????? ??????? ????? `totalChunks/8` ????.
- [x] ??? 41:  ????? `core-vault/.../ChunkIO.kt` ???????? `interface ChunkIO { fun readChunk(i: Int): ByteArray; fun writeChunk(i: Int, b: ByteArray); fun fsync(); fun size(): Long }`.
- [x] ??? 44:  ????? `core-vault/.../Vault.kt` ??????????? `create(pass, payload, bucketMiB, io)` ? `open(pass)` ? `commit(tx)` ? `close()` ? `changePassphrase(old, new)` ? `grow(newBucketMiB)` ???????? `03_?.md`.
- [x] Шаг 15:  файле `core-crypto/.../Digest.kt` реализовать `sha256`, `hkdfSha256(ikm, salt, info, len)`, `hmacSha256`.
- [x] Шаг 28:  файле `core-vault/.../KeySlot.kt` реализовать 128-байтный слот ключа (`method`, `flags`, `salt`, `m`, `t`, `p`, `nonce`, `ct`, `tag`), `wrapAad` и `tryUnwrap(kek): ByteArray?` (возвращает `null` при ошибке тега без исключений).
- [x] Шаг 56:  файле `core-vault/.../Garbage.kt` реализовать `fillFreeChunk` — генерацию и шифрование случайного блока размером `CHUNK` с ключом DEK и AAD чанка для заполнения свободного пространства.
- [x] Шаг 58:  файле `core-vault/src/test/.../UnlockTest.kt` проверить цикл: создание контейнера через `Vault.create`, открытие по правильной фразе, возврат `NoLayer` при неверной фразе.
- [!] Шаг 59:  файле `core-vault/src/test/.../TamperTest.kt` проверить: изменение 1 байта в заголовке, суперблоке или зашифрованном чанке возвращает `Corrupt` и не приводит к падению.
- [!] Шаг 64:  файле `core-vault/src/test/.../GrowTest.kt` проверить: рост контейнера `Vault.grow` с 16 до 64 и сохраняет все записанные файлы и не меняет `geomHash`.
