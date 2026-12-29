package uk.matty77o.leanline.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.ButtonText

/** The share choices for What have I got: a spreadsheet (CSV), plain text, or copy. */
@Composable
fun PantryShareMenu(vm: AppViewModel, open: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    DropdownMenu(open, onClose, shape = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(20f)), containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh) {
        DropdownMenuItem(text = { Text("Share as spreadsheet (CSV)") }, leadingIcon = { Icon(Icons.Rounded.TableChart, null) }, onClick = {
            onClose()
            val f = vm.pantryCsv()
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "What I've already got").putExtra(Intent.EXTRA_TEXT, vm.pantryExport())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share what you've got"))
        })
        DropdownMenuItem(text = { Text("Share as text") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = {
            onClose()
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "What I've already got").putExtra(Intent.EXTRA_TEXT, vm.pantryExport()), "Share what you've got"))
        })
        DropdownMenuItem(text = { Text("Copy as text") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = {
            onClose()
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("What I've got", vm.pantryExport()))
            vm.message.value = "Copied what you've got"
        })
    }
}

/** One "Share what I've got" button with the share choices (used on the meal plan page). */
@Composable
fun PantryShareButtons(vm: AppViewModel, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        uk.matty77o.leanline.ui.OutlinePillButton(onClick = { open = true }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Share, null); ButtonText("  Share what I've got")
        }
        PantryShareMenu(vm, open) { open = false }
    }
}
