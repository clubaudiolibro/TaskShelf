package it.clubaudiolibro.taskshelf.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.AppViewModel
import it.clubaudiolibro.taskshelf.core.Dataset
import it.clubaudiolibro.taskshelf.core.Views
import it.clubaudiolibro.taskshelf.ui.Routes
import it.clubaudiolibro.taskshelf.ui.components.EmptyNote
import it.clubaudiolibro.taskshelf.ui.components.ScreenTitle
import it.clubaudiolibro.taskshelf.ui.components.TaskLine
import it.clubaudiolibro.taskshelf.ui.components.taskMeta
import it.clubaudiolibro.taskshelf.ui.theme.Shelf
import java.time.LocalDate

@Composable
fun SearchScreen(model: AppViewModel, data: Dataset, today: LocalDate, open: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(data, query) { Views.search(data, query) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item("titolo") { ScreenTitle("Cerca") }
        item("campo") {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = Shelf.margin).padding(bottom = 12.dp).focusRequester(focus),
                singleLine = true, shape = CircleShape, textStyle = Shelf.row,
                placeholder = { Text("Titolo, note, etichette") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Close, "Cancella") } },
            )
        }
        if (query.isNotBlank() && found.isEmpty()) item("vuoto") { EmptyNote("Nessun risultato.") }
        items(found, { it.id }) { task ->
            TaskLine(
                task, Shelf.colors.page, taskMeta(data, task, today, showList = true, showDue = true),
                onOpen = { open(Routes.task(task.id)) }, onDone = { model.toggleDone(task) },
                onStar = { model.edit(task) { it.copy(starred = !it.starred) } },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
