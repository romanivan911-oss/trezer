#!/usr/bin/env bash
set -euo pipefail

echo "=== Проверка архитектурных запретов Aegis Vault ==="

# 1. Проверка AndroidManifest.xml (запрет INTERNET и лишних разрешений)
if [ -f "app/src/main/AndroidManifest.xml" ]; then
    if grep -q "android.permission.INTERNET" app/src/main/AndroidManifest.xml; then
        echo "ОШИБКА: Обнаружено запрещённое разрешение INTERNET в AndroidManifest.xml!"
        exit 1
    fi
    PERM_COUNT=$(grep -c "<uses-permission" app/src/main/AndroidManifest.xml || true)
    if [ "$PERM_COUNT" -ne 2 ]; then
        echo "ОШИБКА: В AndroidManifest.xml должно быть ровно 2 разрешения (RECORD_AUDIO и CAMERA), найдено: $PERM_COUNT"
        exit 1
    fi
fi

# 2. Если передан путь к релизному APK — проверяем через aapt dump permissions
if [ "${1:-}" != "" ] && [ -f "$1" ] && command -v aapt >/dev/null 2>&1; then
    APK_PERMS=$(aapt dump permissions "$1" | grep "^uses-permission:" | wc -l)
    if [ "$APK_PERMS" -ne 2 ]; then
        echo "ОШИБКА: Релизный APK содержит $APK_PERMS разрешений вместо 2!"
        exit 1
    fi
fi

# 3. Запрет импортов android.* в чистых модулях ядра core-*
if grep -rn "^import android\." core-*/src/main 2>/dev/null; then
    echo "ОШИБКА: Обнаружены запрещённые импорты android.* в модулях core-*!"
    exit 1
fi

# 4. Запрет привязки ключей к биометрии или Keystore (setUserAuthenticationRequired, BiometricPrompt)
if grep -rnE "setUserAuthenticationRequired|BiometricPrompt" core-* platform-* feature-* app 2>/dev/null; then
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

echo "УСПЕХ: Все архитектурные проверки пройдены чисто!"
