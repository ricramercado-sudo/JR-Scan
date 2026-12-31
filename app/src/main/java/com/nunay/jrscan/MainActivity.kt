package com.nunay.jrscan

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.nunay.jrscan.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class ScannedPdf(val name: String, val uri: Uri, val date: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JRScanTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    JRScanApp(this)
                }
            }
        }
    }
}

@Composable
fun JRScanApp(activity: Activity) {
    val context = LocalContext.current
    var pdfList by remember { mutableStateOf(loadSavedPdfs(context)) }
    var pendingPdfUri by remember { mutableStateOf<Uri?>(null) }
    var fileNameInput by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }

    val scannerOptions = remember {
        GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
    }
    val scanner = remember { GmsDocumentScanning.getClient(scannerOptions) }

    val scannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            scanResult?.pdf?.let { pdf ->
                pendingPdfUri = pdf.uri
                fileNameInput = "JRScan_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())}"
                showRenameDialog = true
            }
        }
    }

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            LavenderSoft,
            MaterialTheme.colorScheme.background,
            if (MaterialTheme.colorScheme.background == Color(0xFF0F0D15)) Color(0xFF17132A) else IceBlueSoft.copy(alpha = 0.7f)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(gradientBrush)
            .padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(36.dp))

        // Portada protagonista con LOGO.svg exacto centrado
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.ic_logo_mark),
                contentDescription = "JR Scan",
                modifier = Modifier.width(120.dp).height(96.dp)
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "JR ",
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    color = PurpleAccent
                )
                Text(
                    text = "SCAN",
                    fontFamily = InterFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(Modifier.height(26.dp))

            // Botón principal con degradado e ícono scan.svg exacto
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(50.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF6A4AEB), Color(0xFF9E62FC))
                        )
                    )
                    .clickable {
                        scanner.getStartScanIntent(activity)
                            .addOnSuccessListener { intentSender ->
                                scannerLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                            }
                            .addOnFailureListener {
                                Toast.makeText(context, "Error al iniciar escáner", Toast.LENGTH_SHORT).show()
                            }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.ic_scan),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Escanear documento",
                        fontFamily = InterFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            text = "Escaneos recientes",
            fontFamily = InterFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
            modifier = Modifier.padding(bottom = 12.dp)
        )

        if (pdfList.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = "Aún no tienes PDFs en Documents/JRScan.",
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
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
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
                                    .background(LavenderSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_pdf),
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp)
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

    if (showRenameDialog && pendingPdfUri != null) {
        AlertDialog(
            onDismissRequest = {
                showRenameDialog = false
                pendingPdfUri = null
            },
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
                    val clean = fileNameInput.trim().ifEmpty { "JRScan_${System.currentTimeMillis()}" }
                    pendingPdfUri?.let { uri ->
                        val saved = savePdfToDocuments(context, uri, "$clean.pdf")
                        if (saved != null) {
                            Toast.makeText(context, "Guardado en Documents/JRScan", Toast.LENGTH_SHORT).show()
                            pdfList = loadSavedPdfs(context)
                        }
                    }
                    showRenameDialog = false
                    pendingPdfUri = null
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRenameDialog = false
                    pendingPdfUri = null
                }) { Text("Cancelar") }
            }
        )
    }
}

fun savePdfToDocuments(context: Context, sourceUri: Uri, fileName: String): Uri? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/JRScan")
            }
            val destUri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values) ?: return null
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                context.contentResolver.openOutputStream(destUri)?.use { output -> input.copyTo(output) }
            }
            destUri
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "JRScan")
            if (!dir.exists()) dir.mkdirs()
            val destFile = File(dir, fileName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            }
            Uri.fromFile(destFile)
        }
    } catch (_: Exception) { null }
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
