package com.jamkkanman.app

import org.json.JSONArray
import org.json.JSONObject

/** 내보내기 파일. 웹앱과 같은 형식이라 서로 옮길 수 있다. */
class Backup(
    val apps: List<PayApp>, val payments: List<Payment>, val pauses: List<Pause>,
    val baseline: Map<String, Long>, val startedAt: Long,
) {
    fun text(): String = JSONObject()
        .put("format", "pause-app").put("version", 1).put("startedAt", startedAt)
        .put("baseline", if (baseline.isEmpty()) JSONObject.NULL else JSONObject(baseline))
        .put("apps", JSONArray(apps.map {
            JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind.key).put("limit", it.monthLimit).put("price", it.price)
                .put("pkg", it.pkg.orEmpty()).put("guard", it.guard).put("archived", it.archived)
        }))
        .put("payments", JSONArray(payments.map {
            JSONObject().put("id", it.id).put("at", it.at).put("amount", it.amount).put("appId", it.appId).put("appName", it.appName)
                .put("kind", it.kind.key).put("status", it.status.name.lowercase()).put("feeling", it.feeling?.name?.lowercase() ?: JSONObject.NULL)
                .put("pauseId", it.pauseId ?: JSONObject.NULL)
        }))
        .put("pauses", JSONArray(pauses.map {
            JSONObject().put("id", it.id).put("at", it.at).put("appId", it.appId).put("phraseId", it.phraseId)
                .put("amount", it.amount ?: JSONObject.NULL).put("result", it.result.name.lowercase())
        }))
        .toString(2)

    companion object {
        /** 이 앱의 파일이 아니거나 망가졌으면 null. */
        fun parse(text: String): Backup? = runCatching {
            val o = JSONObject(text)
            require(o.getString("format") == "pause-app" && o.getInt("version") == 1)
            Backup(
                o.getJSONArray("apps").rows {
                    PayApp(it.id(), it.getString("name"), Kind.valueOf(it.up("kind")), it.num("limit"), it.num("price"),
                        it.str("pkg"), it.optBoolean("guard", true), it.optBoolean("archived"))
                },
                o.getJSONArray("payments").rows {
                    Payment(it.id(), it.num("at"), it.num("amount"), it.getString("appId"), it.getString("appName"), Kind.valueOf(it.up("kind")),
                        Status.valueOf(it.up("status")), it.str("feeling")?.let { f -> Feeling.valueOf(f.uppercase()) }, it.str("pauseId"))
                },
                o.getJSONArray("pauses").rows {
                    Pause(it.id(), it.num("at"), it.getString("appId"), it.str("phraseId").orEmpty(),
                        if (it.isNull("amount")) null else it.num("amount"), Result.valueOf(it.up("result")))
                },
                o.optJSONObject("baseline")?.let { b ->
                    Kind.entries.flatMap { k -> listOf(k.key + "Count", k.key + "Amount") }.filter { k -> b.has(k) }.associateWith { k -> b.num(k) }
                }.orEmpty(),
                o.num("startedAt"),
            )
        }.getOrNull()

        private fun <T> JSONArray.rows(f: (JSONObject) -> T) = (0 until length()).map { f(getJSONObject(it)) }
        private fun JSONObject.id() = getString("id").also { require(it.isNotEmpty()) }
        private fun JSONObject.up(k: String) = getString(k).uppercase()
        private fun JSONObject.str(k: String) = if (isNull(k)) null else getString(k).ifEmpty { null }
        private fun JSONObject.num(k: String): Long {
            val n = get(k)
            require(n is Number && n.toDouble() >= 0)
            return n.toLong()
        }
    }
}
