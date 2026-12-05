package com.bsfm.filemanager

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream

private data class CatalogMod(val name: String, val version: String, val description: String, val url: String?, val targetGameVersion: String, val dependencies: List<String>)

@Composable
fun ModCatalogPanel() {
    val context = LocalContext.current
    var mods by remember { mutableStateOf<List<CatalogMod>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Tap Refresh to load the live Quest mod catalog.") }
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(refresh) {
        loading = true
        try {
            mods = withContext(Dispatchers.IO) {
                val connection = URL("https://mods.bsquest.xyz/mods.json").openConnection() as HttpURLConnection
                connection.connectTimeout = 12000
                connection.readTimeout = 12000
                try {
                    val raw = connection.inputStream.bufferedReader().use { it.readText() }
                    val root = raw.trim()
                    val objects = mutableListOf<JSONObject>()
                    fun collect(value: Any?) {
                        when (value) {
                            is JSONArray -> for (i in 0 until value.length()) collect(value.opt(i))
                            is JSONObject -> {
                                if (value.has("name") || value.has("id")) objects.add(value)
                                else {
                                    val keys = value.keys()
                                    while (keys.hasNext()) collect(value.opt(keys.next()))
                                }
                            }
                        }
                    }
                    if (root.startsWith("[")) collect(JSONArray(root)) else collect(JSONObject(root))
                    objects.distinctBy { it.optString("id") + it.optString("version") }.map { obj ->
                        val linkKeys = listOf("downloadUrl", "download", "modLink", "url")
                        val link = linkKeys.map { obj.optString(it, "") }.firstOrNull {
                            it.startsWith("https://") && (it.contains("releases/download") || it.endsWith(".qmod"))
                        }
                        val deps = mutableListOf<String>()
                        val depArray = obj.optJSONArray("dependencies")
                        if (depArray != null) for (i in 0 until depArray.length()) {
                            val dep = depArray.opt(i)
                            deps.add(if (dep is JSONObject) dep.optString("id", dep.optString("name")) else dep.toString())
                        }
                        CatalogMod(
                            obj.optString("name", obj.optString("id", "Unnamed mod")),
                            obj.optString("version", "Unknown"),
                            obj.optString("description", "No description supplied."),
                            link,
                            obj.optString("packageVersion", obj.optString("gameVersion", "Not specified")),
                            deps
                        )
                    }.sortedBy { it.name.lowercase() }
                } finally { connection.disconnect() }
            }
            message = if (mods.isEmpty()) "Feed loaded, but no mod entries were recognized." else "Loaded " + mods.size + " catalog entries."
        } catch (e: Exception) {
            message = "Catalog unavailable: " + (e.message ?: "network error")
        } finally { loading = false }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Quest mod catalog", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Live BSQMods feed", style = MaterialTheme.typography.bodySmall)
            }
            OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search mods") }, singleLine = true)
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(mods.filter { it.name.contains(query, true) }, key = { it.name + it.version }) { mod ->
                Card {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(mod.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Version " + mod.version, style = MaterialTheme.typography.labelSmall)
                        Text("Target Beat Saber: " + mod.targetGameVersion, style = MaterialTheme.typography.labelSmall)
                        Text(mod.description, style = MaterialTheme.typography.bodySmall)
                        if (mod.dependencies.isNotEmpty()) Text("Dependencies: " + mod.dependencies.joinToString(), style = MaterialTheme.typography.bodySmall)
                        Button(enabled = mod.url != null, onClick = {
                            try {
                                val request = DownloadManager.Request(Uri.parse(mod.url))
                                    .setTitle(mod.name)
                                    .setDescription("Quest mod download")
                                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS,
                                        mod.name.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".qmod")
                                (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                            } catch (_: Exception) { message = "Download could not be started." }
                        }) { Text(if (mod.url == null) "No direct package link" else "Download QMOD") }
                    }
                }
            }
        }
    }
}

@Composable
fun FeatureToolsPanel(storageGranted: Boolean, shizukuConnected: Boolean, shizukuAuthorized: Boolean, onOpenFiles: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf("Ready") }
    var scanResult by remember { mutableStateOf("") }
    var largest by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var modFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    val modsDir = File(Environment.getExternalStorageDirectory(), "ModData/com.beatgames.beatsaber/Mods")
    val backupDir = File(context.getExternalFilesDir(null), "BSFM/backups")

    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName)))
                status = "Allow installs from BSFM in Settings, then select the APK again."
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                status = "Android package installer opened. Finish installation there."
            }
        } catch (e: Exception) { status = "Could not open APK installer: " + e.message }
    }

    LaunchedEffect(refresh) {
        modFiles = try { modsDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList() }
        catch (_: Exception) { emptyList() }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Beat Saber tools", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)

        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APK sideloading", style = MaterialTheme.typography.titleMedium)
                Text("Select an APK and hand it to Android's package installer.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) }) {
                    Text("Select APK")
                }
            }
        }

        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mod backup", style = MaterialTheme.typography.titleMedium)
                Text("Source: " + modsDir.absolutePath, style = MaterialTheme.typography.bodySmall)
                Button(onClick = {
                    status = try {
                        if (!modsDir.isDirectory || !modsDir.canRead()) "Mod folder not found or inaccessible."
                        else {
                            backupDir.mkdirs()
                            val output = File(backupDir, "mods-" + System.currentTimeMillis() + ".zip")
                            ZipOutputStream(FileOutputStream(output)).use { zip ->
                                modsDir.walkTopDown().filter { it.isFile }.forEach { file ->
                                    zip.putNextEntry(ZipEntry(file.relativeTo(modsDir).invariantSeparatorsPath))
                                    file.inputStream().use { it.copyTo(zip) }
                                    zip.closeEntry()
                                }
                            }
                            "Backup created: " + output.name
                        }
                    } catch (e: Exception) { "Backup failed: " + e.message }
                }) { Text("Create backup") }
                OutlinedButton(onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Restore ZIP backup") }
                Text("Saved inside BSFM's private app storage: " + backupDir.absolutePath, style = MaterialTheme.typography.bodySmall)
            }
        }

        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Visible installed mod files", style = MaterialTheme.typography.titleMedium)
                Text(if (modsDir.isDirectory) modFiles.size.toString() + " files found" else "Mod folder not found or inaccessible")
                modFiles.take(10).forEach { file ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(file.name, Modifier.weight(1f), maxLines = 1)
                        TextButton(onClick = { deleteTarget = file }) { Text("Delete") }
                    }
                }
                OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
            }
        }

        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Storage analyzer", style = MaterialTheme.typography.titleMedium)
                Text(if (storageGranted) "Scans up to 4,000 readable files." else "Grant shared storage access to scan.")
                Button(enabled = storageGranted && !scanning, onClick = { scanning = true; scanResult = "" }) {
                    Text(if (scanning) "Scanning…" else "Scan storage")
                }
                if (scanResult.isNotBlank()) Text(scanResult, style = MaterialTheme.typography.bodySmall)
                largest.forEach { Text(it.first + " • " + featureFormatSize(it.second), style = MaterialTheme.typography.bodySmall) }
            }
        }

        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
                Text("Storage: " + if (storageGranted) "Granted" else "Not granted")
                Text("Shizuku service: " + if (shizukuConnected) "Connected" else "Disconnected")
                Text("Shizuku authorization: " + if (shizukuAuthorized) "Granted" else "Not granted")
                Text("Beat Saber: " + try { context.packageManager.getPackageInfo("com.beatgames.beatsaber", 0); "Installed" } catch (_: Exception) { "Not detected" })
                Text("Mod folder: " + if (modsDir.canRead()) "Readable" else "Not readable")
                Text("MBF currently works through its own supported workflow; no undocumented private API is assumed.")
                TextButton(onClick = onOpenFiles) { Text("Open file manager") }
            }
        }
    }

    LaunchedEffect(scanning) {
        if (scanning) {
            val result = withContext(Dispatchers.IO) {
                val root = Environment.getExternalStorageDirectory()
                var count = 0
                var total = 0L
                val top = mutableListOf<Pair<String, Long>>()
                try {
                    root.walkTopDown().maxDepth(6).forEach { file ->
                        if (count < 4000 && file.isFile) {
                            count++
                            val size = file.length()
                            total += size
                            top.add(file.name to size)
                            top.sortByDescending { it.second }
                            while (top.size > 10) top.removeAt(top.lastIndex)
                        }
                    }
                } catch (_: Exception) { }
                Triple(count, total, top)
            }
            scanResult = "Scanned " + result.first + " files • " + featureFormatSize(result.second) + " readable data"
            largest = result.third
            scanning = false
            status = "Storage scan complete."
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Restore mod backup?") },
            text = { Text("This will extract the selected ZIP into the visible Beat Saber Mods folder and may overwrite files. Back up the current folder first.") },
            confirmButton = { TextButton(onClick = {
                status = try {
                    if (!modsDir.exists() && !modsDir.mkdirs()) throw IllegalStateException("Mods folder cannot be created")
                    var written = 0
                    ZipInputStream(context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Backup file could not be opened")).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            val target = File(modsDir, entry.name)
                            val rootPath = modsDir.canonicalPath + File.separator
                            if (!target.canonicalPath.startsWith(rootPath)) throw SecurityException("Unsafe ZIP entry rejected")
                            if (entry.isDirectory) target.mkdirs() else {
                                target.parentFile?.mkdirs()
                                FileOutputStream(target).use { out -> zip.copyTo(out) }
                                written++
                            }
                            zip.closeEntry()
                            entry = zip.nextEntry
                        }
                    }
                    refresh++
                    "Restored " + written + " files from backup."
                } catch (e: Exception) { "Restore failed: " + e.message }
                restoreUri = null
            }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete " + target.name + "?") },
            text = { Text("This permanently removes the visible file. Create a backup first.") },
            confirmButton = { TextButton(onClick = {
                status = if (target.delete()) "Deleted " + target.name else "Delete failed; folder may be protected."
                deleteTarget = null
                refresh++
            }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } })
    }
}

private fun featureFormatSize(bytes: Long): String {
    if (bytes < 1024) return bytes.toString() + " B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = -1
    do { value /= 1024.0; index++ } while (value >= 1024.0 && index < units.lastIndex)
    return String.format("%.1f %s", value, units[index])
}
