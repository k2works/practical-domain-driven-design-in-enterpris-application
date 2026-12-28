---
type: Runbook
title: "運用タスク手順書 - cargo-tracker のステージング・本番（W10 Bolt 54）"
description: "ステージング・本番の DB 利用者の作成、権限の確認、配備前の確認、配備、戻しの運用タスク（Gulp）の使い方。未実行のコードであること、まだ作っていない運用タスクと、その理由を明記する。"
tags: [operation, runbook]
status: draft
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-23T01:10:04Z }
---

# 運用タスク手順書 - cargo-tracker のステージング・本番

ステージング・本番への操作（DB への接続、配備、戻し）は、**ここに書いたタスクだけ**で行う（CLAUDE.md「環境操作は運用手順書に従う」）。独自の一時スクリプトは作らない。設計は [Bolt 54 計画](../../development/cargo-tracker/bolt_54_plan.md)、実装は `ops/scripts/operation.js`。

> **注意: このタスクは、実際の AWS 環境に対してまだ一度も実行していない。** AWS のアカウントが未用意だからである（[ADR-020](../../adr/cargo-tracker/020-aws-account-region-environments.md)）。引数の検査・本番の確認の規則・ドライランの表示だけを、テスト（`node --test ops/scripts/operation.test.js`）と実行で確かめた。最初の実行は、必ず `--dry-run` の後に、ステージングで行う。

## 共通

- 環境は `--env staging|production`（必須）。
- 本番は `--confirm production`（環境名の打ち直し）がないと動かない。
- `--dry-run` は、実行する内容だけを表示する（何もしない）。
- 手元に AWS CLI（`aws`）、Session Manager Plugin、`psql`、`gh` が要る。
- **AWS の認証**: 運用用の IAM ロールで `aws sso login`（または同等のプロファイル）を済ませる。必要な権限は、Secrets Manager の読み取りと作成（`cargo-tracker-<env>/db/*`）、SSM の `StartSession`（踏み台への `AWS-StartPortForwardingSessionToRemoteHost`）、ECS の `DescribeServices`・`ListTaskDefinitions`・`UpdateService`。本番は MFA を必須にする（bolt_54_plan.md の D-2）。**ロールの定義はまだ Terraform に書いていない**（持ち越し H-9。アカウントの用意の後に決める）。
- **GitHub の認証**: `gh auth login` を済ませる。配備のワークフローの起動と CI の結果の読み取りに使う。
- **GitHub の Environment `production`**: 必須のレビュアーを付ける設定は、リポジトリの設定で人が行う。付いていないと、本番への昇格が承認なしで進む。配備の前に、付いていることを確かめる。
- ローカルのポート 15432 が空いていること。トンネルが残っているとタスクは失敗する（別の環境の DB につながるのを防ぐ）。
- `.env`（Git に入れない）に次を置く。値は Terraform の出力（`bastion_instance_id`・`database_endpoint`・`database_master_secret_arn`）から取る。

| 変数 | 内容 |
| :--- | :--- |
| `OPS_AWS_REGION` | リージョン（既定 `ap-northeast-1`） |
| `OPS_STAGING_BASTION_ID`・`OPS_PRODUCTION_BASTION_ID` | 踏み台の EC2 のインスタンス ID |
| `OPS_STAGING_DB_HOST`・`OPS_PRODUCTION_DB_HOST` | RDS のエンドポイント |
| `OPS_STAGING_DB_MASTER_SECRET_ARN`・`OPS_PRODUCTION_DB_MASTER_SECRET_ARN` | RDS が管理するマスターの認証情報の ARN |
| `OPS_STAGING_DB_NAME`・`OPS_PRODUCTION_DB_NAME` | DB 名（既定 `cargotracker`） |

DB への経路は、SSM Session Manager の踏み台のポートフォワードである（インバウンドなし。操作は SSM のセッションの記録に残る）。パスワードは画面とログに出さない。

## タスク

| タスク | 内容 | 変更するか |
| :--- | :--- | :--- |
| `npx gulp db:init --env staging` | DB 利用者 `cargo_tracker_app`・`cargo_tracker_migrator` を作り、アプリケーション利用者に **DB の 1 文の timeout（`statement_timeout = 5s`）**を設定し、パスワードを生成して Secrets Manager（`cargo-tracker-<env>/db/app`・`/db/migrator`）に置く。すでにあれば作らない。権限の付与は Flyway の afterMigrate のコールバックが行う（DA-02） | する（利用者の作成、Secrets Manager への登録） |
| `npx gulp admin:bootstrap --env staging --email <メール> --name <表示名> [--company-name "A 社"]` | **最初のシステム管理者**を作る（H-1）。企業（なければ OPERATOR）・利用者（使えないハッシュ）・役割 SYSTEM_ADMIN・管理範囲（自社）・監査記録（reason `INITIAL_ADMINISTRATOR`）を 1 つのトランザクションで作る（`ops/sql/admin_bootstrap.sql`。PostgreSQL で確かめた）。すでにシステム管理者がいると何もせず失敗する。**作った後、本人にログイン画面の「password を忘れた場合」から password を設定してもらい、初回のログインで TOTP を登録してもらう**（平文もハッシュも手順に出ない） | する（企業・利用者・役割・管理範囲・監査記録の作成） |
| `npx gulp external-source:resume --env staging --source-id <情報源 ID> --reason "<理由>"` | 停止中の情報源を承認済みに戻す（H-2、D-102）。状態（APPROVED・版 +1）と監査記録（`DATA_SOURCE_RESUMED`）を 1 つのトランザクションで書く（`ops/sql/external_source_resume.sql`。PostgreSQL で確かめた）。停止中でなければ失敗する。**前後に、その情報源の判断を待つ隔離の件数を S-17 で確かめる**（SQL も前の件数を表示する）。停止中に取り込んだ隔離は自動では変わらない（データ責任者が S-17 で判断する） | する（情報源の状態・監査記録） |
| `npx gulp db:grants:verify --env staging` | 追記専用の表（印 `[append-only]`）に、アプリケーション利用者の UPDATE・DELETE が付いていないかを確かめる。1 件でもあれば失敗 | しない |
| `npx gulp deploy:preflight --env staging` | 作業ツリーが clean、HEAD の CI が成功、ECS の running と desired が同じ、を確かめる | しない |
| `npx gulp deploy:release --env staging --ref develop` | 配備のワークフロー `cargo-tracker-deploy.yml` を起動する。本番（`--env production --confirm production`）は本番への昇格を含み、GitHub の Environment `production` の必須レビュアーの承認が先に要る | する（配備） |
| `npx gulp deploy:rollback --env staging` | ECS のサービスを、**イメージの違う直前の版**へ戻し、安定するまで待つ（`maintenance:on`・`off` が作った版はイメージが同じなので飛ばす。戻し先はイメージを digest で固定した版に限り、Terraform が登録しただけの版は選ばない）。メンテナンス表示は今の状態を保つ。ECS のサーキットブレーカーの自動の戻しとは別の、人が判断する戻し。**実環境では未実行** | する（配備の戻し） |
| `npx gulp maintenance:on --env staging`・`maintenance:off` | メンテナンス表示の切り替え（ADR-023。計画停止）。今のタスク定義の環境変数 `CARGOTRACKER_MAINTENANCE_ENABLED` だけを変えた版を登録して入れ替え、安定するまで待つ（イメージは変えない）。有効の間、画面の要求はすべて 503 と案内になる。ヘルスチェックは通る。**定期処理とイベントの配信は止まらず、DB への書き込みは続くことがある**。有効の間は OBS-02（5xx の割合）の警告と重大の警報が鳴る（想定どおり）。**有効の間に配備した版も表示を引き継ぐ**ので、終わったら必ず `maintenance:off` する。待ちが時間切れになっても入れ替えの依頼は受け付けられているので、再実行せずに状態を確かめる。**実環境では未実行** | する（配備） |

### 失敗したとき

| タスク | 失敗したときの対応 |
| :--- | :--- |
| `db:init` | 再実行してよい。Secrets Manager の秘密を正とし、すでにある秘密のパスワードを使い、DB の利用者はなければ作り、あればパスワードを秘密に合わせる。トンネルが開けないときは、認証（`aws sso login`）と踏み台の ID を確かめる |
| `db:grants:verify` | 失敗は、追記専用の表にアプリケーション利用者の UPDATE・DELETE が付いているという意味。**配備を止める**。Flyway の afterMigrate のコールバック（`afterMigrate__grant_app_user.sql`）が動いたかを確かめる |
| `deploy:preflight` | 失敗したら配備しない。表示された理由（未コミット、push 前、CI の失敗、ECS が不安定）を直してから再実行する |
| `deploy:release` | ワークフローが失敗したら、ECS のサーキットブレーカーが自動で前のタスク定義へ戻す。戻ったことを `deploy:preflight` で確かめる。戻らないときは `deploy:rollback` |
| `deploy:rollback` | 戻し先がないとき（タスク定義が 1 つしかない）は失敗する。その場合は、人が AWS コンソールで状況を確かめる |

## 前の版に戻せなくなるデータ（W11 の移行の後）

W11 の移行（`V20261128100000`〜`V20261130100000`）は値と列を足すだけですが、新しい版が次のデータを 1 件でも作ると、**それより前の版のアプリケーションは、そのデータを読めません。** `deploy:rollback` の前に、戻し先の版と次のデータを確かめます。当てはまるときは戻さず、直した版を配備します。移行ファイルは書き換えません（Flyway のチェックサムが変わり、適用した DB で起動の検証が失敗します）。

| でき方 | データ | 戻せない版 |
| :--- | :--- | :--- |
| 本予約の前の条件の変更や取下げで、見積りが無効になる | 状態が `VOIDED` の見積り | 無効の状態を知らない版（Bolt 62 より前） |
| 料金か経路に影響する変更の申請を承認する | 確定していない予約版 2 と、状態が `AMENDING` の予約 | 変更の承認を知らない版（Bolt 65-1 より前） |
| 集荷の後の依頼や申請を有人対応へ引き継ぐ | 状態が `ESCALATED` の申請 | 引き継ぎを知らない版（Bolt 66 より前） |

コードの読み取りによる整理で、前の版を実際に動かして確かめてはいません。デモ環境は起動のたびに作り直すメモリの DB なので、当てはまりません。

W12 の追加（Bolt 75）: **下書きを直した追跡**は、前の版（Bolt 74-1 まで）のアプリケーションでは修正の表を読まず、取り込んだ値で表示されます。直してから採用した実績は、取り込んだ値で現在状態や到着の見込みを扱います。直した値から導いて保存した到着の見込みと、取り込んだ値が合わない場合は、読み込みに失敗する可能性があります。コードの読み取りによる整理で、前の版を動かして確かめてはいません。

W12 の追加（Bolt 74-1）: **却下した訂正がある追跡**は、前の版（Bolt 73・74）のアプリケーションでは読み込みに失敗します（却下の記録を持たない却下の訂正を、型が受け付けないため）。コードの読み取りによる整理で、前の版を動かして確かめてはいません。

W12 の追加（Bolt 74。ADR-026）: **反映した訂正がある追跡**は、前の版のアプリケーションでは訂正の前の値で表示されます（読み込みの失敗にはなりませんが、荷主の追跡の照会も訂正の前の値になります）。訂正の承認で状態が「確認中」から「採用」になった実績は、前の版では採用のまま、訂正の前の値で現在状態を導き直すことがあります。コードの読み取りによる整理で、前の版を動かして確かめてはいません。

## 配備前の確認表（W7 の議題 3）
**`terraform apply` とタスク定義の版（Bolt 51-4）。** ECS のサービスが動かすタスク定義の版は Terraform の管理の外で、`apply` はサービスの版を変えない（`ignore_changes`）。`apply` がタスク定義を変えると新しい版が登録されるだけで、**サービスには次の配備（`deploy:release`）まで反映されない。** タスク定義を変える `apply` の後は、`maintenance:on`・`off` や `deploy:rollback` より先に配備する（これらは今動いている版を元に新しい版を登録することがあり、それが family の最新になると、次の配備に Terraform の変更が入らない）。`apply` の前に `plan` を読むことは変わらない。**実環境では未確認。**

**警告の配布先（W10-1 の Bolt 57）。** `terraform apply` の前に、変数 `operations_alert_emails`・`data_alert_emails`・`tracking_alert_emails` を指定する（既定値はない。値は運用責任者が決める）。SNS のメールの購読は、届いた確認のメールを承認するまで有効にならない（承認されない購読は数日で消える）。宛先を変えたときは、SNS の画面で古い購読が残っていないかを確かめる。空の一覧を指定すると、購読のないトピックができる。`apply` の後に、3 つのトピックの購読が「確認済み」であることを確かめる。

配備（`deploy:release`）の前に、人が次を確かめる。

1. `deploy:preflight` が成功する。
2. `db:grants:verify` が成功する（移行の後。追記専用の表の保護が外れていない）。
3. 確認待ちの業務の判断（台帳の D-124・D-130〜D-172。[W9 完了報告書](../../development/cargo-tracker/iteration_report-W9.md)の「人に諮る議題」と、各 Bolt の計画の【業務の判断】にある）の件数と、パイロットの前に確かめると決めたもの（D-170 の 24 時間、D-171 の週の区切り、D-166 の通知の宛先）を、業務責任者・プロダクト責任者と確かめる。
4. ステージングで主要フロー（見積依頼 → 経路 → 予約 → 追跡）が動く（受入シナリオ `@ui` をステージングへ向けて流す。環境ができてから）。
5. `/actuator/health`（管理用のポート 8081）が UP を返す。ALB のヘルスチェックが healthy になっている。
6. 本番は、ステージングで確かめたイメージの digest をそのまま昇格する（再ビルドしない）。
7. **`dev` プロファイルを持ち込まない**（#48 K-03、ADR-011 の決定 3）。
    - `apply` の前: 環境の `spring_profile`（`ops/terraform/environments/<環境>/variables.tf` の既定値。`terraform.tfvars` で上書きしていればその値）が、`dev`・`demo`・`test` でない。Terraform も、この 3 つは `plan` で拒否する。
    - 同じく、タスク定義の環境変数に `cargotracker.dev-login.*`（`CARGOTRACKER_DEVLOGIN_*`）を足していない。
    - 配備の後: ヘルスチェックが UP である。`dev` が混ざると、起動時の守り（`DevProfileGuard` など）が起動を止めるので、UP にならない。

## リリース（版・CHANGELOG・タグ）

cargo-tracker の版を上げ、CHANGELOG とタグを作る（[Bolt 71](../../development/cargo-tracker/bolt_71_plan.md)。実装は `ops/scripts/release.js`）。**配備も push もしない**（配備は上の `deploy:release`）。AWS の接続と `.env` の `OPS_*` は要らない。

> **注意: `release:patch`・`minor`・`major` は、このリポジトリではまだ一度も実行していない。** コミットとタグの部分は一時の Git リポジトリのテストで、`release:dry-run` は実際のリポジトリで確かめた。

| タスク | 内容 | 変更するか |
| :--- | :--- | :--- |
| `npx gulp release:dry-run` | 今の版、上げた後の版とタグ、CHANGELOG に足す内容を表示する | しない |
| `npx gulp release:preflight` | 品質ゲート（約 30 分。Docker が要る）。作業ツリーが clean、`develop` で `origin/develop` と一致（`git fetch` する）、運用スクリプトのテスト、`./gradlew check documentationTest uiTest bootJar`、最後にもう一度 clean と一致を確かめる | しない（ビルドの出力を除く） |
| `npx gulp release:patch`・`release:minor`・`release:major` | `release:preflight` の後に、版を書き換え、CHANGELOG に足し、その 2 ファイルだけをコミット（`chore(release): cargo-tracker vX.Y.Z`）して注釈付きのタグ `cargo-tracker-vX.Y.Z` を打つ | する（手元のコミットとタグ） |

- **版**: 正本は `apps/cargo-tracker/build.gradle` の `version`。数字の部分から上げ、`-SNAPSHOT` を付けずに書き戻す（`0.0.1-SNAPSHOT` からの minor は 0.1.0、major は 1.0.0）。リリースの後に次の `-SNAPSHOT` へは進めない。[リリース計画](../../development/cargo-tracker/release_plan.md)の Release 0.1・1.0・1.1 は、版の 0.1.0・1.0.0・1.1.0 に当てる。
- **CHANGELOG**: `apps/cargo-tracker/CHANGELOG.md`（最初のリリースで作る）。直前の `cargo-tracker-v*` のタグからの（タグがなければ全履歴の）、`apps/cargo-tracker`・`ops/terraform`・`ops/scripts/operation*.js`・`.github/workflows/cargo-tracker-*.yml` を変えたコミットのうち、`feat`・`fix`・`perf`・`build` と `!` 付き。

**実行の前に人が確かめること（タスクは検査しない）。**

1. 上げる版に対応する、リリース計画の**リリース条件**がすべて満たされている。未達があるときは実行しない。
2. `release:dry-run` の版・タグ・CHANGELOG が、意図したとおりである。
3. SonarQube の Quality Gate が PASS（`npx gulp sonar-local:check`。品質ゲートに含まれない）。

**実行の後。** コミットとタグを確かめてから、`git push origin develop cargo-tracker-vX.Y.Z` で送る（push は人の指示で行う）。リリースのコミットは `apps/cargo-tracker` を変えるので、push すると CI と `deploy-demo` が動く。

**タグの push で動くワークフロー。** `docker-publish.yml` はタグの push で、ルートの `Dockerfile`（開発用ツールのイメージ。アプリではない）をビルドして GitHub Container Registry に送る。`cargo-tracker-v*` のタグは対象から除いた（除外はテスト `release.test.js` で確かめる）。GitHub は、**タグを付けたコミットにあるワークフロー**を使う。除外を足す前のコミット（Release 0.1 の時点など）にタグを付けて push すると、除外は効かずに動く。さかのぼってタグを付けるときは、push の前に扱い（ワークフローを一時的に無効にするなど）を人が決める。**実際のタグの push では、まだ確かめていない。**

**失敗したとき。**

| 状態 | 対応 |
| :--- | :--- |
| `release:preflight` が失敗した | 何も変わっていない。表示された理由を直してから実行し直す |
| 版や CHANGELOG を書き換えた後、コミットの前に失敗した | `git status` で確かめ、`apps/cargo-tracker/build.gradle` と `CHANGELOG.md` の変更を戻してから実行し直す |
| コミットはできたが、タグがない | 内容を確かめて `git tag -a cargo-tracker-vX.Y.Z -m cargo-tracker-vX.Y.Z` を打つ |
| push の前に取りやめる | `git tag -d cargo-tracker-vX.Y.Z` でタグを消し、`git revert` でリリースのコミットを打ち消す |
| push の後に取りやめる | タグを消すかどうかは人が決める。版を戻さず、直した版を次のリリースとして出す |

## 時点復旧（RB-02）の手順（手動。草案。未訓練・未検証）

DB の論理障害・誤操作で、障害の直前の時点へ戻すときの手順。設計は [運用要件](../../design/cargo-tracker/operation.md) の RB-02、RCV-04（RTO 2 時間）、RCV-07（復旧後の照合）。**この手順の AWS CLI の記述は仕様から書いたもので、実際に実行して確かめていない。** タスク（`db:restore:pitr`・`recovery:reconcile`）はまだ作っていない（持ち越し H-6）。環境ができたら、ステージングで訓練して直す（RCV-08: 本番開始前に 1 回、その後は半年に 1 回）。

1. **書き込みを止める**: ECS の `desiredCount` を 0 にして、アプリを止める。止めた時刻を記録する。このとき OBS-10（重大）の警報が鳴る（想定どおり。関係者に先に知らせる）。**`maintenance:on` はこの手順の代わりにしない。** 止まるのは画面の要求だけで、定期処理と、起動のときのイベントの配り直しは DB に書き続ける（W10-1 の Bolt 59）。利用者には案内を別の手段で知らせる。
2. **戻す時点を決める**: 障害の直前の UTC の時刻を、監査記録とログで特定する。人が決め、運用責任者の承認を得る。
3. **別のインスタンスへ復旧する**（元のインスタンスは消さずに残す）:
   `aws rds restore-db-instance-to-point-in-time --source-db-instance-identifier cargo-tracker-<env>-db --target-db-instance-identifier cargo-tracker-<env>-db-restored --restore-time <UTC の時刻> --db-subnet-group-name cargo-tracker-<env>-db --vpc-security-group-ids <RDS のセキュリティグループ> --no-publicly-accessible`
   復旧したインスタンスが `available` になるまで待つ。
4. **中身を確かめる**: 踏み台のポートフォワードで復旧したインスタンスに入り、障害の前後の行（問題の記録が戻っているか、直前の主要な記録が残っているか）を確かめる。
5. **切り替える**: アプリのタスク定義の接続先（`SPRING_DATASOURCE_URL`）を復旧したインスタンスのエンドポイントにして配備する。**Terraform の管理から外れる**ので、切り替えの後に Terraform の状態と構成を人が揃える（`terraform import` か、元の識別子への入れ替え）。この揃え方は訓練で決める。
6. **復旧後の照合（RCV-07）**: 戻した時点より後に起きたことを、DB の外の記録（外部原本の S3、監査記録の書き出し、メールの送信の記録）と照合して再処理する。外部原本の取込は、取込の履歴にない原本を再取込する。照合の手順（`recovery:reconcile`）は設計がまだない。
7. **確認と再開**: `desiredCount` を戻し、ヘルスチェックと受入シナリオの主要フローを確かめる。利用者に再開を知らせる。
8. **記録**: 復旧した時点、所要時間（RTO と比べる）、照合の結果を残し、5 営業日以内に事後分析を行う。

**設計との差（Terraform）**: 設計は DB の自動バックアップと外部原本・監査記録の書き出しを大阪リージョンへ複製するとあるが、`ops/terraform/` にはまだ複製の設定がない（持ち越し H-9）。時点復旧の訓練の前に足す。

## 負荷テスト（k6。手元で基準値を取った。ステージングでは未実行）

画面の応答時間を、非機能要件の PERF-01（p95 1.0 秒・p99 2.0 秒）と PERF-08（同時利用者 50 名）に対して測る。スクリプトは `ops/loadtest/screens.js`（k6）。

### 手元の基準値（2026-12-11。判定ではない）

ステージングがないので、手元の Docker で測った。**この値は「ステージングで PERF-01・08 を満たした」根拠にならない**（機械、ネットワーク、データの形が違う）。

- 環境: PostgreSQL 18.6（Docker）、`dev` プロファイルのアプリ、k6（Docker。ホストと同じ機械）。dev のマイグレーションは H2 専用の関数 `formatdatetime` を使うので、PostgreSQL では `pg_catalog` に同名の関数を作って通した（リポジトリは変えていない）。
- データ: `ops/loadtest/seed_scl04.sql`（SCL-04 の量。経路設計案件の一覧を測るときは、続けて `ops/loadtest/seed_scl04_routing.sql` で経路設計案件 25,000 件を入れる。経路設計者 `route-designer@dev.cargo-tracker.example` は荷主 A・B の両方を担当する。運送依頼 25,000 件［荷主 A に 10,009 件、荷主 B に 15,003 件］、追跡記録 25,000 件、主要実績 500,000 件、予定区間 50,000 件、通知 5,000 件、照会記録 3,000 件）。アプリを通さずに SQL で入れたので、監査記録・イベントはない。
- 対象: 荷主担当者（`shipper@dev.cargo-tracker.example`）の画面。全 VU が 1 つの session を共有し、読み取りだけを行う。

| 条件 | 画面 | p95 | p99 | 失敗率 |
| :--- | :--- | ---: | ---: | ---: |
| 開発データ、50 VU・4.5 分 | 運送依頼の一覧・通知・照会（3 画面） | 38 ms | 45 ms | 0 % |
| SCL-04、50 VU・4.5 分 | 通知・照会・追跡の一覧と詳細・運送依頼の詳細（5 画面） | 225 ms | 480 ms | 0 % |
| SCL-04、5 VU・60 秒 | **運送依頼の一覧 `/customer/transport-requests`（ページ分割の前）** | **14.8 秒** | 15.6 秒 | 16.7 %（4 / 24） |
| SCL-04、5 VU・60 秒 | 運送依頼の一覧（1 頁 50 件にした後。Bolt 97、#57） | 125 ms | 173 ms | 0 %（0 / 275） |
| SCL-04（経路設計案件 25,000 件）、1 回だけ | **経路設計案件の一覧 `/staff/routing-cases`（ページ分割の前）** | **20〜24 秒**（4 回: 24.1・20.1・20.2・21.0 秒。13 MB） | — | — |
| SCL-04（同上）、5 VU・60 秒 | 経路設計案件の一覧（1 頁 50 件にした後。Bolt 98、#57） | 160 ms | 177 ms 以下（最大） | 0 %（0 / 265） |
| SCL-04 + 監査記録 17,630 件（`seed_audit_inspection.sql`）、5 VU・60 秒 | **点検つきの監査記録の照会 `/staff/audit-records`（31 日。点検の根拠は 6,000 件。約 1 % は欠落として並ぶ）**（Bolt 110-2、J-8） | 185 ms | 208 ms | 0 %（0 / 269） |
| SCL-04、50 VU・4.5 分（2026-12-19、Spring Boot 4.2。2 回目） | 通知・照会・追跡の一覧と詳細・運送依頼の詳細（5 画面） | 43 ms | 63 ms | 0 %（0 / 11,135） |
| 同上の起動直後の 1 回目 | 同上 | 116 ms | 1.47 秒 | 0 %（0 / 10,660） |
| 根拠 5,800 件、5 VU・60 秒（2026-12-19） | 点検つきの監査記録の照会（31 日） | 241 ms（起動直後 301 ms） | 277 ms（起動直後 505 ms） | 0 %（0 / 266） |
| **根拠 58,960 件（監査記録 70,342 件）**、5 VU・60 秒を 2 回（2026-12-19） | 同上 | 0.97〜1.02 秒 | 1.54〜2.13 秒 | 0 %（0 / 406） |

点検つきの S-21 の条件（Bolt 110-2）: 監査担当者（`auditor@dev.cargo-tracker.example`）の session。`seed_scl04.sql` の後に `ops/loadtest/seed_audit_inspection.sql` を流し、`cargotracker.audit.completeness-start`（環境変数 `CARGOTRACKER_AUDIT_COMPLETENESS_START`）を `2026-11-01T00:00:00Z` にして起動した。`PATHS` は `/staff/audit-records?from=<30 日前>&to=<今日>`。**根拠は人の登録の実績（追跡）だけで、予約・見積り・経路の根拠は空**。1 回のレスポンスは約 130 KB。1 回目は 353 ms、続く値は 137〜172 ms。根拠を 10 倍にするには、`seed_scl04.sql` の後、`seed_audit_inspection.sql` の前に `ops/loadtest/seed_audit_inspection_10x.sql` を流す（Bolt 115。90 日より前の実績の登録の時刻を直近へ移す）。10 倍では k6 の閾値（PERF-01）の前後になり、2 回とも閾値の超過で終わった。時間の内訳は調べていない。

**運送依頼の一覧は目標を大きく超える**。荷主 A の 10,009 件をページ分割せずに全件描画し、1 回のレスポンスが約 3 MB になる（1 回だけの測定で 9〜10 秒）。失敗した 4 件は原因を特定していない（ログに `spring_session_attributes_pk` の一意制約違反があり、同じ session への並列の書き込みの競合が疑わしい。実際の利用では 1 利用者が 1 session なので起きない可能性がある）。切り分けでは、DB の照会は 2 本で合計 12 ms で、残りは Java の組み立てと画面の描画だった。1 頁 50 件にして（[Bolt 97](../../development/cargo-tracker/bolt_97_plan.md)）p95 125 ms になり、失敗も出なくなった。

### 手順

1. `SESSION` の値を取る。手元の dev 利用者は `node ops/loadtest/session.mjs <BASE_URL> <メール> <password> <TOTP の秘密>`（password と TOTP でログインして値だけを出す。同じ 30 秒の窓のコードは再利用できないので、続けて取ると次の窓まで待つ）。ステージングは、人がブラウザでログインして Cookie `SESSION` の値を控える（実在の利用者の秘密をコマンドラインに載せない）。
2. 少ない VU で試す: `k6 run --vus 2 --duration 30s -e BASE_URL=https://<ステージング> -e SESSION_COOKIE=<値> ops/loadtest/screens.js`（`--vus`・`--duration` は `stages` を上書きする。手元で Docker の k6 を使うときは `docker run --rm -v "<ops/loadtest>:/scripts:ro" grafana/k6 run ... /scripts/screens.js`、`BASE_URL` は `http://host.docker.internal:<port>`）。
3. 結果（p95・p99・失敗率）を残してから、既定の 50 VU の設定で流す。対象の画面は環境変数 `PATHS`（カンマ区切り）で変える。
4. 読み取りだけを行う。**本番には向けない**（スクリプトは URL に `production` を含むと拒否する）。

### 測れていないもの（持ち越し H-5）

- PERF-02（部分更新）: 今の画面には htmx などの部分更新も一覧の絞り込みもない。状態の更新は POST（PRG）で、スクリプトは読み取り専用。測るなら書き込みのシナリオ（CSRF と session の扱いを含む）を足す。
- PERF-03（経路候補の算出）は `performanceTest`（`RouteCandidatePerformanceTest`）で測る。手元の p95 1.30 秒（2026-12-19）。実際の航路の形での値は未測定。
- PERF-04・05、同時の取込に要る接続のプールの大きさ、PERF-07 の「対象 1 件」に絞った照会。取込（PERF-06）と、同じ追跡番号に 1 万行が集中する取込（`ConcentratedMilestonePerformanceTest`）は `performanceTest` が別にある。
- 社内の画面（`/staff`）のうち、経路設計案件の一覧（S-05）と点検つきの監査記録の照会（S-21）は測った（上の表）。S-21 は、予約・見積り・経路の根拠を持つ実運用の形（パイロットの件数）では未測定。ほかの社内の画面（営業の受付一覧、追跡の一覧など）は未測定。別の役割の session で、`PATHS` を変えて測る。

## イメージの脆弱性の確認（Trivy。手元。本番の脆弱性スキャンの代わりではない）

手元でビルドしたイメージを、Trivy の Docker イメージで調べる。導入するものはない。CI にはまだ組み込んでいない（SEC-18 は提案のまま）。

1. 土台を最新にしてビルドする: `docker build --pull --target runtime --tag ct-scan:runtime apps/cargo-tracker`（`demo` は `--target demo`）。
2. 調べる: `docker run --rm -v //var/run/docker.sock:/var/run/docker.sock aquasec/trivy:0.76.2 image --skip-version-check --severity HIGH,CRITICAL ct-scan:runtime`（Git Bash の書き方。PowerShell は `//var/run/docker.sock` のまま動く。JSON が要るときは `--format json --output <ファイル>` とボリュームを足す）。脆弱性の DB は実行のたびに取得する（イメージの中身は送らない）。
3. 結果の見方: OS のパッケージ（`os-pkgs`）、Java の jar（`jar`）、イメージの中の Go の実行ファイル（`gobinary`）に分かれる。「直った版」の欄がある行は、土台の更新か依存の更新で直せる。
4. 使い終わったら、自分で作ったタグ（`ct-scan:*`）を `docker rmi` で消す。

### 手元の結果（2026-12-23。Bolt 116）

条件: Trivy 0.76.2、脆弱性の DB は 2026-12-22 19:13 UTC の版、土台は `eclipse-temurin:25-jre`（`sha256:daac5882d913…`、2026-12-02 作成。取り直した直後）、`runtime` のイメージ `sha256:215435d63b04…`。`demo` は `runtime` と同じ 12 行（H2 の分の増えはない）。

HIGH・CRITICAL は 8 件の脆弱性（12 行。同じ脆弱性が複数のパッケージに出る）。

| 種別 | 脆弱性 | 対象 | 直った版 | アプリへの関わり |
| :--- | :--- | :--- | :--- | :--- |
| OS（HIGH） | CVE-2026-136270 | glibc の 4 パッケージ（2.43-2ubuntu2.7） | 2.43-2ubuntu2.8 | `AT_SECURE`（setuid）のプログラムが対象。アプリは非 root の `app` で動き、setuid の実行ファイルを使わない |
| OS（HIGH） | CVE-2026-150246 | `login.defs`、`passwd`（shadow-utils） | 1:4.17.4-2ubuntu3.2 | AccountsService と組み合わせた権限昇格。コンテナに AccountsService はない |
| Java（CRITICAL） | CVE-2026-118028 | `tomcat-embed-core` 11.0.27 | 11.0.29 以降 | `RewriteValve` の規則が対象。アプリは `RewriteValve` を使わない（`src/main` に設定がない） |
| 土台の Go（HIGH） | CVE-2026-97044、97048、97049、97050、97053 | `/usr/bin/pebble`（Go 1.27.3 の標準ライブラリ） | Go 1.27.5 | `pebble` は土台の Ubuntu のイメージに入っている init の道具。起動の命令（`java`）は使わない |

直し方の見立て:

- **Tomcat**: Spring Boot の BOM（4.2.0）が 11.0.27 を決めている。Spring Boot 4.2.1 は 11.0.30（2026-12-03 公開）に上げているので、4.2.1 を取り込めば直る（公開から 2 週間の規則で 2026-12-31 以降）。先に直すには `tomcat.version` を上書きする。
- **OS と `pebble`**: 土台のイメージの更新を待つ（最新を取り直しても同じだった）。先に直すには Dockerfile の `runtime` 段で `apt-get upgrade` と `pebble` の削除を足す。
- 本番の脆弱性スキャン（ECR）の代わりにはしない。
## 障害のとき

障害の対応は[ランブック](runbooks.md)を読む（RB-01・03〜09）。時点復旧（RB-02）は上の手順を使う。

## まだ作っていない運用タスクと理由

| タスク（operation.md） | 理由 |
| :--- | :--- |
| `audit:export:verify`（AUD-03、AUD-UI-01） | 書き出しの形式とハッシュの仕様が、まだ設計に書かれていない |
| `db:restore:pitr`・`recovery:reconcile`・`db:failover:drill` | 時点復旧の手順は、Release 1.1 の頭で計画する（Bolt 55-1 は W10 では未着手）。環境ができてから訓練する |
| `kpi:baseline:register` | 画面（S-22）にある。タスクは不要 |
| `user:disable`（RB-09） | 利用停止は画面でできる。システム管理者と監査担当者を止める手段はまだない |
| タスクの入れ替えだけを行うタスク（RB-04）、攻撃元の IP の遮断（RB-09）、DB のスナップショット（RB-07） | Bolt 95 のランブックで不足と分かった。環境ができてから決める |

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-11-16 | 初版（draft。未実行のコード） | anthropic/claude-sonnet-5-5 |
| 2026-11-28 | 「リリース」の節を足した（Bolt 71） | anthropic/claude-sonnet-5-5 |
| 2026-12-11 | 「負荷テスト」の節を、手元で取った基準値（SCL-04 の量、k6）に書き換えた | anthropic/claude-sonnet-5-5 |
| 2026-12-19 | 「負荷テスト」の節に、Bolt 115 の値（PERF-03、集中の取込、監査の照会 10 倍、荷主の 5 画面）を足した | anthropic/claude-sonnet-5-5 |
| 2026-12-23 | 「イメージの脆弱性の確認」の節を足した（Bolt 116。手元の Trivy） | anthropic/claude-sonnet-5-5 |
