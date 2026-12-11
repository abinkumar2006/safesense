package com.safesense.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void registerLoginAndMe() throws Exception {
        String body = """
                {"fullName":"Test Person","email":"test.person@example.com","password":"Passw0rd!","phone":"+91 90000 12345"}
                """;
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token", not(emptyOrNullString())))
                .andExpect(jsonPath("$.user.role").value("CITIZEN"));

        // duplicate email -> 409 with the standard error body
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value(containsString("already exists")));

        String token = login("test.person@example.com", "Passw0rd!");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("test.person@example.com"));
    }

    @Test
    void seededDemoAccountsCanLogIn() throws Exception {
        login("citizen@safesense.com", "Citizen@123");
        login("admin@safesense.com", "Admin@123");
    }

    @Test
    void invalidCredentialsAndMissingTokenAreRejected() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"citizen@safesense.com\",\"password\":\"wrong-password1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registrationIsValidated() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\",\"email\":\"not-an-email\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists());
    }

    @Test
    void citizenCannotOpenGovernmentDashboard() throws Exception {
        String citizen = login("citizen@safesense.com", "Citizen@123");
        mvc.perform(get("/api/gov/dashboard").header("Authorization", "Bearer " + citizen))
                .andExpect(status().isForbidden());

        String admin = login("admin@safesense.com", "Admin@123");
        mvc.perform(get("/api/gov/dashboard").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.openReports").isNumber());
    }

    @Test
    void safetyScoreReturnsExplanation() throws Exception {
        String citizen = login("citizen@safesense.com", "Citizen@123");
        mvc.perform(get("/api/safety/score").param("lat", "13.1000").param("lng", "80.2721").param("hour", "22")
                        .header("Authorization", "Bearer " + citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score", allOf(greaterThanOrEqualTo(0), lessThanOrEqualTo(100))))
                .andExpect(jsonPath("$.headline", not(emptyOrNullString())))
                .andExpect(jsonPath("$.factors", hasSize(8)));
    }

    private String login(String email, String password) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = mapper.readTree(res);
        return node.get("token").asText();
    }
}
