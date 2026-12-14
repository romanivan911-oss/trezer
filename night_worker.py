import os, re, subprocess, time, urllib.request
from pathlib import Path

TASK_FILE = Path("TASK.md")
MAP_FILE = Path("PROJECT_MAP.md")
CHEATSHEET = next(Path(".").glob("03_*.md"), Path("03_Ш.md"))
LOG_FILE = Path("night_worker.log")
MAX_STEPS = 45

def log(msg):
    line = f"[{time.strftime('%Y-%m-%d %H:%M:%S')}] {msg}"
    print(line, flush=True)
    with LOG_FILE.open("a", encoding="utf-8") as f:
        f.write(line + "\n")

def find_port():
    for p in (8080, 8081, 8082, 8000, 5000, 11434):
        try:
            urllib.request.urlopen(f"http://127.0.0.1:{p}/health", timeout=1)
            return f"http://127.0.0.1:{p}/v1"
        except Exception:
            pass
    return ""

api_base = find_port()
if not api_base:
    log("Ш: окальный сервер модели не найден!")
    raise SystemExit(1)

log(f"OK: Сервер найден на {api_base}")
os.environ["NO_PROXY"] = "127.0.0.1,localhost"
os.environ["PYTHONIOENCODING"] = "utf-8"

done = 0
while done < MAX_STEPS:
    lines = TASK_FILE.read_text(encoding="utf-8-sig").splitlines()
    idx, step = -1, ""
    for i, line in enumerate(lines):
        m = re.match(r"^- \[ \] (.+)$", line)
        if m:
            cand = m.group(1)
            if not re.search(r"(^Шаг (1|119):|wordlist_ru\.txt|Я Т|роверить вручную|америть)", cand):
                idx, step = i, cand
                break

    if idx == -1:
        log("се автоматизируемые задачи выполнены!")
        break

    log("-" * 60)
    log(f" работе ({done + 1}/{MAX_STEPS}): {step}")

    target_files = []
    created_new = False
    m_file = re.search(r"`([^`]+\.(kt|kts|xml|sh))`", step)
    if m_file:
        raw = m_file.group(1)
        if "/src/test/" in raw:
            resolved = raw.replace("/src/test/.../", "/src/test/kotlin/app/aegis/vault/")
        else:
            resolved = raw.replace("/.../", "/src/main/kotlin/app/aegis/vault/")
        p = Path(resolved)
        if not p.exists():
            p.parent.mkdir(parents=True, exist_ok=True)
            p.touch()
            created_new = True
        target_files.append(str(p))

    head_before = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()

    prompt = (
        f"ыполни задачу: {step} . пирайся на {MAP_FILE.name} и {CHEATSHEET.name} "
        f"(MAGIC = AEGS, без String для паролей, без INTERNET, без flush). "
        f"ыведи полный компилируемый код файла целиком без TODO и без markdown-разметки."
    )

    cmd = [
        "aider", *target_files,
        "--openai-api-base", api_base,
        "--openai-api-key", "local",
        "--model", "openai/Qwen3-Coder-30B-A3B",
        "--edit-format", "whole",
        "--no-pretty", "--no-show-model-warnings", "--no-show-release-notes",
        "--yes-always", "--message", prompt
    ]
    if CHEATSHEET.exists():
        cmd.extend(["--read", str(CHEATSHEET)])
    if MAP_FILE.exists():
        cmd.extend(["--read", str(MAP_FILE)])

    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    with LOG_FILE.open("a", encoding="utf-8") as f:
        f.write(res.stdout + "\n" + res.stderr + "\n")

    if target_files and Path(target_files[0]).exists():
        tp = Path(target_files[0])
        txt = tp.read_text(encoding="utf-8", errors="replace")
        if "```" in txt:
            cleaned = "\n".join(l for l in txt.splitlines() if not l.lstrip().startswith("```"))
            tp.write_text(cleaned, encoding="utf-8")
            subprocess.run(["git", "add", str(tp)], check=False)
            subprocess.run(["git", "commit", "--amend", "--no-edit", "--quiet"], check=False)

    head_after = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    passed = False

    if res.returncode == 0 and head_before != head_after:
        passed = True
        gradle_task = "test"
        if target_files:
            m_mod = re.match(r"^(core-[^\\/]+)[\\/]", target_files[0])
            if m_mod:
                gradle_task = f":{m_mod.group(1)}:test"

        if Path("gradlew.bat").exists():
            log(f"апуск проверки: gradlew.bat {gradle_task}")
            g = subprocess.run(["cmd", "/c", "gradlew.bat", gradle_task, "--console=plain", "--quiet"], capture_output=True, text=True)
            if g.returncode != 0:
                passed = False
                with LOG_FILE.open("a", encoding="utf-8") as f:
                    f.write(g.stdout + "\n" + g.stderr + "\n")

        if passed and Path("scripts/check.sh").exists():
            c = subprocess.run(["bash", "scripts/check.sh"], capture_output=True, text=True)
            if c.returncode != 0:
                passed = False

    if passed:
        lines[idx] = re.sub(r"^- \[ \]", "- [x]", lines[idx])
        log(f"СХ [x]: {step}")
        done += 1
    else:
        if head_before != head_after:
            subprocess.run(["git", "reset", "--hard", head_before, "--quiet"], check=False)
        elif created_new and target_files:
            Path(target_files[0]).unlink(missing_ok=True)
        lines[idx] = re.sub(r"^- \[ \]", "- [!]", lines[idx])
        log(f" [!]: {step}")

    TASK_FILE.write_text("\n".join(lines) + "\n", encoding="utf-8-sig")
    time.sleep(3)

log(f"рогон завершён. спешно: {done}.")
