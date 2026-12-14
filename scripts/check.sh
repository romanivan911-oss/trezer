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

echo "УСПЕХ: Все архитектурные проверки пройдены чисто!"
