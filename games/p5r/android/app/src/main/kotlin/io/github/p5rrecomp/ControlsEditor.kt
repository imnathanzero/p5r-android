package io.github.p5rrecomp

import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.io.File
import java.util.Locale
import kotlin.math.hypot

/**
 * Full-screen Material 3 Expressive editor for NX_TOUCH_LAYOUT in config.txt.
 * Supports touch dragging plus keyboard/D-pad group selection (Tab) and nudging (arrow keys).
 */
class ControlsEditor : ComponentActivity() {
    companion object {
        private val NAMES = arrayOf(
            "A", "B", "X", "Y", "R", "ZR", "L", "ZL", "MINUS", "PLUS",
            "UP", "DOWN", "LEFT", "RIGHT", "STICK", "L3", "R3"
        )
        private val LABELS = arrayOf(
            "A", "B", "X", "Y", "R", "ZR", "L", "ZL", "−", "+",
            "▲", "▼", "◀", "▶", "", "L3", "R3"
        )
        private val DEFAULTS = arrayOf(
            floatArrayOf(0.940f, 0.66f, 0.068f), floatArrayOf(0.875f, 0.80f, 0.068f),
            floatArrayOf(0.875f, 0.52f, 0.068f), floatArrayOf(0.810f, 0.66f, 0.068f),
            floatArrayOf(0.945f, 0.08f, 0.052f), floatArrayOf(0.945f, 0.24f, 0.052f),
            floatArrayOf(0.055f, 0.08f, 0.052f), floatArrayOf(0.055f, 0.24f, 0.052f),
            floatArrayOf(0.440f, 0.07f, 0.045f), floatArrayOf(0.560f, 0.07f, 0.045f),
            floatArrayOf(0.135f, 0.31f, 0.048f), floatArrayOf(0.135f, 0.49f, 0.048f),
            floatArrayOf(0.085f, 0.40f, 0.048f), floatArrayOf(0.185f, 0.40f, 0.048f),
            floatArrayOf(0.150f, 0.76f, 0.120f),
            floatArrayOf(0.055f, 0.58f, 0.046f), floatArrayOf(0.740f, 0.82f, 0.046f)
        )
        private val GROUP = intArrayOf(0, 0, 0, 0, 1, 2, 3, 4, 5, 6, 7, 7, 7, 7, 8, 9, 10)
        private const val GROUP_COUNT = 11
        private const val STICK = 14
    }

    private var pos = Array(NAMES.size) { DEFAULTS[it].clone() }
    private var sizeScale = 1f
    private var canvasSize by mutableStateOf(IntSize.Zero)
    private var dragGroup by mutableIntStateOf(-1)
    private var keyGroup by mutableIntStateOf(-1)
    private var version by mutableIntStateOf(0)

    private fun t(es: String, en: String): String = Lang.t(es, en)
    private fun configFile(): File = File(Launcher.dataDir(), "config.txt")

    private fun radiusPx(i: Int, height: Float): Float =
        pos[i][2] * (if (i == STICK) 1f else sizeScale) * height

    private fun touches(i: Int, w: Float, h: Float): Boolean {
        if (w <= 0f || h <= 0f) return false
        for (j in NAMES.indices) {
            if (GROUP[j] != GROUP[i] &&
                hypot(((pos[i][0] - pos[j][0]) * w).toDouble(), ((pos[i][1] - pos[j][1]) * h).toDouble()) <
                radiusPx(i, h) + radiusPx(j, h)
            ) return true
        }
        return false
    }

    private fun overlapCount(w: Float, h: Float): Int =
        NAMES.indices.count { touches(it, w, h) }

    private fun moveGroup(targetGroup: Int, dx: Float, dy: Float) {
        val w = canvasSize.width.toFloat()
        val h = canvasSize.height.toFloat()
        if (w <= 0f || h <= 0f) return
        var cdx = dx
        var cdy = dy
        for (i in NAMES.indices) {
            if (GROUP[i] != targetGroup) continue
            val rx = radiusPx(i, h) / w
            val ry = radiusPx(i, h) / h
            cdx = cdx.coerceIn(rx - pos[i][0], 1f - rx - pos[i][0])
            cdy = cdy.coerceIn(ry - pos[i][1], 1f - ry - pos[i][1])
        }
        for (i in NAMES.indices) {
            if (GROUP[i] == targetGroup) {
                pos[i][0] += cdx
                pos[i][1] += cdy
            }
        }
        version++
    }

    private fun reset(mirrored: Boolean) {
        pos = Array(NAMES.size) { DEFAULTS[it].clone() }
        if (mirrored) pos[STICK][0] = 1f - pos[STICK][0]
        version++
    }

    private fun parse(layout: String?) {
        if (layout == null) return
        for (item in layout.split(";")) {
            val colon = item.indexOf(':')
            if (colon < 0) continue
            val v = item.substring(colon + 1).split(",")
            if (v.size != 3) continue
            val idx = NAMES.indexOf(item.substring(0, colon))
            if (idx >= 0) {
                try {
                    pos[idx] = floatArrayOf(v[0].toFloat(), v[1].toFloat(), v[2].toFloat())
                } catch (_: NumberFormatException) {
                }
            }
        }
        version++
    }

    private fun serialize(): String = NAMES.indices.joinToString(";") { i ->
        String.format(Locale.US, "%s:%.4f,%.4f,%.4f", NAMES[i], pos[i][0], pos[i][1], pos[i][2])
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val cfg = Launcher.readConfig(configFile())
        sizeScale = (cfg["NX_TOUCH_SIZE"]?.toIntOrNull()?.coerceIn(50, 160) ?: 100) / 100f
        reset(cfg["NX_TOUCH_MIRROR"] == "1")
        parse(cfg["NX_TOUCH_LAYOUT"])

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }

        setContent {
            P5rMd3eTheme {
                // Recompose on position changes.
                @Suppress("UNUSED_VARIABLE")
                val rev = version
                val overlaps = overlapCount(canvasSize.width.toFloat(), canvasSize.height.toFloat())

                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { canvasSize = it }
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val w = size.width.toFloat()
                                            val h = size.height.toFloat()
                                            dragGroup = -1
                                            keyGroup = -1
                                            var best = Float.MAX_VALUE
                                            for (i in NAMES.indices) {
                                                val d = hypot(
                                                    (offset.x - pos[i][0] * w).toDouble(),
                                                    (offset.y - pos[i][1] * h).toDouble()
                                                ).toFloat() / radiusPx(i, h)
                                                if (d < 1.3f && d < best) {
                                                    best = d
                                                    dragGroup = GROUP[i]
                                                }
                                            }
                                            version++
                                        },
                                        onDragEnd = {
                                            dragGroup = -1
                                            version++
                                        },
                                        onDragCancel = {
                                            dragGroup = -1
                                            version++
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            if (dragGroup >= 0 && size.width > 0 && size.height > 0) {
                                                moveGroup(
                                                    dragGroup,
                                                    dragAmount.x / size.width.toFloat(),
                                                    dragAmount.y / size.height.toFloat()
                                                )
                                            }
                                        }
                                    )
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            val dash = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 5.dp.toPx()))
                            for (i in NAMES.indices) {
                                val cx = pos[i][0] * w
                                val cy = pos[i][1] * h
                                val r = radiusPx(i, h)
                                val bad = touches(i, w, h)
                                val held = GROUP[i] == dragGroup || GROUP[i] == keyGroup

                                drawCircle(
                                    color = when {
                                        bad -> P5rColors.PrimaryContainer
                                        held -> P5rColors.SecondaryContainer
                                        else -> P5rColors.SurfaceHighest
                                    },
                                    radius = r,
                                    center = Offset(cx, cy)
                                )
                                drawCircle(
                                    color = if (bad || held) P5rColors.Primary else P5rColors.Outline,
                                    radius = r,
                                    center = Offset(cx, cy),
                                    style = Stroke(
                                        width = (if (held) 3.dp else 2.dp).toPx(),
                                        pathEffect = if (bad) dash else null
                                    )
                                )

                                labelPaint.color = when {
                                    bad -> P5rColors.OnPrimaryContainer
                                    held -> P5rColors.OnSecondaryContainer
                                    else -> P5rColors.OnSurface
                                }.toArgb()
                                labelPaint.textSize = if (i == STICK) r * 0.35f else r * 0.78f
                                val text = if (i == STICK) "Stick" else LABELS[i]
                                drawContext.canvas.nativeCanvas.drawText(
                                    text,
                                    cx,
                                    cy - (labelPaint.ascent() + labelPaint.descent()) / 2f,
                                    labelPaint
                                )

                                if (bad) {
                                    val br = maxOf(9.dp.toPx(), r * 0.28f)
                                    val bx = cx + r * 0.72f
                                    val by = cy - r * 0.72f
                                    drawCircle(color = P5rColors.Primary, radius = br, center = Offset(bx, by))
                                    labelPaint.color = P5rColors.OnPrimary.toArgb()
                                    labelPaint.textSize = br * 1.45f
                                    drawContext.canvas.nativeCanvas.drawText(
                                        "!",
                                        bx,
                                        by - (labelPaint.ascent() + labelPaint.descent()) / 2f,
                                        labelPaint
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = P5rColors.SurfaceContainer.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.align(Alignment.Center)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                            ) {
                                Text(
                                    text = t(
                                        "Arrastra los controles para moverlos. Cruceta y A B X Y se mueven juntos.\n" +
                                            "Círculos rojos discontinuos con ! se tocan. Tab elige y las flechas ajustan.",
                                        "Drag controls to move them. D-pad and A B X Y move together.\n" +
                                            "Dashed red rings with ! overlap. Tab selects and arrows nudge."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (overlaps > 0) {
                                    Spacer(Modifier.height(8.dp))
                                    StatusPill(
                                        text = "! " + Lang.f("Controles superpuestos: %d", "Overlapping controls: %d", overlaps),
                                        ready = false,
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedButton(
                                        onClick = { reset(Launcher.readConfig(configFile())["NX_TOUCH_MIRROR"] == "1") },
                                        shapes = ButtonDefaults.shapes(),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(t("Restablecer", "Reset"))
                                    }
                                    FilledTonalButton(
                                        onClick = { finish() },
                                        shapes = ButtonDefaults.shapes(),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(t("Cancelar", "Cancel"))
                                    }
                                    ExpressivePrimaryButton(
                                        text = t("Guardar", "Save"),
                                        onClick = {
                                            val cur = Launcher.readConfig(configFile())
                                            cur["NX_TOUCH_LAYOUT"] = serialize()
                                            if (Launcher.writeConfig(configFile(), cur)) {
                                                Toast.makeText(
                                                    this@ControlsEditor,
                                                    t("Controles guardados", "Controls saved"),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                finish()
                                            } else {
                                                Toast.makeText(
                                                    this@ControlsEditor,
                                                    t("No se pudo guardar config.txt", "Could not write config.txt"),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
            finish()
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_TAB -> {
                if (event.isShiftPressed) {
                    if (keyGroup <= 0) {
                        keyGroup = -1
                        version++
                        return false
                    }
                    keyGroup--
                } else {
                    if (keyGroup >= GROUP_COUNT - 1) {
                        keyGroup = -1
                        version++
                        return false
                    }
                    keyGroup++
                }
                version++
                return true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                keyGroup = (keyGroup + 1) % GROUP_COUNT
                version++
                return true
            }
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                keyGroup = if (keyGroup <= 0) GROUP_COUNT - 1 else keyGroup - 1
                version++
                return true
            }
        }
        if (keyGroup >= 0) {
            val step = if (event.isShiftPressed) 0.03f else 0.01f
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> moveGroup(keyGroup, -step, 0f)
                KeyEvent.KEYCODE_DPAD_RIGHT -> moveGroup(keyGroup, step, 0f)
                KeyEvent.KEYCODE_DPAD_UP -> moveGroup(keyGroup, 0f, -step)
                KeyEvent.KEYCODE_DPAD_DOWN -> moveGroup(keyGroup, 0f, step)
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
            )
    }
}
