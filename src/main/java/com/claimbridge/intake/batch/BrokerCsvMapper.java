package com.claimbridge.intake.batch;

import com.claimbridge.claim.Claim;
import com.claimbridge.claim.ClaimSource;
import com.claimbridge.claim.LossType;
import com.claimbridge.claim.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class BrokerCsvMapper {

    public static final List<String> COLUMNS =
            List.of("broker_ref", "policy_no", "loss_date", "loss_type", "amount_eur", "description");

    private static final DateTimeFormatter GERMAN_DATE =
            DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern GERMAN_AMOUNT = Pattern.compile("-?(\\d{1,3}(\\.\\d{3})*(,\\d+)?|\\d+(,\\d+)?)");
    private static final Map<String, LossType> LOSS_TYPES = Map.of(
            "leitungswasser", LossType.WATER,
            "feuer", LossType.FIRE,
            "sturm", LossType.STORM,
            "diebstahl", LossType.THEFT,
            "glas", LossType.GLASS,
            "sonstiges", LossType.OTHER);

    private final Clock clock;

    public BrokerCsvMapper(Clock clock) {
        this.clock = clock;
    }

    public Claim toClaim(Map<String, String> row) {
        return new Claim(
                UUID.randomUUID(),
                ClaimSource.BROKER_FILE,
                value(row, "broker_ref"),
                value(row, "policy_no"),
                date(value(row, "loss_date")),
                clock.instant(),
                lossType(value(row, "loss_type")),
                euro(value(row, "amount_eur")),
                value(row, "description"),
                null,
                null);
    }

    private static String value(Map<String, String> row, String column) {
        String value = row.get(column);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value, GERMAN_DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static LossType lossType(String value) {
        return value == null ? null : LOSS_TYPES.get(value.toLowerCase(Locale.GERMAN));
    }

    private static Money euro(String value) {
        if (value == null || !GERMAN_AMOUNT.matcher(value).matches()) {
            return null;
        }
        return new Money(new BigDecimal(value.replace(".", "").replace(',', '.')), "EUR");
    }
}
