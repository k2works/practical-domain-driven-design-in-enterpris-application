---
type: Playbook
title: "Heroku デモ環境セットアップ手順書 - cargo-tracker"
description: "cargo-tracker を dev プロファイルのまま Heroku（Container Registry、Eco dyno）へ配備し、関係者が触って確かめるデモ環境を作る・更新する・止める手順を示す。"
tags: [operation,playbook,setup,heroku]
status: stable
generated: { by: anthropic/claude-opus-5-5, at: 2026-11-09T18:43:30Z }
verified:
  - { by: human:kakimomokuri, at: 2026-10-06T11:19:09Z }
  - { by: human:kakimomokuri, at: 2026-10-07T02:53:59Z }
---

# Heroku デモ環境セットアップ手順書 - cargo-tracker

## 概要

関係者がブラウザで触って確かめるためのデモ環境を、Heroku に作る手順です。位置づけと制約は [ADR-013](../../adr/cargo-tracker/013-heroku-demo-environment.md) を参照してください。配備は、develop の cargo-tracker CI が緑になった後に `deploy-demo` ジョブが自動で行います（Bolt 16）。そのほかの操作（状態・ログ・再起動・停止）と、CI が使えないときの配備は、Gulp のタスク `deploy:demo:*`（`ops/scripts/deploy_demo.js`）で行います。

| 項目 | 内容 |
| :--- | :--- |
| アプリ名 | `cargo-tracker-mono-demo` |
| URL | <https://cargo-tracker-mono-demo-883bf0b92807.herokuapp.com/> |
| プロファイル | `dev`（H2 のインメモリ、開発用の利用者） |
| dyno | Eco（512 MB）、web 1 つ、region `us`、stack `container` |
| 配備 | CI の `deploy-demo` ジョブ（`.github/workflows/cargo-tracker-ci.yml`）が自動で行う。手元の `deploy:demo` は CI が使えないとき。どちらも Container Registry に `apps/cargo-tracker/Dockerfile` の `demo` のステージを送る |
| CI の認証 | GitHub の Environment `demo`（develop だけ）の secret `HEROKU_API_KEY`（Heroku の authorization、期限 1 年） |
| Config Vars | `SPRING_PROFILES_ACTIVE=dev`、`JAVA_TOOL_OPTIONS=-Xmx300m -XX:+UseSerialGC -Xss512k -XX:ReservedCodeCacheSize=64m -XX:MaxMetaspaceSize=192m` |
| 費用 | Eco の定額、月 5 USD（アカウントの全 Eco dyno に共通） |
| 所有者 | human:kakimomokuri（Heroku のアカウント・費用・停止の手段。不在のときに止める必要があれば、Heroku の collaborator を足す） |
| 稼働 | 常時起動。30 分アクセスがなければ Eco のスリープに任せる（ADR-013、D-55） |

> **注意**: だれでも開ける公開のデモです（ADR-013、D-54）。URL はこの手順書と README に書いてあり、開発用の利用者でだれでもログインできます。本物の荷主・利用者・取引のデータを入れないでください。データは dyno の再起動で初期状態に戻ります。不審な利用に気づいたら、`deploy:demo:restart` か `deploy:demo:stop` をしてください。

### 環境の構成

```plantuml
@startuml
title Heroku のデモ環境（ADR-013）

actor "関係者（だれでも）" as visitor
actor "所有者\n(human:kakimomokuri)" as owner

node "開発者の PC" as pc {
  component "npx gulp deploy:demo:*\n(ops/scripts/deploy_demo.js)" as gulp
  artifact "apps/cargo-tracker/Dockerfile\n(build / runtime / demo)" as dockerfile
  component "Docker buildx" as buildx
}

cloud "GitHub" as github {
  component "cargo-tracker CI\n(check・ui)" as ci
  component "deploy-demo\n(environment: demo)" as deploy
  collections "Environment demo\n(develop だけ)\nsecret HEROKU_API_KEY" as env
}

cloud "Heroku（Common Runtime、region us）" as heroku {
  node "Container Registry" as registry {
    artifact "registry.heroku.com/\ncargo-tracker-mono-demo/web" as image
  }
  component "Router\n(TLS 終端、30 秒の上限)" as router
  node "Eco dyno web.1（512 MB）" as dyno {
    component "cargo-tracker\nSPRING_PROFILES_ACTIVE=dev\n-Xmx300m" as app
    database "H2（インメモリ）\ndb/dev-data の初期状態" as h2
    folder "/tmp\n(添付した書類)" as tmp
  }
  collections "Config Vars\n(SPRING_PROFILES_ACTIVE、\nJAVA_TOOL_OPTIONS、DEMO_REVISION)" as config
  component "Logplex\n(log-runtime-metrics)" as logs
}

owner --> github : git push develop
ci --> deploy : needs（緑のとき）
env --> deploy
deploy --> image : docker/build-push-action\n(--target demo、oci-mediatypes=false)
deploy --> config : Platform API\n(formation・DEMO_REVISION)
deploy --> router : スモーク（/login）
owner --> gulp : 状態・ログ・再起動・停止\n(CI が使えないときの配備)
gulp --> ci : CI が緑かを確かめる\n(gh run list)
gulp --> buildx : --target demo\noci-mediatypes=false
buildx --> dockerfile
gulp --> image : docker push
gulp --> config : heroku config:set
image --> dyno : heroku container:release
config --> app
visitor --> router : https
router --> app : http + X-Forwarded-Proto\n$PORT
app --> h2
app --> tmp
app --> logs
gulp --> logs : heroku logs

note bottom of dyno
  再起動（1 日 1 回以上、配備、
  Config Vars の変更、スリープ）で
  データは初期状態に戻る
end note
@enduml
```

### イメージの構成

`apps/cargo-tracker/Dockerfile` は 3 つのステージを持ちます。

| ステージ | 中身 | 使う場所 |
| :--- | :--- | :--- |
| `build` | `./gradlew bootJar copyDemoLibs` と、bootJar の `app.jar`・`lib/` への展開 | — |
| `runtime` | bootJar だけ。H2 を含まない（AT-06） | W10 の ECR・ECS の出発点 |
| `demo` | `runtime` に `build/demo-lib` の H2 を足す | このデモ環境 |

H2 は `developmentOnly` の依存で、本番の成果物の bootJar には入りません（ADR-007、AT-06）。`copyDemoLibs` が H2 だけを `build/demo-lib` に写し、`demo` のステージがクラスパスに足します。

## 1. 前提条件

| もの | 確かめ方 |
| :--- | :--- |
| Heroku のアカウントと Eco の契約 | Heroku の Billing で Eco dynos plan が有効 |
| Heroku CLI | `heroku --version` |
| Docker（buildx を含む） | `docker buildx version` |
| GitHub CLI（CI の結果を見る） | `gh auth status` |
| Node.js と依存 | リポジトリのルートで `npm install` 済み |

ログインは対話のため、人が行います。

```bash
heroku login
heroku container:login
```

## 2. 初回のセットアップ

リポジトリのルートで実行します。2 回目以降に実行しても、作成を飛ばして Config Vars を合わせるだけです。

```bash
npx gulp deploy:demo:setup
```

アプリの作成（`--stack container --region us`）、Config Vars の設定、`log-runtime-metrics`（メモリの値をログに出す）の有効化を行います。アプリ名・region・JVM の設定は `.env` の `DEMO_*` で変えられます（`.env.example` を参照）。

Config Vars には、password の再設定のメールのリンクを組み立てる公開の base URL（`CARGOTRACKER_PUBLICBASEURL`。既定はデモ環境の URL、`DEMO_PUBLIC_BASE_URL` で変えられる）も入ります（Bolt 33、ADR-017）。デモ環境は dev プロファイルなので、再設定のメールは送らずにログ（`npx gulp deploy:demo:logs`）に出ます。ログのリンクを開くと、新しい password を設定できます（Bolt 33a）。デモ環境のログには再設定のリンクが出るため、ログを読める人を限り、デモには実在のメールアドレスを登録しないでください。Bolt 33 の前に作ったアプリでは、`deploy:demo:setup` をもう一度実行して Config Vars を合わせてください。

### CI からの配備の準備

GitHub の Environment `demo` を作り、配備のブランチを develop に限ります（Bolt 16 で作成済み）。

```bash
gh api -X PUT repos/k2works/practical-domain-driven-design-in-enterpris-application/environments/demo \
  -F 'deployment_branch_policy[protected_branches]=false' -F 'deployment_branch_policy[custom_branch_policies]=true'
gh api -X POST repos/k2works/practical-domain-driven-design-in-enterpris-application/environments/demo/deployment-branch-policies \
  -f name=develop -f type=branch
```

Heroku の API キー（期限 90 日）は所有者が Gulp のタスクで作り、そのまま secret に登録します。キーの値は表示されません。

```bash
npx gulp deploy:demo:ci-key              # キーを作って secret に登録し、更新の Issue を立てる
gh workflow run cargo-tracker-ci.yml --ref develop   # 新しいキーで配備が通ることを確かめる
npx gulp deploy:demo:ci-key:revoke-old   # 配備が通った後に、古いキーを失効させる
```

`deploy:demo:ci-key` は次を行います。

- キーの説明に作った日を入れる（`GitHub Actions cargo-tracker demo deploy YYYY-MM-DD`）
- キーが空なら登録しない（Bolt 16 で、手で貼ったコマンドが折り返しで崩れ、空の secret が登録されて `deploy-demo` が `Password required` で失敗した）
- `gh secret list --env demo` で更新日時を表示する
- 期限の 2 週間前を期日にした Issue「[運用] デモ環境の CI の API キーを更新する（期日 YYYY-MM-DD）」を立て、前の Issue を閉じる

Windows では Heroku CLI が `heroku.cmd` なので、タスクは `heroku.cmd` をシェル経由で呼びます（2026-12-15。引数に `"`・`%`・`&` などの記号があれば止まります）。`spawnSync heroku ENOENT` が出たら、タスクが古いので更新してください。

`deploy:demo:ci-key:revoke-old` は、説明が `GitHub Actions cargo-tracker demo deploy` で始まるキーのうち、最も新しいもの以外を失効させます。

| 場面 | すること |
| :--- | :--- |
| 更新の Issue の期日（期限の 2 週間前） | 上の 3 つのコマンドを順に実行し、Issue が閉じたことを確かめる |
| 漏えいの疑い | `npx gulp deploy:demo:ci-key` で新しいキーにし、すぐに `npx gulp deploy:demo:ci-key:revoke-old`。Heroku の Dashboard の Activity と `heroku releases -a cargo-tracker-mono-demo` で、覚えのない release や collaborator の変化がないかを確かめる。ほかのアプリも同じアカウントにあるため、それらの Activity も確かめる |
| デモ環境をやめる | `heroku authorizations` で説明が `GitHub Actions cargo-tracker demo deploy` のキーをすべて `heroku authorizations:revoke <ID>` で失効させ、`gh secret delete HEROKU_API_KEY --env demo` |

キーの境界は「k2works のアカウントで develop に push するもの（人と AI のセッション）」です。develop に push できれば、ワークフローを書き換えてキーを使えます。`.github/workflows/` の変更は人がレビューしてください（ADR-013、D-58）。

## 3. 配備

### CI からの配備（通常）

develop にアプリか設計文書（`docs/design/cargo-tracker/**`）の変更を push すると、cargo-tracker CI の check・ui が緑になった後に、`deploy-demo` ジョブが配備します。手で配備し直すときは、develop で CI を実行します。

```bash
gh workflow run cargo-tracker-ci.yml --ref develop
gh run watch                      # 実行を見る
npx gulp deploy:demo:status       # DEMO_REVISION が配備したコミットか確かめる
```

- `deploy-demo` は `needs: [check, ui]` で、develop の push と手動の実行のときだけ動きます。Pull Request と develop の外では動きません。
- `docker/build-push-action` で `demo` のステージを `linux/amd64`・Docker v2 の manifest（`oci-mediatypes=false`）で作り、ラベルに `github.sha` を付けて push します。
- Heroku Platform API で formation を更新して release し、その release の web の dyno が up で `/login` が 200 になるのを待ってから、Config Vars の `DEMO_REVISION` を `github.sha` にします。2 つの変更はそれぞれ release と再起動を起こし、続けて出すと 2 つの起動が重なって、残ったプロセスの H2 が閉じることがありました（2026-10-14。ログインが 500 になった。`deploy:demo:restart` で直した）。
- release の前に、CI の対象のパスを最後に変えたコミットが、配備するコミットまでと develop の先頭までで同じかを確かめます。違えば（古い実行を再実行したときなど）警告を出して配備を飛ばします。古いコミットに戻したいときは、develop で `git revert` して push します。
- 配備のジョブはワークフローの取り消しの外にあり、release の途中で取り消されません。配備どうしは 1 つずつ動き、後から来たものが待ちを置き換えます。
- 配備の後、`DEMO_REVISION` が配備したコミットで、最新の release が succeeded で、その版の web の dyno が up で、`/login` が 200 になるのを最大 180 秒待ちます。続けて、dev の荷主（db/dev-data の公開の値）の password の段のログインを送り、A-02 へ移ること（DB を使う操作が 500 にならないこと）を確かめます。`/login` の表示は DB を使わないので、DB が閉じていても 200 になるためです。どれかが来なければ直前の release に Platform API で戻し、ジョブを失敗にします。Eco には preboot がなく、新しい dyno が起動に失敗すると古い dyno は止まっているため、戻さないとデモが落ちたままになります。戻せなかったときは「ロールバック」の手順で戻します。
- ログイン・ビルド・push で失敗したときは、release の前なので、前の release のまま動き続けます。
- 同じコミットを配備し直しても（手動の実行など）、イメージと `DEMO_REVISION` が変わらないため Heroku は新しい release を作らず、再起動もしません（Bolt 16 で確かめた）。これはビルドのキャッシュが当たって同じイメージが再現されるときの話で、キャッシュが追い出されていればイメージが変わり、再起動が起きます。
- 所要時間は、配備のジョブが 30 秒〜3 分（キャッシュがあれば短い）。push から配備までは、check・ui を含めて 12〜15 分です。
- develop に push するたびにデモ環境が再起動し、データが初期状態に戻ります。デモの最中は develop に push しないでください。
- CI の配備の実行中は、手元で配備しないでください（どちらのコミットが出たか分からなくなります）。

### 手元からの配備（CI が使えないとき）

develop の CI が緑のコミットから配備します。

```bash
npx gulp deploy:demo
```

`deploy:demo:build` → `deploy:demo:push` → `deploy:demo:release` を順に行います。

```plantuml
@startuml
title 手元の deploy:demo の流れとガード（CI が使えないとき）

start
partition "deploy:demo:build" {
  if (作業ツリーに変更がある?) then (はい)
    :止める;
    stop
  endif
  if (develop の外、または HEAD が origin/develop にない?) then (はい)
    :止める;
    stop
  endif
  if (アプリの最後の変更の develop の CI が success でない?) then (はい・実行中)
    :止める;
    stop
  endif
  :docker buildx build --target demo
  （ラベルに HEAD の SHA、oci-mediatypes=false）;
}
partition "deploy:demo:push" {
  :build と同じ確かめ;
  if (手元のイメージのラベルが HEAD の SHA でない?) then (はい)
    :止める（build を先に）;
    stop
  endif
  :docker push（Container Registry）;
}
partition "deploy:demo:release" {
  :heroku container:release web;
  :heroku ps:type web=eco;
  :heroku config:set DEMO_REVISION=<SHA>
  （再起動がもう 1 回起きる）;
}
stop
@enduml
```

- `build` と `push` は、次をすべて確かめてから進みます。
  - 作業ツリーに変更がない
  - develop にいて、HEAD が `origin/develop` に含まれる（push 済み）
  - アプリ（`apps/cargo-tracker`）を最後に変えたコミットの、develop での `cargo-tracker-ci.yml` が success
  - （`push` だけ）手元のイメージが HEAD から作ったもの（イメージのラベル `org.opencontainers.image.revision`）
- イメージは `docker buildx build --provenance=false --sbom=false --output type=image,…,oci-mediatypes=false` で作ります。Heroku の Container Registry は Docker v2 の manifest だけを受けるためです。
- `release` の後に dyno の種類を Eco にし、動いているコミットを Config Vars の `DEMO_REVISION` に残します（Config Vars の変更で再起動がもう 1 回起きます）。
- ビルドの context は作業ツリーの `apps/cargo-tracker` です。gitignore されたファイルは作業ツリーの確かめに出ないまま、`src/` の下にあればイメージに入ります。手元だけのファイルを `src/` に置かないでください（W10 で `git archive` からの context を検討します）。
- 確かめを飛ばすときだけ `DEMO_SKIP_GUARD=1` を付けます。使ったら、理由を Bolt の終了報告かジャーナルに書きます。

所要時間の目安は、依存のキャッシュがあれば 1 分前後です。初回と、`build.gradle` を変えた後は、依存の取得からやり直すため 4〜9 分かかります（Bolt 15 で `build.gradle` を変えた後の build は 8.5 分）。

## 4. 確認

```bash
npx gulp deploy:demo:status   # dyno・release・プロファイル（dev だけ）・URL
npx gulp deploy:demo:open     # ブラウザで開く
```

ブラウザでは、ログインの画面の「開発用の利用者でログイン（開発環境だけ）」から、荷主担当者 2 人・営業担当者 1 人を選んでログインします。

| 確かめること | 期待する結果 |
| :--- | :--- |
| URL を開く | https のまま A-01（`/login`）へ移る |
| 荷主担当者でログイン | 荷主の輸送要求の一覧（`/customer/transport-requests`） |
| 営業担当者でログイン | 営業の受付一覧（`/staff/transport-requests`） |
| 営業担当者で荷主の画面を開く | 「権限がありません」（A-04） |
| `deploy:demo:status` のプロファイル | `dev` だけ（`staging`・`prod` を含まない。ADR-013 のコンプライアンス） |
| `deploy:demo:status` の動いているコミット | `DEMO_REVISION` が配備したコミット |

## 5. ログ

```bash
npx gulp deploy:demo:logs     # tail。Ctrl+C で止める
```

メモリの値は `log-runtime-metrics` で 20 秒ごとにログに出ます（`sample#memory_total`）。`deploy:demo:setup` で有効になります。`memory_total` が 450 MB を超えるか、R14・R15 が出たら、dyno の種類（Basic・Standard-2X）の変更を所有者に諮ります。

### 週次の確かめ

週次の見直しのときに、次を確かめます（ADR-013 の運用の約束）。

- `npx gulp deploy:demo:status`: dyno が up、プロファイルが `dev` だけ、`DEMO_REVISION` が想定のコミット
- `npx gulp deploy:demo:logs`: R14・R15・R10 がないか。見覚えのない大量のアクセスや書類の添付がないか
- 不審な利用があれば `deploy:demo:restart` でデータを消し、続くなら `deploy:demo:stop` で止めて所有者に知らせる

## 6. デモの前に

```bash
npx gulp deploy:demo:restart  # データを db/dev-data の初期状態に戻す
npx gulp deploy:demo:open
```

初期状態には、どの役割でログインしてもすぐ画面を確かめられるサンプルの見積依頼があります（`db/dev-data`）。荷主 A は荷主担当者 `shipper@dev.cargo-tracker.example`、荷主 B は `shipper-b@dev.cargo-tracker.example` です。役割を替えるときは、ヘッダーの「ログアウト」の後に開発用の利用者を選び直します。

| 業務番号 | 荷主 | 状態 | デモで確かめられること |
| :--- | :--- | :--- | :--- |
| TR-2026-0901 | 荷主 B | 審査中 | 営業の審査（S-03） |
| TR-2026-0902 | 荷主 A | 見積り作成中 | 見積りの算出と提示（S-04） |
| TR-2026-0903 | 荷主 A | 見積提示済み（見積 1） | 荷主の回答（C-05） |
| TR-2026-0904 | 荷主 B | 経路設計中（RC-2026-0901、候補の算出待ち） | 経路設計者の候補の算出（S-06） |
| TR-2026-0905 | 荷主 A | 経路設計中（RC-2026-0902、候補算出済み） | 経路の確定（S-07） |
| TR-2026-0906 | 荷主 A | 予約待ち（見積 1 を荷主が承認、RC-2026-0903 確定済み） | 営業担当者が S-02 の予約の確定待ちから本予約を確定する（S-09・S-24）。確定の後に同じ画面から送り直すと同じ追跡番号、確定の前に開いておいた別のタブから送ると「すでに予約に使われています」と既存の予約への導線（Bolt 24）。確定の後に S-24 を開き直すと「追跡の開始: 完了」（追跡記録ができ、予約サガが完了する。Bolt 25） |
| TR-2026-0907 | 荷主 B | 予約待ち（見積 1 を荷主が承認、RC-2026-0904 確定済み） | 同上。0906 で確かめた後にもう一度確かめるときに使う |
| TR-2026-0908 | 荷主 A | 予約待ち（見積 1 を荷主が承認した後に有効期限を過ぎた、RC-2026-0905 確定済み）。S-02 の予約の確定待ちでは「失効（荷主承認済み）」、荷主 A の画面では再見積りを提示するまで「見積り作成中（A 社の対応待ち）」 | ① 営業担当者: S-02 の予約の確定待ちから見積 1 を再見積りし、社内承認して提示する（S-04。マニュアル 6.4）。② 荷主 A: 見積依頼の詳細（C-04）と承認（C-17）で見積 2 をもう一度承認する（マニュアル 4.3）。③ 営業担当者: S-02 の予約の確定待ちから見積 2 で本予約を確定する（S-09。マニュアル 7.1・7.2）。D-85、Bolt 35e |
| TR-2026-0909 | 荷主 A | 荷主承認待ち（見積 1 に RC-2026-0906 の経路版 1 を割り当てた後に、経路版が期限超過で再設計要になった） | ① 荷主 A: 見積依頼の詳細（C-04）に承認の入口がなく「割り当てた経路の見直しが必要になったため…担当営業にご相談ください。」、承認（C-17）を URL で開いても戻される（マニュアル 4.2）。② 営業担当者: 見積 1 の再見積りは有効期限まで拒まれる（S-04。マニュアル 6.4）。③ 経路設計者: RC-2026-0906 の経路候補の比較（S-06）に再設計要の経路、確定（S-07）を開くと戻される（マニュアル 8.2・8.3）。営業担当者の S-02 では、予約の確定待ちに出ず経路設計中・荷主承認待ちの表に出る。US-07 AC5、Bolt 37e3b |
| TR-2026-0910 | 荷主 A | 予約待ち（見積 1 を荷主が承認した後に、RC-2026-0907 の経路版 1 が再設計要になった） | ① 営業担当者: S-02 の予約の確定待ちの行に「RC-2026-0907 版 1（経路が再設計要）」と出て本予約の入口がない。本予約の確定（S-09）を URL で開いても戻される（マニュアル 7.1・7.2）。② 荷主 A: 見積依頼の詳細（C-04）は承認済みで「本予約の扱いは担当営業からご連絡します。」（マニュアル 4.2）。③ 営業担当者: 見積 1 の再見積りは有効期限まで拒まれる（S-04。マニュアル 6.4）。④ 経路設計者: RC-2026-0907 も S-06・S-07 で 0909 と同じ。US-07 AC5、Bolt 37e3b |
| TR-2026-0911 | 荷主 A | 荷主承認待ち（見積 1 に RC-2026-0908 の経路版 1 を割り当てた後に、最初の区間が出発した。出発は起動した日の前日） | ① 荷主 A: 見積依頼の詳細（C-04）に承認の入口がなく「割り当てた経路の最初の航海がすでに出発したため、この見積りと経路は承認できません。担当営業にご相談ください。」、承認（C-17）を URL で開いても戻される（マニュアル 4.2）。② 営業担当者: S-02 では予約の確定待ちに出ず、経路設計中・荷主承認待ちの表に出る。見積 1（S-04）は「荷主が…に詳細経路設計を依頼しました。この見積りは読み取り専用です。」と示し、再見積りを URL（S-04 の URL の末尾に `/requotation`）で開くと「TR-2026-0911 見積 1 は荷主が詳細経路設計を依頼済みのため、再見積りできません」で戻される（出発済みの理由ではない）。社内の画面（S-02・S-04）には出発済みの印がなく、営業担当者は荷主からの相談で気づく。社内の画面の印は今後の更新で入れる予定（Bolt 37e4 の既知の課題。D-86・US-08）（マニュアル 6.1・6.3）。③ 経路設計者: RC-2026-0908 は S-06 で確定済みのまま、確定（S-07）を開くと戻され「この案件の経路はすでに確定しているか、候補をまだ算出していません。」（出発済みの文言は出ない。マニュアル 8.2・8.3）。US-07 AC5、D-88、Bolt 37e4b |
| TR-2026-0912 | 荷主 A | 予約待ち（見積 1 を荷主が承認した後に、RC-2026-0909 の経路版 1 の最初の区間が出発した。出発は起動した日の前日） | ① 営業担当者: S-02 の予約の確定待ちの行に「RC-2026-0909 版 1（最初の区間が出発済み）」と出て本予約の入口がない。本予約の確定（S-09）を URL で開いても戻される（マニュアル 7.1・7.2）。② 荷主 A: 見積依頼の詳細（C-04）は承認済みで「割り当てた経路の最初の航海がすでに出発しました。本予約の扱いは担当営業からご連絡します。」（マニュアル 4.2）。③ 営業担当者: S-02 の「TR-2026-0912 見積 1 を開く（最初の区間が出発済み）」で開いた見積り（S-04）には出発済みの印がない。再見積りを URL（S-04 の URL の末尾に `/requotation`）で開くと有効期限まで拒まれる（マニュアル 6.4）。④ 経路設計者: RC-2026-0909 も S-06・S-07 で 0911 と同じ。US-07 AC5、D-88、Bolt 37e4b |

0911・0912 の区間の航海は、出発済みを見せるための見本専用の航海 DEMO-901（出発は起動した日の前日）です。0906 などの区間の航海 DEMO-101（出発は起動した日の 5 日後）とは分けてあるので、DEMO-101 を更新しても 0911・0912 の状態は変わりません。荷主 A の一覧には、承認できない見本（0909・0911）と本予約に進めない見本（0910・0912）も並びます。通常の流れは 0903・0906 で見せます。

本予約を確定すると、DE-07 の配信の後に S-02 の予約の確定待ちから行が消えます。もう一度試すときは `deploy:demo:restart` で初期状態に戻します。

- 再起動すると、それまでに入れた輸送要求・見積り・添付した書類は消え、開発用の企業と利用者だけになります。起動は 5 秒前後です。
- Eco dyno は 30 分アクセスがないとスリープします。スリープからの最初のアクセスは、起動を待つため遅くなります（再起動の起動は 5 秒前後。スリープからの時間は Bolt 15 では未計測で、計測の 30 分の間に関係者のアクセスがありスリープしなかった）。デモの数分前に一度開いておきます。
- 開発データの航海の情報の取得時刻は起動の時刻です（Bolt 37b）。経路の候補は、航海の情報の最終取得から 24 時間を超えると「情報不足」で除外されます（US-06 AC4。Bolt 37b2 から）。スリープから起きるときと配備でも起動し直すので、窓ができるのは、30 分を超えて途切れずにアクセスが続き、起動から 24 時間を超えたときだけです（Heroku の 1 日 1 回の再起動は 24 時間に数時間のゆらぎが乗るので、最大で 3〜4 時間ほどすべての候補が情報不足になり得ます）。起動の時刻は `deploy:demo:logs` の起動のログで分かります。デモで候補を算出する前に、起動から 24 時間を超えていそうなら `deploy:demo:restart` で初期状態に戻します。確定のときも同じ判定で情報不足を拒否するので（US-07 AC3。Bolt 37c から）、起動から 24 時間を超えると見本の候補も確定できません。確定のデモの前にも同じく再起動します。Bolt 39f2 から、起動から 24 時間を超えると、算出済みの見本の適合の候補は S-06 で「古くなった候補」と示され、「この候補で確定へ」が出なくなります（再起動の手順は同じです）。開発データの航海の情報版は更新されないので、デモ環境では情報版の更新による確定の拒否は起こりません。許容時間は設定 `cargotracker.routing.info-freshness-tolerance`（既定 `PT24H`。`application.properties`）で、追跡・データ責任者が値を決めたら環境変数 `CARGOTRACKER_ROUTING_INFOFRESHNESSTOLERANCE`（例 `PT36H`）で差し替えられます（D-89。デモ環境は既定のまま）。

## 7. ロールバック

直前の release に戻すときは、release の一覧で番号を確かめてから戻します。

```bash
heroku releases -a cargo-tracker-mono-demo
heroku rollback v<番号> -a cargo-tracker-mono-demo
```

`heroku rollback` は、イメージと Config Vars をその release の状態に戻した新しい release を作ります。戻した後の `DEMO_REVISION` は、その release の値です（`DEMO_REVISION` を足す前の release に戻すと空になります）。Bolt 15 で、v7 から v5 に戻して起動とログインの画面を確かめ、v7 に戻しました（v8・v9）。`rollback` で戻せないとき（イメージが Registry から消えているなど）は、戻したいコミットを develop で作り直して `deploy:demo` で配備します（`git revert` で develop を戻すのが基本です。ガードは develop の CI が緑のコミットだけを通します）。

## 8. 停止と削除

```bash
npx gulp deploy:demo:stop     # dyno を 0 にする（公開と Eco の時間の消費を止める）
npx gulp deploy:demo:start    # dyno を 1 に戻す
```

デモ環境が要らなくなったら、アプリを消します。取り消せないため、タスクにはしていません。人が確かめてから手で実行します。

```bash
heroku apps:destroy -a cargo-tracker-mono-demo --confirm cargo-tracker-mono-demo
```

消した後は、Eco の契約（月 5 USD）がほかのアプリで要らないかを Heroku の Billing で確かめます。

## 9. 制約とよくあるつまずき

| 症状 | 原因と対処 |
| :--- | :--- |
| `docker push` が `error from registry: unsupported` | Docker の containerd のイメージストアが OCI の media type で送っている。`deploy:demo:build` を使う（`oci-mediatypes=false`、`--provenance=false`、`--sbom=false`）。`docker build` で作り直さない |
| ログに `Error R14 (Memory quota exceeded)` | ヒープが 512 MB を基準にしていない。`-XX:MaxRAMPercentage` ではなく `-Xmx300m` を使う（`deploy:demo:setup` で Config Vars を合わせる）。Bolt 15 の計測で、起動の後 355 MB、操作の後 382 MB |
| 起動で `ClassNotFoundException: org.h2.Driver` | `runtime` のステージのイメージを送った。`--target demo` で作る（`deploy:demo:build`） |
| 起動で `cargotracker.dev-login は dev プロファイルでだけ設定できる` | Config Vars の `SPRING_PROFILES_ACTIVE` に `staging`・`prod` が混ざっている。`dev` だけにする |
| `deploy:demo:build` が「CI が緑ではありません」で止まる | アプリの最後の変更の CI が終わっていないか、失敗している。`gh run list --workflow cargo-tracker-ci.yml --branch develop` で確かめ、緑になってから配備する。CI が後の push で取り消された（cancelled）ときは、CI を再実行する |
| 「develop から配備してください」「HEAD が origin/develop にありません」で止まる | develop に切り替え、push して CI を待ってから配備する |
| `deploy:demo:push` が「HEAD から作ったものではありません」で止まる | 手元のイメージが古い。`deploy:demo:build` を先に行う（`deploy:demo` なら順に行う） |
| `deploy-demo` が「Heroku の Container Registry にログインする」で `Password required` か `unauthorized` | secret `HEROKU_API_KEY` が空か、キーの期限が切れた。`npx gulp deploy:demo:ci-key` で登録し直し、`gh workflow run cargo-tracker-ci.yml --ref develop` で配備し直す（失敗した実行の再実行は、より新しい配備の対象があると飛ばされる） |
| 古い実行を再実行したら、古いコミットが配備された | 再実行は、その実行のときのワークフローの定義で動く。最新かを確かめる処理は `213e43a6`（2026-10-07）から入ったので、それより前の実行（`70bb65ea` まで）は再実行しない。develop で `git revert` して push するか、`gh workflow run cargo-tracker-ci.yml --ref develop` で最新を配備し直す |
| `deploy-demo` が「より新しい配備の対象があります」の警告で配備を飛ばした | 古い実行を再実行した。新しい実行の結果を見る。最新を配備し直すときは `gh workflow run cargo-tracker-ci.yml --ref develop` |
| `deploy-demo` が「起動を確かめられません」で失敗し、直前の release に戻した | 新しいイメージが起動しなかった。`deploy:demo:logs` で原因を確かめ、develop で直して push する |
| `push に失敗しました` | `heroku container:login` をしていない（Registry の認証は Heroku CLI のログインとは別） |
| 入れたデータが消えた | 仕様（H2 のインメモリ）。Heroku は dyno を 1 日 1 回以上再起動し、配備とスリープでも初期状態に戻る |
| 大きな書類の添付が失敗する | Heroku の Router は 30 秒で request を打ち切る。デモでは小さなファイルを使う |

## 関連ドキュメント

- [ADR-013 デモ環境](../../adr/cargo-tracker/013-heroku-demo-environment.md)
- [アプリケーション開発環境セットアップ手順書](application_development_setup.md)
- [Bolt 15 計画](../../development/cargo-tracker/bolt_15_plan.md)
- [Bolt 16 計画](../../development/cargo-tracker/bolt_16_plan.md)
- [Heroku Container Registry & Runtime](https://devcenter.heroku.com/articles/container-registry-and-runtime)
