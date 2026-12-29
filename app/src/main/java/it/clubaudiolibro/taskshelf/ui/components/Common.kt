package it.clubaudiolibro.taskshelf.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.ui.theme.Paper
import it.clubaudiolibro.taskshelf.ui.theme.Shelf

/** La casella da spuntare: un cerchio, pieno quando è fatta. */
@Composable
fun DoneMark(done: Boolean, paper: Paper, label: String, modifier: Modifier = Modifier, size: Dp = 26.dp, onToggle: () -> Unit) {
    Box(
        modifier.size(48.dp).clip(CircleShape)
            .toggleable(done, role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).then(if (done) Modifier.background(paper.ink, CircleShape) else Modifier.border(2.5.dp, paper.ink, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (done) Icon(Icons.Rounded.Check, null, Modifier.size(size - 8.dp), tint = paper.onMark) }
    }
}

@Composable
fun StarButton(on: Boolean, paper: Paper, onToggle: () -> Unit) {
    IconButton(onToggle) {
        Icon(
            if (on) Icons.Rounded.Star else Icons.Rounded.StarBorder, if (on) "Togli la stella" else "Metti la stella",
            Modifier.size(26.dp), tint = if (on) paper.ink else paper.muted,
        )
    }
}

/** Il simbolo di una lista: icona sulla sua tinta. */
@Composable
fun ListBadge(icon: ImageVector, tint: Color, size: Dp = 36.dp) {
    Box(Modifier.size(size).background(tint.copy(alpha = 0.16f), RoundedCornerShape(size / 3)), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.6f), tint = tint)
    }
}

/** Il titolo grande in cima a ogni schermata. */
@Composable
fun ScreenTitle(title: String, back: (() -> Unit)? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = if (back == null) Shelf.margin else 8.dp, end = 12.dp, top = 12.dp, bottom = 8.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (back != null) IconButton(back) { Icon(Icons.Rounded.ChevronLeft, "Indietro", Modifier.size(30.dp)) }
        Text(title, Modifier.weight(1f), style = Shelf.screen, maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 20.dp, bottom = 4.dp), style = Shelf.group)
}

/** Una voce con icona e valore a destra, come nel dettaglio e nelle impostazioni. */
@Composable
fun FieldRow(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    detail: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    line: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    val colors = Shelf.colors
    val ink = colors.page.ink.copy(alpha = if (enabled) 1f else 0.5f)
    Column(modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(enabled, onClick = onClick) else Modifier)) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(horizontal = Shelf.margin, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(icon, null, Modifier.size(22.dp), tint = iconTint)
            Column(Modifier.weight(1f)) {
                Text(text, color = ink, style = Shelf.row)
                if (detail != null) Text(detail, style = Shelf.detail, color = colors.page.muted)
            }
            if (value != null) Text(value, Modifier.widthIn(max = 190.dp), style = Shelf.detail.copy(fontSize = Shelf.time.fontSize), color = colors.page.muted, textAlign = TextAlign.End)
            trailing()
        }
        if (line) Box(Modifier.padding(horizontal = Shelf.margin).fillMaxWidth().height(1.dp).background(colors.line))
    }
}

/** Una pastiglia da toccare, piena quando è scelta. */
@Composable
fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = Shelf.colors
    Box(
        modifier.clip(CircleShape).background(if (on) colors.accent else colors.soft).selectable(on, onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Shelf.time, color = if (on) colors.page.back else colors.page.ink, maxLines = 1) }
}

@Composable
fun ShelfDialog(
    title: String,
    onDismiss: () -> Unit,
    confirm: String? = null,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit = {},
    dismiss: String = "Annulla",
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } },
        confirmButton = { if (confirm != null) TextButton(onConfirm, enabled = confirmEnabled) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text(dismiss) } },
    )
}

/** Una scelta sola tra più voci. */
@Composable
fun <T> ChoiceDialog(title: String, options: List<Pair<T, String>>, selected: T?, onDismiss: () -> Unit, onPick: (T) -> Unit) {
    ShelfDialog(title, onDismiss) {
        options.forEach { (value, label) ->
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                    .selectable(value == selected, role = Role.RadioButton) { onPick(value) }
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                if (value == selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun TintPicker(selected: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(Shelf.tintCount) { i ->
            Box(
                Modifier.size(44.dp).clip(CircleShape).selectable(i == selected, role = Role.RadioButton) { onPick(i) }
                    .semantics { contentDescription = "Colore ${i + 1}" },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(30.dp).background(Shelf.tint(i), CircleShape), contentAlignment = Alignment.Center) {
                    if (i == selected) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.surface)
                }
            }
        }
    }
}

@Composable
fun EmptyNote(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
