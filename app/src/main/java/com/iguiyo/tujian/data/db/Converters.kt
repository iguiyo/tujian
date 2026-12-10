package com.iguiyo.tujian.data.db

import androidx.room.TypeConverter
import com.iguiyo.tujian.data.model.AiMode
import com.iguiyo.tujian.data.model.CycleType
import com.iguiyo.tujian.data.model.FieldType
import com.iguiyo.tujian.data.model.FieldValues
import com.iguiyo.tujian.data.model.MessageRole
import com.iguiyo.tujian.data.model.QualityOptions
import com.iguiyo.tujian.data.model.TrackType
import com.iguiyo.tujian.util.JsonCodec

class Converters {

    @TypeConverter
    fun fieldTypeToString(value: FieldType): String = value.name

    @TypeConverter
    fun stringToFieldType(value: String): FieldType =
        runCatching { FieldType.valueOf(value) }.getOrDefault(FieldType.TEXT)

    @TypeConverter
    fun trackTypeToString(value: TrackType): String = value.name

    @TypeConverter
    fun stringToTrackType(value: String): TrackType =
        runCatching { TrackType.valueOf(value) }.getOrDefault(TrackType.BOOLEAN)

    @TypeConverter
    fun cycleTypeToString(value: CycleType): String = value.name

    @TypeConverter
    fun stringToCycleType(value: String): CycleType =
        runCatching { CycleType.valueOf(value) }.getOrDefault(CycleType.NONE)

    @TypeConverter
    fun aiModeToString(value: AiMode): String = value.name

    @TypeConverter
    fun stringToAiMode(value: String): AiMode =
        runCatching { AiMode.valueOf(value) }.getOrDefault(AiMode.CLOUD)

    @TypeConverter
    fun roleToString(value: MessageRole): String = value.name

    @TypeConverter
    fun stringToRole(value: String): MessageRole =
        runCatching { MessageRole.valueOf(value) }.getOrDefault(MessageRole.ASSISTANT)

    @TypeConverter
    fun fieldValuesToString(value: FieldValues): String = JsonCodec.encodeFieldValues(value.list)

    @TypeConverter
    fun stringToFieldValues(value: String?): FieldValues =
        FieldValues(JsonCodec.decodeFieldValues(value))

    @TypeConverter
    fun qualityOptionsToString(value: QualityOptions): String =
        JsonCodec.encodeQualityOptions(value.list)

    @TypeConverter
    fun stringToQualityOptions(value: String?): QualityOptions =
        QualityOptions(JsonCodec.decodeQualityOptions(value))
}
