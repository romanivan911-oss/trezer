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
    Write-Log "Ш: Сервер модели не запущен!"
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
            if ($candidate -notmatch '^Шаг (1|119):' -and $candidate -notmatch 'wordlist_ru\.txt' -and $candidate -notmatch 'Я Т' -and $candidate -notmatch 'роверить вручную' -and $candidate -notmatch 'америть') {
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
        rawPath = matches[1]
        if (\$rawPath -match '/src/test/') {
            resolvedPath = rawPath -replace '/src/test/\.\.\./', '/src/test/kotlin/app/aegis/vault/'
        } else {
            resolvedPath = rawPath -replace '/\.\.\./', '/src/main/kotlin/app/aegis/vault/'
        }
        resolvedPath = resolvedPath -replace '/', '\'

        if (-not (Test-Path \$resolvedPath)) {
            dir = Split-Path -Path resolvedPath -Parent
            if (dir -and -not (Test-Path dir)) {
                New-Item -ItemType Directory -Force -Path \$dir | Out-Null
            }
            New-Item -ItemType File -Force -Path \$resolvedPath | Out-Null
            createdNew = true
        }
        targetFiles += resolvedPath
    }

    headBefore = git rev-parse HEAD 2>null

    prompt = "ыполни задачу: stepText . пирайся на архитектуру из MapFile и правила из CheatsheetFile (MAGIC = AEGS, никакого String для паролей, никакого INTERNET, никакого flush). ыведи полный компилируемый Kotlin-код файла целиком без TODO и без markdown-разметки в конце файла."

    \$readArgs = @()
    if (Test-Path \$CheatsheetFile) { \(readArgs += @("--read", \)CheatsheetFile) }
    if (Test-Path \$MapFile)        { \(readArgs += @("--read", \)MapFile) }

    & \(AiderCmd @targetFiles --openai-api-base \)ApiBase --openai-api-key "local" --model "openai/Qwen3-Coder-30B-A3B" --edit-format whole --no-pretty --no-show-model-warnings --no-show-release-notes @readArgs --yes-always --message \(prompt 2>&1 \vert{} Tee-Object -FilePath\)LogFile -Append

    # втоочистка случайных ``` из целевого файла перед компиляцией
    if ($targetFiles.Count -gt 0 -and (Test-Path $targetFiles[0])) {
        $raw = Get-Content $targetFiles[0] -Raw -Encoding UTF8
        if ($raw -match '```') {
            \$cleaned = (\(raw -split "`r?`n" \vert{} Where-Object { \)_ -notmatch '^\s*```' }) -join "`r`n"
            [System.IO.File]::WriteAllText((Resolve-Path $targetFiles[0]), $cleaned, (New-Object System.Text.UTF8Encoding $false))
            git add $targetFiles[0]
            git commit --amend --no-edit --quiet
        }
    }

    $headAfter = git rev-parse HEAD 2>$null
    $passed = $false

    if ($LASTEXITCODE -eq 0 -and ($headBefore -ne $headAfter)) {
        $passed = $true

        # роверяем компиляцию и тесты только того модуля, который затронут (если это core-*)
        $gradleTask = "test"
        if ($targetFiles.Count -gt 0 -and $targetFiles[0] -match '^(core-[^\\]+)\\') {
            $gradleTask = ":$($matches[1]):test"
        }

        if (Test-Path ".\gradlew.bat") {
            Write-Log "апуск проверки: .\gradlew.bat $gradleTask"
            .\gradlew.bat $gradleTask --console=plain --quiet 2>&1 | Tee-Object -FilePath $LogFile -Append
            if ($LASTEXITCODE -ne 0) { $passed = $false }
        }

        if ($passed -and (Test-Path ".\scripts\check.sh") -and (Get-Command bash -ErrorAction SilentlyContinue)) {
            bash ./scripts/check.sh 2>&1 | Tee-Object -FilePath $LogFile -Append
            if ($LASTEXITCODE -ne 0) { $passed = $false }
        }
    }

    if ($passed) {
        $lines[$targetIndex] = $lines[$targetIndex] -replace '^- \[ \]', '- [x]'
        Write-Log "СХ [x]: $stepText"
        $completedCount++
    } else {
        if ($headBefore -and ($headBefore -ne $headAfter)) {
            git reset --hard $headBefore --quiet
        } elseif ($createdNew -and $targetFiles.Count -gt 0) {
            Remove-Item -Path $targetFiles[0] -Force -ErrorAction SilentlyContinue
        }
        $lines[$targetIndex] = $lines[$targetIndex] -replace '^- \[ \]', '- [!]'
        Write-Log " [!]: $stepText"
    }

    [System.IO.File]::WriteAllText("C:\safe\$TaskFile", ($lines -join "`r`n"), (New-Object System.Text.UTF8Encoding $true))
    Start-Sleep -Seconds $PauseSeconds
}

Write-Log "рогон «джис» завершён. спешно: $completedCount."