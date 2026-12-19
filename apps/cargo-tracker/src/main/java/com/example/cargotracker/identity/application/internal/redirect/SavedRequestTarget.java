package com.example.cargotracker.identity.application.internal.redirect;

import java.util.regex.Pattern;

/**
 * 覚えた要求へ戻るときの移り先（#49、Bolt 114）。覚えた要求の URL は、要求の {@code Host} ヘッダーから組み立てた絶対 URL なので、
 * そのまま移ると偽の {@code Host} が移り先になる。パスと query だけにして、今のホストの中で移る。
 */
public final class SavedRequestTarget {

    private static final Pattern SCHEME_AND_AUTHORITY = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://[^/?#]*");
    private static final Pattern LEADING_SLASHES = Pattern.compile("^/*");

    private SavedRequestTarget() {}

    public static String pathAndQuery(String url) {
        String rest = SCHEME_AND_AUTHORITY.matcher(url).replaceFirst("");
        return LEADING_SLASHES.matcher(rest).replaceFirst("/");
    }
}
