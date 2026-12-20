package dev.transfercheck;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.util.Arrays;

import static dev.transfercheck.TraceVerifier.*;
import static org.assertj.core.api.Assertions.assertThat;

class TraceVerifierTest {
    @ParameterizedTest
    @CsvSource({
        "TRANSFER,A:SEND A:TIMEOUT A:INQUIRY_UNKNOWN,INCONCLUSIVE",
        "TRANSFER,A:SEND A:INQUIRY_UNKNOWN A:INQUIRY_SUCCESS A:RECORD_SUCCESS,CONSISTENT",
        "TRANSFER,A:SEND A:INQUIRY_UNKNOWN A:INQUIRY_UNKNOWN A:INQUIRY_FAILURE A:RECORD_FAILURE,INQUIRY_LIMIT_EXCEEDED",
        "REVERSAL,A:SEND A:INQUIRY_UNKNOWN A:INQUIRY_FAILURE A:RECORD_FAILURE B:SEND B:INQUIRY_SUCCESS B:RECORD_SUCCESS,CONSISTENT",
        "TRANSFER,A:SEND A:TIMEOUT A:BANK_SUCCESS A:RECORD_SUCCESS,CONSISTENT",
        "TRANSFER,A:SEND A:BANK_FAILURE A:RECORD_FAILURE,CONSISTENT",
        "REVERSAL,A:SEND A:BANK_FAILURE A:RECORD_FAILURE B:SEND B:BANK_SUCCESS B:RECORD_SUCCESS,CONSISTENT",
        "TRANSFER,A:SEND A:BANK_SUCCESS A:BANK_SUCCESS A:RECORD_SUCCESS,CONSISTENT",
        "TRANSFER,A:SEND A:SEND,DUPLICATE_SEND",
        "TRANSFER,A:SEND A:TIMEOUT B:SEND,ORIGINAL_RESENT",
        "TRANSFER,A:SEND A:RECORD_SUCCESS,UNCONFIRMED_SUCCESS",
        "TRANSFER,A:SEND A:BANK_SUCCESS A:RECORD_FAILURE,BANK_RECORD_MISMATCH",
        "TRANSFER,A:SEND A:BANK_FAILURE A:BANK_SUCCESS,CONFLICTING_BANK_RESULTS",
        "TRANSFER,A:SEND A:BANK_SUCCESS A:RECORD_SUCCESS A:RECORD_FAILURE,TERMINAL_OVERWRITE",
        "TRANSFER,A:TIMEOUT,MISSING_SEND",
        "REVERSAL,A:SEND A:TIMEOUT B:SEND,RETRY_WITHOUT_CONFIRMED_FAILURE",
        "REVERSAL,A:SEND A:BANK_SUCCESS B:SEND B:BANK_SUCCESS,MULTIPLE_BANK_SUCCESSES",
        "REVERSAL,A:SEND A:BANK_FAILURE A:RECORD_FAILURE B:SEND A:RECORD_FAILURE,STALE_ATTEMPT_WRITE",
        "REVERSAL,A:SEND A:BANK_FAILURE A:RECORD_FAILURE B:SEND B:BANK_FAILURE B:RECORD_FAILURE C:SEND,RETRY_LIMIT_EXCEEDED"
    })
    void checksEvidence(Operation operation, String history, String expected) {
        var events = Arrays.stream(history.split(" ")).map(token -> token.split(":"))
                .map(pair -> new Event(pair[0], Action.valueOf(pair[1]))).toList();
        var result = TraceVerifier.check(new Trace(operation, 2, events));
        if (result.findings().isEmpty()) {
            assertThat(result.verdict()).isEqualTo(expected);
        } else {
            assertThat(result.verdict()).isEqualTo("VIOLATION");
            assertThat(result.findings()).extracting(Finding::rule).contains(expected);
        }
    }
}
