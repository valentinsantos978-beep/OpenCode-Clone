# OpenCode Clone (Android)

Clone do OpenCode para celular, feito com **Kotlin + Jetpack Compose** e o **Material 3 Expressive** oficial.

## Recursos

- **Chat** com provedores que usam API key (formato OpenAI ou Anthropic).
- **Mais de 100 provedores**, incluindo OpenAI, Anthropic, Gemini, Mistral, Groq, DeepSeek, Qwen, Maritaca (Brasil), OpenRouter, provedores locais (Ollama, LM Studio, vLLM...) e um provedor personalizado.
- **Modo demo offline** para testar sem chave.
- **Mini-jogos** para jogar enquanto o agente trabalha: Snake, 2048, Jogo da Velha (IA imbatível), Teste de Reação e Memória.
- Chaves salvas só no aparelho.

## Estrutura

```
app/src/main/java/com/opencode/clone/
  MainActivity.kt   telas, navegação, chat, provedores
  Games.kt          mini-jogos em Compose
  Providers.kt      catálogo de provedores
  Chat.kt           cliente HTTP (OpenAI / Anthropic)
  Theme.kt          tema Material 3 Expressive
.github/workflows/android.yml   gera o APK no GitHub Actions
```

## Gerar o APK (sem instalar nada)

1. Faça push para `main` ou `arena/**`, ou rode **Actions → Build Android APK → Run workflow**.
2. Baixe `OpenCodeClone-apk` na aba **Artifacts** da execução.
3. Para publicar numa Release, crie uma tag: `git tag v2.0.0 && git push origin v2.0.0`.

O APK é assinado com a chave de debug, então serve para instalar direto no celular, mas não para a Play Store.

## Compilar localmente (opcional)

Com JDK 17 e Android SDK (plataforma 36) instalados:

```bash
gradle :app:assembleDebug
```

## Observações

- Os endpoints e modelos foram escritos de memória: confira em `Providers.kt` antes de publicar.
- Provedores locais: no celular, `localhost` é o próprio aparelho. Use o IP do PC na mesma rede Wi-Fi, pelo provedor "Personalizado".
- As chaves ficam em `SharedPreferences` no aparelho (sem criptografia extra).
