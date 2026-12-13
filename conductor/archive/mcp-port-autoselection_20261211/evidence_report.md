# Evidence Report: Issue #37

## Discovery Summary

- 課題: デフォルトポート 3000 は競合しやすいため 65501 へ変更し、競合時は 65502 以降を探索して設定へ永続化する。
- 制約: 仕様詳細は HQ 指示により今回は確定しない。実装フェーズへ委譲する。
- 成功条件: 既定値 65501、競合時の自動選択、保存値の再起動後の維持。
- 未確定事項: 「登録時」のタイミング、全候補使用中時の挙動。

## Codebase Findings

- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerPort.kt:21` — 既定値 `McpServerPort(3000)`。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerEndpoint.kt:13` — `DEFAULT_PORT` は `McpServerPort.DEFAULT.value` を参照。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerPortAvailability.kt:8-11` — ポート空き判定の Domain 境界。ソケット操作を Infra に隔離する既存設計。
- `src/main/kotlin/com/github/naoyukik/idecontrolmcp/services/McpServerSettingsService.kt:18,23,43,49` — `@Storage` による永続化と既定値のフォールバック。
- `src/test/kotlin/com/github/naoyukik/idecontrolmcp/domain/McpServerPortTest.kt:33-34` — 既定値 3000 を前提とするテスト。
- IDE Index MCP はプロジェクトが IntelliJ で未オープンのため利用不可。テキスト検索とファイル直読で代替した。

## Clarifying Questions

- 仕様詳細は HQ が「今回は詰めない」と明示したため、判断委任として扱い Step 4 へ進む。

## Architecture Options

- 実装フェーズで Minimal Changes / Clean Architecture / Pragmatic Balance を比較する。今回は選定しない。

## Sequential Thinking Checkpoints Summary

- Step 1: 要求・制約・成功条件を Issue #37 から抽出した。
- Step 2: 既存のポート定義、空き判定境界、永続化サービスを特定した。
- Step 3: 未確定事項を確認し、HQ の委任判断でゲートを通過した。

## Evidence

- Context7 `/jetbrains/intellij-sdk-docs`: `PersistentStateComponent` は `@State` と `@Storage` でアプリケーションレベル設定を永続化する。App レベルでは専用 XML ファイルの利用が推奨され、`other.xml` は非推奨。
  - https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/basics/persisting_state_of_components.md
  - https://github.com/jetbrains/intellij-sdk-docs/blob/main/topics/tutorials/settings_tutorial.md
- 調査日: 2026-12-11
- 規約整合: `conductor/code_styleguides/architecture_rules.md` の Domain / Infra 分離と、`conductor/workflow.md` のコミット前 ktfmt ゲートに沿う。
