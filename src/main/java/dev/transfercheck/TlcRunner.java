package dev.transfercheck;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Service
final class TlcRunner {
    private static final String SHA256 = "b6cd3c359d6b9f5ee8af6699fb8e0e87606cbbff644954fbe79fd8f4b68da6f7";
    private static final Pattern COUNT = Pattern.compile("(?m)^\\d+ states generated, (\\d+) distinct states found");
    private static final Pattern VIOLATION = Pattern.compile("Error: Invariant (\\w+) is violated\\.");
    private static final Pattern STATE = Pattern.compile("State \\d+: <([^>]+)>");
    private final Semaphore slots = new Semaphore(2);
    private final Path jar;

    record Step(String action, Map<String, String> values) {}
    record Report(String scenario, String verdict, int distinctStates, String violated, List<Step> trace) {}

    TlcRunner(@Value("${verifier.tlc-jar}") String jar) {
        this.jar = Path.of(jar).toAbsolutePath();
    }

    Report run(Scenario scenario) {
        if (!slots.tryAcquire()) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Both model workers are busy");
        }
        try {
            if (!Files.isRegularFile(jar)) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Run scripts/setup-tlc.sh first");
            }
            Path dir = Files.createTempDirectory("transfer-check-");
            try {
                return execute(scenario, dir);
            } finally {
                FileSystemUtils.deleteRecursively(dir);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Model check interrupted");
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Cannot run model checker", ex);
        } finally {
            slots.release();
        }
    }

    private Report execute(Scenario scenario, Path dir)
            throws IOException, InterruptedException, NoSuchAlgorithmException {
        // Verify the exact private copy that the child process will execute.
        var engine = dir.resolve("tlc.jar");
        Files.copy(jar, engine);
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(engine));
        if (!SHA256.equals(HexFormat.of().formatHex(digest))) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Expected TLC v1.8.0 with pinned checksum");
        }
        String module = scenario.model() + ".tla";
        try (var source = new ClassPathResource("models/" + module).getInputStream()) {
            Files.copy(source, dir.resolve(module));
        }
        Files.writeString(dir.resolve("run.cfg"), scenario.config());
        var output = dir.resolve("output.txt");
        var java = Path.of(System.getProperty("java.home"), "bin", "java");
        Process process = new ProcessBuilder(java.toString(), "-Xmx192m", "-XX:+UseParallelGC", "-cp", "tlc.jar",
                "tlc2.TLC", "-workers", "1", "-cleanup", "-noGenerateSpecTE", "-config", "run.cfg", module)
                .directory(dir.toFile()).redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            if (!process.waitFor(15, TimeUnit.SECONDS)) {
                throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Model check timed out");
            }
            return parse(scenario, process.exitValue(), Files.readString(output));
        } finally {
            if (process.isAlive()) process.destroyForcibly().waitFor();
        }
    }

    static Report parse(Scenario scenario, int exit, String output) {
        var count = COUNT.matcher(output);
        var violation = VIOLATION.matcher(output);
        if (count.find()) {
            int states = Integer.parseInt(count.group(1));
            if (exit == 0 && output.contains("Model checking completed. No error has been found.")) {
                return new Report(scenario.id(), "PASS", states, null, List.of());
            }
            if (exit == 12 && violation.find() && scenario.invariants().contains(violation.group(1))) {
                List<Step> steps = new ArrayList<>();
                for (String line : output.lines().toList()) {
                    var state = STATE.matcher(line);
                    if (state.matches()) {
                        steps.add(new Step(state.group(1).split(" line ")[0], new LinkedHashMap<>()));
                    } else if (!steps.isEmpty() && line.startsWith("/\\ ")) {
                        var pair = line.substring(3).split(" = ", 2);
                        if (pair.length == 2) steps.getLast().values().put(pair[0], pair[1]);
                    }
                }
                if (!steps.isEmpty()) return new Report(scenario.id(), "VIOLATION", states, violation.group(1), steps);
            }
        }
        throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected TLC output");
    }
}
