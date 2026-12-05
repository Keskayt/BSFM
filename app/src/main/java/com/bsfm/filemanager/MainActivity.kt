package com.bsfm.filemanager

import android.content.Intent
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Base64
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import java.text.DateFormat
import java.util.Date
import rikka.shizuku.Shizuku


private class ShizukuFile(path: String, private val directory: Boolean) : File(path) {
    override fun isDirectory(): Boolean = directory
}

class MainActivity : ComponentActivity() {
    var shizukuBinderReady by mutableStateOf(false)
        private set
    var shizukuPermissionGranted by mutableStateOf(false)
        private set
    var shizukuFileAccessService by mutableStateOf<IFileAccessService?>(null)
        private set
    private var userServiceBound = false
    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(this, ShizukuFileAccessService::class.java))
            .daemon(false)
            .processNameSuffix("fileaccess")
            .version(1)
    }
    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            shizukuFileAccessService = IFileAccessService.Stub.asInterface(binder)
        }
        override fun onServiceDisconnected(name: ComponentName) {
            shizukuFileAccessService = null
            userServiceBound = false
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { updateShizukuState() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { updateShizukuState() }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST) updateShizukuState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        updateShizukuState()
        setContent {
            BSFMApp(
                shizukuBinderReady = shizukuBinderReady,
                shizukuPermissionGranted = shizukuPermissionGranted,
                shizukuFileAccessService = shizukuFileAccessService,
                onConnectShizuku = { connectShizuku() },
                onOpenShizuku = { openShizuku() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        updateShizukuState()
    }

    override fun onDestroy() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        if (userServiceBound) {
            try { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) } catch (_: Exception) {}
            userServiceBound = false
        }
        super.onDestroy()
    }

    private fun updateShizukuState() {
        val ready = try { Shizuku.pingBinder() } catch (_: Exception) { false }
        shizukuBinderReady = ready
        shizukuPermissionGranted = ready && try {
            Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) { false }
        if (!shizukuPermissionGranted) {
            shizukuFileAccessService = null
            if (userServiceBound) {
                try { Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true) } catch (_: Exception) {}
                userServiceBound = false
            }
        } else if (!userServiceBound && Shizuku.getVersion() >= 10) {
            try {
                Shizuku.bindUserService(userServiceArgs, userServiceConnection)
                userServiceBound = true
            } catch (_: Exception) {
                shizukuFileAccessService = null
            }
        }
    }

    private fun connectShizuku() {
        updateShizukuState()
        if (!shizukuBinderReady) {
            openShizuku()
            return
        }
        if (!shizukuPermissionGranted) {
            try { Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST) }
            catch (_: Exception) { updateShizukuState() }
        }
    }

    private fun openShizuku() {
        val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        if (launch != null) startActivity(launch)
    }

    companion object {
        private const val SHIZUKU_PERMISSION_REQUEST = 7301
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun BSFMApp(
    shizukuBinderReady: Boolean,
    shizukuPermissionGranted: Boolean,
    shizukuFileAccessService: IFileAccessService?,
    onConnectShizuku: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    val context = LocalContext.current
    var currentPath by remember { mutableStateOf(Environment.getExternalStorageDirectory().absolutePath) }
    var refresh by remember { mutableIntStateOf(0) }
    var selectedTab by remember { mutableStateOf("Files") }
    var showCreate by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    var folderNotice by remember { mutableStateOf<String?>(null) }

    val hasAccess = remember(refresh) {
        android.os.Build.VERSION.SDK_INT < 30 || Environment.isExternalStorageManager()
    }
    val currentDir = remember(currentPath, refresh) { File(currentPath) }
    val entries = remember(currentPath, refresh, shizukuFileAccessService) {
        val normal = currentDir.listFiles()?.toList()
        val remote = try {
            shizukuFileAccessService?.listFiles(currentPath)?.map { encoded ->
                val isDir = encoded.startsWith("D:")
                val path = String(Base64.decode(encoded.substring(2), Base64.NO_WRAP), Charsets.UTF_8)
                ShizukuFile(path, isDir)
            }
        } catch (_: Exception) { null }
        (remote ?: normal ?: emptyList()).sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
    }
    val root = Environment.getExternalStorageDirectory().absolutePath

    fun openBeatSaberFolder(folder: String, label: String) {
        val installed = try {
            context.packageManager.getPackageInfo("com.beatgames.beatsaber", 0)
            true
        } catch (_: Exception) { false }

        if (!installed) {
            folderNotice = "Game not installed. Beat Saber was not found on this headset."
            return
        }
        if (!hasAccess) {
            folderNotice = "Storage permission missing. Please grant BSFM storage access, then try again."
            return
        }

        val target = File(root, folder)
        val accessible = try {
            if (shizukuFileAccessService != null) {
                shizukuFileAccessService.listFiles(target.absolutePath) != null
            } else target.isDirectory && target.listFiles() != null
        } catch (_: Exception) { false }
        if (!accessible) {
            val shizukuInstalled = try {
                context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
                true
            } catch (_: Exception) { false }

            folderNotice = if (!shizukuInstalled) {
                "Shizuku not installed. Install Shizuku on your Quest, then open it and start its service before trying again."
            } else if (label == "OBB") {
                "Couldn't access the Beat Saber OBB folder. Please open Shizuku and make sure its service is running, then try again."
            } else {
                "Couldn't access the Beat Saber Files folder. Android may restrict Android/data. Please open Shizuku and make sure its service is running, then try again."
            }
            return
        }
        currentPath = target.absolutePath
        selectedTab = "Files"
    }

    val openObb = { openBeatSaberFolder("Android/obb/com.beatgames.beatsaber", "OBB") }
    val openGameFiles = { openBeatSaberFolder("Android/data/com.beatgames.beatsaber", "Files") }
    val grantStorage = {
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"))
        context.startActivity(intent)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFB69CFF),
            secondary = androidx.compose.ui.graphics.Color(0xFF80CBC4),
            background = androidx.compose.ui.graphics.Color(0xFF101116),
            surface = androidx.compose.ui.graphics.Color(0xFF191B23)
        )
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("BSFM", fontWeight = FontWeight.Bold)
                            Text(selectedTab, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        IconButton(onClick = { refresh++ }) { Icon(Icons.Default.Refresh, "Refresh") }
                        IconButton(onClick = { showCreate = true }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            },
            bottomBar = {
                NavigationBar {
                    listOf("Home", "Files", "Beat Saber", "Discover", "Setup", "Settings").forEach { tab ->
                        val icon = when(tab) {
                            "Home" -> Icons.Default.Home
                            "Files" -> Icons.Default.Folder
                            "Beat Saber" -> Icons.Default.SportsEsports
                            "Discover" -> Icons.Default.Explore
                            "Setup" -> Icons.Default.Info
                            else -> Icons.Default.Settings
                        }
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { Icon(icon, tab) },
                            label = { Text(tab, maxLines = 1) }
                        )
                    }
                }
            }
        ) { padding ->
            when (selectedTab) {
                "Files" -> {
                    Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 14.dp)) {
                        Text(currentPath, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(vertical = 12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = openObb, modifier = Modifier.weight(1f)) { Text("Beat Saber OBB") }
                            OutlinedButton(onClick = openGameFiles, modifier = Modifier.weight(1f)) { Text("Beat Saber Files") }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (!hasAccess) {
                            PermissionPanel(onGrant = grantStorage)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(onClick = { currentPath = root }, label = { Text("Internal storage") },
                                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, null) })
                                AssistChip(onClick = {
                                    if (currentDir.parentFile != null && currentPath != root) currentPath = currentDir.parent
                                }, label = { Text("Up") }, leadingIcon = { Icon(Icons.Default.ArrowUpward, null) })
                            }
                            Spacer(Modifier.height(8.dp))
                            if (entries.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (shizukuFileAccessService != null) "This folder is empty or Shizuku could not read it." else "This folder is empty or inaccessible. Connect and authorize Shizuku, then wait for its file service to connect.")
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    items(entries, key = { it.absolutePath }) { file ->
                                        FileRow(file,
                                            onOpen = { if (file.isDirectory) currentPath = file.absolutePath },
                                            onDelete = { pendingDelete = file })
                                    }
                                }
                            }
                        }
                    }
                }
                "Home" -> HomePanel(
                    hasAccess, root, refresh, openObb, openGameFiles, grantStorage
                )
                "Beat Saber" -> FeatureToolsPanel(
                    storageGranted = hasAccess,
                    shizukuConnected = shizukuBinderReady,
                    shizukuAuthorized = shizukuPermissionGranted,
                    onOpenFiles = { selectedTab = "Files" }
                )
                "Discover" -> ModCatalogPanel()
                "Setup" -> SetupPanel()
                else -> SettingsPanel(
                    storageGranted = hasAccess,
                    shizukuBinderReady = shizukuBinderReady,
                    shizukuPermissionGranted = shizukuPermissionGranted,
                    shizukuFileAccessService = shizukuFileAccessService,
                    onGrantStorage = grantStorage,
                    onConnectShizuku = onConnectShizuku,
                    onOpenShizuku = onOpenShizuku
                )
            }
        }

        folderNotice?.let { message ->
            AlertDialog(
                onDismissRequest = { folderNotice = null },
                title = { Text(if (message.startsWith("Game not installed")) "Game not installed" else "Folder access error") },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = { folderNotice = null }) { Text("OK") } }
            )
        }

        if (showCreate) {
            AlertDialog(
                onDismissRequest = { showCreate = false; newFolderName = "" },
                title = { Text("Create folder") },
                text = { OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it },
                    label = { Text("Folder name") }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        val name = newFolderName.trim()
                        if (name.isNotEmpty() && !name.contains("/") && hasAccess) {
                            val newPath = File(currentPath, name).absolutePath
                            val created = try { shizukuFileAccessService?.createDirectory(newPath) } catch (_: Exception) { false }
                            if (created != true) File(newPath).mkdir()
                            refresh++
                        }
                        showCreate = false
                        newFolderName = ""
                    }) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { showCreate = false; newFolderName = "" }) { Text("Cancel") } }
            )
        }
        pendingDelete?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Delete ${target.name}?") },
                text = { Text("This permanently deletes the selected item. Make sure you have a backup.") },
                confirmButton = {
                    TextButton(onClick = {
                        val deleted = try {
                            if (target is ShizukuFile) shizukuFileAccessService?.deleteRecursively(target.absolutePath) else null
                        } catch (_: Exception) { false }
                        if (deleted != true) target.deleteRecursively()
                        refresh++
                        pendingDelete = null
                    }) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun SetupPanel() {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("BSFM setup", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Follow these steps to install BSFM and get started on your Meta Quest. BSFM runs directly on a standalone Quest; a computer or Android device is recommended for installation and troubleshooting, but a traditional PC is not required.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "Supported setup platforms: Windows 10, Windows 11, macOS 16 Tahoe and later, ChromeOS, and Android. Your Quest must have Developer Mode enabled before sideloading.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )

        SetupStepCard("1", "Open the project page",
            "Visit the BSFM GitHub repository and look for the latest build or release information.",
            actionLabel = "Open BSFM GitHub",
            onAction = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Keskayt/BSFM"))) })

        SetupStepCard("2", "Download the APK",
            "If a GitHub Actions build is provided as an artifact, download the artifact ZIP and extract the APK. If a release provides an APK directly, use that file.")

        SetupStepCard("3", "Enable Developer Mode",
            "Turn on Developer Mode for your Quest headset before sideloading. Your Meta account may need to meet Meta's developer registration requirements. Follow Meta's current instructions if Developer Mode is unavailable.")

        SetupStepCard("4", "Sideload BSFM to your Quest",
            "Use a supported device and sideloading method, such as SideQuest, then choose the BSFM APK to install. A PC is recommended, but compatible Android and ChromeOS workflows may also be used.")

        SetupStepCard("5", "Open BSFM and review permissions",
            "Launch BSFM from your Quest app library. Grant only the permissions needed for the features you want to test. Some protected Android folders may remain inaccessible.")

        SetupStepCard("6", "Connect with WebADB (optional)",
            "To grant BSFM full storage access, open WebADB on a supported device and connect to your Quest (you may need to grant access from inside your headset). Then use the WebADB shell to run the BSFM storage-access command provided in the setup instructions. WebADB is only needed for this additional access step, not for normal standalone use.")

        SetupStepCard("7", "Test carefully",
            "Start with browsing and read-only tools. Back up important data before trying deletion or restore operations. Report problems through GitHub.",
            actionLabel = "Report an issue",
            onAction = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Keskayt/BSFM/issues"))) })

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Important", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Installing BSFM does not automatically grant access to protected Beat Saber directories. Android and Horizon OS enforce restrictions that the app cannot simply bypass. Back up important data before using file operations.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun SetupStepCard(
    number: String,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(number, Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold)
                }
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(description, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun SettingsPanel(
    storageGranted: Boolean,
    shizukuBinderReady: Boolean,
    shizukuPermissionGranted: Boolean,
    shizukuFileAccessService: IFileAccessService?,
    onGrantStorage: () -> Unit,
    onConnectShizuku: () -> Unit,
    onOpenShizuku: () -> Unit
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Storage access", style = MaterialTheme.typography.titleMedium)
                Text(if (storageGranted) "Shared storage permission: Granted" else "Shared storage permission: Not granted")
                if (!storageGranted) Button(onClick = onGrantStorage) { Text("Grant storage access") }
            }
        }
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Shizuku connection", style = MaterialTheme.typography.titleMedium)
                Text(when {
                    !shizukuBinderReady -> "Service: Not connected"
                    shizukuPermissionGranted -> "Service: Connected • BSFM authorized"
                    else -> "Service: Connected • Permission needed"
                })
                Text(
                    "Start Shizuku's service first. Then connect BSFM and approve its permission request in Shizuku.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!shizukuBinderReady) {
                    Button(onClick = onOpenShizuku) { Text("Open Shizuku") }
                }
                Button(onClick = onConnectShizuku) {
                    Text(if (shizukuPermissionGranted) "Check connection" else "Connect to Shizuku")
                }
                if (shizukuPermissionGranted) {
                    Text(if (shizukuFileAccessService != null) "Shizuku file service connected. Protected-folder browsing is available where Android permits it." else "BSFM is authorized. Waiting for its Shizuku file service to connect.",
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        InfoPanel(
            "Other integrations",
            "MBF: planned integration\\nGitHub: planned integration",
            "All destructive operations will require confirmation. Backups will be supported before replacing existing files."
        )
    }
}

@Composable
private fun PermissionPanel(onGrant: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.FolderOff, null, modifier = Modifier.size(52.dp),
            tint = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.height(12.dp))
        Text("Storage access needed", style = MaterialTheme.typography.titleLarge)
        Text("Allow BSFM to manage shared storage so it can browse folders and organize files.",
            modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onGrant) { Text("Grant storage access") }
    }
}

@Composable
private fun FileRow(file: File, onOpen: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpen() }.padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (file.isDirectory) Icons.Default.Folder else Icons.Default.InsertDriveFile,
                null, tint = if (file.isDirectory) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(file.name, maxLines = 1, fontWeight = FontWeight.Medium)
                Text(if (file.isDirectory) "Folder" else "${formatSize(file.length())} • ${DateFormat.getDateInstance().format(Date(file.lastModified()))}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() },
                        leadingIcon = { Icon(Icons.Default.Delete, null) })
                }
            }
        }
    }
}

@Composable
private fun HomePanel(
    hasAccess: Boolean,
    root: String,
    refresh: Int,
    onOpenObb: () -> Unit,
    onOpenGameFiles: () -> Unit,
    onGrantStorage: () -> Unit
) {
    val storage = remember(refresh) {
        val stat = android.os.StatFs(root)
        Pair(stat.totalBytes, stat.availableBytes)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Your Quest files, organized.", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "DOWNLOAD AND USE AT YOUR OWN RISK!",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    "BSFM is experimental software. File operations may cause data loss or affect Beat Saber. Back up important files before use.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        if (!hasAccess) {
            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Storage access needed", style = MaterialTheme.typography.titleMedium)
                    Text("Grant BSFM access to shared storage to browse files and view storage details.")
                    Button(onClick = onGrantStorage) { Text("Grant storage access") }
                }
            }
        }
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("Internal storage", style = MaterialTheme.typography.titleMedium)
                Text(if (hasAccess) "${formatSize(storage.second)} available of ${formatSize(storage.first)}"
                    else "Grant storage access to view storage details")
                if (hasAccess) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(progress = { if (storage.first > 0) (storage.first-storage.second).toFloat()/storage.first else 0f },
                        modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Text("Beat Saber folders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onOpenObb, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Inventory2, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Beat Saber OBB")
            }
            OutlinedButton(onClick = onOpenGameFiles, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.FolderSpecial, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Beat Saber Files")
            }
        }
        Card {
            Column(Modifier.padding(16.dp)) {
                Text("BSFM preview", style = MaterialTheme.typography.titleMedium)
                Text("File manager foundation • Quest mod tools coming next")
            }
        }
    }
}

@Composable
private fun InfoPanel(title: String, body: String, footer: String = "") {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (footer.isNotBlank()) Text(footer, style = MaterialTheme.typography.bodySmall)
    }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var index = -1
    do { value /= 1024.0; index++ } while (value >= 1024 && index < units.lastIndex)
    return String.format("%.1f %s", value, units[index])
}
