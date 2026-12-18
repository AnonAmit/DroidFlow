package dev.droidflow

import android.app.ActivityManager
import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal const val MIB=1024L*1024
data class LocalOption(
    val name:String, val repo:String, val revision:String, val filename:String,
    val bytes:Long, val sha256:String, val minRamMiB:Int
) {
    val url get()="https://huggingface.co/$repo/resolve/$revision/$filename"
    fun partial(store:Store)=File(store.model.parent,"download-$sha256.part")
}

val localOptions=listOf(
    LocalOption("Qwen3 4B Instruct","unsloth/Qwen3-4B-Instruct-2507-GGUF",
        "a06e946bb6b655725eafa393f4a9745d460374c9","Qwen3-4B-Instruct-2507-Q4_K_M.gguf",
        2497281120L,"3605803b982cb64aead44f6c1b2ae36e3acdb41d8e46c8a94c6533bc4c67e597",5800),
    LocalOption("Qwen2.5 1.5B Instruct","Qwen/Qwen2.5-1.5B-Instruct-GGUF",
        "91cad51170dc346986eccefdc2dd33a9da36ead9","qwen2.5-1.5b-instruct-q4_k_m.gguf",
        1117320736L,"6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",3300),
    LocalOption("Qwen2.5 0.5B Instruct","Qwen/Qwen2.5-0.5B-Instruct-GGUF",
        "9217f5db79a29953eb74d5343926648285ec7e67","qwen2.5-0.5b-instruct-q4_k_m.gguf",
        491400032L,"74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",1720)
)
data class Capacity(val total:Long,val free:Long,val storage:Long,val native:Boolean) {
    fun fits(option:LocalOption, partial:Long=0L):Boolean = native && total>=option.minRamMiB*MIB &&
        free>option.bytes+640*MIB && storage>option.bytes-partial.coerceIn(0,option.bytes)+256*MIB
    fun recommend(partial:(LocalOption)->Long={0})=localOptions.firstOrNull { fits(it,partial(it)) }
    companion object {
        fun read(context:Context):Capacity {
            val info=ActivityManager.MemoryInfo()
            context.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            return Capacity(info.totalMem,if(info.lowMemory) 0 else info.availMem,context.noBackupFilesDir.usableSpace,Native.available)
        }
    }
}

private val downloads=OkHttpClient.Builder().connectTimeout(20,TimeUnit.SECONDS)
    .readTimeout(45,TimeUnit.SECONDS).followSslRedirects(false).addNetworkInterceptor { chain ->
        val url=chain.request().url
        check(url.isHttps && (url.host=="huggingface.co" || url.host.endsWith(".huggingface.co") ||
            url.host.endsWith(".hf.co"))) { "Unexpected model download destination" }
        chain.proceed(chain.request())
    }.build()
private val installing=Mutex()

internal suspend fun verifiedFile(file:File, option:LocalOption):Boolean {
    if(file.length()!=option.bytes) return false
    val digest=MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        input.mark(4)
        val magic=ByteArray(4)
        if(input.read(magic)!=4 || magic.decodeToString()!="GGUF") return false
        input.reset()
        val chunk=ByteArray(256*1024)
        while(true) {
            currentCoroutineContext().ensureActive()
            val count=input.read(chunk)
            if(count<0) break
            digest.update(chunk,0,count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }==option.sha256
}

internal fun resumeOffset(status:Int,range:String?,existing:Long,expected:Long):Long {
    if(status==200) return 0
    check(status==206 && range=="bytes $existing-"+(expected-1)+"/$expected") { "Invalid model download range" }
    return existing
}

/** No provider credentials. Keep interrupted downloads in private storage, never activate partial data. */
suspend fun installModel(ctx:Context,store:Store,option:LocalOption,progress:(Long)->Unit) =
    withContext(Dispatchers.IO) {
        installing.withLock {
            require(option in localOptions)
            val file=option.partial(store)
            if(file.length()>option.bytes) file.delete()
            check(Capacity.read(ctx).fits(option,file.length())) { "Free memory or storage is too low" }
            if(file.length()<option.bytes) {
                val initial=file.length()
                val req=okhttp3.Request.Builder().url(option.url).header("Accept-Encoding","identity")
                    .apply { if(initial>0) header("Range","bytes=$initial-") }.build()
                val call=downloads.newCall(req)
                val guard=launch { try { awaitCancellation() } finally { call.cancel() } }
                try {
                    call.execute().use { response ->
                        check(response.isSuccessful) { "Download returned HTTP "+response.code }
                        val body=requireNotNull(response.body)
                        val offset=resumeOffset(response.code,response.header("Content-Range"),initial,option.bytes)
                        check(body.contentLength()==-1L || body.contentLength()+offset==option.bytes) { "Unexpected model size" }
                        var size=offset
                        var last=0L
                        java.io.FileOutputStream(file,offset>0).buffered().use { out ->
                            val bytes=ByteArray(256*1024)
                            val input=body.byteStream()
                            while(true) {
                                ensureActive()
                                val n=input.read(bytes)
                                if(n<0) break
                                size+=n
                                check(size<=option.bytes) { "Model exceeds expected size" }
                                out.write(bytes,0,n)
                                if(size-last>=MIB) { progress(size);last=size }
                            }
                        }
                    }
                } finally { guard.cancel() }
            }
            if(file.length()<option.bytes) throw IOException("Download interrupted")
            progress(option.bytes)
            if(!verifiedFile(file,option)) { file.delete();error("Checksum mismatch. Download discarded.") }
            ensureActive()
            check(ControlService.session.value==null && ControlService.connection.value?.busy!=true) { "End your session first" }
            check(file.renameTo(store.model)) { "Could not install the verified file" }
            store.prefs.edit().putString("digest",option.sha256).putString("file",option.filename)
                .putString("speed","").putInt("mode",Mode.Local.ordinal)
                .putInt("threads",Runtime.getRuntime().availableProcessors().coerceIn(1,4))
                .putInt("context",2048).apply()
            Unit
        }
    }
