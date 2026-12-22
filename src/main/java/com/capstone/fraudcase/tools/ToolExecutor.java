package com.capstone.fraudcase.tools;

import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.Enums.InvokedBy;
import com.capstone.fraudcase.domain.Hashing;
import com.capstone.fraudcase.persistence.ToolTraceEntity;
import com.capstone.fraudcase.persistence.ToolTraceRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;

/** Runs every tool call with a timeout, safe failure handling, a persisted trace and an audit event. */
@Component
public class ToolExecutor {

    private static final Logger log = LoggerFactory.getLogger(ToolExecutor.class);

    public enum Status { SUCCESS, NOT_FOUND, ERROR, TIMEOUT, REJECTED }

    public record ToolOutcome<T>(String traceId, String toolName, Status status, T result, String summary) {
        public boolean ok() {
            return status == Status.SUCCESS;
        }
    }

    private final ToolTraceRepository traces;
    private final AuditService audit;
    private final CapstoneProperties properties;
    private final Clock clock;
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "evidence-tool");
        t.setDaemon(true);
        return t;
    });

    public ToolExecutor(ToolTraceRepository traces, AuditService audit, CapstoneProperties properties, Clock clock) {
        this.traces = traces;
        this.audit = audit;
        this.properties = properties;
        this.clock = clock;
    }

    public <T> ToolOutcome<T> execute(String caseId, String runId, String toolName, InvokedBy invokedBy,
                                      String requestSummary, Supplier<T> call, Function<T, Status> statusOf,
                                      Function<T, String> summarize) {
        String traceId = "tool-" + UUID.randomUUID().toString().substring(0, 8);
        long start = System.nanoTime();
        Status status;
        T result = null;
        String summary;
        try {
            Future<T> future = executor.submit(call::get);
            result = future.get(properties.getTools().getTimeoutMs(), TimeUnit.MILLISECONDS);
            status = statusOf.apply(result);
            summary = summarize.apply(result);
        } catch (TimeoutException e) {
            status = Status.TIMEOUT;
            summary = "Tool timed out after " + properties.getTools().getTimeoutMs() + " ms";
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            status = cause instanceof IllegalArgumentException ? Status.REJECTED : Status.ERROR;
            summary = "Tool failed safely: " + cause.getClass().getSimpleName()
                    + (cause instanceof IllegalArgumentException ? " - " + cause.getMessage() : "");
            log.warn("Tool {} failed for case {}: {}", toolName, caseId, cause.toString());
        }
        long durationMs = (System.nanoTime() - start) / 1_000_000;
        String requestHash = Hashing.sha256(toolName + "|" + requestSummary);
        traces.save(new ToolTraceEntity(traceId, caseId, runId, toolName, invokedBy, truncate(requestSummary, 300),
                requestHash, status.name(), durationMs, truncate(summary, 2000), clock.instant()));
        audit.append(caseId, "TOOL_CALLED", ActorType.TOOL, toolName,
                toolName + " (" + invokedBy + ") -> " + status + " [" + traceId + "]", requestHash + "|" + summary);
        return new ToolOutcome<>(traceId, toolName, status, result, summary);
    }

    private static String truncate(String s, int max) {
        return s == null ? "" : s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
