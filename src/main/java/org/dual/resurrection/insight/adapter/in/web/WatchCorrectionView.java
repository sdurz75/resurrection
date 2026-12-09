package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.health.domain.CorrectionMode;
import org.dual.resurrection.health.domain.ExpenditureCorrection;
import org.dual.resurrection.health.domain.WatchCalibration;
import org.dual.resurrection.health.port.in.IWatchCalibration;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.springframework.stereotype.Component;

/**
 * Il toggle «dati dell'orologio / corretti» di grafici e report. La scelta viaggia nel parametro {@code watch} ({@code raw|corrected}) di ogni link della
 * pagina; quando c'e', diventa anche la scelta ricordata della persona ({@code IWatchCalibration#prefer}: una scrittura idempotente da una GET, voluta, come
 * una preferenza di visualizzazione), cosi' la ritrova su ogni pagina; quando manca vale quella ricordata. Senza una stima il consumo resta quello
 * dell'orologio e il toggle dice perche'.
 */
@Component
class WatchCorrectionView {

    /**
     * Il toggle da disegnare: {@code param} = il valore del parametro {@code watch} da ripetere nei link (la scelta, anche se la correzione non e'
     * disponibile); {@code corrected} = la correzione e' applicata; {@code available} = c'e' una stima; {@code note} = cosa e' stato applicato (o
     * {@code null}); {@code reason} = perche' non c'e' una stima (o {@code null}).
     */
    record Toggle(String param, boolean corrected, boolean available, String note, String reason) {
    }

    /** La correzione da passare a {@code EnergyBalance}, il toggle che la descrive e la calibrazione da cui viene (anche senza stime). */
    record Resolved(ExpenditureCorrection correction, Toggle toggle, WatchCalibration.Calibration calibration) {
    }

    private final IWatchCalibration calibration;
    private final Messages messages;
    private final IUserZone userZone;

    WatchCorrectionView(IWatchCalibration calibration, Messages messages, IUserZone userZone) {
        this.calibration = calibration;
        this.messages = messages;
        this.userZone = userZone;
    }

    /** La scelta (dal parametro {@code watch}, che si ricorda, o quella ricordata) e la correzione per mostrare i giorni fra {@code from} e {@code to}. */
    Resolved resolve(String watch, LocalDate from, LocalDate to, Locale locale) {
        CorrectionMode requested = CorrectionMode.parse(watch);
        if (requested != null) {
            calibration.prefer(requested);
        }
        CorrectionMode mode = requested != null ? requested : calibration.preferred();
        WatchCalibration.Calibration c = calibration.calibrate(from, to);
        if (!c.available()) {
            String reason = messages.get("watch.gap." + c.latest().map(w -> w.gap().name()).orElse("NO_DATA"));
            return new Resolved(ExpenditureCorrection.RAW, new Toggle(mode.param(), false, false, null, reason), c);
        }
        if (mode == CorrectionMode.RAW) {
            return new Resolved(ExpenditureCorrection.RAW, new Toggle(mode.param(), false, true, messages.get("watch.note.raw"), null), c);
        }
        LocalDate last = LocalDate.now(userZone.zone()).minusDays(1);
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to) && !d.isAfter(last); d = d.plusDays(1)) {
            days.add(d);
        }
        Double average = c.averageFactor(days.isEmpty() ? List.of(to) : days);
        return new Resolved(c, new Toggle(mode.param(), true, true, note(average, locale), null), c);
    }

    /** «Consumo dell'orologio × 0,87 (−13%)». */
    private String note(double factor, Locale locale) {
        return messages.get("watch.note.corrected", factor(factor, locale), percent(factor));
    }

    /** Un fattore con due decimali («0,87»). */
    static String factor(double factor, Locale locale) {
        NumberFormat f = NumberFormat.getNumberInstance(locale);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(factor);
    }

    /** Lo scarto dall'orologio in percento, col segno («−13%»). */
    static String percent(double factor) {
        BigDecimal pct = BigDecimal.valueOf((factor - 1) * 100).setScale(0, RoundingMode.HALF_UP);
        return (pct.signum() > 0 ? "+" : pct.signum() < 0 ? "−" : "") + pct.abs().toPlainString() + "%";
    }
}
