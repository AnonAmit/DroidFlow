package dev.droidflow

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class Wire { CHAT, CLAUDE, GEMINI }

data class Preset(val name:String, val base:String, val defaults:List<String>, val wire:Wire=Wire.CHAT) {
    fun url(model:String)=when(wire) {
        Wire.CHAT -> "$base/chat/completions"
        Wire.CLAUDE -> "$base/messages"
        Wire.GEMINI -> {
            require(model.matches(Regex("[A-Za-z0-9._-]+")))
            "$base/models/$model:generateContent"
        }
    }
    fun models(body:String): List<String> {
        val data=if(body.trimStart().startsWith("[")) JSONArray(body)
            else JSONObject(body).optJSONArray(if(wire==Wire.GEMINI) "models" else "data") ?: return emptyList()
        val list=(0 until data.length()).mapNotNull { index ->
            val item=data.optJSONObject(index) ?: return@mapNotNull null
            if(wire==Wire.GEMINI && item.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent")!=true)
                return@mapNotNull null
            val name=if(wire==Wire.GEMINI) item.optString("name").removePrefix("models/") else item.optString("id")
            val kind=item.optString("type")
            name.takeIf { it.length in 1..180 && it.none(Char::isISOControl) &&
                !Regex("(?i)embed|tts|transcribe|whisper|moderation|image|audio|realtime|speech|rerank|video|veo-|dall-e|guard|sora|lyria|^babbage|^davinci").containsMatchIn(it) &&
                kind !in listOf("embedding","image","audio","rerank") }
        }.distinct()
        fun rank(id:String): Int {
            val exact=defaults.indexOf(id)
            val compatible=when(name) {
                "OpenAI" -> id.startsWith("gpt-") && id.contains("mini")
                "Anthropic" -> id.startsWith("claude-") && id.contains("haiku")
                "Google Gemini" -> id.startsWith("gemini-") && id.contains("flash")
                "xAI" -> id.startsWith("grok") && id.contains("non-reasoning")
                else -> Regex("(?i)instruct|flash|chat|small|fast").containsMatchIn(id)
            }
            return if(exact>=0) exact else if(compatible) 20 else 40
        }
        return list.sortedBy(::rank)
    }
}

val providers=listOf(
    Preset("OpenAI","https://api.openai.com/v1",listOf("gpt-4.1-mini","gpt-4o-mini","gpt-5-mini")),
    Preset("Anthropic","https://api.anthropic.com/v1",listOf("claude-haiku-4-5-20251001","claude-sonnet-4-6"),Wire.CLAUDE),
    Preset("Google Gemini","https://generativelanguage.googleapis.com/v1beta",listOf("gemini-2.5-flash","gemini-3-flash-preview"),Wire.GEMINI),
    Preset("DeepSeek","https://api.deepseek.com",listOf("deepseek-v4-flash","deepseek-chat")),
    Preset("xAI","https://api.x.ai/v1",listOf("grok-4-1-fast-non-reasoning","grok-4-fast-non-reasoning")),
    Preset("Mistral","https://api.mistral.ai/v1",listOf("mistral-small-latest","mistral-large-latest")),
    Preset("OpenRouter","https://openrouter.ai/api/v1",listOf("openai/gpt-4.1-mini","google/gemini-2.5-flash","openrouter/auto")),
    Preset("Groq","https://api.groq.com/openai/v1",listOf("llama-3.3-70b-versatile","llama-3.1-8b-instant")),
    Preset("Together AI","https://api.together.xyz/v1",listOf("meta-llama/Llama-3.3-70B-Instruct-Turbo","Qwen/Qwen3-235B-A22B-Instruct-2507-tput")),
    Preset("Hugging Face","https://router.huggingface.co/v1",listOf("Qwen/Qwen2.5-72B-Instruct","meta-llama/Llama-3.3-70B-Instruct"))
)

internal fun wireFor(url:String,model:String):Wire =
    providers.firstOrNull { runCatching { it.url(model)==url }.getOrDefault(false) }?.wire ?: Wire.CHAT

internal fun apiRequest(url:String, wire:Wire, token:String, body:JSONObject?=null): okhttp3.Request {
    val req=okhttp3.Request.Builder().url(endpoint(url))
    if(token.isNotBlank()) when(wire) {
        Wire.CLAUDE -> req.header("x-api-key",token).header("anthropic-version","2023-06-01")
        Wire.GEMINI -> req.header("x-goog-api-key",token)
        Wire.CHAT -> req.header("Authorization","Bearer $token")
    }
    if(body!=null) req.post(body.toString().toRequestBody("application/json".toMediaType()))
    return req.build()
}

internal fun payload(wire:Wire,model:String,input:String):JSONObject {
    val user=JSONObject().put("role","user").put("content",input)
    val standard=JSONObject().put("model",model).put("messages",JSONArray().put(user))
    return when(wire) {
        Wire.GEMINI -> JSONObject().put("contents",JSONArray().put(JSONObject()
            .put("parts",JSONArray().put(JSONObject().put("text",input)))))
            .put("generationConfig",JSONObject().put("maxOutputTokens",2048).put("responseMimeType","application/json"))
        Wire.CLAUDE -> standard.put("max_tokens",512)
        Wire.CHAT -> if(model.startsWith("gpt-5") || model.startsWith("gpt-6") ||
            Regex("^o[134]").containsMatchIn(model)) standard.put("max_completion_tokens",2048)
            else standard.put("max_tokens",1024)
    }
}
internal fun responseText(wire:Wire, raw:String): String {
    val body=JSONObject(raw)
    val result=when(wire) {
        Wire.CHAT -> body.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        Wire.CLAUDE -> body.getJSONArray("content").let { parts ->
            (0 until parts.length()).map { parts.getJSONObject(it) }.single { it.optString("type")=="text" }.getString("text")
        }
        Wire.GEMINI -> body.getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
            .getJSONArray("parts").let { parts ->
                (0 until parts.length()).map { parts.getJSONObject(it) }.filterNot { it.optBoolean("thought") }.single().getString("text")
            }
    }
    return result.trim().removePrefix("\u0060\u0060\u0060json").removePrefix("\u0060\u0060\u0060").removeSuffix("\u0060\u0060\u0060").trim()
}
private val http=OkHttpClient.Builder().callTimeout(42,TimeUnit.SECONDS)
    .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()

internal suspend fun requestBody(request: okhttp3.Request, limit:Long=131072):String =
    suspendCancellableCoroutine { result ->
        val call=http.newCall(request)
        result.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call:Call,e:IOException) { result.resumeWithException(e) }
            override fun onResponse(call:Call,response:Response) {
                val read=runCatching {
                    response.use {
                        check(it.isSuccessful) { "Provider returned HTTP "+it.code }
                        val source=requireNotNull(it.body).source()
                        check(!source.request(limit+1)) { "Provider response too large" }
                        source.readUtf8()
                    }
                }
                result.resumeWith(read)
            }
        })
    }

suspend fun discover(preset:Preset, token:String):List<String> {
    val raw=requestBody(apiRequest(preset.base+"/models",preset.wire,token),6L*1024*1024)
    return preset.models(raw)
}
