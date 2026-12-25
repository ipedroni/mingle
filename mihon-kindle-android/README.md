# Mihon to Kindle

App Android nativo para selecionar capítulos baixados no Mihon, criar EPUBs e preparar um e-mail para o endereço pessoal do Kindle.

## Abrir e compilar

Abra `mihon-kindle-android/` no Android Studio. O projeto usa Gradle Wrapper 8.13, Android Gradle Plugin 8.13.2, Java 17, Android SDK 36, target Android 15 (SDK 35) e minSdk 29.

No Windows, compile com:

```powershell
& 'E:\Downloads\codex\assets\ativar.ps1'
& "$env:GRADLE_HOME\bin\gradle.bat" assembleDebug
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Fluxo

- Escolhe uma pasta de downloads pelo seletor do Android e mantém a permissão de leitura.
- Localiza capítulos com imagens em pastas e arquivos `.cbz`.
- Ordena páginas naturalmente (por exemplo, 1, 2, 10).
- Cria um EPUB de layout fixo por capítulo, com progressão da direita para a esquerda.
- Salva os arquivos em `Downloads/Mihon to Kindle`.
- Abre um rascunho no aplicativo de e-mail com endereço Kindle e EPUBs anexados. O usuário confirma o envio.

## Limite de acesso a pastas

No Android 11 ou superior, o seletor não permite escolher pastas dentro de `Android/data`. Se o Mihon usar esse local, mude **Configurações → Dados e armazenamento → Local de armazenamento** para uma pasta compartilhada, como `Mihon` na memória interna, e selecione-a no app.

O remetente do e-mail precisa estar autorizado na lista de e-mails de documentos pessoais da Amazon.

## Estado de validação

O build de depuração foi compilado e assinado. Não havia aparelho ou emulador conectado ao ADB nesta sessão; o fluxo real ainda precisa ser conferido em um dispositivo. Veja `MIHON-KINDLE-PROJECT.md` para o estado e os limites atuais.
