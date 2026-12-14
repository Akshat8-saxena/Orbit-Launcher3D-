
package com.example.orbitlauncher

import android.app.Activity
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : Activity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var accelerometer: Sensor? = null
    private lateinit var orbitView: OrbitView

    private val apps = mutableListOf<ResolveInfo>()

    private var squareIcons = false
    private var wallpaperUri: Uri? = null

    companion object {
        private const val PICK_WALLPAPER = 101
        private const val MAX_VISIBLE_APPS = 12
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        hideSystemUI()

        sensorManager =
            getSystemService(SENSOR_SERVICE) as SensorManager

        accelerometer =
            sensorManager.getDefaultSensor(
                Sensor.TYPE_ACCELEROMETER
            )

        wallpaperUri = getPreferences(MODE_PRIVATE)
            .getString("wallpaper_uri", null)
            ?.let { Uri.parse(it) }

        loadApps()
        createInterface()
    }

    private fun hideSystemUI() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun loadApps() {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val result = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentActivities(
                intent,
                android.content.pm.PackageManager
                    .ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, 0)
        }

        apps.clear()

        apps.addAll(
            result.filter {
                it.activityInfo.packageName != packageName
            }.sortedBy {
                it.loadLabel(packageManager)
                    .toString()
                    .lowercase(Locale.getDefault())
            }
        )
    }

    private fun createInterface() {
        val root = FrameLayout(this)

        orbitView = OrbitView()

        root.addView(
            orbitView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(
                dp(12),
                dp(8),
                dp(12),
                dp(20)
            )
        }

        val wallpaperButton = Button(this).apply {
            text = "Wallpaper"
            isAllCaps = false
            setOnClickListener {
                chooseWallpaper()
            }
        }

        val iconButton = Button(this).apply {
            text = "Icon Style"
            isAllCaps = false

            setOnClickListener {
                squareIcons = !squareIcons
                orbitView.invalidate()

                Toast.makeText(
                    this@MainActivity,
                    if (squareIcons) {
                        "Square icons enabled"
                    } else {
                        "Round icons enabled"
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        controls.addView(
            wallpaperButton,
            LinearLayout.LayoutParams(
                0,
                dp(48),
                1f
            )
        )

        controls.addView(
            iconButton,
            LinearLayout.LayoutParams(
                0,
                dp(48),
                1f
            )
        )

        root.addView(
            controls,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        setContentView(root)
    }

    private fun chooseWallpaper() {
        val intent = Intent(
            Intent.ACTION_OPEN_DOCUMENT
        ).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        try {
            startActivityForResult(
                intent,
                PICK_WALLPAPER
            )
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Gallery not available",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    @Deprecated("Deprecated Android callback")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(
            requestCode,
            resultCode,
            data
        )

        if (
            requestCode == PICK_WALLPAPER &&
            resultCode == RESULT_OK
        ) {
            val uri = data?.data ?: return

            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Temporary permission may still be available.
            }

            wallpaperUri = uri

            getPreferences(MODE_PRIVATE)
                .edit()
                .putString("wallpaper_uri", uri.toString())
                .apply()

            orbitView.setWallpaper(uri)
        }
    }

    override fun onResume() {
        super.onResume()

        accelerometer?.let {
            sensorManager.registerListener(
                this,
                it,
                SensorManager.SENSOR_DELAY_GAME
            )
        }

        hideSystemUI()
    }

    override fun onPause() {
        sensorManager.unregisterListener(this)
        super.onPause()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (
            event == null ||
            event.sensor.type != Sensor.TYPE_ACCELEROMETER
        ) return

        orbitView.updateTilt(
            event.values[0],
            event.values[1]
        )
    }

    override fun onAccuracyChanged(
        sensor: Sensor?,
        accuracy: Int
    ) = Unit

    private fun dp(value: Int): Int {
        return (
            value * resources.displayMetrics.density
        ).toInt()
    }

    private inner class OrbitView : View(this@MainActivity) {

        private val paint = Paint(
            Paint.ANTI_ALIAS_FLAG
        )

        private val textPaint = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(
                "sans-serif-medium",
                Typeface.NORMAL
            )
        }

        private var rotation = 0.0
        private var tiltX = 0f
        private var tiltY = 0f
        private var lastFrame = 0L

        private var backgroundDrawable: Drawable? = null

        private val iconSize: Float
            get() = dp(54).toFloat()

        private val iconPositions =
            mutableListOf<Triple<Float, Float, ResolveInfo>>()

        init {
            setLayerType(
                View.LAYER_TYPE_HARDWARE,
                null
            )

            wallpaperUri?.let {
                setWallpaper(it)
            }
        }

        fun setWallpaper(uri: Uri) {
            try {
                val drawable = contentResolver
                    .openInputStream(uri)
                    ?.use {
                        Drawable.createFromStream(it, null)
                    }

                if (drawable == null) {
                    throw IllegalStateException(
                        "Wallpaper could not be decoded"
                    )
                }

                backgroundDrawable = drawable
                invalidate()

            } catch (_: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Unable to load wallpaper",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        fun updateTilt(x: Float, y: Float) {
            tiltX = (
                tiltX * 0.85f + x * 0.15f
            ).coerceIn(-8f, 8f)

            tiltY = (
                tiltY * 0.85f + y * 0.15f
            ).coerceIn(-8f, 8f)

            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)

            val now = System.nanoTime()

            if (lastFrame != 0L) {
                val delta = (
                    (now - lastFrame) / 1_000_000_000.0
                ).coerceIn(0.0, 0.05)

                rotation += delta * 0.45
            }

            lastFrame = now

            drawBackground(canvas)
            drawCenter(canvas)
            drawOrbit(canvas)

            postInvalidateOnAnimation()
        }

        private fun drawBackground(canvas: Canvas) {
            val drawable = backgroundDrawable

            if (drawable != null) {
                drawable.setBounds(
                    0,
                    0,
                    width,
                    height
                )

                drawable.draw(canvas)

                paint.shader = null
                paint.color = Color.argb(
                    115,
                    3,
                    8,
                    22
                )

                canvas.drawRect(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    paint
                )

            } else {
                canvas.drawColor(
                    Color.rgb(5, 9, 25)
                )

                paint.shader = RadialGradient(
                    width / 2f,
                    height / 2f,
                    width * 0.75f,
                    intArrayOf(
                        Color.rgb(20, 50, 85),
                        Color.rgb(5, 9, 25)
                    ),
                    null,
                    Shader.TileMode.CLAMP
                )

                canvas.drawRect(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    paint
                )

                paint.shader = null
            }
        }

        private fun drawCenter(canvas: Canvas) {
            val cx = width / 2f + tiltX * 2f
            val cy = height / 2f - dp(25) + tiltY * 2f

            paint.color = Color.argb(
                45,
                70,
                190,
                255
            )

            canvas.drawCircle(
                cx,
                cy,
                dp(105).toFloat(),
                paint
            )

            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(38).toFloat()

            paint.typeface = Typeface.create(
                "sans-serif-light",
                Typeface.NORMAL
            )

            val time = SimpleDateFormat(
                "hh:mm",
                Locale.getDefault()
            ).format(Date())

            canvas.drawText(
                time,
                cx,
                cy - dp(3),
                paint
            )

            paint.textSize = dp(13).toFloat()
            paint.color = Color.LTGRAY

            val date = SimpleDateFormat(
                "EEEE, dd MMM",
                Locale.getDefault()
            ).format(Date())

            canvas.drawText(
                date,
                cx,
                cy + dp(25),
                paint
            )
        }

        private fun drawOrbit(canvas: Canvas) {
            val cx = width / 2f + tiltX * 2f
            val cy = height / 2f - dp(25) + tiltY * 2f

            val radiusX = width * 0.39f
            val radiusY = height * 0.29f

            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dp(1).toFloat()
            paint.color = Color.argb(
                120,
                70,
                200,
                255
            )

            canvas.drawOval(
                cx - radiusX,
                cy - radiusY,
                cx + radiusX,
                cy + radiusY,
                paint
            )

            paint.style = Paint.Style.FILL

            iconPositions.clear()

            if (apps.isEmpty()) return

            val visibleCount = minOf(
                apps.size,
                MAX_VISIBLE_APPS
            )

            for (i in 0 until visibleCount) {

                val angle =
                    rotation + (2.0 * PI * i / visibleCount)

                val x = cx +
                    cos(angle).toFloat() * radiusX

                val y = cy +
                    sin(angle).toFloat() * radiusY

                val depth = (
                    sin(angle).toFloat() + 1f
                ) / 2f

                val scale = 0.72f + depth * 0.38f
                val size = iconSize * scale

                iconPositions.add(
                    Triple(x, y, apps[i])
                )

                drawAppIcon(
                    canvas,
                    apps[i],
                    x,
                    y,
                    size
                )
            }
        }

        private fun drawAppIcon(
            canvas: Canvas,
            app: ResolveInfo,
            x: Float,
            y: Float,
            size: Float
        ) {
            val drawable = try {
                app.loadIcon(packageManager)
            } catch (_: Exception) {
                null
            } ?: return

            val save = canvas.save()

            canvas.translate(x, y)

            canvas.scale(
                size / iconSize,
                size / iconSize
            )

            val half = iconSize / 2f

            val rect = RectF(
                -half,
                -half,
                half,
                half
            )

            val radius = if (squareIcons) {
                dp(9).toFloat()
            } else {
                half
            }

            paint.color = Color.argb(
                100,
                0,
                0,
                0
            )

            canvas.drawRoundRect(
                rect,
                radius,
                radius,
                paint
            )

            val iconSave = canvas.save()

            val path = Path()

            if (squareIcons) {
                path.addRoundRect(
                    rect,
                    radius,
                    radius,
                    Path.Direction.CW
                )
            } else {
                path.addCircle(
                    0f,
                    0f,
                    half,
                    Path.Direction.CW
                )
            }

            canvas.clipPath(path)

            drawable.setBounds(
                (-half).toInt(),
                (-half).toInt(),
                half.toInt(),
                half.toInt()
            )

            drawable.draw(canvas)

            canvas.restoreToCount(iconSave)
            canvas.restoreToCount(save)

            val label = try {
                app.loadLabel(packageManager).toString()
            } catch (_: Exception) {
                "App"
            }

            textPaint.textSize = dp(11).toFloat()

            canvas.drawText(
                label.take(14),
                x,
                y + size / 2f + dp(16),
                textPaint
            )
        }

        override fun onTouchEvent(
            event: MotionEvent
        ): Boolean {

            if (event.action == MotionEvent.ACTION_UP) {

                val nearest = iconPositions.minByOrNull {
                    val dx = event.x - it.first
                    val dy = event.y - it.second

                    dx * dx + dy * dy
                }

                if (nearest != null) {

                    val dx = event.x - nearest.first
                    val dy = event.y - nearest.second

                    val hitRadius = iconSize * 0.9f

                    if (
                        dx * dx + dy * dy <
                        hitRadius * hitRadius
                    ) {
                        openApp(nearest.third)
                    }
                }

                performClick()
            }

            return true
        }

        private fun openApp(app: ResolveInfo) {
            val launchIntent = Intent(
                Intent.ACTION_MAIN
            ).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)

                setClassName(
                    app.activityInfo.packageName,
                    app.activityInfo.name
                )
            }

            try {
                startActivity(launchIntent)

            } catch (_: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Unable to open app",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }
}
