package app.handson.celular

import android.content.Context
import android.content.SharedPreferences

/** Ajustes que a pessoa escolhe no app (guardados no celular). */
object Config {
    const val ARQUIVO = "handson"
    const val ALCANCE = "alcance"        // 0 = mão anda mais, 1 = mão anda menos
    const val FIRMEZA = "firmeza"        // 0 = cursor mais solto, 1 = mais firme
    const val ROLAGEM = "rolagem"        // 0 = rola devagar, 1 = rola rápido
    const val SONS = "sons"

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)

    /** Copia os ajustes para o leitor de gestos. */
    fun aplicar(p: SharedPreferences) {
        val a = p.getFloat(ALCANCE, 0.5f).toDouble()
        Ajustes.alcance = 0.75 - 0.30 * a
        val f = p.getFloat(FIRMEZA, 0.5f).toDouble()
        Ajustes.suaveMin = 0.95 - 0.7 * f
        val r = p.getFloat(ROLAGEM, 0.5f).toDouble()
        Ajustes.rolagemGanho = 1.6 + 1.6 * r
    }
}

/** Os gestos, do jeito que aparecem no app. */
data class CartaoGesto(val icone: String, val gesto: String, val faz: String, val dica: String)

val GUIA_GESTOS = listOf(
    CartaoGesto("☝️", "Indicador apontando", "Mover o cursor", "Mexa a mão inteira, sem pressa"),
    CartaoGesto("🤏", "Polegar + indicador", "Clique", "Encoste o polegar no indicador e solte"),
    CartaoGesto("✌️", "Indicador + dedo do meio", "Rolar (roda do mouse apertada)", "A página acompanha a mão: suba, desça ou vá para o lado"),
    CartaoGesto("🤙", "Só o mindinho", "Volume", "Suba a mão = mais alto · desça a mão = mais baixo"),
    CartaoGesto("✊", "Fechar a mão", "Mostrar os apps abertos", "Para escolher outro: aponte e clique nele"),
    CartaoGesto("🖐", "Abrir a mão (depois de fechar)", "Voltar ao app", "Volta para o app em que você estava"),
)
