package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.AiGenerationEngine
import com.example.data.CuratedCatalog
import com.example.data.WallpaperTarget
import com.example.ui.AiGenUiState
import com.example.ui.components.LuminaOrbitalLoader
import com.example.ui.theme.CoralAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh

@Composable
fun AiStudioScreen(
    prompt: String,
    title: String,
    aspectRatio: String,
    selectedEngine: AiGenerationEngine,
    isEnhancing: Boolean,
    aiGenState: AiGenUiState,
    sessionHistory: List<AiGenUiState.Success>,
    credits: Long,
    isPro: Boolean,
    isRewardedAdReady: Boolean,
    onPromptChange: (String) -> Unit,
    onTitleChange: (String) -> Unit,
    onAspectRatioChange: (String) -> Unit,
    onSelectEngine: (AiGenerationEngine) -> Unit,
    onEnhancePrompt: () -> Unit,
    onGenerate: () -> Unit,
    onCancelGeneration: () -> Unit,
    onRetryWithFreePublic: () -> Unit,
    onSelectHistoryItem: (AiGenUiState.Success) -> Unit,
    onSaveToGallery: () -> Unit,
    onApplyWallpaper: (Bitmap, WallpaperTarget) -> Unit,
    onExportPhotos: (Bitmap, String) -> Unit,
    onSendToUpscaler: (Bitmap, String) -> Unit,
    onWatchRewardedAd: (Activity) -> Unit,
    onOpenProUpgrade: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val haptics = LocalHapticFeedback.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header + Status Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Studio",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = selectedEngine.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = if (!selectedEngine.usesCredits) EmeraldSuccess.copy(alpha = 0.16f)
                else if (isPro) CoralAmber.copy(alpha = 0.16f)
                else ObsidianSurfaceHigh,
                shape = CircleShape,
                modifier = Modifier.border(
                    1.dp,
                    if (!selectedEngine.usesCredits) EmeraldSuccess
                    else if (isPro) CoralAmber
                    else MaterialTheme.colorScheme.outline,
                    CircleShape
                )
            ) {
                Text(
                    text = when {
                        !selectedEngine.usesCredits -> "FREE • NO KEY"
                        isPro -> "PRO UNLIMITED"
                        else -> "$credits CREDITS"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        !selectedEngine.usesCredits -> EmeraldSuccess
                        isPro -> CoralAmber
                        else -> ElectricCyan
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Engine Switcher Carousel (Public Free Flux / Fast Turbo / Gemini Studio)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            items(AiGenerationEngine.entries) { engine ->
                val isSelected = engine == selectedEngine
                val accent = when (engine) {
                    AiGenerationEngine.GEMINI_FLASH_LITE -> EmeraldSuccess
                    AiGenerationEngine.GEMINI_NANO_BANANA -> ElectricCyan
                    AiGenerationEngine.GEMINI_PRO_STUDIO -> CoralAmber
                }
                Surface(
                    color = if (isSelected) accent.copy(alpha = 0.16f) else ObsidianSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectEngine(engine) }
                        .testTag("engine_${engine.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = when (engine) {
                                AiGenerationEngine.GEMINI_FLASH_LITE -> Icons.Filled.Bolt
                                AiGenerationEngine.GEMINI_NANO_BANANA -> Icons.Filled.AutoAwesome
                                AiGenerationEngine.GEMINI_PRO_STUDIO -> Icons.Filled.Public
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = engine.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = engine.shortBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }
                }
            }
        }

        // Prompt Composer Card
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = onTitleChange,
                    label = { Text("Wallpaper Title (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_title_input")
                )

                OutlinedTextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    label = { Text("Describe your wallpaper vision") },
                    placeholder = {
                        Text("e.g., Sculpted frosted sapphire dunes beneath an aurora sky...")
                    },
                    trailingIcon = {
                        if (prompt.isNotEmpty()) {
                            IconButton(onClick = { onPromptChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear prompt")
                            }
                        }
                    },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_prompt_input")
                )

                // Quick Style Presets
                Text(
                    text = "Quick Style Presets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CuratedCatalog.stylePresets, key = { it.id }) { preset ->
                        FilterChip(
                            selected = prompt.contains(preset.promptSuffix, ignoreCase = true),
                            onClick = {
                                val next = if (prompt.isBlank()) preset.samplePrompt
                                else "$prompt, ${preset.promptSuffix}"
                                onPromptChange(next)
                                if (title.isBlank()) onTitleChange(preset.name)
                            },
                            label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ObsidianSurfaceHigh,
                                selectedContainerColor = IrisViolet.copy(alpha = 0.25f),
                                selectedLabelColor = IrisViolet
                            )
                        )
                    }
                }

                // Aspect ratio selection
                Text(
                    text = "Aspect Ratio",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CuratedCatalog.aspectRatios.forEach { ratio ->
                        val selected = ratio == aspectRatio
                        FilterChip(
                            selected = selected,
                            onClick = { onAspectRatioChange(ratio) },
                            label = {
                                Text(
                                    text = ratio,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan,
                                selectedLabelColor = ObsidianBg,
                                containerColor = ObsidianSurfaceHigh
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onEnhancePrompt,
                        enabled = !isEnhancing && aiGenState !is AiGenUiState.Loading,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("enhance_prompt_button")
                    ) {
                        if (isEnhancing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = IrisViolet, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enhance", maxLines = 1)
                    }

                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onGenerate()
                        },
                        enabled = aiGenState !is AiGenUiState.Loading,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(50.dp)
                            .testTag("generate_wallpaper_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (aiGenState is AiGenUiState.Loading) "Synthesizing…" else "Generate",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Credits / Pro CTA shown only when relevant
        if (!isPro && selectedEngine.usesCredits) {
            Surface(
                color = ObsidianSurfaceHigh,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Need more Gemini credits?",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isRewardedAdReady) "Watch a short ad for +2 credits or use Nano Banana Lite"
                            else "Switch to Nano Banana Lite for free or unlock Pro",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activity != null) {
                            OutlinedButton(
                                onClick = { onWatchRewardedAd(activity) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("watch_rewarded_ad_button")
                            ) {
                                Icon(Icons.Filled.PlayCircleOutline, contentDescription = null, tint = CoralAmber, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+2 CR")
                            }
                        }
                        Button(
                            onClick = onOpenProUpgrade,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralAmber,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Pro", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Generation Output Area
        when (aiGenState) {
            is AiGenUiState.Idle -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(R.drawable.img_empty_canvas_art_1796090554416)
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ObsidianBg.copy(alpha = 0.25f),
                                        ObsidianBg.copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Canvas Ready",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pick a style preset above, enhance an idea with Gemini 3.8 Flash, or use any preset from the Prompt Library.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is AiGenUiState.Loading -> {
                LuminaOrbitalLoader(
                    engineLabel = aiGenState.engine.label,
                    onCancel = onCancelGeneration,
                    modifier = Modifier.aspectRatio(0.85f)
                )
            }

            is AiGenUiState.Error -> {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Generation Notice",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = aiGenState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (aiGenState.canFallbackToPublicFree) {
                                Button(
                                    onClick = onRetryWithFreePublic,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldSuccess,
                                        contentColor = ObsidianBg
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Try Free with Nano Banana Lite", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onGenerate,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.height(44.dp)
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }

            is AiGenUiState.Success -> {
                val previewImageBitmap = remember(aiGenState.bitmap) { aiGenState.bitmap.asImageBitmap() }
                Surface(
                    color = ObsidianSurface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricCyan.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            bitmap = previewImageBitmap,
                            contentDescription = "AI generated wallpaper",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.65f)
                                .clip(RoundedCornerShape(18.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${aiGenState.bitmap.width} × ${aiGenState.bitmap.height} • ${aiGenState.aspectRatio}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                            Text(
                                text = aiGenState.engine.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldSuccess
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSaveToGallery()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (aiGenState.isSaved) EmeraldSuccess else ElectricCyan,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_generated_button")
                            ) {
                                Icon(
                                    imageVector = if (aiGenState.isSaved) Icons.Filled.BookmarkAdded else Icons.Filled.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (aiGenState.isSaved) "Saved" else "Save")
                            }

                            OutlinedButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onApplyWallpaper(aiGenState.bitmap, WallpaperTarget.BOTH)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("set_generated_wallpaper_button")
                            ) {
                                Icon(Icons.Filled.Smartphone, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Set Wall")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onSendToUpscaler(
                                        aiGenState.bitmap,
                                        title.ifBlank { "AI Creation" }
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Filled.HighQuality, contentDescription = null, tint = CoralAmber, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upscale Offline")
                            }

                            OutlinedButton(
                                onClick = {
                                    onExportPhotos(
                                        aiGenState.bitmap,
                                        title.ifBlank { "Lumina_AI" }
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export")
                            }
                        }
                    }
                }
            }
        }

        // Session History Strip
        if (sessionHistory.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Recent Session Creations",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(sessionHistory, key = { it.id }) { item ->
                        val thumbBitmap = remember(item.bitmap) { item.bitmap.asImageBitmap() }
                        val isCurrent = (aiGenState as? AiGenUiState.Success)?.id == item.id
                        Image(
                            bitmap = thumbBitmap,
                            contentDescription = item.prompt,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(72.dp)
                                .aspectRatio(0.65f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isCurrent) 2.dp else 1.dp,
                                    color = if (isCurrent) ElectricCyan else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectHistoryItem(item) }
                        )
                    }
                }
            }
        }
    }
}
