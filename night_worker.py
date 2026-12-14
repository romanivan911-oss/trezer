import os, re, subprocess, time, urllib.request
from pathlib import Path

TASK_FILE = Path("TASK.md")
MAP_FILE = Path("PROJECT_MAP.md")
CHEATSHEET = next(Path(".").glob("03_*.md"), Path("03_Ш.md"))
LOG_FILE = Path("night_worker.log")
MAX_STEPS = 50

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

log(f"OK: Сервер модели на {api_base}")
os.environ["NO_PROXY"] = "127.0.0.1,localhost"
os.environ["PYTHONIOENCODING"] = "utf-8"

def run_aider(target_files, read_files, prompt):
    cmd = [
        "aider", *target_files,
        "--openai-api-base", api_base,
        "--openai-api-key", "local",
        "--model", "openai/Qwen3-Coder-30B-A3B",
        "--edit-format", "whole",
        "--no-pretty", "--no-show-model-warnings", "--no-show-release-notes",
        "--yes-always", "--message", prompt
    ]
    for rf in read_files:
        if Path(rf).exists():
            cmd.extend(["--read", str(rf)])
    res = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    with LOG_FILE.open("a", encoding="utf-8") as f:
        f.write(res.stdout + "\n" + res.stderr + "\n")
    return res.returncode == 0

def clean_fences(file_path):
    tp = Path(file_path)
    if tp.exists():
        txt = tp.read_text(encoding="utf-8", errors="replace")
        if "```" in txt:
            cleaned = "\n".join(l for l in txt.splitlines() if not l.lstrip().startswith("```"))
            tp.write_text(cleaned, encoding="utf-8")
            subprocess.run(["git", "add", str(tp)], check=False)
            subprocess.run(["git", "commit", "--amend", "--no-edit", "--quiet"], check=False)

done = 0
while done < MAX_STEPS:
    lines = TASK_FILE.read_text(encoding="utf-8-sig").splitlines()
    idx, step = -1, ""
    for i, line in enumerate(lines):
        m = re.match(r"^- \[ \] (.+)\$", line)
        if m:
            cand = m.group(1)
            if not re.search(r"(^Шаг (1|119):|wordlist_ru\.txt|Я Т|роверить вручную|америть)", cand):
                idx, step = i, cand
                break

    if idx == -1:
        log("се задачи из TASK.md пройдены!")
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

    # Собираем существующие файлы модуля в read-only контекст, чтобы модель видела соседние классы
    read_context = [CHEATSHEET, MAP_FILE]
    if target_files:
        mod_root = Path(target_files[0]).parts[0]
        if Path(mod_root).exists():
            for existing_kt in Path(mod_root).rglob("*.kt"):
                if str(existing_kt) != target_files[0]:
                    read_context.append(existing_kt)

    head_before = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()

    prompt = (
        f"ыполни строго одну задачу: {step}\n"
        f"пирайся на архитектуру из {MAP_FILE.name}, запреты из {CHEATSHEET.name} (MAGIC = \"AEGS\", без String для паролей, без INTERNET, без flush) и соседние классы модуля.\n"
        f"акет файлов: package app.aegis.vault\n"
        f"ыведи полный, чистый, компилируемый код файла целиком без заглушек TODO и без markdown-разметки ```."
    )

    ok_aider = run_aider(target_files, read_context, prompt)
    if target_files:
        clean_fences(target_files[0])

    head_after = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    passed = False

    if ok_aider and head_before != head_after:
        gradle_task = "test"
        if target_files:
            m_mod = re.match(r"^(core-[^\\/]+)[\\/]", target_files[0])
            if m_mod:
                gradle_task = f":{m_mod.group(1)}:test"

        if Path("gradlew.bat").exists() and gradle_task != "test":
            log(f"роверка компиляции и тестов: gradlew.bat {gradle_task}")
            g = subprocess.run(["cmd", "/c", "gradlew.bat", gradle_task, "--console=plain", "--quiet"], capture_output=True, text=True, encoding="utf-8", errors="replace")
            if g.returncode == 0:
                passed = True
            else:
                # 1 быстрая попытка поправить ошибку компиляции по логу Gradle
                err_lines = "\n".join([l for l in (g.stdout + "\n" + g.stderr).splitlines() if "e:" in l or "FAILURE" in l or "Assertion" in l][:25])
                log("шибка сборки/теста, отправляем стектрейс модели на исправление...")
                fix_prompt = f"справь ошибку компиляции или теста в подключенном файле по логу Gradle:\n{err_lines}"
                run_aider(target_files, read_context, fix_prompt)
                if target_files:
                    clean_fences(target_files[0])
                g2 = subprocess.run(["cmd", "/c", "gradlew.bat", gradle_task, "--console=plain", "--quiet"], capture_output=True, text=True, encoding="utf-8", errors="replace")
                if g2.returncode == 0:
                    passed = True
                else:
                    with LOG_FILE.open("a", encoding="utf-8") as f:
                        f.write(g2.stdout + "\n" + g2.stderr + "\n")
        else:
            passed = True

        if passed and Path("scripts/check.sh").exists():
            c = subprocess.run(["bash", "scripts/check.sh"], capture_output=True, text=True)
            if c.returncode != 0:
                log("арушены правила в scripts/check.sh!")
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
    time.sleep(2)

log(f"Сессия завершена. ыполнено шагов: {done}.")
