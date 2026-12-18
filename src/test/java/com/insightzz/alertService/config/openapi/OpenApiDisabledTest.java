package com.insightzz.alertService.config.openapi;

import com.insightzz.alertService.client.ZoTokClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** F22: production can switch Swagger off (SWAGGER_ENABLED=false -> springdoc.*.enabled=false). */
@SpringBootTest(properties = {"springdoc.api-docs.enabled=false", "springdoc.swagger-ui.enabled=false"})
@AutoConfigureMockMvc
class OpenApiDisabledTest {

    @MockitoBean
    private ZoTokClient zoTokClient;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void specAndUiAreGoneWhenDisabled() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
        mockMvc.perform(get("/swagger-ui.html")).andExpect(status().isNotFound());
    }

    @Test
    void productionPropertiesTieBothSwitchesToSwaggerEnabled() throws Exception {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            p.load(in);
        }
        assertThat(p.getProperty("springdoc.api-docs.enabled")).isEqualTo("${SWAGGER_ENABLED:true}");
        assertThat(p.getProperty("springdoc.swagger-ui.enabled")).isEqualTo("${SWAGGER_ENABLED:true}");
        assertThat(p.getProperty("springdoc.swagger-ui.path")).isEqualTo("/swagger-ui.html");
    }
}
