# Evidence Report: パス等価判定をファイルシステム実態に基づく方式へ変更（実装前調査）

トラック `path-equivalence_20261206`（Issue #38）に対する `autonomous-researcher` Step 1-4 の実施記録である。本レポートは `spec.md` と `plan.md` の裏付けとして作成する。

状態: Step 1 から Step 4 までを記録した。ユーザーは 2026-12-07 に `spec.md` と `plan.md` を承認した。第 9 節に Phase 4 の検証記録を追記した。macOS (APFS) は未検証のままである。

## 1. Discovery Summary (Step 1)

- **Problem Statement**: `close_project` のパス等価判定が `os.name` による文字列比較だけで行われている。macOS の既定ファイルシステムである APFS は大小文字を区別しないため、`/Users/a/Projects/Foo` のような指定が basePath `/Users/a/projects/foo` と一致せず、対象プロジェクトが `ProjectNotFound` になる。
- **Scope**: `close_project` の対象プロジェクト解決で使うパス等価判定。`ProjectPath` の等価判定と、`IntelliJProjectCloser` の basePath 照合。それらのテスト。
- **Non-Goals**: `close_project` 以外のツールの追加や変更。プロジェクト終了処理そのもの（`ProjectManager.closeAndDispose` と保存の挙動）。MCP サーバーのライフサイクル。README と `plugin.xml` の説明文。
- **Constraints**:
  - UI スレッドをブロックする処理を実行しない（`conductor/code_styleguides/architecture_rules.md:35`）。ファイルシステムへの実体比較は I/O を伴うため、EDT 上では実行できない。
  - 依存方向は `UI -> App -> Domain <- Infra` を遵守する。`Domain` は IntelliJ Platform に依存しない（`architecture_rules.md:11,27`）。
  - 新規機能は TDD で進める（`architecture_rules.md:70`、`conductor/workflow.md:32-51`）。
  - コードは ktfmt `kotlinlang-style` に従う。各 Phase のコミット直前に `CI=true ./gradlew ktfmtCheck` を実行する（`workflow.md:14-18`）。
  - 新しい依存ライブラリは追加しない。`java.nio.file.Files` は JDK 標準である。
- **Success Criteria**:
  - macOS で大小文字の異なるパスを指定しても対象プロジェクトが解決されて終了する。
  - 大小文字を区別するファイルシステム（Linux の ext4 など）で、大小文字の異なる別ディレクトリを誤って一致させない。
  - 大小文字の同一なパスに対する既存の挙動（末尾スラッシュ、区切り文字、`..` の正規化）が変わらない。
  - ファイル I/O が EDT 上で実行されない。
  - `CI=true ./gradlew ktfmtCheck`、`test`、`check`、`verifyPlugin` が成功する。

## 2. Codebase Findings (Step 2)

調査手段の記録: JetBrains MCP / IDE Index MCP はこのセッションのツールカタログに含まれていなかったため、シンボル調査は worktree の実ファイル実読（read / grep / glob）で実施した。IntelliJ Platform API の一次ソースは Gradle キャッシュ内の `idea-2026.3-sources.jar` を直接読んだ。JDK API の一次ソースは GitHub の `openjdk/jdk21u` を読んだ。IntelliJ Platform のスレッド規則は Context7 で調査した。

- **[Similar Implementations]**（実装経路: 入口から終端まで）:
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/McpServerLifecycleImpl.kt:45-53`: `close_project` の入口。`addTool` のハンドラーが `closeProjectTool.handle(request)` を呼ぶ。ハンドラーは Ktor CIO のワーカースレッドで動く。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/CloseProjectTool.kt:22-39`: 引数 `projectPath` を `ProjectPath(value)` へ変換する。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/CloseProjectTool.kt:41-57`: `closer.close(projectPath)` を呼び、outcome を `CallToolResult` へ変換する。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/IdeProjectCloser.kt:8-12`: 境界インターフェース。`fun close(projectPath: ProjectPath): ProjectCloseOutcome` は非 suspend である。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloser.kt:23-38`: 終端。`:26` で `openProjects` を取得し、`:28-32` で対象を解決し、`:34-36` で `runBlocking` + `writeIntentReadAction` により終了する。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloser.kt:40-43`: 等価判定の実体。`this == ProjectPath(basePath)` であり、`ProjectPath.equals` に完全に委ねている。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectPath.kt:13-15`: `isCaseInsensitive` の既定値を `System.getProperty("os.name")` から判定している。問題の発生箇所である。
  - `src/main/kotlin/com/github/naoyukik/idecontrolmcp/domain/ProjectPath.kt:23,25-35`: `Path.of(rawValue).normalize()` の文字列比較。`equals` と `hashCode` が同じ分岐を持つ。
- **[Architecture and Dependency Notes]**:
  - `ProjectPath.kt:3` の import は `java.nio.file.Path` のみである。`Domain` は IntelliJ Platform に依存していない。
  - `IntelliJProjectCloser.kt:6-8` は IntelliJ Platform API と coroutines に依存する。I/O を `Infra` に置けば依存方向は保たれる。
  - `src/main/resources/META-INF/plugin.xml:31-34`: `IdeProjectCloser` を `applicationService` として登録している。`serviceImplementation` に `IntelliJProjectCloser`、`testServiceImplementation` に `FakeIdeProjectCloser` を指定する。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloserTest.kt:36-50`: バックグラウンドスレッドから `close` を呼ぶ既存のテストパターン（`executeOnPooledThread` + `PlatformTestUtil.waitForFuture`）。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloserTest.kt:68,83,110`: テストメソッド内で `close` を直接呼んでいる。`BasePlatformTestCase` はテストを EDT 上で実行するため、この 3 件は EDT からの呼び出しである。実体比較を `close` の中へ入れると、この 3 件が EDT 上で I/O を行う。
  - `.github/workflows/build.yml`: `build`、`test`、`verify` の全ジョブが `ubuntu-latest` で動く。CI のファイルシステムは大小文字を区別するため、大小文字の異なるパスが一致する挙動は CI では再現できない。
- **[Reusable Components]**:
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/IntelliJProjectCloserTest.kt:133-144`: 実ディレクトリを作って追加プロジェクトを開くヘルパー。実体比較のテストでそのまま使える。
  - `src/test/kotlin/com/github/naoyukik/idecontrolmcp/infra/FakeIdeProjectCloser.kt:17-21`: `requestedPaths` を記録する Fake。`CloseProjectToolTest.kt:24` が `assertEquals` で照合しており、`ProjectPath.equals` の意味変更はこの照合に影響しない（同一文字列同士の比較であるため）。
  - `grep` で確認した限り、`ProjectPath` を `Set` や `Map` の鍵として使う箇所は存在しない。
- **[Estimated Impact Area]**:
  - 変更: `domain/ProjectPath.kt`、`infra/IntelliJProjectCloser.kt`、`test/.../domain/ProjectPathTest.kt`、`test/.../infra/IntelliJProjectCloserTest.kt`。
  - 必要に応じて新設: 実体比較を担う `Infra` のクラスとそのテスト。
  - 影響なし: `CloseProjectTool.kt`（応答形式は変わらない）、`McpServerLifecycleImpl.kt`、`services/`、`startup/`、`settings/`、`plugin.xml`。
  - ドキュメント: `conductor/tracks/project-close_20261204/spec.md:12` の FR-2 は「一致判定はパスの正規化に基づく」と記す。既存トラックの書き換えは禁止であるため、新トラックの `spec.md` に本仕様が一致判定を置き換える旨を明記する。`conductor/product.md:9` は一致判定の詳細を述べていない。

## 3. Clarifying Questions (Step 3)

- **[Open Questions]**: HQ 経由でユーザーへ報告した。2026-12-07 に全件への回答を得た。
  1. **Q1 `ProjectPath.equals` の `os.name` 分岐の扱い**: 実体比較の導入に伴い、Windows だけ大小文字を許容する文字列比較を残すか、削除して大小文字の許容を実体比較だけに集約するか。
  2. **Q2 EDT からの `close` 呼び出しの扱い**: 実体比較を EDT で実行しないようにする手段を選ぶ。
  3. **Q3 `Files.isSameFile` が `IOException` を投げた場合の扱い**: 要求パスが存在しない場合とアクセスできない場合の応答。
  4. **Q4 大小文字以外の表記差の扱い**: シンボリックリンク経由のパスなど、実体が同じなら等価とするか。
  5. **Q5 macOS 実機検証の実施方法**: 検証環境と実施者。
  6. **Q6 トラック種別**: `refactor` か `bug` か。
- **[User Answers / Delegations]**: すべてユーザーの明示決定である。
  1. Q1: **削除して集約する**。`ProjectPath.equals` を正規化済みパスの文字列による厳密な比較へ統一し、大小文字の許容は実体比較だけに集約する。`os.name` の判定をコードから消す。
  2. Q2: **assert で弾く**。`close` の冒頭で `ThreadingAssertions.assertBackgroundThread()` を呼び、EDT からの呼び出しを例外で弾く。テスト 3 件は既存のバックグラウンドスレッド方式へ書き換える。
  3. Q3: **非一致として扱う**。`ProjectNotFound` を返す。応答形式は変更しない。
  4. Q4: **実体が同じなら等価とする**。シンボリックリンクを経由したパスや `/var` と `/private/var` も等価に含める。
  5. Q5: **Windows (NTFS) で代理検証する**。macOS 実機での動作は「未検証」として本レポートに明記する。Windows で確認できる範囲と確認できない範囲を分けて記録する。Q1 の選択により Windows の大小文字を無視する既存の挙動が変わる点も、影響として明記する。
  6. Q6: **`refactor`**。Issue タイトルの接頭辞に合わせる。
- **[Unresolved Items]**: なし。`spec.md` と `plan.md` は 2026-12-07 にユーザーの承認を得た。承認時の追加の決定は次のとおりである。いずれもユーザーの明示決定である。
  - Q7 アーキテクチャの案: **Option B（Clean Architecture）を確定**する。
  - Q8 テスト用の Fake: **新設しない**。実在する一時ディレクトリで実装を検証する。`testServiceImplementation` の登録も行わない。
  - Q9 `architecture_rules.md` への規約の明記: **このトラックには含めない**。別途 `main` で対応する。
  - Q10 macOS 実機検証: **未検証のまま完了条件外**とする。Q5 の決定と整合する。
  - Q11 `assertBackgroundThread()` がテスト環境で例外を投げない場合: **HQ へ報告して待機する**。代替手段を選ばない。
  - Q12 コミット種別: **Phase 2 のみ `feat(infra)`** とし、他の Phase は `refactor` とする。

## 4. 将来の修正で期待される挙動 (Expected Behavior)

本調査結果とユーザーの決定に基づき、実装トラック（`plan.md` Phase 1-5）において実現すべき挙動を定義する。

- 正常系: 要求パスと起動中プロジェクトの basePath が同じファイルシステム上の実体を指す場合、そのプロジェクトを特定して終了し、成功応答を返す。
- 表記の差: 末尾スラッシュ、`.` や `..`、区切り文字、シンボリックリンクを経由した表記の差は一致として扱う。ファイルシステムが大小文字を区別しない場合（APFS、NTFS）は大小文字の違いも一致として扱う。
- 大小文字を区別するファイルシステム: 大小文字の異なるパスは一致しない。別のディレクトリを誤って終了しない。
- 異常系（非一致）: 実体が一致しない場合、`Files.isSameFile` が `IOException` を投げた場合（要求パスの不存在を含む）、ともに `ProjectNotFound` を返す。応答には開いているプロジェクトのパス一覧を含む。応答形式は変更しない。
- スレッド前提: `close` を EDT から呼び出すと例外が発生し、ファイル I/O とプロジェクトの終了は行われない。MCP ハンドラーはバックグラウンドスレッドで呼び出すため、通常の経路では発生しない。
- 終了処理: `Closed`、`Rejected`、未保存変更の保存、拒否時のプロジェクト残存は変更前と同じである。

## 5. Architecture Options (Step 4)

Q1 と Q2 の決定により、`ProjectPath` の等価意味論と `close` のスレッド前提は固定されている。比較の対象は、実体比較を行うコードをどこに置くかである。

### Option A: Minimal Changes
- **[Change Targets]**: `domain/ProjectPath.kt`（`os.name` 分岐の削除）と `infra/IntelliJProjectCloser.kt`（private メソッド `matchesBasePath` から `Files.isSameFile` を直接呼ぶ）。新規ファイルなし。
- **[Pros]**: 変更ファイルが最小で、新規ファイルがない。
- **[Cons/Risks]**: 一致規則の検証がすべてプロジェクトを開く `BasePlatformTestCase` のテストに依存する。`IntelliJProjectCloser` に IntelliJ Platform API、coroutines、ファイル I/O の 3 種が混在する。
- **[Validation Plan]**: `IntelliJProjectCloserTest` で実プロジェクトを開いて検証する。

### Option B: Clean Architecture
- **[Change Targets]**: `Domain` に一致判定のインターフェース `ProjectPathMatcher` を新設。`Infra` に実装 `ProjectPathMatcherImpl` を新設。`plugin.xml` へ `applicationService` を登録。`IntelliJProjectCloser` がサービス経由で利用する。テスト用の Fake は必須ではない（後述）。
- **[Pros]**: 一致判定を差し替えられる。`architecture_rules.md:23`（`Infra` は `Domain` のインターフェースを実装する）の層定義に合う。
- **[Cons/Risks]**: 利用側が `IntelliJProjectCloser` の 1 クラスだけであるのに、インターフェースと登録を追加する。実装は JDK 標準の 1 関数を呼ぶだけであり、差し替えの利点は小さい。
- **[Validation Plan]**: 実装クラスを JUnit テストで検証する。`IntelliJProjectCloser` を Fake で検証する。

### Option C: Pragmatic Balance
- **[Change Targets]**: `domain/ProjectPath.kt`（`os.name` 分岐の削除）。`infra/ProjectPathMatcher.kt`（新規、`java.nio` だけに依存する具象クラス）。`infra/IntelliJProjectCloser.kt`（スレッド前提の表明と照合の委譲）。
- **[Pros]**: 一致規則を IntelliJ Platform を起動しない JUnit テストで検証できる。`IntelliJProjectCloser` はプロジェクトの走査と終了だけを担う。依存方向は `Infra` から `Domain` のまま保たれる。`plugin.xml` の変更がない。
- **[Cons/Risks]**: 新規ファイルが 1 つ増える。`ProjectPathMatcher` は IntelliJ Platform のスレッド検査を含まないため、EDT 前提は `IntelliJProjectCloser` 側で表明する。ファイル I/O を行うクラスが `Domain` のインターフェースを実装しないため、`architecture_rules.md:23` の層定義（`Infra` は `Domain` のインターフェースを実装する）から外れる。
- **[Validation Plan]**: `ProjectPathMatcherImplTest`（JUnit、一時ディレクトリを使用）で一致規則を検証する。`IntelliJProjectCloserTest`（`BasePlatformTestCase`）でスレッド前提と終了の経路を検証する。

- **[Recommended Option]**: **Option B（Clean Architecture）**（2026-12-07 に C から変更）
- **[Reason]**: 当初は Option C を推奨した。その根拠は、`architecture_rules.md` に「`Infra` のすべてのクラスが `Domain` のインターフェースを実装すること」を強制する文言がないこと（`:27-30` の禁止事項に該当せず、`:74` は上位レイヤーへの参照が見つかった場合の修正手順であること）、および `Infra` の具象クラスで `Domain` のインターフェースを実装しない先行例があること（`infra/CloseProjectTool.kt:19`）であった。その後、ユーザー（規約の著者）から「`Domain` にインターフェースを置くことを必須としている」という指摘を受けた。`:11` と `:23` は `Infra` を「`Domain` に定義したインターフェースを実装する層」と定義しており、ファイル I/O を行うクラスを `Infra` に置きながら `Domain` のインターフェースを持たない構成は、この層定義から外れる。規約の趣旨は著者であるユーザーの指摘のとおりであり、追加コストはインターフェース 1 件と `plugin.xml` の登録 1 件であるため、Option B へ推奨を変更する。
- **[Fake の要否]**: テスト用の Fake は新設しない。`IntelliJProjectCloserTest` は実在する一時ディレクトリを使って実装を検証でき、Fake に置き換える必要がないためである。`architecture_rules.md` に `testServiceImplementation` の登録を求める規約はない。

## 6. 推奨される実装方針 (Implementation Strategy)

- **[Architecture Alignment]**: `Domain` の `ProjectPath` は I/O を行わない値オブジェクトとして保つ。`Domain` にインターフェース `ProjectPathMatcher` を定義し、`Infra` の `ProjectPathMatcherImpl` が `Files.isSameFile` の呼び出しと `IOException` の処理を実装する。`plugin.xml` へ `applicationService` として登録する。`IntelliJProjectCloser` は `close` の冒頭で `ThreadingAssertions.assertBackgroundThread()` を呼び、basePath の照合を `service<ProjectPathMatcher>()` で取得した実装へ委ねる。
- **[Logic Changes]**: `ProjectPath.equals` と `hashCode` から `os.name` による分岐を削除する。一致判定は正規化済みパスの `Files.isSameFile` とし、`IOException` は非一致として扱う。`Files.isSameFile` は `Path.equals` が真なら存在確認を行わないため、同じ表記の指定では I/O が発生しない。
- **[Validation Plan]**: `plan.md` 各 Phase の検証タスクに従う。自動検証は `CI=true ./gradlew test --tests ...`、回帰は `CI=true ./gradlew ktfmtCheck`、`test`、`check`、`verifyPlugin`。手動検証は Windows (NTFS) で行い、確認できた範囲を本レポートへ記録する。macOS での動作は未検証として扱う。

## 7. Sequential Thinking Checkpoints Summary

`sequential-thinking` の各チェックポイントで確定した要点である。

1. **Step 1 完了時**: 要求、非スコープ、制約、成功条件を再記述した。未確定事項を Step 3 で回収する前提を確認した。
2. **Step 2 開始前**: 3 視点（実装経路、レイヤーと依存方向、結合点）の探索計画を確定した。
3. **Step 3 開始前**: JDK の実装から、実体比較が `realpath` の綴り正規化に依存しないことを確認した。既存テストの 3 件が EDT 上で `close` を呼ぶ点と、CI が大小文字を区別するファイルシステムで動く点を設計の制約として特定した。設計判断が要る 6 件を棚卸しした。
4. **Step 4 開始前**: 4 つの評価軸で A / B / C を比較し、Option C を推奨とした。比較の前提として、`Files.isSameFile` が `Path.equals` で真なら I/O を行わないこと、CI が大小文字を区別するファイルシステムで動くこと、Windows でシンボリックリンクの作成に権限が必要なことを確認した。

## 8. Evidence and Alignment

- **[Source URLs]**:
  - URL: https://github.com/openjdk/jdk21u/blob/master/src/java.base/share/classes/java/nio/file/Files.java （`isSameFile` の Javadoc と実装、`:1499-1541`）
  - URL: https://github.com/openjdk/jdk21u/blob/master/src/java.base/unix/classes/sun/nio/fs/UnixFileSystemProvider.java （`isSameFile`、`:384-412`）
  - URL: https://github.com/openjdk/jdk21u/blob/master/src/java.base/unix/classes/sun/nio/fs/UnixFileAttributes.java （`isSameFile`、`:114-116`）
  - URL: https://github.com/openjdk/jdk21u/blob/master/src/java.base/windows/classes/sun/nio/fs/WindowsFileSystemProvider.java （`isSameFile`、`:433-473`）
  - URL: https://bugs.openjdk.org/browse/JDK-8295753 （APFS 上の `toRealPath` と綴りの Case に関する JDK の不具合報告）
  - URL: https://developer.apple.com/library/archive/documentation/FileManagement/Conceptual/APFS_Guide/FAQ/FAQ.html （APFS の大小文字非区別が macOS の既定である旨。Retired Document である）
  - URL: https://plugins.jetbrains.com/docs/intellij/threading-model.html （Context7 経由。EDT での長時間処理の禁止、`Application.isDispatchThread()`、`executeOnPooledThread()`）
  - URL: https://plugins.jetbrains.com/docs/intellij/coroutine-dispatchers.html （Context7 経由。`Dispatchers.IO` は I/O の区間だけ使う）
  - URL: https://plugins.jetbrains.com/docs/intellij/api-notable-list-2026.html （Context7 経由。非キャンセル可能な read action API の非推奨）
  - URL: https://github.com/JetBrains/intellij-community （GitHub API での `plugins/mcp-server` の直接取得は 404 となった。代わりに同梱の sources.jar を読んだ）
  - 一次ソース（Gradle キャッシュ内 `idea-2026.3-sources.jar`、`Z:/.gradle/caches/modules-2/files-2.1/com.jetbrains.intellij.idea/idea/2026.3/868edcc08f0abc4cfae0f6b300d8ca3d6bf79c4a/`）:
    - `com/intellij/util/concurrency/ThreadingAssertions.java:143-147` — `assertBackgroundThread()` は EDT 上で例外を投げる
    - `com/intellij/openapi/application/Application.java:295-307` — `assertIsNonDispatchThread()` は Obsolete。`ThreadingAssertions#assertBackgroundThread()` への移行を案内する
    - `com/intellij/mcpserver/util/fs.util.kt:141-171,187-204` — JetBrains 製 MCP サーバーのプロジェクト解決は `Path.startsWith` の字句比較である
    - `com/intellij/openapi/project/Project.java:55-66` — `getBasePath()` の Javadoc
- **[Research Date]**: 2026-12-06
- **[Key Findings]**:
  - JDK 21 の Unix 系 `isSameFile` は、`Path.equals` が偽のとき両パスをシンボリックリンクをたどって `stat` し、`st_ino` と `st_dev` が一致するか判定する。`realpath` が綴りを正規化するかどうかには依存しない。大小文字を区別しないボリュームでは、大小文字の異なる 2 つのパスが同じ inode を返すため `true` になる。
  - どちらかのパスが存在しない場合、`isSameFile` は `IOException` を投げる。呼び出し側で捕まえる必要がある。
  - `isSameFile` はファイルを開くかアクセスするため I/O である。`architecture_rules.md:35` により EDT では実行できない。
  - Windows 版の `isSameFile` は両ファイルを読み取り属性アクセスで開いて比較する。
  - JetBrains 製 MCP サーバーは `Path.startsWith` の字句比較でプロジェクトを解決しており、ファイルシステムの実態に基づく比較の先例はない。
  - `Application.assertIsNonDispatchThread()` は Obsolete である。現行は `ThreadingAssertions.assertBackgroundThread()` である。
- **[Local Constraint Alignment]**:
  - `conductor/code_styleguides/architecture_rules.md` との整合: `Domain` の `ProjectPath` は I/O を行わず、`Files.isSameFile` の呼び出しは `Infra` の `ProjectPathMatcherImpl` に置く。この実装は `Domain` のインターフェース `ProjectPathMatcher` を実装するため、`architecture_rules.md:11,23` の層定義に合う。`architecture_rules.md:49-56` のパッケージ表にある既存の `domain` と `infra` に収まるため、表の更新は不要である。`architecture_rules.md:35` の EDT の制約には、`close` 冒頭の `ThreadingAssertions.assertBackgroundThread()` で対応する。
  - `conductor/tech-stack.md` との整合: 依存の追加はない。
- **[Potential Regressions]**:
  - `ProjectPath.equals` の意味を変えた場合、既存テスト `ProjectPathTest.kt:22-43` の期待が変わる。Windows で大小文字の異なる指定をしたときに I/O が発生する。
  - `close` の呼び出し前提を変えた場合、`IntelliJProjectCloserTest.kt:68,83,110` の 3 件をバックグラウンドスレッドからの呼び出しへ書き換える必要がある。
  - Q1 の決定による挙動変化: Windows で大小文字の異なるパスの指定は、変更前は文字列比較だけで一致した。変更後はディレクトリが実際に存在する場合だけ一致する。プロジェクトを開いたままディレクトリを削除した状態で大小文字の異なるパスを指定すると `ProjectNotFound` になる。
  - Q4 の決定による挙動変化: シンボリックリンクを経由したパスが、リンク先のプロジェクトと同一とみなされる。
- **[Residual Risks / Unknowns]**:
  - **macOS での動作は未検証である。** ユーザーの決定により Windows (NTFS) による代理検証を行う。Windows で確認できるのは、NTFS が大小文字を区別しない環境で大小文字の異なるパスが同じ実体として解決される挙動である。APFS 上での `Files.isSameFile` の動作と、macOS の IntelliJ IDEA での実際の終了は確認できない。macOS で問題がないとは断定できず、macOS の実機で検証する必要がある。
  - macOS 実機での `Files.isSameFile` の動作は未検証である。JDK の実装から見込みは立っているが、Issue が実機検証を求めているため実機での確認が必須である。
  - 参照した JDK ソースは `jdk21u` の `master` である。IDE がバンドルする JBR と同一の実装であるかは実装時に確認する。
  - `ThreadingAssertions.assertBackgroundThread()` がテスト環境で実際に例外を投げるかは未確認である。`EDT.isDisableEdtChecks()` が真の場合は投げない。実装時の red で確認する。
  - ネットワークドライブや切断されたドライブ上のプロジェクトでは `stat` が遅延する可能性がある。EDT 外で実行することで UI への影響は回避できるが、ツール応答が遅れる。

## 9. Phase 4 の検証記録（2026-12-08 追記）

- **ユーザーの判断**: Windows (NTFS) による代理検証について、ユーザーが「検証終了でよい」と明示した。これをもって Phase 4 の検証を完了とする。
- **手順の提示と承認**: `plan.md` の Phase 4 に定める 9 ステップを 2026-12-07 に HQ へ提示し、ユーザーの承認を得た。
- **個別項目の成否**: 9 ステップのそれぞれについて、成功・失敗の結果は HQ へ伝わっていない。したがって本節では個別項目の成否を記録しない。推測で埋めない。
- **自動検証の実績**: Phase 1 から Phase 3 の TDD において、`ProjectPathTest`、`ProjectPathMatcherImplTest`、`IntelliJProjectCloserTest` をはじめとする全テストが通過した。各 Phase で `CI=true ./gradlew check` と `CI=true ./gradlew verifyPlugin` が成功し、Plugin Verifier は Compatible であった。
- **Q1 の選択による影響**: Windows で大小文字の異なるパスを指定した場合、変更前は文字列比較だけで一致していたが、変更後はディレクトリが実際に存在する場合だけ一致する。プロジェクトを開いたままディレクトリを削除した状態で大小文字の異なるパスを指定すると `ProjectNotFound` になる。
- **macOS (APFS) の扱い**: 未検証である。問題がないとは断定しない。APFS 上での `Files.isSameFile` の動作、大小文字の異なるパスによる終了、大小文字違いの別ディレクトリが終了しないことについては、macOS の実機を利用できるようになった時点で検証が必要である。
- **別件の MCP 接続事象**: ACP 接続時にツール一覧が空になる事象が観測されたが、ユーザーの判断によりいったん保留とする。CLI 系で動作すれば十分とし、本トラックでは追加のデバッグと修正を行わない。本節はその決定の記録であり、パス等価判定の検証結果ではない。
