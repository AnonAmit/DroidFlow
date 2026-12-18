package dev.droidflow

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import dev.droidflow.core.*
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun endpoint(url: String): HttpUrl = url.trim().toHttpUrl().also {
    require(it.isHttps && it.username.isEmpty() && it.password.isEmpty() &&
        it.query == null && it.fragment == null)
}

class RemotePlanner(private val store: Store) : Planner {
    private val url = endpoint(store.str("url"))
    private val model = store.str("remote")
    private val wire=wireFor(url.toString(),model)
    override suspend fun next(objective: String, screen: Screen, past: List<Outcome>): Step {
        check(url.toString()==store.str("url") && model==store.str("remote")) { "Provider changed, restart the session" }
        val input=prompt(objective,screen,past)
        val req=apiRequest(url.toString(),wire,store.token(url.toString()),payload(wire,model,input))
        val raw=requestBody(req)
        return try { decodeStep(responseText(wire,raw)) }
            catch(_:Exception) { error("Invalid action from the provider") }
    }
}

object Native {
    val available = try { System.loadLibrary("droidflow"); true } catch (_: UnsatisfiedLinkError) { false }
    external fun generate(id: Long, path: String, prompt: ByteArray, threads: Int, context: Int, sink: Sink): Int
    external fun cancel(id: Long)
    external fun unload()
}
class Sink {
    val bytes=ByteArrayOutputStream()
    fun receive(piece: ByteArray) { if (bytes.size()<8192) bytes.write(piece) }
}
class LocalPlanner(context: Context, private val store: Store) : Planner {
    companion object {
        private val ids=AtomicLong()
        private val worker=Executors.newSingleThreadExecutor()
    }
    private val power=context.getSystemService(PowerManager::class.java)
    private val memory=context.getSystemService(ActivityManager::class.java)
    override suspend fun next(objective: String, screen: Screen, past: List<Outcome>): Step {
        check(Native.available && store.model.isFile) { "Import a compatible GGUF first" }
        check(power.currentThermalStatus < PowerManager.THERMAL_STATUS_SEVERE) { "Device is too warm" }
        val info = ActivityManager.MemoryInfo().also(memory::getMemoryInfo)
        check(!info.lowMemory && info.availMem > store.model.length()+512L*1024*1024) { "Insufficient available memory" }
        val input = prompt(objective,screen,past).toByteArray()
        val id=ids.incrementAndGet()
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { Native.cancel(id) }
            worker.execute {
                try {
                    val sink=Sink()
                    val start=System.nanoTime()
                    val n=Native.generate(id,store.model.path,input,store.prefs.getInt("threads",2),
                        store.prefs.getInt("context",2048),sink)
                    check(n>=0)
                    store.put("speed","%.1f".format(n*1e9/(System.nanoTime()-start)))
                    continuation.resume(decodeStep(sink.bytes.toByteArray().decodeToString()))
                } catch (_: Exception) {
                    continuation.resumeWithException(IllegalStateException("Model failed to produce a valid action. Check the model and context."))
                }
            }
        }
    }
    fun close() { if (Native.available) worker.execute { Native.unload() } }
}

suspend fun importModel(context: Context, uri: Uri, store: Store, expected: String,
                        progress: (Long) -> Unit) = withContext(Dispatchers.IO) {
    val file = File(store.model.parent,"import.part")
    val digest=MessageDigest.getInstance("SHA-256")
    try {
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { stream ->
                val buffer=ByteArray(256*1024)
                var total=0L
                while (true) {
                    ensureActive()
                    val count=input.read(buffer)
                    if (count<0) break
                    total+=count
                    require(total<=6L*1024*1024*1024 && file.usableSpace>128*1024*1024)
                    digest.update(buffer,0,count)
                    stream.write(buffer,0,count)
                    progress(total)
                }
            }
        }
        require(file.length()>1024 && file.inputStream().use { it.read()==71 && it.read()==71 && it.read()==85 && it.read()==70 })
        val sha=digest.digest().joinToString("") { "%02x".format(it) }
        require(expected.isBlank() || sha.equals(expected.trim(),true))
        val name = context.contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Active GGUF"
        check(file.renameTo(store.model))
        store.put("digest",sha)
        store.put("file",name)
        store.put("speed","")
    } finally { file.delete() }
}
