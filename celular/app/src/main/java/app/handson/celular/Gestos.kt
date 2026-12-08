package app.handson.celular

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ─────────────────────────────────────────────────────────────────────────────
// O "cérebro" do HandsOn para celular: lê os 21 pontos da mão e decide o que fazer.
// Versão básica, só com o essencial:
//
//   ☝️  Indicador apontando ........ move o cursor
//   🤏  Polegar + indicador ........ clique (toque na tela)
//   ✌️  Indicador + dedo do meio ... roda do mouse apertada: a página acompanha a mão
//   🤙  Só o mindinho .............. volume: suba a mão = mais alto, desça a mão = mais baixo
//   ✊  Fechar a mão ................ mostra todos os apps abertos
//   🖐  Abrir a mão ................. volta para o app em que você estava
//
// Não depende do Android: é testado no computador com mãos simuladas.
// ─────────────────────────────────────────────────────────────────────────────

/** Ponto da mão (imagem: x, y de 0 a 1; mundo: em metros). */
data class P3(val x: Double, val y: Double, val z: Double)

/** O que o leitor pede para o celular fazer. */
interface Acoes {
    fun dedoDescer(x: Float, y: Float)            // o dedo virtual encosta na tela
    fun dedoMover(x: Float, y: Float)             // ... desliza (segue a mão)
    fun dedoSubir()                               // ... solta
    fun volume(degraus: Int)                      // > 0 aumenta, < 0 diminui
    fun recentes()                                // mostra os apps abertos
    fun voltarAoApp()                             // sai dos apps abertos e volta ao app de antes
    fun som(nome: String)
}

object Ajustes {
    var alcance = 0.60                 // fração da imagem (na altura, com o celular em pé) que cobre a tela inteira
    var ganhoBorda = 0.3
    var suaveMin = 0.6                 // menor = cursor mais firme
    var rolagemGanho = 2.4             // quanto a página anda para cada movimento da mão
    const val SUAVE_VEL = 0.03
    const val ZONA_MORTA = 2.0         // em "pixels virtuais" (maior lado da tela = 1920)
    const val ANTECIPA = 0.022         // s: o cursor "adianta" um pouquinho o movimento (menos atraso)

    const val PINCA_APERTA = 0.33
    const val PINCA_SOLTA = 0.48
    const val PINCA_FILTRO = 5.0
    const val PINCA_REACAO = 2.0
    const val PINCA_CONFIRMA = 2
    const val PINCA_REABRIR = 0.10
    const val PINCA_PISO = 0.01
    const val PINCA_FUNDO = 0.05
    const val FOLGA_TOQUE = 0.03       // fração do menor lado da tela: o dedo só arrasta depois de andar isto

    const val DEDO_ENTRA = 60.0
    const val DEDO_SAI = 95.0
    const val DEDO_BASE_ENTRA = 55.0
    const val DEDO_BASE_SAI = 78.0

    const val VOLUME_PASSO = 0.045     // o quanto subir/descer a mão (fração da imagem) para 1 degrau de volume
    const val RECENTES_PAUSA = 1.5     // s antes de poder abrir os apps de novo
    const val VOLTAR_JANELA = 30.0     // s depois de fechar a mão em que abrir a mão ainda volta ao app
}

/** Quanto tempo cada gesto precisa ficar firme para valer (evita disparar no meio de uma troca). */
val POSE_TEMPO = mapOf(
    "mouse" to 0.04, "dois" to 0.09, "mindinho" to 0.15, "punho" to 0.25, "mao" to 0.15
)

val NOMES_POSE = mapOf(
    "mouse" to "Cursor", "dois" to "Rolando", "mindinho" to "Volume",
    "punho" to "Apps abertos", "mao" to "Mão aberta"
)

fun limitar(v: Double, lo: Double, hi: Double) = if (v < lo) lo else if (v > hi) hi else v

private fun d3(a: P3, b: P3) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z))

private fun angulo(a: P3, b: P3, c: P3): Double {
    val ux = a.x - b.x; val uy = a.y - b.y; val uz = a.z - b.z
    val vx = c.x - b.x; val vy = c.y - b.y; val vz = c.z - b.z
    val n = sqrt(ux * ux + uy * uy + uz * uz) * sqrt(vx * vx + vy * vy + vz * vz)
    if (n < 1e-9) return 180.0
    return Math.toDegrees(acos(limitar((ux * vx + uy * vy + uz * vz) / n, -1.0, 1.0)))
}

/** Medidas de um quadro da mão. */
class Analise(
    val pontos: List<P3>,            // imagem (0..1)
    val ancoraX: Double, val ancoraY: Double,   // centro da palma (fica parado na pinça)
    val curvas: DoubleArray, val bases: DoubleArray,
    val fechados: BooleanArray,
    val indAberto: Boolean,
    var pinI: Double,                // distância polegar–indicador (em "palmas")
    val tamanho: Double,
) {
    var esticados = BooleanArray(4)
}

/** img = pontos na imagem (0..1); q = pontos no mundo (metros); aspecto = largura / altura da imagem. */
fun analisar(img: List<P3>, q: List<P3>, aspecto: Double): Analise {
    val palma = d3(q[0], q[9]).let { if (it < 1e-6) 1e-6 else it }
    fun dobra(a: Int, b: Int, c: Int) = 180.0 - angulo(q[a], q[b], q[c])
    val curvas = DoubleArray(4); val bases = DoubleArray(4)
    val fechados = BooleanArray(4); val abertos = BooleanArray(4)
    for ((i, base) in intArrayOf(5, 9, 13, 17).withIndex()) {
        val pip = base + 1; val dip = base + 2; val ponta = base + 3
        curvas[i] = dobra(base, pip, dip) + dobra(pip, dip, ponta)
        bases[i] = dobra(0, base, pip)
        fechados[i] = d3(q[ponta], q[0]) < d3(q[pip], q[0])
        abertos[i] = d3(q[ponta], q[base]) / palma > 0.45
    }
    val ax = intArrayOf(0, 5, 9, 13, 17).sumOf { img[it].x } / 5.0
    val ay = intArrayOf(0, 5, 9, 13, 17).sumOf { img[it].y } / 5.0
    val tam = hypot((img[0].x - img[9].x) * aspecto, img[0].y - img[9].y) / max(aspecto, 1.0)
    val pin = d3(q[4], q[8]) / palma
    return Analise(img, ax, ay, curvas, bases, fechados, abertos[0], pin, tam)
}

class OneEuro(var minCorte: Double, var beta: Double, private val dCorte: Double = 1.0) {
    private var xAnt: Double? = null
    private var dxAnt = 0.0
    private var tAnt = 0.0
    var velocidade = 0.0
        private set
    private fun alfa(corte: Double, dt: Double): Double {
        val tau = 1.0 / (2 * Math.PI * corte)
        return 1.0 / (1.0 + tau / dt)
    }
    fun reset() { xAnt = null; velocidade = 0.0; dxAnt = 0.0 }
    fun filtrar(x: Double, t: Double): Double {
        val ant = xAnt
        if (ant == null) { xAnt = x; tAnt = t; return x }
        val dt = max(t - tAnt, 1e-3)
        val dx = (x - ant) / dt
        val dxF = dxAnt + alfa(dCorte, dt) * (dx - dxAnt)
        val corte = minCorte + beta * abs(dxF)
        val xF = ant + alfa(corte, dt) * (x - ant)
        xAnt = xF; dxAnt = dxF; tAnt = t
        velocidade = dxF
        return xF
    }
}

/** Cursor firme e rápido: filtro adaptativo, zona morta que se ajusta ao tremor e uma leve antecipação. */
class Estabilizador {
    private val fx = OneEuro(Ajustes.suaveMin, Ajustes.SUAVE_VEL)
    private val fy = OneEuro(Ajustes.suaveMin, Ajustes.SUAVE_VEL)
    private var pos: DoubleArray? = null
    private var ruido = Ajustes.ZONA_MORTA / 1.2
    private var vel = 0.0
    private var tAnt = 0.0
    fun reset() { fx.reset(); fy.reset(); pos = null }
    /** x, y em pixels virtuais. firme = mais suave (durante a pinça). */
    fun filtrar(x: Double, y: Double, t: Double, firme: Boolean = false): DoubleArray {
        val k = if (firme) 0.45 else 1.0
        fx.minCorte = Ajustes.suaveMin * k; fy.minCorte = Ajustes.suaveMin * k
        val a = fx.filtrar(x, t); val b = fy.filtrar(y, t)
        val p = pos
        if (p == null) { pos = doubleArrayOf(a, b); tAnt = t; return pos!!.copyOf() }
        if (vel < 120) ruido += 0.04 * (hypot(x - a, y - b) - ruido)
        val zona = limitar(1.2 * ruido, Ajustes.ZONA_MORTA, 7.0) * (if (firme) 1.6 else 1.0)
        val dx = a - p[0]; val dy = b - p[1]; val d = hypot(dx, dy)
        val dt = max(t - tAnt, 1e-3); tAnt = t
        if (d > zona) {
            val f = (d - zona) / d
            p[0] += dx * f; p[1] += dy * f
            vel = d * f / dt
        } else vel = 0.0
        val lead = if (vel > 250 && !firme) Ajustes.ANTECIPA else 0.0
        return doubleArrayOf(p[0] + fx.velocidade * lead, p[1] + fy.velocidade * lead)
    }
}

/** Posição na área (0..1) com mais alcance perto das bordas; o meio continua preciso. */
fun borda(u: Double): Double {
    val d = u - 0.5
    return limitar(0.5 + d * (1 + Ajustes.ganhoBorda * (2 * abs(d)) * (2 * abs(d))), 0.0, 1.0)
}

/** Estado para o desenho na tela. */
class Painel {
    @Volatile var cursorX = -1f
    @Volatile var cursorY = -1f
    @Volatile var maoVista = false
    @Volatile var pose: String? = null
    @Volatile var apertado = false
    @Volatile var pinca = 0f                   // 0 = aberta, 1 = fechada
    @Volatile var aviso = ""
    @Volatile var avisoAte = 0.0
    @Volatile var dica = ""
    @Volatile var fps = 0f
    @Volatile var dedoX = -1f                  // dedo virtual encostado na tela
    @Volatile var dedoY = -1f
    @Volatile var dedoAtivo = false
    @Volatile var volumeEm = -10.0
    @Volatile var volumeDir = 0
    @Volatile var podeVoltar = false           // apps abertos na tela: abrir a mão volta ao app
    @Volatile var agora = 0.0
}

class Leitor(private val acoes: Acoes, var larguraTela: Int, var alturaTela: Int) {
    val painel = Painel()
    /** largura / altura da imagem da câmera (já girada). */
    @Volatile var aspectoImagem = 0.75

    var pose: String? = null
        private set
    private var candidata: String? = null
    private var candidataDesde = 0.0
    private val dedosEst = BooleanArray(4)
    private val pinFiltro = OneEuro(Ajustes.PINCA_FILTRO, Ajustes.PINCA_REACAO)
    private val estab = Estabilizador()
    private var cursor = floatArrayOf(-1f, -1f)
    private val historico = ArrayDeque<Pair<Double, FloatArray>>()
    private var ultimoT = 0.0
    private var ultimaVista = -10.0

    // pinça / clique
    private var apertado = false
    private var armado = true
    private var quadrosFechada = 0
    private var pinMin: Double? = null
    private var tApertou = 0.0
    private var pontoApertou = floatArrayOf(0f, 0f)
    private var dedoNaTela = false
    private var arrastou = false

    // rolagem (roda apertada)
    private val rolX = OneEuro(3.0, 0.5)
    private val rolY = OneEuro(3.0, 0.5)
    private var rolRef: DoubleArray? = null
    private var rolInicio = floatArrayOf(0f, 0f)
    private var rolando = false

    // volume, apps abertos e voltar
    private var volY: Double? = null
    private var punhoFeito = false
    private var recentesEm = -100.0
    private var podeVoltarAte = -1.0
    private var maoFeita = false

    private fun avisar(texto: String, t: Double, dur: Double = 0.9) {
        painel.aviso = texto; painel.avisoAte = t + dur
    }

    private fun soltarTudo() {
        if (dedoNaTela || rolando) acoes.dedoSubir()
        dedoNaTela = false; rolando = false
        apertado = false; quadrosFechada = 0; pinMin = null
        painel.apertado = false; painel.dedoAtivo = false
    }

    // ── quadro sem mão ──
    fun semMao(t: Double) {
        painel.agora = t
        painel.podeVoltar = t < podeVoltarAte
        if (t - ultimaVista < 0.25) return       // a câmera perdeu a mão por um instante
        if (apertado) soltarPinca(t)
        if (rolando) pararRolagem()
        soltarTudo()
        painel.maoVista = false
        painel.dica = ""
        pose = null; candidata = null
        estab.reset(); pinFiltro.reset()
    }

    // ── quadro com mão ──
    fun quadro(g: Analise, t: Double) {
        ultimaVista = t; ultimoT = t
        painel.agora = t
        painel.maoVista = true
        g.pinI = pinFiltro.filtrar(g.pinI, t)
        dedos(g)
        painel.pinca = limitar((0.9 - g.pinI) / (0.9 - Ajustes.PINCA_APERTA), 0.0, 1.0).toFloat()
        painel.dica = when {
            g.tamanho > 0.45 -> "Mão perto demais: afaste um pouco"
            g.tamanho < 0.09 -> "Mão longe: chegue mais perto da câmera"
            else -> ""
        }
        val antes = pose
        estabilizar(classificar(g), t)
        if (pose != antes) mudouPose(antes, t)
        painel.pose = pose
        when (pose) {
            "mouse" -> { moverCursor(g, t, mover = true); pinca(g, t) }
            "dois" -> { moverCursor(g, t, mover = false); rolar(g, t) }
            "mindinho" -> { moverCursor(g, t, mover = false); volume(g, t) }
            "punho" -> { moverCursor(g, t, mover = false); punho(t) }
            "mao" -> { moverCursor(g, t, mover = false); maoAberta(t) }
            else -> moverCursor(g, t, mover = false)
        }
        painel.podeVoltar = t < podeVoltarAte
    }

    private fun mudouPose(antes: String?, t: Double) {
        if (antes == "mouse" && apertado && pose != "mouse") soltarPinca(t)
        if (antes == "dois" && rolando) pararRolagem()
        when (pose) {
            "mindinho" -> volY = null
            "punho" -> punhoFeito = false
            "mao" -> maoFeita = false
            "dois" -> rolRef = null
        }
    }

    private fun dedos(g: Analise) {
        for (i in 0 until 4) {
            dedosEst[i] = if (dedosEst[i]) g.curvas[i] < Ajustes.DEDO_SAI && g.bases[i] < Ajustes.DEDO_BASE_SAI
            else g.curvas[i] < Ajustes.DEDO_ENTRA && g.bases[i] < Ajustes.DEDO_BASE_ENTRA
        }
        g.esticados = dedosEst.copyOf()
    }

    private fun limiteSoltar(): Double {
        val pm = pinMin ?: return Ajustes.PINCA_SOLTA
        if (apertado && ultimoT - tApertou > 0.5) return Ajustes.PINCA_SOLTA
        return max(Ajustes.PINCA_APERTA + Ajustes.PINCA_PISO, min(Ajustes.PINCA_SOLTA, pm + Ajustes.PINCA_REABRIR))
    }

    fun classificar(g: Analise): String {
        val e = g.esticados
        if (apertado && g.pinI < limiteSoltar()) return "mouse"
        if (g.pinI < Ajustes.PINCA_APERTA && g.indAberto) return "mouse"
        if (!e[0] && !e[1] && !e[2] && e[3]) return "mindinho"
        if (e.all { it }) return "mao"
        if (e[0] && e[1] && !e[3]) return "dois"
        if (g.fechados.all { it } && !g.indAberto) return "punho"
        return "mouse"
    }

    private fun estabilizar(nova: String, t: Double) {
        if (nova != candidata) { candidata = nova; candidataDesde = t }
        val imediato = nova == "mouse" && apertado
        if (nova != pose && (imediato || t - candidataDesde >= (POSE_TEMPO[nova] ?: 0.1))) pose = nova
    }

    // ── cursor ──
    private fun moverCursor(g: Analise, t: Double, mover: Boolean) {
        if (!mover && cursor[0] >= 0) {
            painel.cursorX = cursor[0]; painel.cursorY = cursor[1]
            estab.reset()
            return
        }
        // a área da imagem que cobre a tela tem o mesmo formato da tela (a mão anda igual nas duas direções)
        val telaAsp = larguraTela.toDouble() / max(alturaTela, 1)
        var ah = Ajustes.alcance
        var aw = ah * telaAsp / aspectoImagem
        val maior = max(aw, ah)
        if (maior > 0.92) { aw *= 0.92 / maior; ah *= 0.92 / maior }
        val bx = (g.ancoraX - (0.5 - aw / 2)) / aw
        val by = (g.ancoraY - (0.5 - ah / 2)) / ah
        val ux = borda(limitar(bx, 0.0, 1.0)); val uy = borda(limitar(by, 0.0, 1.0))
        val escala = 1920.0 / max(max(larguraTela, alturaTela), 1)
        val vw = larguraTela * escala; val vh = alturaTela * escala
        val v = estab.filtrar(ux * vw, uy * vh, t, firme = apertado)
        val x = (limitar(v[0] / escala, 0.0, larguraTela - 1.0)).toFloat()
        val y = (limitar(v[1] / escala, 0.0, alturaTela - 1.0)).toFloat()
        cursor[0] = x; cursor[1] = y
        historico.addLast(t to floatArrayOf(x, y))
        while (historico.isNotEmpty() && t - historico.first().first > 0.3) historico.removeFirst()
        painel.cursorX = x; painel.cursorY = y
        if (painel.dica.isEmpty() && (bx < -0.05 || bx > 1.05 || by < -0.05 || by > 1.05))
            painel.dica = "Traga a mão um pouco mais para o centro"
    }

    /** Posição de ~80 ms atrás (o gesto de fechar os dedos mexe um pouquinho a mão). */
    private fun posicaoAntes(t: Double): FloatArray {
        for ((tt, p) in historico) if (t - tt <= 0.08) return p.copyOf()
        return cursor.copyOf()
    }

    // ── pinça: o dedo virtual encosta e solta = clique (se a mão andar, arrasta) ──
    private fun pinca(g: Analise, t: Double) {
        val pin = g.pinI
        if (!apertado) {
            if (pin > Ajustes.PINCA_SOLTA) armado = true
            val fechada = pin < Ajustes.PINCA_APERTA && g.indAberto
            quadrosFechada = if (fechada) quadrosFechada + 1 else 0
            val confirmada = quadrosFechada >= Ajustes.PINCA_CONFIRMA + 1 ||
                (quadrosFechada >= Ajustes.PINCA_CONFIRMA && pin < Ajustes.PINCA_APERTA - Ajustes.PINCA_FUNDO)
            if (armado && confirmada) {
                apertado = true; armado = false
                painel.apertado = true
                tApertou = t; pinMin = pin
                pontoApertou = posicaoAntes(t)
                arrastou = false
                acoes.som("clique")
                acoes.dedoDescer(pontoApertou[0], pontoApertou[1])
                dedoNaTela = true
                painel.dedoAtivo = true; painel.dedoX = pontoApertou[0]; painel.dedoY = pontoApertou[1]
            }
        } else {
            pinMin = min(pinMin ?: pin, pin)
            if (dedoNaTela) {
                val d = hypot((cursor[0] - pontoApertou[0]).toDouble(), (cursor[1] - pontoApertou[1]).toDouble())
                val folga = Ajustes.FOLGA_TOQUE * min(larguraTela, alturaTela)
                if (!arrastou && d > folga) arrastou = true
                if (arrastou) {
                    acoes.dedoMover(cursor[0], cursor[1])
                    painel.dedoX = cursor[0]; painel.dedoY = cursor[1]
                }
            }
            if (pin > limiteSoltar()) soltarPinca(t)
        }
    }

    private fun soltarPinca(t: Double) {
        if (!apertado) return
        apertado = false
        painel.apertado = false
        pinMin = null
        armado = true
        quadrosFechada = 0
        if (dedoNaTela) {
            acoes.dedoSubir()
            dedoNaTela = false
            painel.dedoAtivo = false
        }
        avisar(if (arrastou) "Arrastar" else "Clique", t, 0.5)
        podeVoltarAte = -1.0          // clicou (talvez escolheu um app): abrir a mão não volta mais
    }

    // ── indicador + dedo do meio: roda apertada; o dedo virtual arrasta a página junto com a mão ──
    private fun rolar(g: Analise, t: Double) {
        val x = rolX.filtrar(g.ancoraX, t); val y = rolY.filtrar(g.ancoraY, t)
        val ref = rolRef
        if (ref == null) {
            rolX.reset(); rolY.reset(); rolX.filtrar(g.ancoraX, t); rolY.filtrar(g.ancoraY, t)
            rolRef = doubleArrayOf(g.ancoraX, g.ancoraY)
            val cx = (if (cursor[0] >= 0) cursor[0] else larguraTela / 2f).coerceIn(larguraTela * 0.2f, larguraTela * 0.8f)
            val cy = (if (cursor[0] >= 0) cursor[1] else alturaTela / 2f).coerceIn(alturaTela * 0.25f, alturaTela * 0.75f)
            rolInicio = floatArrayOf(cx, cy)
            return
        }
        // o mesmo ganho nas duas direções (a página anda igual para os lados e para cima/baixo)
        val lado = max(larguraTela, alturaTela)
        val dx = ((x - ref[0]) * Ajustes.rolagemGanho * lado * aspectoImagem).toFloat()
        val dy = ((y - ref[1]) * Ajustes.rolagemGanho * lado).toFloat()
        if (!rolando) {
            if (hypot(dx.toDouble(), dy.toDouble()) < 10) return
            acoes.dedoDescer(rolInicio[0], rolInicio[1])
            rolando = true
            painel.dedoAtivo = true
        }
        var fx = rolInicio[0] + dx; var fy = rolInicio[1] + dy
        val fora = fx < larguraTela * 0.03f || fx > larguraTela * 0.97f || fy < alturaTela * 0.06f || fy > alturaTela * 0.94f
        fx = fx.coerceIn(2f, larguraTela - 3f); fy = fy.coerceIn(2f, alturaTela - 3f)
        acoes.dedoMover(fx, fy)
        painel.dedoX = fx; painel.dedoY = fy
        if (fora) {                     // chegou na borda: levanta o dedo e "pega" a página de novo no meio
            pararRolagem()
            rolRef = null
        }
    }

    private fun pararRolagem() {
        if (rolando) acoes.dedoSubir()
        rolando = false
        painel.dedoAtivo = false
    }

    // ── só o mindinho: subir a mão aumenta o volume, descer diminui ──
    private fun volume(g: Analise, t: Double) {
        val y0 = volY ?: run { volY = g.ancoraY; return }
        val degraus = ((y0 - g.ancoraY) / Ajustes.VOLUME_PASSO).toInt()
        if (degraus != 0) {
            acoes.volume(degraus)
            acoes.som("tique")
            volY = y0 - degraus * Ajustes.VOLUME_PASSO
            painel.volumeEm = t; painel.volumeDir = if (degraus > 0) 1 else -1
        }
    }

    // ── fechar a mão: apps abertos ──
    private fun punho(t: Double) {
        if (punhoFeito) return
        punhoFeito = true
        if (t - recentesEm < Ajustes.RECENTES_PAUSA) return
        recentesEm = t
        acoes.recentes()
        acoes.som("menu")
        avisar("Apps abertos", t)
        podeVoltarAte = t + Ajustes.VOLTAR_JANELA
    }

    // ── abrir a mão (depois de fechar): volta ao app ──
    private fun maoAberta(t: Double) {
        if (maoFeita || t >= podeVoltarAte) return
        maoFeita = true
        podeVoltarAte = -1.0
        acoes.voltarAoApp()
        acoes.som("volta")
        avisar("Voltando ao app", t)
    }
}
