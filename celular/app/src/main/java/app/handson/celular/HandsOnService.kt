package app.handson.celular

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.PointF
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * O coração do HandsOn no celular:
 *  - liga a câmera frontal e lê a mão com o MediaPipe (tudo no próprio celular);
 *  - desenha o cursor por cima de qualquer app;
 *  - um DEDO VIRTUAL toca e rola a tela acompanhando a mão (serviço de acessibilidade);
 *  - volume, apps abertos, virar a tela e pausa.
 */
class HandsOnService : AccessibilityService(), LifecycleOwner, Acoes,
    SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        const val LIGAR = "app.handson.celular.LIGAR"
        const val DESLIGAR = "app.handson.celular.DESLIGAR"
        const val ALTERNAR = "app.handson.celular.ALTERNAR"
        const val TESTE = "app.handson.celular.TESTE"
        private const val CANAL = "handson"
        private const val TAG = "HandsOn"

        @Volatile var instancia: HandsOnService? = null
            private set
        @Volatile var ligado = false
            private set
        @Volatile var erro: String? = null
            private set

        fun pedir(ctx: Context, acao: String) {
            try { ctx.startService(Intent(ctx, HandsOnService::class.java).setAction(acao)) } catch (e: Exception) {
                Log.w(TAG, "pedir $acao", e)
            }
        }
    }

    private val registro = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registro

    private val principal = Handler(Looper.getMainLooper())
    private lateinit var janelas: WindowManager
    private lateinit var prefs: SharedPreferences
    private var camada: OverlayView? = null
    private var leitor: Leitor? = null
    private var detector: HandLandmarker? = null
    private var analise: ImageAnalysis? = null
    private var executor: ExecutorService? = null
    private var tom: ToneGenerator? = null
    private var quadros = 0
    private var fpsDesde = 0L
    private var giro: Bitmap? = null
    private val matriz = Matrix()
    private val pinturaQuadro = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dedo = DedoVirtual()

    // ───────────────────────── ciclo de vida ─────────────────────────

    override fun onServiceConnected() {
        super.onServiceConnected()
        instancia = this
        janelas = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = Config.prefs(this)
        prefs.registerOnSharedPreferenceChangeListener(this)
        Config.aplicar(prefs)
        registro.currentState = Lifecycle.State.CREATED
        registrarTeste()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            LIGAR -> ligar()
            DESLIGAR -> desligar()
            ALTERNAR -> if (ligado) desligar() else ligar()
        }
        return START_NOT_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        desligar()
        instancia = null
        if (::prefs.isInitialized) prefs.unregisterOnSharedPreferenceChangeListener(this)
        try { unregisterReceiver(receptorTeste) } catch (_: Exception) {}
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        desligar()
        instancia = null
        if (registro.currentState.isAtLeast(Lifecycle.State.CREATED)) registro.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    override fun onSharedPreferenceChanged(p: SharedPreferences, chave: String?) {
        Config.aplicar(p)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val t = tamanhoTela()
        leitor?.larguraTela = t.x
        leitor?.alturaTela = t.y
        analise?.targetRotation = rotacaoTela()
    }

    // ───────────────────────── ligar / desligar ─────────────────────────

    fun ligar() {
        if (ligado) return
        erro = null
        if (!::janelas.isInitialized) {
            erro = "Ative o HandsOn em Acessibilidade primeiro"
            return
        }
        try {
            iniciarPrimeiroPlano()
        } catch (e: Exception) {
            erro = "Não consegui ligar a câmera: ${e.message}"
            Log.e(TAG, "startForeground", e)
            return
        }
        ligado = true
        val tela = tamanhoTela()
        val l = Leitor(this, tela.x, tela.y)
        leitor = l
        criarCamada(l)
        tom = try { ToneGenerator(AudioManager.STREAM_SYSTEM, 35) } catch (_: Exception) { null }
        executor = Executors.newSingleThreadExecutor()
        executor?.execute { criarDetector() }
        registro.currentState = Lifecycle.State.STARTED
        ligarCamera()
        som("volta")
    }

    fun desligar() {
        if (!ligado) return
        ligado = false
        dedo.cancelar()
        try { ProcessCameraProvider.getInstance(this).get().unbindAll() } catch (_: Exception) {}
        if (registro.currentState.isAtLeast(Lifecycle.State.STARTED)) registro.currentState = Lifecycle.State.CREATED
        analise?.clearAnalyzer(); analise = null
        val ex = executor; executor = null
        val d = detector; detector = null
        ex?.execute { try { d?.close() } catch (_: Throwable) {} }
        ex?.shutdown()
        camada?.let { try { janelas.removeView(it) } catch (_: Exception) {} }
        camada = null
        leitor = null
        tom?.release(); tom = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun iniciarPrimeiroPlano() {
        val gerente = getSystemService(NotificationManager::class.java)
        gerente.createNotificationChannel(NotificationChannel(CANAL, "HandsOn ligado", NotificationManager.IMPORTANCE_LOW))
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val parar = PendingIntent.getService(this, 1, Intent(this, HandsOnService::class.java).setAction(DESLIGAR), PendingIntent.FLAG_IMMUTABLE)
        val aviso = Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_frente)
            .setContentTitle("HandsOn está lendo seus gestos")
            .setContentText("Toque em Desligar para parar")
            .setContentIntent(abrir)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Desligar", parar).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(7, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        else startForeground(7, aviso)
    }

    // ───────────────────────── camada de desenho ─────────────────────────

    private fun criarCamada(l: Leitor) {
        val v = OverlayView(this)
        v.painel = l.painel
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        janelas.addView(v, lp)
        camada = v
    }

    @Suppress("DEPRECATION")
    private fun tamanhoTela(): Point = Point().also { janelas.defaultDisplay.getRealSize(it) }

    @Suppress("DEPRECATION")
    private fun rotacaoTela(): Int = janelas.defaultDisplay.rotation

    // ───────────────────────── câmera + MediaPipe ─────────────────────────

    private fun criarDetector() {
        fun opcoes(d: Delegate) = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").setDelegate(d).build())
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.4f)       // acha a mão pequena (longe da câmera)
            .setMinHandPresenceConfidence(0.4f)
            .setMinTrackingConfidence(0.5f)
            .setRunningMode(RunningMode.VIDEO)
            .build()
        val novo = try {
            HandLandmarker.createFromOptions(this, opcoes(Delegate.GPU))
        } catch (e: Throwable) {
            Log.w(TAG, "GPU indisponível, usando CPU", e)
            try { HandLandmarker.createFromOptions(this, opcoes(Delegate.CPU)) } catch (e2: Throwable) {
                erro = "Não consegui carregar o leitor da mão: ${e2.message}"
                Log.e(TAG, "modelo", e2)
                null
            }
        }
        if (ligado) detector = novo else novo?.close()
    }

    private fun ligarCamera() {
        val futuro = ProcessCameraProvider.getInstance(this)
        futuro.addListener({
            if (!ligado) return@addListener
            try {
                val provedor = futuro.get()
                val construtor = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setResolutionStrategy(
                            ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        ).build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setTargetRotation(rotacaoTela())
                pedir30Quadros(provedor, construtor)
                val a = construtor.build()
                a.setAnalyzer(executor!!) { img -> analisarQuadro(img) }
                provedor.unbindAll()
                provedor.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, a)
                analise = a
            } catch (e: Exception) {
                erro = "Não consegui abrir a câmera frontal: ${e.message}"
                Log.e(TAG, "camera", e)
                desligar()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /**
     * Com pouca luz, a câmera da frente costuma cair para ~15 quadros por segundo (atraso e tremido).
     * Pede a faixa mais rápida que ela aceita, até 30 quadros fixos.
     */
    @androidx.annotation.OptIn(markerClass = [ExperimentalCamera2Interop::class])
    private fun pedir30Quadros(provedor: ProcessCameraProvider, construtor: ImageAnalysis.Builder) {
        try {
            val info = provedor.availableCameraInfos.firstOrNull { it.lensFacing == CameraSelector.LENS_FACING_FRONT } ?: return
            val faixas = Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES) ?: return
            val melhor = faixas.filter { it.upper in 24..30 }.maxWithOrNull(compareBy({ it.lower }, { it.upper })) ?: return
            Camera2Interop.Extender(construtor).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, melhor)
            Log.i(TAG, "câmera: faixa de quadros $melhor (opções: ${faixas.joinToString()})")
        } catch (e: Throwable) {
            Log.w(TAG, "faixa de quadros", e)
        }
    }

    private fun analisarQuadro(img: ImageProxy) {
        try {
            val det = detector ?: return
            val l = leitor ?: return
            val bruto = img.toBitmap()
            val rot = img.imageInfo.rotationDegrees
            val w = if (rot % 180 == 0) bruto.width else bruto.height
            val h = if (rot % 180 == 0) bruto.height else bruto.width
            var g = giro
            if (g == null || g.width != w || g.height != h) { g = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); giro = g }
            // gira para ficar "em pé" e espelha (a câmera frontal funciona como um espelho)
            matriz.reset()
            matriz.postTranslate(-bruto.width / 2f, -bruto.height / 2f)
            matriz.postRotate(rot.toFloat())
            matriz.postScale(-1f, 1f)
            matriz.postTranslate(w / 2f, h / 2f)
            Canvas(g!!).drawBitmap(bruto, matriz, pinturaQuadro)
            val agoraMs = SystemClock.uptimeMillis()
            val r = det.detectForVideo(BitmapImageBuilder(g).build(), agoraMs)
            val t = agoraMs / 1000.0
            l.aspectoImagem = w.toDouble() / h
            if (r.landmarks().isEmpty() || r.worldLandmarks().isEmpty()) {
                l.semMao(t)
            } else {
                val im = r.landmarks()[0].map { P3(it.x().toDouble(), it.y().toDouble(), it.z().toDouble()) }
                val mu = r.worldLandmarks()[0].map { P3(it.x().toDouble(), it.y().toDouble(), it.z().toDouble()) }
                l.quadro(analisar(im, mu, w.toDouble() / h), t)
            }
            quadros++
            if (agoraMs - fpsDesde > 1000) {
                l.painel.fps = quadros * 1000f / (agoraMs - fpsDesde)
                quadros = 0; fpsDesde = agoraMs
            }
            camada?.postInvalidateOnAnimation()
        } catch (e: Throwable) {
            Log.w(TAG, "quadro", e)
        } finally {
            img.close()
        }
    }

    // ───────────────────────── dedo virtual: encosta, desliza e solta seguindo a mão ─────────────────────────

    private inner class DedoVirtual {
        private var traco: GestureDescription.StrokeDescription? = null
        private var ultimo = PointF()
        private var alvo: PointF? = null
        private var soltar = false
        private var enviando = false
        private var ativo = false
        private var inicioMs = 0L
        private val caminho = ArrayList<PointF>()       // para o plano B (se o sistema não aceitar o modo contínuo)
        private var pendente: PointF? = null           // novo toque esperando o anterior terminar
        private var falhas = 0                         // interrupções seguidas do modo contínuo
        var semContinuo = false

        fun descer(x: Float, y: Float) {
            if (ativo) subir()
            if (enviando && !semContinuo) { pendente = PointF(x, y); return }
            pendente = null
            if (falhas < 3) semContinuo = false        // uma interrupção (um aviso do sistema) não estraga o resto
            ativo = true; soltar = false; alvo = null
            ultimo = PointF(x, y); inicioMs = SystemClock.uptimeMillis()
            caminho.clear(); caminho.add(PointF(x, y))
            if (semContinuo) return
            val p = Path().apply { moveTo(x, y) }
            val s = GestureDescription.StrokeDescription(p, 0, 25, true)
            traco = s
            enviar(s)
        }

        fun mover(x: Float, y: Float) {
            if (!ativo) return
            alvo = PointF(x, y)
            caminho.add(PointF(x, y))
            if (!enviando && !semContinuo) proximo()
        }

        fun subir() {
            if (!ativo) return
            soltar = true
            if (semContinuo) { planoB(); ativo = false; return }
            if (!enviando) proximo()
        }

        fun cancelar() { ativo = false; soltar = false; traco = null; alvo = null; pendente = null }

        private fun depoisDeEnviar() {
            val p = pendente
            if (p != null && !ativo) { pendente = null; descer(p.x, p.y) } else proximo()
        }

        private fun enviar(s: GestureDescription.StrokeDescription) {
            enviando = true
            val ok = dispatchGesture(GestureDescription.Builder().addStroke(s).build(),
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) { enviando = false; falhas = 0; depoisDeEnviar() }
                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        enviando = false
                        pendente?.let { p -> if (!ativo || soltar) { ativo = false; pendente = null; principal.post { descer(p.x, p.y) }; return } }
                        if (ativo && !soltar && falhas < 5) {
                            // o sistema interrompeu no meio do arrasto: encosta de novo onde estava e continua
                            falhas++
                            Log.w(TAG, "toque contínuo interrompido: encostando de novo")
                            val onde = ultimo
                            ativo = false
                            principal.post { descer(onde.x, onde.y) }
                            return
                        }
                        if (ativo && !semContinuo) {
                            Log.w(TAG, "toque contínuo cancelado: usando o modo simples neste gesto")
                            semContinuo = true
                            falhas++
                            if (soltar) { planoB(); ativo = false }
                        }
                    }
                }, principal)
            if (!ok) { enviando = false; semContinuo = true }
        }

        private fun proximo() {
            val s = traco ?: return
            if (!ativo) return
            val destino = alvo
            alvo = null
            // ao soltar: primeiro termina o movimento; depois segura parado um instante e só então levanta
            // (assim a página não sai "escorregando" sozinha)
            val fim = soltar && destino == null
            val ponto = destino ?: ultimo
            val p = Path().apply { moveTo(ultimo.x, ultimo.y); lineTo(ponto.x + 0.01f, ponto.y) }
            val novo = try { s.continueStroke(p, 0, if (fim) 110 else 30, !fim) } catch (e: Exception) {
                Log.w(TAG, "continueStroke", e); semContinuo = true; if (fim) { planoB(); ativo = false }; return
            }
            ultimo = PointF(ponto.x + 0.01f, ponto.y)
            if (fim) { ativo = false; traco = null } else traco = novo
            enviar(novo)
        }

        /** Plano B: repete o movimento inteiro de uma vez ao soltar (clique ou arrasto). */
        private fun planoB() {
            if (caminho.isEmpty()) return
            val p = Path()
            caminho.forEachIndexed { i, q -> if (i == 0) p.moveTo(q.x, q.y) else p.lineTo(q.x, q.y) }
            val dur = (SystemClock.uptimeMillis() - inicioMs).coerceIn(40L, 3000L)
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, dur)).build(), null, principal)
            caminho.clear()
        }
    }

    // ───────────────────────── ações (Acoes) ─────────────────────────

    override fun toque(x: Float, y: Float) {
        principal.post {
            val p = Path().apply { moveTo(x, y) }
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 45)).build(), null, principal)
        }
    }

    override fun dedoDescer(x: Float, y: Float) { principal.post { dedo.descer(x, y) } }
    override fun dedoMover(x: Float, y: Float) { principal.post { dedo.mover(x, y) } }
    override fun dedoSubir() { principal.post { dedo.subir() } }

    override fun volume(degraus: Int) {
        principal.post {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            val dir = if (degraus > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            repeat(kotlin.math.min(kotlin.math.abs(degraus), 5)) {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI)
            }
        }
    }

    override fun recentes() {
        principal.post { performGlobalAction(GLOBAL_ACTION_RECENTS) }
    }

    /** Passada rápida para o lado: vira a tela inicial, a lista de apps, fotos... */
    override fun virarTela(y: Float, paraEsquerda: Boolean) {
        principal.post {
            val t = tamanhoTela()
            val a = t.x * 0.85f; val b = t.x * 0.15f
            val p = Path().apply { if (paraEsquerda) { moveTo(a, y); lineTo(b, y) } else { moveTo(b, y); lineTo(a, y) } }
            dedo.cancelar()
            dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 180)).build(), null, principal)
        }
    }

    /** Próxima / anterior no app que estiver tocando música (Spotify, YouTube Music...). */
    override fun musica(proxima: Boolean) {
        principal.post {
            val audio = getSystemService(AUDIO_SERVICE) as AudioManager
            val tecla = if (proxima) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, tecla))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, tecla))
        }
    }

    /** Abre o YouTube Music; se não estiver instalado, abre a página dele na Play Store. */
    override fun abrirMusica() {
        principal.post {
            val pacote = "com.google.android.apps.youtube.music"
            val abrir = packageManager.getLaunchIntentForPackage(pacote)
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pacote"))
            try {
                startActivity(abrir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pacote"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e2: Exception) { Log.w(TAG, "abrir YouTube Music", e2) }
            }
        }
    }

    override fun som(nome: String) {
        if (!prefs.getBoolean(Config.SONS, true)) return
        val t = tom ?: return
        try {
            when (nome) {
                "clique" -> t.startTone(ToneGenerator.TONE_PROP_BEEP, 30)
                "tique" -> t.startTone(ToneGenerator.TONE_CDMA_PIP, 20)
                "menu" -> t.startTone(ToneGenerator.TONE_PROP_BEEP2, 80)
                "volta" -> t.startTone(ToneGenerator.TONE_PROP_ACK, 100)
            }
        } catch (_: Exception) {}
    }

    // ───────────────────────── teste automático (só o computador ligado por cabo consegue mandar) ─────────────────────────

    private val receptorTeste = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            val t = tamanhoTela()
            when (i?.getStringExtra("acao")) {
                "ligar" -> ligar()
                "recentes" -> recentes()
                "virar" -> virarTela(t.y * 0.5f, true)
                "virar_dir" -> virarTela(t.y * 0.5f, false)
                "musica" -> musica(true)
                "joia" -> abrirMusica()
                "toque" -> toque(t.x / 2f, t.y * 0.45f)
                "volume" -> volume(1)
                "volume_menos" -> volume(-1)
                "rolar" -> {
                    val x = t.x / 2f; val y0 = t.y * 0.75f
                    principal.post { dedo.descer(x, y0) }
                    for (k in 1..20) principal.postDelayed({ dedo.mover(x, y0 - k * t.y * 0.025f) }, k * 35L)
                    principal.postDelayed({ dedo.subir() }, 800)
                }
            }
            Log.i(TAG, "teste: ${i?.getStringExtra("acao")}")
        }
    }

    private fun registrarTeste() {
        // protegido: só quem tem a permissão DUMP (o computador, pelo cabo) pode mandar
        val f = IntentFilter(TESTE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receptorTeste, f, "android.permission.DUMP", principal, RECEIVER_EXPORTED)
        else registerReceiver(receptorTeste, f, "android.permission.DUMP", principal)
    }
}
