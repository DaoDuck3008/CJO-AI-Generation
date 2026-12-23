package com.example.cjoagent.layer.infrastructure.adapter.outbound.redis;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.JourneyScanLockPort;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class RedisJourneyScanLock implements JourneyScanLockPort {
    /** Instance dừng đột ngột thì khóa tự hết hạn và instance khác mở kỳ ở lượt quét sau. */
    private static final Duration TTL = Duration.ofMinutes(5);

    private static final DefaultRedisScript<Long> UNLOCK =
            new DefaultRedisScript<>(
                    """
                    if redis.call('get', KEYS[1]) == ARGV[1] then
                      return redis.call('del', KEYS[1])
                    end
                    return 0
                    """,
                    Long.class);

    private final StringRedisTemplate redis;

    @Override
    public Optional<String> tryLock(UUID journey) {
        var token = UUID.randomUUID().toString();
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key(journey), token, TTL))
                ? Optional.of(token)
                : Optional.empty();
    }

    @Override
    public void unlock(UUID journey, String token) {
        redis.execute(UNLOCK, List.of(key(journey)), token);
    }

    private static String key(UUID journey) {
        return "cjo:runtime:scan:" + journey;
    }
}
