package com.ramazanmuslu.systemmonitor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_LANGUAGE_CHANGED = "extra_language_changed"
    }

    private lateinit var etTargetUrl: EditText
    private lateinit var sbMinScale: SeekBar
    private lateinit var etMinScale: EditText
    private lateinit var sbMaxScale: SeekBar
    private lateinit var etMaxScale: EditText
    private lateinit var cbUserScalable: CheckBox
    private lateinit var spLanguage: Spinner

    private val languageOptions = listOf(
        SettingsPrefs.LANG_SYSTEM,
        SettingsPrefs.LANG_ENGLISH,
        SettingsPrefs.LANG_TURKISH
    )
    private var initialLanguage: String = SettingsPrefs.LANG_SYSTEM
    private var isSyncing = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(SettingsPrefs.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableImmersiveMode()
        setContentView(R.layout.activity_settings)

        etTargetUrl = findViewById(R.id.etTargetUrl)
        sbMinScale = findViewById(R.id.sbMinScale)
        etMinScale = findViewById(R.id.etMinScale)
        sbMaxScale = findViewById(R.id.sbMaxScale)
        etMaxScale = findViewById(R.id.etMaxScale)
        cbUserScalable = findViewById(R.id.cbUserScalable)
        spLanguage = findViewById(R.id.spLanguage)

        val languageLabels = listOf(
            getString(R.string.language_system),
            getString(R.string.language_english),
            getString(R.string.language_turkish)
        )
        val languageAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            languageLabels
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spLanguage.adapter = languageAdapter

        val btnResetDefaults: Button = findViewById(R.id.btnResetDefaults)
        val btnCancel: Button = findViewById(R.id.btnCancel)
        val btnSave: Button = findViewById(R.id.btnSave)

        loadCurrentSettings()
        bindScaleControls(
            seekBar = sbMinScale,
            editText = etMinScale,
            isMin = true,
            partnerSeekBar = sbMaxScale,
            partnerEditText = etMaxScale
        )
        bindScaleControls(
            seekBar = sbMaxScale,
            editText = etMaxScale,
            isMin = false,
            partnerSeekBar = sbMinScale,
            partnerEditText = etMinScale
        )

        btnResetDefaults.setOnClickListener {
            isSyncing = true
            setScalePair(sbMinScale, etMinScale, SettingsPrefs.DEFAULT_MIN_SCALE)
            setScalePair(sbMaxScale, etMaxScale, SettingsPrefs.DEFAULT_MAX_SCALE)
            cbUserScalable.isChecked = SettingsPrefs.DEFAULT_USER_SCALABLE
            spLanguage.setSelection(0)
            isSyncing = false
        }

        btnCancel.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }

        btnSave.setOnClickListener { saveAndFinish() }
    }

    private fun loadCurrentSettings() {
        isSyncing = true
        val savedUrl = SettingsPrefs.getTargetUrl(this)
        etTargetUrl.setText(savedUrl)
        etTargetUrl.setSelection(savedUrl.length)

        val minScale = SettingsPrefs.getMinScale(this)
        val maxScale = SettingsPrefs.getMaxScale(this)
        setScalePair(sbMinScale, etMinScale, minScale)
        setScalePair(sbMaxScale, etMaxScale, maxScale)

        cbUserScalable.isChecked = SettingsPrefs.isUserScalable(this)
        initialLanguage = SettingsPrefs.getLanguage(this)
        val langIndex = languageOptions.indexOf(initialLanguage).coerceAtLeast(0)
        spLanguage.setSelection(langIndex)
        isSyncing = false
    }

    private fun setScalePair(seekBar: SeekBar, editText: EditText, value: Float) {
        seekBar.progress = SettingsPrefs.scaleToProgress(value)
        editText.setText(SettingsPrefs.formatScale(value))
        editText.error = null
    }

    private fun bindScaleControls(
        seekBar: SeekBar,
        editText: EditText,
        isMin: Boolean,
        partnerSeekBar: SeekBar,
        partnerEditText: EditText
    ) {
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser || isSyncing) return
                isSyncing = true
                val value = SettingsPrefs.progressToScale(progress)
                editText.setText(SettingsPrefs.formatScale(value))
                editText.error = null

                if (isMin && progress > partnerSeekBar.progress) {
                    setScalePair(partnerSeekBar, partnerEditText, value)
                } else if (!isMin && progress < partnerSeekBar.progress) {
                    setScalePair(partnerSeekBar, partnerEditText, value)
                }
                isSyncing = false
            }

            override fun onStartTrackingTouch(sb: SeekBar?) = Unit
            override fun onStopTrackingTouch(sb: SeekBar?) = Unit
        })

        editText.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (isSyncing) return
                val parsed = SettingsPrefs.parseScaleInput(s?.toString().orEmpty()) ?: return
                if (parsed in SettingsPrefs.SCALE_MIN..SettingsPrefs.SCALE_MAX) {
                    isSyncing = true
                    seekBar.progress = SettingsPrefs.scaleToProgress(parsed)
                    editText.error = null
                    isSyncing = false
                }
            }
        })

        editText.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus || isSyncing) return@setOnFocusChangeListener
            val parsed = SettingsPrefs.parseScaleInput(editText.text.toString())
            if (parsed != null && parsed in SettingsPrefs.SCALE_MIN..SettingsPrefs.SCALE_MAX) {
                isSyncing = true
                setScalePair(seekBar, editText, parsed)
                isSyncing = false
            }
        }
    }

    private fun saveAndFinish() {
        val rawUrl = etTargetUrl.text.toString().trim()
        if (!SettingsPrefs.isValidHttpUrl(rawUrl)) {
            val msg = getString(R.string.error_invalid_url)
            etTargetUrl.error = msg
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            return
        }

        val minScale = SettingsPrefs.parseScaleInput(etMinScale.text.toString())
        if (minScale == null || minScale !in SettingsPrefs.SCALE_MIN..SettingsPrefs.SCALE_MAX) {
            val msg = getString(R.string.error_invalid_min_scale)
            etMinScale.error = msg
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            return
        }

        val maxScale = SettingsPrefs.parseScaleInput(etMaxScale.text.toString())
        if (maxScale == null || maxScale !in SettingsPrefs.SCALE_MIN..SettingsPrefs.SCALE_MAX) {
            val msg = getString(R.string.error_invalid_max_scale)
            etMaxScale.error = msg
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            return
        }

        if (minScale > maxScale) {
            val msg = getString(R.string.error_min_greater_than_max)
            etMinScale.error = msg
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            return
        }

        val selectedLanguage = languageOptions.getOrElse(spLanguage.selectedItemPosition) {
            SettingsPrefs.LANG_SYSTEM
        }
        val languageChanged = selectedLanguage != initialLanguage

        SettingsPrefs.saveSettings(
            context = this,
            targetUrl = rawUrl,
            minScale = minScale,
            maxScale = maxScale,
            userScalable = cbUserScalable.isChecked,
            language = selectedLanguage
        )
        setResult(
            RESULT_OK,
            Intent().putExtra(EXTRA_LANGUAGE_CHANGED, languageChanged)
        )
        finish()
    }

    private fun enableImmersiveMode() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_FULLSCREEN
    }

    override fun onResume() {
        super.onResume()
        enableImmersiveMode()
    }
}
