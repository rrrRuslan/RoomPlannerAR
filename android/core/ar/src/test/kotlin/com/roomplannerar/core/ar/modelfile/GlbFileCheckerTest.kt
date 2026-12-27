package com.roomplannerar.core.ar.modelfile

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch

/** Without the engine, which has no JVM version: `src/androidTest`, [FilamentModelEngineTest]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlbFileCheckerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var opened = 0
    private val checker = GlbFileChecker(openInEngine = { opened++ })

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_validFileIsReady() {
        assertEquals(ModelFileCheck.READY, check(SyntheticGlb().bytes()))
        assertEquals(ModelFileCheck.READY, check(SyntheticGlb(jpeg(), "image/jpeg").bytes()))
        assertEquals(2, opened)
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_truncatedFileIsDamaged() {
        val whole = SyntheticGlb().bytes()

        (0 until whole.size step 7).forEach {
            assertEquals("$it bytes", ModelFileCheck.DAMAGED, check(whole.copyOf(it)))
        }

        assertEquals(0, opened)
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_fileThatIsNotAModelIsDamaged() {
        val whole = SyntheticGlb().bytes()
        listOf(
            "<html>Not found</html>".repeat(50).toByteArray(),
            SyntheticGlb.png(),
            ByteArray(1_000),
            whole.copyOf().also { it[4] = 1 }, // glTF 1
            whole.copyOf().also { it[20] = '['.code.toByte() }, // not JSON
        ).forEach { assertEquals(ModelFileCheck.DAMAGED, check(it)) }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_fileWithoutAVisibleMeshIsDamaged() {
        damaged { json.put("scenes", JSONArray()) }
        damaged { json.put("nodes", JSONArray("[{}]")) }
        damaged { json.put("meshes", JSONArray("""[{"primitives": []}]""")) }
        damaged { json.remove("meshes") }
    }

    /** Filament does not check these and would read outside the buffer. */
    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_wrongLengthsAndIndicesNeverReachTheEngine() {
        damaged { first("buffers").put("byteLength", 1_000_000) }
        damaged { first("buffers").put("uri", "model.bin") }
        damaged { first("bufferViews").put("byteLength", 1_000_000) }
        damaged { first("bufferViews").put("byteOffset", Long.MAX_VALUE) }
        damaged { first("bufferViews").put("byteOffset", -4) }
        damaged { first("bufferViews").put("byteStride", 4) }
        damaged { first("accessors").put("count", 5) }
        damaged { first("accessors").put("count", Long.MAX_VALUE) }
        damaged { first("accessors").put("count", 3) } // 4 normals
        damaged { first("accessors").put("byteOffset", 2) }
        damaged { first("accessors").put("bufferView", 9) }
        damaged { first("accessors").put("max", JSONArray("[1, 1]")) }
        damaged { first("accessors").put("sparse", JSONObject()) }
        damaged { json.getJSONArray("accessors").getJSONObject(3).put("componentType", 5126) }
        damaged { json.getJSONArray("accessors").getJSONObject(3).put("count", 11) }
        damaged { primitive().put("mode", 0) }
        damaged { primitive().put("indices", 9) }
        damaged { json.put("nodes", JSONArray("""[{"mesh": 0, "children": [0]}]""")) }
        damaged { json.put("extensionsRequired", JSONArray("""["KHR_draco_mesh_compression"]""")) }
        damaged { json.put("skins", JSONArray("[{}]")) }

        val indices = 2 * 48 + 32
        damaged(patch = indices to byteArrayOf(4, 0)) // the vertices are 0..3
        damaged(patch = 0 to byteArrayOf(0, 0, 0xC0.toByte(), 0x7F)) // NaN

        assertEquals(0, opened)
    }

    /** Near the limits of a Long a sum would turn negative and pass. */
    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_hugeNumbersNeverReachTheEngine() {
        val huge = listOf(Long.MAX_VALUE - 3, Long.MAX_VALUE, Int.MAX_VALUE.toLong(), 1L shl 32, -4, Long.MIN_VALUE)
        huge.forEach { number ->
            // POSITION, NORMAL, TEXCOORD_0, indices
            repeat(4) { index ->
                damaged { json.getJSONArray("accessors").getJSONObject(index).put("byteOffset", number) }
                damaged { json.getJSONArray("accessors").getJSONObject(index).put("count", number) }
                damaged { json.getJSONArray("accessors").getJSONObject(index).put("bufferView", number) }
                damaged { json.getJSONArray("bufferViews").getJSONObject(index).put("byteOffset", number) }
                damaged { json.getJSONArray("bufferViews").getJSONObject(index).put("byteLength", number) }
                damaged { json.getJSONArray("bufferViews").getJSONObject(index).put("byteStride", number) }
            }
            damaged { first("buffers").put("byteLength", number) }
            damaged { primitive().put("indices", number) }
            damaged { primitive().getJSONObject("attributes").put("NORMAL", number) }
            damaged { first("textures").put("source", number) }
            damaged { first("nodes").put("mesh", number) }
            damaged { first("scenes").put("nodes", JSONArray().put(number)) }
        }
        // The offset alone is in the view, the last element is not.
        repeat(4) { damaged { json.getJSONArray("accessors").getJSONObject(it).put("byteOffset", 4) } }
        // The engine would read other indices than the checked ones.
        damaged {
            json.getJSONArray("accessors").getJSONObject(3).put("count", 3)
            json.getJSONArray("bufferViews").getJSONObject(3).put("byteStride", 4)
        }

        assertEquals(0, opened)
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_numberOfAWrongTypeIsDamaged() {
        listOf(0.5, "0", "x", true, JSONObject.NULL, JSONArray(), JSONObject()).forEach { value ->
            damaged { first("accessors").put("byteOffset", value) }
            damaged { first("accessors").put("bufferView", value) }
            damaged { first("bufferViews").put("byteOffset", value) }
            damaged { first("bufferViews").put("byteStride", value) }
            damaged { primitive().put("mode", value) }
            damaged { first("nodes").put("mesh", value) }
            damaged { first("textures").put("source", value) }
        }
        damaged { first("accessors").put("max", JSONArray("""["1", 1, 1]""")) }
        damaged { json.put("nodes", JSONObject()) }
        // Not JSON, but org.json reads them: 0, 8 for the engine's 10, larger than a Long.
        listOf("0x0", "010", "9223372036854775808", "00", "").forEach { damagedText("\"count\":4", "\"count\":$it") }
        damagedText(""""mesh":0""", """"\uzzzz":0""")
        damagedText("\"mesh\":0", "mesh:0")
        damagedText("\"mesh\":0", "\"mesh\":0/**/")
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_deepJsonIsDamaged() {
        listOf(100, 100_000).forEach { depth ->
            damagedText(""""version":""", """"extras":${"[".repeat(depth)}${"]".repeat(depth)},"version":""")
            damagedText(""""version":""", """"extras":${"[".repeat(depth)},"version":""")
        }
        val shallow = SyntheticGlb().apply { first("nodes").put("extras", JSONArray("[[[[]]]]")) }
        assertEquals(ModelFileCheck.READY, check(shallow.bytes()))
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_fileAgainstTheCatalogContractIsDamaged() {
        listOf("POSITION", "NORMAL", "TEXCOORD_0").forEach { name ->
            damaged { primitive().getJSONObject("attributes").remove(name) }
        }
        damaged { primitive().getJSONObject("attributes").put("NORMAL", 2) } // VEC2
        damaged { primitive().getJSONObject("attributes").put("TEXCOORD_0", 1) } // VEC3
        // Wrong types of attributes, also of one the catalog does not have, end the process in the engine.
        damaged { primitive().getJSONObject("attributes").put("JOINTS_0", 0) }
        damaged {
            val material = first("materials").getJSONObject("pbrMetallicRoughness")
            material.getJSONObject("baseColorTexture").put("texCoord", 1)
        }
        listOf(0, 1, 2).forEach { index ->
            listOf(5120, 5121, 5122, 5123, 5125).forEach { type ->
                damaged { json.getJSONArray("accessors").getJSONObject(index).put("componentType", type) }
            }
        }
        damaged { first("images").remove("mimeType") }
        damaged { first("images").put("mimeType", "image/webp") }

        val limit = 20 * 1024 * 1024
        val whole = SyntheticGlb().bytes().size
        assertEquals(ModelFileCheck.READY, check(SyntheticGlb().apply { fill(limit - whole) }.bytes()))
        damaged { fill(limit - whole + 4) }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_brokenTextureIsDamaged() {
        val png = SyntheticGlb.png()
        val jpeg = jpeg()
        listOf(
            png.copyOf(png.size / 2),
            png.copyOf().also { it.fill(0, png.size / 2, png.size / 2 + 40) },
            jpeg.copyOf(jpeg.size / 2),
            ByteArray(500),
            byteArrayOf(1),
        ).forEachIndexed { number, texture ->
            assertEquals("texture $number", ModelFileCheck.DAMAGED, check(SyntheticGlb(texture).bytes()))
        }
        damaged { first("textures").remove("source") }
        damaged { first("textures").put("source", 1) }
        damaged { first("images").put("uri", "color.png") }
        damaged { first("images").put("bufferView", 9) }
        assertEquals(0, opened)
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_textureTheEngineCannotShowIsDamaged() {
        val huge = compress(Bitmap.createBitmap(4097, 1, Bitmap.Config.ARGB_8888), Bitmap.CompressFormat.PNG)
        val webp = compress(picture(), Bitmap.CompressFormat.WEBP_LOSSLESS)

        listOf(huge, webp).forEach { assertEquals(ModelFileCheck.DAMAGED, check(SyntheticGlb(it).bytes())) }
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_engineRefusalIsDamage() {
        val checker = GlbFileChecker(openInEngine = { throw DamagedModelException("no") })

        assertEquals(ModelFileCheck.DAMAGED, checker.checkBlocking(file(SyntheticGlb().bytes())))
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_troubleOfThePhoneIsNotDamage() {
        val valid = file(SyntheticGlb().bytes())
        listOf(OutOfMemoryError(), IllegalStateException("no engine"), UnsatisfiedLinkError()).forEach { trouble ->
            val checker = GlbFileChecker(openInEngine = { throw trouble })
            assertEquals("$trouble", ModelFileCheck.NOT_CHECKED, checker.checkBlocking(valid))
        }
        val missing = File(folder.root, "secret-name.glb")

        assertEquals(ModelFileCheck.NOT_CHECKED, checker.checkBlocking(missing))
        assertEquals(ModelFileCheck.NOT_CHECKED, checker.checkBlocking(File("secret-name\u0000.glb")))

        val log = ShadowLog.getLogs().map { "${it.msg} ${it.throwable}" }
        assertTrue(log.any { "NoSuchFileException" in it })
        assertFalse(log.any { "secret-name" in it || folder.root.path in it })
    }

    @Test
    fun modelCatalog_modelDownloadFailuresAreReported_cancelledCheckHasNoResult(): Unit =
        runBlocking {
            val started = CompletableDeferred<Unit>()
            val go = CountDownLatch(1)
            val slow =
                GlbFileChecker(
                    checkTexture = {
                        started.complete(Unit)
                        go.await()
                    },
                    openInEngine = { opened++ },
                )
            val valid = file(SyntheticGlb().bytes())
            val check = async(Dispatchers.Default) { slow.check(valid) }
            started.await()
            check.cancel()
            go.countDown()

            assertThrows(CancellationException::class.java) { runBlocking { check.await() } }
            assertEquals("the engine did not start", 0, opened)
            // The next one is not blocked by it.
            assertEquals(ModelFileCheck.READY, checker.check(valid))
        }

    private fun damaged(
        patch: Pair<Int, ByteArray>? = null,
        change: SyntheticGlb.() -> Unit = {},
    ) {
        val glb = SyntheticGlb().apply(change)
        val bytes = glb.bytes()
        patch?.let { (at, value) -> value.copyInto(bytes, bytes.size - glb.binary.size() + at) }
        assertEquals("${glb.json}", ModelFileCheck.DAMAGED, check(bytes))
    }

    /** Changes the text of the JSON: [JSONObject] cannot write everything it reads. */
    private fun damagedText(
        old: String,
        new: String,
    ) {
        val text = SyntheticGlb().json.toString()
        assertTrue(old in text)
        val bytes = SyntheticGlb().bytes(text.replaceFirst(old, new))
        assertEquals(new.take(60), ModelFileCheck.DAMAGED, check(bytes))
    }

    /** More bytes that belong to the buffer. */
    private fun SyntheticGlb.fill(size: Int) {
        val before = json.toString().length
        first("buffers").put("byteLength", binary.size() + size)
        // The longer number takes place in the JSON as well.
        val more = (json.toString().length + 3 and -4) - (before + 3 and -4)
        first("buffers").put("byteLength", binary.size() + size - more)
        binary.write(ByteArray(size - more))
    }

    private fun check(bytes: ByteArray) = checker.checkBlocking(file(bytes))

    private fun ModelFileChecker.checkBlocking(file: File) = runBlocking { check(file) }

    private fun file(bytes: ByteArray) = folder.newFile().apply { writeBytes(bytes) }

    private fun jpeg() = compress(picture(), Bitmap.CompressFormat.JPEG)

    private fun picture() =
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            repeat(64) { x -> repeat(64) { y -> setPixel(x, y, 0xFF000000.toInt() or (x * 4 shl 16) or (y * 4)) } }
        }

    private fun compress(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
    ) = ByteArrayOutputStream().also { bitmap.compress(format, 90, it) }.toByteArray()
}
