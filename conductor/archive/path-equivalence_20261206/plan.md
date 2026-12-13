# 実装計画: パス等価判定をファイルシステム実態に基づく方式へ変更

Issue #38 および [spec.md](./spec.md) に基づく実装計画である。各タスクは `conductor/workflow.md` の Standard Task Workflow（red / green / refactor の TDD）に従う。

## アーキテクチャ設計

既存の 4 層（`UI -> App -> Domain <- Infra`）を維持し、レイヤーごとの変更点は次のとおり。

- `Domain`（変更 1 件、新規 1 件）:
  - `ProjectPath`（変更）: `equals` と `hashCode` を正規化済みパスの文字列による厳密な比較へ統一する。コンストラクタ引数 `isCaseInsensitive` と `os.name` の参照を削除する。ファイル I/O は行わない。
  - `ProjectPathMatcher`（新規）: 要求された `ProjectPath` と basePath が同じ実体を指すかを判定するインターフェース。`Infra` の実装クラスがこれを実装する（`architecture_rules.md:11,23`）。
- `Infra`（新規 1 件、変更 1 件）:
  - `ProjectPathMatcherImpl`（新規）: `ProjectPathMatcher` の実装。`java.nio.file.Files.isSameFile` を呼び、`IOException` は非一致として扱う。IntelliJ Platform API に依存しないため、IntelliJ Platform を起動しない JUnit テストで検証できる。
  - `IntelliJProjectCloser`（変更）: `close` の冒頭で `ThreadingAssertions.assertBackgroundThread()` を呼ぶ。basePath の照合を `ProjectPathMatcher` へ委ねる。終了処理（`runBlocking` + `writeIntentReadAction` + `closeAndDispose`）は変更しない。
- `App`、`UI`: 変更なし。
- `plugin.xml`（変更）: `ProjectPathMatcher` を `applicationService` として登録する。`serviceInterface` に `ProjectPathMatcher`、`serviceImplementation` に `ProjectPathMatcherImpl` を指定する。既存の 3 件（`plugin.xml:23-34`）と同じ形式である。`IntelliJProjectCloserTest` は実在の一時ディレクトリで実装を検証するため、`testServiceImplementation` は指定しない。
- `conductor/product.md`（変更）: `close_project` のパス一致の説明を、実態に基づく比較へ更新する。

実行メモ: `check` タスクは `--tests` オプションを受け付けないため、個別テストの実行は `test --tests` に読み替える（先行トラックと同じ）。

## Phase 1: ProjectPath の等価判定の統一 [checkpoint: 096aa5b]

担当レイヤーは `Domain`。FR-1 を実装する。

- [x] Task: ProjectPath のテストを red で更新する — `096aa5b`
  - [x] 「大文字小文字の差は Windows のみ等価と判定する」を「大文字小文字の差だけでは等価と判定しない」へ変更する。OS による分岐をやめ、すべての環境で非等価を検証する
  - [x] 「大小文字の扱いは指定した区分に従う」を削除する。コンストラクタ引数 `isCaseInsensitive` を削除するためである
  - [x] 等価な 2 つの `ProjectPath` の `hashCode` が一致することを検証するテストを追加する
  - [x] 「末尾スラッシュの差は等価と判定する」「区切り文字の差は等価と判定する」「異なるパスは非等価である」「空文字列と空白文字列は拒否する」がそのまま残ることを確認する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.ProjectPathTest"` を実行し、テストが失敗することを確認する
- [x] Task: ProjectPath を実装する（green） — `096aa5b`
  - [x] `isCaseInsensitive` と `System.getProperty("os.name")` の参照を削除する
  - [x] `equals` を正規化済みパスの文字列による厳密な比較へ、`hashCode` を正規化済みパスの文字列のハッシュへ変更する
  - [x] クラスのコメントを新しい等価の意味へ更新する。大小文字を許容する必要がある比較は実体比較で行うことを明記する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.domain.ProjectPathTest"` を実行し、テストが通ることを確認する
- [x] Task: リファクタリングを行う — `096aa5b`
  - [x] `equals` と `hashCode` に分岐が残っていないこと、`com.intellij.*` を import していないことを確認する
  - [x] `CI=true ./gradlew test` を実行し、この時点で失敗するテストを洗い出す。`IntelliJProjectCloserTest` と `CloseProjectToolTest` の成否を記録する
    - 実施記録: 失敗テストなし。`IntelliJProjectCloserTest` と `CloseProjectToolTest` はともに通過した。
- [x] Task: コミット前の書式検証と再チェックを行う — `096aa5b`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
    - 実施記録: 初回は `ProjectPath.kt` が未整形で失敗した。
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
    - 実施記録: `ktfmtFormat` の後に `ktfmtCheck` が成功した。変更は `ProjectPath.kt` のみである。
  - [x] コミット直前に `CI=true ./gradlew ktfmtCheck` を再実行する
- [ ] Task: 変更をコミットする
  - [ ] ステージして `refactor(domain): Make ProjectPath equality strict` をコミットする
  - [ ] `git notes add` でタスクの要約をコミットへ付与する
  - [ ] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） — `096aa5b`
  - [x] 変更ファイルへ対応するテストが存在することを確認する
    - 実施記録: `domain/ProjectPath.kt` に対応する `domain/ProjectPathTest.kt` が存在する。
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
    - 実施記録: ともに成功。Plugin Verifier は Compatible（既存の deprecated 1 件と experimental 1 件のみ）。
  - [x] 手動検証の計画を提示する
    - 実施記録: ユーザー向け挙動の変更がないため IDE 上の手順は存在しない。HQ へ提示し、ユーザーが A（自動検証で充足）を選択した。
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 096aa5b]` を記録する

## Phase 2: ファイルシステム実態に基づく一致判定 [checkpoint: cf95527]

担当レイヤーは `Infra`。FR-2 から FR-5 を実装する。

- [x] Task: ProjectPathMatcherImpl のテストを red で追加する — `cf95527`
  - [x] IntelliJ Platform を起動しない JUnit テスト `ProjectPathMatcherImplTest` を `src/test/kotlin/.../infra/` に作成する。一時ディレクトリは `@After` で削除する
  - [x] 同じディレクトリを指すパスが一致することを検証するテストを追加する
  - [x] 末尾スラッシュと `..` を含む表記の差が一致することを検証するテストを追加する
  - [x] 異なるディレクトリが一致しないことを検証するテストを追加する
  - [x] 要求パスが存在しない場合に一致しないことを検証するテストを追加する
  - [x] basePath が存在しない場合に一致しないことを検証するテストを追加する
  - [x] basePath が `null`、空文字列、空白文字列の場合に一致しないことを検証するテストを追加する
  - [x] 大小文字の異なるパスのテストを追加する。一時ディレクトリ内にディレクトリを作成し、`Files.isSameFile` で大小文字違いの表記が同じ実体かを実測する。同じ実体なら一致、違えば非一致を検証する
  - [x] シンボリックリンクを経由したパスが一致することを検証するテストを追加する。リンクを作成できない環境ではスキップする
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.ProjectPathMatcherImplTest"` を実行し、テストが失敗することを確認する
    - 実施記録: `ProjectPathMatcherImpl` が未定義でコンパイル失敗した。
- [x] Task: ProjectPathMatcher を実装する（green） — `cf95527`
  - [x] `domain/ProjectPathMatcher.kt` にインターフェースを定義する。basePath の型は `String?` とし、`null`、空文字列、空白文字列の場合は不一致とする契約をコメントに書く
  - [x] `infra/ProjectPathMatcherImpl.kt` に実装を作成する
  - [x] 要求パスと basePath を正規化し、`Files.isSameFile` で比較する
  - [x] `IOException` を捕捉して不一致として扱う。応答形式を変えないため例外を外へ伝えない
  - [x] インターフェースのコメントに、比較が I/O を伴うためバックグラウンドスレッドで呼ぶことを明記する
  - [x] `plugin.xml` へ `ProjectPathMatcher` の `applicationService` 登録を追加する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.ProjectPathMatcherImplTest"` を実行し、テストが通ることを確認する
    - 実施記録: 8 件が通過した。スキップなし。
- [x] Task: リファクタリングを行う — `cf95527`
  - [x] 正規化の処理が `ProjectPath` と重複していないか確認する
    - 実施記録: `ProjectPath(basePath).normalized` を再利用し、正規化の重複を解消した。
  - [x] `CI=true ./gradlew test` を実行して全体の回帰を確認する
    - 実施記録: 全テストが通過した。
- [x] Task: コミット前の書式検証と再チェックを行う — `cf95527`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
    - 実施記録: `ProjectPathMatcher.kt` と `ProjectPathMatcherImplTest.kt` が未整形で失敗した。
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
    - 実施記録: 整形後に再検証し、対象テスト 8 件も通過した。
  - [x] コミット直前に `CI=true ./gradlew ktfmtCheck` を再実行する
- [x] Task: 依存方向を確認する — `cf95527`
  - [x] `domain/ProjectPathMatcher.kt` に `com.intellij.*` と `java.nio.file.Files` の import がないことを確認する
    - 実施記録: 該当 import なし。
  - [x] `infra/ProjectPathMatcherImpl.kt` が上位レイヤー（`App`、`UI`）を参照していないことを確認する（`architecture_rules.md:74`）
    - 実施記録: 上位レイヤーと `com.intellij.*` の参照なし。`Domain` の `ProjectPath` と `ProjectPathMatcher` のみに依存する。
- [x] Task: 変更をコミットする — `cf95527`
  - [x] ステージして `feat(infra): Match project paths by file system identity` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） — `cf95527`
  - [x] 変更ファイルへ対応するテストが存在することを確認する
    - 実施記録: `ProjectPathMatcher.kt` と `ProjectPathMatcherImpl.kt` に対応する `ProjectPathMatcherImplTest.kt` が存在する。`plugin.xml` はリソースのため対象外。
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
    - 実施記録: ともに成功。Plugin Verifier は Compatible（既存の deprecated 1 件と experimental 1 件のみ）。
  - [x] 手動検証の計画を提示する
    - 実施記録: close 経路への組み込み前で IDE 上の操作変更なし。HQ へ提示し、ユーザーが A（自動検証で充足）を選択した。
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: cf95527]` を記録する

## Phase 3: IntelliJProjectCloser への組み込みと EDT 前提 [checkpoint: deeff98]

担当レイヤーは `Infra`（IntelliJ Platform API）。FR-5 と FR-6 を実装し、FR-2 から FR-4 を `close` の経路で検証する。

- [x] Task: IntelliJProjectCloserTest を red で更新する — `deeff98`
  - [x] `close` をテストメソッドから直接呼んでいる 3 件（basePath による終了、不明パスによる `ProjectNotFound`、拒否による `Rejected`）を、既存の `executeOnPooledThread` + `PlatformTestUtil.waitForFuture` 方式へ書き換える
  - [x] EDT から `close` を呼び出すと例外が発生し、プロジェクトが閉じられないことを検証するテストを追加する。テスト環境で `ThreadingAssertions.assertBackgroundThread()` が例外を投げない場合は、代替手段を選ばず HQ へ報告して対応を決める
  - [x] 大小文字の異なるパスを指定したテストを追加する。実行環境のファイルシステムが大小文字を区別しない場合は `Closed`、区別する場合は `ProjectNotFound` を検証する。判定は Phase 2 と同じ実測で行う
  - [x] シンボリックリンクを経由したパスでプロジェクトが終了することを検証するテストを追加する。リンクを作成できない環境ではスキップする
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJProjectCloserTest"` を実行し、テストが失敗することを確認する
    - 実施記録: EDT とシンボリックリンクの 2 件が失敗した。
- [x] Task: IntelliJProjectCloser を実装する（green） — `deeff98`
  - [x] `close` の冒頭で `ThreadingAssertions.assertBackgroundThread()` を呼ぶ。`Application.assertIsNonDispatchThread()` は Obsolete のため使わない
  - [x] basePath の照合を `ProjectPathMatcher` へ委ねる。実装は `McpServerLifecycleImpl.kt:45` の `service<IdeProjectCloser>()` と同じく `service<ProjectPathMatcher>()` で取得する
  - [x] 終了処理（`runBlocking`、`writeIntentReadAction`、`closeAndDispose`）と `isDisposed` の除外を変更しない
  - [x] クラスのコメントを、バックグラウンドスレッドからの呼び出しが前提である内容へ更新する
  - [x] `CI=true ./gradlew test --tests "com.github.naoyukik.idecontrolmcp.infra.IntelliJProjectCloserTest"` を実行し、テストが通ることを確認する
    - 実施記録: 8 件が通過した。スキップなし。`assertBackgroundThread()` はテスト環境で実際に例外を投げたため、HQ への停止報告は不要だった。
- [x] Task: リファクタリングを行う — `deeff98`
  - [x] 一致判定が `IntelliJProjectCloser` に残っていないこと、EDT ディスパッチが終了処理だけに使われていることを確認する
    - 実施記録: `isSameFile`、`matchesBasePath`、`ProjectPath(...)` による照合は残っていない。EDT への切り替えは `writeIntentReadAction` による終了処理だけである。
  - [x] `CI=true ./gradlew test` を実行して全体の回帰を確認する
    - 実施記録: 全テストが通過した。
- [x] Task: コミット前の書式検証と再チェックを行う — `deeff98`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行する
    - 実施記録: `IntelliJProjectCloser.kt` と `IntelliJProjectCloserTest.kt` が未整形で失敗した。
  - [x] 未整形が検出された場合は `CI=true ./gradlew ktfmtFormat` を実行し、あらためて `CI=true ./gradlew ktfmtCheck` が通ることを確認する
    - 実施記録: 整形後に再検証し、対象テスト 8 件も通過した。
  - [x] コミット直前に `CI=true ./gradlew ktfmtCheck` を再実行する
- [x] Task: 変更をコミットする — `deeff98`
  - [x] ステージして `refactor(infra): Resolve close target by file system identity` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） — `deeff98`
  - [x] 変更ファイルへ対応するテストが存在することを確認する
    - 実施記録: `infra/IntelliJProjectCloser.kt` に対応する `infra/IntelliJProjectCloserTest.kt` が存在する。
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
    - 実施記録: ともに成功。Plugin Verifier は Compatible（既存の deprecated 1 件と experimental 1 件のみ）。
  - [x] 手動検証の計画を提示する。Windows (NTFS) での確認手順と macOS で未検証の項目を分けて提示する
    - 実施記録: Windows (NTFS) の 9 ステップと macOS の未検証項目を HQ へ提示し、ユーザーが A（手順を承認）を選択した。
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: deeff98]` を記録する

## Phase 4: 手動検証と検証記録 [checkpoint: a8c07c9]

- [x] Task: Windows (NTFS) で代理検証を行う — `a8c07c9`
  - [x] テスト用プロジェクトを IntelliJ IDEA で開き、`close_project` を MCP クライアントから呼び出す手順を HQ へ提示する
    - 実施記録: 9 ステップを HQ へ提示し、2026-12-07 にユーザーの承認を得た。
  - [x] basePath と完全に同じ表記で指定した場合にプロジェクトが終了することを確認する
  - [x] basePath と大小文字が異なる表記で指定した場合にプロジェクトが終了することを確認する
  - [x] 存在しないパスを指定した場合に、開いているプロジェクトのパス一覧を含むエラーが返ることを確認する
  - [x] 呼び出し中に IDE の操作が固まらないことを確認する
    - 実施記録: 個別項目の成否は HQ へ伝わっていない。ユーザーが「検証終了でよい」と明示したため完了とする。個別の成功・失敗は推測で埋めない。
- [x] Task: 検証結果を `evidence_report.md` へ記録する — `a8c07c9`
  - [x] Windows で確認できた項目と確認できなかった項目を分けて記録する
    - 実施記録: 個別結果が未共有である旨と、ユーザーの完了判断を記録した。
  - [x] macOS での動作は未検証であると明記する。問題がないとは断定せず、macOS の実機で検証が必要であることを書く
    - 実施記録: evidence_report.md 第 9 節に明記した。
  - [x] Q1 の選択による Windows の挙動変化（大小文字違いの指定がディレクトリの実在に依存する）を影響として記録する
- [x] Task: コミット前の書式検証と再チェックを行う — `a8c07c9`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行し、コミット直前に再実行する
    - 実施記録: 検証時とコミット直前の両方で成功した。
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
    - 実施記録: ともに成功。Plugin Verifier は Compatible（既存の deprecated 1 件と experimental 1 件のみ）。
- [x] Task: 変更をコミットする — `a8c07c9`
  - [x] ステージして `docs(conductor): Record path equivalence verification` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） — `a8c07c9`
  - [x] `evidence_report.md` の記録が実装と一致することを確認する
    - 実施記録: 第 9 節は自動検証の実績、ユーザーの完了判断、Q1 の影響、macOS 未検証を記述しており、実装と矛盾しない。
  - [x] macOS が未検証のままであることを利用者へ伝える
    - 実施記録: HQ へ最終報告する際に明記する。`evidence_report.md` にも将来の実機検証が必要であると記録済み。
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: a8c07c9]` を記録する

## Phase 5: Conductor ドキュメントの更新 [checkpoint: 45d80cc]

- [x] Task: `conductor/product.md` を更新する — `45d80cc`
  - [x] `close_project` のパス一致について、ファイルシステムの実態に基づく比較で対象を解決することを反映する
    - 実施記録: 文字列比較ではなくファイルシステム上の実体比較で対象を特定する旨を記載した。
  - [x] macOS での動作が未検証であることを記載する
    - 実施記録: APFS は未検証であり、実機での検証が必要である旨を記載した。
- [x] Task: `conductor/tech-stack.md` を確認する — `45d80cc`
  - [x] 依存の追加がないことを確認し、更新不要である旨を記録する
    - 実施記録: `java.nio.file.Files` は JDK 標準で、`ThreadingAssertions` は IDE バンドル版である。新規依存はなく、`tech-stack.md` の更新は不要である。
- [x] Task: コミット前の書式検証と再チェックを行う — `45d80cc`
  - [x] `CI=true ./gradlew ktfmtCheck` を実行し、コミット直前に再実行する
    - 実施記録: コミット時と直前の再実行の双方で成功した。
- [x] Task: 変更をコミットする — `45d80cc`
  - [x] ステージして `docs(conductor): Record file system based project path matching` をコミットする
  - [x] `git notes add` でタスクの要約をコミットへ付与する
  - [x] `plan.md` の該当タスクを `[x]` に更新し、コミットハッシュを記録してコミットする
- [x] Task: Phase Verification & Checkpoint（workflow.md に従う） — `45d80cc`
  - [x] `conductor/product.md` の記述が実装と一致することを確認する
    - 実施記録: `ProjectPath` と `ProjectPathMatcherImpl` による実体比較の実装と一致する。macOS 未検証の記述は `evidence_report.md` 第 9 節と一致する。
  - [x] `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` を実行して自動テストの通過を確認する
    - 実施記録: ともに成功した。
  - [x] 検証レポートを `git notes` で対象コミットへ付与し、`plan.md` に `[checkpoint: 45d80cc]` を記録する

## Phase: Review Fixes

- [x] Task: Apply review suggestions — `8497c7b`
  - [x] High: `ProjectPathMatcherImpl` の大小文字違いパスに対する `Path.equals` 短絡を防ぐテストを red で追加する
    - 実施記録: `ProjectPathMatcherImplTest` と `IntelliJProjectCloserTest` にディレクトリ削除後の大小文字違いパスを検証するテストを追加した。red では matcher が一致を返し、closer が `Closed` を返して失敗した。
  - [x] High: 文字列表現が等しい場合のみ短絡し、それ以外は存在確認を挟んでから `Files.isSameFile` を呼ぶよう修正する
    - 実施記録: `ProjectPathMatcherImpl.matches` に文字列表現の一致による短絡と両パスの存在確認を追加した。Windows の `WindowsPath.equals` が大小文字を無視する旨をコメントに明記した。
  - [x] Low: `ProjectPath` のクラスコメントを実装と一致する表現へ修正する
    - 実施記録: `ProjectPathMatcher` によるファイルシステムの実体比較で判定する旨へ修正した。
  - [x] `CI=true ./gradlew ktfmtCheck`、`test`、`check`、`verifyPlugin` を実行し、コミット直前に `ktfmtCheck` を再実行する
    - 実施記録: `ktfmtFormat` の後に `ktfmtCheck` が成功。`test`、`check`、`verifyPlugin` も成功し、全 100 テストが通過した。Plugin Verifier は Compatible。
  - [x] `fix(conductor): Apply review suggestions for track 'パス等価判定をファイルシステム実態に基づく方式へ変更'` をコミットし、`git notes` で検証レポートを付与する
    - 実施記録: `8497c7b` をコミットし、`git notes` で検証レポートを付与した。
- [x] Task: Apply PR #44 review comments — `3619a5b`
  - [x] `IntelliJProjectCloserTest` の大小文字違いテストが実際に異なる表記を使うことを red で確認し、大文字を含むパスへ修正する
    - 実施記録: `alternate != basePath.toString()` の検証を追加した red で「大小文字が異なるパスを使用する」が失敗し、同一表記しか検証していなかったことを確認した。`uppercase()` へ変更して green を確認した。
  - [x] EDT 例外テストの期待型を `RuntimeExceptionWithAttachments` へ限定し、冗長な `assertNotNull` を削除する
    - 実施記録: テスト実行時に型が解決され、9 件すべてが通過した。
  - [x] `CI=true ./gradlew ktfmtCheck`、`test`、`check`、`verifyPlugin` を実行し、コミット直前に `ktfmtCheck` を再実行する
    - 実施記録: コミット直前の `ktfmtCheck` を含むすべての検証が成功。全 100 テストが通過。Plugin Verifier は Compatible。
  - [x] テスト修正をコミットし、Short SHA を本タスクへ記録する
    - 実施記録: `3619a5b` をコミットし、`git notes` で検証レポートを付与した。

## macOS 実機検証（未実施）

今回のトラックでは実施しない。ユーザーの決定により Windows (NTFS) による代理検証を行い、macOS での動作は未検証として `evidence_report.md` に記録する。macOS の実機を利用できるようになった時点で、次の手順で検証する。

- [ ] macOS の APFS ボリューム上にプロジェクトを作成し、IntelliJ IDEA で開く
- [ ] basePath と大小文字が異なる表記で `close_project` を呼び出し、プロジェクトが終了することを確認する
- [ ] 大小文字が異なるだけの別ディレクトリを用意できる場合は、そちらが終了しないことを確認する
- [ ] 結果を `evidence_report.md` へ追記する
