package com.example.cargotracker.identity.domain.model.aggregates;

import com.example.cargotracker.identity.domain.model.valueobjects.CompanyUserContact;
import com.example.cargotracker.shared.domain.CompanyId;
import java.util.List;

/**
 * 企業の利用者の有無（送信ポート。US-19 AC6。W14 の Bolt 90）。荷受人企業に登録済みの利用者がいるかを確かめる。実装は infrastructure に置く。
 */
public interface CompanyUserDirectory {

    /** 企業が有効で、利用中（利用停止でない）の利用者が 1 人以上いるか。 */
    boolean hasActiveUser(CompanyId company);

    /** 企業が有効で、利用中の利用者の連絡先（招待メールの宛先。W14 の Bolt 91）。企業が無効なら空。 */
    List<CompanyUserContact> activeUsers(CompanyId company);
}
