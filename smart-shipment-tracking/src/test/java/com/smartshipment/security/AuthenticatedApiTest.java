package com.smartshipment.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WithMockUser(username = "e2e-admin", roles = "ADMIN")
@Import(AuthenticatedApiTest.Configuration.class)
public @interface AuthenticatedApiTest {
    @TestConfiguration(proxyBeanMethods = false)
    class Configuration {
        @Bean
        MockMvcBuilderCustomizer authenticatedRequests() {
            return builder -> builder.defaultRequest(get("/").with(csrf()));
        }
    }
}
