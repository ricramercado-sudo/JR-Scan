package com.nunay.jrscan

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.nunay.jrscan.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class ScannedPdf(val name: String, val uri: Uri, val date: String)

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    GRAYSCALE("Grises"),
    BW("B/N Nítido"),
    ENHANCE("Realzar")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JRScanTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    JRScanApp()
                }
            }
        }
    }
}

@Composable
fun JRScanApp() {
    val context = LocalContext.current
    var pdfList by remember { mutableStateOf(loadSavedPdfs(context)) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }

    // Estado del editor propio (rápido, sin botón X sobre la imagen)
    var editingBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(ScanFilter.ORIGINAL) }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var fileNameInput by remember { mutableStateOf("") }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            tempCameraUri?.let { uri ->
                decodeBitmap(context, uri)?.let { bmp ->
                    editingBitmaps = listOf(bmp)
                    currentPageIndex = 0
                    selectedFilter = ScanFilter.ORIGINAL
                    rotationDegrees = 0f
                }
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val loaded = uris.mapNotNull { decodeBitmap(context, it) }
            if (loaded.isNotEmpty()) {
                editingBitmaps = loaded
                currentPageIndex = 0
                selectedFilter = ScanFilter.ORIGINAL
                rotationDegrees = 0f
            }
        }
    }

    if (editingBitmaps.isNotEmpty()) {
        val currentRaw = editingBitmaps[currentPageIndex]
        val previewBitmap = remember(currentRaw, selectedFilter, rotationDegrees) {
            applyFilterAndRotation(currentRaw, selectedFilter, rotationDegrees)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0C15))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Barra superior: botón X circular separado de la imagen
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { editingBitmaps = emptyList() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Cerrar",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "Página ${currentPageIndex + 1} de ${editingBitmaps.size}",
                    fontFamily = InterFont,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                IconButton(
                    onClick = { rotationDegrees = (rotationDegrees + 90f) % 360f },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_rotate),
                        contentDescription = "Rotar 90°",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Vista previa limpia (nada tapa las esquinas)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1A1625)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Vista previa",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Navegación entre páginas si hay varias
            if (editingBitmaps.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        enabled = currentPageIndex > 0,
                        onClick = { currentPageIndex-- }
                    ) { Text("Anterior", fontFamily = InterFont, color = Color.White) }
                    Spacer(Modifier.width(16.dp))
                    TextButton(
                        enabled = currentPageIndex < editingBitmaps.lastIndex,
                        onClick = { currentPageIndex++ }
                    ) { Text("Siguiente", fontFamily = InterFont, color = Color.White) }
                }
            }

            // Filtros instantáneos en dispositivo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScanFilter.values().forEach { filter ->
                    val selected = filter == selectedFilter
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) PurplePrimary else Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedFilter = filter }
                    ) {
                        Text(
                            text = filter.label,
                            fontFamily = InterFont,
                            fontSize = 12.sp,
                            color = Color.White,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Botón guardar -> abre diálogo para renombrar
            Button(
                onClick = {
                    val defaultName = "JRScan_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())}"
                    fileNameInput = defaultName
                    showRenameDialog = true
                },
                shape = RoundedCornerShape(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Guardar PDF", fontFamily = InterFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
    } else {
        // Pantalla principal estilo gradiente aurora + logo centrado
        val gradientBrush = Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.background,
                if (MaterialTheme.colorScheme.background == Color(0xFF0F0D15)) Color(0xFF151226) else IceBlueBg.copy(alpha = 0.55f)
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(gradientBrush)
                .padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(28.dp))
            // Encabezado minimalista centrado
            Text(
                text = "JR Scan",
                fontFamily = DisplayFont,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Text(
                text = "Escáner rápido • Sin anuncios",
                fontFamily = InterFont,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )

            // Zona protagonista con LOGO centrado y botones debajo
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_logo_scanner),
                    contentDescription = "JR Scan Logo",
                    modifier = Modifier.size(116.dp)
                )
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = {
                        val file = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        tempCameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_scan),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Escanear documento", fontFamily = InterFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(50.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Importar fotos de galería", fontFamily = InterFont, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Lista de escaneos recientes
            Text(
                text = "Escaneos recientes",
                fontFamily = InterFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 10.dp)
            )

            if (pdfList.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Aún no tienes PDFs guardados en Documents/JRScan.",
                        fontFamily = InterFont,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(pdfList, key = { it.uri.toString() }) { doc ->
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openPdf(context, doc.uri) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_pdf),
                                        contentDescription = null,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(doc.name, fontFamily = InterFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1)
                                    Text(doc.date, fontFamily = InterFont, fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f))
                                }
                                IconButton(onClick = { sharePdf(context, doc.uri) }) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_share),
                                        contentDescription = "Compartir",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    deletePdf(context, doc.uri)
                                    pdfList = loadSavedPdfs(context)
                                }) {
                                    Image(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = "Eliminar",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Nombre del archivo", fontFamily = InterFont, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = fileNameInput,
                    onValueChange = { fileNameInput = it },
                    singleLine = true,
                    label = { Text("Nombre (sin .pdf)") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    val cleanName = fileNameInput.trim().ifEmpty { "JRScan_${System.currentTimeMillis()}" }
                    val processed = editingBitmaps.map { applyFilterAndRotation(it, selectedFilter, rotationDegrees) }
                    val saved = saveBitmapsAsPdf(context, processed, "$cleanName.pdf")
                    if (saved != null) {
                        Toast.makeText(context, "Guardado en Documents/JRScan", Toast.LENGTH_SHORT).show()
                        pdfList = loadSavedPdfs(context)
                    }
                    editingBitmaps = emptyList()
                    showRenameDialog = false
                }) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val opts = BitmapFactory.Options().apply { inSampleSize = 1 }
            BitmapFactory.decodeStream(stream, null, opts)
        }
    } catch (_: Exception) { null }
}

fun applyFilterAndRotation(src: Bitmap, filter: ScanFilter, degrees: Float): Bitmap {
    val matrix = Matrix().apply { postRotate(degrees) }
    val rotated = if (degrees != 0f) Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true) else src
    if (filter == ScanFilter.ORIGINAL) return rotated

    val result = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(result)
    val paint = Paint()
    val cm = ColorMatrix()

    when (filter) {
        ScanFilter.GRAYSCALE -> cm.setSaturation(0f)
        ScanFilter.ENHANCE -> {
            cm.set(floatArrayOf(
                1.25f, 0f, 0f, 0f, -20f,
                0f, 1.25f, 0f, 0f, -20f,
                0f, 0f, 1.25f, 0f, -20f,
                0f, 0f, 0f, 1f, 0f
            ))
        }
        ScanFilter.BW -> {
            val gray = ColorMatrix().apply { setSaturation(0f) }
            val contrast = ColorMatrix(floatArrayOf(
                2.2f, 0f, 0f, 0f, -150f,
                0f, 2.2f, 0f, 0f, -150f,
                0f, 0f, 2.2f, 0f, -150f,
                0f, 0f, 0f, 1f, 0f
            ))
            cm.setConcat(contrast, gray)
        }
        else -> {}
    }

    paint.colorFilter = ColorMatrixColorFilter(cm)
    canvas.drawBitmap(rotated, 0f, 0f, paint)
    return result
}

fun saveBitmapsAsPdf(context: Context, bitmaps: List<Bitmap>, fileName: String): Uri? {
    val pdfDocument = PdfDocument()
    bitmaps.forEachIndexed { index, bmp ->
        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, index + 1).create()
        val page = pdfDocument.startPage(pageInfo)
        page.canvas.drawBitmap(bmp, 0f, 0f, null)
        pdfDocument.finishPage(page)
    }

    return try {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/JRScan")
            }
            val destUri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values) ?: return null
            context.contentResolver.openOutputStream(destUri)?.use { out -> pdfDocument.writeTo(out) }
            destUri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "JRScan")
            if (!dir.exists()) dir.mkdirs()
            val destFile = File(dir, fileName)
            destFile.outputStream().use { out -> pdfDocument.writeTo(out) }
            Uri.fromFile(destFile)
        }
        pdfDocument.close()
        uri
    } catch (_: Exception) {
        pdfDocument.close()
        null
    }
}

fun loadSavedPdfs(context: Context): List<ScannedPdf> {
    val list = mutableListOf<ScannedPdf>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val collection = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.MIME_TYPE} = ?"
        val selectionArgs = arrayOf("%Documents/JRScan%", "application/pdf")
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        context.contentResolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol)
                val date = fmt.format(Date(cursor.getLong(dateCol) * 1000L))
                list.add(ScannedPdf(name, ContentUris.withAppendedId(collection, id), date))
            }
        }
    }
    return list
}

fun openPdf(context: Context, uri: Uri) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "No se encontró una app para abrir PDFs", Toast.LENGTH_SHORT).show()
    }
}

fun sharePdf(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Compartir PDF"))
}

fun deletePdf(context: Context, uri: Uri) {
    try {
        context.contentResolver.delete(uri, null, null)
    } catch (_: Exception) {}
}
