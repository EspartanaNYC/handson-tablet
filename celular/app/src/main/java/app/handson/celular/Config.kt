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
        Ajustes.alcancePalmas = 2.5 - 1.4 * a          // padrão 1,8 palma para cruzar a tela
        val f = p.getFloat(FIRMEZA, 0.5f).toDouble()
        Ajustes.suaveMin = 0.95 - 0.7 * f                 // padrão 0,6 Hz
        val r = p.getFloat(ROLAGEM, 0.5f).toDouble()
        Ajustes.rolagem = 0.8 + 1.4 * r                   // padrão 1,5 tela por palma
    }
}

/** Os gestos, do jeito que aparecem no app. */
data class CartaoGesto(val icone: String, val gesto: String, val faz: String, val dica: String)

val GUIA_GESTOS = listOf(
    CartaoGesto("☝️", "Indicador apontando", "Mover o cursor", "A seta segue o centro da palma: a mesma posição da mão é sempre o mesmo lugar da tela"),
    CartaoGesto("🤏", "Polegar + indicador", "Clique", "Encoste e solte · segure = toque longo · segure e mova a mão = arrastar"),
    CartaoGesto("✌️", "Indicador + dedo do meio", "Rolar · virar a tela", "Para cima/baixo a página acompanha a mão · passada rápida para o lado troca de tela"),
    CartaoGesto("🤙", "Só o mindinho", "Volume", "Suba a mão = mais alto · desça a mão = mais baixo"),
    CartaoGesto("🖐", "Mão aberta parada (segure um instante)", "Mostrar os apps abertos", "Para voltar ou trocar de app: aponte e clique nele"),
    CartaoGesto("👋", "Mão aberta passando para o lado", "Pular música", "Da esquerda para a direita = próxima · da direita para a esquerda = anterior"),
    CartaoGesto("✊", "Fechar a mão", "Pausar a leitura", "Feche a mão de novo para o HandsOn voltar a ler"),
    CartaoGesto("👍", "Joia", "Abrir o YouTube Music", "Polegar para cima com os outros dedos fechados"),
)
