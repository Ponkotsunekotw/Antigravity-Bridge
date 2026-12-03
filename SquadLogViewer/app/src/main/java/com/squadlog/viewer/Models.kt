package com.squadlog.viewer

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate

object LocalDateSerializer : KSerializer<LocalDate> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalDate) {
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): LocalDate {
        return LocalDate.parse(decoder.decodeString())
    }
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
data class LogEntry(
    val id: String,
    @Serializable(with = LocalDateSerializer::class)
    val uploadDate: LocalDate,
    val uploadTime: String,
    val speaker: String,
    @Serializable(with = LocalDateSerializer::class)
    val reportDate: LocalDate?,
    val content: String,
    val anomalyReason: String? = null,
    val aiChecked: Boolean = false,
    val included: Boolean = true,
    val recommendedForAi: Boolean = false
)

@Serializable
data class ParseStats(
    val totalRawMessages: Int = 0,
    val filteredCount: Int = 0,
    val multiDaySplitCount: Int = 0,
    val outputCount: Int = 0,
    val anomalyCount: Int = 0
)

@Serializable
data class SavedLogStore(
    val sourceFileName: String = "",
    val entries: List<LogEntry> = emptyList(),
    val stats: ParseStats = ParseStats()
)
