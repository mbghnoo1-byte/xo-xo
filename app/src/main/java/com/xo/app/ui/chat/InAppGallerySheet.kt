package com.xo.app.ui.chat

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppGallerySheet(
    isArabic: Boolean,
    accent: Color,
    onDismiss: () -> Unit,
    onFallbackPicker: () -> Unit,
    onCameraClick: () -> Unit,
    onSendSelected: (uris: List<Uri>, viewOnce: Boolean, viewOnceSeconds: Int) -> Unit
) {
    val context = LocalContext.current
    val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, mediaPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var photos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selected by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showPreview by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPerm = granted
    }

    LaunchedEffect(hasPerm) {
        if (hasPerm) {
            photos = loadDeviceImages(context, limit = 60)
        }
    }

    if (showPreview && selected.isNotEmpty()) {
        var viewOnceMode by remember { mutableIntStateOf(0) } // 0=normal, 1=viewOnce(1), 5/15/30=timed
        AlertDialog(
            onDismissRequest = { showPreview = false },
            containerColor = Color(0xFF0F172A),
            title = {
                Text(
                    if (isArabic) "معاينة قبل الإرسال (${selected.size})" else "Preview (${selected.size})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val firstBitmap = remember(selected.first()) {
                        loadThumbnail(context, selected.first(), 600)
                    }
                    if (firstBitmap != null) {
                        Image(
                            bitmap = firstBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Text(
                        if (isArabic) "نوع الإرسال:" else "Send mode:",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val modes = listOf(
                            0 to (if (isArabic) "عادي" else "Normal"),
                            1 to (if (isArabic) "مرة واحدة (1)" else "Once (1)"),
                            5 to "5s",
                            15 to "15s",
                            30 to "30s"
                        )
                        modes.forEach { (code, label) ->
                            val isSel = viewOnceMode == code
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) accent else Color(0xFF1E293B))
                                    .clickable { viewOnceMode = code }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (isSel) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val isVo = viewOnceMode != 0
                        val sec = if (viewOnceMode >= 5) viewOnceMode else 0
                        onSendSelected(selected, isVo, sec)
                        showPreview = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text(
                        if (isArabic) "إرسال" else "Send",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPreview = false }) {
                    Text(if (isArabic) "رجوع" else "Back", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0F172A),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFF475569)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 520.dp)
                .padding(horizontal = 12.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isArabic) "معرض الصور" else "Gallery",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onDismiss()
                        onFallbackPicker()
                    }) {
                        Text(if (isArabic) "منتقي النظام" else "System Picker", color = accent, fontSize = 12.sp)
                    }
                    if (selected.isNotEmpty()) {
                        Button(
                            onClick = { showPreview = true },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                if (isArabic) "إرسال (${selected.size})" else "Send (${selected.size})",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (!hasPerm) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = accent, modifier = Modifier.size(44.dp))
                    Text(
                        if (isArabic) "اسمح بالوصول إلى الصور لعرض المعرض داخل التطبيق" else "Allow photo access to browse gallery in-app",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                    Button(
                        onClick = { permLauncher.launch(mediaPermission) },
                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                    ) {
                        Text(if (isArabic) "السماح" else "Allow", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B))
                                .clickable {
                                    onDismiss()
                                    onCameraClick()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = accent, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(4.dp))
                                Text(if (isArabic) "كاميرا" else "Camera", color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }
                    items(photos, key = { it.toString() }) { uri ->
                        val isSel = selected.contains(uri)
                        val selIndex = selected.indexOf(uri) + 1
                        val thumb = remember(uri) { loadThumbnail(context, uri, 260) }
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E293B))
                                .clickable {
                                    selected = if (isSel) selected - uri else selected + uri
                                }
                        ) {
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) accent else Color.Black.copy(alpha = 0.45f))
                                    .border(1.5.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSel) {
                                    Text(
                                        selIndex.toString(),
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

private suspend fun loadDeviceImages(context: Context, limit: Int): List<Uri> = withContext(Dispatchers.IO) {
    val list = mutableListOf<Uri>()
    try {
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sort
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext() && list.size < limit) {
                val id = cursor.getLong(idCol)
                list.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id))
            }
        }
    } catch (_: Exception) {
    }
    list
}

private fun loadThumbnail(context: Context, uri: Uri, maxDim: Int): android.graphics.Bitmap? {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
        val loadOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, loadOpts) }
    } catch (_: Exception) {
        null
    }
}
