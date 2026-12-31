package com.nunay.jrscan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nunay.jrscan.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JRScanTheme { App() } }
    }
}

@Composable
fun App() {
    val c = LocalContext.current
    val scope = rememberCoroutineScope()
    var pages by remember { mutableStateOf(loadPages(c)) }
    var docs by remember { mutableStateOf(loadDocs(c)) }
    var tray by remember { mutableStateOf(pages.isNotEmpty()) }
    var busy by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf<TextFieldValue?>(null) }
    var camera by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Doc?>(null) }
    var toRename by remember { mutableStateOf<Doc?>(null) }
    var newName by remember { mutableStateOf(TextFieldValue("")) }
    var clearDocs by remember { mutableStateOf(false) }
    var newVersion by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(1) }
    var saved by remember { mutableStateOf<Saved?>(null) }
    var savedName by remember { mutableStateOf("") }
    var changing by remember { mutableStateOf(false) }
    var clear by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<File?>(null) }
    var version by remember { mutableStateOf(0) }

    fun toast(s: String) = Toast.makeText(c, s, Toast.LENGTH_LONG).show()
    fun update(p: List<File>) { pages = p; savePages(c, p) }

    fun suggestName() {
        val t = "JRScan_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        name = TextFieldValue(t, TextRange(0, t.length))
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) camera = true else toast("Activa el permiso de cámara en los ajustes del celular")
    }
    fun openCamera() {
        if (c.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera = true
        else cameraPermission.launch(Manifest.permission.CAMERA)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val added = mutableListOf<File>()
            uris.forEachIndexed { i, u ->
                busy = "Importando ${i + 1} de ${uris.size}"
                withContext(Dispatchers.IO) { importImage(c, u) }?.let { added.add(it) }
            }
            update(pages + added)
            busy = null
            tray = pages.isNotEmpty()
            if (added.size < uris.size) toast("No se pudieron leer ${uris.size - added.size} imágenes")
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { docs = loadDocs(c); suggestName() } else toast("Sin ese permiso no se puede guardar el PDF")
    }
    fun askName() {
        if (Build.VERSION.SDK_INT < 29 && c.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else suggestName()
    }

    LaunchedEffect(Unit) { newVersion = withContext(Dispatchers.IO) { hasUpdate(c) } }

    fun createPdf(title: String) {
        busy = "Creando PDF"
        scope.launch {
            val list = pages
            val old = saved
            val result = withContext(Dispatchers.IO) { savePdf(c, list, title, quality, old) { busy = "Creando PDF: $it de ${list.size}" } }
            busy = null
            if (result != null) { saved = result; savedName = title; docs = loadDocs(c) }
            else toast(if (old == null) "No se pudo crear el PDF. Tus páginas siguen aquí." else "No se pudo cambiar la calidad")
        }
    }

    val open = editing
    if (open != null) {
        Editor(open, { filter -> pages.forEach { writeEdit(it, readEdit(it).copy(filter = filter)) } }) { editing = null; version++ }
        return
    }

    if (camera) {
        CameraScreen(pages, { update(pages + it) }) { camera = false; tray = pages.isNotEmpty() }
        return
    }

    BackHandler(tray) { tray = false }

    Box(Modifier.fillMaxSize().background(Fondo).padding(horizontal = 20.dp)) {
        if (tray) Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
            Text("Toca una página para editarla", fontSize = 13.sp, color = Color.Gray)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${pages.size} páginas", Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                SoftText({ tray = false }) { Text("Inicio") }
                SoftText({ clear = true }) { Text("Vaciar") }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(pages, key = { _, f -> f.name }) { i, f ->
                    val thumb by produceState<android.graphics.Bitmap?>(null, f, version) {
                        value = withContext(Dispatchers.IO) { runCatching { thumbnail(f) }.getOrNull() }
                    }
                    fun move(to: Int) = update(pages.toMutableList().apply { add(to, removeAt(i)) })
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(8.dp)) {
                        Box(Modifier.fillMaxWidth().height(180.dp).clickable { editing = f }, Alignment.Center) {
                            thumb?.let { Image(it.asImageBitmap(), "Página ${i + 1}", Modifier.fillMaxSize()) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", Modifier.weight(1f).padding(start = 6.dp), fontWeight = FontWeight.Bold)
                            IconButton({ move(i - 1) }, Modifier.size(36.dp), enabled = i > 0) { Text("◀") }
                            IconButton({ move(i + 1) }, Modifier.size(36.dp), enabled = i < pages.lastIndex) { Text("▶") }
                            IconButton({ update(pages - f); if (pages.isEmpty()) tray = false }, Modifier.size(36.dp)) {
                                Image(painterResource(R.drawable.ic_delete), "Quitar página", Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SoftOutline({ openCamera() }, Modifier.weight(1f).height(52.dp)) { Text("Escanear") }
                SoftOutline({ picker.launch("image/*") }, Modifier.weight(1f).height(52.dp)) { Text("Importar") }
            }
            Button({ askName() }, Modifier.padding(top = 8.dp).fillMaxWidth().height(52.dp)) { Text("Crear PDF") }
        } else LazyColumn(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (docs.isEmpty()) Arrangement.Center else Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 24.dp)
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.logo_jrscan), "JR Scan", Modifier.size(96.dp, 70.dp))
                    if (docs.isEmpty()) {
                        Mascot(Modifier.padding(top = 24.dp).size(170.dp))
                        Text("Aún no tienes PDFs.\nEscanea o importa fotos y armamos el primero.", textAlign = TextAlign.Center)
                    }
                    Button({ openCamera() }, Modifier.padding(top = 20.dp).width(248.dp).height(52.dp)) {
                        Image(painterResource(R.drawable.ic_scan), null, Modifier.size(20.dp))
                        Text("  Escanear")
                    }
                    SoftOutline({ picker.launch("image/*") }, Modifier.padding(top = 10.dp).width(248.dp).height(52.dp)) {
                        Text("Importar imágenes")
                    }
                    if (pages.isNotEmpty()) SoftText({ tray = true }) { Text("Continuar lote (${pages.size} páginas)") }
                }
            }
            if (docs.isNotEmpty()) item {
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Escaneos recientes", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    SoftText({ clearDocs = true }) { Text("Limpiar historial") }
                }
            }
            items(docs, key = { it.uri.toString() }) { d ->
                fun send(action: String) = try {
                    val i = Intent(action).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (action == Intent.ACTION_VIEW) c.startActivity(i.setDataAndType(d.uri, "application/pdf"))
                    else c.startActivity(Intent.createChooser(i.setType("application/pdf").putExtra(Intent.EXTRA_STREAM, d.uri), "Compartir PDF"))
                } catch (_: Exception) { toast("No hay una app para abrir PDF") }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White)
                        .clickable { send(Intent.ACTION_VIEW) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(R.drawable.ic_pdf), null, Modifier.size(32.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(d.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                        Text(d.date, fontSize = 12.sp, color = Color.Gray)
                    }
                    IconButton({ send(Intent.ACTION_SEND) }) { Image(painterResource(R.drawable.ic_share), "Compartir", Modifier.size(22.dp)) }
                    Box {
                        var menu by remember { mutableStateOf(false) }
                        IconButton({ menu = true }) { Text("⋮", fontSize = 22.sp) }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text("Renombrar") }, {
                                menu = false
                                val t = d.name.removeSuffix(".pdf")
                                newName = TextFieldValue(t, TextRange(0, t.length))
                                toRename = d
                            })
                            DropdownMenuItem({ Text("Eliminar") }, { menu = false; toDelete = d })
                        }
                    }
                }
            }
        }
    }

    fun clean(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
    name?.let { n ->
        NameDialog("Nombre del PDF", n, { name = it }, { name = null }, { QualityPicker(quality) { quality = it } }) {
            val title = clean(n.text).ifEmpty { "JRScan" }
            name = null
            createPdf(title)
        }
    }
    saved?.let { s ->
        if (busy == null && !changing) AlertDialog(
            onDismissRequest = {},
            title = { Text("PDF creado · " + sizeText(s.bytes)) },
            text = { Text("Revísalo antes de tocar Listo. Guardado en Documents/JRScan.") },
            confirmButton = {
                Button({ saved = null; update(emptyList()); tray = false }) { Text("Listo") }
            },
            dismissButton = {
                Row {
                    SoftText({
                        try {
                            c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(s.uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        } catch (_: Exception) { toast("No hay una app para abrir PDF") }
                    }) { Text("Ver") }
                    SoftText({ changing = true }) { Text("Cambiar calidad") }
                }
            }
        )
        if (changing) AlertDialog(
            onDismissRequest = { changing = false },
            title = { Text("Cambiar calidad") },
            text = { QualityPicker(quality) { quality = it } },
            confirmButton = { Button({ changing = false; createPdf(savedName) }) { Text("Aplicar") } },
            dismissButton = { SoftText({ changing = false }) { Text("Cancelar") } }
        )
    }
    toRename?.let { d ->
        NameDialog("Cambiar nombre", newName, { newName = it }, { toRename = null }) {
            val title = clean(newName.text)
            toRename = null
            if (title.isNotEmpty() && title != d.name.removeSuffix(".pdf")) {
                if (renameDoc(c, d, title)) docs = loadDocs(c) else toast("No se pudo cambiar el nombre")
            }
        }
    }
    if (clearDocs) Confirm("¿Limpiar historial?", { clearDocs = false }, "Tus PDF seguirán guardados en Documents/JRScan.", "Sí, limpiar") {
        clearHistory(c, docs); docs = loadDocs(c)
    }
    if (newVersion) AlertDialog(
        onDismissRequest = { newVersion = false },
        title = { Text("¡Hay una nueva versión de JR Scan!") },
        text = { Text("Se descargará en tu navegador. Instálala encima para conservar tus archivos.") },
        confirmButton = {
            Button({
                newVersion = false
                try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(APK_URL))) }
                catch (_: Exception) { toast("No se pudo abrir el navegador") }
            }) { Text("Actualizar") }
        },
        dismissButton = { SoftText({ newVersion = false }) { Text("Más tarde") } }
    )
    toDelete?.let { d ->
        Confirm("¿Eliminar ${d.name}?", { toDelete = null }) { deleteDoc(c, d); docs = loadDocs(c) }
    }
    if (clear) Confirm("¿Quitar todas las páginas?", { clear = false }) { update(emptyList()); tray = false }
    busy?.let { AlertDialog(onDismissRequest = {}, confirmButton = {}, title = { Text(it) }, text = {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(Modifier.size(110.dp))
            LinearProgressIndicator(Modifier.padding(top = 12.dp))
        }
    }) }
}

@Composable
fun Confirm(title: String, close: () -> Unit, detail: String? = null, ok: String = "Sí, quitar", yes: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(title) },
    text = detail?.let { { Text(it) } },
    confirmButton = { SoftText({ yes(); close() }) { Text(ok) } },
    dismissButton = { SoftText(close) { Text("Cancelar") } }
)

/* Ventana para escribir un nombre, con el texto seleccionado y una X para borrarlo. */
@Composable
fun NameDialog(title: String, value: TextFieldValue, change: (TextFieldValue) -> Unit, close: () -> Unit, extra: @Composable () -> Unit = {}, save: () -> Unit) = AlertDialog(
    onDismissRequest = close,
    title = { Text(title) },
    text = {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Column {
        OutlinedTextField(
            value, change, Modifier.focusRequester(focus), singleLine = true,
            trailingIcon = {
                if (value.text.isNotEmpty()) IconButton({ change(TextFieldValue("")) }) {
                    Icon(painterResource(R.drawable.ic_close), "Borrar nombre", Modifier.size(18.dp), tint = Ink)
                }
            }
        )
        extra()
        }
    },
    confirmButton = { Button(save) { Text("Guardar") } },
    dismissButton = { SoftText(close) { Text("Cancelar") } }
)

fun sizeText(bytes: Long): String =
    if (bytes < 1_000_000) "${maxOf(bytes / 1000, 1)} KB" else String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityPicker(selected: Int, pick: (Int) -> Unit) = Column(Modifier.padding(top = 12.dp)) {
    Text("Calidad", fontWeight = FontWeight.SemiBold)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Ligera", "Media", "Alta").forEachIndexed { i, t -> FilterChip(selected == i, { pick(i) }, { Text(t) }) }
    }
    Text(listOf("Para enviar por WhatsApp o correo", "Texto nítido y peso moderado", "Máximo detalle, archivo pesado")[selected], fontSize = 12.sp, color = Color.Gray)
}

/* Mascota: flota, parpadea, escanea y salta al tocarla. */
@Composable
fun Mascot(modifier: Modifier) {
    val loop = rememberInfiniteTransition(label = "mascota")
    val float by loop.animateFloat(-2.5f, 2.5f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "flotar")
    val scan by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "luz")
    val blink by loop.animateFloat(1f, 1f, infiniteRepeatable(keyframes {
        durationMillis = 3500
        1f at 3200
        0.1f at 3320
        1f at 3440
    }), label = "parpadeo")
    val jump = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var happy by remember { mutableStateOf(false) }

    Canvas(modifier.pointerInput(Unit) {
        detectTapGestures {
            scope.launch {
                happy = true
                jump.animateTo(-12f, tween(170))
                jump.animateTo(0f, spring(dampingRatio = Spring.DampingRatioHighBouncy))
                happy = false
            }
        }
    }) {
        val u = size.width / 100
        val dy = float + jump.value
        fun o(x: Float, y: Float) = Offset(x * u, (y + dy) * u)
        drawCircle(Lavender, 46 * u, Offset(50 * u, 52 * u))
        rotate(-18f, o(16f, 46f)) {
            drawRoundRect(Color(0xFFA978FA), o(16f, 32f), Size(68 * u, 13 * u), CornerRadius(7 * u))
        }
        drawRoundRect(Accent, o(21f, 45f), Size(58 * u, 8 * u), CornerRadius(3 * u))
        drawRoundRect(Color.White.copy(alpha = 0.85f), o(22f + scan * 44f, 45f), Size(12 * u, 5 * u), CornerRadius(3 * u))
        drawRoundRect(Purple, o(14f, 50f), Size(72 * u, 34 * u), CornerRadius(12 * u))
        for (x in listOf(36f, 64f)) {
            drawOval(Color.White, o(x - 8f, 64f - 8f * blink), Size(16 * u, 16 * u * blink))
            if (blink > 0.5f) {
                drawCircle(Ink, 4 * u, o(x, 65f))
                drawCircle(Color.White, 1.5f * u, o(x + 1.5f, 63.5f))
            }
        }
        if (happy) drawArc(Color.White, 0f, 180f, true, o(41f, 68f), Size(18 * u, 14 * u))
        else drawArc(Color.White, 20f, 140f, false, o(43f, 68f), Size(14 * u, 9 * u), style = Stroke(2.2f * u, cap = StrokeCap.Round))
    }
}
