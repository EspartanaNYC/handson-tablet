package app.handson.celular

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

private val Ouro = Color(0xFFE8B04A)
private val Vermelho = Color(0xFFE0262B)
private val Fundo = Color(0xFF120707)
private val Cartao = Color(0xFF1F0B0B)
private val Verde = Color(0xFF5ADC78)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.getStringExtra("teste") == "ligar") HandsOnService.pedir(this, HandsOnService.LIGAR)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Ouro, onPrimary = Color(0xFF2A1400),
                    secondary = Vermelho, background = Fundo, surface = Cartao,
                    onBackground = Color.White, onSurface = Color.White
                )
            ) { Tela() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra("teste") == "ligar") HandsOnService.pedir(this, HandsOnService.LIGAR)
    }
}

fun acessibilidadeAtiva(c: Context): Boolean {
    val lista = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val comp = ComponentName(c, HandsOnService::class.java)
    return lista.split(':').any { it.equals(comp.flattenToString(), true) || it.equals(comp.flattenToShortString(), true) }
}

@Composable
fun Tela() {
    val ctx = LocalContext.current
    var camera by remember { mutableStateOf(false) }
    var acess by remember { mutableStateOf(false) }
    var ligado by remember { mutableStateOf(false) }
    var erro by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            camera = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            acess = acessibilidadeAtiva(ctx) && HandsOnService.instancia != null
            ligado = HandsOnService.ligado
            erro = HandsOnService.erro
            delay(400)
        }
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    val pronto = camera && acess

    Column(
        Modifier.fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF3A0C0C), Fundo), radius = 1400f))
            .verticalScroll(rememberScrollState())
            .systemBarsPadding()
            .padding(horizontal = 18.dp, vertical = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("HandsOn", color = Ouro, fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Controle o celular com gestos", color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp)
            }
            Surface(shape = RoundedCornerShape(50), color = Cartao, border = BorderStroke(1.dp, if (ligado) Verde else Color.Gray)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (ligado) Verde else Color.Gray))
                    Spacer(Modifier.width(6.dp))
                    Text(if (ligado) "Ligado" else "Desligado", fontSize = 13.sp)
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        Passo(1, "Permitir a câmera", "A imagem é lida só aqui no celular. Nada é gravado nem enviado.", camera) {
            if (!camera) TextButton(onClick = {
                val lista = mutableListOf(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= 33) lista += Manifest.permission.POST_NOTIFICATIONS
                pedir.launch(lista.toTypedArray())
            }) { Text("Permitir") }
        }
        Passo(2, "Ativar em Acessibilidade",
            "É o que deixa os gestos tocarem na tela. Acessibilidade → Apps instalados → HandsOn → Ativar.", acess) {
            if (!acess) {
                Row {
                    TextButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Abrir") }
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)))
                    }) { Text("Está bloqueado?") }
                }
                Text("Se aparecer \"Configuração restrita\": toque em \"Está bloqueado?\", nos 3 pontinhos (⋮) lá em cima → \"Permitir configurações restritas\" e tente de novo.",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }

        Button(
            onClick = { HandsOnService.pedir(ctx, if (ligado) HandsOnService.DESLIGAR else HandsOnService.LIGAR) },
            enabled = pronto,
            colors = ButtonDefaults.buttonColors(containerColor = if (ligado) Vermelho else Ouro,
                contentColor = if (ligado) Color.White else Color(0xFF2A1400)),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth().height(64.dp)
        ) {
            Text(when { !pronto -> "Faça os passos 1 e 2"; ligado -> "Desligar"; else -> "Ligar o HandsOn" },
                fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (ligado) Text("Pronto! Pode sair do app. Para desligar, use o aviso do HandsOn na barra de notificações.",
            color = Verde, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        erro?.let { Text(it, color = Vermelho, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }

        Spacer(Modifier.height(22.dp))
        Text("Gestos", color = Ouro, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        for (g in GUIA_GESTOS) {
            Surface(shape = RoundedCornerShape(16.dp), color = Cartao, border = BorderStroke(1.dp, Ouro.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.icone, fontSize = 30.sp, modifier = Modifier.width(48.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.faz, color = Ouro, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(g.gesto, fontSize = 14.sp, color = Color.White)
                        Text(g.dica, fontSize = 12.sp, color = Color.White.copy(alpha = 0.65f))
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text("Ajustes", color = Ouro, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Deslizador("Quanto a mão precisa andar", "mais", "menos", Config.ALCANCE)
        Deslizador("Firmeza do cursor", "mais solto", "mais firme", Config.FIRMEZA)
        Deslizador("Velocidade da rolagem", "devagar", "rápida", Config.ROLAGEM)
        val prefs = remember { Config.prefs(ctx) }
        var sons by remember { mutableStateOf(prefs.getBoolean(Config.SONS, true)) }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text("Sons dos gestos", fontSize = 15.sp, color = Color.White, modifier = Modifier.weight(1f))
            Switch(checked = sons, onCheckedChange = { sons = it; prefs.edit().putBoolean(Config.SONS, it).apply() })
        }

        Spacer(Modifier.height(14.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = Cartao, border = BorderStroke(1.dp, Ouro.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Para funcionar bem", color = Ouro, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                listOf(
                    "Celular em pé num suporte, com a câmera da frente virada para você.",
                    "Funciona de perto (uns 20 cm) até cerca de 1 metro: a mão inteira precisa aparecer na câmera.",
                    "O cursor anda como um mouse: se chegar na borda, recolha a mão e continue.",
                    "Luz de frente para você; evite janela clara atrás.",
                    "Mexa a mão com calma; para clicar, encoste o polegar no indicador e solte.",
                ).forEach { Text("•  $it", fontSize = 13.sp, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(top = 4.dp)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun Passo(numero: Int, titulo: String, texto: String, feito: Boolean, conteudo: @Composable () -> Unit = {}) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = Cartao,
        border = BorderStroke(1.dp, if (feito) Verde.copy(alpha = 0.6f) else Ouro.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 2.dp).size(34.dp).clip(CircleShape).background(if (feito) Verde else Vermelho), contentAlignment = Alignment.Center) {
                Text(if (feito) "✓" else "$numero", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, color = Ouro, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(texto, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                conteudo()
            }
        }
    }
}

@Composable
fun Deslizador(titulo: String, esquerda: String, direita: String, chave: String) {
    val ctx = LocalContext.current
    val prefs = remember { Config.prefs(ctx) }
    var v by remember { mutableFloatStateOf(prefs.getFloat(chave, 0.5f)) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(titulo, fontSize = 15.sp, color = Color.White)
        Slider(value = v, onValueChange = { v = it }, onValueChangeFinished = { prefs.edit().putFloat(chave, v).apply() })
        Row {
            Text(esquerda, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
            Text(direita, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
        }
    }
}
