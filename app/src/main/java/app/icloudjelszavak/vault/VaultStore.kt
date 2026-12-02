package app.icloudjelszavak.vault

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

data class StoredCredential(val id: String, val payload: ByteArray, val updatedAtEpochMs: Long)

class VaultStore(context: Context) : SQLiteOpenHelper(
    context,
    context.noBackupFilesDir.resolve("vault.db").absolutePath,
    null,
    1,
) {
    private val listeners = linkedSetOf<() -> Unit>()

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE credentials (
                id TEXT PRIMARY KEY NOT NULL,
                payload BLOB NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun observe(): Flow<List<StoredCredential>> = callbackFlow {
        val listener: () -> Unit = { trySend(readAll()) }
        synchronized(listeners) { listeners += listener }
        trySend(readAll())
        awaitClose { synchronized(listeners) { listeners -= listener } }
    }.flowOn(Dispatchers.IO)

    fun readAll(): List<StoredCredential> = synchronized(this) {
        readableDatabase.rawQuery("SELECT id, payload, updated_at FROM credentials", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        StoredCredential(
                            id = cursor.getString(0),
                            payload = cursor.getBlob(1),
                            updatedAtEpochMs = cursor.getLong(2),
                        ),
                    )
                }
            }
        }
    }

    fun upsert(row: StoredCredential) {
        synchronized(this) {
            writableDatabase.execSQL(
                "INSERT OR REPLACE INTO credentials (id, payload, updated_at) VALUES (?, ?, ?)",
                arrayOf(row.id, row.payload, row.updatedAtEpochMs),
            )
        }
        notifyChanged()
    }

    fun deleteIds(ids: List<String>) {
        if (ids.isEmpty()) return
        synchronized(this) {
            val marks = ids.joinToString(",") { "?" }
            writableDatabase.execSQL("DELETE FROM credentials WHERE id IN ($marks)", ids.toTypedArray())
        }
        notifyChanged()
    }

    fun deleteAll() {
        synchronized(this) { writableDatabase.execSQL("DELETE FROM credentials") }
        notifyChanged()
    }

    private fun notifyChanged() {
        val current = synchronized(listeners) { listeners.toList() }
        current.forEach { it() }
    }
}
