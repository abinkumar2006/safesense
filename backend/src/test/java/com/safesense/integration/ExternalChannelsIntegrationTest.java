package com.safesense.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.safesense.service.notification.TelegramBot;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Telegram, Brevo email and Twilio SMS/WhatsApp against a local fake of each provider's API, so the whole
 * path - invite link, Telegram "Start" via webhook, SOS fan-out, request formats - runs without real accounts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExternalChannelsIntegrationTest {

    record Call(String path, String auth, String apiKey, String body) { }

    private static final Queue<Call> CALLS = new ConcurrentLinkedQueue<>();
    private static final HttpServer FAKE = startFake();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private TelegramBot telegram;

    @DynamicPropertySource
    static void providers(DynamicPropertyRegistry r) {
        String base = "http://localhost:" + FAKE.getAddress().getPort();
        r.add("spring.datasource.url", () -> "jdbc:h2:mem:alerts;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1");
        r.add("app.demo.seed", () -> "false");
        r.add("app.alerts.telegram.bot-token", () -> "123456:TEST-TOKEN");
        r.add("app.alerts.telegram.mode", () -> "polling");
        r.add("app.alerts.telegram.api-base", () -> base);
        r.add("app.alerts.email.brevo-api-key", () -> "xkeysib-test");
        r.add("app.alerts.email.from", () -> "alerts@safesense.app");
        r.add("app.alerts.email.api-url", () -> base + "/brevo");
        r.add("app.alerts.twilio.account-sid", () -> "AC123");
        r.add("app.alerts.twilio.auth-token", () -> "twilio-secret");
        r.add("app.alerts.twilio.sms-from", () -> "+15005550006");
        r.add("app.alerts.twilio.whatsapp-from", () -> "+14155238886");
        r.add("app.alerts.twilio.api-base", () -> base);
    }

    @AfterAll
    static void stop() {
        FAKE.stop(0);
    }

    @Test
    void inviteStartAndSosReachEveryProvider() throws Exception {
        for (int i = 0; i < 50 && !telegram.ready(); i++) Thread.sleep(100);
        assertThat(telegram.username()).isEqualTo("TestSafeBot");
        assertThat(telegram.mode()).isEqualTo("polling");

        mvc.perform(get("/api/public/notify-status"))
                .andExpect(jsonPath("$.telegram").value(true))
                .andExpect(jsonPath("$.email").value(true))
                .andExpect(jsonPath("$.sms").value(true))
                .andExpect(jsonPath("$.whatsapp").value(true))
                .andExpect(jsonPath("$.telegramBot").value("TestSafeBot"));

        String owner = register("Kavya Iyer", "kavya.iyer@gmail.com");
        String created = mvc.perform(post("/api/guardians").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Lakshmi Iyer\",\"phone\":\"98400 12345\",\"email\":\"lakshmi.iyer@gmail.com\",\"relationship\":\"Mother\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(created).get("id").asLong();

        // personal invite link
        String invite = mvc.perform(get("/api/guardians/" + id + "/telegram-invite").header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url", startsWith("https://t.me/TestSafeBot?start=")))
                .andExpect(jsonPath("$.shareText", containsString("Lakshmi")))
                .andExpect(jsonPath("$.connected").value(false))
                .andReturn().getResponse().getContentAsString();
        String url = mapper.readTree(invite).get("url").asText();
        String code = url.substring(url.indexOf("start=") + 6);

        // a request without the webhook secret is refused
        mvc.perform(post("/api/public/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", "wrong")
                        .contentType(MediaType.APPLICATION_JSON).content(update("/start " + code)))
                .andExpect(status().isForbidden());

        // the guardian presses Start: Telegram calls the webhook with "/start <code>"
        CALLS.clear();
        mvc.perform(post("/api/public/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", telegram.webhookSecret())
                        .contentType(MediaType.APPLICATION_JSON).content(update("/start " + code)))
                .andExpect(status().isOk());
        JsonNode welcome = json(only("/sendMessage"));
        assertThat(welcome.get("chat_id").asLong()).isEqualTo(777L);
        assertThat(welcome.get("text").asText()).contains("connected").contains("Kavya Iyer");

        mvc.perform(get("/api/guardians").header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$[0].telegramConnected").value(true));

        // SOS: every channel is used and reported
        CALLS.clear();
        mvc.perform(post("/api/sos").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"lat\":13.0827,\"lng\":80.2707}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.notifiedCount").value(1))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='TELEGRAM')].status", contains("SENT")))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='EMAIL')].status", contains("SENT")))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='WHATSAPP')].status", contains("SENT")))
                .andExpect(jsonPath("$.deliveries[?(@.channel=='SMS')].status", contains("SENT")));

        JsonNode tg = json(only("/sendMessage"));
        assertThat(tg.get("chat_id").asLong()).isEqualTo(777L);
        assertThat(tg.get("parse_mode").asText()).isEqualTo("HTML");
        assertThat(tg.get("text").asText()).contains("SOS").contains("Kavya").contains("/track/");
        JsonNode pin = json(only("/sendLocation"));
        assertThat(pin.get("latitude").asDouble()).isEqualTo(13.0827);

        Call brevo = only("/brevo");
        assertThat(brevo.apiKey()).isEqualTo("xkeysib-test");
        JsonNode mail = json(brevo);
        assertThat(mail.at("/to/0/email").asText()).isEqualTo("lakshmi.iyer@gmail.com");
        assertThat(mail.at("/sender/email").asText()).isEqualTo("alerts@safesense.app");
        assertThat(mail.get("subject").asText()).contains("SOS").contains("Kavya");
        assertThat(mail.get("htmlContent").asText()).contains("Open live location").contains("112");

        List<Call> twilio = CALLS.stream().filter(c -> c.path().endsWith("/Accounts/AC123/Messages.json")).toList();
        assertThat(twilio).hasSize(2);
        String expectedAuth = "Basic " + Base64.getEncoder().encodeToString("AC123:twilio-secret".getBytes(StandardCharsets.UTF_8));
        assertThat(twilio).allSatisfy(c -> assertThat(c.auth()).isEqualTo(expectedAuth));
        List<String> forms = twilio.stream().map(c -> URLDecoder.decode(c.body(), StandardCharsets.UTF_8)).toList();
        assertThat(forms).anySatisfy(f -> assertThat(f).contains("To=+919840012345").contains("From=+15005550006").contains("/track/"));
        assertThat(forms).anySatisfy(f -> assertThat(f).contains("To=whatsapp:+919840012345").contains("From=whatsapp:+14155238886"));

        // /stop in Telegram turns the alerts off again
        mvc.perform(post("/api/public/telegram/webhook").header("X-Telegram-Bot-Api-Secret-Token", telegram.webhookSecret())
                        .contentType(MediaType.APPLICATION_JSON).content(update("/stop")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/guardians").header("Authorization", "Bearer " + owner))
                .andExpect(jsonPath("$[0].telegramConnected").value(false));
    }

    // ------------------------------------------------------------------ helpers

    private static String update(String text) {
        return "{\"update_id\":10,\"message\":{\"message_id\":1,\"chat\":{\"id\":777,\"type\":\"private\"},"
                + "\"from\":{\"id\":777,\"first_name\":\"Lakshmi\"},\"text\":\"" + text + "\"}}";
    }

    private Call only(String suffix) {
        List<Call> found = CALLS.stream().filter(c -> c.path().endsWith(suffix)).toList();
        assertThat(found).as("calls ending in " + suffix).hasSize(1);
        return found.get(0);
    }

    private JsonNode json(Call c) throws IOException {
        return mapper.readTree(c.body());
    }

    private String register(String name, String email) throws Exception {
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"Passw0rd!\",\"phone\":\"+91 98765 43210\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(res).get("token").asText();
    }

    /** A tiny stand-in for api.telegram.org, Brevo and Twilio that records every request. */
    private static HttpServer startFake() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                if (!path.endsWith("/getUpdates")) {
                    CALLS.add(new Call(path, exchange.getRequestHeaders().getFirst("Authorization"),
                            exchange.getRequestHeaders().getFirst("api-key"), body));
                }
                int status = 200;
                String reply;
                if (path.endsWith("/getMe")) {
                    reply = "{\"ok\":true,\"result\":{\"id\":42,\"is_bot\":true,\"first_name\":\"SAFE SENSE\",\"username\":\"TestSafeBot\"}}";
                } else if (path.endsWith("/getUpdates")) {
                    reply = "{\"ok\":true,\"result\":[]}";
                } else if (path.startsWith("/bot")) {
                    reply = "{\"ok\":true,\"result\":true}";
                } else if (path.equals("/brevo")) {
                    status = 201;
                    reply = "{\"messageId\":\"<test@smtp-relay.brevo.com>\"}";
                } else if (path.contains("/Messages.json")) {
                    status = 201;
                    reply = "{\"sid\":\"SM123\",\"status\":\"queued\"}";
                } else {
                    status = 404;
                    reply = "{}";
                }
                byte[] out = reply.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, out.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(out);
                }
            });
            server.setExecutor(Executors.newFixedThreadPool(4));
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
