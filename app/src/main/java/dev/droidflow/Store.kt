package dev.droidflow

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import dev.droidflow.core.Live
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec

enum class Mode(val label: String) { Rules("Device rules"), Local("Local GGUF"), Remote("Cloud API") }
data class Flow(val app: String, val command: String)
data class Entry(val app: String, val result: String, val steps: Int, val ms: Long, val time: Long)

class Store(context: Context, name: String = "droidflow") {
    val prefs = context.getSharedPreferences(name,Context.MODE_PRIVATE)
    init { if (prefs.contains("allowed")) prefs.edit().remove("allowed").apply() }
    val model = File(context.noBackupFilesDir,"$name.gguf")
    var mode: Mode
        get() = Mode.entries.getOrElse(prefs.getInt("mode",0)) { Mode.Rules }
        set(value) { prefs.edit().putInt("mode",value.ordinal).apply() }
    fun str(key: String, default: String = "") = prefs.getString(key,default) ?: default
    fun put(key: String,value: String) = prefs.edit().putString(key,value).apply()
    private fun json(key: String) = JSONArray(str(key,"[]"))
    fun record(app: String, live: Live, ms: Long) {
        val limit = prefs.getInt("limit",20)
        if (limit == 0) return
        val old=json("runs")
        val rows=JSONArray().put(JSONObject().put("app",app).put("status",live.phase.name)
            .put("steps",live.count).put("ms",ms).put("time",System.currentTimeMillis()))
        repeat(minOf(limit-1,old.length())) { rows.put(old.get(it)) }
        put("runs", rows.toString())
    }
    fun history(): List<Entry> = json("runs").let { data ->
        List(data.length()) { data.getJSONObject(it).run {
            Entry(getString("app"),getString("status"),getInt("steps"),getLong("ms"),getLong("time"))
        } }
    }
    fun flows(raw: String = str("flows","[]")): List<Flow> {
        val data=JSONArray(raw)
        require(data.length()<=50)
        return List(data.length()) { data.getJSONObject(it).run {
            Flow(getString("app"),getString("command")).also { flow ->
                require(flow.app.length in 1..150 && flow.command.length in 1..500)
            }
        } }
    }
    fun save(items: List<Flow>) {
        val data=JSONArray()
        items.take(50).forEach { data.put(JSONObject().put("app",it.app).put("command",it.command)) }
        put("flows",data.toString())
    }
    fun reset() {
        prefs.edit().clear().apply()
        model.delete()
        localOptions.forEach { it.partial(this).delete() }
        vault().deleteEntry(alias)
    }
    private val alias = "$name.provider"
    private fun vault() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun key(): SecretKey = vault().getKey(alias,null) as? SecretKey ?:
        KeyGenerator.getInstance(KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias,PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    fun configure(url: String, name: String, token: String) {
        val encrypted = if (token.isEmpty()) "" else Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE,key())
            updateAAD(url.toByteArray())
            Base64.encodeToString(iv+doFinal(token.toByteArray()),Base64.NO_WRAP)
        }
        prefs.edit().putString("url",url).putString("remote",name).putString("key",encrypted).apply()
    }
    fun token(url: String): String {
        val raw=Base64.decode(str("key"),Base64.NO_WRAP)
        if (raw.isEmpty()) return ""
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,raw,0,12))
            updateAAD(url.toByteArray())
            doFinal(raw,12,raw.size-12).decodeToString()
        }
    }
}
