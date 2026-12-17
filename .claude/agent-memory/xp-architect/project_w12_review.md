---
name: w12-review
description: W12 週全体レビュー（2026-12-02）の指摘。プロファイル名 production と prod の食い違い、新しい表の [no-delete]/[append-only] の印の漏れ、照合の件数の古さ
metadata:
  type: project
---

W12（Bolt 60・73〜81）の週全体レビューで出した指摘。

- 本番の Terraform の spring_profile の既定は "production"、アプリの守り（RequiredDocumentStorageGuard・DevLoginGuard・NotificationMailGuard・IdentityConfiguration）は "staging | prod" を見る。本番で S3 に切り替わらず、ローカルの保存（既定 CLEAN）に落ちる恐れ。守りはプロファイルでなく CARGOTRACKER_DEPLOYMENT_ENVIRONMENT か「dev/test だけローカルを許す」で判定する案を出した。
- tracking.correction・tracking.draft_revision・external_data.outage に afterMigrate の印（[no-delete]・[append-only]）がない。manual_entry だけ印あり。
- 復旧照合の件数は開始時の写しで、完了時に受信を数え直さない。

**Why:** 安全側に倒すはずの守りが、名前の食い違いで黙って外れる型の負債。
**How to apply:** 次のレビューで、これらが直ったか、プロファイル名の正が決まったか（ADR）を確かめる。[[bolt3-review]] の REVOKE の fail-open と同じ系統。
