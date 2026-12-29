# App Agêntico — Rust + Bevy 3D (Android)

Aplicativo agêntico original construído a partir da especificação aprovada em
`/workspace/modos_timing_low_medium_fast.md` e `/workspace/timing-profiles.json`
(14 Skills, timing Low/Medium/Fast, esforço Máximo, Aprovação delimitada,
lotes 4/12/24/30/infinito restrito, overlay de luz branca só-indicador,
ferramentas tipadas sem shell livre). Este projeto é **implementação real em
Rust**, não apenas especificação — com os limites honestos registrados abaixo.

> **Nada aqui está "pronto para uso real" ainda**: falta o Android SDK/NDK
> para gerar o APK e validar em dispositivo (ver "O que falta para o APK").
> O núcleo Rust e a cena 3D compilam e são testados no alvo disponível.

## Framework escolhido: Bevy (motor 3D) + shell Android Kotlin/JNI

Reavaliação feita quando o dono pediu **interface 3D muito realista** e
**efeito 3D nos botões e ícones**:

| Opção | 3D realista | Android | APIs nativas (overlay/intents/acessibilidade) | Veredito |
|---|---|---|---|---|
| **Bevy** | Sim — PBR, luzes/sombras, picking, cena ECS | Sim (`android-game-activity`/`native-activity`, winit) | Via JNI/shell Kotlin | **Escolhido**: único que entrega o 3D pedido com materiais/luz reais e compila/testa neste Sandbox |
| Dioxus Mobile | Não é motor 3D (UI DOM/RSX) | Sim | Via JNI | Descartado: não entrega 3D realista |
| Tauri Mobile | Não (WebView) | Sim | Plugins + JNI | Descartado: WebView não é 3D realista e adiciona frontend web |
| Slint | Parcial (2.5D/elementos) | Sim | Via JNI | Descartado: não entrega o realismo 3D pedido |
| egui/eframe | Não (2D imediata) | Limitado | Via JNI | Descartado: sem PBR/cena 3D |

**Caminho único e coerente**: UM framework de cena/UI — **Bevy 0.15** — sobre o
núcleo Rust `agent-core`, hospedado no Android por um **shell Kotlin fino**
(Manifest, permissões, `OverlayService`, `AgentAccessibilityService`, bridge
JNI). Não há segundo framework de UI misturado. O overlay sobre outros apps é
do shell Kotlin (`TYPE_APPLICATION_OVERLAY`), porque é a API documentada do
Android para isso; a cena Bevy consome o estado do núcleo.

## Arquitetura

```
app-agentico-rust/
├── Cargo.toml                  # workspace (agent-core + agent-3d)
├── crates/
│   ├── agent-core/             # núcleo puro e testado (sem UI, sem segredos)
│   │   └── src/
│   │       ├── spec_generated.rs   # GERADO de timing-profiles.json (fonte única)
│   │       ├── timing.rs       # Low/Medium/Fast + protegidos + prévia 10s do Fast
│   │       ├── reasoning.rs    # Baixo/Médio/Alto/Máximo; fallback honesto; sem custo como fator
│   │       ├── approval.rs     # Padrão/Média/Full delimitada e revogável
│   │       ├── batch.rs        # lotes 4/12/24/30 até reavaliação; infinito só local/reversível
│   │       ├── gesture.rs      # toque parar / deslize cancelar, consumido, só físico real
│   │       ├── overlay.rs      # luz branca só-indicador; maior efeito sem ampliar interceptação
│   │       ├── skills.rs       # 14 Skills com manifesto; desativada = incallável
│   │       ├── tools.rs        # ferramentas tipadas por ID; idempotência por ferramenta
│   │       ├── providers.rs    # só API key (Jarvis + custom HTTPS anti-SSRF); sem IA local/GGUF
│   │       ├── diagnostics.rs  # diagnóstico local somente leitura, sem stdout bruto
│   │       └── sensitive.rs    # suspensão fail-closed em telas sensíveis
│   └── agent-3d/               # camada visual 3D (Bevy)
│       └── src/
│           ├── scene.rs        # cena: câmera, luzes/PBR, painéis das 3 zonas, borda de luz
│           ├── buttons3d.rs    # 20 botões 3D com relevo (idle/pressionado/desabilitado/confirmação)
│           ├── icons3d.rs      # ícones 3D originais dos botões e das 14 Skills
│           └── state.rs        # ponte núcleo→cena; reduzir movimento/sensível vencem
├── android/                    # shell Kotlin/JNI (overlay real, acessibilidade, permissões)
│   └── app/src/main/
│       ├── AndroidManifest.xml
│       ├── java/br/com/cue/agentico/  # MainActivity, OverlayService, AgentAccessibilityService
│       └── cpp/                # bridge JNI mínima
└── tools/extract_spec.py       # gera spec_generated.rs a partir do JSON (fonte única)
```

### Valores com fonte única
`crates/agent-core/src/spec_generated.rs` é **gerado** por
`tools/extract_spec.py` a partir de `/workspace/timing-profiles.json`.
Para regenerar: `python3 tools/extract_spec.py`. Não editar à mão.

## As 3 zonas em 3D (mesma interface base aprovada)

- **Zona 1 — execução (sempre visível):** Iniciar, Pausar, Retomar, Parar,
  Cancelar (destrutivo, separado), Confirmar/Recusar ação, Continuar próximo
  lote — botões 3D com relevo, alvos ≥48dp (preferência 56dp), rótulos
  acessíveis, contadores de lote/ações legíveis.
- **Zona 2 — configurações antes da tarefa:** Esforço, Timing, Ações por
  tarefa, Aprovação, Escopos aprovados (+ revogar um/tudo, destrutivos
  separados), Gesto, Limite operacional, Provedor/chave, Skills, Permissões.
- **Zona 3 — preview/confirmação:** painel de confirmação explícita para
  efeitos externos, fora do escopo, irreversíveis etc. (lógica no núcleo).

**Botões e ícones 3D**: relevo/profundidade com luz e sombra coerentes;
estados pressionado/desabilitado/aguardando confirmação distinguíveis por
forma/posição/rótulo (nunca só por cor); feedback imediato sem atrasar
Pausar/Parar/Cancelar/Confirmar. Ícones originais por função e por Skill,
sempre com rótulo em texto nas ações críticas.

**Trava visual da Legal (vale também para o 3D)**: efeito maior **não**
amplia a interceptação (só faixa dedicada periférica de 24dp + controles
identificados), **não** cobre conteúdo central/campos/botões do app de baixo
nem diálogos de permissão, sem camada invisível sobre o app. Sem
flash/estroboscópio/brilho excessivo em nenhum estado/modo. Com **reduzir
movimento**: apenas relevo estático simples — sem rotação, parallax,
flutuação, pulso amplo ou transição 3D chamativa. Acessibilidade vence o
efeito 3D em Low/Medium/Fast. Suspensão total em login,
pagamento/checkout, diálogos de permissão e campos sensíveis.

## Como rodar / testar (o que funciona hoje, sem Android SDK)

Pré-requisito: Rust (cargo). Nenhuma chave é necessária para compilar/testar.

```bash
cd /workspace/app-agentico-rust
python3 tools/extract_spec.py        # regenera constantes da spec (fonte única)
cargo test -p agent-core             # núcleo: timing, raciocínio, aprovação, lotes, gesto, overlay, skills, ferramentas, provedores, diagnóstico, sensíveis
cargo test -p agent-3d               # camada 3D: botões/ícones, reduzir movimento, critérios de aceite
cargo build -p agent-3d              # binário desktop de validação da cena
cargo run -p agent-3d                # abre a janela 3D (desktop; requer display/GPU)
```

Resultados reais registrados na entrega (comandos e contagens exatos).

## Provedor com API key (sem embutir segredo)

Só provedores com API key — **sem IA local/GGUF**. Provedores do Jarvis
(OpenRouter, DeepSeek, Groq, SambaNova, Novita, NVIDIA NIM, Together) +
endpoint customizado **HTTPS anti-SSRF**. A chave é lida de variável de
ambiente/cofre externo, mascarada na UI/logs e rotacionável:

```bash
export OPENROUTER_API_KEY="..."   # ou DEEPSEEK_API_KEY, GROQ_API_KEY, etc.
```

Nunca coloque chave em código, config versionada ou log. Nunca reutilize
chaves encontradas em APKs (tratar como expostas). O aviso de processamento
pelo provedor (`PROVIDER_PROCESSING_NOTICE`) deve ser exibido antes do envio.

## Permissões Android (separadas, mínimas, revogáveis)

Declaradas no `AndroidManifest.xml`; **nenhuma é concedida pelo app** — o
usuário concede cada uma nas Configurações do Android:

- `INTERNET` — apenas para os provedores com API key (HTTPS).
- `SYSTEM_ALERT_WINDOW` — overlay sobre outros apps (especial, à parte).
- `FOREGROUND_SERVICE` (+ `specialUse`) — manter a sessão durante a tarefa.
- Serviço de **acessibilidade** — automação/leitura por ação explícita e por
  sessão (separado, revogável; revogar desliga a skill na hora).

## Limites do que o Android não expõe (nunca forçar nem contornar)

Alternar rádios do sistema, limpar dados de outro app, forçar parada de
outro app, ler logs/dados internos de outros apps e alterar configurações
protegidas **não** são expostos a apps comuns. Nesses casos, só o caminho
legítimo: abrir a tela oficial para o usuário decidir. Sem root, sem ADB
oculto, sem shell livre/`sh -c`, sem bypass, sem coleta contínua, sem
esconder atividade. Diagnóstico é somente leitura e local, sem
stdout/stderr bruto ao modelo/provedor nem em logs.

## O que falta para gerar/instalar o APK (honesto)

Neste Sandbox **não há Android SDK/NDK nem `adb`**, e os alvos Android do
Rust não estão instalados — portanto **nenhum APK foi gerado** e nenhuma
validação em dispositivo foi feita. Para gerar e instalar:

1. Instalar Android SDK (platform-tools + build-tools) e NDK; definir
   `ANDROID_HOME`/`ANDROID_NDK_HOME`.
2. `rustup target add aarch64-linux-android` e instalar `cargo ndk`.
3. Gerar a biblioteca Rust:
   `cargo ndk -t aarch64-linux-android build --release` →
   copiar o `.so` para `android/app/src/main/jniLibs/arm64-v8a/`.
4. Ligar o ciclo de vida do renderer Bevy (winit/GameActivity) na bridge
   JNI (`android/app/src/main/cpp/bridge.cpp`) — hoje ela é mínima e
   retorna handle 0 (não inicializado) de propósito honesto.
5. `./gradlew assembleDebug` no shell `android/` e instalar com `adb install`.
6. Validar em dispositivo real: overlay (`SYSTEM_ALERT_WINDOW`),
   acessibilidade, suspensão em telas sensíveis, gesto físico real vs.
   sintético, legibilidade dos controles 3D em tamanho real e performance
   (sem polling contínuo; regressão de performance = falha de verificação).

Commits/push/deploy **não** são feitos sem pedido explícito.
