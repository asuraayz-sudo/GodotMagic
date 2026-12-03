# GodotMagic

Godot 4.7.2 com o editor repensado para Android. A engine continua sendo a mesma; a diferença está na camada de edição: projetos, cena, inspetor, arquivos, scripts e painéis são telas nativas em Kotlin + Jetpack Compose, enquanto a viewport 2D/3D é a superfície real da engine, recortada dentro do layout.

Este é um fork experimental, mantido de forma independente. Não é uma build oficial da Godot Foundation.

[![Fork de godotengine/godot](https://img.shields.io/badge/fork-godotengine%2Fgodot-478CBF?logo=godotengine&logoColor=white)](https://github.com/godotengine/godot)
[![Android arm64-v8a](https://img.shields.io/badge/Android-arm64--v8a-3DDC84?logo=android&logoColor=white)](#instalação)
[![Godot 4.7.2](https://img.shields.io/badge/Godot-4.7.2-478CBF?logo=godotengine&logoColor=white)](https://godotengine.org)
[![Build Android arm64](https://github.com/asuraayz-sudo/GodotMagic/actions/workflows/godotmagic_arm64.yml/badge.svg?branch=main)](https://github.com/asuraayz-sudo/GodotMagic/actions/workflows/godotmagic_arm64.yml)
[![Licença MIT](https://img.shields.io/badge/licen%C3%A7a-MIT-blue)](LICENSE.txt)

## Capturas

<table>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/01-viewport.png"><img src="docs/screenshots/01-viewport.png" width="210" alt="Viewport 2D com a barra de ferramentas do editor"></a><br>
      <sub><b>Vista</b><br>viewport da engine e ferramentas de edição</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/02-scene.png"><img src="docs/screenshots/02-scene.png" width="210" alt="Árvore da cena com o projeto de exemplo"></a><br>
      <sub><b>Cena</b><br>árvore de nós, visibilidade e seleção múltipla</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/03-inspector.png"><img src="docs/screenshots/03-inspector.png" width="210" alt="Inspetor com as propriedades do nó Player"></a><br>
      <sub><b>Inspetor</b><br>propriedades agrupadas e campos tipados</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <a href="docs/screenshots/04-files.png"><img src="docs/screenshots/04-files.png" width="210" alt="Painel de arquivos do projeto"></a><br>
      <sub><b>Arquivos</b><br>navegação, criação, renomeação e exclusão</sub>
    </td>
    <td align="center" width="33%">
      <a href="docs/screenshots/05-scripts.png"><img src="docs/screenshots/05-scripts.png" width="210" alt="Lista de scripts GDScript do projeto"></a><br>
      <sub><b>Scripts</b><br>editor GDScript com autocomplete da engine</sub>
    </td>
  </tr>
</table>

## O que mudou

- **Navegação por abas.** Vista, Cena, Inspetor, Arquivos, Scripts e Painéis ficam na barra inferior. Em telas com pelo menos 720 dp de largura, a navegação passa para uma rail lateral e o painel abre ao lado da viewport.
- **Viewport integrada.** A área 2D/3D é a renderização real da engine, posicionada no layout Compose. A barra superior alterna entre 2D e 3D e expõe seleção, mover, rotacionar, escala, zoom e enquadramento.
- **Desfazer e refazer flutuantes.** Dois botões ficam sobre a viewport, sem precisar voltar à barra superior. O histórico é o mesmo da cena e dos painéis da engine.
- **Sessão em segundo plano.** Um serviço em primeiro plano mantém o processo do editor ativo ao alternar de aplicativo, e o botão Voltar na vista principal minimiza o projeto em vez de fechá-lo.
- **Árvore da cena.** Adicionar, duplicar, excluir, renomear, alternar visibilidade e anexar scripts. A seleção múltipla funciona no toque, e o botão de inspecionar leva direto ao nó escolhido.
- **Inspetor nativo.** Busca de propriedades, seções recolhíveis, campos de texto e numéricos, seletores para enums e validação antes de aplicar o valor. As alterações passam pela mesma ponte usada pelas ferramentas da engine.
- **Arquivos do projeto.** Navegação por caminhos `res://`, criação de cena, script e pasta, renomeação, exclusão e reescaneamento do projeto.
- **Editor GDScript.** Números de linha, destaque de sintaxe, autoindentação, desfazer/refazer, barra de ferramentas para inserir código, autocomplete alimentado pela engine e verificação de erros com lista de linha e coluna.
- **Painéis.** Histórico, grupos, sinais, importação, saída, depurador, áudio, animação, TileMap, tema, SpriteFrames, shader, busca e painéis genéricos da engine, todos em Compose.
- **Configurações do projeto.** A tela de Project Settings é nativa, com busca e edição de valores sem abrir a janela correspondente da engine. A opção **Melhor editor 2d da godot** deixa o arrasto com um dedo mover a vista, o zoom com dois dedos mais estável e exige dois toques rápidos seguidos de arrasto para selecionar e mover nós.
- **Teste do jogo.** O projeto roda em tela cheia, sem a interface do editor, com um botão flutuante para voltar.
- **Servidor MCP local.** O editor inicia um endpoint JSON-RPC 2.0 em `http://127.0.0.1:8765/mcp` para consultar o estado do editor, manipular nós e propriedades, abrir e salvar cenas, buscar arquivos e ler ou gravar scripts.

## Instalação

Requisitos: Android 7.0 (API 24) ou superior e dispositivo com **arm64-v8a**. A build atual não inclui outras ABIs.

1. Abra a execução mais recente em [Actions](https://github.com/asuraayz-sudo/GodotMagic/actions/workflows/godotmagic_arm64.yml).
2. Baixe o artefato `GodotMagic-arm64` e extraia o APK.
3. Instale o APK no dispositivo.

Sem uma keystore própria, o APK é assinado com a chave de debug do runner. Para instalar uma build nova por cima de outra, pode ser necessário desinstalar a versão anterior. Os projetos ficam em `Documents/GodotMagic` e não são removidos com a desinstalação.

## Build

O build é feito somente pelo GitHub Actions, no workflow `GodotMagic Android arm64`. O processo compila a engine com `scons` para `arch=arm64`, gera o editor Android com Gradle e confere se o APK contém apenas a ABI `arm64-v8a`.

```bash
# dentro de platform/android/java
./gradlew generateGodotEditor
```

O artefato final é publicado como `GodotMagic-arm64`. Se alguma etapa falhar, o workflow também guarda o APK bruto em `GodotMagic-raw-apk` para diagnóstico.

## Estrutura

- `editor/mobile/`: ponte C++ entre a engine e a interface móvel.
- `platform/android/java/editor/src/main/java/org/godotengine/editor/mobile/`: telas, painéis e servidor MCP em Kotlin/Compose.
- `platform/android/java/`: projeto Gradle do editor Android.
- `docs/screenshots/`: capturas usadas neste README.

## Licença e créditos

GodotMagic é baseado no [Godot Engine](https://github.com/godotengine/godot), distribuído sob a licença MIT. O texto original da licença está em [LICENSE.txt](LICENSE.txt), e o README da engine, em [GODOT_README.md](GODOT_README.md).
