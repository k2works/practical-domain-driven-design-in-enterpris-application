package com.example.cargotracker.identity.acceptance;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 参照許可のイベント（DE-15。US-19 AC4。W14 の Bolt 92）の発行を数えるだけの代役（業務ルール層の受入シナリオ）。
 */
public final class RecordingAccessGrantEvents implements ApplicationEventPublisher {

    private final List<Object> published = new ArrayList<>();

    @Override
    public void publishEvent(Object event) {
        published.add(event);
    }

    /** 発行されたイベントの数。 */
    public int count() {
        return published.size();
    }

    public void clear() {
        published.clear();
    }
}
