package com.example.cargotracker.identity.infrastructure.persistence;

import java.util.UUID;

/** 企業の利用者の連絡先の 1 行（`identity.app_user` の ID とメールアドレス。W14 の Bolt 91）。 */
public record CompanyUserRow(UUID id, String email) {}
