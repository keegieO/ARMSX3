package com.armsx2.ui.home

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.armsx2.DiscIcons
import com.armsx2.EmuState
import com.armsx2.EnglishTitles
import com.armsx2.GameArt
import com.armsx2.GameInfo
import com.armsx2.MenuSfx
import com.armsx2.PlayTime
import com.armsx2.R
import com.armsx2.Thermals
import com.armsx2.config.Pocket6Boost
import com.armsx2.config.SettingsScope
import com.armsx2.i18n.str
import com.armsx2.navigation.AppRoute
import com.armsx2.navigation.SettingsCategory
import com.armsx2.navigation.UiNavigator
import com.armsx2.runtime.MainActivityRuntime
import com.armsx2.ui.common.EmptyState
import com.armsx2.ui.common.LibraryStatusCluster
import com.armsx2.ui.common.PadInput
import com.armsx2.ui.xmb.XmbMode
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Deck: the Pocket 6 Edition's own home screen, in place of the ARMSX3 library. On by default. */
object DeckMode {
    private const val Key = "ui.deck.active"

    // Lazy: the preferences exist only once the runtime has started.
    private val on: MutableState<Boolean> by lazy {
        mutableStateOf(MainActivityRuntime.prefs.getBoolean(Key, true))
    }

    val active: Boolean get() = on.value

    /** Deck is what the home screen shows. XMB mode comes before it. */
    val shown: Boolean get() = active && !XmbMode.active.value

    fun set(value: Boolean) {
        on.value = value
        MainActivityRuntime.prefs.edit { putBoolean(Key, value) }
    }

    /** Behind the pictures, and the dark writing on light buttons. */
    val Background = Color(0xFF0A0D13)
}

/** The controller on the Deck screen. [HomeInputController] hands it the presses. */
internal object DeckInput {
    val focus = mutableStateOf(DeckFocus())

    var shape = DeckShape()
    var railActions: List<() -> Unit> = emptyList()
    var heroActions: List<() -> Unit> = emptyList()
    var headerActions: List<() -> Unit> = emptyList()

    /** The games were put in last-played order once. After that the order is the player's. */
    var ordered = false

    fun reset() {
        focus.value = focus.value.onGames()
    }

    /** Away from the games the selector shows only while the pad is in use, so the press that brings
     *  it back only shows it. The chosen game is always marked. */
    private fun onlyShows() = PadInput.justActivated && !focus.value.isOnGames

    fun move(viewModel: HomeViewModel, dx: Int, dy: Int): Boolean {
        if (onlyShows()) return true
        go(viewModel) { it.moved(dx, dy, shape) }
        return true
    }

    /** Several games at a time (L1 and R1): a shelf's worth, or two rows. */
    fun page(viewModel: HomeViewModel, direction: Int): Boolean {
        if (shape.games == 0) return true
        go(viewModel) {
            val to = it.game + direction * if (it.library) shape.columns * 2 else 5
            it.onGames().copy(game = to.coerceIn(0, shape.games - 1))
        }
        return true
    }

    /** Home, or All games. */
    fun open(viewModel: HomeViewModel, library: Boolean) = go(viewModel) { it.opened(library) }

    private inline fun go(viewModel: HomeViewModel, change: (DeckFocus) -> DeckFocus) {
        val from = focus.value.copy(game = viewModel.state.value.selectedIndex)
        val to = change(from)
        focus.value = to
        when {
            // A search belongs to All games: Home always has every game.
            from.library && !to.library && viewModel.state.value.query.isNotEmpty() -> viewModel.setQuery("")
            to.game != from.game -> viewModel.setSelection(to.game)
        }
        if (to != from) MenuSfx.play(MenuSfx.Event.NAV)
    }

    fun confirm(viewModel: HomeViewModel): Boolean {
        if (onlyShows()) return true
        MenuSfx.play(MenuSfx.Event.SELECT)
        val at = focus.value
        when (at.zone) {
            DeckZone.Rail -> railActions.getOrNull(at.rail)?.invoke()
            DeckZone.Actions -> heroActions.getOrNull(at.action)?.invoke()
            DeckZone.Header -> headerActions.getOrNull(at.header)?.invoke()
            DeckZone.Shelf, DeckZone.Grid -> {
                val game = viewModel.selectedGame()
                val state = viewModel.state.value
                if (game != null) play(viewModel, game)
                else if (state.initialized && state.query.isBlank()) MainActivityRuntime.reopenSetup()
            }
        }
        return true
    }

    fun play(viewModel: HomeViewModel, game: GameInfo) {
        viewModel.launch(game)
        // Starting a game moves it to the front of last-played order: stay on it.
        val at = viewModel.state.value.visibleGames.indexOfFirst { it.uri == game.uri }
        if (at >= 0) viewModel.setSelection(at)
    }

    /** B: to the games, then from All games to Home. False when there is nowhere further back. */
    fun back(viewModel: HomeViewModel?): Boolean {
        val at = focus.value
        when {
            !at.isOnGames -> focus.value = at.onGames()
            at.library && viewModel != null -> open(viewModel, library = false)
            else -> return false
        }
        return true
    }
}

private val Ink = Color(0xFF0A0C10)
private val Dim = Color.White.copy(alpha = 0.74f)
private val Glass = Color.White.copy(alpha = 0.17f)
private val Hot = Color(0xFFFFB454)
private val CoverCorner = 9.dp
private val GridGap = 14.dp

/** Room left of the covers for the chosen one's frame. The words line up with the covers. */
private val Edge = 8.dp
private val SideRoom = 28.dp

/** The size of the art server's covers. */
private const val CoverAspect = 260f / 300f

/** How much larger the chosen cover on the shelf is. */
private const val Grown = 1.15f

@Composable
internal fun DeckHome(
    state: HomeUiState,
    viewModel: HomeViewModel,
    onOpenMenu: () -> Unit,
    onSearch: () -> Unit,
    onMore: () -> Unit,
    onGameMenu: (GameInfo) -> Unit,
    /** The library's own menu, which hangs from the button it is drawn in. */
    moreMenu: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val game = state.visibleGames.getOrNull(state.selectedIndex)
    val focus = DeckInput.focus.value
    val pad = PadInput.active.value

    LaunchedEffect(viewModel) {
        if (DeckInput.ordered) return@LaunchedEffect
        DeckInput.ordered = true
        if (viewModel.state.value.sort == HomeSort.Title) viewModel.setSort(HomeSort.RecentlyPlayed)
    }
    BackHandler(enabled = focus.library) { DeckInput.open(viewModel, library = false) }

    val cover: Any? = if (game == null) null else libraryCustomCover(game) ?: game.coverModel
    val artVersion = GameArt.version.intValue
    val ready = MainActivityRuntime.nativeReady.value
    val screen = LocalWindowInfo.current.containerSize
    // A running game gets the memory, and the core to itself.
    val stopped = MainActivityRuntime.eState.value == EmuState.STOPPED
    LaunchedEffect(game?.uri, cover, artVersion, ready, screen, stopped) {
        if (stopped) DeckArt.show(context, game, cover, artVersion, ready, screen) else DeckArt.clear()
    }
    DisposableEffect(Unit) { onDispose { DeckArt.clear() } }

    val tint = DeckArt.shown.value?.accent ?: MaterialTheme.colorScheme.primary
    val accent = animateColorAsState(tint, tween(400), label = "deck-accent")

    // Left to right in any language, as the controller moves through it.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)),
        ) {
            val narrow = maxWidth < 640.dp
            val rail = if (narrow) 56.dp else 72.dp
            val tall = maxHeight
            val cell = 104.dp * com.armsx2.ui.UiScale.coverScale.value
            // Counted here and given to the grid as a fixed number, so the pad's Up and Down always
            // agree with what is drawn.
            val columns = ((maxWidth - rail - Edge - SideRoom + GridGap) / (cell + GridGap)).toInt().coerceAtLeast(2)
            SideEffect {
                DeckInput.shape = DeckShape(
                    columns = columns,
                    games = state.visibleGames.size,
                    rail = 6,
                    actions = if (game == null) 0 else if (boostKey(game) == null) 2 else 3,
                    header = 2,
                )
            }

            AnimatedContent(
                targetState = focus.library,
                transitionSpec = {
                    val from = if (targetState) 1 else -1
                    (fadeIn(tween(220)) + slideInVertically(tween(300, easing = FastOutSlowInEasing)) { from * it / 10 }) togetherWith
                        (fadeOut(tween(160)) + slideOutVertically(tween(300, easing = FastOutSlowInEasing)) { -from * it / 10 })
                },
                modifier = Modifier.fillMaxSize().padding(start = rail),
                label = "deck-view",
            ) { library ->
                Box(Modifier.fillMaxSize()) {
                    if (library) {
                        DeckLibrary(state, viewModel, columns, pad, focus, onMore, onGameMenu, moreMenu)
                    } else {
                        DeckFront(state, viewModel, tall, narrow, pad, focus, tint, accent, onGameMenu)
                    }
                }
            }

            DeckRail(viewModel, focus, pad, accent, rail, onSearch, onOpenMenu)
            DeckTop(accent, narrow, Modifier.align(Alignment.TopEnd))
            if (pad && game != null) DeckHints(focus, Modifier.align(Alignment.BottomEnd))
        }
    }
}

/** The white frame around what the controller is on, a little outside it. */
private fun Modifier.deckFrame(on: Boolean, corner: Dp): Modifier = if (!on) this else drawBehind {
    val out = 4.5.dp.toPx()
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(-out, -out),
        size = Size(size.width + out * 2, size.height + out * 2),
        cornerRadius = CornerRadius(corner.toPx() + out),
        style = Stroke(2.5.dp.toPx()),
    )
}

// ---- Rail, temperatures and button hints --------------------------------------------------------

private class DeckRailItem(@param:DrawableRes val icon: Int, val label: String, val action: () -> Unit)

@Composable
private fun BoxScope.DeckRail(
    viewModel: HomeViewModel,
    focus: DeckFocus,
    pad: Boolean,
    accent: State<Color>,
    width: Dp,
    onSearch: () -> Unit,
    onOpenMenu: () -> Unit,
) {
    val items = listOf(
        DeckRailItem(R.drawable.ic_deck_home, str("deck.home")) { DeckInput.open(viewModel, library = false) },
        DeckRailItem(R.drawable.ic_deck_games, str("deck.allGames")) { DeckInput.open(viewModel, library = true) },
        DeckRailItem(R.drawable.ic_deck_search, str("games.search.placeholder")) {
            DeckInput.open(viewModel, library = true)
            onSearch()
        },
        DeckRailItem(R.drawable.ic_deck_trophy, str("trophies.title")) { UiNavigator.navigate(AppRoute.Trophies) },
        DeckRailItem(R.drawable.ic_deck_settings, str("action.appSettings")) { UiNavigator.navigate(AppRoute.Settings()) },
        DeckRailItem(R.drawable.ic_deck_menu, str("games.overflow.openNavigation"), onOpenMenu),
    )
    SideEffect { DeckInput.railActions = items.map { it.action } }

    Column(
        Modifier.align(Alignment.CenterStart).width(width),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items.forEachIndexed { index, item ->
            val current = index == if (focus.library) 1 else 0
            Box(
                Modifier.fillMaxWidth().then(
                    if (current) Modifier.drawBehind {
                        val bar = Size(3.dp.toPx(), 15.dp.toPx())
                        drawRoundRect(accent.value, Offset(3.dp.toPx(), (size.height - bar.height) / 2), bar, CornerRadius(bar.width))
                    } else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                DeckIconButton(
                    item.icon,
                    item.label,
                    bright = current,
                    focused = pad && focus.zone == DeckZone.Rail && index == focus.rail,
                    onClick = item.action,
                )
            }
        }
    }
}

@Composable
private fun DeckIconButton(@DrawableRes icon: Int, label: String, bright: Boolean, focused: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = label,
            tint = if (focused) Ink else if (bright) Color.White else Dim,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun DeckTop(accent: State<Color>, narrow: Boolean, modifier: Modifier) {
    val now = temps()
    Row(
        modifier.padding(top = 16.dp, end = SideRoom),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeckDial(str("deck.temp.cpu"), now.cpu, 100, HotChip, accent)
        if (!narrow) {
            DeckDial(str("deck.temp.gpu"), now.gpu, 100, HotChip, accent)
            DeckDial(str("deck.temp.battery"), now.battery, 60, HotBattery, accent)
        }
        Box(Modifier.size(1.dp, 18.dp).background(Color.White.copy(alpha = 0.28f)))
        // The clock and battery write in the theme's text colour, which a light theme makes dark.
        MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(onSurface = Color.White)) {
            LibraryStatusCluster(compact = true)
        }
    }
}

/** A temperature: a dial that fills towards [full], and goes orange from [hot] up. */
@Composable
private fun DeckDial(label: String, degrees: Int?, full: Int, hot: Int, accent: State<Color>) {
    val warm = degrees != null && degrees >= hot
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(20.dp)) {
            val line = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round)
            val inset = Offset(line.width / 2, line.width / 2)
            val round = Size(size.width - line.width, size.height - line.width)
            drawArc(Color.White.copy(alpha = 0.22f), 140f, 260f, false, inset, round, style = line)
            if (degrees != null) {
                val part = (degrees.toFloat() / full).coerceIn(0f, 1f)
                drawArc(if (warm) Hot else accent.value, 140f, 260f * part, false, inset, round, style = line)
            }
        }
        Text(
            degrees?.let { "$it\u00B0" } ?: "\u2013",
            color = if (warm) Hot else Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(label, color = Dim, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun DeckHints(focus: DeckFocus, modifier: Modifier) {
    val hints = when (focus.zone) {
        DeckZone.Shelf -> listOf("A" to str("deck.play"), "X" to str("deck.hint.settings"), "Y" to str("deck.hint.options"))
        DeckZone.Grid -> listOf("A" to str("deck.play"), "B" to str("deck.home"), "Y" to str("deck.hint.options"))
        else -> listOf("A" to str("deck.hint.select"), "B" to str("deck.hint.back"))
    }
    Row(
        modifier.padding(end = SideRoom, bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        hints.forEach { (button, does) ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text(button, color = Ink, fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
                }
                Text(does, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---- Home: the chosen game over its own picture, and the shelf ----------------------------------

@Composable
private fun BoxScope.DeckFront(
    state: HomeUiState,
    viewModel: HomeViewModel,
    tall: Dp,
    narrow: Boolean,
    pad: Boolean,
    focus: DeckFocus,
    tint: Color,
    accent: State<Color>,
    onGameMenu: (GameInfo) -> Unit,
) {
    val game = state.visibleGames.getOrNull(state.selectedIndex)
    // The firmware compile first, as in the library: titles and covers wait on it.
    val busy = com.armsx2.FirmwareCompile.progress.value?.let(com.armsx2.FirmwareCompile::headerLine)
        ?: if (state.scanning) str("games.scanningRoms") else null
    if (busy != null) {
        Text(
            busy,
            color = Dim,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = Edge, top = 19.dp).fillMaxWidth(if (narrow) 0.4f else 0.42f),
        )
    }

    if (game == null) {
        DeckNoGames(state, accent)
        return
    }

    DeckHero(
        game = game,
        viewModel = viewModel,
        focused = if (pad && focus.zone == DeckZone.Actions) focus.action else -1,
        tint = tint,
        accent = accent,
        onOptions = { onGameMenu(game) },
        modifier = Modifier.padding(start = Edge, top = tall * 0.155f).fillMaxWidth(if (narrow) 0.94f else 0.60f),
    )

    val coverHeight = (tall * 0.27f * com.armsx2.ui.UiScale.coverScale.value).coerceIn(84.dp, maxOf(84.dp, tall * 0.31f))
    DeckShelf(
        state = state,
        viewModel = viewModel,
        coverHeight = coverHeight,
        framed = !pad || focus.zone == DeckZone.Shelf,
        onGameMenu = onGameMenu,
        modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 42.dp),
    )
}

@Composable
private fun BoxScope.DeckNoGames(state: HomeUiState, accent: State<Color>) {
    if (!state.initialized) {
        CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent.value)
        return
    }
    val setup = state.query.isBlank()
    EmptyState(
        title = if (setup) str("games.empty.noFolders.title") else str("games.search.placeholder"),
        message = if (setup) str("games.empty.noFolders.body") else str("games.search.hint"),
        actionLabel = if (setup) str("games.toolbar.setup") else null,
        onAction = if (setup) MainActivityRuntime::reopenSetup else null,
        modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(end = SideRoom).height(240.dp),
    )
}

/** The key a game's own settings are kept under, or null for one that has none yet (a package). */
private fun boostKey(game: GameInfo): String? =
    game.settingsKey?.takeIf { it.isNotBlank() && !game.extension.equals("pkg", ignoreCase = true) }

@Composable
private fun DeckHero(
    game: GameInfo,
    viewModel: HomeViewModel,
    focused: Int,
    tint: Color,
    accent: State<Color>,
    onOptions: () -> Unit,
    modifier: Modifier,
) {
    val key = boostKey(game)
    var changes by remember(game.uri) { mutableIntStateOf(0) }
    var notice by remember(game.uri) { mutableStateOf(false) }
    val mode = remember(key, changes) {
        if (key == null) Pocket6Boost.Mode.DEFAULT else Pocket6Boost.mode(SettingsScope.Game, key)
    }
    val everyGame = remember(changes) { Pocket6Boost.mode(SettingsScope.Global, null) }
    LaunchedEffect(game.uri, changes) {
        if (changes == 0) return@LaunchedEffect
        notice = true
        delay(3_500)
        notice = false
    }

    val play: () -> Unit = { DeckInput.play(viewModel, game) }
    val boost: () -> Unit = {
        // Set by hand to something else: show it rather than write over it.
        if (mode == Pocket6Boost.Mode.CUSTOM) {
            UiNavigator.navigate(AppRoute.Settings(SettingsCategory.Performance, game))
        } else if (key != null) {
            Pocket6Boost.set(
                SettingsScope.Game,
                key,
                when (mode) {
                    Pocket6Boost.Mode.DEFAULT -> Pocket6Boost.Mode.ON
                    Pocket6Boost.Mode.ON -> Pocket6Boost.Mode.OFF
                    else -> Pocket6Boost.Mode.DEFAULT
                },
            )
            changes++
        }
    }
    val actions = if (key == null) listOf(play, onOptions) else listOf(play, boost, onOptions)
    SideEffect { DeckInput.heroActions = actions }

    val boostText = when (mode) {
        Pocket6Boost.Mode.ON -> str("common.on")
        Pocket6Boost.Mode.OFF -> str("common.off")
        Pocket6Boost.Mode.CUSTOM -> str("deck.boost.custom")
        // Nothing set for this game, so it follows the switch for every game.
        Pocket6Boost.Mode.DEFAULT ->
            if (everyGame == Pocket6Boost.Mode.ON) str("deck.boost.autoOn") else str("deck.boost.auto")
    }
    val boostOn = mode == Pocket6Boost.Mode.ON ||
        mode == Pocket6Boost.Mode.DEFAULT && everyGame == Pocket6Boost.Mode.ON

    val title = game.displayTitle(EnglishTitles.enabled.value)
    val size = if (title.length <= 14) 48 else if (title.length <= 26) 38 else 30

    Column(modifier) {
        Text(
            title,
            color = Color.White,
            fontSize = size.sp,
            lineHeight = (size * 1.04f).sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (notice) str("deck.boost.hint") else playedLine(game),
            color = Color.White.copy(alpha = 0.86f),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DeckButton(focused == 0, play, Modifier.drawBehind { drawRect(accent.value) }) {
                Icon(painterResource(R.drawable.ic_deck_play), contentDescription = null, tint = Ink, modifier = Modifier.size(19.dp))
                Text(str("deck.play"), color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (key != null) {
                DeckButton(focused == 1, boost, Modifier.background(Glass)) {
                    Icon(
                        painterResource(R.drawable.ic_deck_boost),
                        contentDescription = null,
                        tint = if (boostOn) tint else Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(str("deck.boost"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(boostText, color = Dim, fontSize = 15.sp, maxLines = 1)
                }
            }
            DeckButton(focused == actions.lastIndex, onOptions, Modifier.background(Glass)) {
                Icon(
                    painterResource(R.drawable.ic_deck_more),
                    contentDescription = str("deck.hint.options"),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** "Played 14h 5m · Yesterday", or that it has not been played. */
@Composable
private fun playedLine(game: GameInfo): String {
    PlayTime.revision.value
    val seconds = PlayTime.playedSeconds(game.serial)
    val last = PlayTime.lastPlayedMillis(game.serial)
    val time = if (seconds >= 60) str("deck.played").format(PlayTime.formatPlayed(seconds)) else null
    val day = if (last > 0L) {
        DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS).toString()
    } else {
        null
    }
    return listOfNotNull(time, day).joinToString("  \u00B7  ").ifEmpty { str("deck.notPlayed") }
}

@Composable
private fun DeckButton(focused: Boolean, onClick: () -> Unit, fill: Modifier, content: @Composable RowScope.() -> Unit) {
    val height = 44.dp
    Row(
        Modifier
            .deckFrame(focused, height / 2)
            .clip(CircleShape)
            .then(fill)
            .clickable(onClick = onClick)
            .height(height)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun DeckShelf(
    state: HomeUiState,
    viewModel: HomeViewModel,
    coverHeight: Dp,
    framed: Boolean,
    onGameMenu: (GameInfo) -> Unit,
    modifier: Modifier,
) {
    val selected = state.selectedIndex
    // The chosen game second, so the one before it can be seen.
    val first = (selected - 1).coerceAtLeast(0)
    val row = rememberLazyListState(initialFirstVisibleItemIndex = first)
    LaunchedEffect(row, first, state.visibleGames) { row.animateScrollToItem(first) }

    LazyRow(
        state = row,
        modifier = modifier.fillMaxWidth().height(coverHeight * Grown + 8.dp),
        contentPadding = PaddingValues(start = Edge, end = SideRoom + coverHeight * (Grown - 1f)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        items(
            count = state.visibleGames.size,
            key = { state.visibleGames[it].uri.toString() },
            contentType = { "game" },
        ) { index ->
            val item = state.visibleGames[index]
            // The chosen cover grows from its lower left corner and the ones after it move over.
            // Both are read while drawing, so nothing is measured again as they move.
            val grown = animateFloatAsState(if (index == selected) Grown else 1f, tween(220, easing = FastOutSlowInEasing), label = "deck-grow")
            val over = animateFloatAsState(if (index > selected) Grown - 1f else 0f, tween(220, easing = FastOutSlowInEasing), label = "deck-over")
            DeckTile(
                game = item,
                selected = index == selected,
                framed = index == selected && framed,
                onClick = { touched(viewModel, item, index) },
                onDetails = {
                    viewModel.setSelection(index)
                    onGameMenu(item)
                },
                modifier = Modifier.height(coverHeight).width(coverHeight * CoverAspect).graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 1f)
                    scaleX = grown.value
                    scaleY = grown.value
                    translationX = over.value * size.width
                },
            )
        }
    }
}

/** The first touch picks a game, so its picture and buttons show. A second one starts it. */
private fun touched(viewModel: HomeViewModel, game: GameInfo, index: Int) {
    DeckInput.reset()
    if (viewModel.state.value.selectedIndex == index) DeckInput.play(viewModel, game)
    else viewModel.setSelection(index)
}

// ---- All games ----------------------------------------------------------------------------------

@Composable
private fun DeckLibrary(
    state: HomeUiState,
    viewModel: HomeViewModel,
    columns: Int,
    pad: Boolean,
    focus: DeckFocus,
    onMore: () -> Unit,
    onGameMenu: (GameInfo) -> Unit,
    moreMenu: @Composable () -> Unit,
) {
    val refresh: () -> Unit = viewModel::refresh
    SideEffect { DeckInput.headerActions = listOf(refresh, onMore) }
    val onHeader = if (pad && focus.zone == DeckZone.Header) focus.header else -1
    val game = state.visibleGames.getOrNull(state.selectedIndex)

    Column(Modifier.fillMaxSize().padding(top = 52.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = Edge, end = SideRoom - 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (state.query.isNotBlank()) "\u201C${state.query.trim()}\u201D" else state.categoryFilter ?: str("deck.allGames"),
                color = Color.White,
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                if (state.scanning) str("games.scanningRoms")
                else if (state.visibleGames.size == 1) str("deck.countOne")
                else str("deck.count").format(state.visibleGames.size),
                color = Dim,
                fontSize = 13.sp,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            // The chosen game's name, as the covers do not all have one that can be read.
            Text(
                game?.displayTitle(EnglishTitles.enabled.value).orEmpty(),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 6.dp),
            )
            DeckIconButton(R.drawable.ic_deck_refresh, str("games.card.refresh"), bright = false, focused = onHeader == 0, onClick = refresh)
            Box {
                DeckIconButton(R.drawable.ic_deck_more, str("games.toolbar.more"), bright = false, focused = onHeader == 1, onClick = onMore)
                moreMenu()
            }
        }
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (state.visibleGames.isEmpty()) {
                DeckNoGames(state, remember { mutableStateOf(Color.White) })
            } else {
                DeckGrid(state, viewModel, columns, framed = !pad || focus.zone == DeckZone.Grid, onGameMenu = onGameMenu)
            }
        }
    }
}

@Composable
private fun DeckGrid(
    state: HomeUiState,
    viewModel: HomeViewModel,
    columns: Int,
    framed: Boolean,
    onGameMenu: (GameInfo) -> Unit,
) {
    // Opens where the chosen game is.
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = (state.selectedIndex / columns - 1).coerceAtLeast(0) * columns,
    )
    KeepSelectionInView(gridState, state.selectedIndex)
    StickScroll(gridState)

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Edge, end = SideRoom, top = 12.dp, bottom = 46.dp),
        horizontalArrangement = Arrangement.spacedBy(GridGap),
        verticalArrangement = Arrangement.spacedBy(GridGap),
    ) {
        items(
            count = state.visibleGames.size,
            key = { state.visibleGames[it].uri.toString() },
            contentType = { "game" },
        ) { index ->
            val item = state.visibleGames[index]
            val selected = index == state.selectedIndex
            val grown = animateFloatAsState(if (selected && framed) 1.04f else 1f, tween(160, easing = FastOutSlowInEasing), label = "deck-tile")
            DeckTile(
                game = item,
                selected = selected,
                framed = selected && framed,
                onClick = { touched(viewModel, item, index) },
                onDetails = {
                    viewModel.setSelection(index)
                    onGameMenu(item)
                },
                modifier = Modifier.fillMaxWidth().aspectRatio(CoverAspect).graphicsLayer {
                    scaleX = grown.value
                    scaleY = grown.value
                },
            )
        }
    }
}

/** Scroll only as far as the chosen game needs, so moving inside a screenful does not shift it. */
@Composable
private fun KeepSelectionInView(gridState: LazyGridState, selected: Int) {
    LaunchedEffect(gridState, selected) {
        val info = gridState.layoutInfo
        if (info.visibleItemsInfo.isEmpty()) return@LaunchedEffect
        val item = info.visibleItemsInfo.firstOrNull { it.index == selected }
        if (item == null) {
            gridState.animateScrollToItem(selected)
            return@LaunchedEffect
        }
        val top = item.offset.y
        val bottom = top + item.size.height
        val end = info.viewportEndOffset - info.afterContentPadding
        val by = when {
            top < 0 -> top
            bottom > end -> bottom - end
            else -> 0
        }
        if (by != 0) gridState.animateScrollBy(by.toFloat(), tween(180, easing = FastOutSlowInEasing))
    }
}

/** The right stick. Frames are asked for only while it is held over, not all the time. */
@Composable
private fun StickScroll(gridState: LazyGridState) {
    val held by remember { derivedStateOf { abs(HomeInputController.scrollVelocity.floatValue) > 0.08f } }
    val pxPerSecond = with(LocalDensity.current) { 1500.dp.toPx() }
    LaunchedEffect(gridState, held, pxPerSecond) {
        if (!held) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - last).coerceAtMost(50_000_000L) / 1_000_000_000f
            last = now
            gridState.scrollBy(HomeInputController.scrollVelocity.floatValue * pxPerSecond * seconds)
        }
    }
}

// ---- Covers -------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DeckTile(
    game: GameInfo,
    selected: Boolean,
    framed: Boolean,
    onClick: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier
            .deckFrame(framed, CoverCorner)
            .clip(RoundedCornerShape(CoverCorner))
            .drawWithContent {
                drawContent()
                // The others stand back a little.
                if (!selected) drawRect(DeckMode.Background.copy(alpha = 0.24f))
            }
            .combinedClickable(onClick = onClick, onLongClick = onDetails),
    ) {
        DeckCover(game, game.displayTitle(EnglishTitles.enabled.value))
        LibraryCoverBadges(game)
    }
}

/** A game's cover, then its disc's own icon, then its name. One image view with no nested layout
 *  pass, which is what keeps a long grid smooth while it scrolls. */
@Composable
private fun DeckCover(game: GameInfo, title: String) {
    val context = LocalContext.current
    val custom = libraryCustomCover(game)
    val icons = DiscIcons.version.intValue
    val art = GameArt.version.intValue
    val models = remember(game, custom, icons, art) {
        if (custom != null) listOf<Any>(custom) else listOfNotNull(game.coverModel, game.discIconFile).distinct()
    }
    var attempt by remember(models) { mutableIntStateOf(0) }
    var loaded by remember(models) { mutableStateOf(false) }
    val model = models.getOrNull(attempt)

    Box(Modifier.fillMaxSize().background(Color(0xFF151A23)), contentAlignment = Alignment.Center) {
        if (!loaded) {
            Text(
                title,
                color = Dim,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp),
            )
        }
        if (model != null) {
            val request = remember(model, icons, art) {
                ImageRequest.Builder(context)
                    .data(model)
                    // A game's icon can be replaced under the same name.
                    .setParameter("icon", icons * 31 + art)
                    .size(360, 500)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                // A disc's own icon is wide, and would lose its name at the sides.
                contentScale = if (model == game.discIconFile) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true },
                onError = { attempt++ },
            )
        }
    }
}

// ---- Temperatures -------------------------------------------------------------------------------

/** Whole degrees, or null without a reading. Equal readings redraw nothing. */
private data class DeckTemps(val cpu: Int?, val gpu: Int?, val battery: Int?)

private fun currentTemps(): DeckTemps {
    fun whole(value: Float) = if (value == Thermals.NONE) null else value.toInt()
    return DeckTemps(whole(Thermals.cpu), whole(Thermals.gpu), whole(Thermals.battery))
}

@Composable
private fun temps(): DeckTemps {
    val context = LocalContext.current.applicationContext
    var now by remember { mutableStateOf(currentTemps()) }
    LaunchedEffect(context) {
        while (true) {
            // The in-game overlay's reader keeps these fresh unless it is switched off.
            if (!Thermals.osdEnabled.value) withContext(Dispatchers.IO) { Thermals.poll(context, 2_000) }
            now = currentTemps()
            delay(if (now.cpu == null && now.battery == null) 500 else 3_000)
        }
    }
    return now
}

/** Warm enough to be worth a look: the chip slows itself down somewhere above this. */
private const val HotChip = 85
private const val HotBattery = 43
