package org.orcaport.mobile.engine

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.UUID

class Ask(
    val id: String,
    val request: JSONObject
) {
    internal val answer = CompletableDeferred<JSONObject>()
    fun reply(a: JSONObject) {
        answer.complete(a)
    }

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("request", request)
    }
}

class EngineEvent(val kind: String, val data: JSONObject)

/**
 * Callbacks from the native core (mobile/core/src/Host.cpp).
 * In headless server mode, onAsk publishes the prompt to WebUI and waits up to 45s before returning a safe default.
 */
class Host(
    private val onAsksChanged: (() -> Unit)? = null
) {
    val events = MutableSharedFlow<EngineEvent>(extraBufferCapacity = 512)
    val asks = MutableStateFlow<List<Ask>>(emptyList())
    @Volatile var autoConfirm: Boolean = false

    @Suppress("unused") // called from JNI
    fun onEvent(kind: String, data: String) {
        events.tryEmit(EngineEvent(kind, runCatching { JSONObject(data) }.getOrElse { JSONObject() }))
    }

    @Suppress("unused") // called from JNI
    fun onAsk(request: String): String {
        val reqJson = runCatching { JSONObject(request) }.getOrElse { JSONObject() }
        if (autoConfirm) {
            return confirmAskAnswer(reqJson).toString()
        }
        val ask = Ask(UUID.randomUUID().toString(), reqJson)
        asks.value = asks.value + ask
        onAsksChanged?.invoke()
        val a = runBlocking {
            withTimeoutOrNull(45_000L) { ask.answer.await() }
        } ?: defaultAskAnswer(reqJson)
        asks.value = asks.value - ask
        onAsksChanged?.invoke()
        return a.toString()
    }

    fun replyAsk(id: String, answer: JSONObject): Boolean {
        val ask = asks.value.firstOrNull { it.id == id } ?: return false
        ask.reply(answer)
        return true
    }

    private fun confirmAskAnswer(req: JSONObject): JSONObject {
        val kind = req.optString("kind")
        if (kind == "message") {
            val buttons = req.optJSONArray("buttons")
            val preferred = listOf(5100, 5102, 4, 2, 5103, 8, 5101, 16) // wxID_OK, wxID_YES, legacy wxOK/wxYES, NO, CANCEL
            if (buttons != null && buttons.length() > 0) {
                val ids = (0 until buttons.length()).map { buttons.getJSONObject(it).optInt("id", 0) }
                val chosen = preferred.firstOrNull { it in ids } ?: ids.first()
                return JSONObject().put("id", chosen)
            }
        }
        return JSONObject()
    }

    private fun defaultAskAnswer(req: JSONObject): JSONObject {
        val kind = req.optString("kind")
        if (kind == "message") {
            val buttons = req.optJSONArray("buttons")
            val preferred = listOf(5101, 16, 5103, 8, 5100, 4, 5102, 2) // wxID_CANCEL, legacy wxCANCEL, wxID_NO, NO, OK, YES
            if (buttons != null && buttons.length() > 0) {
                val ids = (0 until buttons.length()).map { buttons.getJSONObject(it).optInt("id", 0) }
                val chosen = preferred.firstOrNull { it in ids } ?: ids.first()
                return JSONObject().put("id", chosen)
            }
        }
        return JSONObject()
    }
}
