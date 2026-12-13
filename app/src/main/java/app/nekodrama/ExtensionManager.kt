package app.nekodrama

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*

fun eligible(old: Pack?, candidate: Pack, sameOrigin: Boolean) =
    sameOrigin && (old == null || candidate.version > old.version)

@Composable
fun ExtensionManager(store: Store, installed: List<Installed>, verified: List<Pack>,
    rows: List<Title>, open: (Title) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repos by store.repositories.collectAsStateWithLifecycle(initialValue = emptyList())
    var pending by remember { mutableStateOf<Installed?>(null) }
    var address by remember { mutableStateOf("") }
    var origin by remember { mutableStateOf("") }
    var index by remember { mutableStateOf<SignedIndex?>(null) }
    var status by remember { mutableStateOf("") }
    var task by remember { mutableStateOf<Job?>(null) }
    fun inspect(url: String) {
        task?.cancel()
        index = null
        origin = url
        status = "Checking signature…"
        task = scope.launch {
            try {
                index = loadIndex(context, url, repos.find { it.url == url }?.fingerprint)
                status = ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { status = messageFor(e) }
        }
    }
    Heading("Installed extensions")
    if (installed.isEmpty()) Text("Install a signed catalogue to add sources.", color = quiet)
    installed.forEach { record ->
        val pack = verified.find { it.id == record.id }
        Text(pack?.let { "${it.name} · v${it.version}" } ?: "Unavailable · ${record.id}")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pack != null) Action(if (record.enabled) "Disable" else "Enable") {
                store.install(record.copy(enabled = !record.enabled))
            }
            Action("Remove") { pending = record }
        }
        if (pack != null && record.enabled) Shelf(pack.name, pack.titles(rows), open)
    }
    pending?.let { record ->
        AlertDialog(onDismissRequest = { pending = null }, title = { Text("Remove ${record.id}?") },
            text = { Text("Saved progress stays on this device. Reinstall the same provider to use its streams again.") },
            confirmButton = { Action("Remove") { store.uninstall(record); pending = null } },
            dismissButton = { Action("Cancel") { pending = null } })
    }
    Heading("Repositories")
    Text("Catalogues contain data only. Check the signing fingerprint with the publisher before trusting a repository.", color = quiet)
    repos.forEach { repo ->
        Text(repo.url)
        val count = installed.count { it.origin == repo.url }
        Text("$count installed · pinned SHA-256\n${repo.fingerprint}", color = quiet)
        if (count > 0) Text("Remove its providers before forgetting this repository.", color = quiet)
        Action("Browse and check updates") { inspect(repo.url) }
        if (installed.none { it.origin == repo.url }) Action("Forget repository") {
            index = null
            store.forget(repo)
        }
    }
    if (repos.none { it.url == BUNDLED }) Action("Browse open media example") { inspect(BUNDLED) }
    OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(),
        label = { Text("HTTPS repository URL") }, singleLine = true)
    Action("Inspect repository", true) {
        val url = runCatching { publicUrl(address).takeIf { it.query == null }?.toString() }.getOrNull()
        if (url == null) status = "Use a public HTTPS URL without credentials or query parameters." else inspect(url)
    }
    if (status.isNotEmpty()) Text(status)
    if (status == "Checking signature…") Action("Cancel") { task?.cancel(); status = "" }
    index?.let { source ->
        Text(origin)
        Text("SHA-256 · ${source.fingerprint}", color = quiet)
        if (repos.none { it.url == origin && it.fingerprint == source.fingerprint }) {
            Action("Approve this publisher", true) { store.approve(Repository(origin, source.fingerprint)) }
        } else source.packs.forEach { pack ->
            val current = installed.find { it.id == pack.id }
            val old = verified.find { it.id == pack.id }
            Heading("${pack.name} · v${pack.version}")
            Text("API 1 · ${pack.entries.size} episodes\nAllow media requests to " + pack.hosts.joinToString())
            val extra = pack.hosts - old?.hosts.orEmpty()
            val conflict = (installed.filter { it.id != pack.id }.flatMap { record ->
                verified.find { it.id == record.id }?.entries.orEmpty().map { it.stream }
            } + rows.filter { it.category != SIGNED + pack.id }.map { it.url } +
                Samples.titles(emptyList()).map { it.url }).toSet()
            when {
                !eligible(old, pack, current == null || current.origin == origin && old != null) ->
                    Text(if (old == pack) "Up to date" else "Conflicting provider or older version")
                pack.entries.any { it.stream in conflict } -> Text("A stream already exists in another provider.")
                else -> {
                    if (old != null && extra.isNotEmpty()) Text("New permissions · " + extra.joinToString(), color = pink)
                    Action(if (old == null) "Allow and install" else "Approve update", true) {
                        store.install(Installed(pack.id, origin, source.document, current?.enabled ?: true))
                    }
                }
            }
        }
    }
}
