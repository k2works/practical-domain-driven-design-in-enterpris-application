# cargo-tracker — 開発

cargo-tracker プロジェクトの開発ドキュメントです。

## ドキュメント一覧

### リリース計画

| ドキュメント | 概要 | 状況 |
| :--- | :--- | :--- |
| [リリース計画](release_plan.md) | MVP を 3 段階（最初の縦の流れ・パイロット準備完了・本格展開前）で届ける計画。Bolt と週次の見直し、SP、パイロット開始の条件、引継ぎ ID の台帳 | 承認済み |
| [開発戦略](development_strategy.md) | W1〜W14 を序盤・中盤・終盤に分けた TDD のアプローチ、週ごとのデモ項目、Living Documentation | 承認済み |

### 生成ドキュメント

コードと DB スキーマから生成します（`npx gulp docs:generate`）。公開サイトのビルド（`npm run docs:build`）でも毎回生成します。

| ドキュメント | 概要 | 生成元 |
| :--- | :--- | :--- |
| [ER 図（SchemaSpy）](../../assets/schemaspy-output/cargo-tracker/index.html){:target="_blank"} | identity・quotation・platform のスキーマの ER 図と表定義 | Flyway のマイグレーション |
| [JIG](../../assets/jig-output/cargo-tracker/index.html){:target="_blank"} | 用語集、パッケージ関連、業務ルール一覧 | `./gradlew jigReports` |
| [ユーザーマニュアル（HTML）](../../assets/manual-output/cargo-tracker/index.html){:target="_blank"} | 業務担当者向けの画面の操作の手引き（`docs/manual` の Markdown を変換） | `npx gulp manual:build`（画面のキャプチャは `./gradlew manualScreenshots`） |

### Bolt 計画

Bolt がイテレーションに当たります。ふりかえりは各 Bolt の終了報告に含めます。

| Bolt | 計画 | 終了報告 | 週 | 状態 |
| :--- | :--- | :--- | :--- | :--- |
| 1 | [ウォーキングスケルトン](bolt_01_plan.md) | [終了報告](bolt_01_report.md) | W1 | 完了 |
| 2 | [CI と品質の安全網](bolt_02_plan.md) | [終了報告](bolt_02_report.md) | W1 | 完了 |
| 3 | [E2E の基盤と生きたドキュメント](bolt_03_plan.md) | [終了報告](bolt_03_report.md) | W1 | 完了 |
| 4 | [業務番号と必須条件の検証（US-01）](bolt_04_plan.md) | [終了報告](bolt_04_report.md) | W1 | 完了 |
| 5 | [輸送条件の審査と差戻し（US-02）](bolt_05_plan.md) | [終了報告](bolt_05_report.md) | W1 | 完了 |
| 6 | [荷主の再提出の画面（US-02）](bolt_06_plan.md) | [終了報告](bolt_06_report.md) | W1 | 完了 |
| 7 | [見積依頼の必要書類（US-01 AC2）](bolt_07_plan.md) | [終了報告](bolt_07_report.md) | W1 | 完了 |
| 8 | [UI の骨格と見積依頼の段階入力のプロトタイプ（#36）](bolt_08_plan.md) | [終了報告](bolt_08_report.md) | W1 | 完了 |
| 9 | [Bolt 6〜8 レビューの返済（書類の差し替えと改善提案）](bolt_09_plan.md) | [終了報告](bolt_09_report.md) | W2 | 完了 |
| 10 | [根拠付き見積りの提示（US-03 AC1〜AC3）](bolt_10_plan.md) | [終了報告](bolt_10_report.md) | W2 | 完了 |
| 11 | [見積りの失効と置換（US-03 AC4・AC5）](bolt_11_plan.md) | [終了報告](bolt_11_report.md) | W2 | 完了 |
| 12 | [詳細経路設計へ進む回答（US-24 AC1）](bolt_12_plan.md) | [終了報告](bolt_12_report.md) | W2 | 完了 |
| 13 | [TOTP と Spring Security 7 の多要素認証のスパイク（TS-01）](bolt_13_plan.md) | [終了報告](bolt_13_report.md) | W2 | 完了 |
| 14 | [password によるログインと session（US-18 の一部）](bolt_14_plan.md) | [終了報告](bolt_14_report.md) | W2 | 完了 |
| 15 | [dev プロファイルによる Heroku のデモ環境（技術タスク）](bolt_15_plan.md) | [終了報告](bolt_15_report.md) | W3 | 完了 |
| 16 | [デモ環境への CI からの配備（技術タスク）](bolt_16_plan.md) | [終了報告](bolt_16_report.md) | W3 | 完了 |
| 17 | [経路候補の算出と比較（US-06 AC1〜AC3）](bolt_17_plan.md) | [終了報告](bolt_17_report.md)（[動画](../../assets/demo/bolt-17/compare-route-candidates.webm)） | W3 | 完了 |
| 18 | [デモ環境のサンプルの業務データ（技術タスク）](bolt_18_plan.md) | — | W3 | 完了 |
| 19 | [判断根拠を記録して経路を確定する（US-07 AC1・AC2）](bolt_19_plan.md) | [終了報告](bolt_19_report.md)（[動画](../../assets/demo/bolt-19/confirm-route.webm){:target="_blank"}） | W3 | 完了 |
| 20 | [確定した経路の割当てと荷主の承認（US-24 AC4・AC5）](bolt_20_plan.md) | [終了報告](bolt_20_report.md)（[動画](../../assets/demo/bolt-20/approve-quotation-and-route.webm){:target="_blank"}） | W3 | 完了 |
| 21 | [KPI-01 の提示時刻とリードタイム（US-21 AC1）](bolt_21_plan.md) | [終了報告](bolt_21_report.md)（[動画](../../assets/demo/bolt-21/kpi-01-lead-time.webm){:target="_blank"}） | W3 | 完了 |
| 22 | [日時表示・期間表示を platform の Web の部品に集める（#41）](bolt_22_plan.md) | [終了報告](bolt_22_report.md) | W4 | 完了 |
| 23 | [本予約の確定と失効（US-04 AC1・AC2）](bolt_23_plan.md) | [終了報告](bolt_23_report.md) | W4 | 完了 |
| 23b | [本予約の確定の画面（US-04 AC1・AC2）](bolt_23b_plan.md) | [終了報告](bolt_23b_report.md)（[動画](../../assets/demo/bolt-23b/confirm-booking.webm){:target="_blank"}） | W4 | 完了 |
| 24 | [本予約の確定の再送と重複確定の防止（US-04 AC4）](bolt_24_plan.md) | [終了報告](bolt_24_report.md)（[動画](../../assets/demo/bolt-24/resend-booking.webm){:target="_blank"}） | W4 | 完了 |
| 25 | [追跡の開始と予約サガの成功の経路（US-04、#10）](bolt_25_plan.md) | [終了報告](bolt_25_report.md)（[動画](../../assets/demo/bolt-25/start-tracking.webm){:target="_blank"}） | W4 | 完了 |
| 25b | [S-10 予約一覧の最小の表示（S-24 へ戻る入口）](bolt_25b_plan.md) | [終了報告](bolt_25b_report.md)（[動画](../../assets/demo/bolt-25b/booking-list.webm){:target="_blank"}） | W4 | 完了 |
| 26 | [追跡管理者の入口（S-11 追跡一覧・S-12 追跡の詳細の最小の表示）](bolt_26_plan.md) | [終了報告](bolt_26_report.md)（[動画](../../assets/demo/bolt-26/tracking-records.webm){:target="_blank"}） | W4 | 完了 |
| 26b | [主要実績の登録の業務のルールと永続化（US-12 AC1・AC2）](bolt_26b_plan.md) | [終了報告](bolt_26b_report.md) | W4 | 完了 |
| 26c | [主要実績の登録の画面（US-12 AC1・AC2。S-13 の登録と S-12 の主要実績の一覧）](bolt_26c_plan.md) | [終了報告](bolt_26c_report.md)（[動画](../../assets/demo/bolt-26c/register-milestone.webm){:target="_blank"}） | W4 | 完了 |
| 27 | [荷主の追跡の照会（US-09 AC1。C-10 追跡の照会）](bolt_27_plan.md) | [終了報告](bolt_27_report.md)（[動画](../../assets/demo/bolt-27/query-tracking.webm){:target="_blank"}） | W4 | 完了 |
| 27b | [C-06 予約一覧の最小の表示（荷主）](bolt_27b_plan.md) | [終了報告](bolt_27b_report.md)（[動画](../../assets/demo/bolt-27b/customer-booking-list.webm){:target="_blank"}） | W4 | 完了 |
| 28 | [主成功の流れの `@ui` シナリオと Release 0.1 のデモ](bolt_28_plan.md) | [終了報告](bolt_28_report.md)（[動画](../../assets/demo/bolt-28/main-flow.webm){:target="_blank"}） | W4 | 完了 |
| 29 | [画面の層のステップ定義のキー操作の部品を 1 か所に集める（#45）](bolt_29_plan.md) | [終了報告](bolt_29_report.md) | W5 | 完了 |
| 29b | [マニュアルで見つけた画面の文言と表示の課題（#46 の前半）](bolt_29b_plan.md) | [終了報告](bolt_29b_report.md) | W5 | 完了 |
| 29c | [本予約の確定と経路候補の比較の画面の語（#46 の後半）](bolt_29c_plan.md) | [終了報告](bolt_29c_report.md) | W5 | 完了 |
| 30 | [ADR-011 の採用と、TOTP の資格・回復コード・ログインの失敗の表とドメイン](bolt_30_plan.md) | [終了報告](bolt_30_report.md) | W5 | 完了 |
| 31 | [TOTP の秘密の暗号化と 2 段階のログイン（A-02）](bolt_31_plan.md) | [終了報告](bolt_31_report.md)（[動画](../../assets/demo/bolt-31/two-step-login.webm){:target="_blank"}） | W5 | 完了 |
| 31b | [暗号文の AAD と初回の TOTP の登録（A-07）・回復コードの発行](bolt_31b_plan.md) | [終了報告](bolt_31b_report.md)（[動画](../../assets/demo/bolt-31b/enroll.webm){:target="_blank"}） | W5 | 完了 |
| 31c | [回復コードによるログインと password の段の主体の型](bolt_31c_plan.md) | [終了報告](bolt_31c_report.md)（[動画](../../assets/demo/bolt-31c/recovery.webm){:target="_blank"}） | W5 | 完了 |
| 31d | [認証の部品の守りの直し（照合の 3 値、暗号のパッケージ、特性テスト、スパイクの削除）](bolt_31d_plan.md) | [終了報告](bolt_31d_report.md) | W5 | 完了 |
| 32 | [ログインのロック（US-18 AC3）](bolt_32_plan.md) | [終了報告](bolt_32_report.md)（[動画](../../assets/demo/bolt-32/lock.webm){:target="_blank"}） | W5 | 完了 |
| 32c | [request ごとの利用者の確かめ（US-18 AC6）](bolt_32c_plan.md) | [終了報告](bolt_32c_report.md)（[動画](../../assets/demo/bolt-32c/revoked.webm){:target="_blank"}） | W5 | 完了 |
| 32d | [認証の部品の低の指摘とテストの整理](bolt_32d_plan.md) | [終了報告](bolt_32d_report.md) | W5 | 完了 |
| 32b | [session の失効の警告と延長（ACC-06）](bolt_32b_plan.md) | [終了報告](bolt_32b_report.md)（[動画](../../assets/demo/bolt-32b/extend.webm){:target="_blank"}） | W5 | 完了 |
| 32e | [失効の後に開いていた画面へ戻す（ACC-06）](bolt_32e_plan.md) | [終了報告](bolt_32e_report.md)（[動画](../../assets/demo/bolt-32e/return.webm){:target="_blank"}） | W5 | 完了 |
| 32f | [失効の時の入力の保持（ACC-06）](bolt_32f_plan.md) | [終了報告](bolt_32f_report.md)（[動画](../../assets/demo/bolt-32f/restore.webm){:target="_blank"}） | W5 | 完了 |
| 33 | [通知モジュールの新設と password の再設定の依頼（US-18 AC8 の前半）](bolt_33_plan.md) | [終了報告](bolt_33_report.md) | W5 | 完了 |
| 33a | [password の再設定（A-06。US-18 AC8 の後半）](bolt_33a_plan.md) | [終了報告](bolt_33a_report.md) | W5 | 完了 |
| 33b | [回復コードによる TOTP の再登録（US-18 AC9）と #13 のクローズ](bolt_33b_plan.md) | [終了報告](bolt_33b_report.md) | W5 | 完了 |
| 33c | [session の属性の名前と期間の置き場所の整理（振る舞いの変わらない直し）](bolt_33c_plan.md) | [終了報告](bolt_33c_report.md) | W5 | 完了 |
| 33d | [TOTP と回復コードの部品の整理（振る舞いの変わらない直し）](bolt_33d_plan.md) | [終了報告](bolt_33d_report.md) | W5 | 完了 |
| 33e | [認証の入口と session の型と期限の整理（振る舞いの変わらない直し）](bolt_33e_plan.md) | [終了報告](bolt_33e_report.md) | W5 | 完了 |
| 33f | [期間の表示と回復コードの型と session の URL の整理（振る舞いの変わらない直し）](bolt_33f_plan.md) | [終了報告](bolt_33f_report.md) | W5 | 完了 |
| 34 | [固定役割の付与と取消しと職務分離（US-16 の一部）](bolt_34_plan.md) | [終了報告](bolt_34_report.md)（[動画](../../assets/demo/bolt-34/change-roles.webm){:target="_blank"}。Bolt 34d で撮った） | W5 | 完了 |
| 34b | [システム管理者の管理範囲と範囲外の試行の記録（US-16 の一部）](bolt_34b_plan.md) | [終了報告](bolt_34b_report.md) | W5 | 完了 |
| 34d | [利用者の利用停止と再開（US-16 の一部）](bolt_34d_plan.md) | [終了報告](bolt_34d_report.md)（[動画](../../assets/demo/bolt-34d/suspend-and-reactivate.webm){:target="_blank"}） | W5 | 完了 |
| 34c | [認証・監査の経路と文書と見張り（振る舞いの変わらない直し）](bolt_34c_plan.md) | [終了報告](bolt_34c_report.md) | W5 | 完了 |
| 34e | [利用者の管理のドメインとサービス（振る舞いの変わらない直し）](bolt_34e_plan.md) | [終了報告](bolt_34e_report.md) | W5 | 完了 |
| 34f | [S-20 の画面の構造（振る舞いの変わらない直し）](bolt_34f_plan.md) | [終了報告](bolt_34f_report.md) | W5 | 完了 |
| 35 | [本予約の確定の不足条件と特殊貨物（US-04 AC3・AC5）](bolt_35_plan.md) | [終了報告](bolt_35_report.md) | W5 | 完了 |
| 35b | [承認の後に失効した見積りの再見積り（D-85。ドメインと業務ルール層）](bolt_35b_plan.md) | [終了報告](bolt_35b_report.md) | W5 | 完了 |
| 35b2 | [再見積りの提示で輸送要求を荷主承認待ちへ戻す（D-85。DE-24 と順序の守り）](bolt_35b2_plan.md) | [終了報告](bolt_35b2_report.md) | W5 | 完了 |
| 35c | [承認の後に失効した見積りの再見積りを社内の画面から操作する（D-85。S-02・S-04）](bolt_35c_plan.md) | [終了報告](bolt_35c_report.md) | W5 | 完了 |
| 35d | [再見積りした見積りを荷主がもう一度承認し本予約へ進める（D-85。C-02・C-04・C-17、W5 のデモ）](bolt_35d_plan.md) | [終了報告](bolt_35d_report.md)（[動画](../../assets/demo/bolt-35d/requote-and-reapprove.webm){:target="_blank"}） | W5 | 完了 |
| 35e | [荷主の承認の後に失効した見積りの開発データのサンプル（D-85。TR-2026-0908）](bolt_35e_plan.md) | [終了報告](bolt_35e_report.md) | W5 | 完了 |
| 36 | [CI の画面の層のシナリオの揺らぎを直す（#50）](bolt_36_plan.md) | [終了報告](bolt_36_report.md) | W6 | 完了 |
| 37 | [US-06 の境界の網羅（3 区間の候補・1 つだけ不足する接続・接続時間の規則の有効期間。D-90）](bolt_37_plan.md) | [終了報告](bolt_37_report.md) | W6 | 完了 |
| 37b | [US-06 AC4 の準備（テストと開発データの航海の取得時刻。情報不足の振る舞いは 37b2）](bolt_37b_plan.md) | [終了報告](bolt_37b_report.md) | W6 | 完了 |
| 37b2 | [US-06 AC4 情報不足（算出のときに古い航海の情報を使う候補を除外する）](bolt_37b2_plan.md) | [終了報告](bolt_37b2_report.md) | W6 | 完了 |
| 37c | [US-07 AC3 確定のときの情報版の照合と鮮度](bolt_37c_plan.md) | [終了報告](bolt_37c_report.md) | W6 | 完了 |
| 37d | [US-07 AC4 の準備（再設計要の記録と保存、列の削除と部分一意インデックス。評価の操作は 37d2）](bolt_37d_plan.md) | [終了報告](bolt_37d_report.md) | W6 | 完了 |
| 37d2 | [US-07 AC4 の経路設計の側（確定した経路版の評価、再設計要と DE-06、S-06 の表示）](bolt_37d2_plan.md) | [終了報告](bolt_37d2_report.md) | W6 | 完了 |
| 37e | [US-07 AC5 の見積りの側（再設計要の印、荷主の承認と本予約の判定、見積りの公開 API）](bolt_37e_plan.md) | [終了報告](bolt_37e_report.md) | W6 | 完了 |
| 37e2 | [US-07 AC5 の経路設計の側（DE-06 の listener、DE-05 と DE-06 の届く順、本予約の確定との競合の守り）](bolt_37e2_plan.md) | [終了報告](bolt_37e2_report.md) | W6 | 完了 |
| 37e3 | [US-07 AC5 の予約と画面の側（再設計要の経路の拒否の理由と文言、S-02・S-07、予約の腐敗防止層の追従）](bolt_37e3_plan.md) | [終了報告](bolt_37e3_report.md) | W6 | 完了 |
| 37e3b | [US-07 AC5 の開発データの見本・マニュアル・デモ（再設計要の経路の拒否）](bolt_37e3b_plan.md) | [終了報告](bolt_37e3b_report.md)（[動画 1](../../assets/demo/bolt-37e3b/shipper-cannot-approve.webm){:target="_blank"}・[動画 2](../../assets/demo/bolt-37e3b/booking-blocked.webm){:target="_blank"}・[動画 3](../../assets/demo/bolt-37e3b/route-not-reconfirmable.webm){:target="_blank"}） | W6 | 完了 |
| 37e4 | [US-07 AC5 の出発済みの経路（D-88 の判定・理由・文言・マニュアル）](bolt_37e4_plan.md) | [終了報告](bolt_37e4_report.md) | W6 | 完了 |
| 37e4b | [US-07 AC5 の出発済みの経路の見本とデモ](bolt_37e4b_plan.md) | [終了報告](bolt_37e4b_report.md)（[動画 1](../../assets/demo/bolt-37e4b/shipper-cannot-approve-departed.webm){:target="_blank"}・[動画 2](../../assets/demo/bolt-37e4b/booking-blocked-departed.webm){:target="_blank"}） | W6 | 完了 |
| 37e4c | [US-07 AC5 の残り（届く順 B の受入シナリオ、本予約の後の予約の残り、ロックの操作の名前、#16 のクローズ）](bolt_37e4c_plan.md) | [終了報告](bolt_37e4c_report.md) | W6 | 完了 |
| 37f | [US-06 の Golden dataset v0 と #15 のクローズ](bolt_37f_plan.md) | [終了報告](bolt_37f_report.md) | W6 | 完了 |
| 37f2 | [受入シナリオの背景の写しの整理](bolt_37f2_plan.md) | [終了報告](bolt_37f2_report.md) | W6 | 完了 |
| 37f3 | [「区間」の語のそろえ（荷主の画面とマニュアルは「航海」）](bolt_37f3_plan.md) | [終了報告](bolt_37f3_report.md) | W6 | 完了 |
| 38 | [S-20 の前の直し（エラー要約の形とフォーカス、版の解釈の順、Section の足し方）](bolt_38_plan.md) | [終了報告](bolt_38_report.md) | W6 | 完了 |
| 38b | [利用者の登録の判定と、招待のトークンの用途（ドメインと永続化）](bolt_38b_plan.md) | [終了報告](bolt_38b_report.md) | W6 | 完了 |
| 38b2 | [利用者の登録のサービスと監査（使えないハッシュ、範囲外の記録）](bolt_38b2_plan.md) | [終了報告](bolt_38b2_report.md) | W6 | 完了 |
| 38b2b | [利用者の招待のメール（通知の側）と、範囲外の企業の記録の規則](bolt_38b2b_plan.md) | [終了報告](bolt_38b2b_report.md) | W6 | 完了 |
| 38b2c | [利用者の招待の発行（identity の側）と、招待の用途の規則](bolt_38b2c_plan.md) | [終了報告](bolt_38b2c_report.md) | W6 | 完了 |
| 38b3 | [登録の画面の下ごしらえ（表示名の規則と、登録できる企業の照会）](bolt_38b3_plan.md) | [終了報告](bolt_38b3_report.md) | W6 | 完了 |
| 38b3b | [S-20 の利用者の登録の画面](bolt_38b3b_plan.md) | [終了報告](bolt_38b3b_report.md) | W6 | 完了 |
| 38b4 | [A-06 の初回の設定の出し分けと、登録から A-07 までの受入シナリオ](bolt_38b4_plan.md) | [終了報告](bolt_38b4_report.md)（[動画](../../assets/demo/bolt-38b4/register-and-setup.webm){:target="_blank"}） | W6 | 完了 |
| 38c | [S-20 のログインの資格（ロックの解除と管理者による TOTP の解除）](bolt_38c_plan.md) | [終了報告](bolt_38c_report.md)（動画 [ロックの解除](../../assets/demo/bolt-38c/unlock.webm){:target="_blank"}・[TOTP の解除](../../assets/demo/bolt-38c/totp-reset.webm){:target="_blank"}） | W6 | 完了 |
| 38c2 | [S-20 の詳細に停止の記録を示し、ロックの期限を項目に分ける](bolt_38c2_plan.md) | [終了報告](bolt_38c2_report.md) | W6 | 完了 |
| 38d | [本人への通知（TOTP の解除・登録・再登録のお知らせ）](bolt_38d_plan.md) | [終了報告](bolt_38d_report.md) | W6 | 完了 |
| 38d2 | [残りの回復コードの案内](bolt_38d2_plan.md) | [終了報告](bolt_38d2_report.md) | W6 | 完了 |
| 38e | [業務担当者の担当企業の割り当て](bolt_38e_plan.md) | [終了報告](bolt_38e_report.md) | W6 | 完了 |
| 38f | [見積りの側を担当範囲で絞る（受け渡しと範囲外の試行の記録）](bolt_38f_plan.md) | [終了報告](bolt_38f_report.md) | W6 | 完了 |
| 38f2 | [予約の側を担当範囲で絞る](bolt_38f2_plan.md) | [終了報告](bolt_38f2_report.md) | W6 | 完了 |
| 38f2b | [担当範囲の動画と #14 への添付](bolt_38f2b_plan.md) | [終了報告](bolt_38f2b_report.md) | W6 | 完了 |
| 38g | [経路設計と追跡の担当範囲の絞り込みと、US-16 の締め](bolt_38g_plan.md) | [終了報告](bolt_38g_report.md) | W6 | 完了 |
| 38h | [W6 の返済（案件の出口の案内、担当企業の付け忘れ、担当範囲のテストのそろえ、マニュアルの追従）](bolt_38h_plan.md) | [終了報告](bolt_38h_report.md) | W7 | 完了 |
| 39 | [外部データのコンテキストの骨格（構造、規則、payload の保存のポート、仮の CSV の解析）](bolt_39_plan.md) | [終了報告](bolt_39_report.md) | W7 | 完了 |
| 39a2 | [外部原本の保存の DB の実装（原本の表、独立したトランザクション、層別の許可リスト）](bolt_39a2_plan.md) | [終了報告](bolt_39a2_report.md) | W7 | 完了 |
| 39a3 | [外部データの残りの 6 表（情報源・取込・外部原本・受信記録・判断・採用値）と改名](bolt_39a3_plan.md) | [終了報告](bolt_39a3_report.md) | W7 | 完了 |
| 39b | [外部原本の取込と分類の縦（採用・重複・隔離、開始の拒否と開始判定）](bolt_39b_plan.md) | [終了報告](bolt_39b_report.md) | W7 | 完了 |
| 39b2 | [形式の誤りの隔離・取り込めなかった行・件数の突き合わせ](bolt_39b2_plan.md) | [終了報告](bolt_39b2_report.md) | W7 | 完了 |
| 39b2b | [値の列（航海・主要実績）とその検証、写しを守るテスト](bolt_39b2b_plan.md) | [終了報告](bolt_39b2b_report.md) | W7 | 完了 |
| 39b3 | [採用値と DE-12・DE-13・DE-14 の発行](bolt_39b3_plan.md) | [終了報告](bolt_39b3_report.md) | W7 | 完了 |
| 39b3b | [外部原本の採否の監査の listener と層の規則の汎用化](bolt_39b3b_plan.md) | [終了報告](bolt_39b3b_report.md) | W7 | 完了 |
| 39b4 | [PERF-06（1 万件の取込）と取込のファイルの上限](bolt_39b4_plan.md) | [終了報告](bolt_39b4_report.md) | W7 | 完了 |
| 39c | [S-16 外部データの取込の画面（取り込んで分類別の件数を見る）](bolt_39c_plan.md) | [終了報告](bolt_39c_report.md)（[動画](../../assets/demo/bolt-39c/ingest.webm){:target="_blank"}） | W7 | 完了 |
| 39c2 | [取り込めない送信を理由ごとに示す](bolt_39c2_plan.md) | [終了報告](bolt_39c2_report.md)（[動画](../../assets/demo/bolt-39c2/too-large.webm){:target="_blank"}） | W7 | 完了 |
| 39c3 | [S-16 取り込んだファイルの隔離の理由を行の順に示す](bolt_39c3_plan.md) | [終了報告](bolt_39c3_report.md)（[動画](../../assets/demo/bolt-39c3/notes.webm){:target="_blank"}） | W7 | 完了 |
| 39c4 | [S-16 取込全体の要確認と取り込めなかった部分を示す](bolt_39c4_plan.md) | [終了報告](bolt_39c4_report.md)（[動画](../../assets/demo/bolt-39c4/review.webm){:target="_blank"}） | W7 | 完了 |
| 39d | [S-17 判断を待つ隔離の一覧](bolt_39d_plan.md) | [終了報告](bolt_39d_report.md)（[動画](../../assets/demo/bolt-39d/list.webm){:target="_blank"}） | W7 | 完了 |
| 39d2 | [S-17 で隔離を却下する](bolt_39d2_plan.md) | [終了報告](bolt_39d2_report.md)（[動画](../../assets/demo/bolt-39d2/reject.webm){:target="_blank"}） | W7 | 完了 |
| 39d2b | [S-17 で取込のキーのない隔離をまとめて却下する](bolt_39d2b_plan.md) | [終了報告](bolt_39d2b_report.md)（[動画](../../assets/demo/bolt-39d2b/reject-keyless.webm){:target="_blank"}） | W7 | 完了 |
| 39d3 | [S-17 の判断の画面で航海の値をこの外部版の採用値と比べる](bolt_39d3_plan.md) | [終了報告](bolt_39d3_report.md)（[動画](../../assets/demo/bolt-39d3/compare.webm){:target="_blank"}） | W7 | 完了 |
| 39d3c | [S-17 の判断の画面で主要実績の値を比べ、読めない値も却下で片付ける](bolt_39d3c_plan.md) | [終了報告](bolt_39d3c_report.md)（[動画](../../assets/demo/bolt-39d3c/compare-milestone.webm){:target="_blank"}） | W7 | 完了 |
| 39d3b | [S-17 で航海の内容の違う原本の隔離を採用する](bolt_39d3b_plan.md) | [終了報告](bolt_39d3b_report.md)（[動画](../../assets/demo/bolt-39d3b/adopt.webm){:target="_blank"}） | W7 | 完了 |
| 39d3b2 | [S-17 で主要実績の隔離を採用し、採用できない理由を示す](bolt_39d3b2_plan.md) | [終了報告](bolt_39d3b2_report.md)（[動画](../../assets/demo/bolt-39d3b2/adopt-milestone.webm){:target="_blank"}） | W7 | 完了 |
| 39d4 | [判断の後に送り直された原本を業務の決まりどおりに分類する](bolt_39d4_plan.md) | [終了報告](bolt_39d4_report.md)（[動画](../../assets/demo/bolt-39d4/resend.webm){:target="_blank"}） | W7 | 完了 |
| 39e | [採用した航海の値を経路設計の航海に書き、候補の算出で使う](bolt_39e_plan.md) | [終了報告](bolt_39e_report.md) | W7 | 完了 |
| 39e2 | [確定のときに情報版と区間の予定の組で照合し、見本の航海を分ける](bolt_39e2_plan.md) | [終了報告](bolt_39e2_report.md) | W7 | 完了 |
| 39f | [航海の更新から確定した経路を評価する入口をつなぎ、2 度寄る航海の寄港の位置を持たせる](bolt_39f_plan.md) | [終了報告](bolt_39f_report.md) | W7 | 完了 |
| 39f2 | [算出の後に古くなった候補を S-06 で示し、再算出を促す](bolt_39f2_plan.md) | [終了報告](bolt_39f2_report.md) | W7 | 完了 |
| 39g | [採用した外部の主要実績を下書きとして受け、拒否を記録する](bolt_39g_plan.md) | [終了報告](bolt_39g_report.md)（[動画](../../assets/demo/bolt-39g/external-milestone-draft.webm){:target="_blank"}） | W7 | 完了 |
| 39gb | [下書きの候補を判定して示し、追跡管理者が候補を採用する](bolt_39gb_plan.md) | [終了報告](bolt_39gb_report.md)（[動画](../../assets/demo/bolt-39gb/adopt-candidate.webm){:target="_blank"}） | W7 | 完了 |
| 39gc | [時系列に反する実績を確認中にし、DE-18 を出し、手入力の取消済み・完了後を決める](bolt_39gc_plan.md) | [終了報告](bolt_39gc_report.md)（[動画](../../assets/demo/bolt-39gc/under-review.webm){:target="_blank"}） | W7 | 完了 |
| 39g2 | [集荷の採用と引渡しの確認を予約の公開 API で予約に返し、追加する実績の選び方を直す](bolt_39g2_plan.md) | [終了報告](bolt_39g2_report.md)（[動画](../../assets/demo/bolt-39g2/transport-phase.webm){:target="_blank"}） | W7 | 完了 |
| 39g3 | [採用した実績で最新の到着見込みを動かし、最終取得時刻を示す](bolt_39g3_plan.md) | [終了報告](bolt_39g3_report.md)（[動画](../../assets/demo/bolt-39g3/latest-estimate.webm){:target="_blank"}） | W7 | 完了 |
| 39g4 | [次の予定の実績が届かない追跡を鮮度超過として示す](bolt_39g4_plan.md) | [終了報告](bolt_39g4_report.md)（[動画](../../assets/demo/bolt-39g4/freshness-overdue.webm){:target="_blank"}） | W7 | 完了 |
| 39g4b | [最後の区間の航海の到着予定で最新の到着見込みを動かす](bolt_39g4b_plan.md) | [終了報告](bolt_39g4b_report.md)（[動画](../../assets/demo/bolt-39g4b/voyage-arrival-estimate.webm){:target="_blank"}） | W7 | 完了 |
| 39g4c | [最新の到着見込みの根拠を S-12 に 1 行で示す](bolt_39g4c_plan.md) | [終了報告](bolt_39g4c_report.md)（[動画](../../assets/demo/bolt-39g4c/latest-estimate-basis.webm){:target="_blank"}） | W7 | 完了 |
| 39h | [版の逆転と既存の採用値との矛盾を取込で差異に分類する](bolt_39h_plan.md) | [終了報告](bolt_39h_report.md)（[動画](../../assets/demo/bolt-39h/discrepancy.webm){:target="_blank"}） | W7 | 完了 |
| 39h2 | [S-17 で差異を一覧に出して却下する](bolt_39h2_plan.md) | [終了報告](bolt_39h2_report.md)（[動画](../../assets/demo/bolt-39h2/reject-discrepancy.webm){:target="_blank"}） | W7 | 完了 |
| 39h3 | [判断の画面で外部版をまたいで比べ、古い外部版の隔離の採用を警告する](bolt_39h3_plan.md) | [終了報告](bolt_39h3_report.md)（[動画](../../assets/demo/bolt-39h3/old-version-warning.webm){:target="_blank"}） | W7 | 完了 |
| 39h4 | [US-14 を締める（G-06 の欠落・矛盾、受入条件の照合の表、W7 のデモの動画、#18 のクローズ）](bolt_39h4_plan.md) | [終了報告](bolt_39h4_report.md)（[動画](../../assets/demo/bolt-39h4/confirm-rejected-same-info-version.webm){:target="_blank"}） | W7 | 完了 |
| 39i | [経路設計の貨物種別で候補を除外し、除外理由の閾値を区分ごとの型と列にする](bolt_39i_plan.md) | [終了報告](bolt_39i_report.md) | W7 | 完了 |
| 40 | [H2TrackingRecordLockTest のばらつきと PERF-06 の行 21 の競合を調べて直す](bolt_40_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40_report.md) | W8 | 完了（承認済み） |
| 40-1 | [W7 週全体レビューの返済（M1・M3・M6・M7）](bolt_40-1_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-1_report.md) | W8 | 完了（承認済み） |
| 40-2 | [版の逆転の隔離の採用を DE-29 と監査の要約に残す（M5）](bolt_40-2_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-2_report.md) | W8 | 完了（承認済み） |
| 40-3 | [確認の場の結果の反映（回答待ちの件を未回答のまま台帳に残す）](bolt_40-3_plan.md)（[W8 計画](iteration_plan-W8.md)。[確認の場の依頼の一覧](confirmation_requests-W8.md)） | [終了報告](bolt_40-3_report.md) | W8 | 完了（承認済み。確認の場は未開催で、未回答のまま完了とすることを人が決めた 2026-11-14） |
| 40-4 | [営業日カレンダーと受領・回答期限の計算（SC-INV-04）](bolt_40-4_plan.md)（[W8 計画](iteration_plan-W8.md)。40-3 は確認の場の回答待ちで飛ばした） | [終了報告](bolt_40-4_report.md) | W8 | 完了（承認済み） |
| 40-5 | [有人案件の集約（ドメインだけ）](bolt_40-5_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-5_report.md) | W8 | 完了（承認済み） |
| 40-6 | [有人案件の保存（4 表・受付番号の採番・リポジトリ）](bolt_40-6_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-6_report.md) | W8 | 完了（承認済み） |
| 40-7 | [有人案件の起票と受領のコマンド（認可）](bolt_40-7_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-7_report.md) | W8 | 完了（承認済み） |
| 40-8 | [有人案件の進捗・回答・終結・再開のコマンド（認可）](bolt_40-8_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-8_report.md) | W8 | 完了（承認済み） |
| 40-9 | [受領期限の超過の判定と依頼元への表示（escalation）](bolt_40-9_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-9_report.md) | W8 | 完了（承認済み） |
| 40-10 | [カスタマーサポートの照会（S-11・S-12 の照会のみ）と「同じ値」の結果の文](bolt_40-10_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-10_report.md) | W8 | 完了（承認済み） |
| 40-11 | [有人案件の一覧（S-14）と詳細・受領（S-15）](bolt_40-11_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-11_report.md)（[動画](../../assets/demo/bolt-40-11/receive-service-case.webm){:target="_blank"}） | W8 | 完了（承認済み） |
| 40-12 | [有人案件の進捗・回答・終結・再開の操作（S-15）と上位対応中の表示](bolt_40-12_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-12_report.md) | W8 | 完了（承認済み） |
| 40-13 | [拒否した主要実績から有人例外案件を起票（T-INV-04）](bolt_40-13_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-13_report.md) | W8 | 完了（承認済み） |
| 40-14 | [候補なし・外部データの欠落の理由の表示と有人案件への引き継ぎ（UC-06 3a）](bolt_40-14_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-14_report.md) | W8 | 完了（承認済み） |
| 40-17 | [W8 の週全体レビューの指摘 A・B・C・D を直す（起票元キー、カレンダー未登録、置き場所、認可の一致）](bolt_40-17_plan.md)（[W8 計画](iteration_plan-W8.md)。[W8 週全体レビュー](../../review/cargo-tracker/w8_review_20261114.md)） | [終了報告](bolt_40-17_report.md) | W8 | 完了（承認済み） |
| 40-18 | [詳細の認可の統一とシステム起票の分離（W8 週全体レビュー D の残り）](bolt_40-18_plan.md) | [終了報告](bolt_40-18_report.md) | W8 | 完了（承認済み） |
| 41 | [有人案件の操作の拒否をドメインの専用の例外で区別する（W8 の持ち越しの返済）](bolt_41_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_41_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 42 | [荷主向けの問い合わせの認可（他社の閲覧の試行の記録。US-23 AC3）](bolt_42_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_42_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 42-1 | [顧客 Web の追跡照会の自動記録（IR-INV-01）と case_number の索引](bolt_42-1_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_42-1_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 42-2 | [荷主の問い合わせ一覧（C-14。US-23 AC1・AC4）](bolt_42-2_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_42-2_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 42-3 | [荷主の問い合わせの詳細と再開の依頼（C-15。US-23 を締める）](bolt_42-3_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_42-3_report.md) （[動画](../../assets/demo/bolt-42-3/reopen-inquiry.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 43 | [荷主への業務の通知の基盤（US-22。通知の公開 API・宛先の解決・本文）](bolt_43_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_43_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 43-1 | [4 つの契機の通知（US-22 AC1。見積りの提示・経路の承認・本予約の確定・追跡が確認中）](bolt_43-1_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_43-1_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 43-2 | [見積りの有効期限の 24 時間前の通知（US-22 AC2。毎時の検出）](bolt_43-2_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_43-2_report.md) （[動画](../../assets/demo/bolt-43-2/expiring-notice.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 43-3 | [荷主の通知一覧（C-16。US-22 AC4。US-22 を締める）](bolt_43-3_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_43-3_report.md) （[動画](../../assets/demo/bolt-43-3/notification-list.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 45 | [別企業の荷主情報での提出の拒否（US-01 AC3。受入条件の照合）](bolt_45_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_45_report.md) | W9 | 完了（承認済み 2026-11-27。全件のゲートは 45-1 でまとめる） |
| 45-1 | [過去の見積依頼の複製（US-01 AC5。US-01 を締める）](bolt_45-1_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_45-1_report.md) （[動画](../../assets/demo/bolt-45-1/copy-request.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 47 | [追跡の照会の確認中・鮮度超過のお知らせ（US-09 AC2・AC3）](bolt_47_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_47_report.md) （[動画](../../assets/demo/bolt-47/under-review-notice.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 46 | [荷主の見積りの辞退（US-24 AC2。D-86・ADR-018 の見直し）](bolt_46_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_46_report.md) （[動画](../../assets/demo/bolt-46/decline-quotation.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 46-1 | [見積りの条件の相談（US-24 AC3。US-24 を締める）](bolt_46-1_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_46-1_report.md) （[動画](../../assets/demo/bolt-46/consult-quotation.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 44 | [KPI-02 の記録（US-21 AC2・AC3）](bolt_44_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_44_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 44-1 | [週次の KPI の照会（US-21 AC4）](bolt_44-1_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_44-1_report.md) （[動画](../../assets/demo/bolt-44-1/kpi-weekly.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 44-2 | [基準値の登録と比較（US-21 AC5。US-21 を締める）](bolt_44-2_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_44-2_report.md) （[動画](../../assets/demo/bolt-44-2/kpi-baseline.webm){:target="_blank"}） | W9 | 完了（承認済み 2026-11-27） |
| 48 | [W9 の締め（週全体レビュー・マニュアル・動画・ゲート）](bolt_48_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_48_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 48-1 | [辞退した見積りの輸送要求を辞退で終了にする（週全体レビューの高 H-2）](bolt_48-1_plan.md)（[W9 計画](iteration_plan-W9.md)） | [終了報告](bolt_48-1_report.md) | W9 | 完了（承認済み 2026-11-27） |
| 49 | [W9 の持ち越しの返済 1（同時実行テストの安定化・UI の固定の待ち・死んだ PlaceholderController の削除）](bolt_49_plan.md)（[W10 計画](iteration_plan-W10.md)） | [終了報告](bolt_49_report.md) | W10 | 完了（承認済み） |
| 49-1 | [W9 の持ち越しの返済 2（見積りの回答の画面の重複）](bolt_49-1_plan.md)（[W10 計画](iteration_plan-W10.md)） | - | W10 | 完了（承認待ち。範囲は重複 2 つに絞った） |
| 51 | [Terraform（AWS の構成。コードと検証まで）](bolt_51_plan.md)（[W10 計画](iteration_plan-W10.md)） | [終了報告](bolt_51_report.md) | W10 | 完了（コードは承認済み。終了報告は承認済み。apply は未実施） |
| 52 | [CI/CD（配備のワークフロー。52-1 を含む）](bolt_52_plan.md)（[W10 計画](iteration_plan-W10.md)） | 中間報告は計画に含む | W10 | 一部完了（コードは承認済み。`actionlint` は指摘なし。`DevProfileGuard`・`deploy:rollback` は作成済み。Terraform の PR 検査と `maintenance:on/off` は未作成） |
| 53 | [監視 1（ヘルスチェック OBS-10。Actuator の導入）](bolt_53_plan.md)（[W10 計画](iteration_plan-W10.md)） | 中間報告は計画に含む | W10 | 一部完了（コードと認可の追加は承認済み。OBS-10 と、OBS-06 の取込の画面の警告まで） |
| 53-1 | [定期処理の排他（ShedLock）](bolt_53-1_plan.md)（[W10 計画](iteration_plan-W10.md)） | 計画に報告を含む | W10 | 一部完了（ShedLock、監査の二重の防ぎ、DB の文の timeout まで） |
| 54・54-1 | [運用タスクとランブックの設計](bolt_54_plan.md)（[W10 計画](iteration_plan-W10.md)） | - | W10 | 一部完了（設計は承認済み。運用タスクは実環境で未実行。`audit:export:verify`・`maintenance:on/off` などは未作成） |
| 57・57-1 | [運用の警告の宛先とログの印](bolt_57_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 57-2 | [未完了のイベント配信の検知（OBS-03）](bolt_57-2_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 59 | [メンテナンス表示](bolt_59_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 58 | [取込がない日の検知（FRS-04）](bolt_58_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 61 | [失敗した荷主への通知の再送](bolt_61_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 52-2 | [Terraform の PR 検査](bolt_52-2_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 56-1 | [W10-1 の締め](bolt_56-1_plan.md)（[W10-1 計画](iteration_plan-W10-1.md)） | 計画に報告を含む | W10-1 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 51-4 | [ECS のタスク定義の版を Terraform の管理から外す](bolt_51-4_plan.md) | 計画に報告を含む | W10-1 の後 | 完了（承認済み 2026-11-28。実環境では未実行） |
| 70 | [Spring Boot 4.1.3 への更新と 4.2 の調査](bolt_70_plan.md) | 計画に報告を含む | W10-1 の後 | 完了（承認済み 2026-11-28。デモ用のイメージは未確認） |
| 71 | [リリースの仕組みを cargo-tracker で動くようにする](bolt_71_plan.md) | 計画に報告を含む | W10-1 の後 | 完了（承認済み 2026-11-28。実際のリリースは未実行） |
| 72 | [CI の画面の層のテストを分けて並べる](bolt_72_plan.md) | 計画に報告を含む | W11 の途中（週の外） | 完了（報告は承認済み 2026-11-30。CI の 2 組は成功。デモの配備は以前からの失敗が続く） |
| 62 | [本予約前の輸送要求の条件の変更（US-05 AC1）](bolt_62_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（62・62-1。承認済み 2026-11-28） |
| 63 | [本予約前の輸送要求の取下げ（US-05 AC2）](bolt_63_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-11-28） |
| 64 | [本予約の後の変更・取消しの申請（US-05 AC3）](bolt_64_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-11-29） |
| 65・65-1 | [変更・取消しの申請の営業の承認（US-05 AC4・AC5）](bolt_65_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-11-29） |
| 66 | [集荷の後の変更・取消しの引き継ぎ（US-05 AC6）](bolt_66_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-11-30） |
| 67 | [古い版からの変更の拒否と US-05 の締め（US-05 AC7）](bolt_67_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-11-30） |
| 68 | [監査証跡の照会の画面と権限外の照会の記録（US-17 の一部）](bolt_68_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-11-30） |
| 69 | [W11 の締め](bolt_69_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-12-01） |
| 69-1 | [週全体レビューで見つけた画面の直し](bolt_69-1_plan.md)（[W11 計画](iteration_plan-W11.md)） | 計画に報告を含む | W11 | 完了（承認済み 2026-12-01） |
| 73 | [実績の訂正の登録（US-13 AC2・AC3）](bolt_73_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（承認済み 2026-12-01） |
| 74 | [実績の訂正の承認と反映（US-13 AC5・AC1）](bolt_74_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（承認済み 2026-12-01） |
| 74-1 | [実績の訂正の却下](bolt_74-1_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（承認済み 2026-12-01） |
| 75 | [下書き実績の修正（US-13 AC4）](bolt_75_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（承認済み 2026-12-01） |
| 76 | [完了した追跡の訂正と US-13 の締め](bolt_76_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（承認済み 2026-12-01） |
| 77 | [連携停止の記録と手動情報の登録](bolt_77_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（コミット済み。2026-12-02）。デモ動画は W12 の締めで撮った |
| 78 | [復旧照合（停止期間の原本の分類と、手動情報との差異）](bolt_78_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（2026-12-02。報告を承認してコミット済み。push はまだ） |
| 79 | [復旧照合の差異の確認と完了](bolt_79_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 完了（コミット済み。2026-12-02） |
| 60 | [必要書類のウイルス検査（ADR-022）](bolt_60_plan.md)（[W12 計画](iteration_plan-W12.md)） | 実装済み | W12 | 実装済み（2026-12-02）。GuardDuty の実環境は未確認で、人が確かめて apply するまで書類の添付は使わない。起動時の守りの食い違い（H-1）は W13 の最初の Bolt で直す |
| 81 | [承認待ちの申請を予約ごとに 1 件に DB で縛る（M-15）](bolt_81_plan.md)（[W12 計画](iteration_plan-W12.md)） | 実装済み | W12 | 完了（コミット済み。2026-12-02）。配備の前にステージング・本番で重複の確認の SQL が 0 行であることを人が確かめる |
| 80 | [W12 の締め](bolt_80_plan.md)（[W12 計画](iteration_plan-W12.md)） | 計画に報告を含む | W12 | 実行済み（2026-12-03）。[W12 完了報告書](iteration_report-W12.md)は承認済み |
| 82 | [起動時の守りの環境判定と、新しい表の削除禁止、検査ロールの権限（W12 週全体レビューの H-1・H-2・H-8）](bolt_82_plan.md) | 実装は終わり、報告は承認済み（2026-12-03） | W13 の最初の Bolt | H-1・H-2・H-8 を直した。ゲートは成功。層の規則の例外（platform.environment）は人が承認。push は未実施 |
| 83 | [再設計要の経路について再設計を始める（US-08 AC3）](bolt_83_plan.md) | 計画は承認済み（2026-12-03） | W13 | 検証済み。CP-83-1〜5（route_version の新旧関係の列・認可・S-08 の入口・push なし）を推奨のまま承認。実装は人の指示（/goal）で始める |
| 40-16 | [W8 の受入条件の照合とマニュアル・動画の総点検（US-11・US-20 を締める）](bolt_40-16_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-16_report.md) | W8 | 完了（承認済み） |
| 40-15 | [照会の記録（S-23）と有人案件への引き継ぎ（US-11 AC2）](bolt_40-15_plan.md)（[W8 計画](iteration_plan-W8.md)） | [終了報告](bolt_40-15_report.md)（[動画](../../assets/demo/bolt-40-15/inquiry-handoff.webm){:target="_blank"}） | W8 | 完了（承認済み） |

Bolt を始めるときに行を追加します。

### デモの動画

各 Bolt のデモ項目に当たる画面の層のシナリオを、Playwright で録画した動画です（`./gradlew demoVideo`。シナリオの `@demo-<Bolt>/<名前>` の印で選ぶ）。Bolt 9 までの動画は、2026-10-05 にいまのコードで撮り直したもので、その Bolt の時点の画面ではなく、その Bolt で作った機能のいまの振る舞いを示します（例: Bolt 5 の審査の確定の後は、Bolt 10 から見積りの作成へ進む）。2026-10-06 の Bolt 14 で全部を撮り直し、どの動画もログイン（A-01）を経て画面を開きます。2026-10-13 の Bolt 31 でもう一度全部を撮り直し、どの動画もログイン（A-01）と認証コードの入力（A-02）を経て画面を開きます。

| Bolt | 内容 | デモ | 動画 |
| :--- | :--- | :--- | :--- |
| 1 | ウォーキングスケルトン | キー操作だけで輸送条件を提出し、見積依頼の詳細と社内の KPI 計測記録の一覧に同じ業務番号が出る | [submit-to-kpi.webm](../../assets/demo/bolt-01/submit-to-kpi.webm){:target="_blank"} |
|  |  | 誤りのある入力で提出すると、エラー要約から項目へ移って直し出し直せる | [input-error.webm](../../assets/demo/bolt-01/input-error.webm){:target="_blank"} |
| 2 | CI と品質の安全網 | （画面のデモなし。CI と静的解析） | — |
| 3 | E2E の基盤と生きたドキュメント | キー操作だけの提出から社内の一覧まで（画面の層の基盤） | [keyboard-submit-to-kpi.webm](../../assets/demo/bolt-03/keyboard-submit-to-kpi.webm){:target="_blank"} |
| 4 | 業務番号と必須条件の検証（US-01） | 提出すると業務番号（TR-年-連番）が示される | [submit-with-number.webm](../../assets/demo/bolt-04/submit-with-number.webm){:target="_blank"} |
|  |  | 出発地と目的地を同じにし希望到着期限を空にすると、エラー要約から直して提出できる | [error-summary.webm](../../assets/demo/bolt-04/error-summary.webm){:target="_blank"} |
|  |  | 特殊貨物を選ぶと対象外と手動窓口が示され提出できない | [special-cargo.webm](../../assets/demo/bolt-04/special-cargo.webm){:target="_blank"} |
| 5 | 輸送条件の審査と差戻し（US-02） | 受付一覧から開いてキー操作だけで審査を確定する | [approve.webm](../../assets/demo/bolt-05/approve.webm){:target="_blank"} |
|  |  | 理由を入れずに差し戻すとエラー要約が出て入力が残る | [send-back-error.webm](../../assets/demo/bolt-05/send-back-error.webm){:target="_blank"} |
| 6 | 荷主の再提出の画面（US-02） | 差し戻された見積依頼を一覧から開き、理由を読み、目的地を直して出し直す | [resubmit.webm](../../assets/demo/bolt-06/resubmit.webm){:target="_blank"} |
| 7 | 見積依頼の必要書類（US-01 AC2） | 商業送り状を選んで提出し、詳細から同じファイルを取得する | [attach-and-download.webm](../../assets/demo/bolt-07/attach-and-download.webm){:target="_blank"} |
|  |  | 形式の誤ったファイルを選ぶとエラー要約で選び直しを求める | [wrong-format.webm](../../assets/demo/bolt-07/wrong-format.webm){:target="_blank"} |
|  |  | 営業担当者が審査画面で書類を取得する | [staff-download.webm](../../assets/demo/bolt-07/staff-download.webm){:target="_blank"} |
| 8 | UI の骨格と見積依頼の段階入力のプロトタイプ | 荷主の画面のナビと窓口の案内 | [customer-navigation.webm](../../assets/demo/bolt-08/customer-navigation.webm){:target="_blank"} |
|  |  | 営業の画面のナビ | [staff-navigation.webm](../../assets/demo/bolt-08/staff-navigation.webm){:target="_blank"} |
|  |  | キー操作だけで 4 段階を進み確認の段階から提出する | [stepwise-submit.webm](../../assets/demo/bolt-08/stepwise-submit.webm){:target="_blank"} |
|  |  | 確認の段階から戻って直しても選んだ書類が残る | [stepwise-documents-kept.webm](../../assets/demo/bolt-08/stepwise-documents-kept.webm){:target="_blank"} |
| 9 | Bolt 6〜8 レビューの返済 | 出し直しで商業送り状を選び直すと書類が差し替わる | [replace-documents.webm](../../assets/demo/bolt-09/replace-documents.webm){:target="_blank"} |
|  |  | 形式の誤りのエラー要約（表示名は 1 回） | [wrong-format.webm](../../assets/demo/bolt-09/wrong-format.webm){:target="_blank"} |
|  |  | ほかの項目の誤りで、選んだ書類をもう一度選ぶよう求める | [reselect-documents.webm](../../assets/demo/bolt-09/reselect-documents.webm){:target="_blank"} |
| 10 | 根拠付き見積りの提示（US-03 AC1〜AC3） | 審査を確定して見積りを算出・社内承認・提示し、荷主の詳細に見積りが出る | [present-quotation.webm](../../assets/demo/bolt-10/present-quotation.webm){:target="_blank"} |
|  |  | 料金明細を入れずに算出するとエラー要約が出て入力が残る | [quotation-error-summary.webm](../../assets/demo/bolt-10/quotation-error-summary.webm){:target="_blank"} |
| 11 | 見積りの失効と置換（US-03 AC4・AC5） | 提示した見積りからキー操作だけで再見積りし、受付一覧の見積提示済みから新しい見積りを開き、旧版の置換済みと荷主の案内を確かめる | [requote-quotation.webm](../../assets/demo/bolt-11/requote-quotation.webm){:target="_blank"} |
|  |  | 有効期限を過ぎた承認待ちの見積りは失効と示され、提示できず再見積りの操作がある | [expired-quotation.webm](../../assets/demo/bolt-11/expired-quotation.webm){:target="_blank"} |
| 12 | 詳細経路設計へ進む回答（US-24 AC1） | 荷主が C-04 からキー操作だけで C-05 を開いて詳細経路設計へ進み、経路設計中（A 社の対応待ち）を確かめ、営業が受付一覧の経路設計中から見積りを読み取り専用で開く | [request-route-design.webm](../../assets/demo/bolt-12/request-route-design.webm){:target="_blank"} |
|  |  | 有効期限を過ぎた見積りの回答の画面を開くと、理由が示されて見積依頼の詳細に戻り、回答の入口がない | [expired-response.webm](../../assets/demo/bolt-12/expired-response.webm){:target="_blank"} |
| 14 | password によるログインと session（US-18 の一部） | 荷主担当者がログインし、荷主のホームとナビとヘッダーを確かめ、社内の受付一覧の URL を直接開くと権限なしになる | [shipper-login.webm](../../assets/demo/bolt-14/shipper-login.webm){:target="_blank"} |
|  |  | 営業担当者がログインし、社内のナビとヘッダーを確かめ、荷主の画面の URL を直接開くと権限なしになる | [staff-login.webm](../../assets/demo/bolt-14/staff-login.webm){:target="_blank"} |
|  |  | 誤った password でログインしようとすると、どれが誤りかを示さない文言が出て、メールアドレスだけが残る | [wrong-password.webm](../../assets/demo/bolt-14/wrong-password.webm){:target="_blank"} |
| 15 | dev プロファイルによる Heroku のデモ環境（技術タスク） | 公開の URL で荷主担当者がログインして見積依頼を提出し、営業担当者が受付一覧から開いて審査を確定し、荷主の画面は権限なしになる（`demoVideo` ではなく、公開の URL を Playwright で録画した。`demoVideo` が消さないよう `docs/assets/heroku-demo` に置く） | [submit-review-on-heroku.webm](../../assets/heroku-demo/bolt-15/submit-review-on-heroku.webm){:target="_blank"} |
| 62 | 本予約の前の輸送要求の条件の変更 | 見積りの提示の後にキー操作だけで目的地を変更すると、版 2 が審査中になり見積り 1 は無効と示される | [change-quoted-request.webm](../../assets/demo/bolt-62/change-quoted-request.webm){:target="_blank"} |
| 63 | 本予約の前の見積依頼の取下げ | キー操作だけで理由を付けて取り下げると取下げ済みになり、見積り 1 は無効と示される | [withdraw-quoted-request.webm](../../assets/demo/bolt-63/withdraw-quoted-request.webm){:target="_blank"} |
| 64 | 本予約の後の変更・取消しの申請 | キー操作だけで取消しを申請すると予約は確定済みのまま営業の承認待ちになり、社内に示される | [request-cancellation.webm](../../assets/demo/bolt-64/request-cancellation.webm){:target="_blank"} |
| 65 | 取消しの申請の営業の承認 | キー操作だけで取消しを承認すると予約は取消済みになり、荷主に判断と理由が示される | [approve-cancellation.webm](../../assets/demo/bolt-65/approve-cancellation.webm){:target="_blank"} |
| 65-1 | 変更の申請の営業の承認 | キー操作だけで料金に影響する変更を承認すると予約は変更中になり、荷主に必要な対応が示される | [approve-change.webm](../../assets/demo/bolt-65-1/approve-change.webm){:target="_blank"} |
| 66 | 集荷の後の変更・取消しの引き継ぎ | 荷主がキー操作だけで集荷の後の取消しを依頼すると受付番号が示され、社内は有人案件を開ける | [hand-over-cancellation.webm](../../assets/demo/bolt-66/hand-over-cancellation.webm){:target="_blank"} |
| 66-1 | 追跡の画面の取消済み | 取消しを承認した予約は、荷主の予約一覧と追跡の照会と社内の追跡の画面で取消済みと示される | [cancelled-tracking.webm](../../assets/demo/bolt-66-1/cancelled-tracking.webm){:target="_blank"} |
| 67 | 古い版からの申請の拒否 | 申請の画面を開いた後に集荷が記録されると古い画面からの申請は断られ、送り直すと引き継がれる | [refuse-stale-request.webm](../../assets/demo/bolt-67/refuse-stale-request.webm){:target="_blank"} |
| 68 | 監査証跡の照会 | 営業担当者の権限のない照会は拒まれ、監査担当者は今日の監査証跡でその試行を確かめられる | [audit-trail.webm](../../assets/demo/bolt-68/audit-trail.webm){:target="_blank"} |

### 進捗サマリー

| 週 | 計画 SP | 実績 SP | 達成率 |
| :--- | ---: | ---: | ---: |
| W1 | 6 | 6 | 100% |
| W2 | 8 | 7 | 88% |
| W3 | 10 | 11 | 110% |
| W4 | 11 | 11 | 100% |
| W5 | 11 | 9 | 82% |
| W6 | 12 | 12 | 100% |
| W7 | 10 | 10 | 100% |
| W8 | 8 | 8 | 100% |
| W9 | 15 | 15 | 100% |
| W10 | 0 | 0 | — |
| W11 | 11 | 8 | 73% |
| **累計** | **102** | **97** | **95%** |

### フェーズ進捗

| フェーズ | 内容 | SP | 完了 SP | 状態 |
| :--- | :--- | ---: | ---: | :--- |
| Release 0.1 | 最初の縦の流れ（W1〜W4） | 35 | 35 | 完了（2026-10-10） |
| Release 1.0 | パイロット準備完了（W5〜W10） | 54 | 54 | 機能は完了（W5〜W10。W10 は一部完了。リリース条件の一部は未達で、タグは未） |
| Release 1.1 | 本格展開前（W11〜W14） | 37 | 37 | 完了（2026-12-16。US-17 の残り 3 SP を W14 の後に締めた。[リリース完了報告書](release_report-1_1.md)は承認済み 2026-12-16） |
| Release 1.2 | パイロット開始の準備（Bolt 111〜124。AWS は準備だけ） | — | — | 全 Bolt 完了（2026-12-26。イメージの HIGH・CRITICAL 0 件は未達。[リリース完了報告書](release_report-1_2.md)は未承認） |

### リリース完了報告書

| リリース | 報告書 | 状態 |
| :--- | :--- | :--- |
| Release 0.1 | [Release 0.1 リリース完了報告書](release_report-0_1.md) | 作成済み（2026-10-10） |
| Release 1.0 | [Release 1.0 リリース完了報告書](release_report-1_0.md)（ソフトウェアの機能は揃った。リリース条件の一部とパイロット開始の条件が未達。タグは未） | 作成済み（2026-11-16。承認済み） |
| Release 1.1 | [Release 1.1 リリース完了報告書](release_report-1_1.md)（37 SP をすべて終えた。取りやめ後の経路版の食い違いなど、人に諮る判断 5 件と、Release 1.0 の未達の条件が残る。タグは未） | 作成済み（2026-12-16。承認済み） |
| Release 1.2 | [Release 1.2 リリース完了報告書](release_report-1_2.md)（パイロット開始の準備。業務の判断 D-199〜D-205 の実装、依存・性能・脆弱性・支援技術の手元の確認をした。イメージの HIGH・CRITICAL 0 件と AWS が要る条件が残る。タグは未） | 作成済み（2026-12-26。未承認） |

### 週の計画

| 週 | 計画 | 状態 |
| :--- | :--- | :--- |
| W8 | [W8 計画](iteration_plan-W8.md)（技術 Bolt にも分単位の見積りを付けた 17 本。稼働 4 日との比較） | 承認済み（2026-11-13） |
| W9 | [W9 計画](iteration_plan-W9.md)（19 本。Bolt の番号は単位ごとに 41〜48。稼働 5 日の 114%）、[W9 完了報告書](iteration_report-W9.md)（[W9 週全体レビュー](../../review/cargo-tracker/w9_review_20261115.md)） | 完了（2026-11-15 に締めた。完了報告書は承認済み 2026-11-27） |
| W10 | [W10 計画](iteration_plan-W10.md)（17 本。Bolt の番号は単位ごとに 49〜56。SP 0 の運用準備。AWS はコードと検証まで）、[W10 完了報告書](iteration_report-W10.md) | 一部完了（報告書は承認済み 2026-11-16。残りは Release 1.1 の頭へ） |
| W10-1 | [W10-1 計画](iteration_plan-W10-1.md)（W10 の持ち越しのうち、実環境なしで進められるコードの返済 8 本）、[締めの報告](bolt_56-1_plan.md) | 8 本を実施（2026-11-27）。締めの報告は承認済み（2026-11-28） |
| W11 | [W11 計画](iteration_plan-W11.md)（8 本。Bolt の番号は 62〜69。US-05・US-17 の 11 SP。稼働 5 日の 54%） | 一部完了（2026-11-30。8 / 11 SP。[W11 完了報告書](iteration_report-W11.md)は承認済み 2026-12-01） |
| W12 | [W12 計画](iteration_plan-W12.md)（10 本。Bolt の番号は 60・73〜81。US-13・US-15 の 10 SP。稼働 5 日の 69%） | 完了（2026-12-03。10 / 10 SP。[W12 完了報告書](iteration_report-W12.md)は承認済み 2026-12-03） |
| W13 | [W13 計画](iteration_plan-W13.md)（7 本。Bolt の番号は 82〜87 と 84-1。US-08 の 8 SP と、W12 から持ち越した安全の直し。稼働 5 日の 43%） | 実施済み（2026-12-05。完了報告書は承認済み） |
| W14 | [W14 計画](iteration_plan-W14.md)（7 本。Bolt の番号は 88〜94。US-19・US-10 の 8 SP と、W13 のレビューの H-3・H-9 の直し。稼働 4 日の 69%） | 計画は承認済み（2026-12-05） |

### 週の完了報告書

| 週 | 報告書 | 状態 |
| :--- | :--- | :--- |
| W6 | [W6 完了報告書](iteration_report-W6.md)（[W6 横断レビュー](../../review/cargo-tracker/w6_review_20261102.md)） | 作成済み・承認済み（2026-11-02） |
| W7 | [W7 完了報告書](iteration_report-W7.md)（週全体のコードレビューを含む） | 作成済み・承認済み（2026-11-13） |
| W8 | [W8 完了報告書](iteration_report-W8.md)（[W8 週全体レビュー](../../review/cargo-tracker/w8_review_20261114.md)、[確認の場の依頼の一覧](confirmation_requests-W8.md)） | 作成済み・**人が承認**（2026-11-14）。Issue #20・#21 はクローズ済み。確認の場の開催は未（人の予定。未回答のまま完了とすることを人が決めた） |
| W9 | [W9 完了報告書](iteration_report-W9.md)（[W9 週全体レビュー](../../review/cargo-tracker/w9_review_20261115.md)） | 作成済み（承認済み 2026-11-27） |
| W10 | [W10 完了報告書](iteration_report-W10.md)（一部完了。持ち越し H-1〜H-11。[W10 週全体レビュー](../../review/cargo-tracker/w10_review_20261116.md)は承認の後に実施） | 作成済み（承認済み 2026-11-16） |
| W11 | [W11 完了報告書](iteration_report-W11.md)（一部完了。US-05 を締め、US-17 は一部。[W11 週全体レビュー](../../review/cargo-tracker/w11_review_20261130.md)） | 作成済み・承認済み（2026-12-01） |
| W12 | [W12 完了報告書](iteration_report-W12.md)（完了。10 / 10 SP。[W12 週全体レビュー](../../review/cargo-tracker/w12_review_20261202.md)。H-1・H-2・H-8 は W13 の最初の Bolt へ） | 作成済み・承認済み（2026-12-03） |
| W13 | [W13 完了報告書](iteration_report-W13.md)（承認済み 2026-12-05。8 / 8 SP。[W13 週全体レビュー](../../review/cargo-tracker/w13_review_20261205.md)） | stable |
| W14 | [W14 完了報告書](iteration_report-W14.md)（承認済み 2026-12-07。8 / 8 SP。[W14 週全体レビュー](../../review/cargo-tracker/w14_review_20261206.md)） | stable |

## 補足

- 実ドキュメントを追加したら、この一覧を更新します。
- 週の実績は [リリース計画](release_plan.md) の進捗状況を正とします。
* [Bolt 23b 終了報告 - 本予約の確定の画面（US-04 AC1・AC2、#10）](./bolt_23b_report.md) - 23b 回目の Bolt の終了報告。S-02 の予約の確定待ちの表、S-09 本予約の確定（画面そのものを確認の領域にする）、S-24 予約の詳細の最小の表示を作り、見積りの公開 API の照会を業務番号と見積り番号に改めた（ADR-016 の改訂）。/goal で止まらなかった承認ゲート、開発レビューの対応（承認の後に失効した見積りの再見積りの行き止まりほか）、既知の課題を記録する。
* [Bolt 24 終了報告 - 本予約の確定の再送と重複確定の防止（US-04 AC4、B-INV-03・B-INV-11、#10）](./bolt_24_report.md) - 24 回目の Bolt の終了報告。本予約の確定にコマンド ID と処理済みコマンドを足し、同じ要求の再送には最初の結果を、同じ見積りの別の確定には既存の追跡番号を返し、確定済みの判定を見積りの照会より前に置いた。/goal で止まらなかった承認ゲート、スキーマの承認、開発レビューの対応、人に諮る設計の判断（ADR-001 の例外、追記専用と保持期間）、既知の課題を記録する。
* [Bolt 31c 計画 - 回復コードによるログインと password の段の主体の型](./bolt_31c_plan.md)
* [Bolt 31d 計画 - 認証の部品の守りの直し（照合の 3 値、暗号のパッケージ、特性テスト、スパイクの削除）](./bolt_31d_plan.md) - W5 の 8 本目の Bolt の計画。Bolt 31・31b・31c から送った構造の直しのうち守りに関わるものを片づける。TOTP の照合の結果（一致・再利用・不一致）をドメインに寄せ、暗号の部品を identity.infrastructure.crypto に分けて層の規則 D-5 の認証の例外を入口だけに狭め、FACTOR_* の ArchUnit の空振り・全 URL の見張り・ログの平文の見張り・枠組みの特性テストを足し、スパイクを本体のテストとの対応を確かめてから消す。画面は変えない。
* [Bolt 32 計画 - ログインのロック（US-18 AC3）](./bolt_32_plan.md) - W5 の 9 本目の Bolt の計画。password・TOTP・回復コードの失敗が 5 回続いたら 15 分ロックする（US-18 AC3、IA-INV-03）。失敗の数え方と監査記録をアプリケーションのサービスで 1 つのトランザクションにまとめ（ADR-012 の見直しの 5、IA-INV-08）、ロック中も誤りと同じ応答にして存在を漏らさない（AC2）。Bolt 31d から送った例外の親の型と、実装の誤りは 500 の端から端までの確かめも入れる。AC6 と見直しの 3 は Bolt 32c。
* [Bolt 32 終了報告 - ログインのロック（US-18 AC3）](./bolt_32_report.md) - 誤りを合わせて 5 回でロックし、ロック中も誤りと同じ応答と予告にした。数え方と監査記録は LoginAttemptService の 1 つのトランザクション。入口の誤りの扱いを統合テストと特性テストで固定した。計画からの逸脱（ロックの読み出しの DB の誤りは 500）と、画面の文言・監査の書き込みの置き場所の提案を承認の議題に置く。
* [Bolt 32c 計画 - request ごとの利用者の確かめ（US-18 AC6）](./bolt_32c_plan.md) - W5 の 10 本目の Bolt の計画。利用停止・所属企業の無効化・権限の取消しを既存の session の次の request から反映する（US-18 AC6、IA-INV-04、SEC-12 の役割と利用状態の分）。request ごとに利用者・役割・企業を 1 回の SQL で読み、アプリケーションのサービスが判定して主体を作り直す（ADR-012 の見直しの 3）。止められた利用者の session は捨てて A-03 に送り SESSION_REVOKED を記録し、取り消した役割の URL は A-04 にする。31d から送った低の指摘とテストの整理は Bolt 32d。
* [Bolt 32c 終了報告 - request ごとの利用者の確かめ（US-18 AC6）](./bolt_32c_report.md) - 認証済みの request ごとに利用者・役割・企業を 1 回の SQL で読み、主体を作り直すようにした。止められた利用者は session を捨てて A-03 と SESSION_REVOKED、取り消した役割の URL は A-04。開発レビューで静的な資源でも読んでいたことを直した。A-03 の文言とロックの扱いを承認の議題に置く。
* [Bolt 32d 計画 - 認証の部品の低の指摘とテストの整理](./bolt_32d_plan.md) - W5 の 11 本目の Bolt の計画。Base32 の不正な長さを失敗へ倒し、identity の合成ルートの組み立て方を規則にそろえ、統合テストの共通の時計の設定と spy の基底で Spring のコンテキストを減らし、テストの補助の共通化・同時の待ちの判定・dev のテストの刻みの境界・8 時間の起点の値と監査の順・ロックのシナリオの axe を直す。
* [Bolt 32d 終了報告 - 認証の部品の低の指摘とテストの整理](./bolt_32d_report.md) - Base32 の不正な形を失敗へ倒し、identity の合成ルートの規則を見張りで守り、統合テストの時計と spy を共通にして Spring のコンテキストを 50 から 42 に減らした。同時の待ちを PostgreSQL のロックの待ちで判定する。合成ルートの dev の例外と開発レビューで強めたことを承認の議題に置く。
* [Bolt 32b 計画 - session の失効の警告と延長（ACC-06）](./bolt_32b_plan.md) - W5 の 12 本目の Bolt の計画。ログインした画面で無操作 30 分の失効の 5 分前に警告し、画面を移らずに延長できるようにする。8 時間の上限も 5 分前に警告し（延長はできない）、警告の時刻をタブの間でそろえる。入力の保持と開いていた画面への復帰は Bolt 32e に分ける。
* [Bolt 32b 終了報告 - session の失効の警告と延長（ACC-06）](./bolt_32b_report.md) - ログインした画面で無操作 30 分の失効の 5 分前に警告し、画面を移らずに延長できるようにした。8 時間の上限も 5 分前に警告し、警告の時刻をタブの間でそろえ、期限を過ぎたら画面を移らずに案内を出す。支援技術の手動確認と、8 時間の警告の時刻・A-03 の文言の扱いを承認の議題に置く。
* [Bolt 32e 計画 - 失効の後に開いていた画面へ戻す（ACC-06）](./bolt_32e_plan.md) - W5 の 13 本目の Bolt の計画。無操作 30 分と 8 時間の上限で失効した後、もう一度ログインすると開いていた画面へ戻す。失効を見つけたときに開いていた画面の要求を新しい session に覚え、警告の期限の到来の案内のリンクは開いていた画面を開き直す。入力の保持は Bolt 32f。
* [Bolt 32e 終了報告 - 失効の後に開いていた画面へ戻す（ACC-06）](./bolt_32e_report.md) - 無操作 30 分と 8 時間の上限で失効した後、もう一度ログインすると GET で開いていた業務の画面に戻るようにした。失効の扱いを invalidSessionStrategy に替え、認証コードの誤りと password の段の失効では覚えた要求を持ち越す。警告の案内のリンクは戻り先を開き直す。
* [Bolt 32f 計画 - 失効の時の入力の保持（ACC-06）](./bolt_32f_plan.md) - W5 の 14 本目の Bolt の計画。失効の時に送信していない入力をブラウザのそのタブに「入力の控え」として写し、同じ利用者が同じ画面に戻ったら自動で戻して知らせる。送信が公開の画面で拒まれたら、ログインし直した後の画面に案内を出す。案内のリンクの語を「画面を開き直す」にし、ADR-005 の例外として記録する。
* [Bolt 32f 終了報告 - 失効の時の入力の保持（ACC-06）](./bolt_32f_report.md) - 失効の時に送信していない入力をブラウザのそのタブ（sessionStorage）に控え、同じ利用者が同じ画面に戻ったら戻すようにした。送信が拒まれたらログインし直した後の画面に案内を出す。開発レビューで拒まれた印を画面ごとの明示に変え、文言を直した。支援技術の手動確認は人が済ませた。
* [Bolt 33 計画 - 通知モジュールの新設と password の再設定の依頼（US-18 AC8 の前半）](./bolt_33_plan.md) - W5 の 15 本目の Bolt の計画。通知モジュールを最小に新設し（送信の公開 API、送信の記録、SMTP と dev のログに出す送信）、A-01 の「password を忘れた場合」から A-05 で依頼すると、1 回だけ使える 30 分のリンクを登録メールアドレスへ送る（登録の有無を示さない）。A-06 は Bolt 33a。
* [Bolt 33 終了報告 - 通知モジュールの新設と password の再設定の依頼（US-18 AC8 の前半）](./bolt_33_report.md) - 通知モジュールを新設し、A-05 で依頼するとコミットの後に 1 回だけ使える 30 分のリンクを送るようにした（登録の有無を示さない、平文を残さない）。開発レビューで、ポートの置き場所の規則、SMTP のタイムアウトと at-least-once、仮の A-06、W10 に送る残り（#49）を人が決めた。
* [Bolt 33a 計画 - password の再設定（A-06。US-18 AC8 の後半）](./bolt_33a_plan.md) - W5 の 16 本目の Bolt の計画。リンクを開くとトークンを session に移してトークンのない URL の A-06 で新しい password を設定する（SEC-04・SEC-05）。設定したら session をすべて失効させ、A-01 に戻してログインし直す。
* [Bolt 33a 終了報告 - password の再設定（A-06。US-18 AC8 の後半）](./bolt_33a_report.md) - リンクを開くとトークンの ID だけを session に置いて A-06 へ移し、新しい password を設定するとトークンを 1 回だけ使い、コミットの後にその利用者の session をすべて失効させた。開発レビューで session の ID の変更と、今の session を捨てる順序を決めた。
* [Bolt 33b 計画 - 回復コードによる TOTP の再登録（US-18 AC9）と #13 のクローズ](./bolt_33b_plan.md) - W5 の 17 本目の Bolt の計画。回復コードでログインしたら A-08 へ導いて認証アプリを再登録し（後にもできる）、秘密を置き換えて回復コードを発行し直し、ほかの session を失効させる。マニュアル 2.1 を 2 段階のログインに書き直し、#13 をクローズする。
* [Bolt 33b 終了報告 - 回復コードによる TOTP の再登録（US-18 AC9）と #13 のクローズ](./bolt_33b_report.md) - 回復コードでログインしたら A-08 へ導き、読んだ秘密のままのときだけ TOTP の秘密を置き換えて回復コードを発行し直し、ほかの session を失効させた。開発レビューで印に 15 分の期限を付けた。
* [Bolt 33c 計画 - session の属性の名前と期間の置き場所の整理（振る舞いの変わらない直し）](./bolt_33c_plan.md) - W5 の 18 本目の Bolt の計画。認証の入口と画面に 2 つの定数で持っていた session の属性の名前と URL を application 層の SessionKeys に、期間を domain の SessionPolicy に寄せ、覚えた要求の属性の名前を共有する。TOTP の部品の整理は 33d。
* [Bolt 33c 終了報告 - session の属性の名前と期間の置き場所の整理（振る舞いの変わらない直し）](./bolt_33c_report.md) - session の属性の名前と URL を SessionKeys に、期間を SessionPolicy に寄せ、規則の例外を 1 つ足してふるまいを持たないことを見張った。覚えた要求は Bean にせず名前だけを共有した。
* [Bolt 33d 計画 - TOTP と回復コードの部品の整理（振る舞いの変わらない直し）](./bolt_33d_plan.md) - W5 の 19 本目の Bolt の計画。TOTP の桁数・アルゴリズムの定数を 1 か所にし、QR コードの SVG の組み立てを秘密の発行から分け、回復コードの形の知識を RecoveryCode に寄せ、normalize の戻り値を値オブジェクトにし、A-07 と A-08 で重複していた途中の暗号文を使い続ける処理と回復コード 10 個の発行を小さな部品に切り出す。振る舞いは変えない。認証の入口と期限の直しは 33e に分ける。
* [Bolt 33d 終了報告 - TOTP と回復コードの部品の整理（振る舞いの変わらない直し）](./bolt_33d_report.md) - TOTP の桁数とアルゴリズムを 1 か所にし、QR の SVG を分け、回復コードの形の知識を NormalizedRecoveryCode に寄せ、A-07 と A-08 の重複を小さな部品で共有した。振る舞いは変えていない。
* [Bolt 33e 計画 - 認証の入口と session の型と期限の整理（振る舞いの変わらない直し）](./bolt_33e_plan.md) - W5 の 20 本目の Bolt の計画。認証の結果のトークンに経路を持たせ、残す session の ID を値オブジェクトにし、期限の判定を SessionPolicy に寄せ、画面だけが使う属性の名前の値を固定する。画面と回復コードと文書の直しは 33f。
* [Bolt 33e 終了報告 - 認証の入口と session の型と期限の整理（振る舞いの変わらない直し）](./bolt_33e_report.md) - 期限の判定を SessionPolicy に寄せ、残す session の ID を SessionId にし、回復コードの経路を認証の結果のトークンが transient の欄で持つようにした。振る舞いは変えていない。
* [Bolt 33f 計画 - 期間の表示と回復コードの型と session の URL の整理（振る舞いの変わらない直し）](./bolt_33f_plan.md) - W5 の 21 本目の Bolt の計画。期限の時刻を SessionPolicy.deadline にまとめ、テンプレートの「15 分」「8 時間」を SessionPolicy から描き、回復コードの生成のポートを NormalizedRecoveryCode で受け、SessionKeys から URL を別のクラスに分ける。
* [Bolt 33f 終了報告 - 期間の表示と回復コードの型と session の URL の整理（振る舞いの変わらない直し）](./bolt_33f_report.md) - 期限の時刻を SessionPolicy.deadline に寄せ、テンプレートの期間を SessionPolicy から描き、URL を SessionPaths に分け、回復コードの生成のポートを値で受けるようにした。振る舞いと表示は変えていない。
* [Bolt 33e 計画 - 認証の入口と session の型と期限の整理（振る舞いの変わらない直し）](./bolt_33e_plan.md) - W5 の 20 本目の Bolt の計画。認証の結果のトークンに経路（TOTP か回復コードか）を持たせて request の属性での受け渡しをやめ、revokeOthers が残す session の ID を値オブジェクトにし、「ちょうどの時刻は期限切れ」の判定を SessionPolicy に寄せ、画面だけが使う属性の名前 2 つの値をテストで固定する。振る舞いは変えない。テンプレートの期間の数値、回復コードの生成のポートの型、ADR-012 の URL の記述は 33f に分ける。
* [Bolt 33f 計画 - 期間の表示と回復コードの型と session の URL の整理（振る舞いの変わらない直し）](./bolt_33f_plan.md) - W5 の 21 本目の Bolt の計画。期限の時刻を SessionPolicy.deadline にまとめ、テンプレートに直書きした「15 分」「8 時間」を SessionPolicy から描き、回復コードの生成のポートと RecoveryCode.issueSet を NormalizedRecoveryCode で受け、SessionKeys から URL 2 つを同じパッケージの別のクラスに分けて ADR-012 を直す。振る舞いと表示は変えない。
* [Bolt 33f 終了報告 - 期間の表示と回復コードの型と session の URL の整理（振る舞いの変わらない直し）](./bolt_33f_report.md) - W5 の 21 本目の Bolt の終了報告。期限の時刻を SessionPolicy.deadline に寄せ、期間の汎用の書式 DurationDisplay.length を足し、テンプレート 6 か所の「15 分」「8 時間」を SessionPolicy から描き、URL を SessionKeys から SessionPaths に分け（password の再設定の URL も寄せた）、回復コードの生成のポートと issueSet を NormalizedRecoveryCode で受けるようにした。振る舞いと表示は変えていない。
* [Bolt 34b 終了報告 - システム管理者の管理範囲と範囲外の試行の記録（US-16 の一部）](./bolt_34b_report.md) - W5 の 23 本目の Bolt の終了報告。システム管理者は user_assignment（COMPANY）で割り当てた企業の利用者だけを一覧・詳細・役割の変更で扱え、範囲外は存在しない利用者と同じ 404 になる。役割の変更の試行は確定の POST でだけ ADMIN_SCOPE_DENIED に記録する（開発レビューで GET の記録をやめた）。共通の 404 の画面を足した。
* [Bolt 34f 終了報告 - S-20 の画面の構造（振る舞いの変わらない直し）](./bolt_34f_report.md)
* [Bolt 35 終了報告 - 本予約の確定の不足条件と特殊貨物（US-04 AC3・AC5）](./bolt_35_report.md) - W5 の 28 本目の Bolt の終了報告。本予約の確定（S-09）で不足条件をまとめて示し（AC3）、特殊貨物を含む見積りの確定を予約の規則 BookableCargoPolicy で拒んで、S-09 を開いたときから MVP の対象外と手動の窓口を示す（AC5、B-INV-04）。特殊貨物の見積りは見積りの側の受入テストのステップで提出の規則を通さずに置き、予約は本物の公開 API を通して確かめた。開発レビューの後に、拒んだ結果を画面に渡す形、S-09 のエラー要約へのフォーカス、表の文言を直した。
* [Bolt 35b 終了報告 - 承認の後に失効した見積りの再見積り（D-85。ドメインと業務ルール層）](./bolt_35b_report.md) - W5 の 29 本目の Bolt の終了報告。荷主の承認の後に有効期限を過ぎた見積りを再見積りできるようにし、新しい見積りは旧版の経路版・荷主の詳細経路設計の回答・経路方針を引き継いで、社内承認して提示すると荷主承認待ちに直行する。荷主が再承認すれば新しい見積りで本予約を確定できる。開発レビューの後に、引き継ぐ経路方針を旧版の値にし、判定・照合・引き継ぎ・置き換えを旧版の 1 つの操作にまとめた。スキーマは変えていない。
* [Bolt 35b2 終了報告 - 再見積りの提示で輸送要求を荷主承認待ちへ戻す（D-85。DE-24 と順序の守り）](./bolt_35b2_report.md) - W5 の 30 本目の Bolt の終了報告。荷主の承認の後に失効した見積りを再見積りして提示したら、DE-24 で輸送要求を予約待ちから荷主承認待ちへ戻す。届く順の入れ替わりは、輸送要求を読んでから見積りを読む順と、DE-04・DE-24 の listener が進めなくても書く楽観ロックで守り、置換済み・失効の見積りの DE-21・DE-04 は進めない（ADR-018）。差し込みのテストをメモリの実装と PostgreSQL で確かめた。スキーマは変えていない。
* [Bolt 35c 終了報告 - 承認の後に失効した見積りの再見積りを社内の画面から操作する（D-85。S-02・S-04）](./bolt_35c_report.md) - W5 の 31 本目の Bolt の終了報告。荷主の承認の後に有効期限を過ぎた見積りを、営業担当者が受付一覧（S-02）の予約の確定待ちの表から再見積りし、引き継ぐ経路方針と経路版を読み取り専用で確かめ、算出した見積り 2 を同じ表から開いて社内承認して提示できるようにした。再見積りできるかの判定はドメインの規則 RequotePolicy にまとめ、ボタン・GET・POST が同じ理由を示す。マニュアル 6・7 章・付録 B を直し、キャプチャを撮った。スキーマは変えていない。
* [Bolt 37f3 終了報告 - 「区間」の語のそろえ](./bolt_37f3_report.md) - W6 の 17 本目の Bolt の終了報告。荷主の追跡の照会の結果（C-10）の予定の行を「航海 V100、JPTYO から KRPUS」にし（社内の S-12 は区間のまま）、共通の部品の経路の表の読み上げの名前を「確定した経路の航海（…）」にした。マニュアル 4・5 章・用語集（区間は社内の語）と 05 章のキャプチャを直した。スキーマは変えていない。
* [Bolt 38 終了報告 - S-20 の前の直し](./bolt_38_report.md) - W6 の 18 本目の Bolt の終了報告。S-20 の利用者の詳細のエラー要約を共通部品の形（要約へのフォーカス、「表示名: 文言」で群の最初の選択肢へのリンク、誤りのある群の aria-invalid、欄のない利用者への拒否はリンクしない）にし、停止の理由の誤りの文言を選択肢を示す文にし、役割の確定の POST の版を範囲の判定の後に解釈するようにした。詳細に操作を足す手順を決めた。スキーマは変えていない。
* [Bolt 38b 終了報告 - 利用者の登録の判定と、招待のトークンの用途](./bolt_38b_report.md) - W6 の 19 本目の Bolt の終了報告。利用者の登録の判定（役割なし・監督の役割・企業の種類・職務分離）と承認の値からだけ作る口を足し、再設定のトークンに用途（再設定 30 分・利用者の招待 24 時間）の列を足し、繰り返しの依頼の抑えを再設定の発行だけで数える形にした。役割 0 件の守りを利用者のコンストラクターの 1 か所にした（#50）。見える振る舞いは変えていない。
* [Bolt 38b2 終了報告 - 利用者の登録のサービスと監査](./bolt_38b2_report.md) - W6 の 20 本目の Bolt の終了報告。システム管理者が管理範囲の企業に利用者を登録するサービス（判定の順、使えないハッシュ、付与した操作者付きの役割、監査 USER_REGISTERED、範囲外の企業への試行の記録）を作り、ログインの道の try を狭めた。画面はなく、見える振る舞いは変えていない。
* [Bolt 38b2b 終了報告 - 利用者の招待のメール（通知の側）と範囲外の企業の記録の規則](./bolt_38b2b_report.md)
* [Bolt 38b2c 計画 - 利用者の招待の発行（identity の側）と、招待の用途の規則](./bolt_38b2c_plan.md)
* [Bolt 38b2c 終了報告 - 利用者の招待の発行（identity の側）と、招待の用途の規則](./bolt_38b2c_report.md)
* [Bolt 38b3 計画 - 登録の画面の下ごしらえ（表示名の規則と、登録できる企業の照会）](./bolt_38b3_plan.md)
* [Bolt 38b3 終了報告 - 登録の画面の下ごしらえ（表示名の規則と、登録できる企業の照会）](./bolt_38b3_report.md)
* [Bolt 38b3b 計画 - S-20 の利用者の登録の画面](./bolt_38b3b_plan.md)
* [Bolt 38b3b 終了報告 - S-20 の利用者の登録の画面](./bolt_38b3b_report.md)
* [Bolt 38b4 計画 - A-06 の初回の設定の出し分けと、登録から A-07 までの受入シナリオ](./bolt_38b4_plan.md)
* [Bolt 38b4 終了報告 - A-06 の初回の設定の出し分けと、登録から A-07 までの受入シナリオ](./bolt_38b4_report.md)
* [Bolt 38c 計画 - S-20 のログインの資格（ロックの解除と管理者による TOTP の解除）](./bolt_38c_plan.md)
* [Bolt 38g 計画 - 経路設計と追跡の担当範囲の絞り込みと、US-16 の締め](./bolt_38g_plan.md)
* [Bolt 38g 終了報告 - 経路設計と追跡の担当範囲の絞り込みと、US-16 の締め](./bolt_38g_report.md)
* [Bolt 38h 計画 - W6 の返済（案件の出口の案内、担当企業の付け忘れ、担当範囲のテストのそろえ、マニュアルの追従）](./bolt_38h_plan.md)
* [Bolt 39 計画 - 外部データのコンテキストの骨格（構造、規則、payload の保存のポート、仮の CSV の解析）](./bolt_39_plan.md)
* [Bolt 39a2 計画 - 外部原本の保存の DB の実装（原本の表、独立したトランザクション、層別の許可リスト）](./bolt_39a2_plan.md)
* [Bolt 39a3 計画 - 外部データの残りの 6 表（情報源・取込・外部原本・受信記録・判断・採用値）と改名](./bolt_39a3_plan.md)
* [Bolt 39b 計画 - 外部原本の取込と分類（採用・重複・隔離）と情報源の照会](./bolt_39b_plan.md)
* [Bolt 39b2 計画 - 形式の誤りの隔離（ファイル・行・閉じ忘れ・文字コード）と件数の突き合わせ](./bolt_39b2_plan.md)
* [Bolt 39b2b 計画 - 値の列（航海・主要実績）の検証と写しを守るテスト](./bolt_39b2b_plan.md)
* [Bolt 39b3 計画 - 採用値と DE-12・DE-13・DE-14 の発行](./bolt_39b3_plan.md)
* [Bolt 39b3b 計画 - 外部原本の採否の監査と層の規則の汎用化](./bolt_39b3b_plan.md)
* [Bolt 39b4 計画 - 外部原本の取込の性能（PERF-06）と量・接続の計測](./bolt_39b4_plan.md)
* [Bolt 39c 計画 - S-16 外部データの取込の画面（選択・取込・分類別の件数・認可とナビゲーション）](./bolt_39c_plan.md)
* [Bolt 39c2 計画 - S-16 取り込めない送信を理由ごとに示す（情報源の拒否・上限を超えるファイル・413）](./bolt_39c2_plan.md)
* [Bolt 39c3 計画 - S-16 取り込んだファイルの隔離の理由を行の順に示す（受信記録の行の範囲の列）](./bolt_39c3_plan.md)
* [Bolt 39c4 計画 - S-16 取込全体の要確認（取り込めなかった部分）を示す](./bolt_39c4_plan.md)
* [Bolt 39d 計画 - S-17 判断を待つ隔離の一覧（すべての隔離と S-16 からの入口）](./bolt_39d_plan.md)
* [Bolt 39d2 計画 - S-17 で隔離を却下する（判断の記録・判断のイベントと監査）](./bolt_39d2_plan.md)
* [Bolt 39d2b 計画 - S-17 で 1 つの取込の形式の誤りをまとめて却下する（件数が減ったときの示し方・ページ送り）](./bolt_39d2b_plan.md)
* [Bolt 39d3 計画 - S-17 の判断の画面で内容の違う原本の受け取った値とこの外部版の採用値を比べる（受信記録の値の列）](./bolt_39d3_plan.md)
* [Bolt 39d3c 計画 - S-17 の判断の画面で主要実績の内容の違う原本の値を比べ、値を読めない隔離も却下で片付けられる](./bolt_39d3c_plan.md)
* [Bolt 39d3b 計画 - S-17 で航海の内容の違う原本の隔離を採用する](./bolt_39d3b_plan.md)
* [Bolt 39d3b2 計画 - S-17 で主要実績の内容の違う原本の隔離を採用し、採用できない隔離の理由を示す](./bolt_39d3b2_plan.md)
* [Bolt 39d4 計画 - 判断の後に送り直された原本を業務の決まりどおりに分類し、直して送り直す道を示す](./bolt_39d4_plan.md)
* [Bolt 39e 計画 - 採用した航海の値を経路設計の航海に書き、候補の算出と確定で使う](./bolt_39e_plan.md)
* [Bolt 39e2 計画 - 確定の照合を情報版と区間の予定の組にし、見本の航海を分ける](./bolt_39e2_plan.md)
* [Bolt 39f 計画 - 航海の更新から確定した経路を評価する入口をつなぎ、2 度寄る航海の寄港の位置を持たせる](./bolt_39f_plan.md)
* [Bolt 39e2 終了報告 - 確定のときに情報版と区間の予定の組で照合し、見本の航海を分ける](./bolt_39e2_report.md)
* [Bolt 39f2 計画 - 算出の後に古くなった候補を S-06 で示し、再算出を促す](./bolt_39f2_plan.md)
* [Bolt 39g 計画 - 採用した主要実績を追跡の下書きとして受け、順の規則と取消済み・完了後を決める](./bolt_39g_plan.md)
* [Bolt 39gb 計画 - 下書きの候補を判定して示し、追跡管理者が候補を採用する](./bolt_39gb_plan.md)
* [Bolt 39gb 終了報告 - 下書きの候補を判定して示し、追跡管理者が候補を採用する](./bolt_39gb_report.md)
* [Bolt 39gc 計画 - 時系列に反する実績を確認中にし、DE-18 を出し、手入力の取消済み・完了後を決める](./bolt_39gc_plan.md)
* [Bolt 39gc 終了報告 - 時系列に反する実績を確認中にし、DE-18 を出し、手入力の取消済み・完了後を決める](./bolt_39gc_report.md)
* [Bolt 39g2 計画 - 集荷の採用と引渡しの確認を予約の公開 API で予約に返し、追加する実績の選び方を直す](./bolt_39g2_plan.md)
* [Bolt 39g2 終了報告 - 集荷の採用と引渡しの確認を予約の公開 API で予約に返し、追加する実績の選び方を直す](./bolt_39g2_report.md)
* [Bolt 39g3 計画 - 採用した実績で最新の到着見込みを動かし、最終取得時刻を示す](./bolt_39g3_plan.md)
* [Bolt 39g3 終了報告 - 採用した実績で最新の到着見込みを動かし、最終取得時刻を示す](./bolt_39g3_report.md)
* [Bolt 39g4 計画 - 次の予定の実績が届かない追跡を鮮度超過として示す](./bolt_39g4_plan.md)
* [Bolt 39g4 終了報告 - 次の予定の実績が届かない追跡を鮮度超過として示す](./bolt_39g4_report.md)
* [Bolt 39g4b 計画 - 最後の区間の航海の到着予定で最新の到着見込みを動かす](./bolt_39g4b_plan.md)
* [Bolt 39g4b 終了報告 - 最後の区間の航海の到着予定で最新の到着見込みを動かす](./bolt_39g4b_report.md)
* [Bolt 39g4c 計画 - 最新の到着見込みの根拠を S-12 に 1 行で示す](./bolt_39g4c_plan.md)
* [Bolt 39g4c 終了報告 - 最新の到着見込みの根拠を S-12 に 1 行で示す](./bolt_39g4c_report.md)
* [Bolt 39h 計画 - 版の逆転と既存の採用値との矛盾を取込で差異に分類する](./bolt_39h_plan.md)
* [Bolt 39h 終了報告 - 版の逆転と既存の採用値との矛盾を取込で差異に分類する](./bolt_39h_report.md)
* [Bolt 39h2 計画 - S-17 で差異を一覧に出して却下する](./bolt_39h2_plan.md)
* [Bolt 39h2 終了報告 - S-17 で差異を一覧に出して却下する](./bolt_39h2_report.md)
* [Bolt 39h3 計画 - 判断の画面で外部版をまたいで比べ、古い外部版の隔離の採用を警告する](./bolt_39h3_plan.md)
* [Bolt 39h3 終了報告 - 判断の画面で外部版をまたいで比べ、古い外部版の隔離の採用を警告する](./bolt_39h3_report.md)
* [Bolt 39h4 計画 - US-14 を締める（G-06 の欠落・矛盾、受入条件の照合の表、W7 のデモの動画、#18 のクローズ）](./bolt_39h4_plan.md)
* [Bolt 39h4 終了報告 - US-14 を締める（G-06 の欠落・差異、受入条件の照合の表、W7 のデモの動画）](./bolt_39h4_report.md)
* [Bolt 39i 計画 - 経路設計の貨物種別で候補を除外し、除外理由の閾値を区分ごとの型と列にする](./bolt_39i_plan.md)
* [Bolt 39i 終了報告 - 経路設計の貨物種別で候補を除外し、除外理由の閾値を区分ごとの型と列にする](./bolt_39i_report.md)
* [Bolt 40 終了報告 - H2TrackingRecordLockTest のばらつきと PERF-06 の行 21 の競合を調べて直す](./bolt_40_report.md)
* [Bolt 40-1 終了報告 - W7 週全体レビューの返済（M1・M3・M6・M7）](./bolt_40-1_report.md)
* [Bolt 40-2 計画 - 版の逆転の隔離の採用を DE-29 と監査の要約に残す（M5）](./bolt_40-2_plan.md)
* [Bolt 40-2 終了報告 - 版の逆転の隔離の採用を DE-29 と監査の要約に残す（M5）](./bolt_40-2_report.md)
* [Bolt 40-3 計画 - 確認の場の結果の反映（回答待ちの件を未回答のまま台帳に残す）](./bolt_40-3_plan.md)
* [Bolt 40-3 終了報告 - 確認の場の結果の反映（回答待ちの件を未回答のまま台帳に残す）](./bolt_40-3_report.md)
* [確認の場の依頼の一覧（W8 の締め。台帳 D-124・D-130〜D-162）](./confirmation_requests-W8.md)
* [Bolt 40-4 計画 - 営業日カレンダーと受領・回答期限の計算（SC-INV-04）](./bolt_40-4_plan.md)
* [Bolt 40-4 終了報告 - 営業日カレンダーと受領・回答期限の計算（SC-INV-04）](./bolt_40-4_report.md)
* [Bolt 40-5 計画 - 有人案件の集約（ドメインだけ）](./bolt_40-5_plan.md)
* [Bolt 40-5 終了報告 - 有人案件の集約（ドメインだけ）](./bolt_40-5_report.md)
* [Bolt 40-6 計画 - 有人案件の保存（4 表・受付番号の採番・リポジトリ）](./bolt_40-6_plan.md)
* [Bolt 40-6 終了報告 - 有人案件の保存（4 表・受付番号の採番・リポジトリ）](./bolt_40-6_report.md)
* [Bolt 40-7 計画 - 有人案件の起票と受領のコマンド（認可）](./bolt_40-7_plan.md)
* [Bolt 40-7 終了報告 - 有人案件の起票と受領のコマンド（認可）](./bolt_40-7_report.md)
* [Bolt 40-8 計画 - 有人案件の進捗・回答・終結・再開のコマンド（認可）](./bolt_40-8_plan.md)
* [Bolt 40-8 終了報告 - 有人案件の進捗・回答・終結・再開のコマンド（認可）](./bolt_40-8_report.md)
* [Bolt 40-9 計画 - 受領期限の超過の判定と依頼元への表示（escalation）](./bolt_40-9_plan.md)
* [Bolt 40-9 終了報告 - 受領期限の超過の判定と依頼元への表示（escalation）](./bolt_40-9_report.md)
* [Bolt 40-10 計画 - カスタマーサポートの照会（S-11・S-12 の照会のみ）と「同じ値」の結果の文](./bolt_40-10_plan.md)
* [Bolt 40-10 終了報告 - カスタマーサポートの照会（S-11・S-12 の照会のみ）と「同じ値」の結果の文](./bolt_40-10_report.md)
* [Bolt 40-11 計画 - 有人案件の一覧（S-14）と詳細・受領（S-15）](./bolt_40-11_plan.md)
* [Bolt 40-11 終了報告 - 有人案件の一覧（S-14）と詳細・受領（S-15）](./bolt_40-11_report.md)
* [Bolt 40-12 計画 - 有人案件の進捗・回答・終結・再開の操作（S-15）と上位対応中の表示](./bolt_40-12_plan.md)
* [Bolt 40-12 終了報告 - 有人案件の進捗・回答・終結・再開の操作（S-15）と上位対応中の表示](./bolt_40-12_report.md)
* [Bolt 40-13 計画 - 拒否した主要実績から有人例外案件を起票（T-INV-04）](./bolt_40-13_plan.md)
* [Bolt 40-13 終了報告 - 拒否した主要実績から有人例外案件を起票（T-INV-04）](./bolt_40-13_report.md)
* [Bolt 40-14 計画 - 候補なし・外部データの欠落の理由の表示と有人案件への引き継ぎ（UC-06 3a）](./bolt_40-14_plan.md)
* [Bolt 40-14 終了報告 - 候補なし・外部データの欠落の理由の表示と有人案件への引き継ぎ（UC-06 3a）](./bolt_40-14_report.md)
* [Bolt 40-15 計画 - 照会の記録（S-23）と有人案件への引き継ぎ（US-11 AC2）](./bolt_40-15_plan.md)
* [Bolt 40-15 終了報告 - 照会の記録（S-23）と有人案件への引き継ぎ（US-11 AC2）](./bolt_40-15_report.md)
* [Bolt 40-16 計画 - W8 の受入条件の照合とマニュアル・動画の総点検（US-11・US-20 を締める）](./bolt_40-16_plan.md)
* [Bolt 40-16 終了報告 - W8 の受入条件の照合とマニュアル・動画の総点検（US-11・US-20 を締める）](./bolt_40-16_report.md)
* [Bolt 40-17 計画 - W8 の週全体レビューの指摘 A・B・C・D を直す](./bolt_40-17_plan.md)
* [Bolt 40-17 終了報告 - W8 の週全体レビューの指摘 A・B・C・D を直す](./bolt_40-17_report.md)
* [Bolt 40-18 計画 - 詳細の認可の統一とシステム起票の分離](./bolt_40-18_plan.md)
* [Bolt 40-18 終了報告 - 詳細の認可の統一とシステム起票の分離](./bolt_40-18_report.md)
* [Bolt 41 計画 - 有人案件の操作の拒否をドメインの専用の例外で区別する](./bolt_41_plan.md)
* [Bolt 41 終了報告 - 有人案件の操作の拒否をドメインの専用の例外で区別する](./bolt_41_report.md)
* [Bolt 42 計画 - 荷主向けの問い合わせの認可（他社の閲覧の試行の記録）](./bolt_42_plan.md)
* [Bolt 42 終了報告 - 荷主向けの問い合わせの認可（他社の閲覧の試行の記録）](./bolt_42_report.md)
* [Bolt 42-1 計画 - 顧客 Web の追跡照会の自動記録（IR-INV-01）と case_number の索引](./bolt_42-1_plan.md)
* [Bolt 42-1 終了報告 - 顧客 Web の追跡照会の自動記録（IR-INV-01）と case_number の索引](./bolt_42-1_report.md)
* [Bolt 42-2 計画 - 荷主の問い合わせ一覧（C-14）](./bolt_42-2_plan.md)
* [Bolt 42-2 終了報告 - 荷主の問い合わせ一覧（C-14）](./bolt_42-2_report.md)
* [Bolt 42-3 計画 - 荷主の問い合わせの詳細と再開の依頼（C-15。US-23 を締める）](./bolt_42-3_plan.md)
* [Bolt 42-3 終了報告 - 荷主の問い合わせの詳細と再開の依頼（C-15。US-23 を締める）](./bolt_42-3_report.md)
* [Bolt 43 計画 - 荷主への業務の通知の基盤（US-22）](./bolt_43_plan.md)
* [Bolt 43 終了報告 - 荷主への業務の通知の基盤（US-22）](./bolt_43_report.md)
* [Bolt 43-1 計画 - 4 つの契機の通知（US-22 AC1）](./bolt_43-1_plan.md)
* [Bolt 43-1 終了報告 - 4 つの契機の通知（US-22 AC1）](./bolt_43-1_report.md)
* [Bolt 43-2 計画 - 見積りの有効期限の 24 時間前の通知（US-22 AC2）](./bolt_43-2_plan.md)
* [Bolt 43-2 終了報告 - 見積りの有効期限の 24 時間前の通知（US-22 AC2）](./bolt_43-2_report.md)
* [Bolt 43-3 計画 - 荷主の通知一覧（C-16。US-22 を締める）](./bolt_43-3_plan.md)
* [Bolt 43-3 終了報告 - 荷主の通知一覧（C-16。US-22 を締める）](./bolt_43-3_report.md)
* [Bolt 45 計画 - 別企業の荷主情報での提出の拒否（US-01 AC3）](./bolt_45_plan.md)
* [Bolt 45 終了報告 - 別企業の荷主情報での提出の拒否（US-01 AC3）](./bolt_45_report.md)
* [Bolt 45-1 計画 - 過去の見積依頼の複製（US-01 AC5。US-01 を締める）](./bolt_45-1_plan.md)
* [Bolt 45-1 終了報告 - 過去の見積依頼の複製（US-01 AC5。US-01 を締める）](./bolt_45-1_report.md)
* [Bolt 47 計画 - 追跡の照会の確認中・鮮度超過のお知らせ（US-09 AC2・AC3）](./bolt_47_plan.md)
* [Bolt 47 終了報告 - 追跡の照会の確認中・鮮度超過のお知らせ（US-09 AC2・AC3）](./bolt_47_report.md)
* [Bolt 46 計画 - 荷主の見積りの辞退（US-24 AC2。D-86・ADR-018 の見直し）](./bolt_46_plan.md)
* [Bolt 46 終了報告 - 荷主の見積りの辞退（US-24 AC2。D-86・ADR-018 の見直し）](./bolt_46_report.md)
* [Bolt 46-1 計画 - 見積りの条件の相談（US-24 AC3。US-24 を締める）](./bolt_46-1_plan.md)
* [Bolt 46-1 終了報告 - 見積りの条件の相談（US-24 AC3。US-24 を締める）](./bolt_46-1_report.md)
* [Bolt 44 計画 - KPI-02 の記録（US-21 AC2・AC3）](./bolt_44_plan.md)
* [Bolt 44 終了報告 - KPI-02 の記録（US-21 AC2・AC3）](./bolt_44_report.md)
* [Bolt 44-1 計画 - 週次の KPI の照会（US-21 AC4）](./bolt_44-1_plan.md)
* [Bolt 44-1 終了報告 - 週次の KPI の照会（US-21 AC4）](./bolt_44-1_report.md)
* [Bolt 44-2 計画 - 基準値の登録と比較（US-21 AC5。US-21 を締める）](./bolt_44-2_plan.md)
* [Bolt 44-2 終了報告 - 基準値の登録と比較（US-21 AC5。US-21 を締める）](./bolt_44-2_report.md)
* [Bolt 48 計画 - W9 の締め](./bolt_48_plan.md)
* [Bolt 48 終了報告 - W9 の締め](./bolt_48_report.md)
* [Bolt 48-1 計画 - 辞退した見積りの輸送要求を辞退で終了にする](./bolt_48-1_plan.md)
* [Bolt 48-1 終了報告 - 辞退した見積りの輸送要求を辞退で終了にする](./bolt_48-1_report.md)
* [W9 完了報告書](./iteration_report-W9.md)
* [W10-1 計画 - W10 の持ち越しのうち、実環境なしで進められるコードの返済](./iteration_plan-W10-1.md) - W10 の持ち越しのうち、AWS の実環境なしで進められるコードの返済（運用の警告、未完了の配信と取込がない日の検知、メンテナンス表示、通知の再送、Terraform の PR 検査、締め）の 8 本の Bolt 計画。
* [Bolt 57・57-1 計画と報告 - 運用の警告の宛先とログの印](./bolt_57_plan.md) - W10-1 計画の Bolt 57・57-1（技術、SP 0）。
* [Bolt 57-2 計画と報告 - 未完了のイベント配信の検知（OBS-03）](./bolt_57-2_plan.md) - W10-1 計画の Bolt 57-2（技術、SP 0）。
* [Bolt 59 計画と報告 - メンテナンス表示](./bolt_59_plan.md) - W10-1 計画の Bolt 59（技術、SP 0）。
* [Bolt 58 計画と報告 - 取込がない日の検知（FRS-04）](./bolt_58_plan.md) - W10-1 計画の Bolt 58（技術、SP 0）。
* [Bolt 61 計画と報告 - 失敗した荷主への通知の再送](./bolt_61_plan.md) - W10-1 計画の Bolt 61（技術、SP 0。
* [Bolt 52-2 計画と報告 - Terraform の PR 検査](./bolt_52-2_plan.md) - W10-1 計画の Bolt 52-2（技術、SP 0）。
* [Bolt 79 計画 - 復旧照合の差異の確認と完了](./bolt_79_plan.md) - W12 の Bolt 79（US-15 AC4。差異の確認と復旧照合の完了）の計画。差異の対応の記録、完了の条件、作り直しの禁止、画面の流れの、承認が要る判断を含む。
* [Bolt 60 計画 - 必要書類のウイルス検査（ADR-022）](./bolt_60_plan.md) - W12 の Bolt 60（技術、SP 0。ADR-022 の実装）の計画。AWS の仕様と費用の確認結果、書類の検査の状態と開けない制御、S3 のアダプター、Terraform、人が用意するものの、承認が要る判断を含む。
* [Bolt 81 計画 - 承認待ちの申請を予約ごとに 1 件に DB で縛る](./bolt_81_plan.md) - W12 の Bolt 81（技術、SP 0。W11 週全体レビューの M-15）の計画。PostgreSQL の部分一意索引、既存データの重複の確認、振る舞いを変えない判断を含む。
* [Bolt 80 計画 - W12 の締め](./bolt_80_plan.md) - W12 の Bolt 80（技術、SP 0）の計画。週全体のレビュー、品質ゲート、SonarQube、デモ動画 4 本、完了条件の照合、完了報告書（ふりかえりを含む）、判定・動画・直しの扱い・push の範囲の、承認が要る判断を含む。
* [Bolt 82 計画 - 起動時の守りの環境判定と、新しい表の削除禁止、検査ロールの権限](./bolt_82_plan.md) - W13 の最初の Bolt の下書き（W12 では実施しない。2026-12-03、人の指示）。W12 週全体レビューの H-1・H-2・H-8 を直す。環境の判定の方式、スキーマ、Terraform の権限、ADR の、承認が要る判断を含む。
* [Bolt 83 計画 - 再設計要の経路について再設計を始める（US-08 AC3）](./bolt_83_plan.md) - W13 の 2 本目。US-08 AC3。route_version に新旧関係と再設計条件の列を足し、S-08 の入口を作る。完了（2026-12-03。報告は承認済み）。
* [Bolt 84 計画 - 未実行区間だけで新候補を算出し、新しい経路版を確定する（US-08 AC2・AC1 の経路設計側）](./bolt_84_plan.md) - W13 の 3 本目。実行済みの区間を変えず未実行区間だけで新候補を算出し、変更根拠つきで確定して旧版を旧版にする。見積り・予約・追跡への割当ては Bolt 84-1。実装を終えた（2026-12-03。報告は承認済み）。
* [Bolt 84-1 計画 - 新しい経路版を見積りへ割り当て直す（US-08 AC1 の見積り側）](./bolt_84-1_plan.md) - W13 の 4 本目。承認済みの見積りは荷主の再承認を要する。予約は 84-2、追跡は 84-3。計画は承認済み（2026-12-03）。
* [Bolt 84-2 計画 - 確定済みの予約へ新しい経路版を新しい予約版で割り当てる（US-08 AC1 の予約側）](./bolt_84-2_plan.md) - W13 の 5 本目。予約確定済みの見積りは経路を差し替え、荷主の承認は残す。計画は承認済み（2026-12-04）。実装済み・報告は承認済み
* [Bolt 84-3 計画 - 追跡の予定を新しい経路版の未実行区間に置き換える（US-08 AC1 の追跡側）](./bolt_84-3_plan.md) - W13 の 6 本目。実行済みの区間と実績は残し、当初の到着予定は新しい経路版に更新する。計画は承認済み（2026-12-04）。実装済み・報告は承認済み
* [Bolt 85 計画 - 実行可能な新候補がないとき旧版と影響範囲を保持して有人へ引き継ぐ（US-08 AC4 と US-08 の完了）](./bolt_85_plan.md) - W13 の 7 本目。再設計であること・前の経路版・影響する追跡番号を有人案件に載せ、優先度を高にする。Golden G-05 と US-08 の照合表を足す。完了（2026-12-04）。US-08 の 8 SP を数えた
* [Bolt 86 計画 - PostgreSQL の並行テストと移行の版の重複検査（W12 の C-1・C-6）](./bolt_86_plan.md) - W13 の 8 本目。停止の復旧と手動情報の登録などの重なりを実 PostgreSQL で固定し、Flyway の版の重複を CI で止める。完了（2026-12-05）
* [Bolt 87 計画 - W13 の締め](./bolt_87_plan.md) - W13 の 9 本目。週全体のレビュー、品質ゲートと SonarQube、マニュアルの確認、週の完了報告書。計画は承認済み（2026-12-05）
* [Bolt 89 計画 - 古い案内の直しと境界値の受入（W13 の H-9・C-1）](./bolt_89_plan.md) - W14 の 2 本目（完了 2026-12-05）。再設計要の見積りに残る「新しい見積依頼を出すよう案内」を、期限内（再設計で直る）と期限後・出発済み（従来どおり）で分けて直し、境界値と DE-34・DE-07 の処理順の受入を足す。
* [Bolt 90 計画 - 荷受人の招待の発行と参照許可の表（US-19 AC1・AC3・AC5・AC6）](./bolt_90_plan.md) - W14 の 3 本目（計画は承認済み 2026-12-05。コミット済み 3138aa4a34）。荷主担当者が予約の詳細から荷受人を招待する。予約の荷受人と一致する相手だけに発行し、重複と未登録は発行しない。access_grant の表を作る。
* [Bolt 91 計画 - 荷受人への招待メール（日英）と招待の受諾（US-19 AC2・AC7）](./bolt_91_plan.md) - W14 の 4 本目（実装完了、結果の承認待ち 2026-12-06）。招待の発行のあと、荷受人企業の利用者へ日英併記のメールを送り、本人として認証済みの荷受人が C-12 で受諾する。荷受人の役割（`CONSIGNEE`、9 つ目）と参照許可の両方を要る。
* [Bolt 92 計画 - 荷受人の参照許可の取消し（US-19 AC4）](./bolt_92_plan.md) - W14 の 5 本目（完了 2026-12-06）。荷主担当者が C-09 から招待中・受諾済みの許可を取り消し、取消しの直後から既存の session でも荷受人が参照できないようにする（IA-INV-06）。US-19 を締める。
* [Bolt 93 計画 - 荷受人の追跡照会（US-10）](./bolt_93_plan.md) - W14 の 6 本目（完了 2026-12-06）。荷受人が C-11 で追跡番号を入力し、受諾済みの許可がある予約の 4 項目だけを見る。許可のない予約と取消し後の試行は開示せず記録し、確認中・鮮度超過の案内を日英併記で示す。US-10 を締める。
* [Bolt 88 計画 - 再設計の追従を拒否されたとき有人案件を起票する（W13 の H-3）](./bolt_88_plan.md) - W14 の 1 本目（完了 2026-12-05）。予約・追跡・見積りが新しい経路版を受けなかったとき、警告のログだけで終えず有人案件を起票する。
* [Bolt 94 計画 - W14 の締め（週全体のレビュー・品質ゲート・SonarQube・マニュアルの確認・完了報告書）](./bolt_94_plan.md) - W14 の 7 本目（完了 2026-12-06。技術、SP 0）の計画。closing-iteration の標準の手順をすべて行う。Bolt 88〜93 をまたぐ週全体の開発レビュー、最新の develop での品質ゲートと SonarQube の流し直し、マニュアルの確認、別ファイルの週の完了報告書、ふりかえり、同期まで。
* [Bolt 95 計画 - Release 1.0 の必須 A（WAF の流量制限、dev プロファイルの確認手順、ランブック）](./bolt_95_plan.md) - 技術の Bolt（SP 0）。期限 2026-12-11。完了 2026-12-07
* [Bolt 96 計画 - H2TrackingRecordLockTest の「発行記録が両方完了する」の失敗の原因を確かめて直す](./bolt_96_plan.md) - 技術の Bolt（SP 0）。完了 2026-12-07
* [Bolt 68-1-1 計画 - 業務の重要操作の監査記録（記録のポートと、見積依頼の審査・見積りの提示）](./bolt_68-1-1_plan.md) - US-17 の残りの最初の Bolt。完了（2026-12-08）
* [Bolt 68-1-2 計画 - 業務の重要操作の監査記録（見積依頼の変更・取下げ、荷主の承認・辞退、経路の確定）](./bolt_68-1-2_plan.md) - US-17 の残りの 2 つ目の Bolt。完了（2026-12-08）
* [Bolt 68-1-3 計画 - 業務の重要操作の監査記録（予約の確定と変更・取消し、追跡の実績と訂正）](./bolt_68-1-3_plan.md) - US-17 の残りの 3 つ目の Bolt。完了（2026-12-08）
* [Bolt 68-3 計画 - 監査証跡の照会の直し（ページ送り、名前の表示、参照許可の絞り込み）](./bolt_68-3_plan.md) - US-17 の残りの 4 つ目の Bolt。完了
* [Bolt 68-2-1 計画 - 監査記録の欠落の突き合わせ（見積りと経路）](./bolt_68-2-1_plan.md) - US-17 の残りの 5 つ目の Bolt。完了
* [Bolt 68-2-2 計画 - 監査記録の欠落の突き合わせ（予約と追跡）と RB-08](./bolt_68-2-2_plan.md) - US-17 の残りの 6 つ目の Bolt。完了
* [Bolt 97 計画 - 荷主の見積依頼の一覧（C-02）をページ分割する](./bolt_97_plan.md) - SCL-04 の量で p95 14.8 秒だった荷主の運送依頼の一覧を、1 ページ 50 件のページ分割で PERF-01 に収める技術 Bolt（SP 0）の計画（#57）。
* [Bolt 98 計画 - 経路設計案件の一覧（S-05）を測り、必要ならページ分割する](./bolt_98_plan.md) - 全件を描画する社内の経路設計案件一覧（S-05）を SCL-04 の量で測り、PERF-01 を満たさなければ 1 ページ 50 件にする技術 Bolt（SP 0）の計画（#57）。
* [Bolt 99 計画 - 経路だけに影響する変更を確定して、変更中の予約を確定済みに戻す](./bolt_99_plan.md) - US-05 AC4 で変更中になった予約のうち経路だけに影響するものを、再設計の確定と営業の確定で確定済みに戻す Bolt（#56 の 1/3）の計画。
* [Bolt 100 計画 - 料金に影響する変更を再見積りと荷主の再承認で確定する](./bolt_100_plan.md) - US-05 AC4 で変更中になった予約のうち料金に影響するものを、再見積り・荷主の再承認・営業の確定で確定済みに戻す Bolt（#56 の 2/3）の計画（草案）。
* [Bolt 102 計画 - 範囲外の試行の監査記録を書く部品を 1 つにする](./bolt_102_plan.md) - #54 の W6 レビュー M-4。トランザクションの外で別のトランザクションに監査記録を書く 3 か所を 1 つの部品に寄せる内部の整理の計画（完了）。
* [Bolt 103 計画 - 登録の範囲の判定の順を 1 か所にする](./bolt_103_plan.md) - #54 の W6 レビュー M-5。`UserRegistrationService` の `judge` と `denyOutOfScope` に写された「管理者 → 企業の有無 → 管理範囲」の判定を 1 か所にする内部の整理の計画（完了）。
* [Bolt 101 計画 - 変更中の予約の取りやめと通知・追跡の予定](./bolt_101_plan.md) - US-05 AC4 の残り。変更中の予約の取りやめ、再承認が来ないときの扱い、変更中の集荷・引渡しの通知、追跡の予定の更新を通す Bolt（#56 の 3/3）の計画（草案）。
* [Bolt 104 計画 - テストの返済（W6 レビュー M-7・M-8・M-9）](./bolt_104_plan.md) - #54 のテストの項目。解消済みの M-7 を閉じ、共通の 404 の 320 px の重複（M-8）と担当企業の背景の写し（M-9）を直す（M-9 は定義を 1 つにまとめる形に縮めた）計画（完了）。
* [Bolt 105 計画 - 担当範囲外の拒否の記録を数えるテストの写しを 1 つにする](./bolt_105_plan.md) - #54 の W6 レビュー M-10。4 つの統合テストに写された `deniedOf` を共通の部品に寄せ、残りの 2 つの指摘は直さない理由を記録して閉じる計画（完了）。
* [Bolt 106 計画 - 変更を取りやめた後の経路版の食い違いの事実を確かめる](./bolt_106_plan.md) - Release 1.1 の締めのレビュー J-1（台帳 D-199）。取りやめ後に予約・追跡が旧い経路版、経路設計の案件が新しい経路版になる状態で、続く操作がどうなるかを再現するシナリオで確かめる技術 Bolt の計画（草案。製品のコードは変えない）。
* [Bolt 107 計画 - 変更を取りやめた後の経路版の食い違いを直す](./bolt_107_plan.md) - D-199 の Q-1〜3（仮の決定）のとおり、黙った Unchanged・有人案件の 2 件・取りやめた経路の流入を直す計画（完了。107-1〜107-3 に分けた）。
* [Bolt 107-3 計画 - 追跡の予定が取りやめた変更の経路版を受けないようにする](./bolt_107-3_plan.md) - D-199 の H-3b。追跡が予約の変更中かどうかを予約の公開 API で照会し、変更の承認が起こした再設計の確定を変更中のときだけ受ける計画（完了）。
* [Bolt 108 計画 - 取りやめた見積りの無効化を、前提が崩れたら例外にする](./bolt_108_plan.md) - #73（レビュー F-8）。`voidRequotedForAmendmentCancellation` が前提の崩れを黙って 0 で返す点を例外にし、取りやめごと巻き戻す計画（完了）。
* [Bolt 110 計画 - 変更中の予約の入口の構造・同期の書き込み先の ADR・点検の性能](./bolt_110_plan.md) - #74（レビュー J-6・J-7・J-8・J-10・J-11）。性質ごとに 110-1（ADR）・110-2（測定）・110-3（構造）・110-4（コメント・テスト・小さな規則）に分けて返す計画（確認ポイントは承認済み・計画は未検証）。
* [Bolt 109 計画 - 監査・予約の変更まわりのテストの穴と小さな整理](./bolt_109_plan.md) - #72（レビュー F-6・F-7・F-9・F-12）。振る舞いを変えない 109-1 と、F-9 の事実確認から入る 109-2 に分けて返す計画（完了）。
* [Bolt 108 計画 - 取りやめた見積りの無効化を、前提が崩れたら例外にする](./bolt_108_plan.md) - #73（レビュー F-8）。`voidRequotedForAmendmentCancellation` が前提の崩れを黙って 0 で返す点を例外にし、取りやめごと巻き戻す計画（完了）。
* [Bolt 111 計画 - 業務の判断の場（D-199〜D-204 とパイロット開始の条件）](./bolt_111_plan.md) - Release 1.2 の最初の Bolt。台帳の未決 D-199〜D-204 とパイロット開始の条件の責任者・期限を、推奨付きの議題にして人が決め、台帳と計画に反映する。コードは変えない。
* [Bolt 112 計画 - 依存の更新（Dependabot #60〜#67・#69・#70）](./bolt_112_plan.md) - Release 1.2 の 2 番目の Bolt。Gradle の依存と GitHub Actions の更新を develop で取り込み、公開から 2 週間たたない版は待ち、SHA で固定していないワークフローは固定する。
* [Bolt 113 計画 - Spring Boot 4.2 への更新（#68）](./bolt_113_plan.md) - Release 1.2 の 3 番目の Bolt。Spring Boot を 4.1.3 から 4.2.0 に、Spring Modulith を 2.1.1 から 2.2.0 に上げ、動きの変わる点を確かめる。
* [Bolt 114 計画 - 監査記録の DB の権限（#53）と Host の扱い（#49）の確認](./bolt_114_plan.md) - Release 1.2 の 4 番目の Bolt。監査記録の UPDATE・DELETE が DB の権限で止まることを固定し、偽の Host がアプリの応答に出るかを確かめて直す。
* [Bolt 115 計画 - 手元の性能の基準値（PERF-03、同じ追跡番号への集中、点検つきの監査の照会）](./bolt_115_plan.md) - Release 1.2 の 5 番目の Bolt。経路候補の算出、1 万行が同じ追跡番号に集中する取込、根拠を 10 倍にした監査の照会を測り、目標を超えるものは直し方を諮る。
* [Bolt 116 計画 - コンテナイメージの脆弱性を手元で調べる](./bolt_116_plan.md) - Release 1.2 の 6 番目の Bolt。本番の成果物のイメージ（runtime 段）を手元で作り、HIGH・CRITICAL の脆弱性を調べて、直すか理由を残す。
* [Bolt 117 計画 - 荷主向け・荷受人向け画面の支援技術による手動確認](./bolt_117_plan.md) - Release 1.2 の 7 番目の Bolt。#53 のスクリーンリーダー確認の 5 項目について、AI が確認表を作り、人がデモ環境で確かめ、重大な指摘を直す。
* [Bolt 118 計画 - 追跡が予約の合意と違う経路版になりうるかの事実確認（D-204）](./bolt_118_plan.md) - Release 1.2 の 8 番目の Bolt。予約が拒んだ新しい経路版で追跡が始まる、または予定が置き換わるかを、失敗する受入シナリオで確かめ、結果を D-204 に記録して直し方を諮る。
* [Bolt 118-1 計画 - 追跡の予定を予約が受けなかった経路版に置き換えない（D-204 の直し）](./bolt_118-1_plan.md) - Bolt 118 で当たった H-2 を直す。予約が変更中で新しい経路版を受けないときは追跡の予定を置き換えない（直し方 A）。
* [Bolt 119 計画 - 社内の予約の一覧（S-10）に状態の列を足し、確定できる予約を上に出す（D-202）](./bolt_119_plan.md) - 営業が変更中の予約に気づけるように、S-10 に予約の状態の列を足し、承認待ちと確定できる予約を上に出す。
* [Bolt 120 計画 - 荷主の予約の詳細に、変更の確定・取りやめの結果を出す（D-201）](./bolt_120_plan.md) - 確定（予約版 N）・取りやめ（日時）を示し、済んだ必要な対応を消す。メールと理由は足さない。スクリーンリーダーの再確認を完了条件に入れる。
* [Bolt 123 計画 - 監査の照会の期間と荷主の章のマニュアル（#75。J-9・J-12）](./bolt_123_plan.md) - 対象を指定した監査の照会だけ期間の上限を緩め、荷主の章・7.5 の分け方・10 章のキャプチャ・網羅のテストを直す。
* [Bolt 124 計画 - Release 1.2 の締めのレビューの F-1〜F-10 を直す](./bolt_124_plan.md) - 締めのレビューの「直す」指摘（マニュアル・キャプチャ・台帳・確認表・テストの穴・小さな整理）を 124-1・124-2 に分けて直す。
* [Bolt 122 計画 - 荷主の変更の中身（申請の内容と理由）を経路設計の画面に出し、制限をマニュアルに書く（D-200）](./bolt_122_plan.md) - 申請の内容と理由を再設計の画面に出す（予約の公開 API の読み取りを足す）。変更の範囲の制限をマニュアルに書く。
* [Bolt 121 計画 - 料金と経路の両方に影響する変更の荷主の画面の導線を直す（D-203）](./bolt_121_plan.md) - 承認 2 回は変えず、案内の文、再承認のリンク、取りやめの確認、必要な対応の並びを直す。
