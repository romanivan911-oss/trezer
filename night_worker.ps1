$ErrorActionPreference = "Continue"
$env:NO_PROXY = "127.0.0.1,localhost"
$env:PYTHONIOENCODING = "utf-8"

$TaskFile = "TASK.md"
$MapFile = "PROJECT_MAP.md"
$CheatsheetItem = Get-ChildItem -Filter "03_*.md" | Select-Object -First 1
$CheatsheetFile = if ($CheatsheetItem) { $CheatsheetItem.Name } else { "03_Ш.md" }
$LogFile = "night_worker.log"
$MaxStepsPerNight = 20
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

while ($completedCount -lt $MaxStepsPerNight) {
    $lines = Get-Content -Path $TaskFile -Encoding UTF8
    $targetIndex = -1
    $stepText = ""

    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match '^- \[ \] (.+)$') {
            $candidate = $matches[1]
            if ($candidate -notmatch 'Я Т') {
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

    # звлекаем путь к файлу из текста шага (например, core-crypto/.../Params.kt)
    $targetFiles = @()
    if ($stepText -match '`([^`]+\.(kt|kts|xml|sh))`') {
        $rawPath = $matches[1]
        # аменяем сокращение /.../ на стандартный пакет Kotlin app/aegis/vault
        $resolvedPath = $rawPath -replace '/\.\.\./', '/src/main/kotlin/app/aegis/vault/'
        $resolvedPath = $resolvedPath -replace '/', '\'

        if (-not (Test-Path $resolvedPath)) {
            $dir = Split-Path -Path $resolvedPath -Parent
            if ($dir -and -not (Test-Path $dir)) {
                New-Item -ItemType Directory -Force -Path $dir | Out-Null
            }
            New-Item -ItemType File -Force -Path $resolvedPath | Out-Null
            Write-Log "Создан заготовочный файл: $resolvedPath"
        }
        $targetFiles += $resolvedPath
    }

    $headBefore = git rev-parse HEAD 2>$null

    $prompt = "ыполни задачу: $stepText . пирайся на архитектуру из $MapFile и правила из $CheatsheetFile (MAGIC = AEGS, никакого String для паролей, никакого INTERNET, никакого flush). апиши полный рабочий код в подключенный файл без TODO. е проси добавить файлы в чат — файл уже добавлен."

    $readArgs = @()
    if (Test-Path $CheatsheetFile) { $readArgs += @("--read", $CheatsheetFile) }
    if (Test-Path $MapFile)        { $readArgs += @("--read", $MapFile) }

    & $AiderCmd @targetFiles --openai-api-base $ApiBase --openai-api-key "local" --model "openai/Qwen3-Coder-30B-A3B" --edit-format diff-fenced --no-pretty --no-show-model-warnings --no-show-release-notes @readArgs --yes-always --message $prompt 2>&1 | Tee-Object -FilePath $LogFile -Append

    $headAfter = git rev-parse HEAD 2>$null

    # роверяем, что Aider действительно внёс изменения и закоммитил код
    if ($LASTEXITCODE -eq 0 -and ($headBefore -ne $headAfter)) {
        if (Test-Path ".\gradlew.bat") {
            .\gradlew.bat test --quiet 2>&1 | Tee-Object -FilePath $LogFile -Append
            if ($LASTEXITCODE -ne 0) {
                Write-Log "Ш ТСТ на шаге: $stepText. ткат..."
                git reset --hard HEAD~1
                break
            }
        }
        $lines[$targetIndex] = $lines[$targetIndex] -replace '^- \[ \]', '- [x]'
        [System.IO.File]::WriteAllText("C:\safe\$TaskFile", ($lines -join "`r`n"), (New-Object System.Text.UTF8Encoding $true))
        Write-Log "СХ (код записан и закоммичен): $stepText"
        $completedCount++
    } else {
        Write-Log ": одель не внесла изменений в файлы на шаге: $stepText. становка для проверки."
        break
    }

    Start-Sleep -Seconds $PauseSeconds
}