package com.example.gradingsystem;

import com.example.gradingsystem.model.Student;
import com.example.gradingsystem.model.Assignment;
import java.time.Instant;
import com.example.gradingsystem.model.UserAccount;
import com.example.gradingsystem.model.UserRole;
import com.example.gradingsystem.repository.AssignmentRepository;
import com.example.gradingsystem.repository.StudentRepository;
import com.example.gradingsystem.repository.UserAccountRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.Cookie;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository accounts;

    @Autowired
    private AssignmentRepository assignments;

    @Autowired
    private StudentRepository students;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void protectedApisRejectAnonymousRequestsWhileLoginPageIsPublic() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/assignments"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void assignmentsCanBeSearchedByTitleAndDescription() throws Exception {
        String marker = "FILTER-" + System.nanoTime();
        Assignment assignment = assignments.saveAndFlush(new Assignment(
                marker + " title",
                "Description for " + marker
        ));
        String username = "auth-search-" + System.nanoTime();
        accounts.saveAndFlush(new UserAccount(
                username,
                "Assignment search test",
                passwordEncoder.encode("SearchTest123!"),
                UserRole.ADMIN,
                null
        ));
        CsrfDetails csrf = getCsrf();
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginBody(username, "SearchTest123!")
                        )))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(get("/assignments").param("search", marker.toLowerCase()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id", is(assignment.getId().intValue())));
        mockMvc.perform(get("/assignments").param("search", "no-such-assignment").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(0)));
    }

    @Test
    @Transactional
    void upcomingAssignmentListOnlyIncludesDeadlinesInRequestedWindow() throws Exception {
        Instant now = Instant.now();
        Assignment upcoming = new Assignment("Upcoming " + System.nanoTime(), "Due soon");
        upcoming.updateDeadline(now.plusSeconds(3600), 0, true);
        Assignment expired = new Assignment("Expired " + System.nanoTime(), "Already due");
        expired.updateDeadline(now.minusSeconds(3600), 0, true);
        Assignment later = new Assignment("Later " + System.nanoTime(), "Due later");
        later.updateDeadline(now.plusSeconds(30 * 86400L), 0, true);
        assignments.saveAllAndFlush(java.util.List.of(upcoming, expired, later));
        String username = "auth-upcoming-" + System.nanoTime();
        accounts.saveAndFlush(new UserAccount(
                username,
                "Assignment deadline test",
                passwordEncoder.encode("DeadlineTest123!"),
                UserRole.ADMIN,
                null
        ));
        CsrfDetails csrf = getCsrf();
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginBody(username, "DeadlineTest123!")
                        )))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(get("/assignments/upcoming").param("days", "7").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id", is(upcoming.getId().intValue())))
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.hasItem(upcoming.getId().intValue())))
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem(expired.getId().intValue())
                )))
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasItem(later.getId().intValue())
                )));
    }

    @Test
    @Transactional
    void studentLoginPersistsSessionAndRestrictsPersonalData() throws Exception {
        String username = "auth-student-" + System.nanoTime();
        Student student = students.saveAndFlush(new Student("Auth integration student"));
        accounts.saveAndFlush(new UserAccount(
                username,
                "Auth test student",
                passwordEncoder.encode("StrongTestPass1!"),
                UserRole.STUDENT,
                student
        ));

        CsrfDetails csrf = getCsrf();
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginBody(username, "StrongTestPass1!")
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role", is("STUDENT")))
                .andExpect(jsonPath("$.studentId", is(student.getId().intValue())))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(get("/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username", is(username)));
        mockMvc.perform(get("/students").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath("$[0].id", is(student.getId().intValue())));
        mockMvc.perform(get("/students/1/submissions").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reports/dashboard").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/submissions/1/grade")
                        .session(session)
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new com.example.gradingsystem.dto.Dtos.ManualGradeRequest(80, "Reviewed")
                        )))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/auth/logout")
                        .session(session)
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void invalidPasswordDoesNotCreateAnAuthenticatedSession() throws Exception {
        String username = "auth-invalid-" + System.nanoTime();
        accounts.saveAndFlush(new UserAccount(
                username,
                "Auth invalid test",
                passwordEncoder.encode("CorrectPass123!"),
                UserRole.ADMIN,
                null
        ));
        CsrfDetails csrf = getCsrf();

        mockMvc.perform(post("/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginBody(username, "wrong-password"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void passwordCanBeChangedAndTheNewPasswordIsRequiredForTheNextLogin() throws Exception {
        String username = "auth-change-" + System.nanoTime();
        accounts.saveAndFlush(new UserAccount(
                username,
                "Auth password test",
                passwordEncoder.encode("OldPassword123!"),
                UserRole.ADMIN,
                null
        ));
        CsrfDetails csrf = getCsrf();
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new LoginBody(username, "OldPassword123!")
                        )))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);

        mockMvc.perform(post("/auth/change-password")
                        .session(session)
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeBody("incorrect", "NewPassword123!", "NewPassword123!")
                        )))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/auth/change-password")
                        .session(session)
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeBody("OldPassword123!", "NewPassword123!", "Mismatch123!")
                        )))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/auth/change-password")
                        .session(session)
                        .cookie(csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new PasswordChangeBody("OldPassword123!", "NewPassword123!", "NewPassword123!")
                        )))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").session(session))
                .andExpect(status().isOk());

        CsrfDetails newLoginCsrf = getCsrf();
        mockMvc.perform(post("/auth/login")
                        .cookie(newLoginCsrf.cookie())
                        .header(newLoginCsrf.headerName(), newLoginCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginBody(username, "OldPassword123!"))))
                .andExpect(status().isUnauthorized());
        CsrfDetails currentLoginCsrf = getCsrf();
        mockMvc.perform(post("/auth/login")
                        .cookie(currentLoginCsrf.cookie())
                        .header(currentLoginCsrf.headerName(), currentLoginCsrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginBody(username, "NewPassword123!"))))
                .andExpect(status().isOk());
    }

    private CsrfDetails getCsrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(result.getResponse().getContentAsString());
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        return new CsrfDetails(
                response.get("headerName").asText(),
                response.get("token").asText(),
                cookie
        );
    }

    private record LoginBody(String username, String password) {}
    private record PasswordChangeBody(String currentPassword, String newPassword, String confirmPassword) {}
    private record CsrfDetails(String headerName, String token, Cookie cookie) {}
}
