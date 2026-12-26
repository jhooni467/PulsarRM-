package com.pulsarrm.nativeplayer.ui

import androidx.compose.ui.graphics.graphicsLayer
import com.pulsarrm.nativeplayer.tr
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulsarrm.nativeplayer.AnimationPreference
import com.pulsarrm.nativeplayer.experience.VinylExperience
import com.pulsarrm.nativeplayer.MusicGroups
import com.pulsarrm.nativeplayer.PlayerViewModel

private const val TAB_HOME = 0
private const val TAB_LIBRARY = 1
private const val TAB_SETTINGS = 2

@Composable
fun AppRoot(
    vm: PlayerViewModel,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableIntStateOf(TAB_HOME) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showEqualizer by rememberSaveable { mutableStateOf(false) }
    var lyricsFromPlayer by rememberSaveable { mutableStateOf(false) }
    val closeLyrics: () -> Unit = {
        showLyrics = false
        if (lyricsFromPlayer) {
            showPlayer = true
            lyricsFromPlayer = false
        }
    }
    var focusLibrarySearch by rememberSaveable { mutableStateOf(false) }

    var collectionPath by rememberSaveable { mutableStateOf("") }
    val collectionSeparator = "\u0001"
    val collectionStack = if (collectionPath.isEmpty()) emptyList() else collectionPath.split(collectionSeparator)
    val currentRoute = collectionStack.lastOrNull()
    fun openCollection(kind: String, key: String) {
        val route = collectionRoute(kind, key)
        if (currentRoute != route) collectionPath = if (collectionPath.isEmpty()) route else collectionPath + collectionSeparator + route
    }
    fun closeCollection() {
        collectionPath = collectionStack.dropLast(1).joinToString(collectionSeparator)
    }

    BackHandler(
        enabled = showEqualizer || showLyrics || showQueue || showPlayer || currentRoute != null || tab != TAB_HOME
    ) {
        when {
            showEqualizer -> showEqualizer = false
            showLyrics -> closeLyrics()
            showQueue -> showQueue = false
            showPlayer -> showPlayer = false
            currentRoute != null -> closeCollection()
            else -> tab = TAB_HOME
        }
    }

    LaunchedEffect(vm.queue.isEmpty()) {
        if (vm.queue.isEmpty()) {
            showPlayer = false
            showQueue = false
            showLyrics = false
            showEqualizer = false
        }
    }

    // Cada capa conserva su estado hasta completar la animación de salida.
    val playerState = rememberOverlayState(showPlayer)
    val queueState = rememberOverlayState(showQueue)
    val lyricsState = rememberOverlayState(showLyrics)
    val equalizerState = rememberOverlayState(showEqualizer)
    val baseCovered = playerState.isOverlayActive || queueState.isOverlayActive ||
        lyricsState.isOverlayActive || equalizerState.isOverlayActive

    // Evita dejar el teclado o el foco de búsqueda activos detrás del reproductor.
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(baseCovered) {
        if (baseCovered) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }

    // Experiencia activa: Vinyl aporta su fondo, su navegación y su reproductor al resto de la app.
    val vinylActive = vm.experiences.active?.id == VinylExperience.ID
    val vinylPalette = vm.experiences.vinyl.palette
    // Un único giro de disco para toda la app: el mini reproductor y el reproductor grande lo comparten, así que el
    // disco no se reinicia al abrir/cerrar el reproductor, cambiar de canción, de velocidad o de orientación.
    val vinylSpinner = rememberVinylSpinner(
        spinning = vinylActive && vm.isPlaying,
        rpm = vm.experiences.vinyl.rpm,
        animated = vm.animationPreference != AnimationPreference.OFF && vm.visualEffects
    )
    CompositionLocalProvider(LocalVisualEffects provides vm.visualEffects, LocalVinylSpinner provides vinylSpinner) {
    Box(
        Modifier.fillMaxSize().then(
            if (vinylActive) Modifier.background(Brush.verticalGradient(listOf(vinylPalette.backgroundTop, vinylPalette.backgroundBottom)))
            else Modifier
        )
    ) {
        // Capa propia: cuando se anima solo se redibuja el fondo, no las listas que hay encima.
        if (!vinylActive) Box(Modifier.fillMaxSize().graphicsLayer().themedBackground(animated = !baseCovered))
        CompositionLocalProvider(LocalBaseCovered provides baseCovered) {
        Scaffold(
            modifier = Modifier.lockInput(baseCovered),
            containerColor = Color.Transparent,
            contentColor = scheme.onBackground,
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 5.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnimatedVisibility(
                        visible = vm.currentTrack != null,
                        enter = when (vm.animationPreference) {
                            AnimationPreference.OFF -> EnterTransition.None
                            AnimationPreference.REDUCED -> fadeIn(tween(90)) + slideInVertically(tween(90)) { it / 4 }
                            AnimationPreference.FULL -> fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 3 }
                        },
                        exit = when (vm.animationPreference) {
                            AnimationPreference.OFF -> ExitTransition.None
                            AnimationPreference.REDUCED -> fadeOut(tween(80)) + slideOutVertically(tween(80)) { it / 5 }
                            AnimationPreference.FULL -> fadeOut(tween(130)) + slideOutVertically(tween(180)) { it / 4 }
                        }
                    ) {
                        MiniPlayer(vm = vm, onOpen = { showPlayer = true })
                    }
                    if (vinylActive) {
                        VinylNavigationBar(
                            palette = vinylPalette,
                            selectedTab = tab,
                            onHome = { tab = TAB_HOME; collectionPath = "" },
                            onLibrary = { tab = TAB_LIBRARY; collectionPath = "" },
                            onSearch = { tab = TAB_LIBRARY; collectionPath = ""; focusLibrarySearch = true }
                        )
                    } else {
                        FloatingNavigationBar(
                            selectedTab = tab,
                            onHome = { tab = TAB_HOME; collectionPath = "" },
                            onLibrary = { tab = TAB_LIBRARY; collectionPath = "" },
                            onSearch = { tab = TAB_LIBRARY; collectionPath = ""; focusLibrarySearch = true }
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    when (vm.animationPreference) {
                        AnimationPreference.OFF -> EnterTransition.None togetherWith ExitTransition.None
                        AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInHorizontally(tween(100)) { it / 20 } togetherWith
                            fadeOut(tween(80)) + slideOutHorizontally(tween(80)) { -it / 24 }
                        AnimationPreference.FULL -> fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 14 } togetherWith
                            fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { -it / 18 }
                    }
                },
                label = "main-screen-transition"
            ) { destination ->
                when (destination) {
                    TAB_HOME -> HomeScreen(
                        vm = vm,
                        hasPermission = hasPermission,
                        padding = padding,
                        onRequestPermission = onRequestPermission,
                        onOpenSystemSettings = onOpenSystemSettings,
                        onOpenSettings = { tab = TAB_SETTINGS; collectionPath = "" },
                        onOpenLibrary = { tab = TAB_LIBRARY },
                        onOpenCollection = { kind, key -> openCollection(kind, key) }
                    )
                    TAB_LIBRARY -> LibraryScreen(
                        vm, hasPermission, padding, onRequestPermission, onOpenSystemSettings,
                        onOpenSettings = { tab = TAB_SETTINGS },
                        onOpenArtist = { name -> openCollection(KIND_ARTIST, MusicGroups.artistKey(name)) },
                        focusSearch = focusLibrarySearch,
                        onSearchHandled = { focusLibrarySearch = false }
                    )
                    else -> SettingsScreen(
                        vm,
                        hasPermission,
                        padding,
                        onOpenEqualizer = { showEqualizer = true },
                        isOverlayVisible = showEqualizer || showLyrics || showQueue || showPlayer
                    )
                }
            }

            var lastRoute by remember { mutableStateOf("") }
            LaunchedEffect(currentRoute) { if (currentRoute != null) lastRoute = currentRoute }
            val routeToShow = currentRoute ?: lastRoute
            AnimatedVisibility(
                visible = currentRoute != null,
                enter = when (vm.animationPreference) {
                    AnimationPreference.OFF -> EnterTransition.None
                    AnimationPreference.REDUCED -> fadeIn(tween(100))
                    AnimationPreference.FULL -> fadeIn(tween(240)) + androidx.compose.animation.scaleIn(tween(240), initialScale = 0.96f)
                },
                exit = when (vm.animationPreference) {
                    AnimationPreference.OFF -> ExitTransition.None
                    AnimationPreference.REDUCED -> fadeOut(tween(90))
                    AnimationPreference.FULL -> fadeOut(tween(170)) + androidx.compose.animation.scaleOut(tween(170), targetScale = 0.98f)
                }
            ) {
                val userList = routeToShow.startsWith(KIND_USER_LIST)
                val content = if (routeToShow.isNotEmpty() && !userList) rememberCollectionContent(vm, routeToShow) else null
                Box(Modifier.fillMaxSize().themedBackground().captureAllTouches()) {
                    if (userList) {
                        // Las listas propias son destinos de la misma navegación: conservan mini reproductor, barra y «Atrás».
                        val id = routeToShow.substringAfter("::")
                        if (vm.playlists.any { it.id == id }) {
                            PlaylistRoute(vm, routeToShow.substringBefore("::"), id, padding,
                                onOpen = { kind, key -> openCollection(kind, key) }, onBack = { closeCollection() })
                        } else {
                            LaunchedEffect(routeToShow) { closeCollection() }
                        }
                    } else if (content != null) {
                        CollectionScreen(vm, content, padding, onBack = { closeCollection() },
                            onOpenCollection = { kind, key -> openCollection(kind, key) })
                    } else {
                        LaunchedEffect(routeToShow) { closeCollection() }
                    }
                }
            }
            }
        }
        }

        OverlayLayer(
            state = playerState,
            enter = when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInVertically(tween(100)) { it / 5 }
                AnimationPreference.FULL -> fadeIn(tween(260)) + slideInVertically(tween(260)) { it }
            },
            exit = when (vm.animationPreference) {
                AnimationPreference.OFF -> ExitTransition.None
                AnimationPreference.REDUCED -> fadeOut(tween(90)) + slideOutVertically(tween(90)) { it / 6 }
                AnimationPreference.FULL -> fadeOut(tween(220)) + slideOutVertically(tween(220)) { it }
            }
        ) {
            // El Canvas ya no sustituye al reproductor: lo integran PlayerScreen y OriginalPlayerScreen.
            if (vinylActive) {
                // La experiencia Vinyl sustituye al estilo de reproductor elegido (que se conserva sin tocar).
                VinylPlayerScreen(
                    vm = vm,
                    onClose = { showPlayer = false },
                    onOpenQueue = { showQueue = true },
                    onOpenLyrics = { lyricsFromPlayer = true; showPlayer = false; showLyrics = true },
                    onOpenEqualizer = { showEqualizer = true }
                )
            } else if (vm.playerStyle != "native" && vm.playerStyle != "original") {
                ImmersivePlayer(
                    vm = vm,
                    onClose = { showPlayer = false },
                    onOpenQueue = { showQueue = true },
                    onOpenLyrics = { lyricsFromPlayer = true; showPlayer = false; showLyrics = true },
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenCollection = { kind, key ->
                        showPlayer = false
                        openCollection(kind, key)
                    }
                )
            } else if (vm.playerStyle == "original") {
                OriginalPlayerScreen(
                    vm = vm,
                    onClose = { showPlayer = false },
                    onOpenQueue = { showQueue = true },
                    onOpenLyrics = { lyricsFromPlayer = true; showPlayer = false; showLyrics = true },
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenCollection = { kind, key ->
                        showPlayer = false
                        openCollection(kind, key)
                    }
                )
            } else {
                PlayerScreen(
                    vm = vm,
                    onClose = { showPlayer = false },
                    onOpenQueue = { showQueue = true },
                    onOpenLyrics = { lyricsFromPlayer = true; showPlayer = false; showLyrics = true },
                    onOpenEqualizer = { showEqualizer = true },
                    onOpenCollection = { kind, key ->
                        showPlayer = false
                        openCollection(kind, key)
                    }
                )
            }
        }

        OverlayLayer(
            state = queueState,
            enter = when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInHorizontally(tween(100)) { it / 5 }
                AnimationPreference.FULL -> fadeIn(tween(230)) + slideInHorizontally(tween(230)) { it }
            },
            exit = when (vm.animationPreference) {
                AnimationPreference.OFF -> ExitTransition.None
                AnimationPreference.REDUCED -> fadeOut(tween(90)) + slideOutHorizontally(tween(90)) { it / 6 }
                AnimationPreference.FULL -> fadeOut(tween(190)) + slideOutHorizontally(tween(190)) { it }
            }
        ) {
            QueueScreen(vm = vm, onBack = { showQueue = false })
        }

        OverlayLayer(
            state = lyricsState,
            enter = when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInHorizontally(tween(100)) { it / 5 }
                AnimationPreference.FULL -> fadeIn(tween(230)) + slideInHorizontally(tween(230)) { it }
            },
            exit = when (vm.animationPreference) {
                AnimationPreference.OFF -> ExitTransition.None
                AnimationPreference.REDUCED -> fadeOut(tween(90)) + slideOutHorizontally(tween(90)) { it / 6 }
                AnimationPreference.FULL -> fadeOut(tween(190)) + slideOutHorizontally(tween(190)) { it }
            }
        ) {
            LyricsScreen(vm = vm, onBack = closeLyrics)
        }

        OverlayLayer(
            state = equalizerState,
            enter = when (vm.animationPreference) {
                AnimationPreference.OFF -> EnterTransition.None
                AnimationPreference.REDUCED -> fadeIn(tween(100)) + slideInHorizontally(tween(100)) { it / 5 }
                AnimationPreference.FULL -> fadeIn(tween(230)) + slideInHorizontally(tween(230)) { it }
            },
            exit = when (vm.animationPreference) {
                AnimationPreference.OFF -> ExitTransition.None
                AnimationPreference.REDUCED -> fadeOut(tween(90)) + slideOutHorizontally(tween(90)) { it / 6 }
                AnimationPreference.FULL -> fadeOut(tween(190)) + slideOutHorizontally(tween(190)) { it }
            }
        ) {
            EqualizerScreen(onBack = { showEqualizer = false })
        }
    }
    }
}

@Composable
private fun FloatingNavigationBar(
    selectedTab: Int,
    onHome: () -> Unit,
    onLibrary: () -> Unit,
    onSearch: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.weight(1f).height(64.dp),
            shape = RoundedCornerShape(34.dp),
            color = scheme.surface.copy(alpha = 0.96f),
            shadowElevation = 15.dp,
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.fillMaxSize().themedSheen().padding(horizontal = 7.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FloatingNavigationItem(tr("Inicio"), PulsarIcons.Home, selectedTab == TAB_HOME, onHome, Modifier.weight(1f))
                FloatingNavigationItem(tr("Biblioteca"), PulsarIcons.LibraryMusic, selectedTab == TAB_LIBRARY, onLibrary, Modifier.weight(1f))
            }
        }

        Surface(
            modifier = Modifier.size(58.dp).clickable(onClick = onSearch),
            shape = CircleShape,
            color = scheme.surface.copy(alpha = 0.96f),
            shadowElevation = 15.dp,
            border = BorderStroke(1.dp, scheme.outline.copy(alpha = 0.45f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(PulsarIcons.Search, contentDescription = tr("Buscar"), tint = scheme.onBackground)
            }
        }
    }
}

@Composable
private fun FloatingNavigationItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .background(color = if (selected) scheme.primary.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
        Text(
            label,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
