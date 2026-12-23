package org.timetracker.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.timetracker.security.AppUserPrincipal;
import org.timetracker.support.IntegrationTest;
import org.timetracker.support.TestData;
import org.timetracker.user.Role;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class WebSecurityTest extends IntegrationTest {

    @Autowired
    MockMvc mvc;

    AppUserPrincipal alice;
    AppUserPrincipal erik;
    AppUserPrincipal boss;

    static final String PREVIEW = """
            {"mode":"AGGREGATE","dimensions":["USER"],"measures":["HOURS"],"filters":{"period":"ALL_TIME"}}""";

    @BeforeEach
    void setUp() {
        data.user("alice", Role.USER);
        data.user("erik", Role.EXPORTER);
        data.user("boss", Role.ADMIN, Role.USER);
        alice = data.principal("alice");
        erik = data.principal("erik");
        boss = data.principal("boss");
    }

    @Test
    void anonymousIsSentToLogin() throws Exception {
        mvc.perform(get("/time")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/login")).andExpect(status().isOk());
        mvc.perform(get("/css/app.css")).andExpect(status().isOk());
    }

    @Test
    void anonymousApiCallsGet401() throws Exception {
        mvc.perform(get("/api/analysis/metadata")).andExpect(status().isUnauthorized());
    }

    @Test
    void normalUserTracksTimeButCannotAnalyseOrAdminister() throws Exception {
        mvc.perform(get("/time").with(user(alice))).andExpect(status().isOk());
        mvc.perform(get("/time/import").with(user(alice))).andExpect(status().isOk());
        mvc.perform(get("/analysis").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/api/analysis/metadata").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(post("/analysis/export").with(user(alice)).with(csrf()).param("definition", PREVIEW).param("format", "csv"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/admin/users").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/catalog").with(user(alice))).andExpect(status().isForbidden());
    }

    @Test
    void exporterCanAnalyseButNotAdminister() throws Exception {
        mvc.perform(get("/analysis").with(user(erik))).andExpect(status().isOk());
        mvc.perform(get("/api/analysis/metadata").with(user(erik)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dimensions[0].key").value("USER"));
        mvc.perform(get("/admin/users").with(user(erik))).andExpect(status().isForbidden());
    }

    @Test
    void adminCanDoEverything() throws Exception {
        mvc.perform(get("/admin/users").with(user(boss))).andExpect(status().isOk())
                .andExpect(content().string(containsString("alice")));
        mvc.perform(get("/admin/catalog").with(user(boss))).andExpect(status().isOk());
        mvc.perform(get("/analysis").with(user(boss))).andExpect(status().isOk());
    }

    @Test
    void postsWithoutCsrfTokenAreRejected() throws Exception {
        mvc.perform(post("/time/timer/stop").with(user(alice))).andExpect(status().isForbidden());
        mvc.perform(post("/api/analysis/preview").with(user(erik)).contentType(MediaType.APPLICATION_JSON).content(PREVIEW))
                .andExpect(status().isForbidden());
    }

    @Test
    void previewApi() throws Exception {
        long user = data.principal("alice").getId();
        long project = data.project(data.client("ACME"), "Web", true);
        data.entry(user, project, null, NOW.toLocalDate(), null, 90, true, null);

        mvc.perform(post("/api/analysis/preview").with(user(erik)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PREVIEW))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.columns[1].key").value("HOURS"))
                .andExpect(jsonPath("$.rows[0][0]").value("Alice"))
                .andExpect(jsonPath("$.rows[0][1]").value(1.5));
    }

    @Test
    void previewApiReturnsValidationErrorsAsJson() throws Exception {
        mvc.perform(post("/api/analysis/preview").with(user(erik)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"AGGREGATE\",\"measures\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value("Select at least one measure"));
        mvc.perform(post("/api/analysis/preview").with(user(erik)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mode\":\"NONSENSE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0]").value(containsString("NONSENSE")));
    }

    @Test
    void savedQueryRoundTripAndExport() throws Exception {
        MvcResult saved = mvc.perform(post("/api/analysis/saved").with(user(erik)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Monthly\",\"shared\":true,\"definition\":" + PREVIEW + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Monthly"))
                .andExpect(jsonPath("$.canEdit").value(true))
                .andReturn();
        String id = com.jayway.jsonpath.JsonPath.read(saved.getResponse().getContentAsString(), "$.id").toString();

        mvc.perform(get("/api/analysis/saved").with(user(boss)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].owner").value("Erik"));

        mvc.perform(get("/analysis/saved/" + id + "/export").param("format", "xlsx").with(user(erik)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("spreadsheetml")))
                .andExpect(header().string("Content-Disposition", containsString("Monthly_")));

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/analysis/saved/" + id)
                .with(user(erik)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/analysis/saved/" + id).with(user(erik))).andExpect(status().isNotFound());
    }

    @Test
    void exportFormats() throws Exception {
        for (String[] f : new String[][]{{"csv", "text/csv"}, {"xlsx", "spreadsheetml"}, {"json", "application/json"}, {"pdf", "application/pdf"}}) {
            mvc.perform(post("/analysis/export").with(user(erik)).with(csrf())
                            .param("definition", PREVIEW).param("format", f[0]).param("title", "Report"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Type", containsString(f[1])))
                    .andExpect(header().string("Content-Disposition", containsString("Report_")));
        }
        mvc.perform(post("/analysis/export").with(user(erik)).with(csrf()).param("definition", PREVIEW).param("format", "docx"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void realLoginWithTemporaryPasswordForcesPasswordChange() throws Exception {
        // admin resets alice's password -> temporary
        MvcResult reset = mvc.perform(post("/admin/users/" + alice.getId() + "/reset-password").with(user(boss)).with(csrf()))
                .andExpect(status().is3xxRedirection()).andReturn();
        String tempPassword = (String) reset.getFlashMap().get("newPassword");

        MvcResult login = mvc.perform(formLogin().user("alice").password(tempPassword))
                .andExpect(redirectedUrl("/account/password")).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/time").session(session)).andExpect(redirectedUrl("/account/password"));
        mvc.perform(get("/account/password").session(session)).andExpect(status().isOk());

        mvc.perform(post("/account/password").session(session).with(csrf())
                        .param("currentPassword", tempPassword).param("newPassword", "my-own-password")
                        .param("confirmPassword", "my-own-password"))
                .andExpect(redirectedUrl("/time"));
        mvc.perform(get("/time").session(session)).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordAndInactiveUserCannotLogIn() throws Exception {
        mvc.perform(formLogin().user("alice").password("wrong")).andExpect(redirectedUrl("/login?error"));
        db.update("UPDATE app_user SET active = 0 WHERE username = 'alice'");
        mvc.perform(formLogin().user("alice").password(TestData.PASSWORD)).andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void timerAndManualEntryThroughTheUi() throws Exception {
        long project = data.project(data.client("ACME"), "Web", true);
        mvc.perform(post("/time/timer/start").with(user(alice)).with(csrf()).param("projectId", String.valueOf(project)))
                .andExpect(redirectedUrl("/time"));
        mvc.perform(get("/time").with(user(alice))).andExpect(content().string(containsString("ACME / Web")));

        mvc.perform(post("/time/entries").with(user(alice)).with(csrf())
                        .param("projectId", String.valueOf(project)).param("workDate", "2026-12-14")
                        .param("start", "09:00").param("end", "08:00"))
                .andExpect(redirectedUrl("/time?date=2026-12-14"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("errors", org.hamcrest.Matchers.hasItem(containsString("End time must be after"))));

        mvc.perform(post("/time/entries").with(user(alice)).with(csrf())
                        .param("projectId", String.valueOf(project)).param("workDate", "2026-12-14").param("duration", "1:30"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("success", "Entry saved"));
    }

    @Test
    void usersCannotEditForeignEntries() throws Exception {
        long project = data.project(data.client("ACME"), "Web", true);
        long id = data.entry(boss.getId(), project, null, NOW.toLocalDate(), null, 60, true, "boss entry");
        mvc.perform(get("/time/entries/" + id + "/edit").with(user(alice))).andExpect(status().isNotFound());
        mvc.perform(post("/time/entries/" + id + "/delete").with(user(alice)).with(csrf())).andExpect(status().isNotFound());
    }
}
