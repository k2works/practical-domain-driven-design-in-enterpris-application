---
type: Plan
title: "Bolt 107-3 計画 - 追跡の予定が取りやめた変更の経路版を受けないようにする（D-199 H-3b）"
description: "追跡が予約の変更中かどうかを予約の公開 API で照会し、変更の承認が起こした再設計の確定を、変更中の予約のときだけ受ける。@wip の H-3b を緑にする。"
tags: [plan]
status: stable
generated: { by: anthropic/claude-sonnet-5-5, at: 2026-12-16T22:18:37Z }
verified:
  - { by: human:kakimomokuri, at: 2026-12-16T21:46:03Z }
---

# Bolt 107-3 計画 - 追跡の予定が取りやめた変更の経路版を受けないようにする（D-199 H-3b）

[Bolt 107-2](./bolt_107_plan.md) で、予約は変更の承認が起こした再設計の確定を、取りやめた後は受けなくなった。追跡は予約の状態を知らず、取りやめた変更の経路版 2 を受ける（H-3b で再現）。人が (a)「追跡が予約の状態を照会する」を選んだ（2026-12-17。human:kakimomokuri）。この Bolt でその直しを行う。

**状態**: **承認済み（2026-12-17、human:kakimomokuri。CP-107-3-1〜3 は推奨のまま）。**実行中。

## ゴール

`amendment_route_redesign_request.feature` の `@wip` の H-3b（追跡の予定も取りやめ前の経路版のまま）を、`@wip` なしで通す。D-199 を「直した」にする（責任者の確認は残る）。

## 調べたこと

| 論点 | 事実 |
| :--- | :--- |
| 追跡が予約を呼ぶ形 | 追跡は予約の公開 API を腐敗防止層（`tracking.application.internal.outboundservices.acl.BookingTrackingStarts`・`BookingTransportPhases`）経由で呼ぶ。予約側は `booking.interfaces.api` に API、`interfaces.api.internal` にアダプターを置く（`BookingPartyQuery` は照会の前例。読むだけで、呼び手のトランザクションの内外で呼べる） |
| 追跡の受け方 | `TrackingRouteRedesignEventHandler.on(RouteRedesignConfirmed)` は、`TrackingRecord.reassignSchedule` が前の経路版を自分の予定と照合して入れ替える。予約の状態を見ない。DE-34 に `amendmentTriggered` が付いた（107-2） |
| 予約の状態 | `Booking.status()`（`AMENDING` を持つ）と `agreedVersion().terms().routeVersionNo()`。予約は追跡番号で引ける |
| 順序 | 予約と追跡は同じ DE-34 を別々に受け、順序は決まらない。追跡が予約の状態を照会すれば、順序によらず判定できる。変更の確定（`confirmAmendment`）は経路の再設計の確定を受けた後なので、追跡が受ける時点で予約は変更中か、すでに新しい経路版を合意している |

## 確認ポイント（この Bolt の承認で決めること）

| # | 判断 | 推奨 | ほかの案 |
| :--- | :--- | :--- | :--- |
| CP-107-3-1 | 【構造】予約の公開 API に照会を足す（追跡 → 予約の新しい依存。確認必須） | `booking.interfaces.api` に `BookingAmendmentQuery`（追跡番号から「変更中か」「現在の合意の経路版番号」を返す。予約の中身は渡さない。読むだけ）。追跡は腐敗防止層（`BookingAmendmentStates`）経由で呼ぶ。ArchUnit の規則は変えない（前例の `BookingTrackingStarts` と同じ形） | 追跡に予約の変更中の写しを持たせる: 予約の変更の開始・確定・取りやめを追跡へ通知する必要があり、新しい DE が増える |
| CP-107-3-2 | 【規則】追跡の受け方 | `amendmentTriggered` が真の DE-34 は、予約が変更中、または予約の合意の経路版がすでに新しい経路版のときだけ受ける。それ以外は受けず警告のログを残す（有人案件は予約側が起票済みなので重ねない）。予約が引けない（追跡番号に予約がない）ときは従来どおり受ける | 受けないときも追跡側で有人案件を起票する: 予約と二重になる |
| CP-107-3-3 | 【進め方】範囲 | 追跡の listener・腐敗防止層・予約の照会の API とアダプター・設計文書（DE-34 の追跡の行）まで。画面・スキーマ・認可の変更はない。有人案件の文言は変えない | — |

## 計画（承認の後に実行）

- [x] (1) Red: 予約の照会（API の単体テスト: 変更中・確定済み・予約なし）と、`TrackingRouteRedesignEventHandlerTest`（`amendmentTriggered` が真で予約が変更中でなければ予定を置き換えない、変更中・すでに新しい経路版なら置き換える、偽なら照会しない）。H-3b の `@wip` を外して失敗を確かめる
- [x] (2) Green: `BookingAmendmentQuery` とアダプター、腐敗防止層、追跡の listener の判定、組み立て（`TrackingConfiguration` と受入テストの設定）
- [x] (3) 設計文書（DE-34 の追跡の行、予約の公開 API の一覧）の更新、H-3b の `@wip` を外す、品質ゲート、`okf:check`
- [x] (4) D-199 を「直した」にして、責任者の確認の残りを台帳に書く。コミット

## 見積り

| 作業 | 理想時間（仮定。実測の根拠はない） |
| :--- | ---: |
| (1) Red | 60 分 |
| (2) Green | 75 分 |
| (3) 文書と品質ゲート | 45 分 |
| (4) 台帳と記録 | 20 分 |
| 合計 | 200 分（半日以内） |

## 整合性の確認

| 観点 | 結果 |
| :--- | :--- |
| ドメインモデル（DE-34、B-INV-08、T-INV） | 追跡の `reassignSchedule` の規則（前の版との照合）は変えない。受けるかの判定を listener に置く |
| 前の計画（Bolt 84-3・89・101-3・107-2） | (b-1)（取りやめで追跡の予定を戻す）を保つ。追跡の受け方だけを足す |
| BC 独立性・公開 API | 照会は `booking.interfaces.api`、実装は `interfaces.api.internal`（`PublicApiArchitectureTest` の規則どおり）。追跡は予約のドメイン型を読まない |
| データモデル・UI・マニュアル | 変更なし |

## リスク

| # | リスク | 対応 |
| :--- | :--- | :--- |
| R-1 | 照会が追跡の listener のトランザクションに長い読み取りを足す | 読むだけの 1 回の照会。追跡番号は索引で引ける |
| R-2 | 追跡が予約の状態を読む時点と、予約が変更を確定する時点がすれ違い、正当な再設計を落とす | 変更の確定は再設計の確定の後なので、追跡が受ける時点の予約は変更中か、すでに新しい経路版を合意している（調べたこと）。(1) の単体テストで両方を確かめる |
| R-3 | 予約が引けない追跡（予約がない）を受けなくなる | 引けないときは従来どおり受ける（CP-107-3-2） |

## 完了条件（DoD）

- [ ] H-3b が `@wip` なしで通る
- [ ] D-199 が「直した」になり、責任者の確認の残りが台帳にある
- [ ] 設計文書を同じコミットで更新した
- [ ] 品質ゲートが通った、状態の行と索引を更新した
- [ ] push と GitHub の操作は、指示・承認があったときだけ行った

## 更新履歴

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-17 | 初版（draft。CP-107-3-1〜3 は承認待ち） | anthropic/claude-sonnet-5-5 |
| 2026-12-17 | 人の承認（CP-107-3-1〜3）を記録した | anthropic/claude-sonnet-5-5 |

## 結果（2026-12-17）

- `BookingAmendmentQuery`（予約の公開 API。変更中か・現在の合意の経路版番号）とアダプター・サービス、追跡の腐敗防止層 `BookingAmendmentStates`、追跡の listener の判定を足した。H-3b は `@wip` を外して通る。D-199 の 3 つの食い違い（H-1・H-2・H-3 と追跡）はすべて直った
- 品質ゲートは通った

| 日付 | 更新内容 | 更新者 |
| :--- | :--- | :--- |
| 2026-12-17 | 実行し、結果を記録した | anthropic/claude-sonnet-5-5 |
