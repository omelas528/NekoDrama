package app.nekodrama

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
                        check(TorrentParser.magnet("magnet:?xt=urn:btih:$hash") == hash)
                    }
                }
            }
        }
        result.putString("probe",if (passed.isSuccess) "PASS" else passed.exceptionOrNull()?.javaClass?.simpleName)
        finish(if (passed.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, result)
    }
}
