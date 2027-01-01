package it.clubaudiolibro.taskshelf.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.clubaudiolibro.taskshelf.core.Step
import it.clubaudiolibro.taskshelf.ui.theme.Paper
import it.clubaudiolibro.taskshelf.ui.theme.Shelf

/** La freccia che apre o chiude un nodo. */
@Composable
fun NodeArrow(open: Boolean, title: String, paper: Paper, onToggle: () -> Unit) {
    IconButton(onToggle, Modifier.size(40.dp)) {
        Icon(if (open) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight, if (open) "Comprimi $title" else "Espandi $title", tint = paper.muted)
    }
}

/** La linea che unisce un nodo aperto a quello che contiene; [x] è il centro della sua casella. */
fun Modifier.nodeLine(x: Dp, color: Color) = drawBehind {
    drawLine(color, Offset(x.toPx(), 0f), Offset(x.toPx(), size.height), 2.dp.toPx())
}

/** Le sottoattività sotto un'attività aperta in un elenco: si spuntano qui, il resto si fa nel dettaglio. */
@Composable
fun StepTree(steps: List<Step>, onOpen: () -> Unit, onDone: (Step) -> Unit, onExpand: (Step) -> Unit) {
    val paper = Shelf.colors.page
    val inside = steps.groupBy { it.parentId }
    Column(Modifier.nodeLine(24.dp, Shelf.colors.line).padding(start = 36.dp, bottom = 6.dp)) {
        inside[null].orEmpty().forEach { step ->
            key(step.id) {
                val children = inside[step.id].orEmpty()
                StepLine(step, paper, onOpen, onDone, if (children.isEmpty()) null else onExpand, children)
                if (step.expanded && children.isNotEmpty()) Column(Modifier.nodeLine(24.dp, Shelf.colors.line).padding(start = 36.dp)) {
                    children.forEach { key(it.id) { StepLine(it, paper, onOpen, onDone, null, emptyList()) } }
                }
            }
        }
    }
}

@Composable
private fun StepLine(step: Step, paper: Paper, onOpen: () -> Unit, onDone: (Step) -> Unit, onExpand: ((Step) -> Unit)?, children: List<Step>) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
        DoneMark(step.done, paper, stepLabel(step), size = 20.dp) { onDone(step) }
        Text(
            step.title, Modifier.weight(1f).padding(vertical = 8.dp), color = if (step.done) paper.muted else paper.ink,
            style = Shelf.body.copy(textDecoration = if (step.done) TextDecoration.LineThrough else null),
        )
        if (onExpand != null) {
            Text(stepCount(children), style = Shelf.detail, color = paper.muted)
            NodeArrow(step.expanded, step.title, paper) { onExpand(step) }
        }
    }
}

fun stepLabel(step: Step) = (if (step.done) "Segna da fare: " else "Completa: ") + step.title

fun stepCount(steps: List<Step>) = "${steps.count { it.done }} di ${steps.size}"
