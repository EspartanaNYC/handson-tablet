package app.handson.celular

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ─────────────────────────────────────────────────────────────────────────────
// O "cérebro" do HandsOn para celular: lê os 21 pontos da mão e decide o que fazer.
//
//   ☝️  Indicador apontando ........ move a seta (segue o centro da palma)
//   🤏  Polegar + indicador ........ clique · segurar = toque longo · segurar e mover a mão = arrastar
//   ✌️  Indicador + dedo do meio ... roda do mouse apertada: para cima/baixo a página acompanha a mão;
//                                    passada rápida para o lado vira a tela
//   🤙  Só o mindinho .............. volume: suba a mão = mais alto, desça a mão = mais baixo
//   🖐  Mão aberta (segurar parada) . mostra todos os apps abertos (para escolher: aponte e clique)
//   🖐→ Mão aberta passando ......... da esquerda para a direita = próxima música; ao contrário = anterior
//   ✊  Fechar a mão ................ pausa a leitura das mãos · fechar de novo = volta a ler
//   👍  Joia ........................ abre o YouTube Music
//
// O cursor usa uma "janela" do tamanho da sua mão (medida em palmas): a mesma posição da mão é sempre
// a mesma posição da seta (não escorrega), e o mesmo gesto rende igual com a mão perto ou longe.
// Quando a mão passa da borda da janela, a janela vai junto (como levantar o mouse e reposicionar).
// Não depende do Android: é testado no computador com mãos simuladas.
// ─────────────────────────────────────────────────────────────────────────────

/** Ponto da mão (imagem: x, y de 0 a 1; mundo: em metros). */
data class P3(val x: Double, val y: Double, val z: Double)

/** O que o leitor pede para o celular fazer. */
interface Acoes {
    fun toque(x: Float, y: Float)                 // um clique rápido e limpo
    fun dedoDescer(x: Float, y: Float)            // o dedo virtual encosta na tela
    fun dedoMover(x: Float, y: Float)             // ... desliza (segue a mão)
    fun dedoSubir()                               // ... solta
    fun volume(degraus: Int)                      // > 0 aumenta, < 0 diminui
    fun recentes()                                // mostra os apps abertos
    fun virarTela(y: Float, paraEsquerda: Boolean) // passada rápida para o lado (próxima / anterior tela)
    fun musica(proxima: Boolean)                  // pula para a próxima / volta para a música anterior
    fun abrirMusica()                             // abre o YouTube Music
    fun som(nome: String)
}

object Ajustes {
    var alcancePalmas = 1.8            // quantas palmas a mão anda (na vertical) para a seta cruzar a tela toda
    var suaveMin = 0.6                 // Hz: menor = seta mais firme (mais filtrada)
    var rolagem = 1.5                  // telas que a página anda quando a mão anda 1 palma
    const val SUAVE_VEL = 0.03         // quanto o filtro "solta" quando a mão anda rápido (menos atraso)
    const val ZONA_MORTA = 2.0         // px virtuais (maior lado da tela = 1920): tremor menor não mexe a seta
    const val ZONA_MAX = 8.0
    const val ANTECIPA = 0.022         // s: a seta "adianta" um pouquinho o movimento rápido (menos atraso)
    const val PULO_MAX = 1.5           // palmas num quadro: mais que isso é erro de leitura (ignora)
    const val ESCALA_SUAVE = 0.15

    const val PINCA_APERTA = 0.33
    const val PINCA_SOLTA = 0.50
    const val PINCA_FIRME = 0.75       // dedos se aproximando: a seta fica mais firme
    const val PINCA_CONGELA = 0.45     // dedos quase encostando: a seta para de vez (o clique cai onde ela está)
    const val PINCA_FILTRO = 5.0
    const val PINCA_REACAO = 2.0
    const val PINCA_CONFIRMA = 3       // quadros fechada para valer
    const val PINCA_REARMA = 3         // quadros bem aberta para poder clicar de novo
    const val PINCA_SOLTA_QUADROS = 2  // quadros aberta para soltar (um tremido não solta)
    const val PINCA_REABRIR = 0.10
    const val PINCA_PISO = 0.01
    const val PINCA_FUNDO = 0.08
    const val PINCA_CALMA = 0.15       // s com o gesto de apontar firme antes de poder clicar
    const val PINCA_VEL_MAX = 2.0      // palmas/s: mão passando rápido não clica
    const val ARRASTO_PALMAS = 0.12    // a mão precisa andar isto (com a pinça fechada) para virar arrasto
    const val TOQUE_LONGO = 0.55       // s segurando a pinça parada = toque longo
    const val CLIQUE_INTERVALO = 0.25  // s mínimo entre dois cliques

    const val ROLAR_INICIO = 60.0      // px: a página só começa a andar (e decide a direção) depois disso
    const val ROLAR_EIXO = 1.5         // a rolagem trava no eixo principal (só vertical ou só horizontal)

    const val DEDO_ENTRA = 60.0
    const val DEDO_SAI = 95.0
    const val DEDO_BASE_ENTRA = 55.0
    const val DEDO_BASE_SAI = 78.0

    const val VOLUME_PASSO = 0.22      // palmas (uns 2 cm) para cada degrau de volume
    const val RECENTES_PAUSA = 1.5     // s antes de poder abrir os apps de novo
    const val VIRAR_DISTANCIA = 0.30   // palmas para o lado para virar a tela
    const val VIRAR_PAUSA = 0.6        // s entre uma virada e a próxima

    const val MUSICA_DISTANCIA = 0.7   // palmas que a mão aberta precisa passar para o lado...
    const val MUSICA_TEMPO = 0.45      // ... dentro deste tempo (s): passada rápida, não mão andando devagar
    const val MUSICA_PAUSA = 0.8       // s entre um pulo de música e o próximo
    const val MUSICA_VOLTA = 1.2       // s em que a mão voltando ao meio não pula no sentido contrário
    const val MAO_PARADA_VEL = 0.6     // palmas/s: abaixo disso a mão aberta está "parada" (apps abertos)

    const val MAO_PERTO = 0.62         // tamanho da palma na imagem
    const val MAO_LONGE = 0.045
}

/** Quanto tempo cada gesto precisa ficar firme para valer (evita disparar no meio de uma troca). */
val POSE_TEMPO = mapOf(
    "mouse" to 0.04, "dois" to 0.12, "mindinho" to 0.15, "punho" to 0.35, "mao" to 0.45, "joia" to 0.35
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
    val escala: Double,              // tamanho da palma na imagem (fração da altura), pouco sensível a girar a mão
    val naBorda: Boolean,            // parte da mão saindo da imagem
    val polegarJoia: Boolean = false, // polegar esticado, longe dos dedos e apontando para cima (👍)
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
    fun dImg(a: Int, b: Int) = hypot((img[a].x - img[b].x) * aspecto, img[a].y - img[b].y)
    // comprimento ou largura da palma (a que estiver maior): girar a mão muda pouco a medida
    val escala = max(dImg(0, 9), 1.25 * dImg(5, 17)).let { if (it < 1e-4) 1e-4 else it }
    val naBorda = img.any { it.x < 0.01 || it.x > 0.99 || it.y < 0.01 || it.y > 0.99 }
    val pin = d3(q[4], q[8]) / palma
    // joia: polegar reto, bem longe dos dedos dobrados e apontando para cima na imagem
    val polegarReto = dobra(1, 2, 3) < 45 && dobra(2, 3, 4) < 40
    val polegarLonge = d3(q[4], q[6]) / palma > 0.7
    val px = (img[4].x - img[2].x) * aspecto; val py = img[4].y - img[2].y
    val comp = hypot(px, py)
    val paraCima = py < 0 && -py > 0.75 * comp && comp > 0.3 * escala &&
        (5..20).all { img[4].y < img[it].y }
    return Analise(img, ax, ay, curvas, bases, fechados, abertos[0], pin, escala, naBorda,
        polegarReto && polegarLonge && paraCima)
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
    fun reset() { xAnt = null; dxAnt = 0.0; velocidade = 0.0 }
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

/** Seta firme e rápida: filtro adaptativo, zona morta que se ajusta ao tremor e uma leve antecipação. */
class Estabilizador {
    private val fx = OneEuro(Ajustes.suaveMin, Ajustes.SUAVE_VEL)
    private val fy = OneEuro(Ajustes.suaveMin, Ajustes.SUAVE_VEL)
    private var pos: DoubleArray? = null
    private var ruido = Ajustes.ZONA_MORTA / 1.2
    private var vel = 0.0
    private var tAnt = 0.0
    fun reset() { fx.reset(); fy.reset(); pos = null }
    /** x, y em pixels virtuais. firme = mais suave (pinça fechando / arrastando). */
    fun filtrar(x: Double, y: Double, t: Double, firme: Boolean = false): DoubleArray {
        val k = if (firme) 0.45 else 1.0
        fx.minCorte = Ajustes.suaveMin * k; fy.minCorte = Ajustes.suaveMin * k
        val a = fx.filtrar(x, t); val b = fy.filtrar(y, t)
        val p = pos
        if (p == null) { pos = doubleArrayOf(a, b); tAnt = t; return pos!!.copyOf() }
        if (vel < 120) ruido += 0.04 * (hypot(x - a, y - b) - ruido)
        val zona = limitar(1.2 * ruido, Ajustes.ZONA_MORTA, Ajustes.ZONA_MAX) * (if (firme) 1.6 else 1.0)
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
    @Volatile var pausado = false              // leitura pausada (punho): só espera o punho de novo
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
    private var poseDesde = 0.0
    private val dedosEst = BooleanArray(4)
    private val pinFiltro = OneEuro(Ajustes.PINCA_FILTRO, Ajustes.PINCA_REACAO)
    private var escalaF = 0.0
    private var ultimoT = 0.0
    private var ultimaVista = -10.0

    // seta: janela do tamanho da mão
    private val cursor = floatArrayOf(larguraTela / 2f, alturaTela / 2f)
    private val historico = ArrayDeque<Pair<Double, FloatArray>>()
    private val estab = Estabilizador()
    private var janela: DoubleArray? = null          // centro da janela (imagem, altura = 1)
    private var reancorar = true
    // centro da palma filtrado (para velocidade da mão e para decidir o arrasto)
    private val palmaFx = OneEuro(3.0, 0.5)
    private val palmaFy = OneEuro(3.0, 0.5)
    private var palma = doubleArrayOf(0.0, 0.0)
    private var palmaAnt: DoubleArray? = null       // centro da palma SEM filtro no quadro anterior
    private var palmaT = 0.0
    private var velPalma = 0.0                       // palmas por segundo

    // pinça / clique
    private var apertado = false
    private var armado = true
    private var quadrosFechada = 0
    private var quadrosAberta = 0
    private var quadrosSoltando = 0
    private var pinMin: Double? = null
    private var tApertou = 0.0
    private var pontoApertou = floatArrayOf(0f, 0f)
    private var palmaApertou = doubleArrayOf(0.0, 0.0)
    private var modoPinca = ""                      // espera, longo ou arrasto
    private var dedoNaTela = false
    private var ultimoCliqueT = -10.0

    // rolagem (roda apertada)
    private val rolX = OneEuro(1.5, 1.0)
    private val rolY = OneEuro(1.5, 1.0)
    private var rolAnt: DoubleArray? = null
    private val rolQ = doubleArrayOf(0.0, 0.0)
    private var rolRef: DoubleArray? = null
    private var rolInicio = floatArrayOf(0f, 0f)
    private var rolando = false
    private var eixo = 0                            // 0 = livre, 1 = só vertical, 2 = só horizontal
    private val rolHist = ArrayDeque<Pair<Double, Double>>()   // (tempo, posição lateral) para medir a passada
    private var ultimaVirada = 0                    // -1 = esquerda, 1 = direita
    private var eixoDesde = 0.0

    // volume, apps abertos e pausa
    private var volAnt: Double? = null
    private var volQ = 0.0
    private var volRef = 0.0
    private var punhoFeito = false
    private var recentesEm = -100.0
    private var maoFeita = false
    private var viradaEm = -10.0
    private val maoHist = ArrayDeque<Triple<Double, Double, Double>>()   // mão aberta: (tempo, x, y)
    private var quadrosSemMaoAberta = 0
    private var musicaEm = -10.0
    private var ultimaMusica = 0                    // 1 = próxima, -1 = anterior
    private var maoParadaDesde = -1.0
    private var joiaFeita = false
    private var joiaEm = -10.0
    var pausado = false
        private set

    init {
        painel.cursorX = cursor[0]; painel.cursorY = cursor[1]
    }

    private fun avisar(texto: String, t: Double, dur: Double = 0.9) {
        painel.aviso = texto; painel.avisoAte = t + dur
    }

    // ── quadro sem mão ──
    fun semMao(t: Double) {
        painel.agora = t
        if (t - ultimaVista < 0.25) return       // a câmera perdeu a mão por um instante: segura tudo
        if (apertado) soltarPinca(t, cancelar = true)
        if (rolando) pararRolagem()
        painel.maoVista = false
        painel.dica = ""
        pose = null; candidata = null
        reancorar = true                          // quando a mão voltar, a seta continua de onde está
        palmaAnt = null; palmaFx.reset(); palmaFy.reset(); velPalma = 0.0
        pinFiltro.reset()
        escalaF = 0.0
    }

    // ── quadro com mão ──
    fun quadro(g: Analise, t: Double) {
        ultimaVista = t; ultimoT = t
        painel.agora = t
        painel.maoVista = true
        escalaF = if (escalaF <= 0.0) g.escala else escalaF + Ajustes.ESCALA_SUAVE * (g.escala - escalaF)
        medirPalma(g, t)
        g.pinI = pinFiltro.filtrar(g.pinI, t)
        dedos(g)
        painel.pinca = limitar((0.9 - g.pinI) / (0.9 - Ajustes.PINCA_APERTA), 0.0, 1.0).toFloat()
        painel.dica = when {
            g.escala > Ajustes.MAO_PERTO -> "Mão perto demais: afaste um pouco"
            g.escala < Ajustes.MAO_LONGE -> "Mão longe: chegue um pouco mais perto"
            g.naBorda -> "A mão está saindo da câmera"
            else -> ""
        }
        val antes = pose
        val bruta = classificar(g)
        estabilizar(bruta, t)
        if (pose != antes) { poseDesde = t; mudouPose(antes, t) }
        painel.pose = pose
        if (pausado) {                       // pausado: só o punho faz alguma coisa (voltar a ler)
            reancorar = true
            if (pose == "punho") punho(t)
            return
        }
        passarMusica(g, bruta == "mao", t)
        when (pose) {
            "mouse" -> {
                // dedos quase encostando (ou pinça segurada sem arrastar): a seta fica parada
                // (e no meio de uma troca de gesto a seta também espera)
                val congela = (!apertado && g.pinI < Ajustes.PINCA_CONGELA && g.indAberto) ||
                    (apertado && modoPinca != "arrasto") || (!apertado && candidata != "mouse")
                val firme = apertado || g.pinI < Ajustes.PINCA_FIRME
                moverCursor(g, t, congela, firme)
                pinca(g, t)
            }
            "dois" -> { reancorar = true; rolar(g, t) }
            "mindinho" -> { reancorar = true; volume(g, t) }
            "punho" -> { reancorar = true; punho(t) }
            "mao" -> { reancorar = true; maoAberta(t) }
            "joia" -> { reancorar = true; joia(t) }
            else -> reancorar = true
        }
        painel.cursorX = cursor[0]; painel.cursorY = cursor[1]
    }

    /** Centro da palma filtrado (para o arrasto) e a velocidade da mão sem filtro (reage na hora). */
    private fun medirPalma(g: Analise, t: Double) {
        val bx = g.ancoraX * aspectoImagem; val by = g.ancoraY
        val ant = palmaAnt
        if (ant != null) {
            val dt = max(t - palmaT, 1e-3)
            val v = hypot(bx - ant[0], by - ant[1]) / max(escalaF, 1e-4) / dt
            if (v < Ajustes.PULO_MAX * 30) velPalma += 0.5 * (v - velPalma)
        }
        palmaAnt = doubleArrayOf(bx, by); palmaT = t
        palma = doubleArrayOf(palmaFx.filtrar(bx, t), palmaFy.filtrar(by, t))
    }

    private fun mudouPose(antes: String?, t: Double) {
        if (antes == "mouse" && apertado && pose != "mouse") soltarPinca(t)
        if (antes == "dois" && rolando) pararRolagem()
        when (pose) {
            "mindinho" -> volAnt = null
            "punho" -> punhoFeito = false
            "mao" -> maoFeita = false
            "joia" -> joiaFeita = false
            "dois" -> { rolRef = null; rolAnt = null; rolQ[0] = 0.0; rolQ[1] = 0.0; rolX.reset(); rolY.reset(); rolHist.clear() }
            "mouse" -> { quadrosFechada = 0 }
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
        if (!e[0] && !e[1] && !e[2] && !e[3] && g.polegarJoia) return "joia"
        if (g.fechados.all { it } && !g.indAberto) return "punho"
        return "mouse"
    }

    private fun estabilizar(nova: String, t: Double) {
        if (nova != candidata) { candidata = nova; candidataDesde = t }
        val imediato = nova == "mouse" && apertado
        if (nova != pose && (imediato || t - candidataDesde >= (POSE_TEMPO[nova] ?: 0.1))) pose = nova
    }

    // ── seta: a posição da palma dentro de uma janela do tamanho da mão ──
    private fun moverCursor(g: Analise, t: Double, congela: Boolean, firme: Boolean) {
        val ax = g.ancoraX * aspectoImagem; val ay = g.ancoraY
        val e = max(escalaF, 1e-4)
        val hh = Ajustes.alcancePalmas * e / 2                      // meia altura da janela
        val hw = hh * larguraTela / max(alturaTela, 1)              // meia largura (mesmo formato da tela)
        var jan = janela
        if (jan == null || reancorar) {
            // a mão (re)apareceu ou a seta estava parada: a palma de agora fica exatamente onde a seta está
            val u = cursor[0].toDouble() / max(larguraTela, 1); val v = cursor[1].toDouble() / max(alturaTela, 1)
            jan = doubleArrayOf(ax - (u - 0.5) * 2 * hw, ay - (v - 0.5) * 2 * hh)
            janela = jan
            estab.reset()
            reancorar = false
        }
        // a mão passou da borda: a janela vai junto (a seta fica na borda da tela)
        if (ax > jan[0] + hw) jan[0] = ax - hw
        if (ax < jan[0] - hw) jan[0] = ax + hw
        if (ay > jan[1] + hh) jan[1] = ay - hh
        if (ay < jan[1] - hh) jan[1] = ay + hh
        if (congela) { reancorar = true; return }
        val u = 0.5 + (ax - jan[0]) / (2 * hw)
        val v = 0.5 + (ay - jan[1]) / (2 * hh)
        val escala = 1920.0 / max(max(larguraTela, alturaTela), 1)
        val s = estab.filtrar(u * larguraTela * escala, v * alturaTela * escala, t, firme)
        cursor[0] = limitar(s[0] / escala, 0.0, larguraTela - 1.0).toFloat()
        cursor[1] = limitar(s[1] / escala, 0.0, alturaTela - 1.0).toFloat()
        historico.addLast(t to cursor.copyOf())
        while (historico.isNotEmpty() && t - historico.first().first > 0.4) historico.removeFirst()
    }

    // ── pinça: encostar e soltar = clique; segurar = toque longo; segurar e mover a mão = arrastar ──
    private fun pinca(g: Analise, t: Double) {
        val pin = g.pinI
        if (!apertado) {
            quadrosAberta = if (pin > Ajustes.PINCA_SOLTA) quadrosAberta + 1 else 0
            if (quadrosAberta >= Ajustes.PINCA_REARMA) armado = true
            val fechada = pin < Ajustes.PINCA_APERTA && g.indAberto
            quadrosFechada = if (fechada) quadrosFechada + 1 else 0
            val confirmada = quadrosFechada >= Ajustes.PINCA_CONFIRMA ||
                (quadrosFechada >= Ajustes.PINCA_CONFIRMA - 1 && pin < Ajustes.PINCA_APERTA - Ajustes.PINCA_FUNDO)
            // só vale com o gesto de apontar já firme e a mão sem passar correndo
            val calma = t - poseDesde >= Ajustes.PINCA_CALMA && velPalma < Ajustes.PINCA_VEL_MAX
            if (armado && confirmada && calma && t - ultimoCliqueT > Ajustes.CLIQUE_INTERVALO) {
                apertado = true; armado = false
                painel.apertado = true
                tApertou = t; pinMin = pin
                pontoApertou = cursor.copyOf()        // a seta estava parada desde que os dedos se aproximaram
                palmaApertou = palma.copyOf()
                modoPinca = "espera"
                quadrosSoltando = 0
                acoes.som("clique")
            }
            return
        }
        pinMin = min(pinMin ?: pin, pin)
        val andou = hypot(palma[0] - palmaApertou[0], palma[1] - palmaApertou[1]) / max(escalaF, 1e-4)
        when (modoPinca) {
            "espera" -> if (andou > Ajustes.ARRASTO_PALMAS) {
                encostar(); modoPinca = "arrasto"; moverDedo()
            } else if (t - tApertou > Ajustes.TOQUE_LONGO) {
                encostar(); modoPinca = "longo"; avisar("Toque longo", t)
            }
            "longo" -> if (andou > Ajustes.ARRASTO_PALMAS) { modoPinca = "arrasto"; moverDedo() }
            "arrasto" -> moverDedo()
        }
        quadrosSoltando = if (pin > limiteSoltar()) quadrosSoltando + 1 else 0
        if (quadrosSoltando >= Ajustes.PINCA_SOLTA_QUADROS) soltarPinca(t)
    }

    private fun encostar() {
        acoes.dedoDescer(pontoApertou[0], pontoApertou[1])
        dedoNaTela = true
        painel.dedoAtivo = true; painel.dedoX = pontoApertou[0]; painel.dedoY = pontoApertou[1]
    }

    private fun moverDedo() {
        acoes.dedoMover(cursor[0], cursor[1])
        painel.dedoX = cursor[0]; painel.dedoY = cursor[1]
    }

    /** cancelar = a mão sumiu no meio da pinça: não clica. */
    private fun soltarPinca(t: Double, cancelar: Boolean = false) {
        if (!apertado) return
        apertado = false
        painel.apertado = false
        pinMin = null
        quadrosFechada = 0; quadrosAberta = 0; quadrosSoltando = 0
        if (dedoNaTela) {
            acoes.dedoSubir()
            dedoNaTela = false
            painel.dedoAtivo = false
            if (modoPinca == "arrasto") avisar("Arrastar", t, 0.5)
        } else if (!cancelar) {
            acoes.toque(pontoApertou[0], pontoApertou[1])
            avisar("Clique", t, 0.5)
        }
        modoPinca = ""
        ultimoCliqueT = t
        reancorar = true
    }

    // ── indicador + dedo do meio: roda apertada; o dedo virtual arrasta a página junto com a mão ──
    private fun rolar(g: Analise, t: Double) {
        val ax = g.ancoraX * aspectoImagem; val ay = g.ancoraY
        val e = max(escalaF, 1e-4)
        val ant = rolAnt
        rolAnt = doubleArrayOf(ax, ay)
        if (ant != null) {
            val dx = (ax - ant[0]) / e; val dy = (ay - ant[1]) / e
            if (hypot(dx, dy) < Ajustes.PULO_MAX) { rolQ[0] += dx; rolQ[1] += dy }
        }
        val x = rolX.filtrar(rolQ[0], t); val y = rolY.filtrar(rolQ[1], t)
        rolHist.addLast(t to x)
        while (rolHist.isNotEmpty() && t - rolHist.first().first > 0.45) rolHist.removeFirst()
        val ref = rolRef
        if (ref == null) {
            rolRef = doubleArrayOf(x, y)
            val cx = cursor[0].coerceIn(larguraTela * 0.2f, larguraTela * 0.8f)
            val cy = cursor[1].coerceIn(alturaTela * 0.3f, alturaTela * 0.7f)
            rolInicio = floatArrayOf(cx, cy)
            eixo = 0
            return
        }
        val px = alturaTela * Ajustes.rolagem
        var dx = ((x - ref[0]) * px).toFloat()
        var dy = ((y - ref[1]) * px).toFloat()
        if (!rolando && eixo == 2) {             // já decidiu: para o lado
            if (t - eixoDesde > 0.8) { rolRef = null; return }   // não virou: decide a direção de novo
            virar(t); return
        }
        if (!rolando) {
            if (hypot(dx.toDouble(), dy.toDouble()) < Ajustes.ROLAR_INICIO) return
            eixo = when {
                abs(dy) >= Ajustes.ROLAR_EIXO * abs(dx) -> 1
                abs(dx) >= Ajustes.ROLAR_EIXO * abs(dy) -> 2
                else -> 0
            }
            eixoDesde = t
            if (eixo == 2) {              // para o lado: vira a tela (como uma passada rápida de dedo)
                virar(t)
                return
            }
            acoes.dedoDescer(rolInicio[0], rolInicio[1])
            rolando = true
            painel.dedoAtivo = true
        }
        if (eixo == 1) dx = 0f
        if (eixo == 2) dy = 0f
        var fx = rolInicio[0] + dx; var fy = rolInicio[1] + dy
        val fora = fx < larguraTela * 0.04f || fx > larguraTela * 0.96f || fy < alturaTela * 0.08f || fy > alturaTela * 0.92f
        fx = fx.coerceIn(2f, larguraTela - 3f); fy = fy.coerceIn(2f, alturaTela - 3f)
        acoes.dedoMover(fx, fy)
        painel.dedoX = fx; painel.dedoY = fy
        if (fora) {                     // chegou na borda: levanta o dedo e "pega" a página de novo no meio
            pararRolagem()
            rolRef = null
        }
    }

    /**
     * Vira para a próxima (passada da mão para a esquerda) ou a anterior (para a direita) tela.
     * Só uma passada RÁPIDA vira; e logo depois de virar, a mão voltando para o meio não vira de volta.
     */
    private fun virar(t: Double) {
        if (rolHist.size < 2 || t - viradaEm < Ajustes.VIRAR_PAUSA) return
        val agora = rolHist.last().second
        val antes = rolHist.first().second               // ~0,4 s atrás
        val anda = agora - antes
        if (abs(anda) < Ajustes.VIRAR_DISTANCIA) return
        val dir = if (anda < 0) -1 else 1
        if (dir != ultimaVirada && t - viradaEm < 1.2) return   // é a mão voltando: não desfaz a virada
        val paraEsquerda = dir < 0
        acoes.virarTela(rolInicio[1], paraEsquerda)
        ultimaVirada = dir
        rolHist.clear()
        acoes.som("tique")
        avisar(if (paraEsquerda) "Próxima tela ›" else "‹ Tela anterior", t, 0.6)
        viradaEm = t
        rolRef = null                 // para virar de novo, continue movendo a mão para o mesmo lado
    }

    private fun pararRolagem() {
        if (rolando) acoes.dedoSubir()
        rolando = false
        painel.dedoAtivo = false
    }

    // ── só o mindinho: subir a mão aumenta o volume, descer diminui ──
    private fun volume(g: Analise, t: Double) {
        val ay = g.ancoraY
        val ant = volAnt
        volAnt = ay
        if (ant == null) { volQ = 0.0; volRef = 0.0; return }
        val d = (ay - ant) / max(escalaF, 1e-4)
        if (abs(d) < Ajustes.PULO_MAX) volQ += d
        val degraus = ((volRef - volQ) / Ajustes.VOLUME_PASSO).toInt()
        if (degraus != 0) {
            acoes.volume(degraus)
            acoes.som("tique")
            volRef -= degraus * Ajustes.VOLUME_PASSO
            painel.volumeEm = t; painel.volumeDir = if (degraus > 0) 1 else -1
        }
    }

    // ── fechar a mão: pausa / volta a ler ──
    private fun punho(t: Double) {
        if (punhoFeito) return
        punhoFeito = true
        if (apertado) soltarPinca(t, cancelar = true)
        if (rolando) pararRolagem()
        pausado = !pausado
        painel.pausado = pausado
        acoes.som(if (pausado) "menu" else "volta")
        avisar(if (pausado) "HandsOn pausado" else "HandsOn lendo de novo", t, 1.2)
    }

    // ── mão aberta passando para o lado: pula música ──
    private fun passarMusica(g: Analise, aberta: Boolean, t: Double) {
        if (!aberta) {
            if (++quadrosSemMaoAberta >= 2) { maoHist.clear(); maoParadaDesde = -1.0 }
            return
        }
        quadrosSemMaoAberta = 0
        if (velPalma < Ajustes.MAO_PARADA_VEL) { if (maoParadaDesde < 0) maoParadaDesde = t } else maoParadaDesde = -1.0
        val x = g.ancoraX * aspectoImagem; val y = g.ancoraY
        maoHist.addLast(Triple(t, x, y))
        while (maoHist.isNotEmpty() && t - maoHist.first().first > Ajustes.MUSICA_TEMPO) maoHist.removeFirst()
        if (maoHist.size < 3 || t - musicaEm < Ajustes.MUSICA_PAUSA) return
        val e = max(escalaF, 1e-4)
        val dx = (x - maoHist.first().second) / e
        val dy = (y - maoHist.first().third) / e
        if (abs(dx) < Ajustes.MUSICA_DISTANCIA || abs(dx) < 2 * abs(dy)) return
        // a imagem é como um espelho: mão indo para a SUA direita = x aumentando
        val dir = if (dx > 0) 1 else -1
        if (dir != ultimaMusica && t - musicaEm < Ajustes.MUSICA_VOLTA) return   // é a mão voltando
        acoes.musica(dir > 0)
        acoes.som("tique")
        avisar(if (dir > 0) "⏭  Próxima música" else "⏮  Música anterior", t)
        musicaEm = t; ultimaMusica = dir
        maoHist.clear(); maoParadaDesde = -1.0
    }

    // ── joia: abre o YouTube Music ──
    private fun joia(t: Double) {
        if (joiaFeita) return
        joiaFeita = true
        if (t - joiaEm < 2.0) return
        joiaEm = t
        acoes.abrirMusica()
        acoes.som("volta")
        avisar("👍  Abrindo o YouTube Music", t, 1.2)
    }

    // ── mão aberta segurada (parada): apps abertos ──
    private fun maoAberta(t: Double) {
        // só com a mão aberta PARADA um instante (mão passando para o lado é pular música)
        if (maoFeita || maoParadaDesde < 0 || t - maoParadaDesde < POSE_TEMPO.getValue("mao") || t - musicaEm < 0.6) return
        maoFeita = true
        if (t - recentesEm < Ajustes.RECENTES_PAUSA) return
        recentesEm = t
        acoes.recentes()
        acoes.som("menu")
        avisar("Apps abertos", t)
    }
}
