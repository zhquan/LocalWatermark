package com.freebuff.marcaagua

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

class MainActivity : AppCompatActivity() {

    private lateinit var root: View
    private lateinit var preview: WatermarkView
    private lateinit var emptyState: View
    private lateinit var textLayout: TextInputLayout
    private lateinit var textInput: TextInputEditText
    private lateinit var grayscaleSwitch: MaterialSwitch
    private lateinit var pickButton: MaterialButton
    private lateinit var saveButton: MaterialButton
    private lateinit var swatchContainer: LinearLayout
    private lateinit var opacitySlider: Slider
    private lateinit var opacityValue: TextView
    private val swatchButtons = mutableListOf<ImageButton>()

    private var selectedUri: Uri? = null
    private var selectedIsPdf = false
    private var selectedPageCount = 0

    private val textColors = intArrayOf(
        Color.WHITE,
        Color.BLACK,
        0xFFFFD54F.toInt(),
        0xFFFF7043.toInt(),
        0xFFEF5350.toInt(),
        0xFF66BB6A.toInt(),
        0xFF42A5F5.toInt(),
        0xFFAB47BC.toInt(),
    )

    private val colorNames = intArrayOf(
        R.string.color_blanco,
        R.string.color_negro,
        R.string.color_amarillo,
        R.string.color_naranja,
        R.string.color_rojo,
        R.string.color_verde,
        R.string.color_azul,
        R.string.color_morado,
    )

    private val pickFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) loadSelectedFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        root = findViewById(R.id.root)
        preview = findViewById(R.id.watermarkView)
        emptyState = findViewById(R.id.emptyState)
        textLayout = findViewById(R.id.textLayout)
        textInput = findViewById(R.id.textInput)
        grayscaleSwitch = findViewById(R.id.grayscaleSwitch)
        pickButton = findViewById(R.id.pickButton)
        saveButton = findViewById(R.id.saveButton)
        swatchContainer = findViewById(R.id.swatchContainer)
        opacitySlider = findViewById(R.id.opacitySlider)
        opacityValue = findViewById(R.id.opacityValue)

        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        pickButton.setOnClickListener { openPicker() }
        emptyState.setOnClickListener { openPicker() }
        saveButton.setOnClickListener { saveCurrent() }

        textInput.doAfterTextChanged { editable ->
            textLayout.error = null
            preview.watermarkText = editable?.toString().orEmpty()
        }
        textInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard()
                true
            } else {
                false
            }
        }

        grayscaleSwitch.setOnCheckedChangeListener { _, isChecked ->
            preview.grayscale = isChecked
        }

        setupColorSwatches()
        preview.watermarkOpacity = opacitySlider.value / 100f
        opacitySlider.addOnChangeListener { _, value, _ ->
            preview.watermarkOpacity = value / 100f
            opacityValue.text = getString(R.string.porcentaje, value.toInt())
        }

        updateUi()
    }

    private fun setupColorSwatches() {
        textColors.forEachIndexed { index, color ->
            val swatch = ImageButton(this)
            val size = dp(32)
            val params = LinearLayout.LayoutParams(size, size)
            if (index < textColors.lastIndex) params.marginEnd = dp(3)

            swatch.layoutParams = params
            swatch.minimumWidth = 0
            swatch.minimumHeight = 0
            swatch.setPadding(dp(4), dp(4), dp(4), dp(4))
            swatch.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            swatch.setImageResource(R.drawable.ic_color_swatch)
            swatch.imageTintList = ColorStateList.valueOf(color)
            swatch.background = ContextCompat.getDrawable(this, R.drawable.bg_color_swatch)
            swatch.contentDescription = getString(colorNames[index])
            swatch.isSelected = index == 0
            swatch.setOnClickListener {
                preview.watermarkColor = color
                swatchButtons.forEachIndexed { swatchIndex, button ->
                    button.isSelected = swatchIndex == index
                }
            }

            swatchContainer.addView(swatch)
            swatchButtons += swatch
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun openPicker() {
        pickFileLauncher.launch(arrayOf("image/*", "application/pdf"))
    }

    private fun loadSelectedFile(uri: Uri) {
        pickButton.isEnabled = false

        Thread {
            val isPdf = PdfLoader.isPdf(this, uri)
            val pdfPreview = if (isPdf) PdfLoader.loadPreview(this, uri) else null
            val bitmap = if (isPdf) pdfPreview?.bitmap else ImageLoader.load(this, uri)

            runOnUiThread {
                if (isDestroyed) {
                    bitmap?.recycle()
                    return@runOnUiThread
                }
                pickButton.isEnabled = true
                if (bitmap == null) {
                    Snackbar.make(root, R.string.error_imagen, Snackbar.LENGTH_LONG).show()
                } else {
                    selectedUri = uri
                    selectedIsPdf = isPdf
                    selectedPageCount = if (isPdf) pdfPreview?.pageCount ?: 0 else 0
                    preview.setImage(bitmap)
                    updateUi()
                    if (isPdf) {
                        val pages = pdfPreview?.pageCount ?: 1
                        Snackbar.make(
                            root,
                            resources.getQuantityString(
                                R.plurals.pdf_paginas_marca,
                                pages,
                                pages
                            ),
                            Snackbar.LENGTH_LONG
                        ).show()
                    }
                    if (preview.watermarkText.isEmpty()) {
                        textInput.requestFocus()
                    }
                }
            }
        }.start()
    }

    private fun saveCurrent() {
        if (!preview.hasImage) return
        if (selectedIsPdf) savePdf() else saveImage()
    }

    private fun savePdf() {
        val sourceUri = selectedUri ?: return
        if (selectedPageCount > PdfExporter.MAX_PAGES) {
            Snackbar.make(
                root,
                getString(R.string.pdf_demasiadas_paginas, PdfExporter.MAX_PAGES),
                Snackbar.LENGTH_LONG
            ).show()
            return
        }
        val spec = preview.watermarkSpec()

        saveButton.isEnabled = false
        saveButton.setText(R.string.guardando)

        Thread {
            val uri = GallerySaver.savePdf(this, sourceUri, spec)
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                saveButton.setText(R.string.accion_guardar)
                saveButton.isEnabled = preview.hasImage

                if (uri == null) {
                    Snackbar.make(root, R.string.error_guardar_pdf, Snackbar.LENGTH_LONG)
                        .show()
                } else {
                    Snackbar.make(root, R.string.pdf_guardado_ok, Snackbar.LENGTH_LONG)
                        .setAction(R.string.accion_abrir) { openPdf(uri) }
                        .show()
                }
            }
        }.start()
    }

    private fun saveImage() {
        if (!preview.hasImage) return

        val bitmap = preview.exportBitmap()
        if (bitmap == null) {
            Snackbar.make(root, R.string.error_guardar, Snackbar.LENGTH_LONG).show()
            return
        }

        saveButton.isEnabled = false
        saveButton.setText(R.string.guardando)

        Thread {
            val uri = GallerySaver.save(this, bitmap)
            bitmap.recycle()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                saveButton.setText(R.string.accion_guardar)
                saveButton.isEnabled = preview.hasImage

                if (uri == null) {
                    Snackbar.make(root, R.string.error_guardar, Snackbar.LENGTH_LONG).show()
                } else {
                    Snackbar.make(root, R.string.guardado_ok, Snackbar.LENGTH_LONG)
                        .setAction(R.string.accion_abrir) { openImage(uri) }
                        .show()
                }
            }
        }.start()
    }

    private fun openImage(uri: Uri) {
        openFile(uri, "image/jpeg", R.string.error_abrir)
    }

    private fun openPdf(uri: Uri) {
        openFile(uri, "application/pdf", R.string.error_abrir_pdf)
    }

    private fun openFile(uri: Uri, mimeType: String, errorMessage: Int) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (error: ActivityNotFoundException) {
            Snackbar.make(root, errorMessage, Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun updateUi() {
        val hasImage = preview.hasImage
        emptyState.visibility = if (hasImage) View.GONE else View.VISIBLE
        saveButton.isEnabled = hasImage
    }

    private fun hideKeyboard() {
        textInput.clearFocus()
        val manager = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        manager.hideSoftInputFromWindow(textInput.windowToken, 0)
    }
}
