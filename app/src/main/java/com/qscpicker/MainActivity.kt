package com.qscpicker

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var statusCard: MaterialCardView
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusCard = findViewById(R.id.statusCard)
        statusText = findViewById(R.id.statusText)

        val delayValueText = findViewById<TextView>(R.id.delayValueText)
        val delaySlider = findViewById<Slider>(R.id.delaySlider)
        val toastSwitch = findViewById<MaterialSwitch>(R.id.toastSwitch)
        val settingsButton = findViewById<MaterialButton>(R.id.settingsButton)
        val testButton = findViewById<MaterialButton>(R.id.testButton)

        val initialDelay = PickerAccessibilityService.getQsDelayMs(this)
        delaySlider.value = initialDelay.toFloat()
        delayValueText.text = "$initialDelay ms"
        delaySlider.setLabelFormatter { value -> "${value.roundToInt()} ms" }
        delaySlider.addOnChangeListener { _, value, _ ->
            val ms = value.roundToInt()
            delayValueText.text = "$ms ms"
            PickerAccessibilityService.setQsDelayMs(this, ms)
        }

        toastSwitch.isChecked = PickerAccessibilityService.getShowToast(this)
        toastSwitch.setOnCheckedChangeListener { _, isChecked ->
            PickerAccessibilityService.setShowToast(this, isChecked)
        }

        settingsButton.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        testButton.setOnClickListener {
            val service = PickerAccessibilityService.instance
            if (service != null) {
                finish()
                service.startCapture(dismissNotificationShade = false)
            } else {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val enabled = PickerAccessibilityService.instance != null
        if (enabled) {
            statusCard.setCardBackgroundColor(
                MaterialColors.getColor(statusCard, com.google.android.material.R.attr.colorPrimaryContainer)
            )
            statusText.setTextColor(
                MaterialColors.getColor(statusText, com.google.android.material.R.attr.colorOnPrimaryContainer)
            )
            statusText.text =
                "Accessibility service is active. Good person~"
        } else {
            statusCard.setCardBackgroundColor(
                MaterialColors.getColor(statusCard, com.google.android.material.R.attr.colorErrorContainer)
            )
            statusText.setTextColor(
                MaterialColors.getColor(statusText, com.google.android.material.R.attr.colorOnErrorContainer)
            )
            statusText.text =
                "Accessibility service is off. Enable it please"
        }
    }
}
