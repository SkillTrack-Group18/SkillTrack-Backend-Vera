package SkillTrack.auth;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack login tests with REAL security (profile "local", not "dev"),
 * against the local PostgreSQL. Rolled back after each test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthControllerTest {

    private static final String PASSWORD = "correct horse 1";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtEncoder jwtEncoder;

    // ---- register ----

    @Test
    void register_savesALowerCaseEmailAndAHash_andNeverReturnsThePassword() throws Exception {
        String body = register("Ama@Auth-Test.local").andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ama@auth-test.local"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.timezone").value("UTC"))
                .andReturn().getResponse().getContentAsString();

        String hash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE email = 'ama@auth-test.local'", String.class);
        assertThat(hash).startsWith("$2").doesNotContain(PASSWORD);
        assertThat(body).doesNotContain(PASSWORD).doesNotContain(hash).doesNotContain("passwordHash");
    }

    @Test
    void register_withAnEmailThatExistsInOtherCase_returns409() throws Exception {
        register("ama@auth-test.local").andExpect(status().isCreated());

        register("AMA@auth-test.local").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An account with this email already exists"));
    }

    @Test
    void register_cannotChooseTheAdminRole() throws Exception {
        postJson("/api/auth/register", """
                { "fullName": "Sneaky", "email": "sneaky@auth-test.local", "password": "%s", "role": "ADMIN" }
                """.formatted(PASSWORD));

        assertThat(jdbcTemplate.queryForList(
                "SELECT role FROM users WHERE email = 'sneaky@auth-test.local'", String.class))
                .doesNotContain("ADMIN");
    }

    @Test
    void register_withInvalidFields_returns400WithOneMessagePerField() throws Exception {
        postJson("/api/auth/register", "{ \"fullName\": \" \", \"email\": \"no-dot@local\", \"password\": \"short\" }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").value("fullName is required"))
                .andExpect(jsonPath("$.errors.email").value("email is not valid"))
                .andExpect(jsonPath("$.errors.passwordAllowed").isNotEmpty());
    }

    @Test
    void register_withAPasswordTooLongForBCrypt_returns400() throws Exception {
        // 40 characters, but 80 bytes
        postJson("/api/auth/register", "{ \"fullName\": \"A\", \"email\": \"a@auth-test.local\", \"password\": \""
                + "\u00e9".repeat(40) + "\" }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.passwordAllowed").isNotEmpty());
    }

    @Test
    void register_withAnUnknownTimeZone_returns400() throws Exception {
        postJson("/api/auth/register", """
                { "fullName": "A", "email": "a@auth-test.local", "password": "%s", "timezone": "Mars/Base" }
                """.formatted(PASSWORD)).andExpect(status().isBadRequest());
    }

    // ---- login ----

    @Test
    void login_returnsATokenThatWorks_andRecordsTheLoginTime() throws Exception {
        register("ama@auth-test.local");

        String token = JsonPath.read(login("AMA@auth-test.local", PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600))
                .andExpect(jsonPath("$.user.lastLoginAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString(), "$.accessToken");

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ama@auth-test.local"));
    }

    @Test
    void login_givesTheSameAnswerForWrongPassword_unknownEmail_andDisabledAccount() throws Exception {
        register("ama@auth-test.local");
        register("off@auth-test.local");
        disable("off@auth-test.local");

        String wrongPassword = failedLogin("ama@auth-test.local", "wrong password");
        String unknownEmail = failedLogin("nobody@auth-test.local", PASSWORD);
        String disabled = failedLogin("off@auth-test.local", PASSWORD);

        assertThat(wrongPassword).isEqualTo(unknownEmail).isEqualTo(disabled);
    }

    @Test
    void login_withAVeryLongPassword_isJustAWrongPassword() throws Exception {
        register("ama@auth-test.local");
        failedLogin("ama@auth-test.local", "x".repeat(500));
    }

    // ---- tokens ----

    @Test
    void withoutAToken_everythingElseReturns401AsJson() throws Exception {
        for (String url : new String[]{"/api/users/me", "/api/courses", "/api/notifications", "/api/anything"}) {
            mockMvc.perform(get(url))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().exists("WWW-Authenticate"))
                    .andExpect(jsonPath("$.status").value(401))
                    .andExpect(jsonPath("$.instance").value(url));
        }
    }

    @Test
    void theDevOnlyReminderEndpoint_doesNotExistHere() throws Exception {
        register("ama@auth-test.local");
        mockMvc.perform(post("/api/dev/reminders/run").header("Authorization", bearer("ama@auth-test.local")))
                .andExpect(status().isNotFound());
    }

    @Test
    void changedExpiredOrForeignTokens_areRejected() throws Exception {
        register("ama@auth-test.local");
        String good = bearer("ama@auth-test.local");
        Long id = userId("ama@auth-test.local");
        Instant now = Instant.now();

        int signature = good.lastIndexOf('.') + 1;
        char first = good.charAt(signature);
        String changed = good.substring(0, signature) + (first == 'A' ? 'B' : 'A') + good.substring(signature + 1);

        expectUnauthorized(changed);
        expectUnauthorized("Bearer " + token(id, "skilltrack", now.minus(Duration.ofMinutes(5))));
        expectUnauthorized("Bearer " + token(id, "someone-else", now.plus(Duration.ofMinutes(5))));
        // the helper itself makes good tokens, so the two failures above are for the right reason
        mockMvc.perform(get("/api/users/me").header("Authorization",
                "Bearer " + token(id, "skilltrack", now.plus(Duration.ofMinutes(5))))).andExpect(status().isOk());
    }

    @Test
    void aTokenStopsWorkingAsSoonAsTheAccountIsDisabled() throws Exception {
        register("ama@auth-test.local");
        String bearer = bearer("ama@auth-test.local");

        disable("ama@auth-test.local");

        expectUnauthorized(bearer);
    }

    // ---- the other modules use the real logged-in user ----

    @Test
    void coursesBelongToTheUserWhoseTokenWasSent() throws Exception {
        register("ama@auth-test.local");
        register("kofi@auth-test.local");
        String ama = bearer("ama@auth-test.local");
        String kofi = bearer("kofi@auth-test.local");

        String course = mockMvc.perform(post("/api/courses").header("Authorization", ama)
                        .contentType(MediaType.APPLICATION_JSON).content("{ \"title\": \"Ama's course\" }"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(course, "$.id");

        mockMvc.perform(get("/api/courses/" + id).header("Authorization", ama)).andExpect(status().isOk());
        mockMvc.perform(get("/api/courses/" + id).header("Authorization", kofi)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/courses").header("Authorization", kofi)).andExpect(jsonPath("$", hasSize(0)));
    }

    // ---- helpers ----

    @Autowired private jakarta.persistence.EntityManager entityManager;

    /** clear(): make Hibernate forget its cached copy, as a separate request would. */
    private void disable(String email) {
        entityManager.flush();
        jdbcTemplate.update("UPDATE users SET enabled = false WHERE email = ?", email);
        entityManager.clear();
    }

    private ResultActions postJson(String url, String json) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions register(String email) throws Exception {
        return postJson("/api/auth/register",
                "{ \"fullName\": \"Test User\", \"email\": \"" + email + "\", \"password\": \"" + PASSWORD + "\" }");
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/api/auth/login", "{ \"email\": \"" + email + "\", \"password\": \"" + password + "\" }");
    }

    private String failedLogin(String email, String password) throws Exception {
        return login(email, password).andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
    }

    private String bearer(String email) throws Exception {
        String json = login(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(json, "$.accessToken");
    }

    private void expectUnauthorized(String bearer) throws Exception {
        mockMvc.perform(get("/api/users/me").header("Authorization", bearer)).andExpect(status().isUnauthorized());
    }

    private Long userId(String email) {
        return jdbcTemplate.queryForObject("SELECT id FROM users WHERE email = ?", Long.class, email);
    }

    private String token(Long userId, String issuer, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(userId.toString())
                .issuedAt(expiresAt.minus(Duration.ofHours(1))).expiresAt(expiresAt).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
