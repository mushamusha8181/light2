package com.mushamusha8181.light2

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds

/**
 * Light2 — a simple flashlight with a neon-instrument look.
 *
 * One big power button turns the camera torch ON/OFF, with a unified
 * 5-step intensity scale (mapped to the device's Torch Strength range when
 * supported; ON/OFF only otherwise). On devices without strength support
 * the intensity section is hidden entirely, so users only ever see
 * controls that actually work on their device.
 * A Google AdMob test banner sits at the bottom (see [AdConfig]); a
 * one-time in-app purchase ([RemoveAdsBilling]) removes it for good.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var torch: TorchController
    private lateinit var powerButton: ImageButton
    private lateinit var glowView: View
    private lateinit var statusText: TextView
    private lateinit var intensityRow: LinearLayout
    private lateinit var intensitySection: LinearLayout
    private lateinit var adContainer: FrameLayout
    private lateinit var removeAdsButton: Button
    private lateinit var billing: RemoveAdsBilling
    private var adView: AdView? = null

    /** True when the remove-ads purchase is owned: no banner is shown. */
    private var adsRemoved = false

    /** Localized price of the remove-ads purchase, once Play reports it. */
    private var removeAdsPrice: String? = null

    private var torchOn = false
    private var intensityUi = 5 // unified scale 1..5

    /** True after a failed/unavailable torch request, until the next success. */
    private var torchUnavailable = false

    private val intensityChips = mutableListOf<Button>()
    private var glowAnimators: List<ObjectAnimator> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        torch = TorchController(this)

        powerButton = findViewById(R.id.powerButton)
        glowView = findViewById(R.id.glowView)
        statusText = findViewById(R.id.statusText)
        intensityRow = findViewById(R.id.intensityRow)
        intensitySection = findViewById(R.id.intensitySection)
        adContainer = findViewById(R.id.adContainer)
        removeAdsButton = findViewById(R.id.removeAdsButton)

        intensityUi = savedInstanceState?.getInt(KEY_INTENSITY, 5)?.coerceIn(1, 5) ?: 5

        buildIntensityChips()
        wireEvents()

        // Start from the locally cached ownership so a paying user never
        // sees a flash of ads; Play reconciliation in RemoveAdsBilling
        // corrects this if the purchase state changed elsewhere.
        adsRemoved = RemoveAdsBilling.isAdsRemoved(this)
        if (adsRemoved) {
            adContainer.visibility = View.GONE
        } else {
            setupAds()
        }
        refreshRemoveAdsButton()
        billing = RemoveAdsBilling(this)
        billing.callback = object : RemoveAdsBilling.Callback {
            override fun onOwnershipChanged(owned: Boolean) {
                applyOwnership(owned)
            }

            override fun onPriceAvailable(price: String?) {
                removeAdsPrice = price
                refreshRemoveAdsButton()
            }
        }
        billing.start()

        // Devices without strength support get plain ON/OFF: hide the
        // whole intensity section instead of showing controls (or an
        // explanatory note) for a feature the device cannot use.
        intensitySection.visibility =
            if (torch.strengthSupported) View.VISIBLE else View.GONE
        powerButton.isEnabled = torch.hasFlash
        intensityChips.forEach { it.isEnabled = torch.hasFlash }

        // Keep the UI honest if the torch changes outside this app.
        torch.listener = object : TorchController.Listener {
            override fun onTorchStateChanged(on: Boolean) {
                if (on != torchOn) {
                    torchOn = on
                    if (on) torchUnavailable = false
                    updateKeepScreenOn()
                    refreshPower()
                }
            }

            override fun onTorchUnavailable() {
                if (torchOn) {
                    torchOn = false
                    torchUnavailable = true
                    updateKeepScreenOn()
                    refreshPower()
                }
            }
        }

        refreshAll()

        // Restore a lit torch across recreation (e.g. locale change). The old
        // instance turned it off in onDestroy; turn it back on here.
        if (savedInstanceState?.getBoolean(KEY_TORCH_ON) == true && torch.hasFlash) {
            setTorchOn(true)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_INTENSITY, intensityUi)
        outState.putBoolean(KEY_TORCH_ON, torchOn)
    }

    // ---------- UI construction ----------

    private fun buildIntensityChips() {
        for (level in 1..5) {
            val chip = Button(this)
            chip.text = getString(R.string.level, level)
            chip.isAllCaps = false
            chip.textSize = 13f
            chip.setOnClickListener {
                intensityUi = level
                refreshIntensityChips()
                // Apply immediately when lit; when off, the level is picked
                // up by the next turn-on.
                if (torchOn && !torch.setOn(true, intensityUi)) {
                    torchOn = false
                    torchUnavailable = true
                    updateKeepScreenOn()
                    refreshPower()
                }
            }
            val lp = LinearLayout.LayoutParams(0, dp(42), 1f)
            lp.marginStart = dp(3)
            lp.marginEnd = dp(3)
            chip.layoutParams = lp
            intensityChips.add(chip)
            intensityRow.addView(chip)
        }
    }

    private fun wireEvents() {
        powerButton.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            setTorchOn(!torchOn)
            bouncePowerButton()
        }
        removeAdsButton.setOnClickListener {
            if (!adsRemoved) billing.buy(this)
        }
    }

    private fun setupAds() {
        if (adView != null) return
        adContainer.visibility = View.VISIBLE
        MobileAds.initialize(this) {}
        val view = AdView(this)
        view.adUnitId = AdConfig.BANNER_UNIT_ID
        view.setAdSize(AdSize.BANNER)
        adContainer.addView(view)
        view.loadAd(AdRequest.Builder().build())
        adView = view
    }

    private fun hideAds() {
        adView?.let {
            adContainer.removeView(it)
            it.destroy()
        }
        adView = null
        adContainer.visibility = View.GONE
    }

    /** Applies a Play-verified ownership change to the ad UI. */
    private fun applyOwnership(owned: Boolean) {
        if (owned == adsRemoved && (owned || adView != null)) return
        adsRemoved = owned
        if (owned) hideAds() else setupAds()
        refreshRemoveAdsButton()
    }

    private fun refreshRemoveAdsButton() {
        if (!::removeAdsButton.isInitialized) return
        if (adsRemoved) {
            removeAdsButton.text = getString(R.string.remove_ads_purchased)
            removeAdsButton.isEnabled = false
        } else {
            removeAdsButton.text = removeAdsPrice?.let {
                getString(R.string.remove_ads_with_price, it)
            } ?: getString(R.string.remove_ads)
            removeAdsButton.isEnabled = true
        }
    }

    // ---------- Torch control ----------

    private fun setTorchOn(on: Boolean) {
        if (!torch.hasFlash) return
        if (torch.setOn(on, intensityUi)) {
            torchOn = on
            torchUnavailable = false
        } else {
            // Hardware rejected it (camera busy etc.): never show ON falsely.
            torchOn = false
            torchUnavailable = true
        }
        updateKeepScreenOn()
        refreshPower()
    }

    private fun updateKeepScreenOn() {
        if (torchOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // ---------- Refresh ----------

    private fun refreshAll() {
        refreshPower()
        refreshIntensityChips()
    }

    private fun refreshPower() {
        powerButton.setBackgroundResource(
            if (torchOn) R.drawable.power_bg_on else R.drawable.power_bg_off
        )
        powerButton.setColorFilter(
            if (torchOn) Color.rgb(26, 18, 6)
            else ContextCompat.getColor(this, R.color.text_secondary)
        )
        powerButton.contentDescription =
            getString(if (torchOn) R.string.status_on else R.string.status_off)
        statusText.text = when {
            !torch.hasFlash -> getString(R.string.no_flash)
            torchUnavailable && !torchOn -> getString(R.string.torch_unavailable)
            else -> getString(if (torchOn) R.string.status_on else R.string.status_off)
        }
        statusText.setTextColor(
            if (torchOn) ContextCompat.getColor(this, R.color.accent_bright)
            else ContextCompat.getColor(this, R.color.text_secondary)
        )
        if (torchOn) startGlowPulse() else stopGlowPulse()
    }

    private fun startGlowPulse() {
        if (glowAnimators.isNotEmpty()) return
        glowView.alpha = 0.85f
        glowAnimators = listOf(View.SCALE_X, View.SCALE_Y).map { property ->
            ObjectAnimator.ofFloat(glowView, property, 1f, 1.13f).apply {
                duration = 1300
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                start()
            }
        }
    }

    private fun stopGlowPulse() {
        glowAnimators.forEach { it.cancel() }
        glowAnimators = emptyList()
        glowView.animate().alpha(0f).setDuration(200).start()
        glowView.scaleX = 1f
        glowView.scaleY = 1f
    }

    private fun bouncePowerButton() {
        powerButton.animate().scaleX(0.93f).scaleY(0.93f).setDuration(70)
            .withEndAction {
                powerButton.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }.start()
    }

    private fun refreshIntensityChips() {
        intensityChips.forEachIndexed { index, chip ->
            val selected = index == intensityUi - 1
            chip.setBackgroundResource(
                if (selected) R.drawable.chip_bg_selected else R.drawable.chip_bg
            )
            chip.setTextColor(
                if (selected) Color.rgb(26, 18, 6)
                else ContextCompat.getColor(this, R.color.chip_text)
            )
            chip.typeface = if (selected) android.graphics.Typeface.DEFAULT_BOLD
            else android.graphics.Typeface.DEFAULT
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    // ---------- Lifecycle ----------

    override fun onPause() {
        adView?.pause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        adView?.resume()
    }

    override fun onDestroy() {
        stopGlowPulse()
        // Turn the torch off so it never outlives the app. On recreation for
        // a config change, the new instance restores it (see onCreate).
        if (torchOn) torch.setOn(false, intensityUi)
        torch.close()
        if (::billing.isInitialized) billing.close()
        adView?.destroy()
        super.onDestroy()
    }

    private companion object {
        const val KEY_INTENSITY = "intensity"
        const val KEY_TORCH_ON = "torch_on"
    }
}
