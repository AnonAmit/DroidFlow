package dev.droidflow

import dev.droidflow.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[36])
class ModelTest {
    @Test fun providerPresetsAndKeys() {
        assertEquals(10,providers.size)
        for(p in providers) {
            val model=p.defaults.first()
            val url=p.url(model)
            assertEquals(p.wire,wireFor(url,model))
            val request=apiRequest(url,p.wire,"fixture-token",payload(p.wire,model,"test"))
            assertTrue(request.url.isHttps)
            assertFalse(request.url.toString().contains("fixture-token"))
            assertEquals("POST",request.method)
            when(p.wire) {
                Wire.CHAT -> assertEquals("Bearer fixture-token",request.header("Authorization"))
                Wire.CLAUDE -> assertEquals("fixture-token",request.header("x-api-key"))
                Wire.GEMINI -> assertEquals("fixture-token",request.header("x-goog-api-key"))
            }
        }
        assertEquals(Wire.CHAT,wireFor("https://example.org/v1/chat/completions","claude-example"))
    }
    @Test fun discoveryFiltersAndRanks() {
        val open=providers.first()
        assertEquals(listOf("gpt-4.1-mini","other"),open.models("""{"data":[{"id":"other"},{"id":"text-embedding-3"},{"id":"gpt-4.1-mini"}]}"""))
        val gemini=providers.first { it.wire==Wire.GEMINI }
        assertEquals(listOf("gemini-2.5-flash"),gemini.models("""{"models":[{"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},{"name":"models/other"}]}"""))
        assertTrue(runCatching { gemini.url("../other") }.isFailure)
    }
    @Test fun threeApiFormatsAreValidated() {
        val responses=mapOf(
            Wire.CHAT to """{"choices":[{"message":{"content":"{\"action\":\"tap\",\"id\":2}"}}]}""",
            Wire.CLAUDE to """{"content":[{"type":"text","text":"{\"action\":\"tap\",\"id\":2}"}]}""",
            Wire.GEMINI to """{"candidates":[{"content":{"parts":[{"text":"{\"action\":\"tap\",\"id\":2}"}]}}]}"""
        )
        for((wire,body) in responses) {
            assertEquals(Step(Verb.tap,2),decodeStep(responseText(wire,body)))
            assertTrue(runCatching { decodeStep(responseText(wire,body.replace("tap","shell"))) }.isFailure)
        }
    }
    @Test fun sizingUsesFreeRamSpaceAndNativeSupport() {
        val large=Capacity(8192*MIB,5000*MIB,5000*MIB,true)
        assertEquals(localOptions[0],large.recommend())
        assertEquals(localOptions[1],large.copy(free=1950*MIB).recommend())
        assertEquals(localOptions[2],large.copy(total=2030*MIB).recommend())
        assertNull(large.copy(native=false).recommend())
        assertNull(large.copy(storage=512*MIB).recommend())
        assertNull(large.copy(free=768*MIB).recommend())
        assertTrue(localOptions.all { it.sha256.matches(Regex("[0-9a-f]{64}")) && it.revision.length==40 })
    }
    @Test fun resumesOnlyCorrectRangesAndRejectsCorruption()=runBlocking {
        assertEquals(0L,resumeOffset(200,null,5,12))
        assertEquals(5L,resumeOffset(206,"bytes 5-11/12",5,12))
        assertTrue(runCatching { resumeOffset(206,"bytes 4-11/12",5,12) }.isFailure)
        val file=File.createTempFile("model",".part")
        try {
            file.writeText("GGUFfixture")
            val hash=MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
            val option=localOptions[0].copy(bytes=file.length(),sha256=hash)
            assertTrue(verifiedFile(file,option))
            file.writeText("GGUFfixturx")
            assertFalse(verifiedFile(file,option))
            file.writeText("GGUF")
            assertFalse(verifiedFile(file,option))
        } finally { file.delete() }
        Unit
    }
}
