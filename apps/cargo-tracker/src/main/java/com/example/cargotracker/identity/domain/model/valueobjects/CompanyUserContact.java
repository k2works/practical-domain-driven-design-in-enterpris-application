package com.example.cargotracker.identity.domain.model.valueobjects;

import com.example.cargotracker.shared.annotation.ddd.ValueObject;
import com.example.cargotracker.shared.domain.UserId;
import java.util.Objects;

/**
 * 利用者の連絡先。企業の利用中の利用者に連絡するための、利用者の ID とメールアドレスだけ（招待メールの宛先。W14 の Bolt 91）。
 *
 * @param userId 利用者 ID
 * @param email メールアドレス
 */
@ValueObject
public record CompanyUserContact(UserId userId, EmailAddress email) {

    public CompanyUserContact {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(email, "email");
    }
}
