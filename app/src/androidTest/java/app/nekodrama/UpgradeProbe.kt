@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package app.nekodrama

import okio.ByteString.Companion.toByteString

import android.app.Activity
import android.app.Application
import android.app.Instrumentation
import android.os.Bundle
import android.os.Build
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Dedicated disposable emulators only. Never reads or replaces an existing user's key. */
class UpgradeProbe : Instrumentation() {
    private var mode = ""
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        mode = arguments?.getString("mode").orEmpty()
        start()
    }

    private fun checkLocalSource() {
        val bytes = ByteArray(40) { it.toByte() }
        val file = java.io.File(targetContext.cacheDir,"probe.bin")
        file.writeBytes(bytes)
        val entry = VideoEntry("probe.mp4","fixture",0,40,16,true) { index ->
            bytes.copyOfRange(index * 16, minOf(40, index * 16 + 16)).toByteString().sha1().hex()
        }
        val uri = android.net.Uri.fromFile(file)
        val source = PieceSource(targetContext,LocalTorrent(uri,VerifiedPieces(entry,16)))
        try {
            check(source.open(androidx.media3.datasource.DataSpec.Builder()
                .setUri(uri).setPosition(29).setLength(8).build()) == 8L)
            val output = ByteArray(8)
            check(source.read(output,0,8) == 3)
            check(source.read(output,3,5) == 5)
            check(output.contentEquals(bytes.copyOfRange(29,37)))
        } finally {
            source.close()
            file.delete()
        }
    }

    override fun onStart() {
        val result = Bundle()
        val passed = runCatching {
            check(Build.FINGERPRINT.contains("generic") || Build.HARDWARE.startsWith("ranchu"))
            val context = targetContext
            val vault = Vault(context)
            val fixture = "synthetic-local-test-only"
            val marker = java.io.File(context.noBackupFilesDir,"upgrade-probe")
            val store = Store(context.applicationContext as Application)
            runBlocking {
                withTimeout(10000) {
                    if (mode == "seed") {
                        check(!vault.has("TMDB") && !marker.exists() && store.options.first()[themeKey] == null)
                        marker.createNewFile()
                        vault.save("TMDB",fixture)
                        store.number(themeKey,2)
                        store.toggle(vpnOnly,true)
                    }
                    check(marker.exists())
                    store.options.first { it[themeKey] == 2 && it[vpnOnly] == true }
                    check(vault.read("TMDB") == fixture)
                    if (mode == "verify") {
                        check(runCatching { vault.save("TMDB"," ") }.isFailure)
                        check(vault.read("TMDB") == fixture)
                        val hash = "1".repeat(40)
                        checkLocalSource()
                        check(TorrentParser.magnet("magnet:?xt=urn:btih:$hash") == hash)
                    }
                }
            }
        }
        result.putString("probe",if (passed.isSuccess) "PASS" else passed.exceptionOrNull()?.javaClass?.simpleName)
        finish(if (passed.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }
}
