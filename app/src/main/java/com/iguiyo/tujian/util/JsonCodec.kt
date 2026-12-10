package com.iguiyo.tujian.util

import com.iguiyo.tujian.data.model.FieldValue
import com.iguiyo.tujian.data.model.QualityOption
import org.json.JSONArray
import org.json.JSONObject

/** 轻量 JSON 编解码，统一使用系统自带 org.json，避免额外依赖 */
object JsonCodec {

    fun encodeFieldValues(list: List<FieldValue>): String {
        val arr = JSONArray()
        list.forEach { fv ->
            val obj = JSONObject()
            obj.put("fieldId", fv.fieldId)
            fv.text?.let { obj.put("text", it) }
            fv.number?.let { obj.put("number", it) }
            if (fv.mediaPaths.isNotEmpty()) {
                obj.put("media", JSONArray(fv.mediaPaths))
            }
            fv.qualityLabel?.let { obj.put("qualityLabel", it) }
            fv.qualityColor?.let { obj.put("qualityColor", it) }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeFieldValues(raw: String?): List<FieldValue> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val mediaArr = obj.optJSONArray("media")
                val media = if (mediaArr == null) emptyList() else
                    (0 until mediaArr.length()).map { mediaArr.optString(it) }
                FieldValue(
                    fieldId = obj.optLong("fieldId"),
                    text = if (obj.has("text")) obj.optString("text") else null,
                    number = if (obj.has("number")) obj.optDouble("number") else null,
                    mediaPaths = media,
                    qualityLabel = if (obj.has("qualityLabel")) obj.optString("qualityLabel") else null,
                    qualityColor = if (obj.has("qualityColor")) obj.optLong("qualityColor") else null
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeQualityOptions(list: List<QualityOption>): String {
        val arr = JSONArray()
        list.forEach { opt ->
            arr.put(JSONObject().apply {
                put("label", opt.label)
                put("color", opt.color)
            })
        }
        return arr.toString()
    }

    fun decodeQualityOptions(raw: String?): List<QualityOption> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                QualityOption(
                    label = obj.optString("label", "标签"),
                    color = obj.optLong("color", 0xFF2F5D50)
                )
            }
        }.getOrDefault(emptyList())
    }
}
