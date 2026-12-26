#!/usr/bin/env bash
set -euo pipefail

echo "=== Проверка архитектурных запретов Aegis Vault ==="

# 1. Проверка AndroidManifest.xml (запрет INTERNET и лишних разрешений)
if [ -f "app/src/main/AndroidManifest.xml" ]; then
    if grep -q "android.permission.INTERNET" app/src/main/AndroidManifest.xml; then
        echo "ОШИБКА: Обнаружено запрещённое разрешение INTERNET в AndroidManifest.xml!"
        exit 1
    fi
    PERM_COUNT=$(grep "<uses-permission" app/src/main/AndroidManifest.xml | grep -v "tools:node" | wc -l | tr -d " ")
    if [ "$PERM_COUNT" -ne 1 ]; then
        echo "ОШИБКА: В AndroidManifest.xml должно быть ровно 1 разрешение (RECORD_AUDIO), найдено: $PERM_COUNT"
        exit 1
    fi
    if ! grep -q "android.permission.RECORD_AUDIO" app/src/main/AndroidManifest.xml; then
        echo "ОШИБКА: В AndroidManifest.xml отсутствует обязательное разрешение RECORD_AUDIO!"
        exit 1
    fi
fi

# 2. Если передан путь к релизному APK — проверяем через aapt dump permissions и badging
if [ "${1:-}" != "" ] && [ -f "$1" ]; then
    AAPT_BIN=$(command -v aapt 2>/dev/null || true)
    if [ -z "$AAPT_BIN" ] && [ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME/build-tools" ]; then
        AAPT_BIN=$(find "$ANDROID_HOME/build-tools" -name "aapt.exe" -o -name "aapt" 2>/dev/null | sort -V | tail -n 1 || true)
    fi
    if [ -z "$AAPT_BIN" ] && [ -f "local.properties" ]; then
        SDK_DIR=$(grep "^sdk.dir=" local.properties | cut -d'=' -f2- | tr -d '\r' | sed 's|\\\\|/|g' | sed 's|\\:|:|g')
        if [ -n "$SDK_DIR" ] && [ -d "$SDK_DIR/build-tools" ]; then
            AAPT_BIN=$(find "$SDK_DIR/build-tools" -name "aapt.exe" -o -name "aapt" 2>/dev/null | sort -V | tail -n 1 || true)
        fi
    fi
    if [ -z "$AAPT_BIN" ]; then
        echo "ОШИБКА: Утилита aapt не найдена ни в PATH, ни в Android SDK (local.properties)!"
        exit 1
    fi
    APK_PERMS_LIST=$("$AAPT_BIN" dump permissions "$1" | grep "^uses-permission:" || true)
    APK_PERMS=$(echo "$APK_PERMS_LIST" | grep -c "^uses-permission:" || true)
    if [ "$APK_PERMS" -ne 1 ]; then
        echo "ОШИБКА: APK содержит $APK_PERMS разрешений вместо 1!"
        exit 1
    fi
    if ! echo "$APK_PERMS_LIST" | grep -q "android.permission.RECORD_AUDIO"; then
        echo "ОШИБКА: APK не содержит разрешение android.permission.RECORD_AUDIO!"
        exit 1
    fi
    if echo "$APK_PERMS_LIST" | grep -q "android.permission.INTERNET"; then
        echo "ОШИБКА: APK содержит запрещённое разрешение INTERNET!"
        exit 1
    fi
    if "$AAPT_BIN" dump badging "$1" | grep -q "application-debuggable"; then
        echo "ОШИБКА: Релизный APK собран с флагом debuggable=true!"
        exit 1
    fi
    echo "APK проверен ($1): 1 разрешение (RECORD_AUDIO), INTERNET отсутствует, debuggable=false."
fi

# 3. Запрет импортов android.* в чистых модулях ядра core-*
if grep -rn "^import android\." core-*/src/main 2>/dev/null; then
    echo "ОШИБКА: Обнаружены запрещённые импорты android.* в модулях core-*!"
    exit 1
fi

# 4. Запрет привязки ключей к биометрии или Keystore (setUserAuthenticationRequired, BiometricPrompt)
if grep -rnE "setUserAuthenticationRequired\s*\(\s*true\s*\)|BiometricPrompt" core-*/src platform-*/src feature-*/src app/src 2>/dev/null; then
    echo "ОШИБКА: Обнаружены запрещённые вызовы биометрии / Keystore!"
    exit 1
fi

# 5. Запрет типа String для паролей/секретов в сигнатурах функций ядра
if grep -rnE "fun .*(password|passphrase|mnemonic|pin).*: String|fun .*\(.*(password|passphrase|mnemonic|pin)\s*:\s*String" core-crypto/src/main core-vault/src/main 2>/dev/null; then
    echo "ОШИБКА: Обнаружен тип String для секретов в core-crypto / core-vault! Используйте CharArray."
    exit 1
fi

# 6. Запрет использования тестовых заглушек FixedRandom, InMemorySeqStore, TestRandom в src/main
TEST_STUB_HITS=$(grep -rnE "\b(FixedRandom|InMemorySeqStore|TestRandom)\b" core-*/src/main platform-*/src/main feature-*/src/main app/src/main 2>/dev/null | grep -v "RandomSource.kt:.*class FixedRandom" | grep -v "LastSeq.kt:.*class InMemorySeqStore" || true)
if [ -n "$TEST_STUB_HITS" ]; then
    echo "ОШИБКА: Обнаружены тестовые заглушки (FixedRandom / InMemorySeqStore / TestRandom) в боевом коде src/main:"
    echo "$TEST_STUB_HITS"
    exit 1
fi

# 7. Сверка ключевых констант Constants.kt со шпаргалкой 03_ШПАРГАЛКА.md
CONST_FILE="core-vault/src/main/kotlin/app/aegis/vault/Constants.kt"
CHEAT_FILE="03_ШПАРГАЛКА.md"
if [ -f "$CONST_FILE" ] && [ -f "$CHEAT_FILE" ]; then
    grep -q 'const val MAGIC = "AEGS"' "$CONST_FILE" && grep -q 'MAGIC "AEGS"' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение MAGIC"; exit 1; }
    grep -q 'const val VERSION = 2' "$CONST_FILE" && grep -q 'VERSION 2' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение VERSION"; exit 1; }
    grep -q 'const val CHUNK = 65_536' "$CONST_FILE" && grep -q 'CHUNK 65 536' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение CHUNK"; exit 1; }
    grep -q 'const val HEADER = 8_192' "$CONST_FILE" && grep -q 'HEADER 8 192' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение HEADER"; exit 1; }
    grep -q 'const val SLOT_COUNT = 4' "$CONST_FILE" && grep -q 'SLOT_COUNT 4' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение SLOT_COUNT"; exit 1; }
    grep -q 'const val SLOT_SIZE = 128' "$CONST_FILE" && grep -q 'SLOT_SIZE 128' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение SLOT_SIZE"; exit 1; }
    grep -q 'const val SB_SIZE = 512' "$CONST_FILE" && grep -q 'SB_SIZE 512' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение SB_SIZE"; exit 1; }
    grep -q 'const val SB_A_AT = 1024' "$CONST_FILE" && grep -q 'SB_A_AT 1024' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение SB_A_AT"; exit 1; }
    grep -q 'const val SB_B_AT = 1536' "$CONST_FILE" && grep -q 'SB_B_AT 1536' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение SB_B_AT"; exit 1; }
    grep -q 'const val CRC_AT = 8188' "$CONST_FILE" && grep -q 'CRC_AT 8188' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение CRC_AT"; exit 1; }
    grep -q 'BUCKETS_MIB = listOf(16, 64, 256)' "$CONST_FILE" && grep -q '16 / 64 / 256 МиБ' "$CHEAT_FILE" || { echo "ОШИБКА: Расхождение BUCKETS_MIB"; exit 1; }
fi

# 8. Запрет использования камеры (android.hardware.camera, Camera2, CameraX, androidx.camera, MediaStore.ACTION_IMAGE_CAPTURE)
if grep -rnE "android\.hardware\.camera|Camera2|CameraX|androidx\.camera|MediaStore\.ACTION_IMAGE_CAPTURE" core-*/src platform-*/src feature-*/src app/src 2>/dev/null; then
    echo "ОШИБКА: Обнаружены запрещённые упоминания/API камеры в модулях проекта!"
    exit 1
fi

# 9. Внешняя проверка словаря wordlist_ru.txt (шаг 20.14)
bash "$(dirname "$0")/check-wordlist.sh"

# 10. Проверка продуктового имени «Трейзер» и отсутствия старых имён в APK (шаг 18Е.13)
if [ "${1:-}" != "" ] && [ -f "$1" ] && [ -n "${AAPT_BIN:-}" ]; then
    if ! "$AAPT_BIN" dump badging "$1" | grep -q "application-label:'Трейзер'"; then
        echo "ОШИБКА: Ярлык приложения в APK не равен 'Трейзер'!"
        exit 1
    fi
    if "$AAPT_BIN" dump strings "$1" | grep -Eq "Оберег|Aegis Vault"; then
        echo "ОШИБКА: В строках APK обнаружено устаревшее название ('Оберег' или 'Aegis Vault')!"
        exit 1
    fi
fi

echo "УСПЕХ: Все архитектурные проверки пройдены чисто!"
