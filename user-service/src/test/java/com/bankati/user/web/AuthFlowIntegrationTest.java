package com.bankati.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.bankati.user.domain.User;
import com.bankati.user.repository.UserRepository;
import com.bankati.user.service.OtpEmailSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.boot.test.mock.mockito.MockBean;
import org.junit.jupiter.api.BeforeEach;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.ArgumentMatchers.anyString;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

    private static final String ADMIN_NEW_PASSWORD = "Admin-Nouveau-2026";

    @Value("${bankati.bootstrap.admin-phone}")
    private String adminPhone;

    @Value("${bankati.bootstrap.admin-password}")
    private String adminInitialPassword;

    @Value("${bankati.jwt.secret}")
    private String jwtSecret;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;

    @MockBean
    private OtpEmailSender otpEmailSender;

    private String lastSentOtpCode;

    @BeforeEach
    void setUpEmail() {
        doAnswer(invocation -> {
            lastSentOtpCode = invocation.getArgument(1);
            return null;
        }).when(otpEmailSender).send(anyString(), anyString());
    }

    @Test
    void direct_jwt_login_role_checks_and_five_attempt_lockout() throws Exception {
        JsonNode openApi = objectMapper.readTree(mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(openApi.at("/servers/0/url").asText()).isEqualTo("http://localhost:8085");
        assertThat(openApi.at("/paths/~1api~1auth~1login/post/responses/200").isMissingNode()).isFalse();
        assertThat(openApi.at("/paths/~1api~1auth~1otp~1verify").isMissingNode()).isTrue();

        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
        mvc.perform(get("/api/users/me")
                        .header("X-User-Id", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());

        JsonNode initialAdminLogin = login(adminPhone, adminInitialPassword)
                .andExpect(status().isOk())
                .andReturnBody();
        assertThat(initialAdminLogin.get("passwordChangeRequired").asBoolean()).isTrue();
        assertThat(initialAdminLogin.get("expiresIn").asLong()).isEqualTo(3600);

        String initialAdminToken = "Bearer " + initialAdminLogin.get("accessToken").asText();
        mvc.perform(get("/api/users/me").header("Authorization", initialAdminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        changePassword(initialAdminToken, adminInitialPassword, ADMIN_NEW_PASSWORD);
        Authenticated admin = authenticate(adminPhone, ADMIN_NEW_PASSWORD);
        assertThat(admin.body().get("passwordChangeRequired").asBoolean()).isFalse();
        mvc.perform(get("/api/users/me").header("Authorization", admin.authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        String[] tokenParts = admin.token().split("\\.");
        String changedSignature = (tokenParts[2].startsWith("A") ? "B" : "A")
                + tokenParts[2].substring(1);
        mvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer "
                                + tokenParts[0] + "." + tokenParts[1] + "." + changedSignature))
                .andExpect(status().isUnauthorized());
        User adminEntity = userRepository.findByPhoneNumber(adminPhone).orElseThrow();
        mvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + expiredToken(adminEntity)))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/users")
                        .header("Authorization", admin.authorization())
                        .param("page", "0")
                        .param("size", "10")
                        .param("sort", "createdAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
        mvc.perform(get("/api/users")
                        .header("Authorization", admin.authorization())
                        .param("sort", "[\"string\"]"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGINATION"));

        JsonNode createdAgent = createUser(admin, "0612345678", "agent@example.test", "AGENT");
        String agentPhone = createdAgent.at("/user/phoneNumber").asText();
        String agentTemporaryPassword = createdAgent.get("temporaryPassword").asText();
        Authenticated agentFirstLogin = authenticate(agentPhone, agentTemporaryPassword);
        assertThat(agentFirstLogin.body().get("passwordChangeRequired").asBoolean()).isTrue();
        changePassword(agentFirstLogin.authorization(), agentTemporaryPassword, "Agent-Nouveau-2026");
        Authenticated agent = authenticate(agentPhone, "Agent-Nouveau-2026");
        assertThat(agent.body().get("passwordChangeRequired").asBoolean()).isFalse();
        mvc.perform(get("/api/users").header("Authorization", agent.authorization()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_OPERATION"));

        JsonNode createdClient = createUser(agent, "0698765432", "client@example.test", "CLIENT");
        String clientPhone = createdClient.at("/user/phoneNumber").asText();
        String clientId = createdClient.at("/user/id").asText();
        String clientTemporaryPassword = createdClient.get("temporaryPassword").asText();

        for (int attempt = 0; attempt < 5; attempt++) {
            mvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"phoneNumber":"%s","password":"incorrect"}
                                    """.formatted(clientPhone)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
        }

        User lockedClient = userRepository.findByPhoneNumber(clientPhone).orElseThrow();
        assertThat(lockedClient.getFailedLoginAttempts()).isEqualTo(5);
        assertThat(lockedClient.getStatus().name()).isEqualTo("TEMPORARILY_BLOCKED_PENDING_ACTIVATION");
        assertThat(lockedClient.getLockedUntil()).isAfter(Instant.now());

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber":"%s","password":"%s"}
                                """.formatted(clientPhone, clientTemporaryPassword)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));

        mvc.perform(patch("/api/users/{id}/unblock", clientId)
                        .header("Authorization", admin.authorization()))
                .andExpect(status().isOk());

        Authenticated clientFirstLogin = authenticate(clientPhone, clientTemporaryPassword);
        assertThat(clientFirstLogin.body().get("passwordChangeRequired").asBoolean()).isTrue();
        assertThat(userRepository.findByPhoneNumber(clientPhone).orElseThrow().getFailedLoginAttempts()).isZero();
        changePassword(clientFirstLogin.authorization(), clientTemporaryPassword, "Client-Nouveau-2026");
        Authenticated client = authenticate(clientPhone, "Client-Nouveau-2026");
        assertThat(client.body().get("passwordChangeRequired").asBoolean()).isFalse();

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber":"0000000000","password":"incorrect"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_FAILED"));
    }

    private MvcResultActions login(String phone, String password) throws Exception {
        return new MvcResultActions(mvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"phoneNumber":"%s","password":"%s"}
                        """.formatted(phone, password))));
    }

    private Authenticated authenticate(String phone, String password) throws Exception {
        MvcResultActions resultActions = login(phone, password);
        MvcResult mvcResult = resultActions.actions.andReturn();
        if (mvcResult.getResponse().getStatus() == 202) {
            JsonNode challenge = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
            String challengeId = challenge.get("challengeId").asText();
            MvcResult verifyResult = mvc.perform(post("/api/auth/activation/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"challengeId":"%s","code":"%s"}
                                    """.formatted(challengeId, lastSentOtpCode)))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode tokenResponse = objectMapper.readTree(verifyResult.getResponse().getContentAsString());
            return new Authenticated(tokenResponse);
        } else {
            resultActions.andExpect(status().isOk());
            return new Authenticated(resultActions.andReturnBody());
        }
    }

    private JsonNode createUser(Authenticated caller, String phone, String email, String role) throws Exception {
        MvcResult result = mvc.perform(post("/api/users")
                        .header("Authorization", caller.authorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber":"%s","firstName":"Test","lastName":"CardFlow",
                                 "email":"%s","nationalId":"CIN-%s","role":"%s"}
                                """.formatted(phone, email, phone, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void changePassword(String authorization, String current, String next) throws Exception {
        mvc.perform(post("/api/auth/change-password")
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"%s","newPassword":"%s"}
                                """.formatted(current, next)))
                .andExpect(status().isNoContent());
    }

    private String expiredToken(User user) throws Exception {
        Instant now = Instant.now();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String header = encoder.encodeToString(objectMapper.writeValueAsBytes(
                Map.of("alg", "HS256", "typ", "JWT")));
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", "test-issuer");
        claims.put("sub", user.getId().toString());
        claims.put("iat", now.minusSeconds(3700).getEpochSecond());
        claims.put("exp", now.minusSeconds(100).getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());
        claims.put("role", user.getRole().name());
        String payload = encoder.encodeToString(objectMapper.writeValueAsBytes(claims));
        String signingInput = header + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return signingInput + "." + encoder.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));
    }

    private record MvcResultActions(org.springframework.test.web.servlet.ResultActions actions) {
        MvcResultActions andExpect(org.springframework.test.web.servlet.ResultMatcher matcher) throws Exception {
            actions.andExpect(matcher);
            return this;
        }

        JsonNode andReturnBody() throws Exception {
            return new ObjectMapper().readTree(actions.andReturn().getResponse().getContentAsString());
        }
    }

    private record Authenticated(JsonNode body) {
        String token() {
            return body.get("accessToken").asText();
        }

        String authorization() {
            return "Bearer " + token();
        }
    }
}
