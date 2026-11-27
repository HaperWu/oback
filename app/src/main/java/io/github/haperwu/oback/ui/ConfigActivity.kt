package io.github.haperwu.oback.ui

import android.content.SharedPreferences
import android.os.Bundle
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatSpinner
import androidx.appcompat.widget.SwitchCompat
import io.github.haperwu.oback.R
import io.github.haperwu.oback.core.ObConfig
import io.github.haperwu.oback.core.ObRemoteSettings

/**
 * OBack 配置界面。
 *
 * 配置存放在设备保护存储（direct boot）的 SharedPreferences("settings")，
 * 并通过导出的 [io.github.haperwu.oback.core.ObSettingsProvider] 供被 Hook 的进程读取；
 * 每次修改后发出 notifyChange，被 Hook 进程中的 ContentObserver 会立即刷新。
 */
class ConfigActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    private var binding = false

    private lateinit var switchEnabled: SwitchCompat
    private lateinit var switchVibrate: SwitchCompat
    private lateinit var switchAntiMisfire: SwitchCompat
    private lateinit var switchPreventTouchThrough: SwitchCompat
    private lateinit var switchLog: SwitchCompat

    private lateinit var spinnerTap: AppCompatSpinner
    private lateinit var spinnerDoubleTap: AppCompatSpinner
    private lateinit var spinnerPress: AppCompatSpinner
    private lateinit var spinnerLongPress: AppCompatSpinner

    private lateinit var textDoubleTapInterval: TextView
    private lateinit var textPressThreshold: TextView
    private lateinit var textBandPadding: TextView
    private lateinit var textVersion: TextView

    private lateinit var seekDoubleTapInterval: SeekBar
    private lateinit var seekPressThreshold: SeekBar
    private lateinit var seekBandPadding: SeekBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = ObConfig.prefs(this)
        setContentView(R.layout.activity_config)

        switchEnabled = findViewById(R.id.switch_enabled)
        switchVibrate = findViewById(R.id.switch_vibrate)
        switchAntiMisfire = findViewById(R.id.switch_anti_misfire)
        switchPreventTouchThrough = findViewById(R.id.switch_prevent_touch_through)
        switchLog = findViewById(R.id.switch_log)

        spinnerTap = findViewById(R.id.spinner_tap)
        spinnerDoubleTap = findViewById(R.id.spinner_double_tap)
        spinnerPress = findViewById(R.id.spinner_press)
        spinnerLongPress = findViewById(R.id.spinner_long_press)

        textDoubleTapInterval = findViewById(R.id.text_double_tap_interval)
        textPressThreshold = findViewById(R.id.text_press_threshold)
        textBandPadding = findViewById(R.id.text_band_padding)
        textVersion = findViewById(R.id.text_version)

        seekDoubleTapInterval = findViewById(R.id.seek_double_tap_interval)
        seekPressThreshold = findViewById(R.id.seek_press_threshold)
        seekBandPadding = findViewById(R.id.seek_band_padding)

        setupSpinners()
        bindValues()
        setupListeners()

        showVersion()
    }

    // ------------------------------------------------------------------ UI

    /**
     * 诊断用：记录本 Activity 收到的所有触摸事件（仅在开启"日志"时输出）。
     * 用途：确认真机上 ColorOS 手势区触摸是否会穿透到下层应用。
     */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ObConfig.readBool(prefs, ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)) {
            android.util.Log.i("OBack", "app touch action=${ev.actionMasked} x=${ev.rawX} y=${ev.rawY}")
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun setupSpinners() {
        val labels = resources.getStringArray(R.array.action_labels)
        fun apply(spinner: AppCompatSpinner) {
            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            spinner.adapter = adapter
        }
        apply(spinnerTap)
        apply(spinnerDoubleTap)
        apply(spinnerPress)
        apply(spinnerLongPress)
    }

    private fun bindValues() {
        binding = true

        switchEnabled.isChecked = ObConfig.readBool(prefs, ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)
        switchVibrate.isChecked = ObConfig.readBool(prefs, ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)
        switchAntiMisfire.isChecked =
            ObConfig.readBool(prefs, ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)
        switchPreventTouchThrough.isChecked = ObConfig.readBool(
            prefs,
            ObConfig.KEY_PREVENT_TOUCH_THROUGH,
            ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH
        )
        switchLog.isChecked = ObConfig.readBool(prefs, ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)

        spinnerTap.setSelection(
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_TAP, ObConfig.DEFAULT_ACTION_TAP)
        )
        spinnerDoubleTap.setSelection(
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)
        )
        spinnerPress.setSelection(
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_PRESS, ObConfig.DEFAULT_ACTION_PRESS)
        )
        spinnerLongPress.setSelection(
            ObConfig.readInt(prefs, ObConfig.KEY_ACTION_LONG_PRESS, ObConfig.DEFAULT_ACTION_LONG_PRESS)
        )

        val doubleTap = ObConfig.readInt(
            prefs, ObConfig.KEY_DOUBLE_TAP_INTERVAL, ObConfig.DEFAULT_DOUBLE_TAP_INTERVAL
        )
        seekDoubleTapInterval.progress = ((doubleTap - DOUBLE_TAP_MIN) / DOUBLE_TAP_STEP)
            .coerceIn(0, seekDoubleTapInterval.max)
        textDoubleTapInterval.text = getString(R.string.value_millis, doubleTapValue())

        val press = ObConfig.readInt(
            prefs, ObConfig.KEY_PRESS_THRESHOLD, ObConfig.DEFAULT_PRESS_THRESHOLD
        )
        seekPressThreshold.progress = ((press - PRESS_MIN) / PRESS_STEP)
            .coerceIn(0, seekPressThreshold.max)
        textPressThreshold.text = getString(R.string.value_millis, pressValue())

        val padding = ObConfig.readInt(
            prefs, ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING
        )
        seekBandPadding.progress = (padding / BAND_STEP).coerceIn(0, seekBandPadding.max)
        textBandPadding.text = getString(R.string.value_dp, paddingValue())

        binding = false
    }

    private fun setupListeners() {
        switchEnabled.setOnCheckedChangeListener { _, checked ->
            if (!binding) save { putBoolean(ObConfig.KEY_ENABLED, checked) }
        }
        switchVibrate.setOnCheckedChangeListener { _, checked ->
            if (!binding) save { putBoolean(ObConfig.KEY_VIBRATE, checked) }
        }
        switchAntiMisfire.setOnCheckedChangeListener { _, checked ->
            if (!binding) save { putBoolean(ObConfig.KEY_ANTI_MISFIRE, checked) }
        }
        switchPreventTouchThrough.setOnCheckedChangeListener { _, checked ->
            if (!binding) save { putBoolean(ObConfig.KEY_PREVENT_TOUCH_THROUGH, checked) }
        }
        switchLog.setOnCheckedChangeListener { _, checked ->
            if (!binding) save { putBoolean(ObConfig.KEY_LOG, checked) }
        }

        bindSpinner(spinnerTap, ObConfig.KEY_ACTION_TAP)
        bindSpinner(spinnerDoubleTap, ObConfig.KEY_ACTION_DOUBLE_TAP)
        bindSpinner(spinnerPress, ObConfig.KEY_ACTION_PRESS)
        bindSpinner(spinnerLongPress, ObConfig.KEY_ACTION_LONG_PRESS)

        seekDoubleTapInterval.setOnSeekBarChangeListener(
            object : SimpleSeekListener() {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    textDoubleTapInterval.text = getString(R.string.value_millis, doubleTapValue())
                    if (fromUser && !binding) {
                        save { putInt(ObConfig.KEY_DOUBLE_TAP_INTERVAL, doubleTapValue()) }
                    }
                }
            }
        )
        seekPressThreshold.setOnSeekBarChangeListener(
            object : SimpleSeekListener() {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    textPressThreshold.text = getString(R.string.value_millis, pressValue())
                    if (fromUser && !binding) {
                        save { putInt(ObConfig.KEY_PRESS_THRESHOLD, pressValue()) }
                    }
                }
            }
        )
        seekBandPadding.setOnSeekBarChangeListener(
            object : SimpleSeekListener() {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    textBandPadding.text = getString(R.string.value_dp, paddingValue())
                    if (fromUser && !binding) {
                        save { putInt(ObConfig.KEY_BAND_PADDING, paddingValue()) }
                    }
                }
            }
        )

        findViewById<AppCompatButton>(R.id.button_reset).setOnClickListener {
            resetDefaults()
        }
    }

    private fun bindSpinner(spinner: AppCompatSpinner, key: String) {
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: android.view.View?,
                position: Int,
                id: Long
            ) {
                if (!binding) save { putInt(key, position) }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun resetDefaults() {
        prefs.edit()
            .putBoolean(ObConfig.KEY_ENABLED, ObConfig.DEFAULT_ENABLED)
            .putInt(ObConfig.KEY_ACTION_TAP, ObConfig.DEFAULT_ACTION_TAP)
            .putInt(ObConfig.KEY_ACTION_DOUBLE_TAP, ObConfig.DEFAULT_ACTION_DOUBLE_TAP)
            .putInt(ObConfig.KEY_ACTION_PRESS, ObConfig.DEFAULT_ACTION_PRESS)
            .putInt(ObConfig.KEY_ACTION_LONG_PRESS, ObConfig.DEFAULT_ACTION_LONG_PRESS)
            .putInt(ObConfig.KEY_DOUBLE_TAP_INTERVAL, ObConfig.DEFAULT_DOUBLE_TAP_INTERVAL)
            .putInt(ObConfig.KEY_PRESS_THRESHOLD, ObConfig.DEFAULT_PRESS_THRESHOLD)
            .putInt(ObConfig.KEY_BAND_PADDING, ObConfig.DEFAULT_BAND_PADDING)
            .putBoolean(ObConfig.KEY_VIBRATE, ObConfig.DEFAULT_VIBRATE)
            .putBoolean(ObConfig.KEY_ANTI_MISFIRE, ObConfig.DEFAULT_ANTI_MISFIRE)
            .putBoolean(
                ObConfig.KEY_PREVENT_TOUCH_THROUGH,
                ObConfig.DEFAULT_PREVENT_TOUCH_THROUGH
            )
            .putBoolean(ObConfig.KEY_LOG, ObConfig.DEFAULT_LOG)
            .apply()
        publish()
        bindValues()
    }

    // ------------------------------------------------------------------ helpers

    private inline fun save(block: SharedPreferences.Editor.() -> Unit) {
        prefs.edit().apply(block).apply()
        publish()
    }

    /**
     * 把最新配置推送给被 Hook 的进程。
     *
     * 三条通道一起用：框架远端配置（不依赖 App 进程）、显式广播（即时生效）、
     * ContentProvider notifyChange（与 coloros-mod 一致）。
     */
    private fun publish() {
        ObConfig.notifyChanged(this)
        ObRemoteSettings.publishCurrent(this)
    }

    private fun doubleTapValue(): Int = DOUBLE_TAP_MIN + seekDoubleTapInterval.progress * DOUBLE_TAP_STEP

    private fun pressValue(): Int = PRESS_MIN + seekPressThreshold.progress * PRESS_STEP

    private fun paddingValue(): Int = seekBandPadding.progress * BAND_STEP

    private fun showVersion() {
        try {
            val info = packageManager.getPackageInfo(packageName, 0)
            val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
            textVersion.text = getString(R.string.about_version, info.versionName ?: "?", code)
        } catch (t: Throwable) {
            textVersion.text = ""
        }
    }

    private abstract class SimpleSeekListener : SeekBar.OnSeekBarChangeListener {
        override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
        override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
    }

    companion object {
        private const val DOUBLE_TAP_MIN = 100
        private const val DOUBLE_TAP_STEP = 50
        private const val PRESS_MIN = 80
        private const val PRESS_STEP = 20
        private const val BAND_STEP = 2
    }
}
