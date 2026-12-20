package dev.transfercheck;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class TraceContractTest {
    @Autowired MockMvc api;
    @Autowired ObjectMapper json;

    private ResultActions check(String body) throws Exception {
        return api.perform(post("/api/v1/traces/check").contentType("application/json").content(body));
    }

    private static Map<String,String> event(String alias, String action) {
        return Map.of("attempt", alias, "action", action);
    }

    @ParameterizedTest
    @CsvSource({"timeout,VIOLATION,UNCONFIRMED_FAILURE,4",
            "inquiry-limit,VIOLATION,INQUIRY_LIMIT_EXCEEDED,5",
            "recovered,CONSISTENT,,", "reversal,CONSISTENT,,"})
    void examplesMatchDocumentedResults(String name, String verdict, String rule, Integer step) throws Exception {
        var result = check(Files.readString(Path.of("examples", name+".json")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verdict").value(verdict));
        if (rule == null) {
            result.andExpect(jsonPath("$.findings").isEmpty());
        } else {
            result.andExpect(jsonPath("$.findings.length()").value(1))
                    .andExpect(jsonPath("$.findings[0].rule").value(rule))
                    .andExpect(jsonPath("$.findings[0].step").value(step));
        }
    }

    @ParameterizedTest
    @CsvSource({"TRANSFER,INQUIRY_UNKNOWN,RECORD_FAILURE,UNCONFIRMED_FAILURE",
            "TRANSFER,INQUIRY_UNKNOWN,RECORD_SUCCESS,UNCONFIRMED_SUCCESS",
            "TRANSFER,INQUIRY_FAILURE,RECORD_SUCCESS,BANK_RECORD_MISMATCH",
            "TRANSFER,INQUIRY_SUCCESS,RECORD_FAILURE,BANK_RECORD_MISMATCH",
            "REVERSAL,INQUIRY_UNKNOWN,RECORD_FAILURE,UNCONFIRMED_FAILURE",
            "REVERSAL,INQUIRY_UNKNOWN,RECORD_SUCCESS,UNCONFIRMED_SUCCESS",
            "REVERSAL,INQUIRY_SUCCESS,RECORD_SUCCESS,",
            "TRANSFER,INQUIRY_FAILURE,RECORD_FAILURE,"})
    void inquiryEvidence(String operation, String answer, String write, String violation) throws Exception {
        var events = new ArrayList<>(List.of(event("A","SEND"), event("A","TIMEOUT"), event("A",answer)));
        var input = Map.of("operation",operation,"events",events);
        check(json.writeValueAsString(input)).andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("INCONCLUSIVE"));
        events.add(event("A",write));
        var result = check(json.writeValueAsString(input)).andExpect(status().isOk());
        if (violation == null) {
            result.andExpect(jsonPath("$.verdict").value("CONSISTENT"));
        } else {
            result.andExpect(jsonPath("$.verdict").value("VIOLATION"))
                    .andExpect(jsonPath("$.findings[0].step").value(4))
                    .andExpect(jsonPath("$.findings[0].rule").value(violation));
        }
    }

    @ParameterizedTest
    @CsvSource({"1,200", "256,200", "0,400", "257,400"})
    void inquiryBudget(int limit, int httpStatus) throws Exception {
        check(json.writeValueAsString(Map.of("operation","TRANSFER", "maxInquiriesPerAttempt",limit,
                "events",List.of(event("A","SEND"))))).andExpect(status().is(httpStatus));
    }

    @ParameterizedTest
    @CsvSource({"1,200", "256,200", "0,400", "257,400"})
    void traceLength(int size, int httpStatus) throws Exception {
        var events = new ArrayList<Map<String,String>>();
        for (int i=0; i<size; i++) events.add(event("A",i==0 ? "SEND" : "INQUIRY_UNKNOWN"));
        check(json.writeValueAsString(Map.of("operation","TRANSFER","events",events)))
                .andExpect(status().is(httpStatus));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a", "1", "A B", "A/B", "ABCDEFGHIJKLMNOPQ"})
    void rejectsMalformedAliases(String alias) throws Exception {
        check(json.writeValueAsString(Map.of("operation","TRANSFER","events",List.of(event(alias,"SEND")))))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({"INQUIRY_SUCCESS,RECORD_SUCCESS,CONSISTENT",
            "INQUIRY_FAILURE,RECORD_FAILURE,CONSISTENT",
            "INQUIRY_UNKNOWN,RECORD_SUCCESS,VIOLATION"})
    void secondAttemptGetsItsOwnInquiryBudget(String answer, String write, String verdict) throws Exception {
        var events = List.of(event("A","SEND"), event("A","INQUIRY_FAILURE"), event("A","RECORD_FAILURE"),
                event("B","SEND"), event("B",answer), event("B",write));
        check(json.writeValueAsString(Map.of("operation","REVERSAL","maxInquiriesPerAttempt",1,"events",events)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verdict").value(verdict))
                .andExpect(jsonPath("$.findings.length()").value(verdict.equals("VIOLATION") ? 1 : 0));
    }
}
