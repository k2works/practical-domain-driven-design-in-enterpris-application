---
type: Plan
title: "Bolt 80 計画 - W12 の締め"
description: "W12 の Bolt 80（技術、SP 0）の計画。週全体のレビュー、品質ゲート、SonarQube、デモ動画 4 本、受入条件と完了条件の照合、完了報告書（ふりかえりを含む）。判定、動画、レビューの直しの扱い、GitHub と push の範囲の、承認が要る判断を含む。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-02T23:35:09Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-02T09:33:30Z }
  - { by: human:kakimomokuri, at: 2026-12-02T23:35:09Z }
---

# Bolt 80 計画 - W12 の締め

[W12 計画](iteration_plan-W12.md)の Bolt 80（技術、SP 0）。W12 の Bolt（73〜79、60、81）を締めます。前例は [Bolt 69 計画](bolt_69_plan.md)（W11 の締め）です。週全体のレビュー、全部の品質ゲート、SonarQube、デモ動画、完了条件の照合、完了報告書（ふりかえりを含む）を行います。

**状態**: **承認済み（2026-12-02、human:kakimomokuri。「推奨のまま承認してコミット」）。** CP-80-1〜CP-80-6 は推奨のとおりです。実行は終わり、[W12 完了報告書](iteration_report-W12.md)は承認済みです（2026-12-03、human:kakimomokuri。「議題 2〜6 も推奨のまま承認してコミット」）。

## 調べて分かったこと（2026-12-02。計画、各 Bolt の計画と結果、git、手元の環境を確かめた）

| # | 事実 | 影響 |
| :--- | :--- | :--- |
| F-1 | W12 の Bolt は 73・74・74-1・75・76（US-13）、77・78・79（US-15）、60、81 が終わり、報告の承認とコミットも済んだ。残りは 80 だけ | 実績は US-13 の 5 SP と US-15 の 5 SP で、計画の 10 SP のとおり（AC2 は CP-2 で後の段階に送った。US-15 の受入条件は AC1・AC3・AC4 を満たした） |
| F-2 | 週の開始からの差は、コミットが 82 件。`src/main` と `src/test` の差は、この Bolt の最初に数える | 週全体のレビューの対象 |
| F-3 | SonarQube は Bolt 76 の後に 1 回流し、1 回目は FAILED（テストのコードの Code Smell 10 件）、直して 2 回目は PASS だった。その後の Bolt 77・78・79・60・81 は流していない（各計画に「W12 の締めで流す」と書いた） | 締めで流す（PROJECT.md の決まり 2） |
| F-4 | デモ動画のシナリオを足したが、動画ファイルは撮っていない: `@demo-bolt-77/record-outage`、`@demo-bolt-78/reconcile-recovery`、`@demo-bolt-79/complete-reconciliation`、`@demo-bolt-60/scan-pending`。Bolt 73〜76 の動画（`docs/assets/demo/bolt-74-1`・`bolt-75`・`bolt-76` ほか）は撮ってある | 撮る。`demoVideo` を流した後は、既存の動画を `git checkout -- docs/assets/demo` で戻す（デモの動画は既存を消してから撮る） |
| F-5 | 未 push のコミットが 9 件ある（Bolt 77〜79・60・81 と、それぞれの計画）。push の CI の結果（`check`・`ui`・`deploy-demo`）は、push するまで分からない | PROJECT.md の決まり 3 のとおり、CI の確認は push の後。push は人の指示だけ |
| F-6 | W11 のふりかえりの Try 1〜3 は、`.claude/skills/closing-iteration/PROJECT.md` に入っている。W12 の各 Bolt の計画には、決まり 1（古い記述の検索）を入れた | 完了条件で、W12 の Bolt が決まり 1〜3 を守ったかを照らす |
| F-7 | 実環境で確かめていないものがある: GuardDuty（Bolt 60。東京リージョンでの提供・料金・検査時間・タグの値・IAM）、配備前の重複の確認の SQL（Bolt 81）。業務の確認が要る判断が D-177〜D-186 にある | 完了報告書の「人が確かめること」に集める |
| F-8 | 週全体のレビューの記録（W12）はまだない。直近は [W11 週全体レビュー](../../review/cargo-tracker/w11_review_20261130.md)。W11 で持ち越した M-14・M-16・M-17 などがある | この Bolt で作る。持ち越しの追跡も行う |

## 確認ポイント（承認が要る判断）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-80-1 | 【進め方】W12 の判定 | **完了**にします。計画 10 SP（US-13 の 5、US-15 の 5）に対して実績 10 SP です。US-15 AC2 は W12 計画の CP-2 で外部 API と接続する段階へ送ったもので、未達ではありません。完了の判定は、完了報告書で受入条件の照合の表を示して、人が承認します。Bolt 60 の実環境の確認は完了の条件に入れず、「人が確かめること」に書きます | 一部完了にする: 実環境が未確認の Bolt 60 を満たしていないとみなす案。Bolt 60 は SP 0 の技術 Bolt で、W12 の完了条件（ストーリーの受入条件）に入っていないので推奨しない |
| CP-80-2 | 【デモ動画】撮る範囲 | 動画 4 本（`@demo-bolt-77/record-outage`、`@demo-bolt-78/reconcile-recovery`、`@demo-bolt-79/complete-reconciliation`、`@demo-bolt-60/scan-pending`）を `demoVideo` で撮り、`docs/assets/demo` に置く。撮れなかった動画は完了報告書に書いて持ち越す。`demoVideo` が既存の動画を巻き込んで変えたときは、W12 の 4 本以外を `git checkout` で戻す | 動画を撮らない: シナリオだけが残り、デモで見せるものがない。全部の動画を撮り直す: 本数が多く、この Bolt の見積りを超える |
| CP-80-3 | 【レビュー】週全体のレビューと指摘の扱い | `developing-review` の 5 つの視点（サブエージェント 5 つ）で、**Bolt をまたぐ観点**（訂正の二者確認の一貫性、復旧照合と手動情報の流れ、移行 6 本前後と戻せなくなる点、認可、文言と画面の整合、監査の記録の範囲、S3・Terraform の安全側の倒し方）を見る。指摘は「この Bolt で直した・止まって諮る・持ち越す」に分ける。**振る舞い・認可・スキーマ・外部連携を変える直しは、止まって人に諮る**（直すなら別の Bolt） | 全部をこの Bolt で直す: 範囲が決まらず、承認ゲートを飛ばしかねない。レビューを省く: 週全体の前例（W6・W9・W10・W11）に反する |
| CP-80-4 | 【品質】SonarQube が FAIL のとき | 合格の基準は Quality Gate の PASS（Bug 0、脆弱性 0）にします。テストの追加と、振る舞いを変えない指摘の直しは、この Bolt で行います。振る舞いや認可を変える直しは、CP-80-3 と同じく止まって諮ります。直しが半日（240 分）を超えるときは、Bolt を分けます（80-1）。SonarQube が使えないときは、理由を書いて人に諮る | FAIL のまま締める: W11・W12 の途中で PASS を保った前例に反する |
| CP-80-5 | 【文書】ふりかえりの置き場所 | W9〜W11 と同じく、**完了報告書 `iteration_report-W12.md` の中の KPT** にします。別のふりかえりの文書は作りません。Try は PROJECT.md の決まりに足すかを、報告の承認で諮ります（足すなら承認の後） | `retrospective-W12.md` を分ける案は、この案件の前例にない |
| CP-80-6 | 【外部の操作】GitHub と push | この計画の承認には、**push と GitHub への書き込みを含めません。** 報告の承認の後、人が push を指示してから、書く内容をもう一度示して確かめます。push の後に、push の実行（`check`・`ui`・`deploy-demo`）をジョブ単位で読んで報告します（PROJECT.md の決まり 3）。`deploy-demo` が Heroku の利用超過で失敗したときは、リセットを待ちます（調査の Bolt は立てない） | push まで締めに含める: 人の指示なしに外へ書くことになるので、しない |

## 計画（承認の後に実行）

作る新しいファイルは、週全体レビュー（`docs/review/cargo-tracker/w12_review_<日付>.md`）と完了報告書（`iteration_report-W12.md`）の 2 つです。

- [x] (1) 週全体の開発レビュー（CP-80-3）。報告を保存し、指摘を「この Bolt で直した・止まって諮る・持ち越す」に分ける。あわせて、W11 の持ち越し（M-14・M-16・M-17、#53・#54、#29）の今の扱いを照らす
- [x] (2) デモ動画 4 本を撮る（CP-80-2）。`demoVideo` の前後で `docs/assets/demo` の差を確かめ、W12 の 4 本以外が変わっていたら戻す
- [x] (3) 品質ゲート。develop の最新で `spotlessApply check documentationTest uiTest` と `manual:build` を流し直す。レビューの直しがあれば、直した後に流す。`checkstyleTest` も流す
- [x] (4) SonarQube（`npx gulp sonar-local:check`。CP-80-4）。指標を記録する
- [x] (5) W12 の完了条件の照合。受入条件の照合の表の US-13・US-15 の行、`@ui` と axe-core、マニュアルと動画の食い違い、古い記述の検索（PROJECT.md の決まり 1）、認可・スキーマの決定の記録
- [x] (6) 持ち越しと期限の確認。未確認のもの（GuardDuty、重複の確認の SQL）、業務の確認（D-177〜D-186）、OP-05（期限 2026-12-04）、W13（US-08、8 SP）の稼働
- [x] (7) 完了報告書（指標、Bolt の結果、見積りと実績、KPT、持ち越し、人に諮る議題）と、`release_plan.md` の週の実績・バーンダウン、索引、`mkdocs.yml`、OKF の適用と検査

予定の区切り（見積りの 160 分は W12 計画のまま。実測の根拠はありません）: (1) の指摘で止まる場合は、そこで中間の報告をします。品質ゲートは 1 回 約 33〜39 分かかります。動画の撮影は 1 本あたり約 1 分のシナリオを `demoVideo` が流します。

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 週の後半の Bolt（77〜79、60、81）で流していない SonarQube に、指摘がまとまって出る | CP-80-4 の線で分ける。直しが半日を超えるときは Bolt を分ける |
| R-2 | `demoVideo` が既存の動画を巻き込んで変える | `docs/assets/demo` の差を確かめて戻す（F-4） |
| R-3 | W12 の移行（`outage`・`manual_entry`・`recovery_reconciliation`・申請の索引など）の後は、前の版のアプリに戻せないことがある | 週全体レビューで確かめ、完了報告書の運用の注意に書く |
| R-4 | push の CI が、`deploy-demo` の失敗（Heroku の利用超過）で赤く見える | PROJECT.md のとおり、ジョブ単位で読む。リセットを待つ |

## 完了条件（DoD）

- [x] 週全体レビューの記録があり、高の指摘は直したか、扱いを人が決めた
- [x] develop の最新で `check`・`documentationTest`・`uiTest`・`manual:build` が成功する
- [x] SonarQube の Quality Gate が PASS
- [x] デモ動画 4 本を撮った（撮れなかったものは理由を書いた）
- [x] W12 の完了条件を照合し、満たしていないものを完了報告書に書いた。PROJECT.md の決まり 1〜3 を守ったかを書いた
- [x] 完了報告書、`release_plan.md`、索引、`mkdocs.yml` が実績と合っている。OKF の検査が ERROR 0

CI の確認、GitHub の更新、push、`verify` は、人の指示と承認の後に行います。

## 結果（2026-12-03。報告は承認済み）

| 観点 | 結果 |
| :--- | :--- |
| 週全体レビュー | [W12 週全体レビュー](../../review/cargo-tracker/w12_review_20261202.md)。止まって諮る 11 件（H-1〜H-11）、この Bolt で直した 5 件（D-1〜D-5）、持ち越し 9 件（C-1〜C-9）。H-1（本番の既定のプロファイルで起動時の守りが効かない）は安全の問題。人が、H-1・H-2・H-8 を W13 の最初の Bolt に持ち越して W12 を締めると決めた（2026-12-03）。[Bolt 82 計画](bolt_82_plan.md)は W13 の下書きとして残す |
| 品質ゲート | `spotlessApply check documentationTest uiTest` が成功（`test` 7,308 件、`uiTest` 279 シナリオ、`documentationTest` 13 件。失敗 0）。`manual:build` 成功。`spotlessApply` は最後の直しの後に 1 度失敗して（整形ツールが `Unavailable(_, var status)` の `_` を扱えない）、書き方を戻して成功 |
| SonarQube | 1 回目は FAILED（新しいコードの 34 件）。振る舞いを変えずに直し、3 回目で PASS（Bug 0、脆弱性 0、Code Smell 0、ホットスポット 0、カバレッジ 95.4%、重複 0.2%）。抑止は 1 件（`NOSONAR S7475`、理由を書いた） |
| デモ動画 | 4 本（`bolt-60/scan-pending`、`bolt-77/record-outage`、`bolt-78/reconcile-recovery`、`bolt-79/complete-reconciliation`）を撮った。`demoVideo` が既存の動画を消したぶんは、`git checkout` で戻した |
| 完了条件の照合 | [W12 完了報告書](iteration_report-W12.md)のとおり。US-13・US-15 の受入条件はそろい、古い記述の検索は W12 の機能で見つからなかった |
| 完了報告書 | [iteration_report-W12.md](iteration_report-W12.md)（承認済み）。`release_plan.md`・索引・`mkdocs.yml` を実績に合わせた |

CI の確認、GitHub の更新、push、`verify` は、人の指示と承認の後に行います（CP-80-6）。

## 検証の結果（2026-12-02。承認の前に実施）

| 観点 | 結果 |
| :--- | :--- |
| `validating-iteration-plan` | 技術の Bolt なので事実の確認で代える（上の「調べて分かったこと」）。W12 計画の Bolt 80 の内容（週全体のレビュー、品質ゲート、SonarQube、マニュアルの確認、完了報告書）が、この計画のステップに入っている。動画（F-4）は、各 Bolt が「締めで撮る」とした分を足した |
| 軸 A（開発戦略） | 週の締めは局面のアプローチを変えない。コードの直しが出るときは TDD で行う |
| 軸 B（設計トピック） | この計画は集約、表、画面の遷移を変えない。図は省く |
| 軸 C（過去計画） | W6・W9・W10・W11 の締めと同じ形（週全体レビュー、ゲートの流し直し、週の完了報告書のファイル）。ふりかえりの置き場所は前例（CP-80-5） |

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-02 | 初版（draft。検証の結果を反映） | anthropic/claude-sonnet-5-5 |
| 2026-12-03 | 実行を終え、結果を書いた（報告は承認待ち） | anthropic/claude-sonnet-5-5 |
