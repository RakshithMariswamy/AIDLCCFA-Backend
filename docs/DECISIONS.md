# Implementation Decisions and Recorded Assumptions

The requirements baseline and architecture leave a number of policy questions open (OQ-01
to OQ-13). Delivery could not stop for them, so each was implemented one specific way and
recorded here. **None of these is an approved business rule.** Membership Operations,
Security/Data Governance, and the platform owners must confirm or correct each before the
calculator is certified for production use.

Everything below is stated in one place on purpose: a reviewer should be able to see every
judgement the implementation made without reading the code.

---

## Assumptions requiring Membership Operations approval

### ASSUMPTION-01 — Assessment date is supplied by the caller (OQ-01)

**Open question:** which date an ongoing role is assessed up to.

**Implemented:** `assessmentDate` is an explicit request field on both the single-case and
bulk endpoints, defaulting to the server's current UTC date when omitted. It is persisted
on every assessment.

**Why:** determinism is a hard requirement. If the date were implicit, rerunning the same
workbook a week later would legitimately produce different answers with no way to tell
whether the rules or the clock had changed. Making it explicit means a prior result can
always be reproduced exactly.

**Code:** `AssessmentService`, `WorkbookImportService`, `assessments.assessment_date`.

---

### ASSUMPTION-02 — Practice span counts whole months over merged periods (OQ-03)

**Open question:** how a practice span in months is calculated.

**Implemented:** overlapping and abutting employment periods are merged, then whole months
in each merged period are summed. A period runs from its first day to the day after its
last day, so 1 January to 30 June inclusive is 6 months. Part-months are truncated.
Concurrent roles count once. Gaps between roles do not count.

**Why:** the requirement is a duration *of practice*, so a period in which the applicant
was not practising cannot contribute, and two concurrent roles are not twice the
experience. Truncation is the conservative reading of a minimum threshold. This method also
reproduces the worked example in the architecture (2023-01-01 to 2025-06-30 = 30 months).

**Risk if wrong:** an applicant near the 30-month boundary could be assessed either side of
it. This is the single most likely place for a policy correction to change outcomes.

**Code:** `PracticeSpanCalculator`.

---

### ASSUMPTION-03 — Unrelated activity does not extend the practice span

**Open question:** not raised in the requirements; discovered during implementation.

**Implemented:** records in a zero-weight category (`UNRELATED_ACTIVITY`) contribute no
qualifying hours **and** no practice duration. They remain visible in the assessment with
zero hours.

**Why:** a zero-weight category is not practice by definition. Counting it towards a
*practice*-duration requirement would let an applicant reach 30 months on work the rules
explicitly exclude. The alternative reading — that any employment shows continuity of
practice — is defensible but would make the duration threshold trivially easy to satisfy.

**Note:** this was found by a test whose expected value looked wrong; the calculation was
extending a span by four years of volunteering. Flagged explicitly because it changes
outcomes and nobody asked for it either way.

**Code:** `PracticeSpanCalculator.mergedPeriods`.

---

### ASSUMPTION-04 — Impossible hours means outside 0 to 168 per week (OQ-05)

**Open question:** the definition of impossible `Hours Per Week`.

**Implemented:** a single record declaring negative hours, or more than 168 (the hours in a
week), is unassessable and produces `INCOMPLETE` naming the record. Zero is permitted and
contributes nothing.

**Why:** 168 is an objective physical limit rather than a judgement about plausible working
patterns. A tighter limit — 80, say — would be a policy choice about what a credible
declaration looks like, which is exactly what has not been agreed.

**Risk if wrong:** a data-entry error such as 400 hours is currently caught, but an
implausible-yet-possible 100 hours is accepted and capped. If Operations want a stricter
plausibility rule, only the constant changes.

**Code:** `AssessmentPolicy.MAX_PLAUSIBLE_HOURS_PER_WEEK`, `ValidationService`.

---

### ASSUMPTION-05 — The 60-hour cap is allocated pro rata (OQ-04)

**Open question:** which role loses hours when concurrent roles exceed 60 hours per week.

**Implemented:** the applicant's timeline is split at every record boundary. Within each
segment, if active roles declare more than 60 hours per week in aggregate, each role is
reduced *pro rata* by its declared hours. The cap applies to declared hours **before**
relevance and category weighting.

**Why:** pro rata is the only allocation that does not silently prefer one category over
another. Allocating the surviving hours to the highest-weighted role first would maximise
every applicant's result; allocating to the earliest role would be arbitrary. Capping
before weighting follows the requirement that aggregate weekly practice is capped "before
aggregation" — capping afterwards would let three overlapping full-time roles carry more
than 60 hours of weighted practice into a week.

**Risk if wrong:** applicants with concurrent roles in different categories get different
totals under a different allocation rule. The affected records and the periods are recorded
on every capped assessment, so the impact of a policy change is measurable.

**Code:** `ConcurrencyCapAllocator`.

---

### ASSUMPTION-06 — Manual review triggers (OQ-06, OQ-07)

**Open question:** what routes an applicant to `MANUAL_REVIEW`, and its precedence.

**Implemented:** two triggers.

1. **Ambiguous date.** A numeric date where both components could be a month —
   `03/04/2021` — is not guessed. It is reported as ambiguous and routes to manual review.
2. **Contradictory concurrent hours.** Aggregate declared hours above 168 per week across
   overlapping roles is treated as a contradiction rather than capped.

**Precedence:** `MANUAL_REVIEW` > `INCOMPLETE` > `SHORT_OF_DURATION` > `SHORT_OF_HOURS` >
`INSUFFICIENT_RELEVANCE` > `QUALIFIED`.

**Why:** guessing between 3 April and 4 March would change results with no audit trail, and
a UK organisation receiving international data cannot assume either convention. Capping a
physically impossible declaration would convert it into a plausible-looking result. Both
outcomes outrank every deficiency outcome so an applicant whose data could not be assessed
is never reported as failing.

**Code:** `IssueType`, `CellValueNormalizer.date`, `AssessmentCalculationService.decideOutcome`.

---

### ASSUMPTION-08 — Results file format is CSV (OQ-08)

**Open question:** the format and delivery of the bulk results file.

**Implemented:** `GET /api/v1/bulk-assessments/{id}/results-file` returns UTF-8 CSV, one row
per `Applicant Ref`, generated from the persisted snapshot. Per-record contributions and
reasons are packed into single cells.

**Why:** Operations work the batch in a spreadsheet. One row per applicant is required, so
contributions cannot occupy extra rows. Generating from the snapshot rather than
recalculating makes repeat downloads byte-identical.

**Note:** values beginning `=`, `+`, `-` or `@` are prefixed with an apostrophe, because
spreadsheet software would otherwise treat data taken from the submitted workbook as a
formula to execute.

**Code:** `ResultsFileService`.

---

### ASSUMPTION-09 — History is scoped to the signed-in user (OQ-09)

**Open question:** whether users may see assessments created by other internal users.

**Implemented:** no cross-user access. Ownership is a predicate in the query, not a check
after loading, so another user's assessment is indistinguishable from one that does not
exist (404, never 403).

**Why:** the narrower behaviour is the safe default; widening access later is a change to
one specification, whereas narrowing it after release would remove capability users had
come to rely on.

**Code:** `AssessmentRepository`, `AssessmentService`, `BulkAssessmentRunRepository`.

---

## Assumptions requiring Security / Data Governance approval

### ASSUMPTION-07 — Password and token policy (OQ-10, OQ-11)

| Setting | Implemented | Rationale |
|---|---|---|
| Password minimum length | 12 characters | Length is the control with the clearest evidence behind it. |
| Password complexity | None enforced | Unapproved character-class rules reduce usable entropy and push users towards predictable substitutions. |
| Hashing | BCrypt, strength 12 | Above the Spring default of 10; cost is paid only at registration and sign-in. |
| Access token lifetime | 8 hours | Inside the 24-hour ceiling in the security standards; configurable, not compiled in. |
| Refresh token | **Not implemented** | The approved architecture states no refresh or logout endpoint is included. See CONFLICT-01. |
| Token storage in browser | In memory only | A token in `localStorage` is readable by any script, so one XSS bug would leak it. Cost: a page refresh requires signing in again. |
| Account lockout, MFA, recovery | **Not implemented** | No approved policy exists. See GAP-01. |

**Code:** `AuthDtos`, `SecurityConfig`, `JwtService`, `client.ts`.

---

### DEV-001 — Embedded PostgreSQL instead of Testcontainers

**Standard:** the testing standards name Testcontainers for database integration tests.

**Implemented:** `io.zonky.test:embedded-postgres`, which runs a real PostgreSQL 16 server
from a Maven artifact.

**Why:** the delivery machine has no container runtime, and none could be installed. This
runs the same engine, so Flyway migrations and PostgreSQL-specific SQL are genuinely
verified rather than approximated against an in-memory substitute. The deviation is in the
test harness only; no production code depends on it.

**Follow-up:** switch to Testcontainers in CI, where Docker is available. The test base
class is the only thing that changes.

**Code:** `TestDatabase`, `TestDatabaseInitializer`, `LocalDatabaseConfig`.

---

## Conflicts between approved documents

### CONFLICT-01 — Refresh tokens

The backlog tech notes for story `e3892eeb` specify `POST /api/auth/refresh`,
`POST /api/auth/logout`, and refresh tokens in an httpOnly cookie. The approved
architecture (Phase 2) states explicitly: *"No refresh or logout endpoint is included
because the SRS does not require either."*

**Resolved in favour of the architecture** — it is the approved API contract, and the
`refresh_tokens` table it omits does not exist in the approved data model either.
**Needs a decision** if session length turns out to be a usability problem.

### CONFLICT-02 — Endpoint paths and resource names

The backlog tech notes use `/api/assessments/single`, `/api/bulk-runs/{id}`,
`/api/me/assessments`. The architecture uses `/api/v1/...` and names the bulk resource
`bulk-assessments`.

**Resolved in favour of the architecture**, with two accommodations: the bulk sub-resources
the backlog asks for (`/summary`, `/reconciliation`, `/issues`, `/results-file`) are
implemented under the architecture's resource name, and the user-scoped list answers at
both `/api/v1/assessments` and `/api/v1/me/assessments` from one controller method rather
than duplicating the logic.

### CONFLICT-03 — Data model table names

The backlog names `assessment_record_contributions`, `assessment_issues`, `bulk_runs`,
`bulk_run_rows`. The architecture names `employment_records`, `assessment_reasons`,
`bulk_assessment_runs`.

**Resolved in favour of the architecture's tables**, extended with the columns the backlog
requires (`is_concurrency_capped`, `capped_hours_removed`, `raw_*` audit columns,
`source_checksum`, reconciliation counts) rather than creating parallel tables holding the
same facts. `bulk_run_rows` was added as the architecture has no equivalent and the AC-14
reconciliation cannot be proven without per-row classification.

### CONFLICT-04 — Design tokens

`autopilot-output/design/design-contract.json` specifies `#0057B8` as the primary colour.
The delivery stories specify Inter and `#A100FF`.

**Resolved in favour of the stories** — the design contract was generated from defaults
because no design profile came from the cloud pipeline, so it carries no approved intent.
White on `#A100FF` measures 5.3:1, which passes WCAG AA for normal text.

---

## Gaps deliberately not filled

### GAP-01 — Rate limiting on unauthenticated endpoints

The API conventions require rate limiting on registration and login, with limits marked
TBC. **Not implemented in the application.** Registration and login return `429` in the
documented contract, but nothing produces it.

**Why:** effective rate limiting for a horizontally scaled service belongs at the ingress
or gateway, and neither the platform nor the limits have been chosen. Implementing a
per-instance in-memory limiter would give the appearance of a control without the
substance, and would be wrong as soon as a second instance runs.

**Action required:** configure at the ingress when the platform is selected.

### GAP-02 — Encryption at rest, secrets management, observability

All depend on infrastructure decisions that have not been made. The application externalises
its secrets (`JWT_SECRET`, `DATABASE_*`) and emits correlation-tagged structured logs, which
is what it can do without knowing the platform.

### GAP-03 — Frontend end-to-end tests

Component-level tests exist. Browser-driven end-to-end coverage of the two flows named in
the stories (typed assessment, upload-to-download) has not been written.

**Action required:** run `/qa` with the `playwright-qa` skill against the running
application.

---

## Verified behaviour worth knowing

- **The shared engine is enforced by test, not just by intention.**
  `BulkAssessmentApiTest.singleCaseMatchesBulkResult` submits identical data through both
  the workbook and the typed form and asserts the outcome, hours, span and direct
  proportion match. This is the requirement most likely to be broken by a later change.
- **Determinism is asserted at three levels:** the calculator, the HTTP API, and the
  generated results file (compared byte-for-byte with run identifiers stripped).
- **No submitted row is dropped.** `bulk_run_rows` classifies every worksheet row, and a
  database check constraint enforces
  `source_row_count = employment_record_count + excluded_row_count`.
- **A live defect was found by smoke-testing that the unit tests missed.** Two reason
  messages shipped literal `%s`/`%d` placeholders, because `String.formatted` binds only to
  the string literal it follows and the format strings had been split across a
  concatenation. Fixed, and `rendersEveryReasonMessageFully` now asserts across all six
  outcomes that no message contains an unresolved placeholder.
