package com.safesense.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Test
    void fullReportLifecycle() throws Exception {
        String citizen = login("citizen@safesense.com", "Citizen@123");
        String admin = login("admin@safesense.com", "Admin@123");

        String created = mvc.perform(post("/api/reports").header("Authorization", "Bearer " + citizen)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"FAULTY_STREETLIGHT","description":"Two lights are out on this corner since Monday.",
                                 "lat":13.0880,"lng":80.2560}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REPORTED"))
                .andExpect(jsonPath("$.history", hasSize(1)))
                .andExpect(jsonPath("$.mine").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(created).get("id").asLong();

        mvc.perform(get("/api/reports/mine").header("Authorization", "Bearer " + citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", hasItem((int) id)));

        // citizens cannot change status
        mvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", "Bearer " + citizen)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());

        // government verifies, then assigning without a team fails, then assigns, then resolves
        mvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\",\"note\":\"Checked on site\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"))
                .andExpect(jsonPath("$.history", hasSize(2)));

        mvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ASSIGNED\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ASSIGNED\",\"assignedTo\":\"Electrical Dept\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignedTo").value("Electrical Dept"));

        mvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\",\"note\":\"Replaced lamps\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.history", hasSize(5)));

        // cannot move backwards
        mvc.perform(patch("/api/reports/" + id + "/status").header("Authorization", "Bearer " + admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isBadRequest());

        // the reporter was notified
        mvc.perform(get("/api/notifications").header("Authorization", "Bearer " + citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("REPORT_STATUS"));
    }

    @Test
    void invalidReportIsRejectedWithFieldErrors() throws Exception {
        String citizen = login("citizen@safesense.com", "Citizen@123");
        mvc.perform(post("/api/reports").header("Authorization", "Bearer " + citizen)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"FAULTY_STREETLIGHT\",\"description\":\"short\",\"lat\":200}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.description").exists())
                .andExpect(jsonPath("$.fieldErrors.lat").exists())
                .andExpect(jsonPath("$.fieldErrors.lng").exists());
    }

    @Test
    void upvoteTogglesAndPhotoValidation() throws Exception {
        String citizen = login("citizen@safesense.com", "Citizen@123");
        String guardian = login("arjun@safesense.com", "Citizen@123");
        String created = mvc.perform(post("/api/reports").header("Authorization", "Bearer " + citizen)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"UNSAFE_LOCATION\",\"description\":\"Very dark and empty underpass at night.\",\"lat\":13.0800,\"lng\":80.2700}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(created).get("id").asLong();

        mvc.perform(post("/api/reports/" + id + "/upvote").header("Authorization", "Bearer " + guardian))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upvoted").value(true))
                .andExpect(jsonPath("$.upvoteCount").value(1));
        mvc.perform(post("/api/reports/" + id + "/upvote").header("Authorization", "Bearer " + guardian))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upvoted").value(false));
        mvc.perform(post("/api/reports/" + id + "/upvote").header("Authorization", "Bearer " + citizen))
                .andExpect(status().isBadRequest());

        MockMultipartFile notAnImage = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
        mvc.perform(multipart("/api/reports/" + id + "/photos").file(notAnImage).header("Authorization", "Bearer " + citizen))
                .andExpect(status().isBadRequest());

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        MockMultipartFile image = new MockMultipartFile("file", "photo.png", "image/png", png);
        mvc.perform(multipart("/api/reports/" + id + "/photos").file(image).header("Authorization", "Bearer " + citizen))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos", hasSize(1)));
    }

    @Test
    void governmentQueueIsPrioritised() throws Exception {
        String admin = login("admin@safesense.com", "Admin@123");
        String res = mvc.perform(get("/api/gov/issues").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", not(empty())))
                .andReturn().getResponse().getContentAsString();
        JsonNode content = mapper.readTree(res).get("content");
        for (int i = 1; i < content.size(); i++) {
            double prev = content.get(i - 1).get("priorityScore").asDouble();
            double cur = content.get(i).get("priorityScore").asDouble();
            org.assertj.core.api.Assertions.assertThat(prev).isGreaterThanOrEqualTo(cur);
        }
    }

    private String login(String email, String password) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(res).get("token").asText();
    }
}
