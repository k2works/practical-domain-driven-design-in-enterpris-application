package com.example.cargotracker.tracking.interfaces.web;

import com.example.cargotracker.platform.web.DateTimeDisplay;
import com.example.cargotracker.shared.domain.Location;
import com.example.cargotracker.shared.domain.UtcInstant;
import com.example.cargotracker.tracking.application.internal.commands.RegisterCorrectionCommand;
import com.example.cargotracker.tracking.domain.model.entities.Milestone;
import com.example.cargotracker.tracking.domain.model.valueobjects.CorrectedMilestoneValue;
import com.example.cargotracker.tracking.domain.model.valueobjects.MilestoneKind;
import com.example.cargotracker.tracking.domain.model.valueobjects.TrackingNumber;
import java.util.Locale;
import java.util.Optional;
import org.springframework.validation.BindingResult;

/**
 * S-13 主要実績の訂正の入力を、訂正のコマンドに変換する（Bolt 73）。形式の確かめは登録（{@link MilestoneFormConverter}）と同じ。理由は
 * 形式を確かめず、必須と長さはドメインが判定する。
 *
 * <p>画面の発生時刻は分までなので、欄が対象の実績の今の値の表示と同じなら、秒より下も含めて今の時刻を使う（外部原本の実績は秒を持つ。
 * 場所だけを直したのに時刻が変わらないようにする）。
 */
final class MilestoneCorrectionFormConverter {

    private MilestoneCorrectionFormConverter() {}

    /** 画面の初期値（今の値。理由は空）。 */
    static MilestoneCorrectionForm initial(Milestone current, long expectedVersion) {
        MilestoneCorrectionForm form = new MilestoneCorrectionForm();
        form.setKind(current.kind().name());
        form.setLocation(current.location().unLocode());
        form.setOccurredAt(shown(current.occurredAt()));
        form.setExpectedVersion(expectedVersion);
        return form;
    }

    static Optional<RegisterCorrectionCommand> convert(
            MilestoneCorrectionForm form, TrackingNumber trackingNumber, Milestone current, BindingResult errors) {
        MilestoneKind kind = MilestoneFormConverter.required(
                form.getKind(),
                "kind",
                errors,
                MilestoneFormConverter.CHOICE_MESSAGE,
                MilestoneFormConverter.CHOICE_MESSAGE,
                MilestoneKind::valueOf);
        Location location = MilestoneFormConverter.required(
                form.getLocation(),
                "location",
                errors,
                MilestoneFormConverter.REQUIRED_MESSAGE,
                MilestoneFormConverter.LOCATION_FORMAT_MESSAGE,
                text -> new Location(text.toUpperCase(Locale.ROOT)));
        UtcInstant occurredAt = MilestoneFormConverter.required(
                form.getOccurredAt(),
                "occurredAt",
                errors,
                MilestoneFormConverter.REQUIRED_MESSAGE,
                MilestoneFormConverter.OCCURRED_AT_FORMAT_MESSAGE,
                text -> text.equals(shown(current.occurredAt()))
                        ? current.occurredAt()
                        : MilestoneFormConverter.occurredAt(text));
        if (errors.hasErrors()) {
            return Optional.empty();
        }
        return Optional.of(new RegisterCorrectionCommand(
                trackingNumber,
                form.getExpectedVersion(),
                current.milestoneNo(),
                new CorrectedMilestoneValue(kind, location, occurredAt),
                reason(form.getReason())));
    }

    /** 理由は改行をそろえ（ブラウザは CR LF で送り、長さの上限の数え方がずれる）、前後の空白を除く。 */
    private static String reason(String value) {
        return value == null ? "" : value.replace("\r\n", "\n").strip();
    }

    private static String shown(UtcInstant occurredAt) {
        return MilestoneFormConverter.OCCURRED_AT_FORMAT.format(
                occurredAt.instant().atZone(DateTimeDisplay.ZONE));
    }
}
