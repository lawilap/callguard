package io.github.lawilap.callguard

import android.app.role.RoleManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

// Shortcut: screens read SQLite on the main thread (single indexed lookups).
// Move behind a ViewModel + Dispatchers.IO if a screen ever janks.

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Sync.schedule(this)
        setContent { App() }
    }
}

private fun stamp(ts: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ts))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)) {
        // Bumped whenever something outside Compose may have changed (resume, sync).
        var tick by remember { mutableIntStateOf(0) }
        LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
        Scaffold(topBar = { TopAppBar(title = { Text("CallGuard") }) }) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) { Home(tick) { tick++ } }
        }
    }
}

@Composable
private fun Home(tick: Int, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    val scope = rememberCoroutineScope()
    val roles = remember { ctx.getSystemService(RoleManager::class.java) }
    val activity = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    val roleOk = remember(tick) { roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }
    val count = remember(tick) { db.spamCount() }
    val lastSync = remember(tick) { prefs(ctx).getLong("lastSync", 0) }
    var syncing by remember { mutableStateOf(false) }
    var syncMsg by remember { mutableStateOf("") }

    fun sync() = scope.launch {
        syncing = true
        syncMsg = runCatching { withContext(Dispatchers.IO) { Sync.run(ctx) } }
            .fold({ "Loaded %,d numbers".format(it) }, { "Sync failed: ${it.message}" })
        syncing = false
        refresh()
    }
    LaunchedEffect(Unit) { if (count == 0) sync() }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (roleOk) "Protection is on" else "Protection is off", style = MaterialTheme.typography.titleLarge)
                SetupRow("Screen incoming calls", "Required. Lets CallGuard see and block calls from non-contacts.", roleOk) {
                    activity.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Spam database", style = MaterialTheme.typography.titleMedium)
                Text("%,d numbers from FCC unwanted-call complaints".format(count))
                Text(
                    if (lastSync == 0L) "Never synced" else "Last synced ${stamp(lastSync)} · refreshes daily",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { sync() }, enabled = !syncing) { Text(if (syncing) "Syncing…" else "Sync now") }
                    if (syncing) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp) else Text(syncMsg, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun SetupRow(title: String, why: String, ok: Boolean, fix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.Warning, if (ok) "On" else "Off",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title)
            Text(why, style = MaterialTheme.typography.bodySmall)
        }
        if (!ok) FilledTonalButton(onClick = fix) { Text("Turn on") }
    }
}
