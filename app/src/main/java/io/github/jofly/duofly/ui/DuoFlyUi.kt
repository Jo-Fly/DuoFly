package io.github.jofly.duofly.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.jofly.duofly.AppContainer
import io.github.jofly.duofly.data.ShotStatus
import io.github.jofly.duofly.files.SortProgress
import io.github.jofly.duofly.files.StorageAccess
import io.github.jofly.duofly.ui.duplicates.DuplicatesScreen
import io.github.jofly.duofly.ui.duplicates.DuplicatesViewModel
import io.github.jofly.duofly.ui.edit.EditScreen
import io.github.jofly.duofly.ui.edit.EditViewModel
import io.github.jofly.duofly.ui.help.HelpScreen
import io.github.jofly.duofly.ui.inbox.InboxScreen
import io.github.jofly.duofly.ui.inbox.InboxViewModel
import io.github.jofly.duofly.ui.learn.LearnLinks
import io.github.jofly.duofly.ui.learn.LearnScreen
import io.github.jofly.duofly.ui.learn.LearnState
import io.github.jofly.duofly.ui.learn.LearnViewModel
import io.github.jofly.duofly.ui.search.SearchScreen
import io.github.jofly.duofly.ui.search.SearchViewModel
import io.github.jofly.duofly.ui.settings.SettingsScreen
import io.github.jofly.duofly.ui.settings.SettingsViewModel
import io.github.jofly.duofly.ui.shots.IgnoredScreen
import io.github.jofly.duofly.ui.shots.PileViewModel
import io.github.jofly.duofly.ui.shots.ShotScreen
import io.github.jofly.duofly.ui.shots.ShotViewModel
import io.github.jofly.duofly.ui.shots.ShotsScreen
import io.github.jofly.duofly.ui.shots.ShotsViewModel
import io.github.jofly.duofly.ui.shots.TrashScreen
import io.github.jofly.duofly.ui.theme.DuoFlyTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable private data object LearnRoute
@Serializable private data object ShotsRoute
@Serializable private data class SearchRoute(val text: String = "")
@Serializable private data class ShotRoute(val id: Long)
@Serializable private data class EditRoute(val id: Long)
@Serializable private data object InboxRoute
@Serializable private data object DuplicatesRoute
@Serializable private data object TrashRoute
@Serializable private data object SettingsRoute
@Serializable private data object IgnoredRoute
@Serializable private data object HelpRoute

@Composable
fun DuoFlyUi(app: AppContainer, learn: LearnViewModel, wantsSettings: Boolean, onSettingsShown: () -> Unit) {
    val state by learn.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var hasAccess by remember { mutableStateOf(StorageAccess.isGranted(context)) }
    // Die Freigabe kann man in den Einstellungen jederzeit geben und wieder nehmen.
    LifecycleResumeEffect(Unit) {
        val isGranted = StorageAccess.isGranted(context)
        if (isGranted && !hasAccess) app.refresh()
        hasAccess = isGranted
        onPauseOrDispose { }
    }

    DuoFlyTheme((state as? LearnState.Ready)?.view?.language) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
            if (hasAccess) {
                Pages(app, learn, wantsSettings, onSettingsShown)
                NotificationRequest(app)
            } else {
                AccessScreen(
                    onGranted = {
                        hasAccess = true
                        app.refresh()
                    },
                )
            }
            // Über durchlaufenden Bildern bleiben die drei Navigationsknöpfe lesbar; bei Gesten ist die Höhe null.
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.tappableElement)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)),
            )
            MessageHost(app, Modifier.align(Alignment.BottomCenter))
            QuestionHost(app)
        }
    }
}

@Composable
private fun Pages(app: AppContainer, learn: LearnViewModel, wantsSettings: Boolean, onSettingsShown: () -> Unit) {
    val nav = rememberNavController()
    val context = LocalContext.current.applicationContext
    val actions = remember { ShotActions(app) }
    val slide = MaterialTheme.motionScheme.slowSpatialSpec<IntOffset>()
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    NavHost(
        nav, startDestination = LearnRoute,
        enterTransition = { slideInHorizontally(slide) { it / 3 } + fadeIn(fade) },
        exitTransition = { slideOutHorizontally(slide) { -it / 8 } + fadeOut(fade) },
        popEnterTransition = { slideInHorizontally(slide) { -it / 8 } + fadeIn(fade) },
        popExitTransition = { slideOutHorizontally(slide) { it / 3 } + fadeOut(fade) },
    ) {
        composable<LearnRoute> { entry ->
            val page = nav.on(entry)
            val links = remember {
                LearnLinks(
                    shots = { page.go(ShotsRoute) },
                    search = { page.go(SearchRoute()) },
                    shot = { page.go(ShotRoute(it)) },
                    edit = { page.go(EditRoute(it)) },
                    inbox = { page.go(InboxRoute) },
                    duplicates = { page.go(DuplicatesRoute) },
                    trash = { page.go(TrashRoute) },
                    settings = { page.go(SettingsRoute) },
                    help = { page.go(HelpRoute) },
                )
            }
            LearnScreen(learn, actions, links)
        }
        composable<ShotsRoute> { entry ->
            val page = nav.on(entry)
            ShotsScreen(
                model { ShotsViewModel(app) }, actions, page::back,
                onOpen = { page.go(ShotRoute(it)) },
                onSearchAll = { page.go(SearchRoute(it)) },
            )
        }
        composable<SearchRoute> { entry ->
            val page = nav.on(entry)
            val text = entry.toRoute<SearchRoute>().text
            SearchScreen(model { SearchViewModel(app, createSavedStateHandle(), text) }, page::back) { page.go(ShotRoute(it)) }
        }
        composable<ShotRoute> { entry ->
            val page = nav.on(entry)
            val id = entry.toRoute<ShotRoute>().id
            ShotScreen(
                model { ShotViewModel(app, id) }, actions, page::back,
                onEdit = { page.go(EditRoute(it)) },
                onLearn = { nav.popBackStack<LearnRoute>(inclusive = false) },
                onOpen = { page.go(ShotRoute(it)) },
            )
        }
        composable<EditRoute> { entry ->
            val page = nav.on(entry)
            val id = entry.toRoute<EditRoute>().id
            EditScreen(model { EditViewModel(app, context, id) }, page::back)
        }
        composable<InboxRoute> { entry -> InboxScreen(model { InboxViewModel(app) }, nav.on(entry)::back) }
        composable<DuplicatesRoute> { entry ->
            val page = nav.on(entry)
            DuplicatesScreen(model { DuplicatesViewModel(app) }, actions, page::back) { page.go(ShotRoute(it)) }
        }
        composable<TrashRoute> { entry -> TrashScreen(model { PileViewModel(app, ShotStatus.TRASHED) }, actions, nav.on(entry)::back) }
        composable<SettingsRoute> { entry ->
            val page = nav.on(entry)
            SettingsScreen(
                model { SettingsViewModel(app) }, page::back,
                onIgnored = { page.go(IgnoredRoute) },
                onHelp = { page.go(HelpRoute) },
            )
        }
        composable<IgnoredRoute> { entry -> IgnoredScreen(model { PileViewModel(app, ShotStatus.IGNORED) }, actions, nav.on(entry)::back) }
        composable<HelpRoute> { entry -> HelpScreen(nav.on(entry)::back) }
    }

    LaunchedEffect(wantsSettings) {
        if (!wantsSettings) return@LaunchedEffect
        nav.navigate(SettingsRoute) { launchSingleTop = true }
        onSettingsShown()
    }
}

/**
 * Wege von einer Seite aus. Sie gelten nur, solange die Seite vorn ist: Ein zweiter schneller Tipp auf der
 * schon verlassenen zählt nicht, einer auf der gerade wieder erscheinenden sofort.
 */
private class PageLinks(private val nav: NavHostController, private val entry: NavBackStackEntry) {
    private val isFront get() = nav.currentBackStackEntry?.id == entry.id

    fun go(route: Any) {
        // Von einem Bild zum nächsten seiner Gruppe ist es dieselbe Seite, aber ein neuer Schritt.
        if (isFront) nav.navigate(route) { launchSingleTop = route !is ShotRoute }
    }

    fun back() {
        if (isFront) nav.popBackStack()
    }
}

private fun NavHostController.on(entry: NavBackStackEntry) = PageLinks(this, entry)

@Composable
private inline fun <reified T : ViewModel> model(crossinline create: CreationExtras.() -> T): T =
    viewModel(factory = viewModelFactory { initializer { create() } })

/** Fragt einmal, beim ersten großen Einsortieren: Da zeigt die Benachrichtigung, wie weit die App ist. */
@Composable
private fun NotificationRequest(app: AppContainer) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(app) {
        val memory = context.getSharedPreferences("fragen", Context.MODE_PRIVATE)
        if (memory.getBoolean(ASKED, false)) return@LaunchedEffect
        app.sorter.progress.first { it is SortProgress.Counted && it.left > AppContainer.WORTH_A_SERVICE }
        memory.edit().putBoolean(ASKED, true).apply()
        request.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

private const val ASKED = "benachrichtigung"

@Composable
private fun QuestionHost(app: AppContainer) {
    val question by app.questions.open.collectAsStateWithLifecycle()
    question?.let {
        ConfirmDialog(it.title, it.text, it.confirm, onConfirm = it.onConfirm, onDismiss = app.questions::close, other = it.other)
    }
}

@Composable
private fun MessageHost(app: AppContainer, modifier: Modifier) {
    val host = remember { SnackbarHostState() }
    LaunchedEffect(app) {
        // Eine neue Meldung verdrängt die alte, sonst liest man noch von vorhin.
        app.messages.all.collectLatest { message ->
            val duration = if (message.action != null) SnackbarDuration.Long else SnackbarDuration.Short
            val result = host.showSnackbar(message.text, message.action, duration = duration)
            if (result == SnackbarResult.ActionPerformed) app.scope.launch { message.onAction() }
        }
    }
    SnackbarHost(host, modifier.navigationBarsPadding().imePadding().padding(bottom = 100.dp))
}
