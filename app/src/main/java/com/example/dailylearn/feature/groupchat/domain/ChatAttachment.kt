package com.example.dailylearn.feature.groupchat.domain

/** F-CD08 trial limit for PDF and images. P11 must be agreed before merge. */
internal const val CHAT_FILE_TRIAL_MAX_BYTES = 10L * 1024 * 1024

internal enum class ChatFileType(val mime: String) {
    PDF("application/pdf"), JPEG("image/jpeg"), PNG("image/png"), WEBP("image/webp");

    companion object {
        fun fromMime(mime: String): ChatFileType? = entries.firstOrNull { it.mime == mime }
    }
}

/** A message contains only portable metadata; local paths and download URLs never cross the wire. */
internal data class ChatFile(
    val attachmentId: String,
    val name: String,
    val type: ChatFileType,
    val sizeBytes: Long,
    val sha256: String,
) {
    fun isValid(): Boolean = ChatValidation.validId(attachmentId) &&
        name.isNotBlank() && name.length <= 255 && name.none { it == '/' || it == '\\' || it.isISOControl() } &&
        sizeBytes in 1..CHAT_FILE_TRIAL_MAX_BYTES && sha256.matches(Regex("[0-9a-f]{64}"))
}

/** Check bytes, not just the provider-supplied MIME type. Full PDF validation belongs to C7. */
internal fun ChatFileType.matchesHeader(header: ByteArray): Boolean {
    fun starts(vararg bytes: Int): Boolean = header.size >= bytes.size &&
        bytes.indices.all { (header[it].toInt() and 0xff) == bytes[it] }
    return when (this) {
        ChatFileType.PDF -> starts(0x25, 0x50, 0x44, 0x46, 0x2d)
        ChatFileType.JPEG -> starts(0xff, 0xd8, 0xff)
        ChatFileType.PNG -> starts(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        ChatFileType.WEBP -> header.size >= 12 && starts(0x52, 0x49, 0x46, 0x46) &&
            header.sliceArray(8..11).contentEquals(byteArrayOf(0x57, 0x45, 0x42, 0x50))
    }
}
