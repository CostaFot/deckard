package com.costafotiadis.deckard.looks.slop

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope

/** One run of goo: from [x], [y] down by [length], with a drop of [radius] at the end. All in pixels. */
data class Drip(val x: Float, val y: Float, val length: Float, val radius: Float)

/** How many of them the shader has room for. */
const val DRIPS = 10

/**
 * Pink slime, which is what they call news that a machine writes by the yard. Everything given to
 * [draw] runs together the way liquid does, and is lit from the top left so that it looks wet.
 */
class Goo {
    private val shader: RuntimeShader? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) build() else null

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun build() = RuntimeShader(SOURCE)

    /**
     * Pours [pool] and [drips]. [seconds] keeps the surface moving, [clear] is how much of what is under it
     * can be seen, from [clearFrom] down, and [shown] fades the whole of it.
     */
    fun draw(
        scope: DrawScope,
        pool: Rect,
        drips: List<Drip>,
        seconds: Float,
        round: Float,
        clear: Float = 0f,
        clearFrom: Float = 0f,
        shown: Float = 1f,
    ) = with(scope) {
        val brush = shader
        if (brush == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            flat(this, pool, drips, round, shown)
            return@with
        }
        val packed = FloatArray(DRIPS * 4) { -9_999f }
        drips.take(DRIPS).forEachIndexed { i, drip ->
            packed[i * 4] = drip.x
            packed[i * 4 + 1] = drip.y
            packed[i * 4 + 2] = drip.length
            packed[i * 4 + 3] = drip.radius
        }
        brush.setFloatUniform("u", density)
        brush.setFloatUniform("t", seconds)
        brush.setFloatUniform("pool", pool.left, pool.top, pool.right, pool.bottom)
        brush.setFloatUniform("rounding", round * density)
        brush.setFloatUniform("drips", packed)
        brush.setFloatUniform("clear", clear)
        brush.setFloatUniform("clearFrom", clearFrom)
        brush.setFloatUniform("shown", shown)
        drawRect(ShaderBrush(brush))
    }

    /** The same shape without the light, for phones older than Android 13. */
    private fun flat(scope: DrawScope, pool: Rect, drips: List<Drip>, round: Float, shown: Float) = with(scope) {
        val color = Color(0xFFF06BA8).copy(alpha = shown)
        if (!pool.isEmpty) drawRoundRect(color, pool.topLeft, pool.size, CornerRadius(round * density))
        drips.forEach {
            drawLine(color, Offset(it.x, it.y), Offset(it.x, it.y + it.length), it.radius * 1.3f)
            drawCircle(color, it.radius, Offset(it.x, it.y + it.length))
        }
    }

    private companion object {
        const val SOURCE = """
            uniform float u;
            uniform float t;
            uniform float4 pool;
            uniform float rounding;
            uniform float4 drips[10];
            uniform float clear;
            uniform float clearFrom;
            uniform float shown;

            float smin(float a, float b, float k) {
                float h = max(k - abs(a - b), 0.0) / k;
                return min(a, b) - h * h * k * 0.25;
            }

            float slab(float2 p) {
                float2 c = (pool.xy + pool.zw) * 0.5;
                float2 b = (pool.zw - pool.xy) * 0.5;
                if (b.x <= 0.5 || b.y <= 0.5) return 9999.0;
                float r = min(rounding, min(b.x, b.y));
                float2 q = abs(p - c) - b + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            float run(float2 p, float4 d) {
                float2 a = p - d.xy;
                float h = clamp(a.y / max(d.z, 0.001), 0.0, 1.0);
                float neck = length(a - float2(0.0, d.z * h)) - d.w * (0.86 - 0.34 * sin(h * 3.14159));
                float drop = length((a - float2(0.0, d.z)) * float2(1.0, 0.86)) - d.w;
                return smin(neck, drop, d.w * 0.9);
            }

            float shape(float2 p) {
                float2 q = p;
                q.y += (sin(p.x / (31.0 * u) + t * 1.1) * 1.7 + sin(p.x / (13.0 * u) - t * 0.7) * 0.8) * u;
                q.x += sin(p.y / (37.0 * u) + t * 0.8) * 1.3 * u;
                float d = slab(q);
                for (int i = 0; i < 10; i++) {
                    if (drips[i].w > 0.0) d = smin(d, run(p, drips[i]), 15.0 * u);
                }
                return d;
            }

            float height(float2 p) {
                float d = shape(p);
                float r = 12.0 * u;
                float k = 1.0 - clamp(-d / r, 0.0, 1.0);
                float dome = sqrt(max(1.0 - k * k, 0.0)) * r;
                float lumps = sin(p.x / (19.0 * u) + sin(p.y / (27.0 * u) + t * 0.6) * 1.5 + t * 0.4)
                    * sin(p.y / (15.0 * u) - t * 0.8 + sin(p.x / (37.0 * u)) * 1.8);
                return dome + lumps * 3.5 * u * (1.0 - k);
            }

            half4 main(float2 p) {
                float d = shape(p);
                if (d > 14.0 * u) return half4(0.0);
                float cover = clamp(0.5 - d, 0.0, 1.0);
                float soft = shape(p - float2(0.0, 4.0 * u));
                float shadow = 0.30 * (1.0 - smoothstep(-6.0 * u, 11.0 * u, soft)) * (1.0 - cover);

                float e = 1.0 * u;
                float hx = height(p + float2(e, 0.0)) - height(p - float2(e, 0.0));
                float hy = height(p + float2(0.0, e)) - height(p - float2(0.0, e));
                float3 n = normalize(float3(-hx, -hy, 2.0 * e));
                float3 l = normalize(float3(-0.42, -0.78, 0.72));
                float lit = dot(n, l);
                float3 deep = float3(0.70, 0.13, 0.42);
                float3 body = float3(0.945, 0.42, 0.665);
                float3 pale = float3(1.0, 0.76, 0.87);
                float3 c = mix(deep, body, smoothstep(-0.35, 0.55, lit));
                c = mix(c, pale, smoothstep(0.70, 1.0, lit) * 0.75);
                float3 r = reflect(float3(0.0, 0.0, -1.0), n);
                float glint = pow(max(dot(r, l), 0.0), 46.0);
                float window = smoothstep(0.52, 0.62, -r.y - 0.35 * r.x) * smoothstep(0.99, 0.80, -r.y);
                float bounce = smoothstep(0.35, 0.9, n.y) * 0.35;
                float sheen = smoothstep(0.10, 0.24, -n.y * 0.86 - n.x * 0.5) * smoothstep(8.0 * u, 16.0 * u, -d) * 0.16;
                c += float3(1.0) * (glint * 0.95 + window * 0.20 + sheen) + float3(1.0, 0.55, 0.62) * bounce;
                c = clamp(c, 0.0, 1.0);
                float through = clear * smoothstep(clearFrom - 14.0 * u, clearFrom + 26.0 * u, p.y);
                float body_alpha = 1.0 - through * smoothstep(0.0, 12.0 * u, -d) * (1.0 - glint);
                float a = cover * body_alpha;
                float all = (a + shadow * (1.0 - a)) * shown;
                return half4(half3(c * a * shown), all);
            }
        """
    }
}
