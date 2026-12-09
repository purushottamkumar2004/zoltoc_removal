package com.insightzz.alertService;

import com.insightzz.alertService.client.ZoTokClient;
import com.insightzz.alertService.config.SchedulingConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class AlertServiceApplicationTests {

	@MockitoBean
	private ZoTokClient zoTokClient;

	@Autowired
	private ApplicationContext context;

	@Value("${spring.datasource.url}")
	private String datasourceUrl;

	@Test
	void contextLoads() {
	}

	@Test
	void testsUseInMemoryH2AndNoScheduler() {
		// Guards against a test run ever pointing at the production database
		assertThat(datasourceUrl).startsWith("jdbc:h2:mem:");
		assertThat(context.getBeanNamesForType(SchedulingConfig.class)).isEmpty();
	}

}
