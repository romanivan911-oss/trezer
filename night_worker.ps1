$ErrorActionPreference = "Continue"
$env:NO_PROXY = "127.0.0.1,localhost"

$TaskFile = "TASK.md"
$MapFile = "PROJECT_MAP.md"
$CheatsheetItem = Get-ChildItem -Filter "03_*.md" | Select-Object -First 1
$CheatsheetFile = if ($CheatsheetItem) { $CheatsheetItem.Name } else { "03_ШПАРГАЛКА.md" }
$LogFile = "night_worker.log"
$MaxStepsPerNight = 15
$PauseSeconds = 5

$AiderCmd = if (Get-Command aider -ErrorAction SilentlyContinue) { "aider" } else { "$env:USERPROFILE\.local\bin\aider.exe" }

function Write-Log($msg) {
    $line = "[$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')] $msg"
    Write-Host $line
    Add-Content -Path $LogFile -Value $line -Encoding UTF8
}

$ApiBase = ""
foreach ($p in @(8080, 8081, 8082, 8000, 5000, 11434)) {
    $tcp = Test-NetConnection -ComputerName 127.0.0.1 -Port $p -WarningAction SilentlyContinue
    if ($tcp.TcpTestSucceeded) {
        $ApiBase = "http://127.0.0.1:$p/v1"
        Write-Log "OK: Найден сервер модели на порту $p ($ApiBase)"
        break
    }
}

if (-not $ApiBase) {
    Write-Log "ОШИБКА: Сервер модели не запущен на 127.0.0.1!"
    exit 1
}

$completedCount = 0

while ($completedCount -lt $MaxStepsPerNight) {
    if (-not (Test-Path $TaskFile)) {
        Write-Log "ОШИБКА: Файл $TaskFile не найден!"
        break
    }

    $lines = Get-Content -Path $TaskFile -Encoding UTF8
    $targetIndex = -1
    $stepText = ""

    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match '^- \[ \] (.+)$') {
            $candidate = $matches[1]
            if ($candidate -notmatch 'РУЧНАЯ РАБОТА') {
                $targetIndex = $i
                $stepText = $candidate
                break
            }
        }
    }

    if ($targetIndex -eq -1) {
        Write-Log "Все задачи выполнены!"
        break
    }

    Write-Log "В работе ($($completedCount + 1)/$MaxStepsPerNight): $stepText"

    $prompt = "Выполни строго одну задачу из $TaskFile : $stepText . Опирайся на $MapFile и $CheatsheetFile (MAGIC = AEGS, без String для паролей, без INTERNET, без flush). Создай или измени только нужные файлы. Не редактируй $TaskFile, $MapFile и $CheatsheetFile."

    $readArgs = @()
    if (Test-Path $CheatsheetFile) { $readArgs += @("--read", $CheatsheetFile) }
    if (Test-Path $MapFile)        { $readArgs += @("--read", $MapFile) }

    & $AiderCmd --openai-api-base $ApiBase --openai-api-key "local" --model "openai/Qwen3-Coder-30B-A3B" --edit-format diff-fenced --no-show-model-warnings --no-show-release-notes @readArgs --yes-always --message $prompt 2>&1 | Tee-Object -FilePath $LogFile -Append

    if ($LASTEXITCODE -eq 0) {
        if (Test-Path ".\gradlew.bat") {
            .\gradlew.bat test --quiet 2>&1 | Tee-Object -FilePath $LogFile -Append
            if ($LASTEXITCODE -ne 0) {
                Write-Log "ОШИБКА ТЕСТОВ на шаге: $stepText. Откат..."
                git reset --hard HEAD~1
                break
            }
        }
        $lines[$targetIndex] = $lines[$targetIndex] -replace '^- \[ \]', '- [x]'
        Set-Content -Path $TaskFile -Value $lines -Encoding UTF8
        Write-Log "УСПЕХ: $stepText"
        $completedCount++
    } else {
        Write-Log "СБОЙ Aider (код $LASTEXITCODE)."
        break
    }
    Start-Sleep -Seconds $PauseSeconds
}
