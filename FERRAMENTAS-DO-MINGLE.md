# Ferramentas do Mingle no Windows

| Ferramenta | Uso no projeto | Como fica no PC |
|---|---|---|
| Android Studio | IDE instalada por Ivan para o Mingle | Aplicativo instalado no Windows |
| Python 3.13.17 | Compilação experimental com Chaquopy | `compartilhados/python/3.13` |
| JDK 21 | Executa o Gradle e compila o código Java | `compartilhados/java/jdk-21` |
| Android SDK | Compila e empacota o APK | `compartilhados/android-sdk` |
| Gradle 8.13 | Executa o build | `compartilhados/gradle/8.13` |
| Chaquopy e Pillow | Empacotam Python e suporte a imagens no APK experimental | Dependências do build |
| Kindle Comic Converter (KCC) | Motor de conversão em avaliação | Integração ao Mingle pendente |

Os caminhos da tabela partem de `E:\Downloads\codex\assets`. Execute `& 'E:\Downloads\codex\assets\ativar.ps1'` antes de compilar no PowerShell. O Wrapper permanece no projeto.

O build experimental com `-PkccPreview` passou no Windows. Isso confirma a compilação do pacote experimental. O uso do KCC e a execução no Galaxy ainda precisam ser validados.
