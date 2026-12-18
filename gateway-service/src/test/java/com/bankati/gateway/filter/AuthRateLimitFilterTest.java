package com.bankati.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doReturn;

import java.net.InetAddress;
import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import reactor.core.publisher.Flux;

class AuthRateLimitFilterTest {

    @Test
    void returns_a_problem_response_when_redis_reports_the_limit_exceeded() throws Exception {
        ReactiveStringRedisTemplate redis = org.mockito.Mockito.mock(ReactiveStringRedisTemplate.class);
        doReturn(Flux.just(11L))
                .when(redis)
                .execute(any(RedisScript.class), anyList(), anyList());

        var exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .remoteAddress(new InetSocketAddress(InetAddress.getLoopbackAddress(), 12000))
                        .build());

        new AuthRateLimitFilter(redis).filter(exchange, ignored -> Flux.empty().then()).block();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isNotBlank();
        assertThat(exchange.getResponse().getHeaders().getContentType().toString())
                .isEqualTo("application/problem+json");
    }
}
