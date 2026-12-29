# Estado da geração do APK-shell (atualizado durante a instalação)

- SDK instalado em `~/android-sdk` (cmdline-tools 16.0): platform-tools, platforms;android-35, build-tools;35.0.0, ndk;27.2.12479018, cmake;3.22.1. Licenças aceitas.
- Java 21 presente. Disco: ~7,8 GB livres (apertado — monitorar).
- Projeto: `/workspace/app-agentico-rust` — núcleo Rust testado (41 testes) + camada Bevy (9 testes), shell Kotlin/JNI mínimo (bridge retorna handle 0, renderer NÃO ligado).
- Objetivo agora: gerar APK-shell debug só para o usuário ver a estrutura. NÃO é o app 3D funcional.
- Faltava no projeto: settings.gradle.kts, build.gradle.kts raiz, gradle-wrapper, gradle.properties, strings.xml (referenciado no accessibility config), local.properties (sdk.dir).
- Pendente: instalar target Rust aarch64-linux-android + cargo-ndk; decidir .so real vs. APK-shell sem .so (bridge mínima em C++ já existe).
- Regras mantidas: permissões separadas/revogáveis, sem segredos, sem root/shell livre, Tecla intacto, overlay só-indicador.
