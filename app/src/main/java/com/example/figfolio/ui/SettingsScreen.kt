package com.example.figfolio.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.figfolio.BuildConfig
import com.example.figfolio.data.FigureCsv
import com.example.figfolio.data.FigureStatus
import com.example.figfolio.update.UpdateViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: LibraryViewModel, updateVm: UpdateViewModel, onBack: () -> Unit) {
    val columns by vm.shelfColumns.collectAsState()
    val titleCase by vm.titleCase.collectAsState()
    val cutOut by vm.cutOut.collectAsState()
    val allFigures by vm.allFigures.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var exportList by remember { mutableStateOf<FigureStatus?>(null) }
    var confirmTitleCase by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var sliderValue by remember(columns) { mutableIntStateOf(columns) }

    fun listName(status: FigureStatus?) = status?.label ?: "All figures"

    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = vm.writeCsv(uri, exportList)
                Toast.makeText(
                    context,
                    if (ok) "Saved ${listName(exportList)}" else "Couldn't save the file",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val openCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = vm.importCsv(uri)
                Toast.makeText(
                    context,
                    when {
                        result == null -> "That file isn't a figure list. Choose a CSV saved from Figfolio."
                        result.skipped == 0 -> "Added ${figureCount(result.added)}"
                        else -> "Added ${figureCount(result.added)}. ${result.skipped} already here."
                    },
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // ---- Display -------------------------------------------------------
            Section("Display") {
                Text("Figures per shelf", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "How many stand side by side in Shelf view: $sliderValue",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = sliderValue.toFloat(),
                    onValueChange = { sliderValue = it.roundToInt() },
                    onValueChangeFinished = { vm.setShelfColumns(sliderValue) },
                    valueRange = 2f..5f,
                    steps = 2,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (2..5).forEach { Text("$it", style = MaterialTheme.typography.labelSmall) }
                }
                Spacer(Modifier.height(12.dp))
                SwitchRow(
                    title = "Remove white backgrounds",
                    detail = "Cuts figures out of plain white product pictures so they stand on the shelf.",
                    checked = cutOut,
                    onChange = vm::setCutOut,
                )
            }

            // ---- Adding figures ----------------------------------------------------
            Section("Names") {
                SwitchRow(
                    title = "Use Title Case for names",
                    detail = "“link from the legend of zelda” becomes “Link from the Legend of Zelda” when a figure is saved.",
                    checked = titleCase,
                    onChange = vm::setTitleCase,
                )
                if (titleCase && !allFigures.isNullOrEmpty()) {
                    OutlinedButton(onClick = { confirmTitleCase = true }) {
                        Text("Apply to figures already on my shelf")
                    }
                }
            }

            // ---- Lookup ----------------------------------------------------------
            Section("Backup database") { BackupDatabase(vm) }

            // ---- Export ----------------------------------------------------------
            Section("Export and backup") {
                Text(
                    "Save a list as a spreadsheet file, or share it as text (handy for sending your For Trade list). A saved file of all your figures is also a backup, except for photos you took yourself.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val figures = allFigures.orEmpty()
                    FilterChip(
                        selected = exportList == null,
                        onClick = { exportList = null },
                        label = { Text("All (${figures.size})") },
                    )
                    FigureStatus.entries.forEach { s ->
                        FilterChip(
                            selected = exportList == s,
                            onClick = { exportList = s },
                            label = { Text("${s.label} (${figures.count { it.status == s }})") },
                            leadingIcon = { StatusDot(s) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        saveCsv.launch("Figfolio - ${listName(exportList)}.csv")
                    }) {
                        Icon(Icons.Default.Save, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save CSV")
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            val list = vm.figuresForExport(exportList)
                            if (list.isEmpty()) {
                                Toast.makeText(context, "That list is empty", Toast.LENGTH_SHORT).show()
                                return@launch
                            }
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "My figures: ${listName(exportList)}")
                                putExtra(Intent.EXTRA_TEXT, FigureCsv.text(list, listName(exportList)))
                            }
                            context.startActivity(Intent.createChooser(send, "Share list"))
                        }
                    }) {
                        Icon(Icons.Default.Share, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share as text")
                    }
                }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { openCsv.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream")) }) {
                    Icon(Icons.Default.FileOpen, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import a saved CSV")
                }
            }

            // ---- About -----------------------------------------------------------
            Section("About") {
                Text("Figfolio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (BuildConfig.GITHUB_REPO.isNotBlank()) OutlinedButton(
                        enabled = !checking,
                        onClick = {
                            scope.launch {
                                checking = true
                                val found = updateVm.checkNow()
                                checking = false
                                if (!found) {
                                    Toast.makeText(context, "No newer version found", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                    ) {
                        if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.SystemUpdate, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check for updates")
                    }
                    if (BuildConfig.GITHUB_REPO.isNotBlank()) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}"))
                                )
                            }
                        }) {
                            Icon(Icons.Default.Code, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Source")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Figure details from UPCitemdb, UPCDatabase.org if you add a key, web pages you share, and a built-in amiibo list from the AmiiboAPI " +
                        "project (© 2017 Nevin Vu, MIT license). Boxes and barcodes are read on your phone with " +
                        "Google ML Kit. Your collection is stored only on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmTitleCase) {
        AlertDialog(
            onDismissRequest = { confirmTitleCase = false },
            title = { Text("Change existing names?") },
            text = { Text("Every name on your shelf will be converted to Title Case. This can't be undone automatically.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmTitleCase = false
                    scope.launch {
                        val n = vm.applyTitleCaseToAll()
                        Toast.makeText(
                            context,
                            if (n == 0) "All names were already in Title Case" else "Updated $n name${if (n == 1) "" else "s"}",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }) { Text("Convert") }
            },
            dismissButton = { TextButton(onClick = { confirmTitleCase = false }) { Text("Cancel") } },
        )
    }
}

/** Lets the user add their own free key for a second product database. */
@Composable
private fun BackupDatabase(vm: LibraryViewModel) {
    val saved by vm.backupKey.collectAsState()
    var key by remember(saved) { mutableStateOf(saved) }
    var problem by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun save(value: String) {
        scope.launch {
            checking = true
            problem = vm.setBackupKey(value)
            checking = false
            if (problem == null) {
                val done = if (value.isBlank()) "Key removed" else "The key works and is saved"
                Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Text(
        "When UPCitemdb reaches its limit or doesn't know a figure, Figfolio can ask UPCDatabase.org too. " +
            "Make a free account there, create an API key, and paste it here. Its name searches don't include pictures.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = key,
        onValueChange = { key = it.filterNot(Char::isWhitespace); problem = null },
        label = { Text("UPCDatabase.org key") },
        singleLine = true,
        isError = problem != null,
        supportingText = problem?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(enabled = !checking && key.isNotBlank() && key != saved, onClick = { save(key) }) {
            Text(if (checking) "Checking…" else "Check and save")
        }
        if (saved.isNotBlank()) {
            TextButton(enabled = !checking, onClick = { save("") }) { Text("Remove") }
        } else {
            TextButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://upcdatabase.org/apikeys")))
                }
            }) { Text("Get a free key") }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(12.dp))
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    Column(content = content)
    Spacer(Modifier.height(12.dp))
    HorizontalDivider()
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
