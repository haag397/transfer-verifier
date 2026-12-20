package dev.transfercheck;

import java.util.List;

public record Scenario(String id, String model, String title, String assumptions, List<String> invariants) {
    private static final List<String> TRANSFER = List.of("NoFalseFailure");
    private static final List<String> REFUND = List.of("AtMostOneRetry", "AtMostOneCredit");
    private static final List<String> CLAIM = List.of("AtMostOneSend");

    static final List<Scenario> ALL = List.of(
            new Scenario("timeout-fail", "Interbank", "ثبت شکست با استعلام بی‌پاسخ",
                    "FailOnUnknown = TRUE", TRANSFER),
            new Scenario("timeout-pending", "Interbank", "انتظار برای نتیجهٔ قطعی",
                    "FailOnUnknown = FALSE", TRANSFER),
            new Scenario("reversal-confirmed", "Reversal", "برگشت مجدد فقط پس از رد قطعی",
                    "RetryUnknown = FALSE", REFUND),
            new Scenario("reversal-unknown", "Reversal", "برگشت مجدد با نتیجهٔ نامعلوم",
                    "RetryUnknown = TRUE", REFUND),
            new Scenario("stable-key", "Idempotency", "کلید ثابت با ثبت اتمی",
                    "StableKey = TRUE AtomicClaim = TRUE", CLAIM),
            new Scenario("new-key", "Idempotency", "تولید کلید تازه برای درخواست تکراری",
                    "StableKey = FALSE AtomicClaim = TRUE", CLAIM),
            new Scenario("non-atomic", "Idempotency", "بررسی کلید بدون ثبت اتمی",
                    "StableKey = TRUE AtomicClaim = FALSE", CLAIM)
    );

    String config() {
        return "SPECIFICATION Spec\nCONSTANTS " + assumptions + "\nINVARIANTS "
                + String.join(" ", invariants) + "\nCHECK_DEADLOCK FALSE\n";
    }
}
