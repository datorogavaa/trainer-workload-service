package com.epam.gym.workload.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Encoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final SecretKey KEY = Keys.hmacShaKeyFor(
            "a-test-secret-key-that-is-at-least-32-bytes-long".getBytes());
    private JwtService service;

    @BeforeEach
    void setUp() {
        service = new JwtService(Encoders.BASE64.encode(KEY.getEncoded()));
    }

    @Test
    void returnsSubjectForValidSignedToken() {
        String token = Jwts.builder().subject("workload-client").signWith(KEY).compact();

        assertEquals("workload-client", service.validateAndGetSubject(token).orElseThrow());
    }

    @Test
    void rejectsTokenSignedWithDifferentKey() {
        SecretKey otherKey = Keys.hmacShaKeyFor(
                "another-test-secret-that-is-at-least-32-bytes-long".getBytes());
        String token = Jwts.builder().subject("workload-client").signWith(otherKey).compact();

        assertTrue(service.validateAndGetSubject(token).isEmpty());
    }

    @Test
    void rejectsExpiredToken() {
        String token = Jwts.builder()
                .subject("workload-client")
                .expiration(new Date(0))
                .signWith(KEY)
                .compact();

        assertTrue(service.validateAndGetSubject(token).isEmpty());
    }

    @Test
    void rejectsMalformedToken() {
        assertTrue(service.validateAndGetSubject("not-a-jwt").isEmpty());
    }
}
