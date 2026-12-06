package com.example.cargotracker.identity.domain.model.aggregates;

/**
 * 同じ予約・荷受人企業に、招待中か受諾済みの参照許可がすでにある（並行した招待。IA-INV-05。部分一意索引が守る）。
 */
public class DuplicateAccessGrantException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DuplicateAccessGrantException(String message, Throwable cause) {
        super(message, cause);
    }
}
