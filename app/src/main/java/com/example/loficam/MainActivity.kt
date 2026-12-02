package com.example.loficam

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.provider.MediaStore
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var pixelPreview: ImageView
    private var currentBitmap: Bitmap? = null

    private var targetShortSide = 240
    private var jpegQuality = 45
    private var aspectRatio = Pair(1, 1) // 1:1 по умолчанию

    private val cameraExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pixelPreview = findViewById(R.id.pixelPreview)
        // Disable any potential smoothing on the ImageView for true pixel look
        pixelPreview.setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)

        val resLabel = findViewById<TextView>(R.id.resLabel)
        val resSeekBar = findViewById<SeekBar>(R.id.resSeekBar)
        val qualityLabel = findViewById<TextView>(R.id.qualityLabel)
        val qualitySeekBar = findViewById<SeekBar>(R.id.qualitySeekBar)
        val aspectGroup = findViewById<RadioGroup>(R.id.aspectGroup)
        val captureBtn = findViewById<Button>(R.id.captureBtn)

        // Настройка разрешения (от 120px до 720px)
        resSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                targetShortSide = 120 + progress
                resLabel.text = "Разрешение (меньшая сторона): ${targetShortSide} px"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // Настройка JPEG-сжатия (от 10% до 100%)
        qualitySeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                jpegQuality = 10 + progress
                qualityLabel.text = "JPEG Качество (артефакты): ${jpegQuality}%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        // Соотношение сторон
        aspectGroup.setOnCheckedChangeListener { _, checkedId ->
            aspectRatio = when (checkedId) {
                R.id.ratio1_1 -> Pair(1, 1)
                R.id.ratio3_4 -> Pair(3, 4)
                R.id.ratio4_5 -> Pair(4, 5)
                R.id.ratio16_9 -> Pair(9, 16)
                else -> Pair(1, 1)
            }
        }

        captureBtn.setOnClickListener {
            currentBitmap?.let { saveVintagePhoto(it) }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 101)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor) { imageProxy ->
                        val rawBitmap = imageProxy.toBitmap()
                        val rotated = rotateBitmap(rawBitmap, imageProxy.imageInfo.rotationDegrees)
                        val processed = applyLoFiEffect(rotated)
                        currentBitmap = processed

                        runOnUiThread {
                            pixelPreview.setImageBitmap(processed)
                        }
                        imageProxy.close()
                    }
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, imageAnalyzer)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun applyLoFiEffect(source: Bitmap): Bitmap {
        val targetRatio = aspectRatio.first.toFloat() / aspectRatio.second.toFloat()
        val srcRatio = source.width.toFloat() / source.height.toFloat()

        var cropW = source.width
        var cropH = source.height
        var offsetX = 0
        var offsetY = 0

        if (srcRatio > targetRatio) {
            cropW = (source.height * targetRatio).toInt()
            offsetX = (source.width - cropW) / 2
        } else {
            cropH = (source.width / targetRatio).toInt()
            offsetY = (source.height - cropH) / 2
        }
        val cropped = Bitmap.createBitmap(source, offsetX, offsetY, cropW, cropH)

        val outW: Int
        val outH: Int
        if (cropW <= cropH) {
            outW = targetShortSide
            outH = (targetShortSide / targetRatio).toInt()
        } else {
            outH = targetShortSide
            outW = (targetShortSide * targetRatio).toInt()
        }

        // filter = false отключает сглаживание — пиксели остаются резкими и честными
        val tinyBitmap = Bitmap.createScaledBitmap(cropped, outW.coerceAtLeast(16), outH.coerceAtLeast(16), false)

        val stream = ByteArrayOutputStream()
        tinyBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, stream)
        val byteArray = stream.toByteArray()
        return BitmapFactory.decodeByteArray(byteArray, 0, byteArray.size)
    }

    private fun saveVintagePhoto(bitmap: Bitmap) {
        val exportBitmap = Bitmap.createScaledBitmap(bitmap, bitmap.width * 4, bitmap.height * 4, false)

        val filename = "LOFI_${System.currentTimeMillis()}.jpg"
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/LoFiCam")
        }

        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
        uri?.let {
            contentResolver.openOutputStream(it)?.use { out ->
                exportBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, out)
            }
            Toast.makeText(this, "Сохранено: ${bitmap.width}x${bitmap.height}px", Toast.LENGTH_SHORT).show()
        }
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}

/**
 * Extension to convert ImageProxy to Bitmap (YUV_420_888 -> ARGB_8888).
 * Required because CameraX ImageAnalysis provides ImageProxy, not a direct Bitmap.
 */
fun ImageProxy.toBitmap(): Bitmap {
    val yBuffer = planes[0].buffer
    val uBuffer = planes[1].buffer
    val vBuffer = planes[2].buffer

    val ySize = yBuffer.remaining()
    val uSize = uBuffer.remaining()
    val vSize = vBuffer.remaining()

    val nv21 = ByteArray(ySize + uSize + vSize)

    yBuffer.get(nv21, 0, ySize)
    vBuffer.get(nv21, ySize, vSize)
    uBuffer.get(nv21, ySize + vSize, uSize)

    val yuvImage = YuvImage(nv21, ImageFormat.NV21, this.width, this.height, null)
    val out = ByteArrayOutputStream()
    yuvImage.compressToJpeg(Rect(0, 0, this.width, this.height), 100, out)
    val imageBytes = out.toByteArray()
    return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
}
