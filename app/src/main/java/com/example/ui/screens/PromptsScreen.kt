package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CuratedCatalog
import com.example.data.PromptItem
import com.example.ui.theme.CoralAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IrisViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import kotlinx.coroutines.launch

private enum class PromptSortMode(val label: String) {
    FEATURED("Featured"),
    POPULAR("Most Used"),
    SAVED("Saved")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptsScreen(
    publishedPrompts: List<PromptItem>,
    myPrompts: List<PromptItem>,
    pendingAdminPrompts: List<PromptItem>,
    favoritePromptIds: Set<String>,
    isAdmin: Boolean,
    isGuest: Boolean,
    onSignInClick: () -> Unit,
    onToggleFavoritePrompt: (String) -> Unit,
    onCopyPromptNotice: () -> Unit,
    onUsePrompt: (PromptItem) -> Unit,
    onCreatePrompt: (title: String, promptText: String, category: String, aspectRatio: String, submitToAdmin: Boolean) -> Unit,
    onEnhanceDraftPrompt: suspend (String) -> Result<String>,
    onSubmitPrivateToAdmin: (String) -> Unit,
    onDeleteGuestPrompt: (String) -> Unit,
    onModeratePrompt: (promptId: String, approve: Boolean) -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    val haptics = LocalHapticFeedback.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(PromptSortMode.FEATURED) }
    var showCreateSheet by remember { mutableStateOf(false) }

    val tabs = if (isAdmin) {
        listOf("Library", "My Prompts", "Admin (${pendingAdminPrompts.size})")
    } else {
        listOf("Library", "My Prompts")
    }

    val filteredLibrary = remember(publishedPrompts, selectedCategory, searchQuery, sortMode, favoritePromptIds) {
        val q = searchQuery.trim()
        val base = publishedPrompts.filter { item ->
            val catMatch = selectedCategory == "All" || item.category.equals(selectedCategory, ignoreCase = true)
            val savedMatch = sortMode != PromptSortMode.SAVED || item.id in favoritePromptIds
            val queryMatch = q.isEmpty() ||
                item.title.contains(q, ignoreCase = true) ||
                item.promptText.contains(q, ignoreCase = true) ||
                item.authorName.contains(q, ignoreCase = true) ||
                item.tags.any { it.contains(q, ignoreCase = true) }
            catMatch && savedMatch && queryMatch
        }
        when (sortMode) {
            PromptSortMode.POPULAR -> base.sortedByDescending { it.usageCount }
            PromptSortMode.FEATURED -> base.sortedWith(
                compareByDescending<PromptItem> { it.officialAdmin }.thenByDescending { it.usageCount }
            )
            PromptSortMode.SAVED -> base
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prompt Library",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${publishedPrompts.size} curated presets • search, remix & submit",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isAdmin) {
                        Surface(
                            color = IrisViolet.copy(alpha = 0.16f),
                            shape = CircleShape,
                            modifier = Modifier.border(1.dp, IrisViolet.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = IrisViolet,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "ADMIN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IrisViolet
                                )
                            }
                        }
                    }
                }
            }

            TabRow(
                selectedTabIndex = selectedTab.coerceAtMost(tabs.lastIndex),
                containerColor = ObsidianBg,
                contentColor = ElectricCyan
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Search Bar
                        item {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search prompts, tags, lighting, or themes…") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricCyan)
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                    focusedContainerColor = ObsidianSurface,
                                    unfocusedContainerColor = ObsidianSurface
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("prompt_search_input")
                            )
                        }

                        // Sort / Saved Row
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PromptSortMode.entries) { mode ->
                                    val selected = mode == sortMode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { sortMode = mode },
                                        leadingIcon = if (mode == PromptSortMode.SAVED) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Favorite,
                                                    contentDescription = null,
                                                    tint = if (selected) ObsidianBg else CoralAmber,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        } else null,
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CoralAmber,
                                            selectedLabelColor = ObsidianBg,
                                            containerColor = ObsidianSurfaceHigh
                                        )
                                    )
                                }
                            }
                        }

                        // Categories Row
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CuratedCatalog.categories) { cat ->
                                    val selected = cat == selectedCategory
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedCategory = cat },
                                        label = { Text(cat, style = MaterialTheme.typography.labelMedium) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyan,
                                            selectedLabelColor = ObsidianBg,
                                            containerColor = ObsidianSurface
                                        )
                                    )
                                }
                            }
                        }

                        if (filteredLibrary.isEmpty()) {
                            item {
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                ) {
                                    Text(
                                        text = "No prompts matched your search. Tap + to craft your own!",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                        } else {
                            items(filteredLibrary, key = { it.id }) { item ->
                                PromptCard(
                                    item = item,
                                    isFavorite = item.id in favoritePromptIds,
                                    showStatusBadge = false,
                                    onToggleFavorite = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleFavoritePrompt(item.id)
                                    },
                                    onCopyPrompt = {
                                        clipboardManager.setText(AnnotatedString(item.promptText))
                                        onCopyPromptNotice()
                                    },
                                    onUsePrompt = { onUsePrompt(item) },
                                    onSubmitToAdmin = null,
                                    onDeleteLocal = null,
                                    onApprove = null,
                                    onReject = null
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(78.dp)) }
                    }
                }

                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (isGuest) {
                            item {
                                Surface(
                                    color = ObsidianSurfaceHigh,
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Local Guest Prompts",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Save custom prompts locally anytime. Sign in with Google to submit prompts to Admin.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Button(
                                            onClick = onSignInClick,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ElectricCyan,
                                                contentColor = ObsidianBg
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .height(42.dp)
                                                .testTag("prompts_guest_signin_button")
                                        ) {
                                            Text("Sign In", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        if (myPrompts.isEmpty()) {
                            item {
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "No personal prompts yet",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Tap + to build a custom prompt with Lighting, Surface, and AI Enhance chips.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(myPrompts, key = { it.id }) { item ->
                                PromptCard(
                                    item = item,
                                    isFavorite = item.id in favoritePromptIds,
                                    showStatusBadge = true,
                                    onToggleFavorite = { onToggleFavoritePrompt(item.id) },
                                    onCopyPrompt = {
                                        clipboardManager.setText(AnnotatedString(item.promptText))
                                        onCopyPromptNotice()
                                    },
                                    onUsePrompt = { onUsePrompt(item) },
                                    onSubmitToAdmin = if (!isGuest && (item.status == "private" || item.status == "rejected")) {
                                        { onSubmitPrivateToAdmin(item.id) }
                                    } else null,
                                    onDeleteLocal = if (isGuest) {
                                        { onDeleteGuestPrompt(item.id) }
                                    } else null,
                                    onApprove = null,
                                    onReject = null
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(78.dp)) }
                    }
                }

                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (pendingAdminPrompts.isEmpty()) {
                            item {
                                Surface(
                                    color = ObsidianSurface,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No pending user submissions waiting for Admin approval.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(24.dp)
                                    )
                                }
                            }
                        } else {
                            items(pendingAdminPrompts, key = { it.id }) { item ->
                                PromptCard(
                                    item = item,
                                    isFavorite = item.id in favoritePromptIds,
                                    showStatusBadge = true,
                                    onToggleFavorite = { onToggleFavoritePrompt(item.id) },
                                    onCopyPrompt = {
                                        clipboardManager.setText(AnnotatedString(item.promptText))
                                        onCopyPromptNotice()
                                    },
                                    onUsePrompt = { onUsePrompt(item) },
                                    onSubmitToAdmin = null,
                                    onDeleteLocal = null,
                                    onApprove = { onModeratePrompt(item.id, true) },
                                    onReject = { onModeratePrompt(item.id, false) }
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(78.dp)) }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateSheet = true },
            containerColor = ElectricCyan,
            contentColor = ObsidianBg,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("create_prompt_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Create custom prompt")
        }
    }

    if (showCreateSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = sheetState,
            containerColor = ObsidianSurface
        ) {
            CreatePromptSheetContent(
                isAdmin = isAdmin,
                isGuest = isGuest,
                onEnhanceDraft = onEnhanceDraftPrompt,
                onDismiss = { showCreateSheet = false },
                onSave = { title, text, cat, ratio, submitPublic ->
                    onCreatePrompt(title, text, cat, ratio, submitPublic)
                    showCreateSheet = false
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromptCard(
    item: PromptItem,
    isFavorite: Boolean,
    showStatusBadge: Boolean,
    onToggleFavorite: () -> Unit,
    onCopyPrompt: () -> Unit,
    onUsePrompt: () -> Unit,
    onSubmitToAdmin: (() -> Unit)?,
    onDeleteLocal: (() -> Unit)?,
    onApprove: (() -> Unit)?,
    onReject: (() -> Unit)?
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (item.officialAdmin) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Official Admin Prompt",
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = ObsidianSurfaceHigh,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "${item.category} • ${item.aspectRatio}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralAmber,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Bookmark prompt",
                            tint = if (isFavorite) CoralAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = item.promptText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (item.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item.tags.forEach { tag ->
                        Surface(
                            color = ObsidianSurfaceHigh,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (item.usageCount > 0) "By ${item.authorName} • ${item.usageCount} uses"
                    else "By ${item.authorName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (showStatusBadge) {
                    val (badgeColor, badgeText) = when (item.status) {
                        "published" -> EmeraldSuccess to "PUBLIC"
                        "pending" -> CoralAmber to "PENDING ADMIN"
                        "rejected" -> MaterialTheme.colorScheme.error to "NEEDS EDIT"
                        else -> IrisViolet to "LOCAL / PRIVATE"
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.16f),
                        shape = CircleShape
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onUsePrompt,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBg
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("use_prompt_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Use in Studio", fontWeight = FontWeight.Bold)
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurfaceHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .clickable(onClick = onCopyPrompt),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy prompt",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (onSubmitToAdmin != null) {
                    OutlinedButton(
                        onClick = onSubmitToAdmin,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.95f)
                            .height(48.dp)
                            .testTag("submit_prompt_button")
                    ) {
                        Icon(Icons.Filled.Public, contentDescription = null, tint = CoralAmber, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Submit", maxLines = 1)
                    }
                }

                if (onDeleteLocal != null) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                            .clickable(onClick = onDeleteLocal),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete local prompt",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (onApprove != null && onReject != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSuccess,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("admin_approve_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Approve & Publish")
                    }

                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.75f)
                            .height(48.dp)
                            .testTag("admin_reject_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatePromptSheetContent(
    isAdmin: Boolean,
    isGuest: Boolean,
    onEnhanceDraft: suspend (String) -> Result<String>,
    onDismiss: () -> Unit,
    onSave: (title: String, promptText: String, category: String, aspectRatio: String, submitToAdmin: Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var promptText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Abstract") }
    var aspectRatio by remember { mutableStateOf("9:16") }
    var submitToAdmin by remember { mutableStateOf(!isGuest) }
    var isEnhancing by remember { mutableStateOf(false) }
    var enhanceError by remember { mutableStateOf<String?>(null) }

    val selectableCategories = remember {
        CuratedCatalog.categories.filter { it != "All" }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isAdmin) "Create Official / Community Prompt" else "Prompt Studio Builder",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 80) title = it },
            label = { Text("Prompt Title (${title.length}/80)") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_prompt_title_input")
        )

        OutlinedTextField(
            value = promptText,
            onValueChange = { if (it.length <= 1000) promptText = it },
            label = { Text("Prompt Instructions (${promptText.length}/1000)") },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("create_prompt_text_input")
        )

        // Interactive Prompt Builder Modifier Chips + Gemini AI Enhance
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tap modifiers to build your prompt",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = {
                    enhanceError = null
                    scope.launch {
                        isEnhancing = true
                        onEnhanceDraft(promptText).fold(
                            onSuccess = { promptText = it.take(1000) },
                            onFailure = { err -> enhanceError = err.localizedMessage }
                        )
                        isEnhancing = false
                    }
                },
                enabled = !isEnhancing && promptText.trim().length >= 3,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(36.dp)
            ) {
                if (isEnhancing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = IrisViolet, modifier = Modifier.size(14.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("AI Enhance", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (!enhanceError.isNullOrBlank()) {
            Text(
                text = enhanceError ?: "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        CuratedCatalog.promptBuilderGroups.forEach { (groupName, tokens) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = groupName,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tokens) { token ->
                        val selected = promptText.contains(token, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (!selected) {
                                    val next = if (promptText.isBlank()) token else "${promptText.trimEnd(',', ' ')}, $token"
                                    if (next.length <= 1000) promptText = next
                                }
                            },
                            label = { Text(token, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = ObsidianSurfaceHigh,
                                selectedContainerColor = IrisViolet.copy(alpha = 0.24f),
                                selectedLabelColor = IrisViolet
                            )
                        )
                    }
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(selectableCategories) { cat ->
                FilterChip(
                    selected = cat == category,
                    onClick = { category = cat },
                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CuratedCatalog.aspectRatios.forEach { ratio ->
                FilterChip(
                    selected = ratio == aspectRatio,
                    onClick = { aspectRatio = ratio },
                    label = { Text(ratio, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!isGuest) {
            Surface(
                color = ObsidianSurfaceHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isAdmin) "Publish Directly to Public Library" else "Send to Admin to Make Public",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isAdmin) "Appears immediately with Admin verified badge"
                            else "Submitted to Admin review queue for public approval",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = submitToAdmin,
                        onCheckedChange = { submitToAdmin = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = ElectricCyan)
                    )
                }
            }
        }

        val canSubmit = title.trim().length >= 2 && promptText.trim().length >= 10
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Cancel")
            }

            Button(
                onClick = { onSave(title, promptText, category, aspectRatio, submitToAdmin) },
                enabled = canSubmit,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("save_new_prompt_button")
            ) {
                Text(
                    text = when {
                        isGuest -> "Save Locally"
                        submitToAdmin && isAdmin -> "Publish Prompt"
                        submitToAdmin -> "Submit to Admin"
                        else -> "Save Private"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
