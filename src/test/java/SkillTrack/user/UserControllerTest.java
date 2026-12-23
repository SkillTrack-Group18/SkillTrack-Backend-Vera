package SkillTrack.user;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Full-stack profile tests with a real login (rolled back after each test). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class UserControllerTest {

    private static final String EMAIL = "profile@user-test.local";
    private static final String PASSWORD = "first password";

    @Autowired private MockMvc mockMvc;

    private String bearer;

    @BeforeEach
    void registerAndLogIn() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                { "fullName": "Ama", "email": "%s", "password": "%s", "timezone": "Africa/Accra" }
                """.formatted(EMAIL, PASSWORD))).andExpect(status().isCreated());
        bearer = "Bearer " + JsonPath.read(login(PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.accessToken");
    }

    @Test
    void updateProfile_savesTheNewValues() throws Exception {
        putJson("/api/users/me", """
                { "fullName": " Ama Mensah ", "bio": "Learning Java", "avatarUrl": "https://example.com/a.png",
                  "timezone": "Europe/London", "dailyStudyGoalMinutes": 90 }
                """).andExpect(status().isOk());

        mockMvc.perform(get("/api/users/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.fullName").value("Ama Mensah"))
                .andExpect(jsonPath("$.bio").value("Learning Java"))
                .andExpect(jsonPath("$.avatarUrl").value("https://example.com/a.png"))
                .andExpect(jsonPath("$.timezone").value("Europe/London"))
                .andExpect(jsonPath("$.dailyStudyGoalMinutes").value(90));
    }

    @Test
    void updateProfile_keepsTimezoneAndGoalWhenLeftOut_andIgnoresEmailAndRole() throws Exception {
        putJson("/api/users/me", "{ \"fullName\": \"Ama\", \"email\": \"other@x.com\", \"role\": \"ADMIN\" }");

        mockMvc.perform(get("/api/users/me").header("Authorization", bearer))
                .andExpect(jsonPath("$.timezone").value("Africa/Accra"))
                .andExpect(jsonPath("$.dailyStudyGoalMinutes").value(60))
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void updateProfile_rejectsBadValues() throws Exception {
        putJson("/api/users/me", """
                { "fullName": "", "avatarUrl": "javascript:alert(1)", "dailyStudyGoalMinutes": 4 }
                """).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").isNotEmpty())
                .andExpect(jsonPath("$.errors.avatarUrl").isNotEmpty())
                .andExpect(jsonPath("$.errors.dailyStudyGoalMinutes").isNotEmpty());

        // PostgreSQL knows this name but Java does not: it would break the reminder job.
        putJson("/api/users/me", "{ \"fullName\": \"Ama\", \"timezone\": \"Factory\" }")
                .andExpect(status().isBadRequest());
    }

    @Test
    void changePassword_onlyTheNewPasswordWorksAfterwards() throws Exception {
        putJson("/api/users/me/password",
                "{ \"currentPassword\": \"" + PASSWORD + "\", \"newPassword\": \"second password\" }")
                .andExpect(status().isNoContent());

        login(PASSWORD).andExpect(status().isUnauthorized());
        login("second password").andExpect(status().isOk());
    }

    @Test
    void changePassword_needsTheCorrectCurrentPassword_andAnAllowedNewOne() throws Exception {
        putJson("/api/users/me/password",
                "{ \"currentPassword\": \"wrong\", \"newPassword\": \"second password\" }")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Current password is not correct"));
        putJson("/api/users/me/password",
                "{ \"currentPassword\": \"" + PASSWORD + "\", \"newPassword\": \"short\" }")
                .andExpect(status().isBadRequest());

        login(PASSWORD).andExpect(status().isOk());
    }

    private ResultActions putJson(String url, String json) throws Exception {
        return mockMvc.perform(put(url).header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions login(String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"email\": \"" + EMAIL + "\", \"password\": \"" + password + "\" }"));
    }
}
