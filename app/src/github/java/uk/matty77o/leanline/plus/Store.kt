package uk.matty77o.leanline.plus

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** GitHub build: everything unlocked, no billing and no adverts. Same shape as the Play build's Store. */
object Store {
    const val isPlay = false
    val offers: StateFlow<List<PlusOffer>> = MutableStateFlow(emptyList())
    val status: StateFlow<String?> = MutableStateFlow(null)
    val adsReady: StateFlow<Boolean> = MutableStateFlow(false)
    fun init(activity: Activity) {}
    fun buy(activity: Activity, offer: PlusOffer) {}
    fun restore() {}
    fun privacyOptionsNeeded(activity: Activity) = false
    fun openPrivacyOptions(activity: Activity) {}
}

@Composable
fun AdBanner(placement: String, modifier: Modifier = Modifier) {}
