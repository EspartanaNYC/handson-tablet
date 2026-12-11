package app.handson.celular

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Testes do leitor de gestos com mãos simuladas em 3D (os mesmos 21 pontos que o MediaPipe entrega).
 * Cada teste "filma" a mão a 30 quadros por segundo e confere o que o celular faria.
 */
class GestosTest {

    enum class Dedo { ESTICADO, DOBRADO, PINCA }
    enum class Polegar { DOBRADO, ABERTO, PINCA, JOIA }

    private var ESCALA = 2.2          // metros -> fração da imagem (palma ocupa ~20% da altura); menor = mão mais longe
    private val ASPECTO = 0.75        // imagem em pé (480 x 640)

    /** Monta os 21 pontos da mão (imagem e mundo). (cx, cy) = onde fica o centro da palma na imagem. */
    private fun mao(ind: Dedo, med: Dedo, anel: Dedo, min: Dedo, pol: Polegar, cx: Double = 0.5, cy: Double = 0.5,
                    deLado: Boolean = false): Analise {
        val q = arrayOfNulls<DoubleArray>(21)
        q[0] = doubleArrayOf(0.0, 0.0, 0.0)
        val bases = listOf(doubleArrayOf(-0.025, -0.085, 0.0), doubleArrayOf(-0.003, -0.09, 0.0),
            doubleArrayOf(0.017, -0.085, 0.0), doubleArrayOf(0.035, -0.075, 0.0))
        val compr = listOf(doubleArrayOf(0.040, 0.025, 0.020), doubleArrayOf(0.045, 0.028, 0.022),
            doubleArrayOf(0.042, 0.026, 0.020), doubleArrayOf(0.032, 0.020, 0.018))
        val abertura = doubleArrayOf(-0.15, 0.0, 0.1, 0.2)
        for ((i, estado) in listOf(ind, med, anel, min).withIndex()) {
            val dobras = when (estado) {
                Dedo.ESTICADO -> doubleArrayOf(4.0, 4.0, 4.0)
                Dedo.DOBRADO -> doubleArrayOf(70.0, 100.0, 60.0)
                Dedo.PINCA -> doubleArrayOf(25.0, 35.0, 20.0)
            }
            val lado = if (estado == Dedo.ESTICADO) abertura[i] else 0.0
            var p = bases[i]
            val b = 5 + 4 * i
            q[b] = p
            var phi = 0.0
            for (k in 0 until 3) {
                phi += dobras[k]
                val r = Math.toRadians(phi)
                var d = doubleArrayOf(lado, -cos(r), -sin(r))
                val n = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
                d = doubleArrayOf(d[0] / n, d[1] / n, d[2] / n)
                p = doubleArrayOf(p[0] + compr[i][k] * d[0], p[1] + compr[i][k] * d[1], p[2] + compr[i][k] * d[2])
                q[b + 1 + k] = p
            }
        }
        q[1] = doubleArrayOf(-0.022, -0.025, 0.0)
        when (pol) {
            Polegar.DOBRADO -> {
                q[2] = doubleArrayOf(-0.035, -0.045, -0.01); q[3] = doubleArrayOf(-0.025, -0.06, -0.025)
                q[4] = doubleArrayOf(-0.01, -0.065, -0.035)
            }
            Polegar.JOIA -> {      // polegar esticado para o lado do corpo (com a mão de lado, fica para cima)
                q[2] = doubleArrayOf(-0.045, -0.035, 0.0); q[3] = doubleArrayOf(-0.07, -0.04, 0.0)
                q[4] = doubleArrayOf(-0.095, -0.045, 0.0)
            }
            Polegar.ABERTO -> {
                q[2] = doubleArrayOf(-0.045, -0.04, 0.0); q[3] = doubleArrayOf(-0.065, -0.052, 0.0)
                q[4] = doubleArrayOf(-0.082, -0.062, 0.0)
            }
            Polegar.PINCA -> {
                val ponta = q[8]!!
                q[2] = doubleArrayOf(-0.04, -0.045, -0.005)
                q[4] = doubleArrayOf(ponta[0] + 0.006, ponta[1] + 0.004, ponta[2])
                q[3] = doubleArrayOf((q[2]!![0] + q[4]!![0]) / 2 - 0.01, (q[2]!![1] + q[4]!![1]) / 2, (q[2]!![2] + q[4]!![2]) / 2 - 0.005)
            }
        }
        // de lado: a mão gira 90° (dedos para o lado, polegar para cima), como no joia de verdade
        val mundo = q.map { if (deLado) P3(-it!![1], it[0], it[2]) else P3(it!![0], it[1], it[2]) }
        // centro da palma no mundo (mesmos pontos que o leitor usa)
        val ax = intArrayOf(0, 5, 9, 13, 17).sumOf { mundo[it].x } / 5
        val ay = intArrayOf(0, 5, 9, 13, 17).sumOf { mundo[it].y } / 5
        val img = mundo.map { P3(cx + (it.x - ax) * ESCALA / ASPECTO, cy + (it.y - ay) * ESCALA, it.z * ESCALA) }
        return analisar(img, mundo, ASPECTO)
    }

    private fun apontar(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.ESTICADO, Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Polegar.DOBRADO, cx, cy)
    private fun pinca(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.PINCA, Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Polegar.PINCA, cx, cy)
    private fun doisDedos(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.ESTICADO, Dedo.ESTICADO, Dedo.DOBRADO, Dedo.DOBRADO, Polegar.DOBRADO, cx, cy)
    private fun mindinho(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Dedo.ESTICADO, Polegar.DOBRADO, cx, cy)
    private fun punho(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Polegar.DOBRADO, cx, cy)
    private fun maoAberta(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.ESTICADO, Dedo.ESTICADO, Dedo.ESTICADO, Dedo.ESTICADO, Polegar.ABERTO, cx, cy)
    private fun joia(cx: Double = 0.5, cy: Double = 0.5) = mao(Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Polegar.JOIA, cx, cy, deLado = true)

    /** Guarda o que o leitor pediu para o celular fazer. */
    class Gravador : Acoes {
        val eventos = mutableListOf<String>()
        val movidos = mutableListOf<FloatArray>()
        override fun toque(x: Float, y: Float) { eventos += "toque" }
        override fun dedoDescer(x: Float, y: Float) { eventos += "descer" }
        override fun dedoMover(x: Float, y: Float) { eventos += "mover"; movidos += floatArrayOf(x, y) }
        override fun dedoSubir() { eventos += "subir" }
        override fun volume(degraus: Int) { repeat(kotlin.math.abs(degraus)) { eventos += if (degraus > 0) "volume+" else "volume-" } }
        override fun recentes() { eventos += "recentes" }
        override fun virarTela(y: Float, paraEsquerda: Boolean) { eventos += if (paraEsquerda) "virar<" else "virar>" }
        override fun musica(proxima: Boolean) { eventos += if (proxima) "musica>" else "musica<" }
        override fun abrirMusica() { eventos += "youtubeMusic" }
        override fun som(nome: String) {}
        fun conta(e: String) = eventos.count { it == e }
    }

    private lateinit var acoes: Gravador
    private lateinit var leitor: Leitor
    private var t = 10.0

    @Before
    fun preparar() {
        Ajustes.alcancePalmas = 1.8; Ajustes.suaveMin = 0.6; Ajustes.rolagem = 1.5
        ESCALA = 2.2
        acoes = Gravador()
        leitor = Leitor(acoes, 1080, 2400)
        leitor.aspectoImagem = ASPECTO
        t = 10.0
    }

    /** Filma `seg` segundos a 30 quadros/s; `f(fração do tempo)` dá a mão em cada quadro (null = sem mão). */
    private fun filmar(seg: Double, f: (Double) -> Analise?) {
        val n = (seg * 30).toInt()
        for (i in 0 until n) {
            t += 1.0 / 30
            val a = f(i.toDouble() / maxOf(n - 1, 1))
            if (a == null) leitor.semMao(t) else leitor.quadro(a, t)
        }
    }

    @Test
    fun cadaGestoEReconhecido() {
        val casos = listOf<Pair<() -> Analise, String>>({ apontar() } to "mouse", { pinca() } to "mouse",
            { doisDedos() } to "dois", { mindinho() } to "mindinho", { punho() } to "punho", { maoAberta() } to "mao", { joia() } to "joia")
        for ((gesto, esperado) in casos) {
            preparar()
            filmar(0.6) { gesto() }
            assertEquals("gesto errado para $esperado", esperado, leitor.pose)
        }
    }

    @Test
    fun cursorSegueAMao() {
        filmar(0.5) { apontar(0.45, 0.45) }
        val x0 = leitor.painel.cursorX; val y0 = leitor.painel.cursorY
        filmar(0.5) { k -> apontar(0.45 + 0.12 * k, 0.45 + 0.12 * k) }
        filmar(0.3) { apontar(0.57, 0.57) }
        assertTrue("o cursor devia ir para a direita (${leitor.painel.cursorX} vs $x0)", leitor.painel.cursorX - x0 > 250)
        assertTrue("o cursor devia descer (${leitor.painel.cursorY} vs $y0)", leitor.painel.cursorY - y0 > 250)
        assertTrue("apontar não deve tocar na tela: ${acoes.eventos}", acoes.eventos.isEmpty())
    }

    @Test
    fun pincaFazUmClique() {
        filmar(0.5) { apontar() }
        filmar(0.25) { pinca() }
        filmar(0.4) { apontar() }
        assertEquals(listOf("toque"), acoes.eventos)
    }

    @Test
    fun pincaSeguradaEToqueLongo() {
        filmar(0.5) { apontar() }
        filmar(0.9) { pinca() }
        filmar(0.4) { apontar() }
        assertEquals(listOf("descer", "subir"), acoes.eventos)
    }

    @Test
    fun pincaComMovimentoArrasta() {
        filmar(0.5) { apontar() }
        filmar(0.2) { pinca() }
        filmar(0.5) { k -> pinca(0.5 + 0.12 * k, 0.5) }
        filmar(0.2) { pinca(0.62, 0.5) }
        filmar(0.4) { apontar(0.62, 0.5) }
        assertEquals("descer", acoes.eventos.first())
        assertTrue("o dedo devia acompanhar a mão: ${acoes.eventos}", acoes.conta("mover") >= 5)
        assertEquals("subir", acoes.eventos.last())
        assertEquals(0, acoes.conta("toque"))
    }

    @Test
    fun maoVoltaAoMesmoLugarESetaTambem() {
        filmar(0.5) { apontar(0.5, 0.5) }
        val x0 = leitor.painel.cursorX; val y0 = leitor.painel.cursorY
        // passeia com a mão (devagar e rápido) e volta para o mesmo lugar
        filmar(0.6) { k -> apontar(0.5 + 0.06 * k, 0.5 + 0.05 * k) }
        filmar(0.3) { k -> apontar(0.56 - 0.10 * k, 0.55 - 0.09 * k) }
        filmar(0.8) { k -> apontar(0.46 + 0.04 * k, 0.46 + 0.04 * k) }
        filmar(0.8) { apontar(0.5, 0.5) }
        val erro = kotlin.math.hypot((leitor.painel.cursorX - x0).toDouble(), (leitor.painel.cursorY - y0).toDouble())
        assertTrue("a seta não voltou para o mesmo lugar: ficou a $erro px", erro < 16)
    }

    @Test
    fun maoPassandoRapidoComDedosSeTocandoNaoClica() {
        filmar(0.5) { apontar(0.4, 0.5) }
        filmar(0.25) { k -> pinca(0.4 + 0.2 * k, 0.5) }           // a mão passa correndo com os dedos encostando
        filmar(0.4) { apontar(0.6, 0.5) }
        assertEquals(0, acoes.conta("toque"))
    }

    @Test
    fun pincaTremidaNaoDaDoisCliques() {
        filmar(0.5) { apontar() }
        // pinça segurada, mas a leitura "pisca" aberta num quadro a cada quatro
        var n = 0
        filmar(0.5) { n++; if (n % 4 == 0) mao(Dedo.PINCA, Dedo.DOBRADO, Dedo.DOBRADO, Dedo.DOBRADO, Polegar.DOBRADO) else pinca() }
        filmar(0.5) { apontar() }
        assertEquals(listOf("toque"), acoes.eventos)
    }

    @Test
    fun maoParadaTremendoNaoMexeOCursor() {
        val r = Random(7)
        filmar(0.5) { apontar() }
        val x0 = leitor.painel.cursorX; val y0 = leitor.painel.cursorY
        filmar(3.0) { apontar(0.5 + (r.nextDouble() - 0.5) * 0.004, 0.5 + (r.nextDouble() - 0.5) * 0.004) }
        val mexeu = kotlin.math.hypot((leitor.painel.cursorX - x0).toDouble(), (leitor.painel.cursorY - y0).toDouble())
        assertTrue("tremor mexeu o cursor $mexeu px", mexeu < 10)
    }

    /** Anda a mesma distância "de verdade" (em centímetros) com a mão a uma certa distância da câmera. */
    private fun andarCursor(escala: Double): Double {
        preparar()
        ESCALA = escala
        val f = escala / 2.2              // a mesma mão, mais perto (f > 1) ou mais longe (f < 1)
        filmar(0.5) { apontar(0.5, 0.5) }
        val y0 = leitor.painel.cursorY
        filmar(0.5) { k -> apontar(0.5, 0.5 + 0.05 * f * k) }
        filmar(0.4) { apontar(0.5, 0.5 + 0.05 * f) }
        return (leitor.painel.cursorY - y0).toDouble()
    }

    @Test
    fun mesmoGestoPertoOuLongeAndaIgual() {
        val perto = andarCursor(3.5)       // palma ocupando ~1/3 da imagem (uns 20 cm)
        val meio = andarCursor(2.2)
        val longe = andarCursor(0.55)      // palma pequenininha (quase 1 metro)
        assertTrue("o cursor devia andar ($meio px)", meio > 200)
        assertTrue("perto andou $perto e no meio $meio", perto / meio in 0.85..1.18)
        assertTrue("longe andou $longe e no meio $meio", longe / meio in 0.85..1.18)
    }

    @Test
    fun doisDedosRolamAPagina() {
        filmar(0.3) { apontar() }
        filmar(0.3) { doisDedos() }
        filmar(0.6) { k -> doisDedos(0.5 + 0.015 * k, 0.5 + 0.08 * k) }     // desce, com a mão torta um pouquinho
        filmar(0.3) { apontar(0.515, 0.58) }
        assertEquals("descer", acoes.eventos.first())
        assertTrue("a página devia acompanhar a mão: ${acoes.eventos}", acoes.conta("mover") >= 5)
        assertEquals("subir", acoes.eventos.last())
        assertEquals(0, acoes.conta("recentes"))
        val xs = acoes.movidos.map { it[0] }.distinct()
        assertEquals("rolagem vertical não anda para os lados: $xs", 1, xs.size)
    }

    @Test
    fun mindinhoSubindoAumentaODescendoDiminui() {
        filmar(0.3) { apontar() }
        filmar(0.4) { mindinho(0.5, 0.5) }
        assertTrue("parado não mexe no volume: ${acoes.eventos}", acoes.eventos.isEmpty())
        filmar(0.6) { k -> mindinho(0.5, 0.5 - 0.10 * k) }          // sobe a mão ~2 degraus
        filmar(0.3) { mindinho(0.5, 0.40) }
        assertEquals("subindo a mão: 2 degraus para cima", 2, acoes.conta("volume+"))
        filmar(0.9) { k -> mindinho(0.5, 0.40 + 0.20 * k) }         // desce a mão ~4 degraus
        filmar(0.3) { mindinho(0.5, 0.60) }
        assertEquals("descendo a mão: 4 degraus para baixo", 4, acoes.conta("volume-"))
        filmar(0.3) { apontar(0.5, 0.60) }
        assertEquals(6, acoes.eventos.size)
    }

    @Test
    fun maoAbertaSeguradaMostraOsAppsAbertos() {
        filmar(0.3) { apontar() }
        filmar(1.2) { maoAberta() }
        assertEquals("segurando a mão aberta: abre uma vez só", listOf("recentes"), acoes.eventos)
        filmar(0.4) { apontar(0.45, 0.45) }
        filmar(0.25) { pinca(0.45, 0.45) }               // escolhe um app clicando
        filmar(0.3) { apontar(0.45, 0.45) }
        assertEquals(listOf("recentes", "toque"), acoes.eventos)
    }

    @Test
    fun maoAbertaPassandoPulaAMusica() {
        filmar(0.3) { apontar(0.35, 0.5) }
        filmar(0.3) { k -> maoAberta(0.35 + 0.30 * k, 0.5) }       // passa da esquerda para a direita
        filmar(0.15) { maoAberta(0.65, 0.5) }
        filmar(0.5) { k -> maoAberta(0.65 - 0.25 * k, 0.5) }       // a mão volta para o meio
        filmar(0.4) { apontar(0.4, 0.5) }
        assertEquals("pula uma vez para a frente e não volta: ${acoes.eventos}", listOf("musica>"), acoes.eventos)
        filmar(0.6) { apontar(0.65, 0.5) }
        filmar(0.3) { k -> maoAberta(0.65 - 0.30 * k, 0.5) }       // agora da direita para a esquerda
        filmar(0.3) { apontar(0.35, 0.5) }
        assertEquals(listOf("musica>", "musica<"), acoes.eventos)
    }

    @Test
    fun maoAbertaAndandoDevagarNaoPulaMusica() {
        filmar(0.3) { apontar(0.4, 0.5) }
        filmar(1.5) { k -> maoAberta(0.4 + 0.30 * k, 0.5) }
        filmar(0.3) { apontar(0.7, 0.5) }
        assertTrue(acoes.eventos.isEmpty())
    }

    @Test
    fun joiaAbreOYouTubeMusicSemPausar() {
        filmar(0.3) { apontar() }
        filmar(1.0) { joia() }
        filmar(0.3) { apontar() }
        assertEquals("segurando o joia: abre uma vez só", listOf("youtubeMusic"), acoes.eventos)
        assertTrue("joia não é punho: não pode pausar", !leitor.pausado)
    }

    @Test
    fun maoAbertaRapidaNaoAbreOsApps() {
        filmar(0.3) { apontar() }
        filmar(0.3) { maoAberta() }
        filmar(0.3) { apontar() }
        assertTrue(acoes.eventos.isEmpty())
    }

    @Test
    fun punhoPausaEPunhoDeNovoVoltaALer() {
        filmar(0.3) { apontar() }
        filmar(0.6) { punho() }
        assertTrue("devia pausar", leitor.pausado)
        // pausado: nada funciona
        filmar(0.4) { apontar() }
        filmar(0.25) { pinca() }
        filmar(0.3) { apontar() }
        filmar(1.0) { k -> mindinho(0.5, 0.5 - 0.1 * k) }
        filmar(1.0) { maoAberta() }
        assertTrue("pausado não pode fazer nada: ${acoes.eventos}", acoes.eventos.isEmpty())
        // fecha a mão de novo: volta a ler
        filmar(0.6) { punho() }
        assertTrue("devia voltar a ler", !leitor.pausado)
        filmar(0.4) { apontar() }
        filmar(0.25) { pinca() }
        filmar(0.3) { apontar() }
        assertEquals(listOf("toque"), acoes.eventos)
    }

    @Test
    fun punhoRapidoNaoPausa() {
        filmar(0.3) { apontar() }
        filmar(0.15) { punho() }
        filmar(0.3) { apontar() }
        assertTrue(!leitor.pausado)
    }

    @Test
    fun passadaParaOLadoViraATelaSemVoltar() {
        filmar(0.3) { apontar() }
        filmar(0.3) { doisDedos() }
        filmar(0.25) { k -> doisDedos(0.5 - 0.10 * k, 0.5) }     // passada rápida para a esquerda
        filmar(0.2) { doisDedos(0.40, 0.5) }
        filmar(0.5) { k -> doisDedos(0.40 + 0.10 * k, 0.5) }     // a mão volta para o meio
        filmar(0.4) { doisDedos(0.5, 0.5) }
        assertEquals("vira uma vez e não desfaz: ${acoes.eventos}", listOf("virar<"), acoes.eventos)
        filmar(0.6) { doisDedos(0.5, 0.5) }
        filmar(0.25) { k -> doisDedos(0.5 + 0.10 * k, 0.5) }     // agora uma passada para a direita
        filmar(0.4) { doisDedos(0.6, 0.5) }
        assertEquals(listOf("virar<", "virar>"), acoes.eventos)
    }

    @Test
    fun maoTremendoAoFecharAPincaAindaEClique() {
        val r = Random(3)
        filmar(0.5) { apontar() }
        // ao fechar os dedos a mão dá um tranco e treme um pouco: tem que continuar sendo um clique
        filmar(0.3) { k -> pinca(0.5 + 0.012 * k + (r.nextDouble() - 0.5) * 0.006, 0.5 + (r.nextDouble() - 0.5) * 0.006) }
        filmar(0.4) { apontar(0.512, 0.5) }
        assertEquals(listOf("toque"), acoes.eventos)
    }

    @Test
    fun perderAMaoSoltaODedo() {
        filmar(0.3) { apontar() }
        filmar(0.3) { pinca() }
        filmar(0.5) { null }
        assertTrue("sumiu no meio da pinça: não clica (${acoes.eventos})", acoes.eventos.isEmpty())
        filmar(0.3) { apontar() }
        filmar(0.8) { pinca() }              // toque longo e a mão some: o dedo solta
        filmar(0.5) { null }
        assertEquals(listOf("descer", "subir"), acoes.eventos)
        assertTrue(!leitor.painel.maoVista)
    }
}
