package com.insightzz.alertService.config.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.insightzz.alertService.client.ZoTokClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** F22: the OpenAPI spec lists the 9 operations with their tags, summaries and examples. */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocsTest {

    @MockitoBean
    private ZoTokClient zoTokClient;

    @Autowired
    private MockMvc mockMvc;

    private JsonNode spec() throws Exception {
        String body = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new ObjectMapper().readTree(body);
    }

    @Test
    void specListsAllNineOperationsWithTheirTags() throws Exception {
        JsonNode paths = spec().path("paths");

        Map<String, String> tagByOperation = new TreeMap<>();
        Iterator<Map.Entry<String, JsonNode>> it = paths.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> path = it.next();
            path.getValue().fields().forEachRemaining(op -> {
                JsonNode tags = op.getValue().path("tags");
                assertThat(tags).as("tags of %s %s", op.getKey(), path.getKey()).hasSize(1);
                assertThat(op.getValue().path("summary").asText())
                        .as("summary of %s %s", op.getKey(), path.getKey()).isNotBlank();
                tagByOperation.put(op.getKey().toUpperCase() + " " + path.getKey(), tags.get(0).asText());
            });
        }

        assertThat(tagByOperation).isEqualTo(new TreeMap<>(Map.of(
                "POST /api/alerts/internal/create", ApiTags.CREATE,
                "GET /api/alerts/{product}/{location}/pendingRaiseAlarm", ApiTags.PLANT,
                "POST /api/alerts/{location}/raiseAlarm", ApiTags.PLANT,
                "POST /api/alerts/action", ApiTags.BUTTON,
                "GET /api/alerts/status", ApiTags.ZOTOC,
                "GET /api/alerts/details", ApiTags.ZOTOC,
                "GET /api/alerts/history", ApiTags.ZOTOC,
                "GET /whatsapp/webhook", ApiTags.META,
                "POST /whatsapp/webhook", ApiTags.META)));
    }

    @Test
    void infoTagsAndExamplesArePresent() throws Exception {
        JsonNode spec = spec();
        assertThat(spec.path("info").path("title").asText()).isEqualTo("Insightzz Alert Service");
        assertThat(spec.path("info").path("version").asText()).isNotBlank();

        List<String> tagNames = spec.path("tags").findValuesAsText("name");
        assertThat(tagNames).containsExactly(
                ApiTags.CREATE, ApiTags.PLANT, ApiTags.BUTTON, ApiTags.ZOTOC, ApiTags.META);

        JsonNode paths = spec.path("paths");
        // Request examples (DPC UTCL-Baga create, ACK) and the business answers in the 200 examples
        assertThat(paths.at("/~1api~1alerts~1internal~1create/post/requestBody/content/application~1json/examples")
                .has("DPC UTCL-Baga")).isTrue();
        assertThat(paths.at("/~1api~1alerts~1{location}~1raiseAlarm/post/requestBody/content/application~1json/examples")
                .has("SUCCESS ACK")).isTrue();
        assertThat(examples(paths, "/~1api~1alerts~1{location}~1raiseAlarm/post"))
                .contains("SUCCESS", "FAILURE");
        assertThat(examples(paths, "/~1api~1alerts~1{product}~1{location}~1pendingRaiseAlarm/get"))
                .contains("SUCCESS", "NO_DATA");
        assertThat(examples(paths, "/~1api~1alerts~1action/post")).contains("SUCCESS", "IGNORED");
        // The undeclared {location} of raiseAlarm is documented as a path parameter
        assertThat(paths.at("/~1api~1alerts~1{location}~1raiseAlarm/post/parameters").findValuesAsText("name"))
                .contains("location");
        // Webhook: 403 for verification, 401 for events
        assertThat(paths.at("/~1whatsapp~1webhook/get/responses").has("403")).isTrue();
        assertThat(paths.at("/~1whatsapp~1webhook/post/responses").has("401")).isTrue();
        // payload (JsonNode) is an object: DPC or conveyor defect
        JsonNode payload = spec.at("/components/schemas/CreateAlertRequest/properties/payload");
        assertThat(payload.path("type").asText()).isEqualTo("object");
        assertThat(payload.path("oneOf")).hasSize(2);
        // DTO fields documented
        assertThat(spec.at("/components/schemas/RaiseAlarmRequest/properties/status/description").asText()).isNotBlank();
    }

    @Test
    void swaggerUiIsServed() throws Exception {
        mockMvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
    }

    private static List<String> examples(JsonNode paths, String pointer) {
        JsonNode ex = paths.at(pointer + "/responses/200/content/application~1json/examples");
        List<String> names = new java.util.ArrayList<>();
        ex.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
