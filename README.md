# Agente — Kotlin + Jetpack Compose (Android)

Reescrita nativa em **Kotlin + Jetpack Compose** do projeto `app-agentico-rust`, preservando as regras de negócio, a especificação aprovada, os serviços Android e o visual em relevo 3D escuro com borda periférica de luz branca.

## O que foi portado

- **Núcleo de regras (`br.com.cue.agentico.core`)**:
  - `SpecConstants`: todos os valores da especificação (`Low`/`Medium`/`Fast`, tempos protegidos, orçamentos de raciocínio, borda 4–10dp, faixa 24dp, alvos ≥48dp/56dp, lotes `4/12/24/30`, prévia Fast 10s, 14 `SKILL_IDS`).
  - `Timing`, `Reasoning` (padrão Máximo com fallback honesto; custo nunca é fator), `Approval` (Padrão/Média/Full delimitada e revogável, piso inegociável), `Batch` (lote efetivo limitado por `maxPlanSteps`, infinito só local/reversível), `Gesture` (fail-closed contra toques sintéticos ou telas sensíveis).
  - `Overlay` (máquina de estados e visual periférico sem flash/estroboscópio), `Skills` (catálogo das 14 skills com cálculo de ferramentas efetivas), `Tools` (10 ferramentas tipadas sem shell livre e 5 limites explícitos do Android).
  - `Providers` (8 provedores via API key mascarada + validador HTTPS anti-SSRF, sem IA local/GGUF), `Diagnostics` (resumo somente leitura local), `Sensitive` (suspensão fail-closed).
- **Serviços Android reais**:
  - `OverlayService`: borda periférica de luz branca (`TYPE_APPLICATION_OVERLAY` + `specialUse` foreground service), com controles compactos Pausar/Parar/Cancelar ligados em processo via `AgentControlBridge` (fila limitada a 32 comandos com allowlist).
  - `AgentAccessibilityService`: serviço revogável com `AgentObservationSession` volátil e detecção fail-closed de telas/campos sensíveis.
  - `SystemDiagnosticsReader`: leitura real e local de bateria, rede, armazenamento, versão do SO e status das permissões + atalhos para as telas oficiais de Configurações.
- **Interface Compose com relevo 3D (`br.com.cue.agentico.ui`)**:
  - **Zona 1 — Execução**: cabeçalho com borda de luz branca, contadores de lote/verificadas/requisições, banners de prévia Fast (10s) e suspensão sensível, e os 8 controles em relevo 3D (com Cancelar separado como ação destrutiva).
  - **Zona 2 — Configurações**: esforço, timing, reduzir movimento, teste de sinais sensíveis, tamanho de lote, limite operacional anti-loop, aprovação/escopos revogáveis, gesto de interrupção (com área de teste interativa), provedor/chave mascarada e validação HTTPS anti-SSRF.
  - **Zona 3 — Preview e Confirmação**: card explícito para ações fora do escopo ou protegidas pelo piso inegociável.
  - **Skills (14)** e **Sistema**: status real de permissões, ativação/desativação do `OverlayService`, diagnóstico local, catálogo de ferramentas tipadas e limites do Android.
  - Layout adaptativo (`NavigationBar` em telas compactas, `NavigationRail` em telas largas).

## Limites e pendências (TODOs)

- O executor autônomo de tarefas em apps de terceiros ainda não é disparado automaticamente em segundo plano; os botões de verificação local permitem testar a máquina de estados, lotes, aprovações e overlay real com segurança.
- As chaves de API são mantidas apenas mascaradas em memória durante a sessão (sem gravação em código, logs ou disco) e nenhum envio de rede para provedores LLM é feito automaticamente.
- A validação de acessibilidade e overlay sobre outros aplicativos requer concessão manual pelo usuário nas Configurações do Android em um dispositivo real.
