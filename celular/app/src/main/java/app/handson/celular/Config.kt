package app.handson.celular

import android.content.Context
import android.content.SharedPreferences

/** Ajustes que a pessoa escolhe no app (guardados no celular). */
object Config {
    const val ARQUIVO = "handson"
    const val ALCANCE = "alcance"        // 0 = mão anda mais, 1 = mão anda menos (cursor mais sensível)
    const val FIRMEZA = "firmeza"        // 0 = cursor mais solto, 1 = mais firme
    const val ROLAGEM = "rolagem"        // 0 = rola devagar, 1 = rola rápido
    const val SONS = "sons"

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    /** Copia os ajustes para o leitor de gestos. */
    fun aplicar(p: SharedPreferences) {
        val a = p.getFloat(ALCANCE, 0.5f).toDouble()
        Ajustes.sensibilidade = 0.45 + 0.7 * a          // padrão 0,8 tela por palma
        val f = p.getFloat(FIRMEZA, 0.5f).toDouble()
        Ajustes.suaveMin = 2.1 - 1.6 * f                  // padrão 1,3 Hz
        val r = p.getFloat(ROLAGEM, 0.5f).toDouble()
        Ajustes.rolagem = 0.8 + 1.4 * r                   // padrão 1,5 tela por palma
    }
}

/** Os gestos, do jeito que aparecem no app. */
data class CartaoGesto(val icone: String, val gesto: String, val faz: String, val dica: String)

val GUIA_GESTOS = listOf(
    CartaoGesto("☝️", "Indicador apontando", "Mover o cursor", "Funciona como um mouse: devagar = preciso, rápido = vai longe"),
    CartaoGesto("🤏", "Polegar + indicador", "Clique", "Encoste e solte · segure = toque longo · segure e mova = arrastar"),
    CartaoGesto("✌️", "Indicador + dedo do meio", "Rolar · virar a tela", "Para cima/baixo a página acompanha a mão · passada rápida para o lado troca de tela"),
    CartaoGesto("🤙", "Só o mindinho", "Volume", "Suba a mão = mais alto · desça a mão = mais baixo"),
    CartaoGesto("🖐", "Mão aberta (segure um instante)", "Mostrar os apps abertos", "Para voltar ou trocar de app: aponte e clique nele"),
    CartaoGesto("✊", "Fechar a mão", "Pausar a leitura", "Feche a mão de novo para o HandsOn voltar a ler"),
)
