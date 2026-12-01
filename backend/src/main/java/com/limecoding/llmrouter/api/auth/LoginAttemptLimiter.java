package com.limecoding.llmrouter.api.auth;

import com.limecoding.llmrouter.api.ManagementException;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** 단일 인스턴스의 IP별 분당 제한. 프록시 신뢰 설정은 배포 경계에서 관리한다. */
@Component
public class LoginAttemptLimiter {
    private record Window(long minute, int count) {}
    private final Map<String, Window> attempts = new HashMap<>();
    public synchronized void check(String address) {
        long minute = Instant.now().getEpochSecond() / 60;
        attempts.entrySet().removeIf(e -> e.getValue().minute() != minute);
        var previous = attempts.getOrDefault(address, new Window(minute, 0));
        if (previous.count() >= 10 || (attempts.size() >= 10000 && !attempts.containsKey(address)))
            throw new ManagementException(429, "too-many-requests", "로그인 시도가 많습니다. 잠시 후 다시 시도해주세요.");
        attempts.put(address, new Window(minute, previous.count() + 1));
    }
}
