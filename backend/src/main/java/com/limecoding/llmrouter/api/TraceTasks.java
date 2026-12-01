package com.limecoding.llmrouter.api;

import io.micrometer.context.ContextSnapshotFactory;
import io.opentelemetry.context.Context;
import org.slf4j.MDC;
import java.util.function.Consumer;

/** 요청 스레드의 관측/OTel/MDC를 작업 또는 콜백 동안만 연결하고 원래 문맥으로 복원한다. */
final class TraceTasks {
    private static final ContextSnapshotFactory SNAPSHOTS = ContextSnapshotFactory.builder().build();
    private TraceTasks() {}

    static Runnable wrap(Runnable task) {
        var snapshot = SNAPSHOTS.captureAll();
        var context = Context.current();
        var logContext = MDC.getCopyOfContextMap();
        return () -> {
            var previous = MDC.getCopyOfContextMap();
            try (var observationScope = snapshot.setThreadLocals(); var traceScope = context.makeCurrent()) {
                if (logContext == null) MDC.clear(); else MDC.setContextMap(logContext);
                task.run();
            } finally {
                if (previous == null) MDC.clear(); else MDC.setContextMap(previous);
            }
        };
    }

    static <T> Consumer<T> wrapConsumer(Consumer<T> task) {
        var snapshot = SNAPSHOTS.captureAll();
        var context = Context.current();
        var logContext = MDC.getCopyOfContextMap();
        return value -> {
            var previous = MDC.getCopyOfContextMap();
            try (var observationScope = snapshot.setThreadLocals(); var traceScope = context.makeCurrent()) {
                if (logContext == null) MDC.clear(); else MDC.setContextMap(logContext);
                task.accept(value);
            } finally {
                if (previous == null) MDC.clear(); else MDC.setContextMap(previous);
            }
        };
    }
}
