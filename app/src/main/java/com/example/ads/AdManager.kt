package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "LuminaAds"

// Official Google AdMob test Ad Unit IDs (safe for testing, zero policy risk)
object AdUnitIds {
    const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"
    const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"
}

class AdController(private val context: Context) {
    private var rewardedAd: RewardedAd? = null

    private val _isRewardedReady = MutableStateFlow(false)
    val isRewardedReady: StateFlow<Boolean> = _isRewardedReady.asStateFlow()

    private val _isRewardedLoading = MutableStateFlow(false)
    val isRewardedLoading: StateFlow<Boolean> = _isRewardedLoading.asStateFlow()

    fun initialize() {
        try {
            MobileAds.initialize(context.applicationContext) {
                loadRewardedAd()
            }
        } catch (e: Exception) {
            Log.w(TAG, "MobileAds initialization skipped or failed: ${e.message}")
        }
    }

    fun loadRewardedAd() {
        if (_isRewardedLoading.value || rewardedAd != null) return
        _isRewardedLoading.value = true
        try {
            RewardedAd.load(
                context.applicationContext,
                AdUnitIds.TEST_REWARDED,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        _isRewardedLoading.value = false
                        _isRewardedReady.value = true
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                        rewardedAd = null
                        _isRewardedLoading.value = false
                        _isRewardedReady.value = false
                    }
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Rewarded ad load error: ${e.message}")
            _isRewardedLoading.value = false
            _isRewardedReady.value = false
        }
    }

    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: (Int) -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            loadRewardedAd()
            onUnavailable("Rewarded ad is still loading or unavailable offline. Try again in a moment.")
            return
        }
        rewardedAd = null
        _isRewardedReady.value = false
        ad.show(activity) { _ ->
            onRewardEarned(2)
            loadRewardedAd()
        }
    }
}

/**
 * Policy-compliant anchored banner ad slot:
 * - Never overlaps buttons or interactive UI
 * - Automatically hidden when user holds active Pro subscription
 * - Collapses cleanly if ad network fails to load
 */
@Composable
fun PolicyCompliantBannerAd(
    isPro: Boolean,
    modifier: Modifier = Modifier
) {
    if (isPro) return

    val context = LocalContext.current
    var adLoaded by remember { mutableStateOf(false) }
    var adFailed by remember { mutableStateOf(false) }

    if (adFailed) return

    val adView = remember(context) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = AdUnitIds.TEST_BANNER
            adListener = object : AdListener() {
                override fun onAdLoaded() {
                    adLoaded = true
                    adFailed = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Banner failed to load: ${error.message}")
                    adFailed = true
                }
            }
            try {
                loadAd(AdRequest.Builder().build())
            } catch (e: Exception) {
                Log.w(TAG, "Banner load exception: ${e.message}")
                adFailed = true
            }
        }
    }

    DisposableEffect(adView) {
        onDispose { adView.destroy() }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(0.dp)
            )
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!adLoaded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ad space • Upgrade to Pro for an ad-free studio",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        AndroidView(
            factory = { adView },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
