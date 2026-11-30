package com.example.documentscanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.IOException
import kotlin.math.hypot
import kotlin.math.max

class PageView(context: Context) : View(context) {
    val points = mutableListOf<PointF>()
    private var image: Bitmap? = null
    private var picking = false
    private val fit = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun show(bitmap: Bitmap, allowPicking: Boolean) {
        image = bitmap
        picking = allowPicking
        points.clear()
        invalidate()
    }

    private fun updateFit(bitmap: Bitmap) {
        fit.setRectToRect(
            RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()),
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            Matrix.ScaleToFit.CENTER
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = image ?: return
        updateFit(bitmap)
        canvas.drawBitmap(bitmap, fit, paint)
        paint.color = Color.GREEN
        for (point in points) {
            val screen = floatArrayOf(point.x, point.y)
            fit.mapPoints(screen)
            canvas.drawCircle(screen[0], screen[1], 16f, paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val bitmap = image ?: return false
        if (event.action == MotionEvent.ACTION_DOWN && picking && points.size < 4) {
            updateFit(bitmap)
            val inverse = Matrix()
            fit.invert(inverse)
            val spot = floatArrayOf(event.x, event.y)
            inverse.mapPoints(spot)
            if (spot[0] in 0f..bitmap.width.toFloat() && spot[1] in 0f..bitmap.height.toFloat()) {
                points.add(PointF(spot[0], spot[1]))
                invalidate()
            }
        }
        return true
    }
}

class MainActivity : AppCompatActivity() {
    private lateinit var page: PageView
    private lateinit var blackWhite: CheckBox
    private var original: Bitmap? = null
    private var result: Bitmap? = null

    private val openImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) load(uri)
        }

    private val saveImage =
        registerForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
            if (uri != null) save(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!OpenCVLoader.initLocal()) {
            toast("OpenCV failed to load")
            finish()
            return
        }

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(this)
        addButton(bar, "Open") { openImage.launch("image/jpeg") }
        addButton(bar, "Reset") { reset() }
        addButton(bar, "Scan") { scan() }
        addButton(bar, "Save") {
            if (result == null) toast("Scan an image first")
            else saveImage.launch("scanned.jpg")
        }
        blackWhite = CheckBox(this).apply {
            text = "Black and white"
            isChecked = true
        }
        page = PageView(this)

        root.addView(bar)
        root.addView(blackWhite)
        root.addView(page, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun addButton(bar: LinearLayout, label: String, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            setOnClickListener { action() }
        }
        bar.addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun load(uri: Uri) {
        try {
            val source = ImageDecoder.createSource(contentResolver, uri)
            original = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > 2500) {
                    decoder.setTargetSize(
                        info.size.width * 2500 / longest,
                        info.size.height * 2500 / longest
                    )
                }
            }.copy(Bitmap.Config.ARGB_8888, false)
            reset()
        } catch (error: IOException) {
            toast("Cannot open this image")
        }
    }

    private fun reset() {
        val bitmap = original ?: return
        result = null
        page.show(bitmap, true)
        toast("Tap: top-left, top-right, bottom-right, bottom-left")
    }

    private fun scan() {
        val bitmap = original
        if (bitmap == null || page.points.size != 4) {
            toast("Open an image and tap 4 corners")
            return
        }
        val (tl, tr, br, bl) = page.points
        val w = max(distance(tl, tr), distance(bl, br)).toInt()
        val h = max(distance(tl, bl), distance(tr, br)).toInt()
        if (w < 10 || h < 10) {
            toast("Press Reset and pick the corners again")
            return
        }

        val source = Mat()
        Utils.bitmapToMat(bitmap, source)
        val corners = MatOfPoint2f(
            *page.points.map { Point(it.x.toDouble(), it.y.toDouble()) }.toTypedArray()
        )
        val target = MatOfPoint2f(
            Point(0.0, 0.0),
            Point(w - 1.0, 0.0),
            Point(w - 1.0, h - 1.0),
            Point(0.0, h - 1.0)
        )
        val transform = Imgproc.getPerspectiveTransform(corners, target)
        val flat = Mat()
        Imgproc.warpPerspective(source, flat, transform, Size(w.toDouble(), h.toDouble()))

        if (blackWhite.isChecked) {
            Imgproc.cvtColor(flat, flat, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.adaptiveThreshold(
                flat, flat, 255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY, 51, 15.0
            )
        }

        val output = Bitmap.createBitmap(flat.cols(), flat.rows(), Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(flat, output)
        listOf(source, corners, target, transform, flat).forEach { it.release() }

        result = output
        page.show(output, false)
    }

    private fun save(uri: Uri) {
        val bitmap = result ?: return
        try {
            val saved = contentResolver.openOutputStream(uri)?.use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)
            } ?: false
            toast(if (saved) "Saved" else "Save failed")
        } catch (error: IOException) {
            toast("Save failed")
        }
    }

    private fun distance(a: PointF, b: PointF) = hypot(a.x - b.x, a.y - b.y)

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
