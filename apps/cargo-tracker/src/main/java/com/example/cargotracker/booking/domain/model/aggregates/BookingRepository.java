package com.example.cargotracker.booking.domain.model.aggregates;

import com.example.cargotracker.booking.domain.model.entities.AmendmentRequest;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingId;
import com.example.cargotracker.booking.domain.model.valueobjects.BookingSummary;
import com.example.cargotracker.booking.domain.model.valueobjects.ProcessedCommand;
import com.example.cargotracker.booking.domain.model.valueobjects.TrackingNumber;
import com.example.cargotracker.shared.domain.CommandId;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 貨物予約のリポジトリ（送信ポート）。
 */
public interface BookingRepository {

    /**
     * 確定した貨物予約を予約版と処理済みコマンドとあわせて、同じトランザクションで追加する（B-INV-03。Bolt 24）。
     *
     * @param booking 確定した貨物予約
     * @param operator 操作した利用者 ID
     * @param processedCommand 確定のコマンドの記録
     * @throws DuplicateBookingException 同じ見積りの予約がすでにあるとき（B-INV-11）。トランザクションは続けて使える
     */
    void save(Booking booking, UUID operator, ProcessedCommand processedCommand);

    /** コマンド ID で確定結果を取得する（再送に最初の結果を返す。B-INV-03。Bolt 24）。 */
    Optional<ProcessedCommand> findProcessedCommand(CommandId commandId);

    /**
     * 業務番号と見積り番号で、同じ見積りの貨物予約の追跡番号を取得する（見積りの照会より前に確定済みを判定する。B-INV-11。Bolt 24）。
     */
    Optional<TrackingNumber> findTrackingNumber(String transportRequestNumber, int quotationNo);

    Optional<Booking> findByTrackingNumber(TrackingNumber trackingNumber);

    /**
     * 予約 ID の予約の行を押さえてから組み立てる（集荷・引渡しの通知が同じ予約に重なっても直列にする。Bolt 39g2）。呼び手のトランザクションの中でだけ
     * 呼べる。待ちの上限を超えたら技術の失敗として例外を上げる。
     *
     * @param id 予約 ID
     * @return 押さえた予約。行がなければ空
     */
    Optional<Booking> findByIdForUpdate(BookingId id);

    /**
     * 予約の状態と輸送段階を期待版（{@link Booking#aggregateVersion()}）で保存し、版を 1 進める（Bolt 39g2）。予約版は書かない（B-INV-08）。
     *
     * @param booking 状態と輸送段階を進めた予約
     * @param operator 操作者（予約の更新者に書く。集荷・引渡しを登録・採用した追跡管理者）
     * @throws org.springframework.dao.OptimisticLockingFailureException 期待版が保存されている版と違うとき（行を押さえた後には起きないはずの誤り）
     */
    void update(Booking booking, UUID operator);

    /**
     * 受け付けた変更・取消申請を追加し、予約の版を期待版で 1 進める（US-05 AC3。Bolt 64）。予約の状態と予約版は書かない。
     *
     * @param booking 申請を足した予約
     * @param request 足した申請
     * @param operator 申請した利用者 ID（予約の更新者に書く）
     * @throws org.springframework.dao.OptimisticLockingFailureException 期待版が保存されている版と違うとき
     */
    void saveAmendmentRequest(Booking booking, AmendmentRequest request, UUID operator);

    /**
     * 判断した申請を書き、予約の状態を保存して版を期待版で 1 進める（US-05 AC5。Bolt 65）。承認待ちでない申請は書き換えない。
     *
     * @param booking 判断を反映した予約
     * @param request 判断した申請
     * @param operator 判断した利用者 ID
     * @throws org.springframework.dao.OptimisticLockingFailureException 予約の版が違うか、申請が承認待ちでないとき
     */
    void saveAmendmentDecision(Booking booking, AmendmentRequest request, UUID operator);

    /**
     * 有人対応へ引き継いだ承認待ちの申請を書き、予約の状態を保存して版を期待版で 1 進める（US-05 AC6。Bolt 66）。承認待ちでない申請は
     * 書き換えない。
     *
     * @param booking 引き継ぎを反映した予約
     * @param request 引き継いだ申請
     * @param operator 引き継ぎを起こした操作の利用者 ID
     * @throws org.springframework.dao.OptimisticLockingFailureException 予約の版が違うか、申請が承認待ちでないとき
     */
    void saveAmendmentHandover(Booking booking, AmendmentRequest request, UUID operator);

    /**
     * 見積り ID の予約の行を押さえてから組み立てる（再設計の経路版の割当てが、集荷・引渡しの通知と同じ予約に重なっても直列にする。
     * US-08 AC1。Bolt 84-2）。呼び手のトランザクションの中で呼ぶ。
     *
     * @param quotationId 見積り ID
     * @return 押さえた予約。その見積りの予約がなければ空
     */
    Optional<Booking> findByQuotationIdForUpdate(UUID quotationId);

    /**
     * 輸送要求 ID の予約の行を押さえてから組み立てる（料金の再見積りを荷主が再承認した DE-04 の割当てが、集荷・引渡しの通知と同じ予約に
     * 重なっても直列にする。US-05 AC4。Bolt 100-2）。呼び手のトランザクションの中で呼ぶ。輸送要求の予約は 1 件（B-INV-11）。
     *
     * @param transportRequestId 輸送要求 ID
     * @return 押さえた予約。その輸送要求の予約がなければ空
     */
    Optional<Booking> findByTransportRequestIdForUpdate(UUID transportRequestId);

    /**
     * 輸送要求 ID の予約を、行を押さえずに組み立てる（読むだけの照会。経路設計の画面に出す申請の内容。D-200。Bolt 122）。輸送要求の予約は 1 件（B-INV-11）。
     *
     * @param transportRequestId 輸送要求 ID
     * @return 予約。その輸送要求の予約がなければ空
     */
    Optional<Booking> findByTransportRequestId(UUID transportRequestId);

    /**
     * 再承認された見積りを指す予約版を足した予約を保存する（US-05 AC4。Bolt 100-2）。足した版は確定していない版で、書き方は
     * {@link #saveRouteReassignment} と同じ（予約の版を期待版で 1 進め、足した予約版を書き、現在の予約版の番号を進める）。
     *
     * @param booking 予約版を足した予約（{@link Booking#assignReapprovedQuotation} の結果）
     * @param operator 再承認した荷主担当者の利用者 ID（予約の更新者に書く）
     * @throws org.springframework.dao.OptimisticLockingFailureException 期待版が保存されている版と違うとき
     */
    default void saveQuotationReassignment(Booking booking, UUID operator) {
        saveRouteReassignment(booking, operator);
    }

    /**
     * 新しい経路版を指す予約版を足した予約を保存し、予約の版を期待版で 1 進める（US-08 AC1、B-INV-08。Bolt 84-2）。予約の状態は
     * 変えない。足した予約版（確定済み）は書き、現在の予約版の番号を進める。
     *
     * @param booking 予約版を足した予約（{@link Booking#reassignRoute} の結果）
     * @param operator 新しい経路版を確定した経路設計者の利用者 ID（予約の更新者に書く）
     * @throws org.springframework.dao.OptimisticLockingFailureException 期待版が保存されている版と違うとき
     */
    void saveRouteReassignment(Booking booking, UUID operator);

    /**
     * 変更中の予約を確定済みに戻した予約を保存する（US-05 AC4。Bolt 99-1）。予約の状態を書いて期待版で 1 進め、足した予約版（確定済み）を
     * 書き、現在の予約版の番号を進める。
     *
     * @param booking 確定した予約（{@link Booking#confirmAmendment} の結果）
     * @param operator 確定した営業担当者の利用者 ID
     * @throws org.springframework.dao.OptimisticLockingFailureException 期待版が保存されている版と違うとき
     */
    void saveAmendmentConfirmation(Booking booking, UUID operator);

    /**
     * 変更中の予約を取りやめて確定済みに戻した予約を保存する（US-05 AC4。Bolt 101-1）。{@link #saveAmendmentConfirmation} と同じ（予約の
     * 状態を書いて期待版で 1 進め、足した予約版を書き、現在の予約版の番号を進める）。
     *
     * @param booking 取りやめの版を足した予約（{@link Booking#cancelAmendment} の結果）
     * @param operator 取りやめた営業担当者の利用者 ID（予約の更新者に書く）
     */
    default void saveAmendmentCancellation(Booking booking, UUID operator) {
        saveAmendmentConfirmation(booking, operator);
    }

    /**
     * 荷主企業の集合（営業担当者の担当企業）の予約の要約を、承認待ちの申請がある予約を先に、その中と残りはそれぞれ確定時刻（予約版 1 の
     * commit 時刻）の新しい順（同じ時刻なら追跡番号の順）に上限まで返す（S-10。Bolt 25b。Bolt 38f2 で全件の口から置き換えた。承認待ちを
     * 先にするのは Bolt 69-1）。
     *
     * @param shipperCompanyIds 荷主企業 ID の集合（空なら空を返す。照会のサービスも先に空を守る）
     * @param limit 上限の件数
     * @return 予約の要約
     */
    List<BookingSummary> findRecentSummaries(Set<CompanyId> shipperCompanyIds, int limit);

    /**
     * 荷主企業の予約の要約を、確定時刻（予約版 1 の commit 時刻）の新しい順（同じ時刻なら追跡番号の順）に上限まで返す（C-06。他社の予約は
     * 返さない。BR-07。Bolt 27b）。承認待ちの申請では並びを変えない。
     *
     * @param shipperCompanyId 荷主企業 ID
     * @param limit 上限の件数
     * @return 予約の要約
     */
    List<BookingSummary> findRecentSummariesByShipper(CompanyId shipperCompanyId, int limit);

    /** 追跡番号がすでに使われているか（発行の前に確かめる）。 */
    boolean existsByTrackingNumber(TrackingNumber trackingNumber);
}
