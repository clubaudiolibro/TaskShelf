package it.clubaudiolibro.taskshelf.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.UiState
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.ui.components.QuickAdd
import it.clubaudiolibro.taskshelf.ui.screens.CalendarScreen
import it.clubaudiolibro.taskshelf.ui.screens.ListScreen
import it.clubaudiolibro.taskshelf.ui.screens.ListsScreen
import it.clubaudiolibro.taskshelf.ui.screens.SearchScreen
import it.clubaudiolibro.taskshelf.ui.screens.SettingsScreen
import it.clubaudiolibro.taskshelf.ui.screens.TaskScreen
import it.clubaudiolibro.taskshelf.ui.screens.TodayScreen
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import kotlinx.coroutines.flow.collectLatest

object Routes {
    const val TODAY = "oggi"
    const val LISTS = "liste"
    const val CALENDAR = "calendario"
    const val SEARCH = "cerca"
    const val SETTINGS = "impostazioni"
    fun view(key: String) = if (key == Views.MY_DAY) TODAY else "vista/${Uri.encode(key)}"
    fun task(id: String) = "attivita/${Uri.encode(id)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(model: AppViewModel, state: UiState) {
    val data = state.data
    val today = state.today
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        // un messaggio nuovo prende subito il posto del vecchio
        model.messageFlow.collectLatest { message ->
            val result = snackbar.showSnackbar(
                message.text, message.undo?.let { "Annulla" },
                duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.let { undo -> model.change { undo() } }
        }
    }
    Surface(Modifier.fillMaxSize(), color = Shelf.colors.page.back, contentColor = Shelf.colors.page.ink) {
        if (data == null) return@Surface
        // null: oggi, anche quando a mezzanotte cambia
        var day by rememberSaveable { mutableStateOf<java.time.LocalDate?>(null) }
        var calendarDay by rememberSaveable { mutableStateOf(today) }
        var adding by rememberSaveable { mutableStateOf(false) }
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        val view = entry?.arguments?.getString("key")
        val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
        val open: (String) -> Unit = { nav.navigate(it) { launchSingleTop = true } }
        // da una lista all'altra senza accumulare pagine
        val switch: (String) -> Unit = { nav.navigate(it) { popUpTo("vista/{key}") { inclusive = true } } }

        Column {
            Box(Modifier.weight(1f)) {
                NavHost(nav, Routes.TODAY) {
                    composable(Routes.TODAY) { TodayScreen(model, data, today, day ?: today, { day = it.takeIf { d -> d != today } }, open) }
                    composable(Routes.LISTS) { ListsScreen(model, data, today, open) }
                    composable("vista/{key}") { ListScreen(model, data, today, it.arguments?.getString("key").orEmpty(), open, switch, back) }
                    composable("attivita/{id}") { TaskScreen(model, data, today, it.arguments?.getString("id").orEmpty(), back) }
                    composable(Routes.CALENDAR) { CalendarScreen(model, data, today, calendarDay, { calendarDay = it }, open) }
                    composable(Routes.SEARCH) { SearchScreen(model, data, today, open) }
                    composable(Routes.SETTINGS) { SettingsScreen(model, data, back) }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding())
            }
            val tab = when (route) {
                "vista/{key}" -> Routes.LISTS
                Routes.TODAY, Routes.LISTS, Routes.CALENDAR, Routes.SEARCH -> route
                else -> null
            }
            if (tab != null) BottomBar(tab, { nav.tab(it) }) { adding = true }
        }
        if (adding) ModalBottomSheet({ adding = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            // da Oggi va ne "Il mio giorno"; da un altro giorno, o dal calendario, prende quella data
            val target = if (route == Routes.TODAY && day == null) Views.MY_DAY else view ?: Views.ALL
            val due = when {
                route == Routes.CALENDAR -> calendarDay
                route == Routes.TODAY -> day
                view == Views.PLANNED -> today
                else -> null
            }
            QuickAdd(data, today, Views.listId(target), due, Modifier.padding(bottom = 16.dp)) { list, draft ->
                model.change { addTask(target, draft.title, today, list) { draft.applyTo(it, today) } }
            }
        }
        val requested by model.requested.collectAsStateWithLifecycle()
        LaunchedEffect(requested) {
            val wanted = requested ?: return@LaunchedEffect
            model.request(null)
            adding = false
            if (wanted == Routes.TODAY) { day = null; nav.popBackStack(Routes.TODAY, false) }
            else nav.navigate(wanted) { popUpTo(Routes.TODAY) }
        }
    }
}

private fun NavHostController.tab(route: String) {
    navigate(route) {
        popUpTo(Routes.TODAY)
        launchSingleTop = true
    }
}

@Composable
private fun BottomBar(current: String, onTab: (String) -> Unit, onAdd: () -> Unit) {
    val colors = Shelf.colors
    Column(Modifier.background(colors.page.back)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
        Row(Modifier.navigationBarsPadding().padding(horizontal = 8.dp).height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            Tab(Icons.Rounded.WbSunny, "Oggi", current == Routes.TODAY) { onTab(Routes.TODAY) }
            Tab(Icons.Rounded.Menu, "Liste", current == Routes.LISTS) { onTab(Routes.LISTS) }
            Surface(onAdd, Modifier.padding(horizontal = 6.dp).size(60.dp), shape = CircleShape, color = colors.accent, contentColor = colors.page.back) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Nuova attività", Modifier.size(30.dp)) }
            }
            Tab(Icons.Rounded.CalendarToday, "Calendario", current == Routes.CALENDAR) { onTab(Routes.CALENDAR) }
            Tab(Icons.Rounded.Search, "Cerca", current == Routes.SEARCH) { onTab(Routes.SEARCH) }
        }
    }
}

@Composable
private fun RowScope.Tab(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val color = if (on) Shelf.colors.page.ink else Shelf.colors.page.muted
    CompositionLocalProvider(LocalContentColor provides color) {
        Column(
            Modifier.weight(1f).height(68.dp).selectable(on, role = Role.Tab, onClick = onClick),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Icon(icon, null)
            Text(label, style = Shelf.nav.copy(fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold), maxLines = 1, softWrap = false)
        }
    }
}
