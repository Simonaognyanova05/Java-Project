package com.smartshipment.security;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class AdminAuthenticationIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired AdminAccountRepository accounts;

    @BeforeEach
    void seedAdmin() {
        TestAdminAccount.seed(accounts);
    }

    @Test
    void passwordChangesInDatabaseApplyToNewLoginsWithoutRestart() throws Exception {
        accounts.saveAndFlush(new AdminAccount("e2e-admin", AdminPasswords.encoder().encode("replacement-test-password")));
        Cookie token = csrfCookie(null);
        mvc.perform(post("/api/auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                        .param("username", "e2e-admin").param("password", "test-admin-password"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                        .param("username", "e2e-admin").param("password", "replacement-test-password"))
                .andExpect(status().isNoContent());
    }

    @Test
    void emptyAdminTableDisallowsLoginButDoesNotBlockPublicTracking() throws Exception {
        accounts.deleteAll();
        Cookie token = csrfCookie(null);
        mvc.perform(post("/api/auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                        .param("username", "e2e-admin").param("password", "test-admin-password"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tracking/missing")).andExpect(status().isNotFound());
    }

    @Test
    void anonymousClientsCanTrackButCannotReadManagementOrSwagger() throws Exception {
        mvc.perform(get("/api/auth/session")).andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(false))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(cookie().exists("XSRF-TOKEN"));
        mvc.perform(get("/api/tracking/missing")).andExpect(status().isNotFound());
        for (String path : new String[] {"/api/shipments", "/api/shipments/1", "/api/shipments/1/history",
                "/api/shipments/1/qr-code", "/api/customers", "/api/trips", "/api/employees", "/api/vehicles",
                "/v3/api-docs", "/swagger-ui/index.html"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").value(401));
        }
        Cookie token = csrfCookie(null);
        mvc.perform(post("/api/shipments").cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void csrfProtectsLoginLogoutAndManagementWrites() throws Exception {
        mvc.perform(post("/api/auth/login").param("username", "e2e-admin").param("password", "test-admin-password"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/shipments").with(user("e2e-admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").with(user("e2e-admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/logout")).andExpect(status().isNotFound());
    }

    @Test
    void invalidCredentialsDoNotCreateAnAuthenticatedSession() throws Exception {
        Cookie token = csrfCookie(null);
        mvc.perform(post("/api/auth/login").cookie(token).header("X-XSRF-TOKEN", token.getValue())
                        .param("username", "e2e-admin").param("password", "wrong"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Invalid username or password."));
        mvc.perform(get("/api/auth/session")).andExpect(jsonPath("$.authenticated").value(false));
    }

    @Test
    void realLoginRotatesTheSessionAndLogoutRevokesIt() throws Exception {
        Cookie token = csrfCookie(null);
        MockHttpSession initialSession = new MockHttpSession();
        String oldId = initialSession.getId();
        MvcResult login = mvc.perform(post("/api/auth/login").session(initialSession)
                        .cookie(token).header("X-XSRF-TOKEN", token.getValue())
                        .param("username", "e2e-admin").param("password", "test-admin-password"))
                .andExpect(status().isNoContent()).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(session.getId()).isNotEqualTo(oldId);
        mvc.perform(get("/api/auth/session").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.authenticated").value(true)).andExpect(jsonPath("$.username").value("e2e-admin"));
        mvc.perform(get("/api/shipments").session(session)).andExpect(status().isOk());
        Cookie newToken = csrfCookie(session);
        mvc.perform(post("/api/shipments").session(session).cookie(newToken)
                        .header("X-XSRF-TOKEN", newToken.getValue()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/logout").session(session).cookie(newToken).header("X-XSRF-TOKEN", newToken.getValue()))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/api/shipments")).andExpect(status().isUnauthorized());
    }

    @Test
    void anAuthenticatedUserWithoutTheAdminRoleCannotReadManagement() throws Exception {
        mvc.perform(get("/api/shipments").with(user("customer").roles("CUSTOMER")))
                .andExpect(status().isForbidden());
    }

    private Cookie csrfCookie(MockHttpSession session) throws Exception {
        var request = get("/api/auth/session");
        if (session != null) request.session(session);
        Cookie token = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getCookie("XSRF-TOKEN");
        assertThat(token).isNotNull();
        assertThat(token.isHttpOnly()).isFalse();
        return token;
    }
}
