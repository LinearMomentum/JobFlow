package com.jobflow.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI jobFlowOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("JobFlow API")
                        .version("v1")
                        .description("JobFlow 本地面试准备与复盘工具 API"));
    }
}
