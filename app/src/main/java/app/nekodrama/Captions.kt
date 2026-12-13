package app.nekodrama

import android.content.Context
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.preferences.core.*
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.*

val fontFile = stringPreferencesKey("caption_font_file")
val edgeColor = intPreferencesKey("caption_edge")
val fontNames = listOf("Default", "Sans serif", "Serif", "Monospace")
fun validateFont(data: ByteArray) {
    require(data.size in 28..4194304)
    val b = ByteBuffer.wrap(data)
    require(b.int in setOf(0x00010000, 0x4f54544f))
    val count = b.short.toInt()
    require(count in 1..256 && data.size >= 12 + 16 * count)
    val tags = (0 until count).map {
        val at = 12 + 16 * it
        val start = b.getInt(at + 8)
        val length = b.getInt(at + 12)
        require(start >= 12 + count * 16 && length >= 0 && start <= data.size - length)
        b.getInt(at)
    }
    require(0x68656164 in tags && 0x636d6170 in tags && 0x6d617870 in tags)
}

@Composable
fun captionFace(p: Preferences): Typeface {
    val context = LocalContext.current
    val index = p[fontChoice] ?: 0
    val file = p[fontFile]
    var face by remember(index, file) { mutableStateOf(Typeface.DEFAULT) }
    LaunchedEffect(index, file) {
        face = when (index) {
            1 -> Typeface.SANS_SERIF
            2 -> Typeface.SERIF
            3 -> Typeface.MONOSPACE
            4 -> withContext(Dispatchers.IO) {
                runCatching {
                    require(file != null && file.matches(Regex("caption-[0-9a-f-]+[.]font")))
                    Typeface.createFromFile(File(context.filesDir, file))
                }.getOrDefault(Typeface.DEFAULT)
            }
            else -> Typeface.DEFAULT
        }
    }
    return face
}

fun captionBackground(p: Preferences): Int = if (p[captionBox] == false) 0 else
    (((p[shadeAlpha] ?: 70).coerceIn(0,100) * 255 / 100) shl 24) or 0x1e1e2e

@Composable
fun FontImport(p: Preferences, draft: Draft) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    require(uri.scheme == "content")
                    val data = requireNotNull(context.contentResolver.openInputStream(uri)).use {
                        val out = java.io.ByteArrayOutputStream()
                        val block = ByteArray(16384)
                        while (true) {
                            val n = it.read(block)
                            if (n < 0) break
                            require(out.size() + n <= 4194304)
                            out.write(block,0,n)
                        }
                        out.toByteArray()
                    }
                    validateFont(data)
                    val file = File(context.filesDir, "caption-${java.util.UUID.randomUUID()}.font")
                    try {
                        file.writeBytes(data)
                        Typeface.createFromFile(file)
                        file.name
                    } catch (failure: Exception) { file.delete(); throw failure }
                }
                draft.change(p, fontFile, name)
                draft.change(p, fontChoice, 4)
                message = "Font ready for preview. Save changes to keep this selection."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Choose a valid TTF or OTF up to 4 MiB." }
        }
    }
    Action("Import TTF or OTF") {
        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { message = "No document picker available." }
    }
    if (message.isNotEmpty()) Text(message)
}
