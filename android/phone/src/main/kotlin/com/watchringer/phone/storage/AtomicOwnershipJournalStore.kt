package com.watchringer.phone.storage

import android.content.Context
import com.watchringer.core.OwnershipJournalStore
import com.watchringer.core.OwnershipPhase
import com.watchringer.core.OwnershipRecord
import com.watchringer.core.RingerProfile
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject

/**
 * Atomic local ownership journal using temp-file + fsync + rename in app-private storage.
 */
class AtomicOwnershipJournalStore(context: Context) : OwnershipJournalStore {
    private val journalFile = File(context.filesDir, "ownership_journal.json")
    private val tempFile = File(context.filesDir, "ownership_journal.tmp")

    @Synchronized
    override fun read(): OwnershipRecord? {
        if (!journalFile.isFile) return null
        return try {
            val json = JSONObject(journalFile.readText(Charsets.UTF_8))
            OwnershipRecord(
                operationGeneration = json.getLong("gen"),
                originalProfile = RingerProfile.valueOf(json.getString("origProfile")),
                originalRingVolume = json.getInt("origVol"),
                expectedProfile = RingerProfile.valueOf(json.getString("expectedProfile")),
                phase = OwnershipPhase.valueOf(json.getString("phase")),
                sessionId = json.optString("sessionId", ""),
                updatedAtEpochMs = json.optLong("updatedAt", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    override fun writeAtomic(record: OwnershipRecord) {
        val json = JSONObject().apply {
            put("gen", record.operationGeneration)
            put("origProfile", record.originalProfile.name)
            put("origVol", record.originalRingVolume)
            put("expectedProfile", record.expectedProfile.name)
            put("phase", record.phase.name)
            put("sessionId", record.sessionId)
            put("updatedAt", record.updatedAtEpochMs)
        }
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        FileOutputStream(tempFile).use { fos ->
            fos.write(bytes)
            fos.flush()
            fos.fd.sync()
        }
        if (!tempFile.renameTo(journalFile)) {
            if (journalFile.exists()) {
                journalFile.delete()
            }
            tempFile.renameTo(journalFile)
        }
    }

    @Synchronized
    override fun clear() {
        if (tempFile.exists()) tempFile.delete()
        if (journalFile.exists()) journalFile.delete()
    }
}
