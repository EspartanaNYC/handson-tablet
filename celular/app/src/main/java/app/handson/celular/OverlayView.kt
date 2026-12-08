package app.handson.celular

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View

/** Desenha por cima de tudo: o cursor, o dedo virtual e os avisos curtos. */
class OverlayView(context: Context) : View(context) {

    var painel: Painel? = null

    private val dp = resources.displayMetrics.density
    private val OURO = Color.rgb(232, 176, 74)
    private val OURO_CLARO = Color.rgb(255, 222, 150)
    private val VERMELHO = Color.rgb(224, 38, 43)
    private val FUNDO = Color.argb(222, 22, 8, 8)

    private val traco = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val cheio = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val onde = IntArray(2)
    private val ret = RectF()

    override fun onDraw(c: Canvas) {
        val p = painel ?: return
        getLocationOnScreen(onde)
        c.save()
        c.translate(-onde[0].toFloat(), -onde[1].toFloat())   // desenha em coordenadas da tela inteira
        val agora = p.agora
        val cx = width / 2f + onde[0]

        if (p.maoVista && p.cursorX >= 0) desenharCursor(c, p, agora)
        if (agora < p.avisoAte && p.aviso.isNotEmpty()) pilula(c, p.aviso, cx, 64 * dp, OURO, 17f)
        if (p.podeVoltar) pilula(c, "🖐  Abra a mão para voltar ao app", cx, height - 110 * dp + onde[1], OURO_CLARO, 15f)
        if (p.dica.isNotEmpty() && p.maoVista) pilula(c, p.dica, cx, height - 60 * dp + onde[1], Color.WHITE, 14f)
        c.restore()
    }

    private fun desenharCursor(c: Canvas, p: Painel, agora: Double) {
        val x = p.cursorX; val y = p.cursorY
        val r = 15 * dp
        cheio.color = Color.argb(45, 224, 38, 43)
        c.drawCircle(x, y, r * 1.8f, cheio)
        traco.color = OURO; traco.strokeWidth = 2.5f * dp
        c.drawCircle(x, y, r, traco)
        val rot = ((SystemClock.uptimeMillis() / 6) % 360).toFloat()
        ret.set(x - r - 6 * dp, y - r - 6 * dp, x + r + 6 * dp, y + r + 6 * dp)
        traco.strokeWidth = 1.5f * dp; traco.color = OURO_CLARO
        c.drawArc(ret, rot, 40f, false, traco); c.drawArc(ret, rot + 180, 40f, false, traco)
        // a pinça vai fechando: o anel vermelho mostra quanto falta para o clique
        if (p.pinca > 0.05f && !p.apertado && p.pose == "mouse") {
            traco.color = VERMELHO; traco.strokeWidth = 3.5f * dp
            ret.set(x - r, y - r, x + r, y + r)
            c.drawArc(ret, -90f, 360f * p.pinca, false, traco)
        }
        cheio.color = if (p.apertado) VERMELHO else Color.argb(230, 224, 38, 43)
        c.drawCircle(x, y, if (p.apertado) r * 0.75f else 4.5f * dp, cheio)
        // dedo virtual encostado (rolagem / arrasto)
        if (p.dedoAtivo && p.dedoX >= 0) {
            cheio.color = Color.argb(70, 224, 38, 43); c.drawCircle(p.dedoX, p.dedoY, 26 * dp, cheio)
            cheio.color = Color.argb(200, 255, 222, 150); c.drawCircle(p.dedoX, p.dedoY, 8 * dp, cheio)
            traco.color = VERMELHO; traco.strokeWidth = 2f * dp; c.drawCircle(p.dedoX, p.dedoY, 19 * dp, traco)
        }
        val nome = when (p.pose) {
            "dois" -> "Rolando"
            "mindinho" -> if (agora - p.volumeEm < 0.5) (if (p.volumeDir > 0) "Volume +" else "Volume −") else "Volume: suba ou desça a mão"
            "punho" -> "Apps abertos"
            "mao" -> if (p.podeVoltar) "Voltando…" else null
            else -> null
        }
        if (nome != null) {
            // perto da borda de baixo, o nome vai para cima do cursor
            val abaixo = y + r + 30 * dp < height - 140 * dp + onde[1]
            pilula(c, nome, x, if (abaixo) y + r + 30 * dp else y - r - 30 * dp, OURO, 13f)
        }
    }

    private fun pilula(c: Canvas, s: String, cx: Float, cy: Float, cor: Int, tamanho: Float) {
        texto.textSize = tamanho * dp
        val tw = texto.measureText(s)
        val ph = tamanho * dp * 1.9f
        val lo = tw / 2 + 22 * dp + onde[0]; val hi = onde[0] + width - tw / 2 - 22 * dp
        val meio = if (lo <= hi) cx.coerceIn(lo, hi) else onde[0] + width / 2f
        ret.set(meio - tw / 2 - 16 * dp, cy - ph / 2, meio + tw / 2 + 16 * dp, cy + ph / 2)
        cheio.color = FUNDO
        c.drawRoundRect(ret, ph / 2, ph / 2, cheio)
        traco.color = Color.argb(160, Color.red(cor), Color.green(cor), Color.blue(cor)); traco.strokeWidth = 1.3f * dp
        c.drawRoundRect(ret, ph / 2, ph / 2, traco)
        texto.color = cor
        c.drawText(s, meio - tw / 2, cy + tamanho * dp * 0.36f, texto)
    }
}
