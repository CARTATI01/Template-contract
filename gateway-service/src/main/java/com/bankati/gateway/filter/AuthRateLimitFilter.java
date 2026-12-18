package com.bankati.gateway.filter;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

@Component
public class AuthRateLimitFilter implements GlobalFilter, Ordered {

    private static final long REQUESTS_PER_MINUTE = 10;
    private static final DefaultRedisScript<Long> INCREMENT_WITH_EXPIRY = new DefaultRedisScript<>(
            "local count = redis.call('INCR', KEYS[1]); "
                    + "if count == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]); end; "
                    + "return count",
            Long.class);

    private final ReactiveStringRedisTemplate redisTemplate;

    public AuthRateLimitFilter(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange,
                             org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (!isRateLimitedPath(path)) {
            return chain.filter(exchange);
        }

        String ipAddress = clientAddress(exchange);
        long minute = Math.floorDiv(Instant.now().getEpochSecond(), 60);
        String key = "cartati:auth:rate:" + ipAddress + ":" + minute;
        long retryAfter = 60 - Math.floorMod(Instant.now().getEpochSecond(), 60);
        return redisTemplate.execute(INCREMENT_WITH_EXPIRY, java.util.List.of(key), java.util.List.of("70"))
                .single()
                .flatMap(count -> {
                    if (count <= REQUESTS_PER_MINUTE) {
                        return chain.filter(exchange);
                    }
                    var response = exchange.getResponse();
                    response.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                    response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
                    response.getHeaders().set("Retry-After", Long.toString(retryAfter));
                    byte[] body = """
                            {"type":"about:blank","title":"RATE_LIMITED","status":429,"detail":"Trop de requêtes; réessayez plus tard","code":"RATE_LIMITED"}
                            """.getBytes(StandardCharsets.UTF_8);
                    DataBuffer buffer = response.bufferFactory().wrap(body);
                    return response.writeWith(Mono.just(buffer));
                });
    }

    private boolean isRateLimitedPath(String path) {
        return "/api/auth/login".equals(path) || "/api/auth/activation/verify".equals(path);
    }

    private String clientAddress(ServerWebExchange exchange) {
        InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        if (remoteAddress == null || remoteAddress.getAddress() == null) {
            return "unknown";
        }
        return remoteAddress.getAddress().getHostAddress();
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
