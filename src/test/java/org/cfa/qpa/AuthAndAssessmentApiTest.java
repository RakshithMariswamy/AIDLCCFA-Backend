package org.cfa.qpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.cfa.qpa.support.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Stories e3892eeb (registration and sign-in), 71f3e3c2 (single-case assessment),
 * 1294d008 (assessment lookup), and 37244c22 (user-scoped history), end to end over
 * HTTP against a real PostgreSQL database with the migrations applied.
 */
@PostgresIntegrationTest
class AuthAndAssessmentApiTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  private static final String PASSWORD = "a-long-enough-passphrase";

  /** Registers a unique user and returns its bearer token. */
  private String signIn() throws Exception {
    String email = "assessor-" + UUID.randomUUID() + "@example.org";

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"%s","password":"%s"}""".formatted(email, PASSWORD)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.role").value("INTERNAL_USER"))
        // A password must never come back in a response, hashed or otherwise.
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    MvcResult login =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email":"%s","password":"%s"}""".formatted(email, PASSWORD)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andReturn();

    return objectMapper
        .readTree(login.getResponse().getContentAsString())
        .get("accessToken")
        .asText();
  }

  private static String singleRequest(String applicantRef) {
    return """
        {
          "applicantRef": "%s",
          "assessmentDate": "2026-08-12",
          "employmentRecords": [
            {
              "recordRef": "REC-1",
              "roleTitle": "Portfolio Manager",
              "employer": "Example Capital Ltd",
              "startDate": "2020-01-01",
              "endDate": "2023-12-31",
              "hoursPerWeek": 40,
              "relevantProportion": 1.0,
              "workingArrangement": "Full-time",
              "practiceCategory": "DIRECT_INVESTMENT_DECISION_MAKING",
              "description": "Portfolio decisions."
            },
            {
              "recordRef": "REC-2",
              "roleTitle": "Volunteer",
              "employer": "Community Organisation",
              "startDate": "2024-01-01",
              "endDate": null,
              "hoursPerWeek": 5,
              "relevantProportion": 1.0,
              "workingArrangement": "Remote",
              "practiceCategory": "UNRELATED_ACTIVITY",
              "description": "Not investment work."
            }
          ]
        }""".formatted(applicantRef);
  }

  @Test
  @DisplayName("registration, sign-in, and an authenticated single assessment")
  void assessesASingleApplicantEndToEnd() throws Exception {
    String token = signIn();

    MvcResult result =
        mockMvc
            .perform(
                post("/api/v1/assessments/single")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(singleRequest("APP-E2E-1")))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.applicantRef").value("APP-E2E-1"))
            .andExpect(jsonPath("$.sourceType").value("SINGLE"))
            .andExpect(jsonPath("$.outcome").value("QUALIFIED"))
            .andExpect(jsonPath("$.calculationVersion").value("QPA-2026-01-v1"))
            // Both records are retained, including the unrelated one.
            .andExpect(jsonPath("$.employmentRecords.length()").value(2))
            .andExpect(jsonPath("$.summary.practiceSpanMonths").value(48))
            .andExpect(jsonPath("$.reasons.length()").value(org.hamcrest.Matchers.greaterThan(0)))
            .andReturn();

    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    String assessmentId = body.get("assessmentId").asText();

    // AC: the stored snapshot is retrievable with its reasons and record contributions.
    mockMvc
        .perform(
            get("/api/v1/assessments/" + assessmentId).header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.outcome").value("QUALIFIED"))
        .andExpect(jsonPath("$.employmentRecords[?(@.recordRef=='REC-2')].qualifyingHours")
            .value(org.hamcrest.Matchers.contains(0.0)));
  }

  @Test
  @DisplayName("an End Date before Start Date returns Incomplete naming the record")
  void returnsIncompleteForReversedDates() throws Exception {
    String token = signIn();

    mockMvc
        .perform(
            post("/api/v1/assessments/single")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "applicantRef": "APP-BAD-DATES",
                      "assessmentDate": "2026-08-12",
                      "employmentRecords": [{
                        "recordRef": "REC-REVERSED",
                        "startDate": "2023-06-01",
                        "endDate": "2023-01-01",
                        "hoursPerWeek": 40,
                        "relevantProportion": 1.0,
                        "practiceCategory": "DIRECT_INVESTMENT_DECISION_MAKING"
                      }]
                    }"""))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.outcome").value("INCOMPLETE"))
        .andExpect(jsonPath("$.employmentRecords[0].unassessable").value(true))
        .andExpect(
            jsonPath("$.employmentRecords[0].unassessableIssue")
                .value(org.hamcrest.Matchers.containsString("before Start Date")))
        .andExpect(
            jsonPath("$.reasons[?(@.recordRef=='REC-REVERSED')]")
                .value(org.hamcrest.Matchers.hasSize(org.hamcrest.Matchers.greaterThan(0))));
  }

  @Test
  @DisplayName("assessment endpoints reject an unauthenticated caller with 401")
  void rejectsUnauthenticatedRequests() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/assessments/single")
                .contentType(MediaType.APPLICATION_JSON)
                .content(singleRequest("APP-NO-AUTH")))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

    mockMvc.perform(get("/api/v1/assessments")).andExpect(status().isUnauthorized());
    mockMvc
        .perform(get("/api/v1/assessments/" + UUID.randomUUID()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("an invalid password is rejected without revealing which value was wrong")
  void rejectsInvalidCredentials() throws Exception {
    String email = "assessor-" + UUID.randomUUID() + "@example.org";
    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"%s","password":"%s"}""".formatted(email, PASSWORD)))
        .andExpect(status().isCreated());

    MvcResult wrongPassword =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email":"%s","password":"a-different-passphrase"}""".formatted(email)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
            .andReturn();

    MvcResult unknownUser =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email":"nobody-%s@example.org","password":"%s"}"""
                            .formatted(UUID.randomUUID(), PASSWORD)))
            .andExpect(status().isUnauthorized())
            .andReturn();

    // The two failures are indistinguishable to the caller.
    assertThat(objectMapper.readTree(wrongPassword.getResponse().getContentAsString()).get("message"))
        .isEqualTo(
            objectMapper.readTree(unknownUser.getResponse().getContentAsString()).get("message"));
  }

  @Test
  @DisplayName("a duplicate email registration is rejected with 409")
  void rejectsDuplicateEmail() throws Exception {
    String email = "assessor-" + UUID.randomUUID() + "@example.org";
    String body = """
        {"email":"%s","password":"%s"}""".formatted(email, PASSWORD);

    mockMvc
        .perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isCreated());
    mockMvc
        .perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
  }

  @Test
  @DisplayName("a short password is rejected with field-level detail")
  void rejectsShortPassword() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email":"short-%s@example.org","password":"tooshort"}"""
                        .formatted(UUID.randomUUID())))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
        .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
  }

  @Test
  @DisplayName("history lists the caller's own assessments and excludes other users'")
  void scopesHistoryToTheSignedInUser() throws Exception {
    String firstUser = signIn();
    String secondUser = signIn();

    for (int i = 1; i <= 3; i++) {
      mockMvc
          .perform(
              post("/api/v1/assessments/single")
                  .header("Authorization", "Bearer " + firstUser)
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(singleRequest("APP-HIST-" + i)))
          .andExpect(status().isCreated());
    }

    mockMvc
        .perform(get("/api/v1/me/assessments").header("Authorization", "Bearer " + firstUser))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(3))
        .andExpect(jsonPath("$.page.totalItems").value(3));

    // The second user sees none of the first user's work.
    mockMvc
        .perform(get("/api/v1/me/assessments").header("Authorization", "Bearer " + secondUser))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(0))
        .andExpect(jsonPath("$.page.totalItems").value(0));
  }

  @Test
  @DisplayName("another user's assessment is not retrievable by id")
  void preventsCrossUserAssessmentAccess() throws Exception {
    String owner = signIn();
    String other = signIn();

    MvcResult created =
        mockMvc
            .perform(
                post("/api/v1/assessments/single")
                    .header("Authorization", "Bearer " + owner)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(singleRequest("APP-PRIVATE")))
            .andExpect(status().isCreated())
            .andReturn();

    String assessmentId =
        objectMapper
            .readTree(created.getResponse().getContentAsString())
            .get("assessmentId")
            .asText();

    mockMvc
        .perform(
            get("/api/v1/assessments/" + assessmentId).header("Authorization", "Bearer " + other))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("NOT_FOUND"));
  }

  @Test
  @DisplayName("history can be filtered by applicant reference")
  void filtersHistoryByApplicantRef() throws Exception {
    String token = signIn();
    String applicantRef = "APP-LOOKUP-" + UUID.randomUUID();

    mockMvc
        .perform(
            post("/api/v1/assessments/single")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(singleRequest(applicantRef)))
        .andExpect(status().isCreated());
    mockMvc
        .perform(
            post("/api/v1/assessments/single")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(singleRequest("APP-OTHER")))
        .andExpect(status().isCreated());

    mockMvc
        .perform(
            get("/api/v1/assessments")
                .param("applicantRef", applicantRef)
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items.length()").value(1))
        .andExpect(jsonPath("$.items[0].applicantRef").value(applicantRef));
  }

  @Test
  @DisplayName("an unsupported sort field is a 400, not a silent default")
  void rejectsUnsupportedSort() throws Exception {
    String token = signIn();

    mockMvc
        .perform(
            get("/api/v1/assessments")
                .param("sort", "qualifyingHours,desc")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
  }

  @Test
  @DisplayName("page size is capped rather than allowing an unbounded read")
  void capsPageSize() throws Exception {
    String token = signIn();

    mockMvc
        .perform(
            get("/api/v1/assessments")
                .param("size", "5000")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page.size").value(100));
  }

  @Test
  @DisplayName("the same submission assessed twice returns identical measures and reasons")
  void producesDeterministicResultsAcrossSubmissions() throws Exception {
    String token = signIn();

    MvcResult first =
        mockMvc
            .perform(
                post("/api/v1/assessments/single")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(singleRequest("APP-DETERMINISM")))
            .andExpect(status().isCreated())
            .andReturn();
    MvcResult second =
        mockMvc
            .perform(
                post("/api/v1/assessments/single")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(singleRequest("APP-DETERMINISM")))
            .andExpect(status().isCreated())
            .andReturn();

    JsonNode a = objectMapper.readTree(first.getResponse().getContentAsString());
    JsonNode b = objectMapper.readTree(second.getResponse().getContentAsString());

    assertThat(a.get("outcome")).isEqualTo(b.get("outcome"));
    assertThat(a.get("summary")).isEqualTo(b.get("summary"));
    // Reasons are compared as a whole: wording and order must both be stable.
    assertThat(a.get("reasons")).isEqualTo(b.get("reasons"));
    // Each submission is nonetheless its own retained historical assessment.
    assertThat(a.get("assessmentId")).isNotEqualTo(b.get("assessmentId"));
  }
}
