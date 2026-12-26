# OpenCode Clone (Rust + Android)

Clone do OpenCode para celular, escrito em Rust com interface [egui](https://github.com/emilk/egui).

## Recursos

- **Chat** com provedores de IA que usam API key.
- **Mais de 100 provedores**: OpenAI, Anthropic, Gemini, Mistral, Groq, DeepSeek, Qwen, Maritaca (Brasil), OpenRouter, provedores locais (Ollama, LM Studio, vLLM...) e um provedor personalizado OpenAI-compatível.
- **Modo demo offline** para testar sem chave.
- **Mini-jogos** enquanto o agente trabalha: Snake, Jogo da Velha (IA perfeita), Teste de Reação e Memória.
- Chaves salvas só no aparelho.

## Estrutura

```
crates/core   catálogo de provedores + cliente HTTP de chat (sem UI)
crates/app    interface egui, jogos e entrada Android (android_main)
.github/workflows/android.yml   gera o APK no GitHub Actions
```

## Gerar o APK (sem instalar nada)

1. Faça push para `main` ou `arena/**`, ou rode **Actions → Build Android APK → Run workflow**.
2. Ao fim, baixe `OpenCodeClone-apk` na aba **Artifacts** da execução.
3. Para publicar numa Release, crie uma tag: `git tag v1.0.0 && git push origin v1.0.0`.

## Compilar localmente (opcional)

```bash
rustup target add aarch64-linux-android
cargo install cargo-apk --locked
export ANDROID_HOME=~/Android/Sdk ANDROID_NDK_HOME=$ANDROID_HOME/ndk/26.1.10909125
cargo apk build --lib -p opencode-app --release
```

Desktop para testar a interface: `cargo run -p opencode-app --bin opencode-desktop`.

## Observações

- Os endpoints e modelos padrão foram escritos de memória: confira em `crates/core/src/providers.rs` e ajuste se algum provedor mudar.
- Provedores locais: no celular, `localhost` é o próprio aparelho. Use o IP do PC na mesma rede Wi-Fi no provedor "Personalizado".
- O APK gerado é assinado com a chave de debug do cargo-apk; para a Play Store é preciso assinar com chave própria.
