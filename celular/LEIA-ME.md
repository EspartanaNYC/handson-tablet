# HandsOn para celular Android

Versão básica do HandsOn: controle o celular com gestos na frente da câmera da frente.
Um **dedo virtual** clica e rola a tela seguindo a sua mão, por cima de qualquer app.
A imagem da câmera é analisada só no próprio celular: nada é gravado nem enviado.

## Instalar

Baixe no celular: **https://github.com/EspartanaNYC/handson-tablet/releases/download/celular/HandsOnCelular.apk**

1. Abra o arquivo e toque em **Instalar** (permita "instalar apps desta fonte"; no aviso do Play Protect, *Mais detalhes → Instalar mesmo assim*).
2. Abra o HandsOn: **Permitir a câmera → Ativar em Acessibilidade → Ligar o HandsOn**.
   Se aparecer "Configuração restrita": no app, toque em "Está bloqueado?" → **⋮ → Permitir configurações restritas**.
3. Para desligar: no aviso do HandsOn (barra de notificações), toque em **Desligar**.

## Gestos

| Gesto | O que faz |
|---|---|
| ☝️ Indicador apontando | Move o cursor |
| 🤏 Polegar + indicador (encosta e solta) | Clique |
| ✌️ Indicador + dedo do meio | Rolar, como a roda do mouse apertada: a página acompanha a mão |
| 🤙 Só o mindinho | Volume: suba a mão = mais alto, desça a mão = mais baixo |
| ✊ Fechar a mão | Mostra todos os apps abertos |
| 🖐 Abrir a mão (depois de fechar) | Volta para o app em que você estava |

Na tela de apps abertos, para ir para **outro** app: aponte com o indicador e clique nele.

## Para quem mexe no código

Projeto Android (Kotlin), separado do app do tablet. O GitHub monta o APK sozinho a cada mudança na pasta `celular/`
e publica no link acima. Antes de montar, testa os gestos com mãos simuladas (`app/src/test`) e, num celular virtual,
confere se os apps abertos, o voltar ao app, o volume e a rolagem funcionam.
