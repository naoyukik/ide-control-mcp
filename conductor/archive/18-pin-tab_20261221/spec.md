# 仕様: タブをピン留めする

## 概要

MCP サーバーに `pin_tab` (ピン留め専用) と `unpin_tab` (ピン留め解除専用) の 2 ツールを追加する。MCP クライアントから `projectPath` 引数で対象プロジェクトを指定し、`filePath` 引数で対象タブをファイルパスで特定する。両ツールとも応答には対象ファイルパスと操作後のピン状態を含め、失敗時は理由をツール応答として呼び出し元へ返す。

対象 Issue: #18「feat: タブをピン留めする」

未解決事項 U1 から U6 は 2026-12-21 の人間の承認により確定した。U1 は 2026-12-23 の人間の再決定により「`pinned` 引数による統合」から「`pin_tab` / `unpin_tab` の分離」へ、U3 は 2026-12-24 の人間の再決定により「`@ApiStatus.Internal` の使用を許容する経路」から「経路 B (`FileEditorManagerEx.windows` + `EditorWindow.setFilePinned` / `isFilePinned`)」へ変更した。確定内容と根拠は [evidence_report.md](./evidence_report.md) に記録する。未解決事項は残っていない。

## 機能要件

- FR-1: MCP サーバーは `pin_tab` と `unpin_tab` の 2 ツールを公開する。両ツールの引数は `projectPath` (文字列、必須) と `filePath` (文字列、必須) のみとし、`pinned` 引数は持たない。各ツールの説明文には操作の内容と副作用 (エディタタブのピン留め状態を変更する) を明記する。
- FR-2: `projectPath` は対象プロジェクトのルートディレクトリの絶対パスで指定する。開いているプロジェクトの特定には既存の `ProjectPathMatcher` を再利用し、ファイルシステム上の実体で判定する。
- FR-3: `filePath` は絶対パスまたはプロジェクトルート相対パスで指定する (U2)。相対パスは `projectPath` のルートと連結して解決する。引数の説明文に両形式を明記する。
- FR-4: `pin_tab` はピン留め専用のツールとし、対象タブをピン留めする (U1 再決定)。`unpin_tab` はピン留め解除専用のツールとし、対象タブのピン留めを解除する。1 つのツールが両操作を切り替える引数は持たない。
- FR-5: ピン留めと状態確認は `FileEditorManagerEx.getInstanceEx(project).windows` と `EditorWindow.setFilePinned` / `isFilePinned` に委ねる (U3 再決定、経路 B)。当初は `FileEditorManager.setPinnedEditorTab` / `hasPinnedEditorTab` の使用を `@ApiStatus.Internal` の許容で決定していたが、IntelliJ Platform SDK の Internal API 禁止規約と `verifyPlugin` の `INTERNAL_API_USAGES` 検出を確認したため不採用とした。`EditorWindow.setFilePinned` は未オープンファイルで例外となるため、各ウィンドウで `window.isFileOpen(file)` をガードする。ピン留め操作と操作後の状態確認は 1 つの EDT ブロックで実行する。同じファイルが複数のタブグループ (分割エディタ) で開いている場合、開いているすべてのタブグループを対象とする (U6)。
- FR-6: 成功時、応答には対象ファイルパスと操作後のピン状態を含める (U4)。`pin_tab` の応答は pinned 状態、`unpin_tab` の応答は unpinned 状態を含む。状態は `windows.any { it.isFileOpen(file) && it.isFilePinned(file) }` の実測値とする。テスト環境の `TestEditorManagerImpl` は `windows` が空配列でピン状態を保持しないため、実測 `pinned = true` は実機 IDE での手動検証で確認する。
- FR-7: `projectPath` が開いているプロジェクトと一致しない場合、何もせず `isError = true` の応答を返す。応答には対象パスと開いているプロジェクトの一覧を含める。
- FR-8: 解決した `filePath` がファイルシステム上に存在しない、またはディレクトリである場合、何もせず `isError = true` の応答を返す。応答には解決後のパスを含める。
- FR-9: ファイルが存在するがエディタで開いていない場合、何もせず `isError = true` の応答を返す。応答にはファイルを開いてから再度呼ぶ旨の次の行動を含める。
- FR-10: `projectPath` または `filePath` が欠けている、空欄、文字列以外の場合、`IdeTabPinner` を呼ばず `isError = true` の応答を返す。
- FR-11: `pin_tab` と `unpin_tab` はサーバー起動時に登録され、クライアントのツール一覧に表示される。両ツールの `readOnlyHint` は `false` とする。

## 非機能要件

- 依存方向は `UI -> App -> Domain <- Infra` を遵守する。`Domain` は IntelliJ Platform に依存しない純粋な Kotlin のまま保つ。新規ファイルは既存の `domain` と `infra` パッケージに置く。`architecture_rules.md` のパッケージ表の更新は不要である。
- ピン留めの境界は既存の 2 ツールと同じ構成とする。`Domain` にインターフェースと結果モデルを定義し、`Infra` で実装する。`plugin.xml` へ `applicationService` として登録し、`testServiceImplementation` にテスト用 Fake を指定する。
- 「一ツール一義」は MCP ツール層の原則とする。`Domain` の境界 (`IdeTabPinner`) はピン留めと解除で対称の同一処理のため 1 組とし、`pin` / `unpin` を 2 組のインターフェースへ分けない。ツール層の `PinTabTool` と `UnpinTabTool` がそれぞれ固定値 (`true` / `false`) を境界へ渡す。
- MCP ツールハンドラーはバックグラウンドスレッドで動作する。`IntelliJTabPinner` はバックグラウンドスレッドを前提とし、ピン留め操作の箇所だけで EDT へ遷移する (`invokeAndWait`)。UI スレッドを長時間ブロックしない。
- 既存の MCP ライフサイクル管理と既存ツールの登録・起動・停止の構造を壊さない。ツール登録はサーバー起動時に行う。
- ツールの説明文と応答文は英語とする。エラーメッセージには事象と利用者が取れる次の行動を含める。
- コードは ktfmt `kotlinlang-style` に従う。新規機能は TDD に従い、失敗するテストを先に追加する。

## 受け入れ基準

- MCP クライアントから `pin_tab` を `projectPath` と `filePath` 付きで呼び出すと、対象タブがピン留めされ、応答に pinned 状態と対象パスが含まれる。
- MCP クライアントから `unpin_tab` を `projectPath` と `filePath` 付きで呼び出すと、対象タブのピン留めが解除され、応答に unpinned 状態と対象パスが含まれる。
- 両ツールとも `filePath` を相対パスで指定しても絶対パスで指定しても同じファイルを対象にできる。
- 開いていないプロジェクトのパス、存在しないファイルのパス、存在するがタブが開いていないファイルのパスを指定すると、それぞれ理由の異なるエラー応答が返る。
- 分割エディタで同じファイルが複数のタブグループで開いている場合、すべてのタブグループが対象になる。この項目は実機 IDE での手動検証で確認する。
- 両ツールとも MCP サーバー起動時に登録され、クライアントのツール一覧に表示される。
- `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` が成功する。

## スコープ外

- タブを閉じる処理、ファイルを開く処理 (`open_file_in_editor` 相当)。
- ピン留め状態を参照する専用ツール (U4 の決定により応答に含めることで充足する)。
- `pinned` 引数による 1 ツールでのピン留め・解除の切り替え (U1 再決定により廃止)。
- プロジェクトの開閉、IDE の終了。
- 複数ファイルの一括指定。1 回の呼び出しで 1 つのファイルを対象とする。
- README の更新。`conductor/product.md` の現状記述の更新だけを行う。
