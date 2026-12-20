package dev.transfercheck;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

final class TraceVerifier {
    enum Operation { TRANSFER, REVERSAL }
    enum Action { SEND, TIMEOUT, INQUIRY_UNKNOWN, INQUIRY_FAILURE, INQUIRY_SUCCESS,
        BANK_SUCCESS, BANK_FAILURE, RECORD_SUCCESS, RECORD_FAILURE }
    enum Outcome { UNKNOWN, SUCCESS, FAILURE }
    record Event(@NotNull @Pattern(regexp = "[A-Z][A-Z0-9_-]{0,15}") String attempt, @NotNull Action action) {}
    record Trace(@NotNull Operation operation, @Min(1) @Max(256) Integer maxInquiriesPerAttempt,
                 @NotNull @Size(min = 1, max = 256) List<@NotNull @Valid Event> events) {}
    record Finding(int step, String rule) {}
    record Report(String verdict, List<Finding> findings) {}

    private static final class Attempt {
        int inquiries;
        Outcome bank = Outcome.UNKNOWN;
        Outcome recorded = Outcome.UNKNOWN;
    }

    // One trace represents a single logical instruction, in causal order.
    static Report check(Trace trace) {
        var attempts = new HashMap<String, Attempt>();
        var findings = new ArrayList<Finding>();
        Attempt active = null;
        int step = 0;
        int successes = 0;
        for (Event event : trace.events()) {
            step++;
            var attempt = attempts.get(event.attempt());
            if (event.action() == Action.SEND) {
                if (attempt != null) {
                    findings.add(new Finding(step, "DUPLICATE_SEND"));
                    continue;
                }
                if (active != null) {
                    if (trace.operation() == Operation.TRANSFER) {
                        findings.add(new Finding(step, "ORIGINAL_RESENT"));
                    } else if (active.bank != Outcome.FAILURE || active.recorded != Outcome.FAILURE) {
                        findings.add(new Finding(step, "RETRY_WITHOUT_CONFIRMED_FAILURE"));
                    }
                    if (trace.operation() == Operation.REVERSAL && attempts.size() >= 2) {
                        findings.add(new Finding(step, "RETRY_LIMIT_EXCEEDED"));
                    }
                }
                active = new Attempt();
                attempts.put(event.attempt(), active);
                continue;
            }
            if (attempt == null) {
                findings.add(new Finding(step, "MISSING_SEND"));
                continue;
            }
            boolean inquiry = switch (event.action()) {
                case INQUIRY_SUCCESS, INQUIRY_FAILURE, INQUIRY_UNKNOWN -> true;
                default -> false;
            };
            if (inquiry && trace.maxInquiriesPerAttempt() != null
                    && ++attempt.inquiries == trace.maxInquiriesPerAttempt() + 1) {
                findings.add(new Finding(step, "INQUIRY_LIMIT_EXCEEDED"));
            }
            switch (event.action()) {
                case BANK_FAILURE, BANK_SUCCESS, INQUIRY_SUCCESS, INQUIRY_FAILURE -> {
                    var value = event.action() == Action.BANK_SUCCESS || event.action() == Action.INQUIRY_SUCCESS
                            ? Outcome.SUCCESS : Outcome.FAILURE;
                    if (attempt.bank != Outcome.UNKNOWN && attempt.bank != value) {
                        findings.add(new Finding(step, "CONFLICTING_BANK_RESULTS"));
                    } else if (attempt.bank == Outcome.UNKNOWN) {
                        attempt.bank = value;
                        if (value == Outcome.SUCCESS && ++successes > 1) {
                            findings.add(new Finding(step, "MULTIPLE_BANK_SUCCESSES"));
                        }
                        if (attempt.recorded != Outcome.UNKNOWN && attempt.recorded != value) {
                            findings.add(new Finding(step, "BANK_RECORD_MISMATCH"));
                        }
                    }
                }
                case RECORD_FAILURE, RECORD_SUCCESS -> {
                    var value = event.action() == Action.RECORD_SUCCESS ? Outcome.SUCCESS : Outcome.FAILURE;
                    if (active != attempt) findings.add(new Finding(step, "STALE_ATTEMPT_WRITE"));
                    if (attempt.recorded != Outcome.UNKNOWN && attempt.recorded != value) {
                        findings.add(new Finding(step, "TERMINAL_OVERWRITE"));
                    }
                    if (attempt.bank == Outcome.UNKNOWN) {
                        findings.add(new Finding(step, "UNCONFIRMED_" + value));
                    } else if (attempt.bank != value) {
                        findings.add(new Finding(step, "BANK_RECORD_MISMATCH"));
                    }
                    attempt.recorded = value;
                }
                case TIMEOUT, INQUIRY_UNKNOWN -> { /* No new evidence of the outcome. */ }
                case SEND -> throw new IllegalStateException();
            }
        }
        if (!findings.isEmpty()) return new Report("VIOLATION", findings);
        return new Report(active == null || active.recorded == Outcome.UNKNOWN ? "INCONCLUSIVE" : "CONSISTENT", List.of());
    }
}
