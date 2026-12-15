package com.safesense.integration;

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

/**
 * Guardian alerts with no outside provider configured (the test profile clears all credentials):
 * in-app delivery works, every other channel reports honestly that it was skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GuardianAlertsIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void sosReachesGuardiansAndReportsEachChannel() throws Exception {
        String owner = register("Alert Owner", "alert.owner@example.com");
        String helper = register("Helper Person", "alert.helper@example.com");

        // phone numbers are stored in international format
        String amma = mvc.perform(post("/api/guardians").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Amma\",\"phone\":\"98400 12345\",\"relationship\":\"Mother\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value("+919840012345"))
                .andExpect(jsonPath("$.registeredUser").value(false))
                .andExpect(jsonPath("$.telegramConnected").value(false))
                .andReturn().getResponse().getContentAsString();
        long ammaId = mapper.readTree(amma).get("id").asLong();

        mvc.perform(post("/api/guardians").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Short\",\"phone\":\"123456\"}"))
                .andExpect(status().isBadRequest());

        String friend = mvc.perform(post("/api/guardians").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Helper Person\",\"email\":\"alert.helper@example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.registeredUser").value(true))
                .andReturn().getResponse().getContentAsString();
        long friendId = mapper.readTree(friend).get("id").asLong();

        mvc.perform(get("/api/guardians/channels").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoAccount").value(false))
                .andExpect(jsonPath("$.channels[0].channel").value("IN_APP"))
                .andExpect(jsonPath("$.channels[0].configured").value(true))
                .andExpect(jsonPath("$.channels[?(@.channel=='TELEGRAM')].configured", contains(false)))
                .andExpect(jsonPath("$.channels[?(@.channel=='EMAIL')].configured", contains(false)));

        // test alerts: in-app for a registered guardian, an honest "skipped" for the other
        mvc.perform(post("/api/guardians/" + friendId + "/test").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].channel").value("IN_APP"))
                .andExpect(jsonPath("$[0].status").value("SENT"));
        mvc.perform(post("/api/guardians/" + ammaId + "/test").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].channel").value("NONE"))
                .andExpect(jsonPath("$[0].status").value("SKIPPED"))
                .andExpect(jsonPath("$[0].delivered").value(false));

        // Telegram invites need a bot token
        mvc.perform(get("/api/guardians/" + ammaId + "/telegram-invite").header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest());

        // SOS: one guardian reached in-app, delivery lines carry guardian id and phone for the phone fallback
        String sos = mvc.perform(post("/api/sos").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"lat\":13.0827,\"lng\":80.2707}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notifiedCount").value(1))
                .andExpect(jsonPath("$.trackingUrl", containsString("/track/")))
                .andExpect(jsonPath("$.deliveries[?(@.guardianId==" + ammaId + ")].guardianPhone", hasItem("+919840012345")))
                .andExpect(jsonPath("$.deliveries[?(@.guardianId==" + friendId + " && @.channel=='IN_APP')].status", contains("SENT")))
                .andReturn().getResponse().getContentAsString();
        long sosId = mapper.readTree(sos).get("id").asLong();

        mvc.perform(get("/api/notifications").header("Authorization", "Bearer " + helper))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("SOS_ALERT"))
                .andExpect(jsonPath("$.content[0].link", containsString("/track/")));

        mvc.perform(post("/api/sos/" + sosId + "/resolve").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));
        mvc.perform(get("/api/notifications").header("Authorization", "Bearer " + helper))
                .andExpect(jsonPath("$.content[0].type").value("SOS_RESOLVED"));

        // test alerts are rate limited per guardian (3 per hour)
        mvc.perform(post("/api/guardians/" + friendId + "/test").header("Authorization", "Bearer " + owner)).andExpect(status().isOk());
        mvc.perform(post("/api/guardians/" + friendId + "/test").header("Authorization", "Bearer " + owner)).andExpect(status().isOk());
        mvc.perform(post("/api/guardians/" + friendId + "/test").header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("test alerts")));
    }

    @Test
    void sharedDemoAccountIsFlaggedAndPublicEndpointsAreSafe() throws Exception {
        String demo = login("citizen@safesense.com", "Citizen@123");
        mvc.perform(get("/api/guardians/channels").header("Authorization", "Bearer " + demo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoAccount").value(true));

        mvc.perform(get("/api/public/notify-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.in_app").value(true))
                .andExpect(jsonPath("$.telegram").value(false));

        // without a bot token (and the matching secret header) the webhook refuses updates
        mvc.perform(post("/api/public/telegram/webhook").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"update_id\":1,\"message\":{\"chat\":{\"id\":5},\"text\":\"/start abcdefgh\"}}"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/uploads/not-a-real-file.jpg")).andExpect(status().isNotFound());
    }

    private String register(String name, String email) throws Exception {
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"Passw0rd!\",\"phone\":\"+91 90000 55555\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(res).get("token").asText();
    }

    private String login(String email, String password) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(res).get("token").asText();
    }
}
