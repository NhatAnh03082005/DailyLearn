package com.example.dailylearn.feature.assessment

import android.util.AtomicFile
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

internal class AssessmentStorage(directory: File, owner: StudySession, seminarMode: Boolean) {
    init {
        require(owner.userId.isNotBlank() && owner.workspaceId.isNotBlank())
    }

    private val scope = JSONArray(listOf(owner.userId, owner.workspaceId)).toString()
    private val digest = MessageDigest.getInstance("SHA-256").digest(scope.toByteArray(Charsets.UTF_8))
    private val scopeDirectory = File(
        File(directory, if (seminarMode) "assessment-seminar" else "assessment"),
        digest.joinToString("") { "%02x".format(it) },
    )

    suspend fun <T> read(name: String, decode: (JSONArray) -> T): T = withContext(Dispatchers.IO) {
        synchronized(lock) { decode(readRows(file(name))) }
    }

    suspend fun <T> update(name: String, change: (JSONArray) -> T): T = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val file = file(name)
            val rows = readRows(file)
            val result = change(rows)
            val payload = JSONObject().put("schemaVersion", 1).put("rows", rows)
                .toString().toByteArray(Charsets.UTF_8)
            val output = file.startWrite()
            try {
                output.write(payload)
                output.fd.sync()
            } catch (failure: Exception) {
                file.failWrite(output)
                throw failure
            }
            file.finishWrite(output)
            // AtomicFile can log a failed rename without throwing. Verify before acknowledging the write.
            check(file.readFully().contentEquals(payload)) { "Assessment write did not commit" }
            result
        }
    }

    private fun file(name: String) = AtomicFile(File(scopeDirectory, "$name.json"))

    private fun readRows(file: AtomicFile): JSONArray {
        val bytes = try {
            file.readFully()
        } catch (missing: FileNotFoundException) {
            if (file.baseFile.exists()) throw missing
            return JSONArray()
        }
        val root = JSONObject(bytes.toString(Charsets.UTF_8))
        check(root.getInt("schemaVersion") == 1)
        return root.getJSONArray("rows")
    }

    private companion object {
        val lock = Any()
    }
}
