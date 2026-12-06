package io.github.lawilap.callguard

import android.Manifest
import android.app.role.RoleManager
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

// Shortcut: screens read SQLite on the main thread (single indexed lookups, <=300 log rows).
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
        var tab by rememberSaveable { mutableIntStateOf(0) }
        // Bumped whenever something outside Compose may have changed (resume, sync, list edits).
        var tick by remember { mutableIntStateOf(0) }
        LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
        val tabs = listOf("Protect" to Icons.Default.Shield, "Recents" to Icons.Default.History, "Lists" to Icons.Default.Block)
        Scaffold(
            topBar = { TopAppBar(title = { Text("CallGuard") }) },
            bottomBar = {
                NavigationBar {
                    tabs.forEachIndexed { i, (label, icon) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, null) }, label = { Text(label) })
                    }
                }
            },
        ) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                when (tab) {
                    0 -> Home(tick) { tick++ }
                    1 -> Recents(tick) { tick++ }
                    else -> Lists(tick) { tick++ }
                }
            }
        }
    }
}

@Composable
private fun Home(tick: Int, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    val scope = rememberCoroutineScope()
    val roles = remember { ctx.getSystemService(RoleManager::class.java) }
    val runtime = arrayOf(Manifest.permission.POST_NOTIFICATIONS)
    val activity = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }

    val roleOk = remember(tick) { roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) }
    val permsOk = remember(tick) { runtime.all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } }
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
                SetupRow("Notifications", "Optional. A quiet notice when a call is blocked.", permsOk) {
                    perms.launch(runtime)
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

@Composable
private fun Recents(tick: Int, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    val logs = remember(tick) { db.logs() }
    if (logs.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("Calls from numbers outside your contacts will show up here, with what CallGuard knew and did.")
        }
        return
    }
    LazyColumn {
        items(logs) { r ->
            ListItem(
                leadingContent = {
                    Icon(
                        if (r.blocked) Icons.Default.Block else Icons.Default.CheckCircle, if (r.blocked) "Blocked" else "Rang",
                        tint = if (r.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                },
                headlineContent = { Text(pretty(r.num)) },
                supportingContent = { Text(listOf(r.reason, stamp(r.ts)).filter { it.isNotBlank() }.joinToString(" · ")) },
            )
            HorizontalDivider()
        }
        item { TextButton(onClick = { db.clearLog(); refresh() }, modifier = Modifier.padding(8.dp)) { Text("Clear history") } }
    }
}

@Composable
private fun Lists(tick: Int, refresh: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { Db.get(ctx) }
    val rules = remember(tick) { db.rules() }
    var input by rememberSaveable { mutableStateOf("") }
    // "408-555-1234" -> exact number, "408555*" -> every number starting with it
    val pattern = normalize(input).let { if (input.trim().endsWith("*")) "$it*" else it }
    val valid = if (pattern.endsWith("*")) pattern.length >= 4 else pattern.length >= 7

    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            OutlinedTextField(
                input, { input = it }, Modifier.fillMaxWidth().padding(top = 16.dp), singleLine = true,
                label = { Text("Number, or prefix ending in *") }, placeholder = { Text("408555*") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            )
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { db.setRule(pattern, false); input = ""; refresh() }, enabled = valid) { Text("Block") }
                OutlinedButton(onClick = { db.setRule(pattern, true); input = ""; refresh() }, enabled = valid) { Text("Always allow") }
            }
            if (rules.isEmpty()) Text("Your own lists win over the spam database. Contacts always ring.", style = MaterialTheme.typography.bodySmall)
        }
        items(rules) { r ->
            ListItem(
                headlineContent = { Text(if (r.pattern.endsWith("*")) r.pattern else pretty(r.pattern)) },
                supportingContent = { Text(if (r.allow) "Always allowed" else "Blocked") },
                trailingContent = { IconButton(onClick = { db.deleteRule(r.pattern); refresh() }) { Icon(Icons.Default.Delete, "Remove") } },
            )
            HorizontalDivider()
        }
    }
}
