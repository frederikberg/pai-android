package com.frederikberg.pai.todos

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.LocalDate

/** One todo: a tick, the title with what is known about it, and a press that opens it. */
@Composable
fun TodoRowItem(
    row: TodoRow,
    today: LocalDate,
    canTick: Boolean,
    onTick: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val meta = TodoRows.meta(row.todo, today, next = row.movedOn, parentTitle = row.parentTitle).joinToString(" · ")
    Row(
        modifier.clickable(onClick = onOpen).padding(end = 16.dp).testTag(TodosTags.row(row.todo.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(row, canTick, onTick)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.encrypted) EncryptedMark(Modifier.padding(end = 6.dp))
                Text(
                    row.title,
                    style = MaterialTheme.typography.bodyLarge,
                    textDecoration = if (row.done) TextDecoration.LineThrough else null,
                    color =
                        if (row.done || row.locked) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                )
            }
            val line = if (row.pending) stringResource(R.string.todos_sending) else meta
            if (line.isNotEmpty()) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The lock in front of an encrypted todo's title; read out as "Encrypted". */
@Composable
fun EncryptedMark(modifier: Modifier = Modifier) {
    Icon(
        Icons.Filled.Lock,
        contentDescription = stringResource(R.string.e2e_encrypted),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.size(14.dp),
    )
}

/** The round control that ticks a todo done or takes the tick back; 48 dp to press, drawn smaller. */
@Composable
fun Tick(
    row: TodoRow,
    enabled: Boolean,
    onTick: () -> Unit,
) {
    val label =
        if (row.done) {
            stringResource(R.string.todos_mark_open, row.title)
        } else {
            stringResource(R.string.todos_mark_done, row.title)
        }
    IconButton(
        onClick = onTick,
        enabled = enabled && !row.pending,
        modifier = Modifier.testTag(TodosTags.tick(row.todo.id)).semantics { contentDescription = label },
    ) {
        if (row.done) {
            // A tick springs the check in once; a row drawn done from the start stays still.
            val scale = remember { Animatable(if (row.justTicked) 0.6f else 1f) }
            LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = PaiColors.roles.dotDone,
                modifier =
                    Modifier.graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
            )
        } else {
            Box(Modifier.size(22.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
    }
}
