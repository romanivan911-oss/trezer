# Help & User Guide — TREZER

**TREZER** is a completely autonomous encrypted vault for notes, documents, and tables. The application has no internet access and transmits nothing outside your device. The sole permission in the release APK is the microphone (`RECORD_AUDIO`) for offline voice dictation.

---

## 1. Containers and the Static Pool (`Pool v3`)

* **Static Pool:** On first launch, TREZER initializes a pool of `N` files of **256 MiB** each (default: 5 slots = 1.25 GiB), filled with `CSPRNG` random bytes. The number of files and their sizes never change over the lifetime of the installation, and occupied slots are indistinguishable from random noise.
* **Multiple Independent Containers:** Inside any open container, nothing is visible about other containers — no lists, no counters, no metadata.
* **FIFO Ring Overwrite When Full (Important):** To ensure the app never leaks how many slots are used, creating a new container beyond `N` operates as a FIFO ring buffer and **silently overwrites the oldest container** without warning. Create your primary working container last and always keep an external backup.
* **File Names & Timestamps:** Pool file names are random and independent of passphrases. Modification times (`mtime`) and headers across all pool files are updated synchronously on every save, passphrase change, duress wipe, and lock event.

---

## 2. Unlocking With a Passphrase

* Enter your 7 Russian words on the unlock screen using the built-in keyboard and tap **«Готово»** (Done).
* **Normalization:** Letter case and differences between `ё` and `е` are normalized automatically; hyphens and extra spaces are ignored (`мост-ёж` and `мост еж` resolve to the exact same passphrase).
* **No Recovery:** If you lose your 7-word passphrase, the container cannot be opened. Write your primary passphrase down on paper and store it safely.
* A passphrase cannot match the primary passphrase or duress passphrase of any other container in the pool.

---

## 3. Duress Passphrase (Emergency Wipe)

* Configured per container under **Security & Keys («Безопасность и ключи») → Duress Slot («Дуресс-слот»)** and erases **only its own** container.
* Entering the duress passphrase on the unlock screen **immediately and irreversibly overwrites** the target container with `CSPRNG` cryptographic noise of the exact same size.
* The `.bin` file remains on disk, sibling containers remain untouched, and the screen displays the standard neutral error: **«Не удалось открыть хранилище»** (Failed to open vault).
* **Critical Warning:** A duress passphrase looks identical to a normal 7-word passphrase and cannot be viewed after creation (only replaced). If you accidentally enter your duress passphrase instead of your primary one and tap **«Готово»**, your container will be erased **irreversibly**. Keep your primary passphrase written on paper and store the duress passphrase only in memory.

---

## 4. Quick Screen Lock (6-Digit PIN)

* Configured or changed under **Security & Keys → Change 6-Digit PIN («Сменить 6-значный PIN»)** and stored inside the encrypted container.
* The quick-lock window is fixed at **3 minutes (180 seconds)** from screen-off or app backgrounding. Within this window, you can resume your session with the 6-digit PIN (`Argon2id`-protected).
* After **10 failed PIN attempts**, expiration of the 3-minute window, or tapping the red **Lock («Заблокировать»)** button, all keys are completely wiped from RAM and the 7-word passphrase is required again. Your configured PIN is preserved inside the encrypted settings and automatically restored upon your next passphrase login.

---

## 5. Documents, Tables, and Editor

* **`.txt` and `.md` (UTF-8) Only:** Spreadsheet and office formats (`.csv`, `.tsv`, `.xlsx`, `.docx`, `.pdf`) as well as images are not opened or imported.
* **Plain Monospace Rendering:** Markdown syntax (`#` headings, `-` lists, `>` quotes) and tables are displayed as plain monospace text rather than rendered grids.
* **Cursor & Custom Keyboard:** Tap any word or character to move the cursor. Comma (`,`) and period (`.`) sit directly beside the spacebar, with newline (`↵`) at the bottom right.
* **Tables & Explicit Save:** Use **«+ Таблица»** (+ Table) and **«+ Строка»** (+ Row) above the editor to insert Markdown table rows (`| Column 1 | Column 2 |`). Changes are written to the container only when you tap **«Сохранить»** (Save).

---

## 6. Offline Speech Dictation (`whisper.cpp`)

* Press and hold **«Удерживайте для диктовки»** (Hold to dictate) — speech recognition runs **100% locally on your phone** with zero network access.
* Recording duration adapts automatically to the selected model class: up to **15 seconds** for compact models (**Fast** / **Minimum**) and up to **30 seconds** for larger models (**Max** / **Balance**).
* Official model repository: **`https://huggingface.co`** (direct download buttons and links are built into **Security & Keys → Speech Recognition**). Download the desired `.bin` file in your browser and import it via **«Импорт»** (Import); only exact-size `ggml` model files are accepted:
  * **Max (`Максимум`)** — `ggml-small-q8_0.bin` (`264,464,607` bytes / ~252 MB, SHA-256: `49c8fb02b65e6049d5fa6c04f81f53b867b5ec9540406812c643f177317f779f`) — best accuracy on 8–12 GB RAM devices (up to 30 s);
  * **Balance (`Баланс`)** — `ggml-small-q5_1.bin` (`190,085,487` bytes / ~181 MB, SHA-256: `ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb`) — high accuracy on 6+ GB RAM devices (up to 30 s);
  * **Fast (`Быстро`)** — `ggml-base-q5_1.bin` (`59,707,625` bytes / ~59 MB, SHA-256: `422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898`) — optimal for 4 GB RAM devices (up to 15 s);
  * **Minimum (`Минимум`)** — `ggml-tiny-q5_1.bin` (`32,152,673` bytes / ~32 MB, SHA-256: `818710568da3ca15689e31a743197b520007872ff9576237bda97bd1b469c3d7`) — smallest footprint for 3–4 GB RAM devices (up to 15 s).

---

## 7. Container Backups and File Export

* **Container Backup (`Копия`):** Exports the entire encrypted `.bin` container via Android's system file picker (to Downloads or external USB storage) with the device-bound `Android Keystore` envelope stripped in RAM. Without your 7-word passphrase, the backup cannot be read; it can be imported into TREZER on another phone or decrypted on a PC using **`TrezerDecryptor.exe`**.
* **Note Export (`Выгрузка`):** Exports selected notes exclusively into an encrypted `.trezer` archive protected by your 7-word passphrase (plaintext export is disabled) and verified against the active container before writing. Decrypt `.trezer` archives on a PC using **`TrezerDecryptor.exe`**. Batch text import accepts `.txt` and `.md` (UTF-8) files: up to 20 files at once, 512 KB per file, 4 MB per batch.
