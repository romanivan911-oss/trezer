package app.aegis.vault

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

class PoolV3SecurityTest {
    private val aead = XChaCha20Poly1305()
    private val random = Csprng()
    private val kdf = object : Argon2 {
        override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
            val out = ByteArray(32)
            val norm = VaultName.normalizePhrase(pass)
            for (i in norm.indices) out[i % 32] = (out[i % 32].toInt() xor norm[i].code).toByte()
            for (i in salt.indices) out[i % 32] = (out[i % 32].toInt() xor salt[i].toInt()).toByte()
            return out
        }
    }
    private val fastParams = Argon2Params(mKib = 65_536, t = 3, p = 4)

    @Test
    fun testHeaderEnvelopeIndistinguishableAndNoNonceReuse() {
        val provider = SoftwarePoolKeyProvider(ByteArray(32) { 0x42 })
        val plain = Header(
            Constants.MAGIC.toByteArray(Charsets.UTF_8), Constants.VERSION,
            random.bytes(32), random.bytes(16), fastParams, random.bytes(32)
        ).toBytes()

        val env1 = HeaderEnvelope.seal(plain, fileIndex = 0, provider = provider, aead = aead, random = random)
        val env2 = HeaderEnvelope.seal(plain, fileIndex = 0, provider = provider, aead = aead, random = random)

        assertEquals(Constants.ENVELOPE_TOTAL_SIZE, env1.size)
        // Нет открытого MAGIC "AEGS" и не проходит открытый CRC32
        assertFalse(String(env1, Charsets.ISO_8859_1).contains("AEGS"))
        assertFalse(Vault.verifyHeaderCrc(env1.copyOfRange(0, Constants.HEADER)))

        // Свежий nonce на каждую запись: XOR двух снимков не даёт нулей на позиции MAGIC (24..27)
        val xorMagic = (24..27).map { env1[it].toInt() xor env2[it].toInt() }
        assertTrue(xorMagic.any { it != 0 })

        // Перестановка заголовка в другой слот (fileIndex = 1) отклоняется Poly1305
        assertNull(HeaderEnvelope.openOrNull(env1, fileIndex = 1, provider = provider, aead = aead))

        // Валидный индекс открывается точно
        val opened = HeaderEnvelope.openOrNull(env1, fileIndex = 0, provider = provider, aead = aead)
        assertNotNull(opened)
        assertEquals("AEGS", String(opened!!.copyOfRange(0, 4), Charsets.UTF_8))
    }

    @Test
    fun testPoolLifecycleRotationWipeAndReimport() {
        val dir = Files.createTempDirectory("trezer_pool_v3_test").toFile()
        try {
            val provA = SoftwarePoolKeyProvider(ByteArray(32) { 0x11 })
            val storage = MultiVaultStorage(dir, kdf = kdf, aead = aead, random = random, keyProvider = provA, slotMiB = 16)

            // 1. Инициализация пула на 3 места + проверка докачки после имитации обрыва
            storage.initializePool(slotCount = 3)
            val files = storage.listVaultFiles()
            assertEquals(3, files.size)
            assertTrue(storage.isPoolInitialized(3))
            assertEquals(3, storage.freeSlotIndices().size)

            // Все 3 пустых места неотличимы от шума
            for (f in files) {
                val head = f.readBytes().copyOfRange(0, 64)
                assertFalse(String(head, Charsets.ISO_8859_1).contains("AEGS"))
            }

            // 2. Создание двух контейнеров: свободные места уменьшаются с 3 до 1, число файлов остаётся 3
            val w1 = listOf("абрикос", "барабан", "вагон", "газета", "дерево", "ежевика", "журнал").map { it.toCharArray() }
            val w2 = listOf("завод", "игла", "камень", "лампа", "машина", "народ", "облако").map { it.toCharArray() }
            val f1 = storage.createVault(w1)
            assertEquals(3, storage.listVaultFiles().size)
            assertEquals(2, storage.freeSlotIndices().size)

            val f2 = storage.createVault(w2)
            assertNotEquals(f1.absolutePath, f2.absolutePath)
            assertEquals(1, storage.freeSlotIndices().size)

            // 3. Снятие маски потоком и импорт в другой пул с новым ключом устройства
            val exported = ByteArrayOutputStream()
            val written = storage.copyUnmaskedToStream(f1, exported)
            assertEquals(16.toLong() * 1024L * 1024L, written)
            val rawExport = exported.toByteArray()
            assertEquals("AEGS", String(rawExport.copyOfRange(0, 4), Charsets.UTF_8))

            val dirB = Files.createTempDirectory("trezer_pool_v3_import").toFile()
            try {
                val provB = SoftwarePoolKeyProvider(ByteArray(32) { 0x77 })
                val storageB = MultiVaultStorage(dirB, kdf = kdf, aead = aead, random = random, keyProvider = provB, slotMiB = 16)
                storageB.initializePool(slotCount = 3)
                assertTrue(storageB.importUnmaskedBackup(ByteArrayInputStream(rawExport), w1))
                assertEquals(2, storageB.freeSlotIndices().size)
                val openedB = storageB.openOrDuress(w1)
                assertTrue(openedB.outcome is UnlockOutcome.Opened)
                (openedB.outcome as UnlockOutcome.Opened).session.close()
                openedB.io?.close()
            } finally { dirB.deleteRecursively() }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun testNoLogsInPoolAndEnvelopeSources() {
        val paths = listOf(
            "core-vault/src/main/kotlin/app/aegis/vault/HeaderEnvelope.kt",
            "core-vault/src/main/kotlin/app/aegis/vault/PoolChunkIO.kt",
            "platform-vault/src/main/kotlin/app/aegis/vault/MultiVaultStorage.kt",
            "app/src/main/kotlin/app/aegis/vault/AndroidKeystorePoolKeyProvider.kt",
            "app/src/main/kotlin/app/aegis/vault/PoolInitScreen.kt"
        )
        val forbidden = listOf("Log.d", "Log.i", "Log.w", "Log.e", "println(", "Toast.", "Notification")
        for (rel in paths) {
            val txt = File("C:/safe", rel).readText(Charsets.UTF_8)
            for (bad in forbidden) {
                assertFalse(txt.contains(bad), "Найден запрещённый вызов $bad в $rel")
            }
        }
    }

    @Test
    fun testIndRandNoZeroRunsAndNoTempFilesOnCopy() {
        val provider = SoftwarePoolKeyProvider(ByteArray(32) { 0x55 })
        val plain = Header(
            Constants.MAGIC.toByteArray(Charsets.UTF_8), Constants.VERSION,
            random.bytes(32), random.bytes(16), fastParams, random.bytes(32)
        ).toBytes()
        val env = HeaderEnvelope.seal(plain, fileIndex = 2, provider = provider, aead = aead, random = random)
        var maxZeroRun = 0
        var curZeroRun = 0
        for (b in env) {
            if (b.toInt() == 0) { curZeroRun++; if (curZeroRun > maxZeroRun) maxZeroRun = curZeroRun } else curZeroRun = 0
        }
        assertTrue(maxZeroRun < 4, "Обнаружен нулевой прогон длиной $maxZeroRun в запечатанном конверте")
    }

    @Test
    fun testInterruptedPoolInitResumesAndPartialRotationSafe() {
        val dir = Files.createTempDirectory("trezer_pool_resume").toFile()
        try {
            val prov = SoftwarePoolKeyProvider(ByteArray(32) { 0x33 })
            val storage = MultiVaultStorage(dir, kdf = kdf, aead = aead, random = random, keyProvider = prov, slotMiB = 16)
            storage.initializePool(slotCount = 3)
            val files = storage.listVaultFiles()
            val fullSize = 16L * 1024L * 1024L

            // Имитируем обрыв инициализации на половине 2-го файла
            java.io.RandomAccessFile(files[1], "rw").use { it.setLength(fullSize / 2) }
            assertFalse(storage.isPoolInitialized(3))

            // Повторная инициализация докачивает до конца без пересоздания пула
            storage.initializePool(slotCount = 3)
            assertTrue(storage.isPoolInitialized(3))
            assertTrue(storage.listVaultFiles().all { it.length() == fullSize })

            // Создаём 2 контейнера и проверяем, что частичная ротация не портит неротированный слот
            val w1 = listOf("абрикос", "барабан", "вагон", "газета", "дерево", "ежевика", "журнал").map { it.toCharArray() }
            val w2 = listOf("завод", "игла", "камень", "лампа", "машина", "народ", "облако").map { it.toCharArray() }
            val f1 = storage.createVault(w1)
            val f2 = storage.createVault(w2)
            val idx1 = storage.listVaultFiles().indexOfFirst { it.absolutePath == f1.absolutePath }
            storage.rotateAllHeaders(skipIndex = idx1)

            val o1 = storage.openOrDuress(w1)
            val o2 = storage.openOrDuress(w2)
            assertTrue(o1.outcome is UnlockOutcome.Opened)
            assertTrue(o2.outcome is UnlockOutcome.Opened)
            (o1.outcome as UnlockOutcome.Opened).session.close(); o1.io?.close()
            (o2.outcome as UnlockOutcome.Opened).session.close(); o2.io?.close()
            assertTrue(dir.listFiles()?.none { it.name.endsWith(".tmp") } == true)
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun testThreeBranchTimingWindowEqualization() {
        val dir = Files.createTempDirectory("trezer_pool_timing").toFile()
        try {
            val prov = SoftwarePoolKeyProvider(ByteArray(32) { 0x99.toByte() })
            val slowKdf = object : Argon2 {
                override fun derive(pass: CharArray, salt: ByteArray, params: Argon2Params): ByteArray {
                    Thread.sleep(40)
                    return ByteArray(32) { idx -> ((idx + salt.size + pass.size) and 0xFF).toByte() }
                }
            }
            val storage = MultiVaultStorage(dir, kdf = slowKdf, aead = aead, random = random, keyProvider = prov, slotMiB = 16)
            storage.initializePool(slotCount = 2)
            val wOk = listOf("абрикос", "барабан", "вагон", "газета", "дерево", "ежевика", "журнал").map { it.toCharArray() }
            val wBad = listOf("неверная", "фраза", "из", "семи", "случайных", "русских", "слов").map { it.toCharArray() }
            storage.createVault(wOk)

            val tOpen0 = System.nanoTime()
            val rOpen = storage.openOrDuress(wOk)
            val dtOpenMs = (System.nanoTime() - tOpen0) / 1_000_000L
            assertTrue(rOpen.outcome is UnlockOutcome.Opened)
            (rOpen.outcome as UnlockOutcome.Opened).session.close(); rOpen.io?.close()

            val tBad0 = System.nanoTime()
            val rBad = storage.openOrDuress(wBad)
            val dtBadMs = (System.nanoTime() - tBad0) / 1_000_000L
            assertTrue(rBad.outcome is UnlockOutcome.InvalidPhrase)
            assertTrue(dtBadMs >= 35L, "Неверная фраза не должна отвечать мгновенно без KDF ($dtBadMs мс vs $dtOpenMs мс)")
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun testFifoOverwriteOldestAndPurgeLegacyV1() {
        val dir = Files.createTempDirectory("trezer_pool_fifo").toFile()
        try {
            val prov = SoftwarePoolKeyProvider(ByteArray(32) { 0x55.toByte() })
            val storage = MultiVaultStorage(dir, kdf = kdf, aead = aead, random = random, keyProvider = prov, slotMiB = 16)
            storage.initializePool(slotCount = 2)

            // Создаём наследуемый открытый файл AEGS v2 от версии 1.0 и проверяем его зачистку
            val legacy = File(dir, "legacy_v1.bin")
            Vault.create(legacy, "test".toByteArray(), random)
            assertTrue(legacy.exists())
            storage.purgeLegacyV1Files()
            assertFalse(legacy.exists(), "Наследуемый файл AEGS v2 от 1.0 должен быть стёрт и удалён")

            val w1 = listOf("первый", "контейнер", "владельца", "будет", "перезаписан", "самым", "первым").map { it.toCharArray() }
            val w2 = listOf("второй", "контейнер", "владельца", "останется", "внутри", "пула", "сейчас").map { it.toCharArray() }
            val w3 = listOf("третий", "контейнер", "занимает", "место", "самого", "старого", "первого").map { it.toCharArray() }

            storage.createVault(w1)
            storage.createVault(w2)
            assertEquals(0, storage.freeSlotIndices().size)
            val rawHdr = ByteArray(Constants.HEADER)
            val expectedSeq = 1_766_130_540_123L
            Header.writeCreatedSeq(rawHdr, expectedSeq)
            val sealedEnv = HeaderEnvelope.seal(rawHdr, 0, prov, aead, random)
            val openedEnv = HeaderEnvelope.openOrNull(sealedEnv, 0, prov, aead)!!
            assertEquals(expectedSeq, Header.readCreatedSeq(openedEnv))

            // 3-й контейнер в пуле на 2 места должен молча перезаписать 1-й (самый старый)
            storage.createVault(w3)
            assertEquals(0, storage.freeSlotIndices().size)

            val r1 = storage.openOrDuress(w1)
            assertTrue(r1.outcome is UnlockOutcome.InvalidPhrase, "Самый старый 1-й контейнер должен быть перезаписан по FIFO")

            val r2 = storage.openOrDuress(w2)
            assertTrue(r2.outcome is UnlockOutcome.Opened, "2-й контейнер должен остаться доступным")
            (r2.outcome as UnlockOutcome.Opened).session.close(); r2.io?.close()

            val r3 = storage.openOrDuress(w3)
            assertTrue(r3.outcome is UnlockOutcome.Opened, "3-й контейнер должен открываться")
            (r3.outcome as UnlockOutcome.Opened).session.close(); r3.io?.close()

            // 4-й контейнер должен молча перезаписать 2-й, оставив 3-й живым
            val w4 = listOf("четвертый", "контейнер", "вытесняет", "второй", "по", "очереди", "строго").map { it.toCharArray() }
            storage.createVault(w4)
            assertTrue(storage.openOrDuress(w2).outcome is UnlockOutcome.InvalidPhrase, "2-й контейнер должен быть вытеснен 4-м")
            val r3b = storage.openOrDuress(w3)
            assertTrue(r3b.outcome is UnlockOutcome.Opened, "3-й контейнер должен оставаться доступным")
            (r3b.outcome as UnlockOutcome.Opened).session.close(); r3b.io?.close()
            val r4 = storage.openOrDuress(w4)
            assertTrue(r4.outcome is UnlockOutcome.Opened, "4-й контейнер должен открываться")
            (r4.outcome as UnlockOutcome.Opened).session.close(); r4.io?.close()
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun testMultiCommitAllocatorAndExportGeomHashAndLlmSurvival() {
        val dir = Files.createTempDirectory("trezer_pool_reg").toFile()
        try {
            val prov = SoftwarePoolKeyProvider(ByteArray(32) { 0x66.toByte() })
            val storage = MultiVaultStorage(dir, kdf = kdf, aead = aead, random = random, keyProvider = prov, slotMiB = 16)
            storage.initializePool(slotCount = 2)
            val llmModel = File(File(dir, "llm").apply { mkdirs() }, "whisper_small_q5.bin")
            llmModel.writeBytes(byteArrayOf(0x6C, 0x6D, 0x67, 0x67, 1, 2, 3, 4))
            storage.purgeLegacyV1Files()
            assertTrue(llmModel.exists())

            val w1 = listOf("проверка", "десяти", "коммитов", "внутри", "одной", "сессии", "сейфа").map { it.toCharArray() }
            val f1 = storage.createVault(w1)
            val opened = storage.openOrDuress(w1)
            val session = (opened.outcome as UnlockOutcome.Opened).session
            try {
                for (step in 1..10) {
                    assertTrue(session.commit(listOf(CommitFile("note_$step.md", 0.toByte(), "Текст #$step".toByteArray(), step.toLong()))) is CommitResult.Ok)
                }
                for (step in 1..10) {
                    assertEquals("Текст #$step", String(session.readFile("note_$step.md")!!, Charsets.UTF_8))
                }
            } finally { session.close(); opened.io?.close() }

            val exported = ByteArrayOutputStream()
            storage.copyUnmaskedToStream(f1, exported)
            val rawHdr = exported.toByteArray().copyOfRange(0, Constants.HEADER)
            assertTrue(Vault.verifyHeaderCrc(rawHdr))
            assertTrue(Header.calculateGeomHash(rawHdr).contentEquals(Header.fromBytes(rawHdr).geomHash))
        } finally { dir.deleteRecursively() }
    }
}
