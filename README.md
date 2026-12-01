# GodotMagic

Godot 4.7.2 para Android com interface em Kotlin + Jetpack Compose. A engine é a mesma.

- Projetos, cena, inspetor, arquivos e scripts: telas nativas em Compose.
- Vista 2D/3D: superfície real da engine recortada no layout (`editor/mobile`, módulo C++).
- Teste do jogo: tela cheia, só o jogo e um botão para voltar.
- Código novo: `editor/mobile/` e `platform/android/java/editor/src/main/java/org/godotengine/editor/mobile/`.

## Build

Somente pelo GitHub Actions (`GodotMagic Android arm64`). O APK fica no artefato `GodotMagic-arm64`.
Sem keystore própria, o APK é assinado com a chave de debug do runner: para instalar uma build nova,
desinstale a anterior (os projetos em `Documents/GodotMagic` permanecem).

Licença e README originais da engine: `LICENSE.txt` e `GODOT_README.md`.
