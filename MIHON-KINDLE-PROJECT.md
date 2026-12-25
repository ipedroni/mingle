# Mihon to Kindle

## Objetivo

Aplicativo Android nativo para localizar capítulos baixados pelo Mihon em pastas de imagens ou arquivos CBZ, criar EPUBs e preparar um rascunho de e-mail para o endereço pessoal do Kindle.

## Fluxo implementado

1. O usuário escolhe a pasta de downloads pelo seletor de documentos do Android; a permissão de leitura fica persistida.
2. O app procura capítulos em subpastas e arquivos `.cbz`, com ordenação natural das páginas.
3. O usuário escolhe os capítulos e o app cria um EPUB de layout fixo para cada capítulo selecionado.
4. O app salva os EPUBs em `Downloads/Mihon to Kindle` e abre o aplicativo de e-mail com o endereço Kindle e os anexos preparados. O usuário confirma o envio.

## Projeto e compilação

- Projeto Android: `mihon-kindle-android/`.
- Gradle Wrapper: Gradle 8.13; Android Gradle Plugin 8.13.2; Java 17 como nível de linguagem; `compileSdk` 36; `targetSdk` 35; `minSdk` 29.
- Compilação: `cd mihon-kindle-android` e `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).
- APK: `mihon-kindle-android/app/build/outputs/apk/debug/app-debug.apk`.
- Build executado em 21/11/2026: concluído com sucesso. O APK foi empacotado e assinado como build de depuração.
- Teste real em dispositivo (22/11/2026): instalação concluída; o app conseguiu verificar os arquivos, exibir a lista e permitir selecionar capítulos.
- O teste real identificou duas pendências: faltam ações de seleção em lote (selecionar todos e desselecionar todos); e os EPUBs falham ao serem processados pelo Send to Kindle.
- O e-mail é enviado normalmente, mas o arquivo não chega ao Kindle. O mesmo EPUB foi anexado manualmente; o serviço aceitou o envio, mas também falhou ao processá-lo. A causa da falha do EPUB ainda não foi identificada.
- `mihon-kindle-initial.zip` não está na pasta do workspace, então não foi possível compará-lo. O arquivo `mihon-to-kindle-0.1.0.zip` é um pacote anterior do projeto.

## Acesso aos downloads

No Android 11 ou superior, o seletor do sistema não permite escolher pastas dentro de `Android/data`. Se os downloads estiverem nesse local, altere no Mihon o local de armazenamento para uma pasta compartilhada, como `Mihon` na memória interna, e selecione essa pasta no app.

O destinatário deve ser o endereço pessoal do Kindle. O remetente precisa estar autorizado na lista de e-mails de documentos pessoais da Amazon. O envio é confirmado pelo usuário no app de e-mail.

## Limites conhecidos

- Cada capítulo gera um EPUB separado; ainda não há agrupamento de capítulos por série ou volume.
- Metadados `ComicInfo.xml` dentro de CBZ não são lidos.
- Não há envio automático nem armazenamento de senha de e-mail.
- Imagens WebP e GIF são convertidas para JPEG; imagens JPEG e PNG são mantidas.
- A varredura e a conversão precisam ser conferidas com exemplos reais de pastas Mihon em aparelho ou emulador.
- Próximas ações: adicionar controles "Selecionar todos" e "Desselecionar todos"; investigar a validade e a compatibilidade dos EPUBs gerados com o Send to Kindle, capturando a mensagem exata de falha e validando o arquivo antes de alterar a implementação.
