# 仕様: パス等価判定をファイルシステム実態に基づく方式へ変更

## 概要

`close_project` ツールが対象プロジェクトを特定するときのパス等価判定を、`os.name` による文字列比較からファイルシステムの実態に基づく比較へ変更する。macOS の既定ファイルシステムである APFS は大小文字を区別しない。現在の判定は Windows だけ大小文字を許容するため、macOS で `/Users/a/Projects/Foo` を指定しても basePath `/Users/a/projects/foo` と一致せず、対象プロジェクトが `ProjectNotFound` になる。

変更後は、要求パスと起動中プロジェクトの basePath が同じディレクトリの実体を指すかどうかで判定する。実体の比較には JDK 標準の `java.nio.file.Files.isSameFile` を使う。この比較は I/O を伴うため、UI スレッド（EDT）では実行しない。

対象 Issue: #38「refactor: パス等価判定をファイルシステム実態に基づく方式へ変更」

本仕様の一致判定は、トラック `project-close_20261204` の `spec.md` の FR-2「一致判定はパスの正規化に基づく」を置き換える。 FR-1、FR-3 から FR-8、終了処理、応答形式は同トラックの仕様に従う。

## 機能要件

- FR-1: `ProjectPath` の等価判定は、正規化済みパスの文字列による厳密な比較とする。大小文字の違いを等価としない。`os.name` を参照しない。`hashCode` は `equals` と同じ意味で一貫させる。
- FR-2: `close_project` の対象解決では、要求されたパスと起動中プロジェクトの basePath が同じファイルシステム上の実体を指すとき、そのプロジェクトを一致とみなす。実体の比較には `Files.isSameFile` を用いる。
- FR-3: 一致判定は次の表記の差を吸収する。末尾のスラッシュ、`.` や `..` などの相対表記、OS 固有の区切り文字、シンボリックリンクを経由した表記、ファイルシステムが大小文字を区別しない場合の大小文字の違い。
- FR-4: ファイルシステムが大小文字を区別する場合、大小文字の異なるパスは一致しない。別のディレクトリを誤って終了しないためである。
- FR-5: `Files.isSameFile` が `IOException` を投げた場合（要求パスが存在しない、basePath のディレクトリが存在しない、アクセスが拒否された場合など）は、一致しないものとして扱う。結果は `ProjectNotFound` であり、応答には現在開いているプロジェクトのパス一覧を含める。応答形式は変更しない。
- FR-6: プロジェクトの解決と終了を行う `close` は、バックグラウンドスレッドからの呼び出しを前提とする。メソッドの冒頭で `ThreadingAssertions.assertBackgroundThread()` を呼び、EDT から呼び出された場合は例外で失敗させる。MCP ツールのハンドラーはバックグラウンドスレッドで動くため、`close_project` の通常の呼び出し経路は影響を受けない。

## 非機能要件

- ファイル I/O を EDT 上で実行しない（`conductor/code_styleguides/architecture_rules.md:35`）。
- 依存方向 `UI -> App -> Domain <- Infra` を遵守する。`ProjectPath` は `Domain` に置いたまま IntelliJ Platform とファイル I/O に依存しない。`Files.isSameFile` を呼ぶコードは `Infra` に置く。一致判定のインターフェースは `Domain` に定義し、`Infra` の実装クラスがそれを実装する（`architecture_rules.md:11,23`）。
- 新しい依存ライブラリを追加しない。`java.nio.file.Files` と IntelliJ Platform に元から含まれる `ThreadingAssertions` のみを使う。
- 正規化済みパスの文字列が一致する場合は I/O を行わずに一致とする。`Files.isSameFile` はこの場合も存在確認を行わない。
- コードは ktfmt `kotlinlang-style` に従う。
- 自動テストは実行環境のファイルシステムが大小文字を区別するかどうかに依存してはならない。GitHub Actions は `ubuntu-latest` で動き、そのファイルシステムは大小文字を区別する。大小文字の違いに関するテストは、一時ディレクトリを使って実行環境の動作を実測し、期待値を切り替える。

## 受け入れ基準

- 正規化済みの文字列が一致するパスは、すべての OS で等価と判定される。末尾スラッシュの差も等価である。
- 大小文字の異なるパスは、ファイルシステムが大小文字を区別しない環境では同じプロジェクトとして解決され、区別する環境では `ProjectNotFound` になる。
- 大小文字の異なるパスは、`ProjectPath` 同士の等価比較では等価と判定されない。
- シンボリックリンクを経由したパスは、リンク先が開いているプロジェクトのディレクトリと同じ実体であれば、そのプロジェクトとして解決される。シンボリックリンクを作成できない環境では、この検証をスキップしてよい。
- 存在しないパスを指定した場合は `ProjectNotFound` になり、応答に開いているプロジェクトのパス一覧が含まれる。
- EDT から `close` を呼び出すと例外が発生し、ファイル I/O とプロジェクトの終了は行われない。
- バックグラウンドスレッドから `close` を呼び出した場合の終了、`ProjectNotFound`、拒否 (`Rejected`) の各結果は、変更前と同じである。
- `CI=true ./gradlew ktfmtCheck`、`CI=true ./gradlew test`、`CI=true ./gradlew check`、`CI=true ./gradlew verifyPlugin` が成功する。
- Windows (NTFS) で、大小文字の異なるパスを指定して対象プロジェクトが終了することを手動で確認する。確認できた範囲と確認できなかった範囲を `evidence_report.md` に記録する。

## スコープ外

- `close_project` 以外のツールの追加や変更。
- プロジェクトの終了処理そのもの（`ProjectManager.closeAndDispose`、保存、拒否の扱い）。
- `close_project` の応答形式とツール説明文の変更。
- MCP サーバーのライフサイクル管理。
- README と `plugin.xml` の説明文の更新。
- macOS 実機での動作検証。今回のトラックでは Windows (NTFS) による代理検証を行い、macOS での動作は「未検証」として `evidence_report.md` に記録する。macOS の実機を使えるようになった時点で検証が必要である。

## 既知の挙動変化

- Windows で大小文字の異なるパスを指定した場合、変更前は文字列の比較だけで一致していた。変更後はディレクトリが実際に存在する場合だけ一致する。プロジェクトを開いたままディレクトリを削除した状態で大小文字の異なるパスを指定すると、`ProjectNotFound` になる。正規化済みの文字列が一致する表記で指定すれば、変更前と同じく一致する。
- シンボリックリンクを経由したパスが、リンク先のプロジェクトと同一とみなされるようになる。
- `ProjectPath` のコンストラクタ引数 `isCaseInsensitive` を削除する。
