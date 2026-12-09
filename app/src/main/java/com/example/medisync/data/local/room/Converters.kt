package com.example.medisync.data.local.room

import androidx.room.TypeConverter
import com.example.medisync.model.KhataSummary
import com.example.medisync.model.MemberVitals
import com.example.medisync.model.ReportsSummary
import org.json.JSONArray
import org.json.JSONObject

class Converters {
    @TypeConverter
    fun fromStringList(value: List<String>?): String {
        if (value == null) return ""
        return value.joinToString(separator = "|||")
    }

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrEmpty()) return emptyList()
        return value.split("|||")
    }

    @TypeConverter
    fun fromMemberVitalsMap(value: Map<String, MemberVitals>?): String {
        if (value == null) return "{}"
        val json = JSONObject()
        value.forEach { (name, vitals) ->
            val obj = JSONObject()
            obj.put("bloodType", vitals.bloodType)
            obj.put("bloodPressure", vitals.bloodPressure)
            obj.put("bloodSugar", vitals.bloodSugar)
            obj.put("bloodTypeLastUpdated", vitals.bloodTypeLastUpdated)
            obj.put("bloodPressureLastUpdated", vitals.bloodPressureLastUpdated)
            obj.put("bloodSugarLastUpdated", vitals.bloodSugarLastUpdated)
            json.put(name, obj)
        }
        return json.toString()
    }

    @TypeConverter
    fun toMemberVitalsMap(value: String?): Map<String, MemberVitals> {
        if (value.isNullOrEmpty()) return emptyMap()
        val map = mutableMapOf<String, MemberVitals>()
        try {
            val json = JSONObject(value)
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = json.getJSONObject(key)
                map[key] = MemberVitals(
                    bloodType = obj.optString("bloodType", ""),
                    bloodPressure = obj.optString("bloodPressure", ""),
                    bloodSugar = obj.optString("bloodSugar", ""),
                    bloodTypeLastUpdated = obj.optLong("bloodTypeLastUpdated", 0L),
                    bloodPressureLastUpdated = obj.optLong("bloodPressureLastUpdated", 0L),
                    bloodSugarLastUpdated = obj.optLong("bloodSugarLastUpdated", 0L)
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return map
    }

    @TypeConverter
    fun fromKhataSummary(value: KhataSummary?): String {
        val summary = value ?: KhataSummary()
        return JSONObject().apply {
            put("totalDebit", summary.totalDebit)
            put("totalCredit", summary.totalCredit)
            put("currentBalance", summary.currentBalance)
            put("lastTransactionAt", summary.lastTransactionAt)
            put("lastTransactionType", summary.lastTransactionType)
            put("lastTransactionAmount", summary.lastTransactionAmount)
            put("hasKhataActivity", summary.hasKhataActivity)
            put("entryCount", summary.entryCount)
        }.toString()
    }

    @TypeConverter
    fun toKhataSummary(value: String?): KhataSummary {
        if (value.isNullOrEmpty()) return KhataSummary()
        return try {
            val json = JSONObject(value)
            KhataSummary(
                totalDebit = json.optDouble("totalDebit", 0.0),
                totalCredit = json.optDouble("totalCredit", 0.0),
                currentBalance = json.optDouble("currentBalance", 0.0),
                lastTransactionAt = json.optLong("lastTransactionAt", 0L),
                lastTransactionType = json.optString("lastTransactionType", ""),
                lastTransactionAmount = json.optDouble("lastTransactionAmount", 0.0),
                hasKhataActivity = json.optBoolean("hasKhataActivity", false),
                entryCount = json.optInt("entryCount", 0)
            )
        } catch (_: Exception) {
            KhataSummary()
        }
    }

    @TypeConverter
    fun fromReportsSummary(value: ReportsSummary?): String {
        val summary = value ?: ReportsSummary()
        return JSONObject().apply {
            put("totalCount", summary.totalCount)
            put("lastReportName", summary.lastReportName)
            put("lastReportAt", summary.lastReportAt)
            put("documentIds", JSONArray(summary.documentIds))
        }.toString()
    }

    @TypeConverter
    fun toReportsSummary(value: String?): ReportsSummary {
        if (value.isNullOrEmpty()) return ReportsSummary()
        return try {
            val json = JSONObject(value)
            val idsArray = json.optJSONArray("documentIds")
            val ids = mutableListOf<String>()
            if (idsArray != null) {
                for (i in 0 until idsArray.length()) {
                    ids.add(idsArray.optString(i))
                }
            }
            ReportsSummary(
                totalCount = json.optInt("totalCount", 0),
                lastReportName = json.optString("lastReportName", ""),
                lastReportAt = json.optLong("lastReportAt", 0L),
                documentIds = ids
            )
        } catch (_: Exception) {
            ReportsSummary()
        }
    }
}
