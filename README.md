# Palavras — app Android offline (palavras com som, vídeo e boca animada)

Aplicativo para criar palavras (texto + imagem + som + vídeo curto) e executá-las na tela.
Tudo fica salvo no aparelho (funciona 100% offline). Quando há internet, dá para buscar
sons, vídeos e imagens e salvá-los dentro do app.

## Como gerar o APK (Android Studio)

Requisitos: Android Studio **Koala (2024.1.1) ou mais novo** (já traz JDK 17) e internet na primeira sincronização.

1. `File > Open…` e escolha esta pasta (`palavras`, a que contém `settings.gradle.kts`).
2. Aguarde o **Gradle Sync**. Se o Studio oferecer instalar o *Android SDK Platform 34*, aceite.
   Se oferecer atualizar o Android Gradle Plugin, pode recusar (o projeto já é consistente).
3. `Build > Build Bundle(s) / APK(s) > Build APK(s)`.
4. O arquivo sai em `app/build/outputs/apk/debug/app-debug.apk`. Copie para o tablet e instale
   (permita "instalar apps desconhecidos" para o gerenciador de arquivos).
   Ou conecte o tablet por USB (depuração USB ligada) e clique em ▶ Run.

Versões usadas: Gradle 8.7, Android Gradle Plugin 8.5.2, Kotlin 1.9.24, compileSdk/targetSdk 34, minSdk 26 (Android 8.0).

## Uso

- **Tela inicial (criança):** grade de figuras. Tocar abre a palavra com som, boca animada e botões
  🔊 Ouvir · 🐢 Devagar · 👄 Só a boca · 🎬 Vídeo.
- **Modo adulto:** segure o ⚙ por ~1 segundo e digite o PIN (na 1ª vez você cria o PIN).
  - *Palavras:* criar/editar/apagar/reordenar. Imagem (foto, arquivo ou busca), som (gravar, arquivo
    ou busca), vídeo curto (gravar, arquivo ou busca). Sem som gravado o app usa a voz do aparelho.
  - *Registro:* contagem de vezes que ouviu / tentou / fez som / falou (últimos 7 dias) e exportar CSV.
    Os botões "Tentou / Fez som / Falou" aparecem na tela da palavra quando ligados em *Ajustes*.
  - *Ajustes:* reprodução automática, boca, velocidade do "Devagar", PIN, backup (.zip) e créditos.
- **Busca na internet:** sons e vídeos do Wikimedia Commons, pictogramas ARASAAC (uso não comercial)
  e "link direto" (https) para .mp3/.ogg/.wav/.mp4/.webm/.png/.jpg. Vídeos do YouTube **não** são baixáveis.
- **Backup:** *Ajustes > Exportar backup* salva um .zip na pasta Downloads. Para outro aparelho, use *Importar backup*.

## Sobre a boca animada

É uma animação aproximada, gerada a partir da escrita da palavra (português do Brasil) e sincronizada
com o trecho em que há voz no áudio gravado. Serve para chamar a atenção para a boca; **não substitui** o
modelo e as pistas da fonoaudióloga.

## Estrutura

- `app/src/main/assets/index.html` — todo o aplicativo (HTML/CSS/JS em um só arquivo).
- `app/src/main/java/br/com/palavras/MainActivity.kt` — WebView + ponte nativa: voz do aparelho (TTS),
  download de arquivos (sem limitação de CORS), salvar backup em Downloads, permissões de câmera/microfone.
- O mesmo `index.html` também abre direto no Chrome (para testar), mas gravação de áudio/vídeo só funciona
  em página segura (https/localhost) — no APK funciona.

## Versão 1.1
- Tela de boas-vindas na primeira abertura depois de instalar, com as instruções principais.
- O mesmo conteúdo fica na aba **Sobre** do modo adulto. Enquanto não houver PIN, aparece também um botão **i** na tela inicial.
