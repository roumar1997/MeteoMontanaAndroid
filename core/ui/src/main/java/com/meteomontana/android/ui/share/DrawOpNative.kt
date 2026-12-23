package com.meteomontana.android.ui.share

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import com.meteomontana.android.domain.model.DrawOp

/** Ejecuta un DrawOp de renderTopo sobre un Canvas nativo, desplazado (dx,dy). */
fun drawOpNative(op: DrawOp, c: Canvas, dx: Float, dy: Float) {
    when (op) {
        is DrawOp.LinePath -> {
            val path = Path()
            op.pts.forEachIndexed { i, (x, y) ->
                if (i == 0) path.moveTo(x + dx, y + dy) else path.lineTo(x + dx, y + dy)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = op.widthPx; color = op.argb.toInt()
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                val dp = op.dashPattern
                if (dp != null) pathEffect = DashPathEffect(floatArrayOf(dp.first, dp.second), op.dashPhase)
                else if (op.dashed) pathEffect = DashPathEffect(floatArrayOf(20f, 20f), 0f)
            }
            c.drawPath(path, p)
        }
        is DrawOp.FilledCircle -> c.drawCircle(
            op.cx + dx, op.cy + dy, op.radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = op.argb.toInt() }
        )
        is DrawOp.CircleStroke -> c.drawCircle(
            op.cx + dx, op.cy + dy, op.radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = op.strokePx; color = op.argb.toInt()
            }
        )
        is DrawOp.TextLabel -> c.drawText(
            op.text, op.cx + dx, op.cy + dy + op.baselineOffsetPx,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = op.argb.toInt(); textAlign = Paint.Align.CENTER
                textSize = op.sizePx; isFakeBoldText = op.bold
            }
        )
    }
}
