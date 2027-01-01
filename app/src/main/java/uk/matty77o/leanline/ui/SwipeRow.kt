package uk.matty77o.leanline.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * A list row you can swipe: left to remove (the caller offers Undo), right to edit when [onEdit] is given.
 * TalkBack users get the same two choices in the row's actions menu, since they can't swipe rows.
 * Call it inside key(id) { … } in lists, so a removed row's swipe doesn't carry over to the next one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeRow(
    removeLabel: String = "Remove",
    onRemove: () -> Unit,
    onEdit: (() -> Unit)? = null,
    editLabel: String = "Edit",
    modifier: Modifier = Modifier,
    /** For things that can't be undone (a whole recipe): the row springs back and [onRemove] asks first. */
    confirmFirst: Boolean = false,
    content: @Composable () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val remove by rememberUpdatedState(onRemove)
    val edit by rememberUpdatedState(onEdit)
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { v ->
        when (v) {
            SwipeToDismissBoxValue.EndToStart -> { haptic.performHapticFeedback(HapticFeedbackType.LongPress); remove(); !confirmFirst }
            SwipeToDismissBoxValue.StartToEnd -> { edit?.let { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); it() }; false }
            else -> false
        }
    }, positionalThreshold = { it * 0.35f })
    SwipeToDismissBox(state,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).semantics {
            customActions = listOfNotNull(
                CustomAccessibilityAction(removeLabel) { remove(); true },
                edit?.let { e -> CustomAccessibilityAction(editLabel) { e(); true } })
        },
        enableDismissFromStartToEnd = onEdit != null,
        backgroundContent = {
            val dir = state.dismissDirection
            val removing = dir == SwipeToDismissBoxValue.EndToStart
            val c = if (removing) OneUi.Red else OneUi.Blue
            Row(Modifier.fillMaxSize().background(c.copy(alpha = if (dir == SwipeToDismissBoxValue.Settled) 0f else 0.16f)).padding(horizontal = 18.dp),
                horizontalArrangement = if (removing) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                if (dir != SwipeToDismissBoxValue.Settled) {
                    Icon(if (removing) Icons.Rounded.DeleteOutline else Icons.Rounded.Edit, null, tint = c)
                    Spacer(Modifier.width(8.dp))
                    Text(if (removing) removeLabel else editLabel, color = c, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }) {
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

/** A whole card you can swipe: left to remove, right to edit. Same look and margins as AppCard. */
@Composable
fun SwipeCard(
    onRemove: () -> Unit,
    onEdit: (() -> Unit)? = null,
    removeLabel: String = "Remove",
    editLabel: String = "Edit",
    confirmFirst: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        SwipeRow(removeLabel, onRemove, onEdit, editLabel, Modifier.clip(CardShape), confirmFirst) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()
                .then(if (onClick != null) Modifier.bouncyClick(onClick) else Modifier).padding(22.dp), content = content)
        }
    }
}
