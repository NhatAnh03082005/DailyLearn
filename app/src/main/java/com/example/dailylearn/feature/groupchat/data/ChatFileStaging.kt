package com.example.dailylearn.feature.groupchat.data

import com.example.dailylearn.feature.groupchat.domain.CHAT_FILE_TRIAL_MAX_BYTES
import com.example.dailylearn.feature.groupchat.domain.ChatFile
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import com.example.dailylearn.feature.groupchat.domain.matchesHeader
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/** Copies a provider stream into private storage with a hard streaming bound and no partial files. */
internal object ChatFileStaging {
    fun copy(input: InputStream, destination: File, attachmentId: String, name: String, type: ChatFileType): ChatFile {
        require(!destination.exists())
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        val header = ByteArray(12)
        var headerSize = 0
        try {
            destination.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) continue
                    size += count
                    require(size <= CHAT_FILE_TRIAL_MAX_BYTES) { "File exceeds the trial limit" }
                    val take = minOf(count, header.size - headerSize)
                    if (take > 0) {
                        buffer.copyInto(header, headerSize, 0, take)
                        headerSize += take
                    }
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
            }
            require(type.matchesHeader(header.copyOf(headerSize))) { "File content does not match its type" }
            val hash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            val file = ChatFile(attachmentId, name, type, size, hash)
            require(file.isValid()) { "Invalid attachment metadata" }
            return file
        } catch (failure: Exception) {
            destination.delete()
            throw failure
        }
    }
}
