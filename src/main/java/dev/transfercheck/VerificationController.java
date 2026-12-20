package dev.transfercheck;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
class VerificationController {
    private final TlcRunner runner;

    VerificationController(TlcRunner runner) {
        this.runner = runner;
    }

    @GetMapping("/models")
    List<Scenario> models() {
        return Scenario.ALL;
    }

    @PostMapping("/models/{id}/check")
    TlcRunner.Report run(@PathVariable String id) {
        Scenario scenario = Scenario.ALL.stream().filter(s -> s.id().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown scenario"));
        return runner.run(scenario);
    }

    @PostMapping("/traces/check")
    TraceVerifier.Report check(@Valid @RequestBody TraceVerifier.Trace trace) {
        return TraceVerifier.check(trace);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentNotValidException.class})
    ProblemDetail invalidTrace() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Expected TRANSFER or REVERSAL and 1 to 256 ordered events with an attempt alias and a known action");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail problem(ResponseStatusException ex) {
        return ex.getBody();
    }
}
