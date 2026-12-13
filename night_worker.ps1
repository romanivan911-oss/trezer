$ErrorActionPreference = "Continue"
$env:NO_PROXY = "127.0.0.1,localhost"
$env:PYTHONIOENCODING = "utf-8"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8

$TaskFile = "TASK.md"
$MapFile = "PROJECT_MAP.md"
$CheatsheetItem = Get-ChildItem -Filter "03_*.md" | Select-Object -First 1
$CheatsheetFile = if ($CheatsheetItem) { $CheatsheetItem.Name } else { "03_Ш.md" }
$LogFile = "night_worker.log"
$MaxStepsPerNight = 45
$PauseSeconds = 3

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
        Write-Log "OK: айден сервер модели на порту $p ($ApiBase)"
        break
    }
}

if (-not $ApiBase) {
    Write-Log "Ш: Сервер модели не запущен на 127.0.0.1!"
    exit 1
}

$completedCount = 0
$skippedSteps = @{}

while ($completedCount -lt $MaxStepsPerNight) {
    $lines = Get-Content -Path $TaskFile -Encoding UTF8
    $targetIndex = -1
    $stepText = ""

    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match '^- \[ \] (.+)$') {
            $candidate = $matches[1]
            # ропускаем ручные шаги (словарь, ручные проверки, замеры на телефоне)
            if ($candidate -notmatch 'wordlist_ru\.txt' -and $candidate -notmatch 'роверить вручную' -and $candidate -notmatch 'америть' -and -not $skippedSteps.ContainsKey($i)) {
                $targetIndex = $i
                $stepText = $candidate
                break
            }
        }
    }

    if ($targetIndex -eq -1) {
        Write-Log "се автоматизируемые задачи выполнены!"
        break
    }

    Write-Log "------------------------------------------------------------"
    Write-Log " работе ($($completedCount + 1)/$MaxStepsPerNight): $stepText"

    $targetFiles = @()
    $createdNew = $false
    if ($stepText -match '`([^`]+\.(kt|kts|xml|sh))`') {
        $rawPath = $matches[1]
        if ($rawPath -match '/src/test/') {
            $resolvedPath = $rawPath -replace '/\.\.\./', '/app/aegis/vault/'
        } else {
            $resolvedPath = $rawPath -replace '/\.\.\./', '/src/main/kotlin/app/aegis/vault/'
        }
        $resolvedPath = $resolvedPath -replace '/', '\'

        if (-not (Test-Path $resolvedPath)) {
            $dir = Split-Path -Path $resolvedPath -Parent
            if ($dir -and -not (Test-Path $dir)) {
                New-Item -ItemType Directory -Force -Path $dir | Out-Null
            }
            New-Item -ItemType File -Force -Path $resolvedPath | Out-Null
            $createdNew = $true
            Write-Log "Создан заготовочный файл: $resolvedPath"
        }
        $targetFiles += $resolvedPath
    }

    $headBefore = git rev-parse HEAD 2>$null

    $prompt = "ыполни задачу: $stepText . пирайся на архитектуру из $MapFile и правила из $CheatsheetFile (MAGIC = AEGS, никакого String для паролей, никакого INTERNET, никакого flush). ыведи полный компилируемый код файла целиком без TODO. ля FixedRandom(seed) в тестах используй java.util.Random(seed), а для Csprng — java.security.SecureRandom()."

    $readArgs = @()
    if (Test-Path $CheatsheetFile) { $readArgs += @("--read", $CheatsheetFile) }
    if (Test-Path $MapFile)        { $readArgs += @("--read", $MapFile) }

    # спользуем --edit-format whole для 100% надёжной записи файлов локальной моделью
    & $AiderCmd @targetFiles --openai-api-base $ApiBase --openai-api-key "local" --model "openai/Qwen3-Coder-30B-A3B" --edit-format whole --no-pretty --no-show-model-warnings --no-show-release-notes @readArgs --yes-always --message $prompt 2>&1 | Tee-Object -FilePath $LogFile -Append

    $headAfter = git rev-parse HEAD 2>$null

    if ($LASTEXITCODE -eq 0 -and ($headBefore -ne $headAfter)) {
        if (Test-Path ".\gradlew.bat") {
            .\gradlew.bat test --quiet 2>&1 | Tee-Object -FilePath $LogFile -Append
            if ($LASTEXITCODE -ne 0) {
                Write-Log "Ш ТСТ на шаге: $stepText. ткат и пропуск шага..."
                git reset --hard HEAD~1 --quiet
                $skippedSteps[$targetIndex] = $true
                continue
            }
        }
        $lines[$targetIndex] = $lines[$targetIndex] -replace '^- \[ \]', '- [x]'
        [System.IO.File]::WriteAllText("C:\safe\$TaskFile", ($lines -join "`r`n"), (New-Object System.Text.UTF8Encoding $true))
        Write-Log "СХ (код записан и закоммичен): $stepText"
        $completedCount++
    } else {
        Write-Log "С (модель не применила изменения): $stepText"
        if ($createdNew -and $targetFiles.Count -gt 0) {
            Remove-Item -Path $targetFiles[0] -Force -ErrorAction SilentlyContinue
        }
        $skippedSteps[$targetIndex] = $true
    }

    Start-Sleep -Seconds $PauseSeconds
}

Write-Log "очная смена «джис» завершена. ыполнено шагов: $completedCount."