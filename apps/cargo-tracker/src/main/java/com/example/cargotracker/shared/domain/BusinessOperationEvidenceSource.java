package com.example.cargotracker.shared.domain;

import java.util.List;
import java.util.Set;

/**
 * 業務の重要操作の根拠のポート（US-17 AC3。Bolt 68-2-1、CP-68-2-1-1）。業務の各コンテキストが自分の表から実装し、アクセス・監査
 * （identity）が監査記録と突き合わせて欠落を見つける。{@link BusinessOperationRecorder} と逆の向きの依存性の逆転で、モジュールの
 * 依存を増やさない。
 */
public interface BusinessOperationEvidenceSource {

    /** この実装が根拠を返せる操作。点検の範囲を示すのに使う。 */
    Set<BusinessOperation> operations();

    /** 発生時刻が {@code from} 以後で {@code until} より前の根拠。順は問わない。 */
    List<BusinessOperationEvidence> find(UtcInstant from, UtcInstant until);
}
