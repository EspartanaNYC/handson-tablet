package app.handson.celular

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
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

        if (p.pausado) {
            pilula(c, "⏸  HandsOn pausado · feche a mão para voltar", cx, 64 * dp, OURO_CLARO, 15f)
        } else {
            if (p.cursorX >= 0) {
                // como um mouse de verdade, a seta não some: sem mão na câmera ela fica apagadinha
                if (!p.maoVista) c.saveLayerAlpha(null, 110)
                desenharCursor(c, p, agora)
                if (!p.maoVista) c.restore()
            }
            if (p.maoVista && p.fps > 0.5f && p.fps < 17f)
                pilula(c, "Pouca luz: leitura lenta (${p.fps.toInt()} quadros/s)", cx, height - 104 * dp + onde[1], OURO_CLARO, 13f)
            if (agora < p.avisoAte && p.aviso.isNotEmpty()) pilula(c, p.aviso, cx, 64 * dp, OURO, 17f)
            if (p.dica.isNotEmpty() && p.maoVista) pilula(c, p.dica, cx, height - 60 * dp + onde[1], Color.WHITE, 14f)
        }
        c.restore()
    }

    /** Seta de mouse (a ponta é o ponto do clique), em unidades de "pixel de seta". */
    private val seta = Path().apply {
        moveTo(0f, 0f); lineTo(0f, 17f); lineTo(4.2f, 13.2f); lineTo(7f, 19.6f); lineTo(9.6f, 18.5f)
        lineTo(6.9f, 12.2f); lineTo(12.3f, 12.2f); close()
    }
    private val setaNaTela = Path()
    private val m = Matrix()

    private fun desenharCursor(c: Canvas, p: Painel, agora: Double) {
        val x = p.cursorX; val y = p.cursorY
        val k = 1.55f * dp                      // tamanho da seta
        // dedo virtual encostado (rolagem / arrasto)
        if (p.dedoAtivo && p.dedoX >= 0) {
            cheio.color = Color.argb(60, 224, 38, 43); c.drawCircle(p.dedoX, p.dedoY, 24 * dp, cheio)
            traco.color = VERMELHO; traco.strokeWidth = 2f * dp; c.drawCircle(p.dedoX, p.dedoY, 17 * dp, traco)
        }
        // a pinça vai fechando: o anel em volta da ponta mostra quanto falta para o clique
        if (p.pose == "mouse" && (p.pinca > 0.05f || p.apertado)) {
            val r = 11 * dp
            ret.set(x - r, y - r, x + r, y + r)
            if (p.apertado) {
                cheio.color = Color.argb(150, 224, 38, 43); c.drawCircle(x, y, r, cheio)
            } else {
                traco.color = VERMELHO; traco.strokeWidth = 3f * dp
                c.drawArc(ret, -90f, 360f * p.pinca, false, traco)
            }
        }
        m.reset(); m.postScale(k, k); m.postTranslate(x, y)
        seta.transform(m, setaNaTela)
        // sombra
        c.save(); c.translate(1.5f * dp, 2f * dp)
        cheio.color = Color.argb(90, 0, 0, 0); c.drawPath(setaNaTela, cheio)
        c.restore()
        cheio.color = if (p.apertado) OURO_CLARO else Color.WHITE
        c.drawPath(setaNaTela, cheio)
        traco.color = Color.BLACK; traco.strokeWidth = 1.4f * dp; traco.strokeJoin = Paint.Join.ROUND
        c.drawPath(setaNaTela, traco)

        val nome = when (p.pose) {
            "dois" -> "Rolar · para o lado vira a tela"
            "mindinho" -> if (agora - p.volumeEm < 0.5) (if (p.volumeDir > 0) "Volume +" else "Volume −") else "Volume: suba ou desça a mão"
            "mao" -> "Apps abertos"
            else -> null
        }
        if (nome != null) {
            val abaixo = y + 60 * dp < height - 140 * dp + onde[1]
            pilula(c, nome, x + 20 * dp, if (abaixo) y + 48 * dp else y - 24 * dp, OURO, 13f)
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
