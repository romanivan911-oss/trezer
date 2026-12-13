# ==============================================================================
# НОЧНОЙ ВОРКЕР «ИДЖИС» (AEGIS) — Гибридный пайплайн для PyCharm
# ==============================================================================

$ErrorActionPreference = "Continue"
$env:NO_PROXY = "127.0.0.1,localhost"

$TaskFile = "TASK.md"
$MapFile = "PROJECT_MAP.md"
$CheatsheetFile = "03_ШПАРГАЛКА.md"
$LogFile = "night_worker.log"
$MaxStepsPerNight = 15
$PauseSeconds = 5

$AiderCmd = if (Get-Command aider -ErrorAction SilentlyContinue) { "aider" } else { "$env:USERPROFILE\.local\bin\aider.exe" }

function Write-Log($msg) {
    $line = "[$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')] $msg"
    Write-Host $line
    Add-Content -Path $LogFile -Value $line -Encoding UTF8
}

# Проверка локального сервера (цифра 2 в start_server.bat — Qwen3-Coder 30B)
try {
    $null = Invoke-WebRequest -Uri "http://127.0.0" -TimeoutSec 3 -UseBasicParsing
    Write-Log "OK: Локальный сервер моделей доступен на 127.0.0.1:8080"
} catch {
    Write-Log "ОШИБКА: Сервер не отвечает на порту 8080! Запустите start_server.bat."
    exit 1
}

$completedCount = 0

while ($completedCount -lt $MaxStepsPerNight) {
    if (-not (Test-Path $TaskFile)) {
        Write-Log "ОШИБКА: Файл $TaskFile не найден в корне проекта!"
        break
    }

    $lines = Get-Content -Path $TaskFile -Encoding UTF8
    $targetIndex = -1
    $stepText = ""

    # Ищем первый невыполненный пункт в TASK.md (поддерживает и '- [ ] Шаг N:', и '- [ ] 1.')
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match '^- \[ \] (.+)$') {
            $candidate = $matches[1]
            if ($candidate -notmatch 'РУЧНАЯ РАБОТА') {
                $targetIndex = $i
                $stepText = $candidate
                break
            } else {
                Write-Log "Пропуск ручного шага: $candidate"
            }
        }
    }

    if ($targetIndex -eq -1) {
        Write-Log "Все автоматизируемые задачи в $TaskFile выполнены!"
        break
    }

    Write-Log "------------------------------------------------------------"
    Write-Log "В работе ($($completedCount + 1)/$MaxStepsPerNight): $stepText"

    $prompt = @"
Выполни строго одну задачу из технического задания ($TaskFile):
$stepText

Правила:
1. Опирайся на архитектуру из $MapFile и жесткие запреты из $CheatsheetFile (MAGIC = "AEGS", никакого String для паролей, никакого INTERNET, никакого flush вместо fsync).
2. Создай или измени только те файлы, которые относятся к этому шагу.
3. Пиши чистый, компилируемый код без заглушек (TODO).
4. Не редактируй файлы $TaskFile, $MapFile и $CheatsheetFile.
"@

    # Подключаем справочники в режиме Read-Only
    $readArgs = @()
    if (Test-Path $CheatsheetFile) { $readArgs += @("--read", $CheatsheetFile) }
    if (Test-Path $MapFile)        { $readArgs += @("--read", $MapFile) }

    # Запуск Aider (использует модель, поднятую на http://127.0.0)
    & $AiderCmd --openai-api-base "http://127.0.0" --openai-api-key "local" --model "openai/local-model" --edit-format diff --no-show-model-warnings --no-show-release-notes @readArgs --yes-always --message $prompt 2>&1 | Tee-Object -FilePath $LogFile -Append

    if ($LASTEXITCODE -eq 0) {
        # Если в проекте уже создан gradlew.bat — проверяем компиляцию и тесты
        if (Test-Path ".\gradlew.bat") {
            Write-Log "Проверка сборки и тестов (.\gradlew.bat test)..."
            .\gradlew.bat test --quiet 2>&1 | Tee-Object -FilePath $LogFile -Append
            if ($LASTEXITCODE -ne 0) {
                Write-Log "ОШИБКА СБОРКИ/ТЕСТОВ на шаге: $stepText. Откат коммита кода..."
                git reset --hard HEAD~1
                break
            }
        }

        # Ставим галочку в TASK.md (сам файл в .gitignore, поэтому в git его не добавляем)
        $lines[$targetIndex] = $lines[$targetIndex] -replace '^- \[ \]', '- [x]'
        Set-Content -Path $TaskFile -Value $lines -Encoding UTF8

        Write-Log "УСПЕХ: Задача выполнена и отмечена в $TaskFile."
        $completedCount++
    } else {
        Write-Log "СБОЙ Aider (код $LASTEXITCODE). Остановка воркера."
        break
    }

    Start-Sleep -Seconds $PauseSeconds
}

Write-Log "Ночная смена «Иджис» завершена. Выполнено задач: $completedCount."
