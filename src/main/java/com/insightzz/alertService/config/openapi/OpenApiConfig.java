package com.insightzz.alertService.config.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI description of the alertService (F22). Swagger UI: {@code /swagger-ui.html}, spec: {@code /v3/api-docs}.
 * Documentation only: no endpoint, path, JSON field or status code depends on this class.
 * Both are on by default and in the local profile; production turns them off with SWAGGER_ENABLED=false.
 */
@Configuration
public class OpenApiConfig {

    static {
        // CreateAlertRequest.payload is a JsonNode (any JSON object); springdoc would show it as a string.
        SpringDocUtils.getConfig().replaceWithSchema(JsonNode.class, new ObjectSchema());
    }

    static final String DESCRIPTION = """
            Sends defect alerts from the Insightzz inspection systems (DPC, conveyor) to plant staff on WhatsApp \
            and carries their button choice back to the plant.

            **Flow**
            1. **Main server creates the alert**: `POST /api/alerts/internal/create` (the plant's data sync posts \
            defects to the main server, which calls this service).
            2. **WhatsApp**: the alert goes out through the provider set for the site: Zotoc (old) or \
            Meta WhatsApp Cloud API (new), with three buttons: *Raise Alarm*, *Skip 3 days*, *False Defect*.
            3. **Button tap**: Meta calls `POST /whatsapp/webhook` (Zotoc calls `POST /api/alerts/action`). \
            The first tap wins; the action is stored as pending for the plant.
            4. **Plant polls**: `GET /api/alerts/{product}/{location}/pendingRaiseAlarm` about every 3 s, one action at a time.
            5. **Plant ACK**: `POST /api/alerts/{location}/raiseAlarm` after it has carried out the action \
            (e.g. PLC alarm for 120 s); SUCCESS closes the alert and tells the person who tapped.

            Business answers come back as HTTP 200 with a `status` field (SUCCESS, FAILURE, NO_DATA, IGNORED): \
            the plant scripts read that field, not the HTTP code.
            """;

    @Bean
    public OpenAPI alertServiceOpenApi(ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties build = buildProperties.getIfAvailable();
        String version = build == null ? "dev" : build.getVersion();
        return new OpenAPI()
                .info(new Info()
                        .title("Insightzz Alert Service")
                        .version(version)
                        .description(DESCRIPTION))
                .servers(List.of(new Server().url("/").description("This alertService (open Swagger on the service, e.g. http://localhost:8097)")))
                .tags(List.of(
                        new Tag().name(ApiTags.CREATE).description("Called by the main server backend when the plant reports a defect"),
                        new Tag().name(ApiTags.PLANT).description("Called by the plant machine: poll for the next action, then confirm it (ACK)"),
                        new Tag().name(ApiTags.BUTTON).description("A WhatsApp button press (Zotoc path; on Meta the webhook calls the same logic)"),
                        new Tag().name(ApiTags.ZOTOC).description("Read-only lookups used by the Zotoc bot (conveyor only; removed with Zotoc)"),
                        new Tag().name(ApiTags.META).description("Meta WhatsApp Cloud API webhook: verification and button taps")));
    }
}
