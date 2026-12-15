package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ThumbnailCreatorEngine
import com.example.engine.ThumbnailDesignState
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.AmberTextTrack
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.OverlayFontOption
import com.example.ui.theme.StudioBgDeep
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import kotlinx.coroutines.launch

@Composable
fun ThumbnailCreatorScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var design by remember { mutableStateOf(ThumbnailDesignState()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    BackHandler { onBack() }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            design = design.copy(
                sourceUri = uri.toString(),
                sourceIsVideo = mime.startsWith("video/")
            )
        }
    }

    LaunchedEffect(design) {
        previewBitmap = ThumbnailCreatorEngine.renderThumbnailBitmap(context, design)
    }

    val accentSwatches = listOf(
        AndroidColor.parseColor("#00E5FF"),
        AndroidColor.parseColor("#FF5722"),
        AndroidColor.parseColor("#FFB300"),
        AndroidColor.parseColor("#00E676"),
        AndroidColor.parseColor("#FF4081")
    )
    val stickers = listOf("🔥", "⚡", "🎬", "👑", "💥", "🚀", "")

    Scaffold(
        containerColor = StudioBgDeep,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(StudioSurface)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(strings.thumbnailStudio, style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("1280 × 720 YouTube HD Master", style = MaterialTheme.typography.labelSmall, color = AmberTextTrack)
                }
                Button(
                    onClick = {
                        scope.launch {
                            val bmp = previewBitmap ?: ThumbnailCreatorEngine.renderThumbnailBitmap(context, design)
                            val res = ThumbnailCreatorEngine.saveThumbnailToGallery(context, bmp)
                            res.onSuccess {
                                snackbarHostState.showSnackbar("Thumbnail saved to Pictures/SK Video Editor Pro")
                            }.onFailure { err ->
                                snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to save thumbnail")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioBgDeep),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("save_thumbnail_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.save, fontWeight = FontWeight.Bold)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live 16:9 Rendered Bitmap Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Thumbnail Preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    },
                    border = BorderStroke(1.dp, ElectricCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick Background Photo / Video Frame", color = Color.White)
                }

                OutlinedTextField(
                    value = design.headline,
                    onValueChange = { design = design.copy(headline = it) },
                    label = { Text("Headline (English / हिंदी)") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = design.subheadline,
                    onValueChange = { design = design.copy(subheadline = it) },
                    label = { Text("Subtitle / Channel Tag") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = design.badgeText,
                    onValueChange = { design = design.copy(badgeText = it) },
                    label = { Text("Top Badge (e.g. 4K 60FPS / NEW)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Font Selector
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OverlayFontOption.entries) { fontOpt ->
                        FilterChip(
                            selected = design.fontId == fontOpt.id,
                            onClick = { design = design.copy(fontId = fontOpt.id) },
                            label = { Text(fontOpt.label, fontFamily = fontOpt.family) }
                        )
                    }
                }

                // Accent color & Sticker Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        accentSwatches.forEach { colorInt ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorInt))
                                    .border(
                                        if (design.accentColor == colorInt) 2.5.dp else 1.dp,
                                        if (design.accentColor == colorInt) Color.White else StudioBorder,
                                        CircleShape
                                    )
                                    .clickable { design = design.copy(accentColor = colorInt) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        stickers.forEach { em ->
                            Surface(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { design = design.copy(sticker = em) },
                                color = if (design.sticker == em) ElectricCyan.copy(alpha = 0.25f) else StudioSurface,
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(em.ifEmpty { "✕" }, fontSize = 16.sp, color = Color.White)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Vivid Thumbnail Contrast Boost", color = Color.White)
                    Switch(checked = design.boostContrast, onCheckedChange = { design = design.copy(boostContrast = it) })
                }
            }
        }
    }
}
