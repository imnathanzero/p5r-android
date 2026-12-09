package io.github.p5rrecomp

import android.app.NativeActivity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.provider.Settings
import android.system.Os
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FileReader
import java.io.FileWriter
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern
import java.util.zip.ZipInputStream

class Launcher : ComponentActivity() {

    companion object {
        const val DATA = "Persona 5 Royal"

        private val KNOWN_BUILDS = arrayOf(
            "708BCACA873EA32B", // US
            "B78A03E489E5BD92", // EU
            "6E1F4CAE92A28C91", // JP
            "2F2253ACD6BE5D87"  // Asia
        )

        fun dataDir(): File = File(Environment.getExternalStorageDirectory(), DATA)

        fun keysFile(c: Context, name: String): File = File(File(c.filesDir, "keys"), name)

        fun readConfig(f: File): MutableMap<String, String> {
            val out = LinkedHashMap<String, String>()
            if (!f.canRead()) return out
            try {
                BufferedReader(FileReader(f)).use { r ->
                    while (true) {
                        val line = r.readLine()?.trim() ?: break
                        val eq = line.indexOf('=')
                        if (eq > 0) out[line.substring(0, eq)] = line.substring(eq + 1)
                    }
                }
            } catch (_: Exception) {
            }
            return out
        }

        fun writeConfig(f: File, config: Map<String, String>): Boolean = try {
            FileWriter(f).use { w ->
                for ((k, v) in config) w.write("$k=$v\n")
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private data class OptionDef(
        val key: String,
        val es: String,
        val en: String,
        val values: List<String>,
        val labelsEs: List<String>,
        val labelsEn: List<String>,
        val defaultPick: Int,
        val isSwitch: Boolean = false,
        val switchOnValue: String? = null
    ) {
        fun labels(): List<String> = values.indices.map { Lang.t(labelsEs[it], labelsEn[it]) }
        fun labelAt(idx: Int): String = Lang.t(labelsEs[idx], labelsEn[idx])
        fun isOn(pick: Int): Boolean = isSwitch && switchOnValue != null && switchOnValue == values[pick]
        fun pickFor(on: Boolean): Int {
            for (i in values.indices) {
                if ((values[i] == switchOnValue) == on) return i
            }
            return defaultPick
        }
    }

    private data class DialogMessage(val title: String, val message: String)

    private val optionDefs = listOf(
        OptionDef(
            "language", "Idioma de textos y subtítulos", "Text and subtitle language",
            listOf("auto", "en-US", "es", "fr", "de", "it", "ja", "ko", "zh-Hans", "zh-Hant"),
            listOf("Automático (idioma del dispositivo)", "English", "Español", "Français", "Deutsch",
                "Italiano", "日本語", "한국어", "简体中文", "繁體中文"),
            listOf("Automatic (device language)", "English", "Español", "Français", "Deutsch",
                "Italiano", "日本語", "한국어", "简体中文", "繁體中文"),
            0
        ),
        OptionDef(
            "RESOLUTION", "Resolución", "Resolution",
            listOf("360p", "480p", "720p", "1080p"),
            listOf("360p", "480p", "720p", "1080p"),
            listOf("360p", "480p", "720p", "1080p"),
            2
        ),
        OptionDef(
            "NX_STRETCH", "Pantalla completa (estirar)", "Fullscreen (stretch)",
            listOf("0", "1"), listOf("Desactivada", "Activada"), listOf("Off", "On"),
            0, isSwitch = true, switchOnValue = "1"
        ),
        OptionDef(
            "NX_HUD_1080", "Interfaz", "Interface",
            listOf("0", "1"),
            listOf("720p (más rápida)", "1080p (textos nítidos)"),
            listOf("720p (faster)", "1080p (sharp text)"),
            0
        ),
        OptionDef(
            "GRAPHICS", "Gráficos", "Graphics",
            listOf("low", "medium", "high"),
            listOf("Bajos", "Medios", "Altos"),
            listOf("Low", "Medium", "High"),
            0
        ),
        OptionDef(
            "NX_FPS_CAP", "Fotogramas por segundo", "Frame rate",
            listOf("30", "60"),
            listOf("30 fps", "60 fps (experimental)"),
            listOf("30 fps", "60 fps (experimental)"),
            0
        ),
        OptionDef(
            "NX_SHADOWS", "Sombras", "Shadows",
            listOf("0", "1"), listOf("Desactivadas", "Activadas"), listOf("Off", "On"),
            0, isSwitch = true, switchOnValue = "1"
        ),
        OptionDef(
            "NX_SHOW_FPS", "Contador de FPS", "FPS counter",
            listOf("0", "1"), listOf("Desactivado", "Activado"), listOf("Off", "On"),
            0, isSwitch = true, switchOnValue = "1"
        ),
        OptionDef(
            "NX_SKIP_INTRO", "Saltar introducción", "Skip intro",
            listOf("1", "0"), listOf("Activado", "Desactivado"), listOf("On", "Off"),
            0, isSwitch = true, switchOnValue = "1"
        ),
        OptionDef(
            "NX_TOUCH_SHOW", "Controles táctiles", "On-screen controls",
            listOf("1", "0"), listOf("Activados", "Desactivados"), listOf("On", "Off"),
            0, isSwitch = true, switchOnValue = "1"
        ),
        OptionDef(
            "NX_TOUCH_HIDE", "Ocultar controles", "Hide controls",
            listOf("0", "1"), listOf("No (visibles)", "Sí (invisibles)"), listOf("No (visible)", "Yes (invisible)"),
            0, isSwitch = true, switchOnValue = "1"
        ),
        OptionDef(
            "NX_TOUCH_SIZE", "Tamaño de los botones", "Button size",
            listOf("80", "100", "125"),
            listOf("Pequeño", "Normal", "Grande"),
            listOf("Small", "Normal", "Large"),
            1
        ),
        OptionDef(
            "NX_TOUCH_OPACITY", "Opacidad de los botones", "Button opacity",
            listOf("50", "85", "100"),
            listOf("Baja", "Normal", "Alta"),
            listOf("Low", "Normal", "High"),
            1
        ),
        OptionDef(
            "NX_NO_CROWD", "Gente / Multitudes de NPCs", "Crowd NPCs",
            listOf("0", "1"),
            listOf("Activada (normal)", "Desactivada (más FPS)"),
            listOf("Enabled (normal)", "Disabled (more FPS)"),
            0, isSwitch = true, switchOnValue = "0"
        ),
        OptionDef(
            "NX_DISABLE_BLOOM", "Post-procesado (bloom/brillo)", "Post-processing (bloom)",
            listOf("0", "1"),
            listOf("Activado (normal)", "Desactivado (más FPS)"),
            listOf("Enabled (normal)", "Disabled (more FPS)"),
            0, isSwitch = true, switchOnValue = "0"
        ),
        OptionDef(
            "NX_GAMEPAD_LAYOUT", "Botones del mando físico", "Physical gamepad buttons",
            listOf("0", "1"),
            listOf("Nintendo (A dcha, B abajo)", "Xbox / PC (A abajo, B dcha)"),
            listOf("Nintendo (A right, B down)", "Xbox / PC (A down, B right)"),
            0
        ),
        OptionDef(
            "NX_STICK_SENSITIVITY", "Sensibilidad palanca táctil", "Touch stick sensitivity",
            listOf("50", "75", "100", "125", "150", "200"),
            listOf("50%", "75%", "100%", "125%", "150%", "200%"),
            listOf("50%", "75%", "100%", "125%", "150%", "200%"),
            2
        ),
        OptionDef(
            "NX_CAMERA_SENSITIVITY", "Sensibilidad cámara táctil", "Touch camera sensitivity",
            listOf("50", "75", "100", "125", "150", "200", "250"),
            listOf("50%", "75%", "100%", "125%", "150%", "200%", "250%"),
            listOf("50%", "75%", "100%", "125%", "150%", "200%", "250%"),
            2
        )
    )

    private val optionMap = optionDefs.associateBy { it.key }
    private val picks = mutableStateMapOf<String, Int>()
    private val config = LinkedHashMap<String, String>()

    private var activeTab by mutableIntStateOf(0)
    private var isReady by mutableStateOf(false)
    private var statusMessage by mutableStateOf("")
    private var playLabel by mutableStateOf("")
    private var gameSubtitle by mutableStateOf("")
    private var keysSubtitle by mutableStateOf("")
    private var driverSubtitle by mutableStateOf("")
    private var hasCustomDriver by mutableStateOf(false)

    private var busyMessage by mutableStateOf<String?>(null)
    private var activeMessage by mutableStateOf<DialogMessage?>(null)
    private var showSaveImportDialog by mutableStateOf(false)
    private var activePickerKey by mutableStateOf<String?>(null)

    private val pickGameLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.data?.let { onGamePicked(it) }
        refresh()
    }
    private val pickKeysLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.let { onKeysPicked(it) }
        refresh()
    }
    private val pickIconLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.data?.let { onIconPicked(it) }
    }
    private val pickDriverLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.data?.let { importDriver(it) }
    }
    private val pickCpkLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.data?.let { importCpk(it) }
    }
    private val pickZipLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.data?.let { importSaves(it, isZip = true) }
    }
    private val pickFolderLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == RESULT_OK) res.data?.data?.let { importSaves(it, isZip = false) }
    }
    private val prepareLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refresh()
    }

    private fun t(es: String, en: String): String = Lang.t(es, en)

    private fun prefs(): SharedPreferences = getSharedPreferences("game", MODE_PRIVATE)
    private fun gameUri(): String? = prefs().getString("uri", null)
    private fun gameName(): String = prefs().getString("name", "") ?: ""
    private fun hasKeys(): Boolean = keysFile(this, "prod.keys").length() > 0

    private fun hasAccess(): Boolean {
        if (Build.VERSION.SDK_INT < 30) {
            return checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        return Environment.isExternalStorageManager()
    }

    private fun gameReadable(): Boolean = try {
        val uri = gameUri() ?: return false
        contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false
    } catch (_: Exception) {
        false
    }

    private fun prepared(): Boolean {
        val note = File(dataDir(), "spirv/import.txt")
        if (!note.canRead()) return false
        return try {
            BufferedReader(FileReader(note)).use { gameName() == it.readLine() }
        } catch (_: Exception) {
            false
        }
    }

    private fun hasData(): Boolean =
        File(dataDir(), "exefs/main").canRead() || File(dataDir(), "analysis/main.bin").canRead()

    private fun wrongBuild(): String? {
        val main = File(dataDir(), "exefs/main")
        if (!main.canRead()) return null
        val id = ByteArray(8)
        try {
            RandomAccessFile(main, "r").use { f ->
                f.seek(0x40)
                f.readFully(id)
            }
        } catch (_: IOException) {
            return "?"
        }
        val have = id.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
        return if (have in KNOWN_BUILDS) null else have
    }

    private fun displayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) return c.getString(0) ?: ""
            }
        } catch (_: Exception) {
        }
        val last = uri.lastPathSegment ?: return ""
        return last.substring(last.lastIndexOf('/') + 1)
    }

    private fun openDocIntent(type: String, multiple: Boolean = false): Intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            this.type = type
            if (multiple) putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        for (o in optionDefs) picks[o.key] = o.defaultPick
        if (savedInstanceState != null) activeTab = savedInstanceState.getInt("tab", 0)
        refresh()

        setContent {
            P5rMd3eTheme {
                LauncherScreen()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", activeTab)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun LauncherScreen() {
        val navItems = listOf(
            Triple(t("Configuración del juego", "Game setup"), t("Juego", "Setup"), Icons.Rounded.FolderOpen),
            Triple(t("Pantalla y rendimiento", "Display and performance"), t("Pantalla", "Display"), Icons.Rounded.DisplaySettings),
            Triple(t("Controles", "Controls"), t("Controles", "Controls"), Icons.Rounded.SportsEsports),
            Triple(t("Datos y herramientas", "Data and tools"), t("Datos", "Data"), Icons.Rounded.Tune)
        )

        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    navItems.forEachIndexed { idx, (_, shortLabel, icon) ->
                        NavigationBarItem(
                            selected = activeTab == idx,
                            onClick = { activeTab = idx },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(10.dp))

                // Focal MD3E Launch Hero Card above the fold.
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Persona 5 Royal",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = if (isReady) t("Listo", "Ready") else t("Configuración requerida", "Setup needed"),
                                ready = isReady
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        Spacer(Modifier.height(14.dp))
                        ExpressivePrimaryButton(
                            text = playLabel,
                            onClick = { onPlayClick() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                AnimatedContent(
                    targetState = activeTab,
                    label = "tabPane",
                    modifier = Modifier.weight(1f)
                ) { tab ->
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            Text(
                                text = navItems[tab].first,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 10.dp)
                            )
                        }
                        when (tab) {
                            0 -> {
                                item {
                                    ActionItemCard(
                                        title = t("Archivo del juego (.nsp / .xci)", "Game file (.nsp / .xci)"),
                                        subtitle = gameSubtitle,
                                        primaryLabel = t("Elegir", "Choose"),
                                        onPrimaryClick = { pickGameLauncher.launch(openDocIntent("*/*")) },
                                        index = 0,
                                        count = 3
                                    )
                                }
                                item {
                                    ActionItemCard(
                                        title = t("Claves (prod.keys)", "Keys (prod.keys)"),
                                        subtitle = keysSubtitle,
                                        primaryLabel = t("Elegir", "Choose"),
                                        onPrimaryClick = { pickKeysLauncher.launch(openDocIntent("*/*", multiple = true)) },
                                        index = 1,
                                        count = 3
                                    )
                                }
                                item {
                                    ActionItemCard(
                                        title = t("Icono", "Icon"),
                                        subtitle = t("Personalizado", "Custom"),
                                        primaryLabel = t("Elegir imagen", "Choose a picture"),
                                        primaryTonal = false,
                                        onPrimaryClick = { pickIconLauncher.launch(openDocIntent("image/*")) },
                                        index = 2,
                                        count = 3
                                    )
                                }
                            }
                            1 -> {
                                item { SectionSubheading(t("Idioma y salida", "Language and output")) }
                                val g1 = listOf("language", "RESOLUTION", "NX_HUD_1080", "NX_STRETCH", "NX_SKIP_INTRO")
                                g1.forEachIndexed { idx, key ->
                                    item(key = key) { OptionCardItem(key, idx, g1.size) }
                                }
                                item { SectionSubheading(t("Gráficos y rendimiento", "Graphics and performance")) }
                                val g2 = listOf(
                                    "GRAPHICS", "NX_FPS_CAP", "NX_SHADOWS",
                                    "NX_NO_CROWD", "NX_DISABLE_BLOOM", "NX_SHOW_FPS"
                                )
                                g2.forEachIndexed { idx, key ->
                                    item(key = key) { OptionCardItem(key, idx, g2.size) }
                                }
                            }
                            2 -> {
                                item { SectionSubheading(t("Disposición táctil", "Touch layout")) }
                                val g1 = listOf("NX_TOUCH_SHOW", "NX_TOUCH_HIDE", "NX_TOUCH_SIZE", "NX_TOUCH_OPACITY")
                                g1.forEachIndexed { idx, key ->
                                    item(key = key) { OptionCardItem(key, idx, g1.size + 1) }
                                }
                                item {
                                    ActionItemCard(
                                        title = t("Posición de los controles", "Controls position"),
                                        primaryLabel = t("Mover", "Move"),
                                        onPrimaryClick = {
                                            if (!hasAccess()) askAccess()
                                            else {
                                                save()
                                                startActivity(Intent(this@Launcher, ControlsEditor::class.java))
                                            }
                                        },
                                        index = g1.size,
                                        count = g1.size + 1
                                    )
                                }
                                item { SectionSubheading(t("Sensibilidad y mando", "Sensitivity and gamepad")) }
                                val g2 = listOf("NX_STICK_SENSITIVITY", "NX_CAMERA_SENSITIVITY", "NX_GAMEPAD_LAYOUT")
                                g2.forEachIndexed { idx, key ->
                                    item(key = key) { OptionCardItem(key, idx, g2.size) }
                                }
                            }
                            3 -> {
                                item {
                                    ActionItemCard(
                                        title = t("Partidas guardadas", "Saves"),
                                        primaryLabel = t("Importar", "Import"),
                                        onPrimaryClick = {
                                            if (!hasAccess()) askAccess() else showSaveImportDialog = true
                                        },
                                        secondaryLabel = t("Exportar", "Export"),
                                        onSecondaryClick = {
                                            if (!hasAccess()) askAccess() else exportSaves()
                                        },
                                        index = 0,
                                        count = 4
                                    )
                                }
                                item {
                                    ActionItemCard(
                                        title = t("Traducción / Paquete (.cpk)", "Translation / CPK mod"),
                                        primaryLabel = t("Importar CPK", "Import CPK"),
                                        onPrimaryClick = {
                                            if (!hasAccess()) askAccess()
                                            else pickCpkLauncher.launch(openDocIntent("*/*"))
                                        },
                                        index = 1,
                                        count = 4
                                    )
                                }
                                item {
                                    ActionItemCard(
                                        title = t("Driver de GPU", "GPU driver"),
                                        subtitle = driverSubtitle,
                                        primaryLabel = t("Importar", "Import"),
                                        onPrimaryClick = { pickDriverLauncher.launch(openDocIntent("*/*")) },
                                        secondaryLabel = t("Quitar", "Remove"),
                                        secondaryEnabled = hasCustomDriver,
                                        onSecondaryClick = { removeDriver() },
                                        index = 2,
                                        count = 4
                                    )
                                }
                                item {
                                    ActionItemCard(
                                        title = t("Registros de depuración", "Debug logs"),
                                        primaryLabel = t("Exportar registros", "Export logs"),
                                        primaryTonal = false,
                                        onPrimaryClick = { exportLogs() },
                                        index = 3,
                                        count = 4
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Single-choice picker dialog for long option lists.
        activePickerKey?.let { key ->
            val def = optionMap[key]
            if (def != null) {
                SingleChoiceDialog(
                    title = t(def.es, def.en),
                    labels = def.labels(),
                    selectedIndex = picks[key] ?: def.defaultPick,
                    cancelLabel = t("Cancelar", "Cancel"),
                    onSelect = { idx ->
                        picks[key] = idx
                        save()
                    },
                    onDismiss = { activePickerKey = null }
                )
            }
        }

        // Save import source chooser dialog (stacked portrait actions).
        if (showSaveImportDialog) {
            AlertDialog(
                onDismissRequest = { showSaveImportDialog = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(28.dp),
                title = { Text(t("Importar partidas", "Import saves")) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = t(
                                "Elige un archivo ZIP o una carpeta con partidas de Persona 5 Royal (las carpetas DATA01, " +
                                    "DATA02... y SYSTEM, como las exporta JKSV o Checkpoint, o el ZIP que exporta este botón). " +
                                    "Antes se guarda una copia de tus partidas actuales.",
                                "Pick a ZIP file or a folder with Persona 5 Royal saves (the DATA01, DATA02... and SYSTEM folders, " +
                                    "as JKSV or Checkpoint export them, or the ZIP the Export button makes). Your current saves " +
                                    "are copied aside first."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        ExpressivePrimaryButton(
                            text = t("Archivo ZIP", "ZIP file"),
                            onClick = {
                                showSaveImportDialog = false
                                val i = openDocIntent("*/*").apply {
                                    putExtra(
                                        Intent.EXTRA_MIME_TYPES,
                                        arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                                    )
                                }
                                pickZipLauncher.launch(i)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        FilledTonalButton(
                            onClick = {
                                showSaveImportDialog = false
                                pickFolderLauncher.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE))
                            },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(t("Carpeta", "Folder"))
                        }
                        OutlinedButton(
                            onClick = { showSaveImportDialog = false },
                            shapes = ButtonDefaults.shapes(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(t("Cancelar", "Cancel"))
                        }
                    }
                },
                confirmButton = {}
            )
        }

        // Standard MD3E alert message dialog.
        activeMessage?.let { msg ->
            AlertDialog(
                onDismissRequest = { activeMessage = null },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(28.dp),
                title = { Text(msg.title) },
                text = { Text(msg.message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                confirmButton = {
                    FilledTonalButton(
                        onClick = { activeMessage = null },
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Text("OK")
                    }
                }
            )
        }

        busyMessage?.let { BusyDialog(it) }
    }

    @Composable
    private fun OptionCardItem(key: String, index: Int, count: Int) {
        val def = optionMap[key] ?: return
        val pick = picks[key] ?: def.defaultPick

        when {
            def.isSwitch -> SwitchSettingCard(
                title = t(def.es, def.en),
                checked = def.isOn(pick),
                index = index,
                count = count,
                onCheckedChange = { checked ->
                    picks[key] = def.pickFor(checked)
                    save()
                }
            )
            def.values.size <= 4 -> ConnectedChoiceCard(
                title = t(def.es, def.en),
                labels = def.labels(),
                selectedIndex = pick,
                index = index,
                count = count,
                onSelect = { selected ->
                    picks[key] = selected
                    save()
                }
            )
            else -> PickerSettingCard(
                title = t(def.es, def.en),
                currentLabel = def.labelAt(pick),
                index = index,
                count = count,
                onClick = { activePickerKey = key }
            )
        }
    }

    private fun onPlayClick() {
        if (!hasAccess()) {
            askAccess()
            return
        }
        if (gameUri() != null) {
            when {
                !gameReadable() -> pickGameLauncher.launch(openDocIntent("*/*"))
                !hasKeys() -> pickKeysLauncher.launch(openDocIntent("*/*", multiple = true))
                !prepared() -> prepare()
                openGameForRuntime() -> {
                    save()
                    startActivity(Intent(this, NativeActivity::class.java))
                }
                else -> tell(t("No se pudo abrir el juego", "The game could not be opened"), gameName())
            }
            return
        }
        if (!hasData()) {
            pickGameLauncher.launch(openDocIntent("*/*"))
            return
        }
        if (wrongBuild() != null) {
            refresh()
            return
        }
        save()
        startActivity(Intent(this, NativeActivity::class.java))
    }

    private fun refresh() {
        load()
        for (o in optionDefs) {
            var v = config[o.key]
            if (o.key == "RESOLUTION" && v == null) {
                val hh = config["NX_HANDHELD"]
                v = if (hh == "0") "1080p" else {
                    val r = config["resolution"]
                    when {
                        r != null && r.contains("360") -> "360p"
                        r != null && r.contains("480") -> "480p"
                        else -> "720p"
                    }
                }
            }
            val idx = if (v != null) o.values.indexOf(v) else -1
            if (idx >= 0) picks[o.key] = idx
        }

        val gn = gameName()
        gameSubtitle = if (gameUri() != null && gn.isNotEmpty()) gn else t("Sin seleccionar", "Not selected")
        keysSubtitle = if (hasKeys()) t("Instalado", "Installed") else t("Falta", "Missing")
        showDriver()

        var ready = false
        when {
            !hasAccess() -> {
                statusMessage = t(
                    "Hace falta el permiso de acceso a todos los archivos para leer los datos del juego.",
                    "All-files access is needed to read the game data."
                )
                playLabel = t("Dar permiso", "Grant access")
            }
            gameUri() != null && !gameReadable() -> {
                statusMessage = Lang.f(
                    "Ya no se puede leer el archivo del juego (%s): vuelve a elegirlo.",
                    "The game file can no longer be read (%s): choose it again.",
                    gameName()
                )
                playLabel = t("Elegir el juego", "Choose the game")
            }
            gameUri() != null && !hasKeys() -> {
                statusMessage = t("Falta tu archivo prod.keys.", "Your prod.keys file is missing.")
                playLabel = t("Elegir prod.keys", "Choose prod.keys")
            }
            gameUri() != null && !prepared() -> {
                statusMessage = Lang.f(
                    "Juego: %s. Falta prepararlo: solo una vez, unos minutos.",
                    "Game: %s. It needs preparing: once, a few minutes.",
                    gameName()
                )
                playLabel = t("Preparar el juego", "Prepare the game")
            }
            gameUri() != null -> {
                statusMessage = Lang.f("Juego listo: %s", "Game ready: %s", gameName())
                playLabel = t("Jugar", "Play")
                ready = true
            }
            !hasData() -> {
                statusMessage = t(
                    "Elige el archivo de tu juego (.nsp o .xci de Persona 5 Royal 1.0.0) y tu prod.keys.",
                    "Choose your game file (a Persona 5 Royal 1.0.0 .nsp or .xci) and your prod.keys."
                )
                playLabel = t("Elegir el juego", "Choose the game")
            }
            wrongBuild() != null -> {
                statusMessage = Lang.f(
                    "Almacenamiento interno/%s/exefs/main no es Persona 5 Royal 1.0.0 (build %s). Copia el exefs del juego base, sin la actualización.",
                    "Internal storage/%s/exefs/main is not Persona 5 Royal 1.0.0 (build %s). Copy the exefs of the base game, without the update.",
                    DATA,
                    wrongBuild()
                )
                playLabel = t("Volver a buscar", "Look again")
            }
            else -> {
                statusMessage = Lang.f("Datos listos: %s", "Data ready: %s", dataDir().path)
                playLabel = t("Jugar", "Play")
                ready = true
            }
        }
        isReady = ready
    }

    private fun tell(title: String, message: String) {
        if (!isFinishing && !isDestroyed) activeMessage = DialogMessage(title, message)
    }

    private fun onGamePicked(uri: Uri) {
        val name = displayName(uri)
        val lower = name.lowercase(Locale.ROOT)
        if (!lower.endsWith(".nsp") && !lower.endsWith(".xci")) {
            tell(
                t("Archivo no válido", "Not a game file"),
                t(
                    "Elige el archivo .nsp o .xci del juego base (no el de la actualización).",
                    "Choose the base game's .nsp or .xci file (not the update's)."
                )
            )
            return
        }
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        prefs().edit().putString("uri", uri.toString()).putString("name", name).apply()
    }

    private fun onKeysPicked(data: Intent) {
        val uris = mutableListOf<Uri>()
        val clip = data.clipData
        if (clip != null) {
            for (k in 0 until clip.itemCount) uris.add(clip.getItemAt(k).uri)
        } else {
            data.data?.let { uris.add(it) }
        }
        var prod = false
        for (uri in uris) {
            val name = displayName(uri).lowercase(Locale.ROOT)
            val target = if (name.contains("title")) "title.keys" else "prod.keys"
            try {
                contentResolver.openInputStream(uri)?.use { inp ->
                    val buf = ByteArray(1 shl 20)
                    var n = 0
                    while (n < buf.size) {
                        val r = inp.read(buf, n, buf.size - n)
                        if (r <= 0) break
                        n += r
                    }
                    val text = String(buf, 0, n, Charsets.UTF_8)
                    if (target == "prod.keys" && !text.contains("header_key") && !text.contains("master_key_00")) {
                        return@use
                    }
                    val f = keysFile(this, target)
                    f.parentFile?.mkdirs()
                    FileOutputStream(f).use { it.write(buf, 0, n) }
                    if (target == "prod.keys") prod = true
                }
            } catch (_: Exception) {
            }
        }
        if (!prod && !hasKeys()) {
            tell(
                t("Claves no válidas", "Not a keys file"),
                t(
                    "Ese archivo no tiene las claves (header_key). Elige el prod.keys de tu consola.",
                    "That file has no keys (header_key). Choose your console's prod.keys."
                )
            )
        }
    }

    private fun prepare() {
        val i = Intent(this, ImportActivity::class.java).apply {
            putExtra(ImportActivity.EXTRA_URI, gameUri())
            putExtra(ImportActivity.EXTRA_NAME, gameName())
        }
        prepareLauncher.launch(i)
    }

    private fun openGameForRuntime(): Boolean = try {
        val uri = gameUri() ?: return false
        val pfd = contentResolver.openFileDescriptor(Uri.parse(uri), "r") ?: return false
        Os.setenv("NX_GAME_FD", pfd.detachFd().toString(), true)
        Os.setenv("NX_GAME_NAME", gameName(), true)
        Os.setenv("NX_KEYS", keysFile(this, "prod.keys").path, true)
        val tk = keysFile(this, "title.keys")
        if (tk.exists()) Os.setenv("NX_TITLE_KEYS", tk.path, true)
        true
    } catch (_: Exception) {
        false
    }

    private fun onIconPicked(uri: Uri) {
        try {
            val src = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: throw IllegalArgumentException("not a picture")
            val side = minOf(src.width, src.height)
            val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val icon = Bitmap.createScaledBitmap(square, 432, 432, true)
            val sm = getSystemService(ShortcutManager::class.java)
            if (sm == null || !sm.isRequestPinShortcutSupported) {
                tell(
                    t("Icono", "Icon"),
                    t("Tu pantalla de inicio no admite accesos directos.", "Your home screen does not support shortcuts.")
                )
                return
            }
            val launch = Intent(this, Launcher::class.java).setAction(Intent.ACTION_MAIN)
            val info = ShortcutInfo.Builder(this, "picture_${System.currentTimeMillis()}")
                .setShortLabel("P5R")
                .setLongLabel("Persona 5 Royal")
                .setIcon(Icon.createWithAdaptiveBitmap(icon))
                .setIntent(launch)
                .build()
            sm.requestPinShortcut(info, null)
            tell(
                t("Icono", "Icon"),
                t(
                    "Acepta el aviso para poner el acceso directo con tu imagen en la pantalla de inicio. " +
                        "El icono del cajón de apps no cambia: Android no deja que una app cambie el suyo.",
                    "Accept the prompt to put the shortcut with your picture on the home screen. The icon in the app " +
                        "drawer stays: Android does not let an app change its own."
                )
            )
        } catch (_: Exception) {
            tell(t("Icono", "Icon"), t("No se pudo usar esa imagen.", "That picture could not be used."))
        }
    }

    private fun askAccess() {
        if (Build.VERSION.SDK_INT < 30) {
            requestPermissions(
                arrayOf(
                    android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ),
                100
            )
            return
        }
        try {
            startActivity(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
            )
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    }

    private fun load() {
        config.clear()
        config.putAll(readConfig(File(dataDir(), "config.txt")))
    }

    private fun save() {
        if (!hasAccess()) return
        dataDir().mkdirs()
        if (!dataDir().isDirectory) return
        load()
        for (o in optionDefs) {
            val pick = picks[o.key] ?: o.defaultPick
            config[o.key] = o.values[pick]
        }
        when (config["RESOLUTION"]) {
            "360p" -> {
                config["NX_HANDHELD"] = "1"; config["resolution"] = "360p"
                config["NX_RENDER_RES"] = "360p"; config["NX_RES"] = "360p"
            }
            "480p" -> {
                config["NX_HANDHELD"] = "1"; config["resolution"] = "480p"
                config["NX_RENDER_RES"] = "480p"; config["NX_RES"] = "480p"
            }
            "1080p" -> {
                config["NX_HANDHELD"] = "0"; config["resolution"] = "1080p"
                config["NX_RENDER_RES"] = "1080p"; config["NX_RES"] = "1080p"
            }
            else -> {
                config["NX_HANDHELD"] = "1"; config["resolution"] = "720p"
                config["NX_RENDER_RES"] = "720p"; config["NX_RES"] = "720p"
            }
        }
        listOf("RENDER_SCALE", "NX_ANISO_MAX", "NX_LOD_BIAS").forEach { config.remove(it) }
        when (config["GRAPHICS"]) {
            "low" -> config["NX_LOD_BIAS"] = "1"
            "medium" -> config["NX_LOD_BIAS"] = "0.5"
        }
        writeConfig(File(dataDir(), "config.txt"), config)
    }

    private fun driverDir(): File = File(filesDir, "gpu_driver").apply { if (!exists()) mkdirs() }

    private fun activeDriver(): String = try {
        BufferedReader(FileReader(File(driverDir(), "active.txt"))).use { it.readLine()?.trim() ?: "" }
    } catch (_: Exception) {
        ""
    }

    private fun showDriver() {
        val active = activeDriver()
        hasCustomDriver = active.isNotEmpty()
        driverSubtitle = if (hasCustomDriver) active else t("Del sistema", "System")
    }

    private fun removeDriver() {
        if (activeDriver().isEmpty()) return
        driverDir().listFiles()?.forEach { it.delete() }
        showDriver()
        Toast.makeText(this, t("Driver del sistema activado", "System driver restored"), Toast.LENGTH_LONG).show()
    }

    private fun copyStream(inp: InputStream, dest: File) {
        FileOutputStream(dest).use { out ->
            val buf = ByteArray(65536)
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
        }
    }

    private fun importDriver(uri: Uri) {
        busyMessage = t("Importando driver...", "Importing driver...")
        Thread {
            try {
                val picked = displayName(uri)
                val dir = driverDir()
                dir.listFiles()?.forEach { it.delete() }
                val libName: String? = if (picked.lowercase(Locale.ROOT).endsWith(".zip")) {
                    var soEntry: String? = null
                    var wanted: String? = null
                    ZipInputStream(contentResolver.openInputStream(uri) ?: throw IOException("Cannot open file")).use { zin ->
                        while (true) {
                            val e = zin.nextEntry ?: break
                            if (e.isDirectory) continue
                            val base = File(e.name).name
                            if (base == "meta.json") {
                                val bo = ByteArrayOutputStream()
                                val buf = ByteArray(8192)
                                while (true) {
                                    val n = zin.read(buf)
                                    if (n <= 0) break
                                    bo.write(buf, 0, n)
                                }
                                val m = Pattern.compile("\"libraryName\"\\s*:\\s*\"([^\"]+)\"")
                                    .matcher(bo.toString("UTF-8"))
                                if (m.find()) wanted = m.group(1)
                            } else if (base.endsWith(".so")) {
                                copyStream(zin, File(dir, base))
                                if (soEntry == null) soEntry = base
                            }
                        }
                    }
                    if (wanted != null && File(dir, wanted).exists()) wanted else soEntry
                } else {
                    val name = if (picked.endsWith(".so")) picked else "$picked.so"
                    val inp = contentResolver.openInputStream(uri) ?: throw IOException("Cannot open selected file")
                    inp.use { copyStream(it, File(dir, name)) }
                    name
                }
                if (libName == null) throw IOException(t("No hay ningún .so dentro", "No .so file inside"))
                FileWriter(File(dir, "active.txt")).use { it.write("$libName\n") }
                runOnUiThread {
                    busyMessage = null
                    showDriver()
                    tell(
                        t("Driver importado", "Driver imported"),
                        Lang.f(
                            "%s\n\nCierra el juego por completo y ábrelo otra vez. Para volver al driver del sistema pulsa Quitar.",
                            "%s\n\nClose the game completely and start it again. To go back to the system driver press Remove.",
                            libName
                        )
                    )
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busyMessage = null
                    tell(t("No se pudo importar el driver", "Driver import failed"), e.message.toString())
                }
            }
        }.start()
    }

    private fun importCpk(uri: Uri) {
        busyMessage = t("Importando CPK...", "Importing CPK...")
        Thread {
            try {
                val cpkDir = File(dataDir(), "mods/translation/romfs/CPK")
                if (!cpkDir.exists()) cpkDir.mkdirs()
                val dest = File(cpkDir, "PATCH1.CPK")
                val inp = contentResolver.openInputStream(uri) ?: throw IOException("Cannot open selected file")
                inp.use { copyStream(it, dest) }
                runOnUiThread {
                    busyMessage = null
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            t(
                                "Traducción instalada en mods/translation/ (PATCH1.CPK)",
                                "Translation installed to mods/translation/ (as PATCH1.CPK)"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busyMessage = null
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            Lang.f("Error al importar CPK: %s", "Error importing CPK: %s", e.message.toString()),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }.start()
    }

    private fun importSaves(uri: Uri, isZip: Boolean) {
        busyMessage = t("Importando partidas...", "Importing saves...")
        Thread {
            try {
                val r = if (isZip) SaveFiles.importZip(contentResolver, uri)
                else SaveFiles.importTree(contentResolver, uri)
                runOnUiThread {
                    busyMessage = null
                    if (r == null) {
                        tell(
                            t("No hay partidas", "No saves found"),
                            t(
                                "Ahí no encontré partidas de Persona 5 Royal: busca las carpetas DATA01, DATA02... o SYSTEM.",
                                "No Persona 5 Royal saves there: look for the DATA01, DATA02... or SYSTEM folders."
                            )
                        )
                    } else {
                        val slots = if (r.slots.isEmpty()) t("solo ajustes del sistema", "system settings only")
                        else Lang.f("ranuras %s", "slots %s", r.slots.joinToString(", "))
                        val kept = if (r.backup == null) "" else Lang.f(
                            "\n\nTus partidas anteriores quedaron en user/%s.",
                            "\n\nYour previous saves are in user/%s.",
                            r.backup
                        )
                        tell(
                            t("Partidas importadas", "Saves imported"),
                            Lang.f(
                                "%d archivos (%s). Ábrelas desde Cargar partida.",
                                "%d files (%s). Open them from Load Game.",
                                r.files,
                                slots
                            ) + kept
                        )
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busyMessage = null
                    tell(t("No se pudo importar", "Import failed"), e.message.toString())
                }
            }
        }.start()
    }

    private fun exportSaves() {
        busyMessage = t("Exportando partidas...", "Exporting saves...")
        Thread {
            try {
                val out = SaveFiles.export()
                if (out != null) MediaScannerConnection.scanFile(this, arrayOf(out.path), null, null)
                runOnUiThread {
                    busyMessage = null
                    if (out == null) {
                        tell(t("No hay partidas", "No saves"), t("Todavía no hay partidas guardadas.", "There are no saves yet."))
                    } else {
                        tell(
                            t("Partidas exportadas", "Saves exported"),
                            Lang.f(
                                "Guardadas en Descargas/%s. Se importan tal cual con el botón Importar.",
                                "Saved to Download/%s. The Import button takes it back as is.",
                                out.name
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busyMessage = null
                    tell(t("No se pudo exportar", "Export failed"), e.message.toString())
                }
            }
        }.start()
    }

    private fun exportLogs() {
        busyMessage = t("Exportando registros...", "Exporting logs...")
        Thread {
            try {
                val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dl.exists()) dl.mkdirs()
                val out = File(dl, "p5r-log.txt")
                val sb = StringBuilder()
                sb.append("=== Persona 5 Royal Recomp Log Export ===\n")
                sb.append("Device: ${Build.MANUFACTURER} ${Build.MODEL}\n")
                sb.append("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
                sb.append("Date: ${Date()}\n\n")

                try {
                    val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "500"))
                    BufferedReader(InputStreamReader(p.inputStream)).use { br ->
                        while (true) {
                            val line = br.readLine() ?: break
                            sb.append(line).append('\n')
                        }
                    }
                } catch (e: Exception) {
                    sb.append("logcat capture error: ${e.message}\n")
                }

                for (name in listOf("nx.log", "nx.log.prev")) {
                    val logFile = File(dataDir(), name)
                    if (logFile.exists()) {
                        sb.append("\n=== $name ===\n")
                        BufferedReader(FileReader(logFile)).use { br ->
                            while (true) {
                                val line = br.readLine() ?: break
                                sb.append(line).append('\n')
                            }
                        }
                    }
                }

                FileWriter(out).use { it.write(sb.toString()) }
                runOnUiThread {
                    busyMessage = null
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            t("Registros exportados a Download/p5r-log.txt", "Logs exported to Download/p5r-log.txt"),
                            Toast.LENGTH_SHORT
                        ).show()
                        val logUri = Uri.parse("content://$packageName.logprovider${out.absolutePath}")
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, logUri)
                            putExtra(Intent.EXTRA_SUBJECT, "Persona 5 Royal Debug Log")
                            clipData = ClipData.newRawUri("Log", logUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(share, t("Compartir archivo de registros", "Share log file")))
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busyMessage = null
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            Lang.f("Error al exportar registros: %s", "Error exporting logs: %s", e.message.toString()),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }.start()
    }
}
