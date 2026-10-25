package com.example.expensetracker.data.backup

import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.expensetracker.R
import com.example.expensetracker.data.db.AppDatabase
import com.example.expensetracker.i18n.UiText
import com.example.expensetracker.i18n.text
import com.example.expensetracker.data.db.SharedExpenseWithDetails
import com.example.expensetracker.data.db.toDomain
import com.example.expensetracker.data.files.ReceiptStore
import com.example.expensetracker.data.prefs.AppSettings
import com.example.expensetracker.data.security.Crypto
import com.example.expensetracker.domain.money.ExchangeRate
import com.example.expensetracker.domain.money.Money
import com.example.expensetracker.domain.report.Entry
import com.example.expensetracker.domain.report.Ledger
import com.example.expensetracker.domain.report.Reports
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException

/** A user-facing backup problem; [text] is translated when shown. */
open class BackupException(val text: UiText) : Exception(text.toString())

/** The backup is encrypted and needs (another) password. */
class PasswordRequiredException(val wrongPassword: Boolean) :
    BackupException(text(if (wrongPassword) R.string.backup_wrong_password else R.string.backup_password_needed))

/** A backup that was read and checked but not applied yet. */
class PendingImport(
    val manifest: BackupManifest,
    val payload: BackupPayload,
    val receipts: Map<String, ByteArray>,
)

/**
 * Local backup file (`.mmbackup`).
 *
 * Format 2: a ZIP with `manifest.json` and either `content.zip` (plain) or `content.bin`
 * (AES-256-GCM encrypted `content.zip`). `content.zip` holds `data.json` and `receipts/<name>`.
 * Format 1 (first release): `manifest.json` + `data.json` directly in the outer ZIP; still readable.
 *
 * Files are read and written only through URIs the user picked; nothing is uploaded anywhere.
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val settings: AppSettings,
    private val receipts: ReceiptStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun suggestedFileName(): String =
        "money-backup-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date(clock())) + ".mmbackup"

    /** Writes a backup to [uri]; with a [password] the content is encrypted. */
    suspend fun export(uri: Uri, password: String? = null): BackupManifest = withContext(Dispatchers.IO) {
        val output = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw BackupException(text(R.string.backup_err_open))
        output.use { write(it, password) }
    }

    /** Reads, verifies and validates a backup without changing anything. */
    suspend fun read(uri: Uri, password: String? = null): PendingImport = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BackupException(text(R.string.backup_err_open))
        input.use { parse(it, password) }
    }

    suspend fun readFile(file: File): PendingImport = withContext(Dispatchers.IO) { file.inputStream().use { parse(it, null) } }

    /**
     * Applies [pending]. A safety copy of the current data is written first; the database change
     * itself is a single transaction, so on any failure the current data stays untouched.
     */
    suspend fun apply(pending: PendingImport, mode: ImportMode): File = withContext(Dispatchers.IO) {
        val safety = writeSafetyCopy()
        val dao = database.backupDao()
        val incoming = pending.payload.data
        val result = when (mode) {
            ImportMode.REPLACE -> incoming
            ImportMode.MERGE -> BackupRules.merge(dao.snapshot(), incoming)
        }
        val problems = BackupRules.validate(result)
        if (problems.isNotEmpty()) throw BackupException(text(R.string.backup_err_invalid, problems.first()))
        // Photos first: harmless if the database step then fails.
        pending.receipts.forEach { (name, bytes) -> if (!receipts.exists(name)) receipts.write(name, bytes) }
        dao.replaceAll(result)

        val incomingSettings = pending.payload.settings
        val rates = incomingSettings.rates.map { ExchangeRate(it.from, it.to, it.rate, it.enteredAt) }
        if (mode == ImportMode.REPLACE) {
            settings.restore(incomingSettings.mainCurrency, rates)
            settings.setPresets(incomingSettings.splitPresets.mapNotNull { it.toDomain() })
            settings.setCards(incomingSettings.loyaltyCards.map { it.toDomain() })
        } else {
            rates.filter { r -> settings.rates.value.none { it.from == r.from && it.to == r.to } }
                .forEach { settings.setRate(it.from, it.to, it.rate) }
            // Merge keeps the presets here and adds the ones this phone does not have yet.
            val have = settings.splitPresets.value.map { it.id }.toSet()
            incomingSettings.splitPresets.mapNotNull { it.toDomain() }.filter { it.id !in have }.forEach { runCatching { settings.savePreset(it) } }
            val haveCards = settings.loyaltyCards.value.map { it.id }.toSet()
            incomingSettings.loyaltyCards.map { it.toDomain() }.filter { it.id !in haveCards }.forEach { runCatching { settings.saveCard(it) } }
        }
        safety
    }

    /** Spreadsheet-friendly history of the owner's entries (not a restorable backup). */
    suspend fun exportCsv(uri: Uri) = withContext(Dispatchers.IO) {
        val data = database.backupDao().snapshot()
        val ledger = Ledger(
            accounts = data.accounts.map { it.toDomain() },
            categories = data.categories.map { it.toDomain() },
            transactions = data.transactions.filter { it.deletedAt == null }.map { it.toDomain() },
            people = data.people.map { it.toDomain() },
            expenses = data.expenses.filter { it.deletedAt == null }.map { e ->
                SharedExpenseWithDetails(e, data.payers.filter { it.expenseId == e.id }, data.shares.filter { it.expenseId == e.id }).toDomain()
            },
            settlements = data.settlements.filter { it.deletedAt == null }.map { it.toDomain() },
        )
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw BackupException(text(R.string.backup_err_open))
        output.bufferedWriter().use { w ->
            w.write("Date,Kind,Description,Category,Account,Amount,Currency,My share,Paid by\n")
            val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            Reports.entries(ledger).forEach { e ->
                val row = when (e) {
                    is Entry.Personal -> listOf(
                        e.transaction.type.name.lowercase(),
                        listOf(e.transaction.note, e.transaction.description).filter { it.isNotBlank() }.joinToString(" - "),
                        ledger.category(e.transaction.categoryId)?.name.orEmpty(),
                        ledger.account(e.transaction.accountId)?.name.orEmpty() +
                            (ledger.account(e.transaction.toAccountId)?.let { " -> ${it.name}" } ?: ""),
                        Money.toPlain(e.transaction.amountMinor, e.currency), e.currency,
                        "", "",
                    )
                    is Entry.Shared -> listOf(
                        "shared expense", e.expense.description,
                        ledger.category(e.expense.categoryId)?.name.orEmpty(),
                        e.expense.payers.mapNotNull { ledger.account(it.accountId)?.name }.joinToString(" "),
                        Money.toPlain(e.expense.totalMinor, e.currency), e.currency,
                        Money.toPlain(e.selfShareMinor, e.currency),
                        e.expense.payers.joinToString(" ") { ledger.person(it.personId)?.name.orEmpty() },
                    )
                    is Entry.Payment -> listOf(
                        "settlement",
                        "${ledger.person(e.settlement.fromPersonId)?.name} paid ${ledger.person(e.settlement.toPersonId)?.name}",
                        "", ledger.account(e.settlement.accountId)?.name.orEmpty(),
                        Money.toPlain(e.settlement.amountMinor, e.currency), e.currency, "", "",
                    )
                }
                w.write((listOf(dateFormat.format(Date(e.date))) + row).joinToString(",") { csv(it) } + "\n")
            }
        }
    }

    /** Most recent automatic safety copies (newest first). */
    fun safetyCopies(): List<File> =
        safetyDir().listFiles { f -> f.name.endsWith(".mmbackup") }?.sortedByDescending { it.lastModified() }.orEmpty()

    private suspend fun write(output: OutputStream, password: String?): BackupManifest {
        val data = database.backupDao().snapshot()
        val payload = BackupPayload(
            BackupSettings(
                settings.mainCurrency.value,
                settings.rates.value.map { BackupRate(it.from, it.to, it.rate, it.enteredAt) },
                settings.splitPresets.value.map { AppSettings.StoredPreset.of(it) },
                settings.loyaltyCards.value.map { AppSettings.StoredCard.of(it) },
            ),
            data,
        )
        val photos = data.receiptNames().mapNotNull { name -> receipts.read(name)?.let { name to it } }

        // Inner ZIP: data + photos.
        val inner = ByteArrayOutputStream()
        ZipOutputStream(inner).use { zip ->
            zip.putNextEntry(ZipEntry(DATA))
            zip.write(json.encodeToString(BackupPayload.serializer(), payload).toByteArray())
            zip.closeEntry()
            photos.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(RECEIPTS + name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        var content = inner.toByteArray()
        var salt: ByteArray? = null
        var iv: ByteArray? = null
        if (!password.isNullOrEmpty()) {
            salt = Crypto.randomBytes(16)
            iv = Crypto.randomBytes(12)
            content = Crypto.encrypt(content, Crypto.deriveKey(password.toCharArray(), salt), iv)
        }
        val manifest = BackupManifest(
            format = FORMAT,
            schemaVersion = AppDatabase.VERSION,
            appVersion = appVersion(),
            createdAt = clock(),
            deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            counts = data.counts(),
            dataSha256 = sha256(content),
            encrypted = salt != null,
            salt = salt?.let(Crypto::hex),
            iv = iv?.let(Crypto::hex),
            iterations = if (salt != null) Crypto.DEFAULT_ITERATIONS else 0,
            receiptCount = photos.size,
        )
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(if (manifest.encrypted) CONTENT_ENCRYPTED else CONTENT))
            zip.write(content)
            zip.closeEntry()
        }
        return manifest
    }

    private fun parse(input: InputStream, password: String?): PendingImport {
        val outer = unzip(input)
        val manifest = try {
            json.decodeFromString(BackupManifest.serializer(), String(outer[MANIFEST] ?: throw BackupException(text(R.string.backup_err_missing))))
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(text(R.string.backup_err_damaged))
        }
        if (manifest.format !in 1..FORMAT) throw BackupException(text(R.string.backup_err_format, manifest.format))
        if (manifest.schemaVersion > AppDatabase.VERSION) {
            throw BackupException(text(R.string.backup_err_newer))
        }

        val dataBytes: ByteArray
        val photos = mutableMapOf<String, ByteArray>()
        if (manifest.format == 1) {
            dataBytes = outer[DATA] ?: throw BackupException(text(R.string.backup_err_missing))
            if (sha256(dataBytes) != manifest.dataSha256) throw BackupException(text(R.string.backup_err_checksum))
        } else {
            var content = outer[if (manifest.encrypted) CONTENT_ENCRYPTED else CONTENT] ?: throw BackupException(text(R.string.backup_err_missing))
            if (sha256(content) != manifest.dataSha256) throw BackupException(text(R.string.backup_err_checksum))
            if (manifest.encrypted) {
                if (password.isNullOrEmpty()) throw PasswordRequiredException(wrongPassword = false)
                val key = Crypto.deriveKey(password.toCharArray(), Crypto.unhex(manifest.salt.orEmpty()), manifest.iterations)
                content = try {
                    Crypto.decrypt(content, key, Crypto.unhex(manifest.iv.orEmpty()))
                } catch (e: AEADBadTagException) {
                    throw PasswordRequiredException(wrongPassword = true)
                }
            }
            val inner = unzip(ByteArrayInputStream(content))
            dataBytes = inner[DATA] ?: throw BackupException(text(R.string.backup_err_missing))
            inner.filterKeys { it.startsWith(RECEIPTS) }.forEach { (path, bytes) ->
                val name = File(path.removePrefix(RECEIPTS)).name
                if (name.isNotEmpty()) photos[name] = bytes
            }
        }
        val payload = try {
            json.decodeFromString(BackupPayload.serializer(), String(dataBytes))
        } catch (e: Exception) {
            throw BackupException(text(R.string.backup_err_damaged))
        }
        val problems = BackupRules.validate(payload.data)
        if (problems.isNotEmpty()) throw BackupException(text(R.string.backup_err_invalid, problems.first()))
        return PendingImport(manifest, payload, photos)
    }

    private fun unzip(input: InputStream): Map<String, ByteArray> {
        val entries = mutableMapOf<String, ByteArray>()
        var total = 0L
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val bytes = zip.readLimited()
                        total += bytes.size
                        if (total > MAX_TOTAL_BYTES) throw BackupException(text(R.string.backup_err_too_large))
                        entries[entry.name] = bytes
                    }
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(text(R.string.backup_err_not_backup))
        }
        return entries
    }

    private suspend fun writeSafetyCopy(): File {
        val dir = safetyDir().apply { mkdirs() }
        val file = File(dir, "before-import-${clock()}.mmbackup")
        file.outputStream().use { write(it, password = null) }
        safetyCopies().drop(KEEP_SAFETY_COPIES).forEach { it.delete() }
        return file
    }

    private fun safetyDir() = File(context.filesDir, "backups")

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    private fun ZipInputStream.readLimited(): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_TOTAL_BYTES) throw BackupException(text(R.string.backup_err_too_large))
        }
        return out.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String = Crypto.hex(MessageDigest.getInstance("SHA-256").digest(bytes))

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

    private companion object {
        const val FORMAT = 2
        const val MANIFEST = "manifest.json"
        const val DATA = "data.json"
        const val CONTENT = "content.zip"
        const val CONTENT_ENCRYPTED = "content.bin"
        const val RECEIPTS = "receipts/"
        const val MAX_TOTAL_BYTES = 200L * 1024 * 1024
        const val KEEP_SAFETY_COPIES = 5
    }
}
