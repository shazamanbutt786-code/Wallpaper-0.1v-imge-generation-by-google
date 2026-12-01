package com.example.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ads.PolicyCompliantBannerAd
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.LuminaAppContainer
import com.example.ui.screens.AiStudioScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.ProUpgradeSheetContent
import com.example.ui.screens.PromptsScreen
import com.example.ui.screens.UpscalerScreen
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private object Routes {
    const val GALLERY = "gallery"
    const val STUDIO = "studio"
    const val UPSCALE = "upscale"
    const val PROMPTS = "prompts"
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val guestStore = remember(context) { LuminaAppContainer.get(context).guestStore }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val isGuestMode by guestStore.isGuestModeActive.collectAsStateWithLifecycle(initialValue = false)

    val user = currentUser

    if (user == null && !isGuestMode) {
        AuthScreen(
            onAuthSuccess = {
                scope.launch { guestStore.setGuestModeActive(false) }
            },
            onContinueAsGuest = {
                scope.launch { guestStore.setGuestModeActive(true) }
            }
        )
    } else if (user != null) {
        key(user.uid) {
            AuthenticatedStudioShell(
                currentUserId = user.uid,
                userDisplayName = user.displayName ?: "Creator",
                onRequestSignIn = { /* Already signed in */ }
            )
        }
    } else {
        key("guest") {
            AuthenticatedStudioShell(
                currentUserId = null,
                userDisplayName = "Guest Creator",
                onRequestSignIn = {
                    scope.launch { guestStore.setGuestModeActive(false) }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String?,
    userDisplayName: String,
    onRequestSignIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vmKey = currentUserId ?: "guest"
    val viewModel: MainViewModel = viewModel(
        key = vmKey,
        factory = MainViewModel.provideFactory(context.applicationContext, currentUserId)
    )

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    var showProSheet by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val wallpapers by viewModel.galleryWallpapers.collectAsStateWithLifecycle()
    val favoriteWallpaperIds by viewModel.favoriteWallpaperIds.collectAsStateWithLifecycle()
    val publishedPrompts by viewModel.publishedPrompts.collectAsStateWithLifecycle()
    val myPrompts by viewModel.myPrompts.collectAsStateWithLifecycle()
    val pendingAdminPrompts by viewModel.pendingAdminPrompts.collectAsStateWithLifecycle()
    val favoritePromptIds by viewModel.favoritePromptIds.collectAsStateWithLifecycle()

    val credits by viewModel.availableCredits.collectAsStateWithLifecycle()
    val isPro by viewModel.isProActive.collectAsStateWithLifecycle()
    val billingState by viewModel.billingState.collectAsStateWithLifecycle()
    val isRewardedReady by viewModel.isRewardedAdReady.collectAsStateWithLifecycle()

    val studioPrompt by viewModel.studioPrompt.collectAsStateWithLifecycle()
    val studioTitle by viewModel.studioTitle.collectAsStateWithLifecycle()
    val studioRatio by viewModel.studioAspectRatio.collectAsStateWithLifecycle()
    val selectedEngine by viewModel.selectedEngine.collectAsStateWithLifecycle()
    val isEnhancing by viewModel.isEnhancingPrompt.collectAsStateWithLifecycle()
    val aiGenState by viewModel.aiGenState.collectAsStateWithLifecycle()
    val sessionHistory by viewModel.sessionGenerations.collectAsStateWithLifecycle()

    val upscaleSourceBitmap by viewModel.upscaleSourceBitmap.collectAsStateWithLifecycle()
    val upscaleSourceLabel by viewModel.upscaleSourceLabel.collectAsStateWithLifecycle()
    val upscaleFactor by viewModel.upscaleFactor.collectAsStateWithLifecycle()
    val upscaleSharpness by viewModel.upscaleSharpness.collectAsStateWithLifecycle()
    val upscaleUiState by viewModel.upscaleUiState.collectAsStateWithLifecycle()

    val tabs = remember {
        listOf(
            NavTab(Routes.GALLERY, R.string.nav_explore, Icons.Filled.Collections, Icons.Outlined.Collections, "nav_gallery"),
            NavTab(Routes.STUDIO, R.string.nav_create, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_studio"),
            NavTab(Routes.UPSCALE, R.string.nav_upscale, Icons.Filled.HighQuality, Icons.Outlined.HighQuality, "nav_upscale"),
            NavTab(Routes.PROMPTS, R.string.nav_prompts, Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark, "nav_prompts")
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.GALLERY

    val navigateToTab: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(Routes.GALLERY) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isWideScreen) {
                    Column {
                        PolicyCompliantBannerAd(isPro = isPro)
                        NavigationBar(
                            containerColor = ObsidianSurface,
                            tonalElevation = 0.dp
                        ) {
                            tabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ObsidianBg,
                                        selectedTextColor = ElectricCyan,
                                        indicatorColor = ElectricCyan,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ObsidianBg,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        if (isWideScreen) {
                            PolicyCompliantBannerAd(isPro = isPro)
                        }

                        NavHost(
                            navController = navController,
                            startDestination = Routes.GALLERY,
                            enterTransition = { fadeIn(animationSpec = tween(180)) },
                            exitTransition = { fadeOut(animationSpec = tween(140)) },
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(Routes.GALLERY) {
                                GalleryScreen(
                                    wallpapers = wallpapers,
                                    favoriteIds = favoriteWallpaperIds,
                                    credits = credits,
                                    isPro = isPro,
                                    isGuest = viewModel.isGuest,
                                    userName = userDisplayName,
                                    onOpenAiStudio = { navigateToTab(Routes.STUDIO) },
                                    onOpenProUpgrade = { showProSheet = true },
                                    onSignInClick = onRequestSignIn,
                                    onSignOut = {
                                        signOut(credentialManager = credentialManager, scope = scope)
                                    },
                                    onToggleFavorite = viewModel::toggleFavoriteWallpaper,
                                    onApplyWallpaper = viewModel::applyWallpaperFromGallery,
                                    onExportWallpaper = viewModel::exportGalleryWallpaper,
                                    onSendToUpscaler = { wallpaper ->
                                        viewModel.loadGalleryWallpaperForUpscaler(wallpaper)
                                        navigateToTab(Routes.UPSCALE)
                                    },
                                    onRemixPrompt = { wallpaper ->
                                        viewModel.prefillStudioAndRemix(wallpaper.title, wallpaper.prompt)
                                        navigateToTab(Routes.STUDIO)
                                    },
                                    onDeleteWallpaper = viewModel::deleteUserWallpaper
                                )
                            }

                            composable(Routes.STUDIO) {
                                AiStudioScreen(
                                    prompt = studioPrompt,
                                    title = studioTitle,
                                    aspectRatio = studioRatio,
                                    selectedEngine = selectedEngine,
                                    isEnhancing = isEnhancing,
                                    aiGenState = aiGenState,
                                    sessionHistory = sessionHistory,
                                    credits = credits,
                                    isPro = isPro,
                                    isRewardedAdReady = isRewardedReady,
                                    onPromptChange = viewModel::updateStudioPrompt,
                                    onTitleChange = viewModel::updateStudioTitle,
                                    onAspectRatioChange = viewModel::updateStudioAspectRatio,
                                    onSelectEngine = viewModel::selectAiEngine,
                                    onEnhancePrompt = viewModel::enhanceCurrentPrompt,
                                    onGenerate = { viewModel.generateAiWallpaper() },
                                    onCancelGeneration = viewModel::cancelAiGeneration,
                                    onRetryWithFreePublic = viewModel::switchToFreePublicAndRetry,
                                    onSelectHistoryItem = viewModel::selectSessionGeneration,
                                    onSaveToGallery = viewModel::saveGeneratedWallpaperToLibrary,
                                    onApplyWallpaper = viewModel::applyBitmapAsWallpaper,
                                    onExportPhotos = viewModel::exportBitmapToPhotos,
                                    onSendToUpscaler = { bitmap, label ->
                                        viewModel.loadBitmapForUpscaler(bitmap, label)
                                        navigateToTab(Routes.UPSCALE)
                                    },
                                    onWatchRewardedAd = viewModel::watchRewardedAdForCredits,
                                    onOpenProUpgrade = { showProSheet = true }
                                )
                            }

                            composable(Routes.UPSCALE) {
                                UpscalerScreen(
                                    sourceBitmap = upscaleSourceBitmap,
                                    sourceLabel = upscaleSourceLabel,
                                    selectedFactor = upscaleFactor,
                                    sharpness = upscaleSharpness,
                                    upscaleState = upscaleUiState,
                                    availableWallpapers = wallpapers,
                                    onPickDeviceUri = viewModel::loadImageForUpscaler,
                                    onSelectGalleryWallpaper = viewModel::loadGalleryWallpaperForUpscaler,
                                    onLoadSample = viewModel::loadSampleForUpscaler,
                                    onSelectFactor = viewModel::setUpscaleFactor,
                                    onSharpnessChange = viewModel::setUpscaleSharpness,
                                    onRunUpscale = viewModel::runOfflineUpscale,
                                    onSaveUpscaled = viewModel::saveUpscaledWallpaper,
                                    onExportUpscaled = viewModel::exportBitmapToPhotos,
                                    onApplyUpscaled = viewModel::applyBitmapAsWallpaper
                                )
                            }

                            composable(Routes.PROMPTS) {
                                val copiedMsg = stringResource(R.string.prompt_copied)
                                PromptsScreen(
                                    publishedPrompts = publishedPrompts,
                                    myPrompts = myPrompts,
                                    pendingAdminPrompts = pendingAdminPrompts,
                                    favoritePromptIds = favoritePromptIds,
                                    isAdmin = viewModel.isAdmin,
                                    isGuest = viewModel.isGuest,
                                    onSignInClick = onRequestSignIn,
                                    onToggleFavoritePrompt = viewModel::toggleFavoritePrompt,
                                    onCopyPromptNotice = {
                                        scope.launch { snackbarHostState.showSnackbar(copiedMsg) }
                                    },
                                    onUsePrompt = { item ->
                                        viewModel.applyPromptFromLibrary(item)
                                        navigateToTab(Routes.STUDIO)
                                    },
                                    onCreatePrompt = viewModel::createPrompt,
                                    onEnhanceDraftPrompt = viewModel::enhancePromptText,
                                    onSubmitPrivateToAdmin = viewModel::submitPromptToAdmin,
                                    onDeleteGuestPrompt = viewModel::deleteGuestPrompt,
                                    onModeratePrompt = viewModel::moderatePrompt
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                viewModel.billingManager.clearStatusMessage()
                showProSheet = false
            },
            sheetState = sheetState,
            containerColor = ObsidianSurface
        ) {
            ProUpgradeSheetContent(
                billingState = billingState,
                isPro = isPro,
                credits = credits,
                onPurchaseProduct = viewModel::launchPlayBillingPurchase,
                onRestorePurchases = { viewModel.billingManager.queryExistingPurchases() }
            )
        }
    }
}
