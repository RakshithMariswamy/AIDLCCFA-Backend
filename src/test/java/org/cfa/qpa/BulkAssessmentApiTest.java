package org.cfa.qpa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.cfa.qpa.support.PostgresIntegrationTest;
import org.cfa.qpa.support.WorkbookFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Stories bb041bb5 (upload), 01389129 (results file), and abc8fb54 (reconciliation and
 * determinism), end to end over HTTP against a real database.
 */
@PostgresIntegrationTest
class BulkAssessmentApiTest {

  private static final String WORKBOOK_NAME = "QPA-2026-01 Employment Records.xlsx";
  private static final String XLSX_TYPE =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;

  private String signIn() throws Exception {
    String email = "ops-" + UUID.randomUUID() + "@example.org";
    String password = "a-long-enough-passphrase";

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"%s","password":"%s"}""".formatted(email, password)))
        .andExpect(status().isCreated());

    MvcResult login =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"email":"%s","password":"%s"}""".formatted(email, password)))
            .andExpect(status().isOk())
            .andReturn();

    return objectMapper
        .readTree(login.getResponse().getContentAsString())
        .get("accessToken")
        .asText();
  }

  private MvcResult upload(String token, byte[] workbook) throws Exception {
    return mockMvc
        .perform(
            multipart("/api/v1/bulk-assessments")
                .file(new MockMultipartFile("file", WORKBOOK_NAME, XLSX_TYPE, workbook))
                .param("assessmentDate", "2026-08-12")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isCreated())
        .andReturn();
  }

  /** A workbook with every messy characteristic of the real weekly export. */
  private static byte[] messyWorkbook() {
    return WorkbookFixture.employmentRecords()
        // APP-1: two records, one of which is unrelated activity.
        .qualifyingRecord("APP-1", "REC-1")
        .row("APP-1", "REC-2", "Volunteer", "Charity", "2024-01-01", null, "5", "1", "Remote",
            "Unrelated activity", "Not investment work.")
        // APP-2: qualifies on its own.
        .qualifyingRecord("APP-2", "REC-1")
        // A blank joined-export row in the middle.
        .blankRow()
        // APP-3: unreadable hours, so the applicant is Incomplete.
        .row("APP-3", "REC-1", "Analyst", "Firm", "2019-01-01", "2024-01-01", "about forty", "1",
            "Full-time", "Investment support and analysis", "d")
        // APP-4: ambiguous date, so the applicant needs manual review.
        .row("APP-4", "REC-1", "Analyst", "Firm", "03/04/2021", "2024-01-01", "40", "1",
            "Full-time", "Investment support & analysis", "d")
        // APP-5: short of duration.
        .row("APP-5", "REC-1", "Analyst", "Firm", "2023-01-01", "2024-06-30", "40", "1",
            "Full-time", "Direct investment decision-making", "d")
        // The hand-added totals row at the bottom.
        .totalsRow()
        .build();
  }

  @Test
  @DisplayName("AC-1/AC-3: the workbook is parsed, grouped, and one outcome produced per applicant")
  void assessesAWorkbookGroupedByApplicant() throws Exception {
    String token = signIn();

    MvcResult result = upload(token, messyWorkbook());
    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());

    assertThat(body.get("worksheetName").asText()).isEqualTo("EmploymentRecords");
    assertThat(body.get("sourceFileName").asText()).isEqualTo(WORKBOOK_NAME);
    assertThat(body.get("sourceChecksum").asText()).hasSize(64);

    // 8 data rows: 6 employment records, 2 excluded.
    JsonNode reconciliation = body.get("reconciliation");
    assertThat(reconciliation.get("recordsReceived").asInt()).isEqualTo(8);
    assertThat(reconciliation.get("employmentRecords").asInt()).isEqualTo(6);
    assertThat(reconciliation.get("excludedRows").asInt()).isEqualTo(2);
    assertThat(reconciliation.get("rowsReconcile").asBoolean()).isTrue();

    // 5 applicants, one assessment each.
    assertThat(reconciliation.get("applicantCount").asInt()).isEqualTo(5);
    assertThat(body.get("assessments")).hasSize(5);
  }

  @Test
  @DisplayName("AC-1: reconciliation reports a count for every one of the six outcomes")
  void reportsEveryOutcomeCount() throws Exception {
    String token = signIn();

    MvcResult result = upload(token, messyWorkbook());
    JsonNode counts =
        objectMapper
            .readTree(result.getResponse().getContentAsString())
            .get("reconciliation")
            .get("outcomeCounts");

    // Present even when zero, so a missing outcome cannot be confused with an absent key.
    assertThat(counts.fieldNames())
        .toIterable()
        .containsExactlyInAnyOrder(
            "QUALIFIED",
            "SHORT_OF_HOURS",
            "SHORT_OF_DURATION",
            "INSUFFICIENT_RELEVANCE",
            "INCOMPLETE",
            "MANUAL_REVIEW");

    assertThat(counts.get("QUALIFIED").asInt()).isEqualTo(2);
    assertThat(counts.get("INCOMPLETE").asInt()).isEqualTo(1);
    assertThat(counts.get("MANUAL_REVIEW").asInt()).isEqualTo(1);
    assertThat(counts.get("SHORT_OF_DURATION").asInt()).isEqualTo(1);

    int total = 0;
    for (JsonNode count : counts) {
      total += count.asInt();
    }
    // Every applicant landed in exactly one outcome.
    assertThat(total).isEqualTo(5);
  }

  @Test
  @DisplayName("AC-2: excluded rows are individually explained, never silently dropped")
  void explainsEveryExcludedRow() throws Exception {
    String token = signIn();

    MvcResult result = upload(token, messyWorkbook());
    JsonNode excluded =
        objectMapper
            .readTree(result.getResponse().getContentAsString())
            .get("reconciliation")
            .get("excludedRowDetail");

    assertThat(excluded).hasSize(2);
    for (JsonNode row : excluded) {
      assertThat(row.get("sourceRowNumber").asInt()).isPositive();
      assertThat(row.get("exclusionReason").asText()).isNotBlank();
    }
    assertThat(excluded.toString()).contains("EXCLUDED_BLANK").contains("EXCLUDED_TOTALS");
  }

  @Test
  @DisplayName("an applicant whose records cannot be read is Incomplete, never a failure")
  void reportsUnassessableApplicantsAsIncomplete() throws Exception {
    String token = signIn();

    MvcResult result = upload(token, messyWorkbook());
    JsonNode assessments =
        objectMapper.readTree(result.getResponse().getContentAsString()).get("assessments");

    JsonNode incomplete = null;
    for (JsonNode assessment : assessments) {
      if (assessment.get("applicantRef").asText().equals("APP-3")) {
        incomplete = assessment;
      }
    }
    assertThat(incomplete).isNotNull();
    assertThat(incomplete.get("outcome").asText()).isEqualTo("INCOMPLETE");
    assertThat(incomplete.get("unassessableRecordCount").asInt()).isEqualTo(1);
  }

  @Test
  @DisplayName("the run's recorded issues name the applicant, record, and worksheet row")
  void listsRecordedIssues() throws Exception {
    String token = signIn();
    MvcResult result = upload(token, messyWorkbook());
    String runId =
        objectMapper
            .readTree(result.getResponse().getContentAsString())
            .get("bulkAssessmentRunId")
            .asText();

    mockMvc
        .perform(
            get("/api/v1/bulk-assessments/" + runId + "/issues")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(org.hamcrest.Matchers.greaterThan(0)))
        .andExpect(jsonPath("$[0].applicantRef").exists())
        .andExpect(jsonPath("$[0].sourceRowNumber").exists())
        .andExpect(jsonPath("$[0].issue").exists());
  }

  @Test
  @DisplayName("AC-1/AC-2: the results file has one row per applicant with the required detail")
  void generatesAOneRowPerApplicantResultsFile() throws Exception {
    String token = signIn();
    MvcResult result = upload(token, messyWorkbook());
    String runId =
        objectMapper
            .readTree(result.getResponse().getContentAsString())
            .get("bulkAssessmentRunId")
            .asText();

    MvcResult download =
        mockMvc
            .perform(
                get("/api/v1/bulk-assessments/" + runId + "/results-file")
                    .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                    .string("Content-Disposition", org.hamcrest.Matchers.containsString(".csv")))
            .andReturn();

    String csv = download.getResponse().getContentAsString();
    String[] lines = csv.split("\r\n");

    // Header plus exactly one row per applicant.
    assertThat(lines).hasSize(6);
    assertThat(lines[0])
        .contains("Applicant Ref")
        .contains("Outcome")
        .contains("Total Qualifying Hours")
        .contains("Practice Span Months")
        .contains("Direct Decision-Making Proportion")
        .contains("Record Contributions")
        .contains("Failed Rules And Shortfalls");

    // Each applicant appears exactly once.
    for (String applicantRef : new String[] {"APP-1", "APP-2", "APP-3", "APP-4", "APP-5"}) {
      assertThat(csv.split("\"" + applicantRef + "\"", -1).length - 1).isEqualTo(1);
    }
    // The record-level contribution detail is present.
    assertThat(csv).contains("qualifying hours from").contains("REC-1");
  }

  @Test
  @DisplayName("AC-3: the results file states the numeric shortfall of every failed rule")
  void statesNumericShortfallsInTheResultsFile() throws Exception {
    String token = signIn();
    // One applicant, comfortably short of duration.
    byte[] workbook =
        WorkbookFixture.employmentRecords()
            .row("APP-SHORT", "REC-1", "Analyst", "Firm", "2024-01-01", "2024-06-30", "40", "1",
                "Full-time", "Direct investment decision-making", "d")
            .build();

    MvcResult result = upload(token, workbook);
    String runId =
        objectMapper
            .readTree(result.getResponse().getContentAsString())
            .get("bulkAssessmentRunId")
            .asText();

    String csv =
        mockMvc
            .perform(
                get("/api/v1/bulk-assessments/" + runId + "/results-file")
                    .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(csv).contains("Short of duration");
    assertThat(csv).contains("Practice span short by");
    assertThat(csv).contains("months");
  }

  @Test
  @DisplayName("AC-3: capping is explained in the results file and identifies the records")
  void explainsConcurrencyCappingInTheResultsFile() throws Exception {
    String token = signIn();
    // Two fully overlapping 40-hour roles: 80 declared, capped to 60.
    byte[] workbook =
        WorkbookFixture.employmentRecords()
            .row("APP-CAP", "REC-A", "PM", "Firm A", "2018-01-01", "2023-12-31", "40", "1",
                "Full-time", "Direct investment decision-making", "d")
            .row("APP-CAP", "REC-B", "PM", "Firm B", "2018-01-01", "2023-12-31", "40", "1",
                "Full-time", "Direct investment decision-making", "d")
            .build();

    MvcResult result = upload(token, workbook);
    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    String runId = body.get("bulkAssessmentRunId").asText();

    assertThat(body.get("assessments").get(0).get("concurrencyCapped").asBoolean()).isTrue();

    String csv =
        mockMvc
            .perform(
                get("/api/v1/bulk-assessments/" + runId + "/results-file")
                    .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(csv).contains("Concurrency Capping Applied");
    assertThat(csv).contains("concurrent-hours cap removed");
    assertThat(csv).contains("REC-A").contains("REC-B");
  }

  @Test
  @DisplayName("AC-3: rerunning the same workbook and date gives identical outcomes and reasons")
  void isDeterministicAcrossRuns() throws Exception {
    String token = signIn();
    byte[] workbook = messyWorkbook();

    JsonNode first = objectMapper.readTree(upload(token, workbook).getResponse().getContentAsString());
    JsonNode second =
        objectMapper.readTree(upload(token, workbook).getResponse().getContentAsString());

    // Two separate historical runs...
    assertThat(first.get("bulkAssessmentRunId")).isNotEqualTo(second.get("bulkAssessmentRunId"));
    // ...from the same source file...
    assertThat(first.get("sourceChecksum")).isEqualTo(second.get("sourceChecksum"));
    // ...producing identical reconciliation and identical per-applicant results.
    assertThat(first.get("reconciliation").get("outcomeCounts"))
        .isEqualTo(second.get("reconciliation").get("outcomeCounts"));

    for (int i = 0; i < first.get("assessments").size(); i++) {
      JsonNode a = first.get("assessments").get(i);
      JsonNode b = second.get("assessments").get(i);
      assertThat(a.get("applicantRef")).isEqualTo(b.get("applicantRef"));
      assertThat(a.get("outcome")).isEqualTo(b.get("outcome"));
      assertThat(a.get("qualifyingHours")).isEqualTo(b.get("qualifyingHours"));
      assertThat(a.get("practiceSpanMonths")).isEqualTo(b.get("practiceSpanMonths"));
      assertThat(a.get("directQualifyingHoursProportion"))
          .isEqualTo(b.get("directQualifyingHoursProportion"));
    }

    // The generated results files are byte-identical apart from the run's own identifier.
    String csvA = resultsCsv(token, first.get("bulkAssessmentRunId").asText());
    String csvB = resultsCsv(token, second.get("bulkAssessmentRunId").asText());
    assertThat(stripAssessmentIds(csvA)).isEqualTo(stripAssessmentIds(csvB));
  }

  private String resultsCsv(String token, String runId) throws Exception {
    return mockMvc
        .perform(
            get("/api/v1/bulk-assessments/" + runId + "/results-file")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  /** Removes the per-run UUIDs so two runs of the same data can be compared. */
  private String stripAssessmentIds(String csv) {
    return csv.replaceAll(
        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", "UUID");
  }

  @Test
  @DisplayName("a single-case submission matches its bulk-run result exactly")
  void singleCaseMatchesBulkResult() throws Exception {
    String token = signIn();

    byte[] workbook =
        WorkbookFixture.employmentRecords()
            .row("APP-SHARED", "REC-1", "PM", "Example Capital Ltd", "2018-01-01", "2023-12-31",
                "40", "1", "Full-time", "Direct investment decision-making", "Portfolio decisions.")
            .build();

    JsonNode bulk = objectMapper.readTree(upload(token, workbook).getResponse().getContentAsString());
    JsonNode bulkApplicant = bulk.get("assessments").get(0);

    MvcResult single =
        mockMvc
            .perform(
                post("/api/v1/assessments/single")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "applicantRef": "APP-SHARED",
                          "assessmentDate": "2026-08-12",
                          "employmentRecords": [{
                            "recordRef": "REC-1",
                            "roleTitle": "PM",
                            "employer": "Example Capital Ltd",
                            "startDate": "2018-01-01",
                            "endDate": "2023-12-31",
                            "hoursPerWeek": 40,
                            "relevantProportion": 1,
                            "workingArrangement": "Full-time",
                            "practiceCategory": "DIRECT_INVESTMENT_DECISION_MAKING",
                            "description": "Portfolio decisions."
                          }]
                        }"""))
            .andExpect(status().isCreated())
            .andReturn();

    JsonNode singleBody = objectMapper.readTree(single.getResponse().getContentAsString());

    // The shared engine must give the same answer through either route.
    assertThat(singleBody.get("outcome")).isEqualTo(bulkApplicant.get("outcome"));
    assertThat(singleBody.get("summary").get("qualifyingHours"))
        .isEqualTo(bulkApplicant.get("qualifyingHours"));
    assertThat(singleBody.get("summary").get("practiceSpanMonths"))
        .isEqualTo(bulkApplicant.get("practiceSpanMonths"));
    assertThat(singleBody.get("summary").get("directQualifyingHoursProportion"))
        .isEqualTo(bulkApplicant.get("directQualifyingHoursProportion"));
  }

  @Test
  @DisplayName("a workbook without the required worksheet is rejected with 422")
  void rejectsAWorkbookWithoutTheRequiredWorksheet() throws Exception {
    String token = signIn();
    byte[] workbook = WorkbookFixture.withSheet("Sheet1").qualifyingRecord("APP-1", "REC-1").build();

    mockMvc
        .perform(
            multipart("/api/v1/bulk-assessments")
                .file(new MockMultipartFile("file", WORKBOOK_NAME, XLSX_TYPE, workbook))
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("WORKBOOK_REJECTED"))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("EmploymentRecords")));
  }

  @Test
  @DisplayName("a file that is not an .xlsx is rejected")
  void rejectsNonWorkbookUploads() throws Exception {
    String token = signIn();

    mockMvc
        .perform(
            multipart("/api/v1/bulk-assessments")
                .file(new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes()))
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isUnprocessableEntity());

    // Right extension, wrong content: the file's own bytes are checked too.
    mockMvc
        .perform(
            multipart("/api/v1/bulk-assessments")
                .file(new MockMultipartFile("file", WORKBOOK_NAME, XLSX_TYPE, "not a zip".getBytes()))
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isUnprocessableEntity());
  }

  @Test
  @DisplayName("bulk endpoints reject an unauthenticated caller")
  void requiresAuthentication() throws Exception {
    mockMvc
        .perform(
            multipart("/api/v1/bulk-assessments")
                .file(new MockMultipartFile("file", WORKBOOK_NAME, XLSX_TYPE, messyWorkbook())))
        .andExpect(status().isUnauthorized());

    mockMvc
        .perform(get("/api/v1/bulk-assessments/" + UUID.randomUUID()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  @DisplayName("another user's run is not retrievable")
  void preventsCrossUserRunAccess() throws Exception {
    String owner = signIn();
    String other = signIn();

    String runId =
        objectMapper
            .readTree(upload(owner, messyWorkbook()).getResponse().getContentAsString())
            .get("bulkAssessmentRunId")
            .asText();

    mockMvc
        .perform(
            get("/api/v1/bulk-assessments/" + runId).header("Authorization", "Bearer " + other))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(
            get("/api/v1/bulk-assessments/" + runId + "/results-file")
                .header("Authorization", "Bearer " + other))
        .andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("bulk assessments appear in the submitting user's history as BULK")
  void bulkAssessmentsAppearInHistory() throws Exception {
    String token = signIn();
    upload(token, messyWorkbook());

    mockMvc
        .perform(
            get("/api/v1/assessments")
                .param("sourceType", "BULK")
                .header("Authorization", "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page.totalItems").value(5))
        .andExpect(jsonPath("$.items[0].sourceType").value("BULK"))
        .andExpect(jsonPath("$.items[0].bulkAssessmentRunId").exists());
  }
}
