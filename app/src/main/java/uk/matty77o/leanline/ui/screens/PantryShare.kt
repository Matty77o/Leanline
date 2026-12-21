package uk.matty77o.leanline.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uk.matty77o.leanline.ui.AppViewModel
import uk.matty77o.leanline.ui.ButtonText

/** Share or copy What have I got as text, e.g. to give to whoever (or whatever) writes your meal plan. */
@Composable
fun PantryShareButtons(vm: AppViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(onClick = {
            val text = vm.pantryExport()
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "What I've already got").putExtra(Intent.EXTRA_TEXT, text), "Share what you've got"))
        }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { ButtonText("Share list") }
        OutlinedButton(onClick = {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("What I've got", vm.pantryExport()))
            vm.message.value = "Copied what you've got"
        }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) { ButtonText("Copy") }
    }
}
