package dev.transfercheck;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class VerificationTest {
    @Autowired MockMvc api;

    @ParameterizedTest
    @CsvSource({"timeout-pending,9", "reversal-confirmed,55", "stable-key,22"})
    void checksAllReachableStates(String id, int expectedCount) throws Exception {
        var result = api.perform(post("/api/v1/models/{id}/check", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.verdict").value("PASS"))
                .andExpect(jsonPath("$.trace").isEmpty());
        result.andExpect(jsonPath("$.distinctStates").value(expectedCount));
    }

    @ParameterizedTest
    @CsvSource({"timeout-fail,NoFalseFailure", "reversal-unknown,AtMostOneCredit",
            "non-atomic,AtMostOneSend", "new-key,AtMostOneSend"})
    void showsTheActualCounterexample(String id, String rule) throws Exception {
        api.perform(post("/api/v1/models/{id}/check", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("VIOLATION"))
                .andExpect(jsonPath("$.violated").value(rule))
                .andExpect(jsonPath("$.trace[0].values").isNotEmpty())
                .andExpect(jsonPath("$.trace[2].action").isNotEmpty());
    }

    @Test
    void rejectsUnknownModel() throws Exception {
        api.perform(get("/api/v1/models")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(7));
        api.perform(post("/api/v1/models/untrusted/check")).andExpect(status().isNotFound());
    }

    @Test
    void toolErrorsAreNeverPasses(@TempDir Path temp) throws Exception {
        var scenario = Scenario.ALL.getFirst();
        var jar = temp.resolve("tool.jar");
        var runner = new TlcRunner(jar.toString());
        assertThatThrownBy(() -> runner.run(scenario)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("setup-tlc");
        Files.writeString(jar, "invalid jar");
        assertThatThrownBy(() -> runner.run(scenario)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("checksum");
        assertThatThrownBy(() -> TlcRunner.parse(scenario, 0, "partial output")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void failureWithoutBankEvidenceIsFlagged() throws Exception {
        api.perform(post("/api/v1/traces/check").contentType("application/json").content("""
                {"operation":"TRANSFER","events":[{"attempt":"A","action":"SEND"},
                 {"attempt":"A","action":"TIMEOUT"},{"attempt":"A","action":"INQUIRY_UNKNOWN"},
                 {"attempt":"A","action":"RECORD_FAILURE"}]}
                """)).andExpect(status().isOk()).andExpect(jsonPath("$.verdict").value("VIOLATION"))
                .andExpect(jsonPath("$.findings[0].rule").value("UNCONFIRMED_FAILURE"))
                .andExpect(jsonPath("$.findings[0].step").value(4));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"[]","[null]","[{}]",
            "[{\"attempt\":\"A\",\"action\":0}]", "[{\"attempt\":\"A\",\"action\":\"SEND\",\"account\":\"x\"}]"})
    void invalidTraceIsRejected(String events) throws Exception {
        api.perform(post("/api/v1/traces/check").contentType("application/json")
                .content("{\"operation\":\"TRANSFER\",\"events\":" + events + "}")).andExpect(status().isBadRequest());
    }
}
