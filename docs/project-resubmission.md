# Project resubmission

Solo and group projects now support:

1. A reviewer selects **Resubmit Project (Request Changes)**, enters feedback (1–250 characters), and submits the request.
2. The project enters `RESUBMIT`. Its reviewer ID, feedback and request timestamp are retained. The student receives an in-app notification and an email.
3. The owner opens their profile and selects **Edit and Resubmit**. For group projects, only the team lead can do this; membership stays unchanged.
4. The existing project is updated and returns to `PENDING_REVIEW`, with a resubmission timestamp and the same assigned reviewer. It is not a new project and does not consume the new-project submission cooldown.
5. That reviewer can approve, reject, or request another revision. The review history retains each decision.

Both `RESUBMIT` and resubmitted `PENDING_REVIEW` projects are excluded from public approved-project queries. Private student listings include both states. The review queue and recommendations include assigned projects even if the student's revised domain no longer matches the reviewer's preferences. Other reviewers cannot see assigned projects in their queues or take actions on them by ID. Review actions remain disabled while waiting for student changes.

State changes acquire a database write lock on the project to serialize simultaneous decisions and submissions. Repeated submissions return 409; attempts by another owner or reviewer return 403. Feedback and editable fields are validated. Client-supplied reviewer IDs, ownership and statuses are not bound by the resubmission DTO.

## API

Paths below are relative to the configured API base (including `/api`, if configured).

| Method | Path | Access |
| --- | --- | --- |
| POST | `/reviewer/review/project/{id}/request-changes` | Reviewer |
| POST | `/reviewer/review/groupProject/{id}/request-changes` | Reviewer |
| POST | `/project/{id}/resubmit` | Project owner |
| POST | `/groupProject/{id}/resubmit` | Team lead |

Request changes body: `{"feedback":"Add setup instructions and fix the demo link."}`

Resubmission body (same shape for solo and group):

```json
{
  "projectName": "Updated project name",
  "description": "Updated description",
  "githubUrl": "https://github.com/owner/repository",
  "liveUrl": "https://example.com",
  "choice": "Web Development",
  "tech1": "React",
  "tech2": "Spring Boot",
  "tech3": "MySQL"
}
```

## Deployment

Apply `HubBackEnd/db/project-resubmission.sql` once to the target MySQL database **before** deploying the backend and frontend. Back up the database first. The script assumes the existing Spring naming strategy (`project`, `group_project`, `project_review`). It expands the status enums, including the history enums, and adds nullable metadata columns. It does not change existing project statuses. Do not rerun the `ADD COLUMN` script if Hibernate or a prior deployment already created those columns; inspect the schema first.

No production migration or deployment is performed by this change. Rolling back the old application after `RESUBMIT` rows exist requires resolving those rows first, because the old Java enum cannot read them.

## Verification

- Backend: `cd HubBackEnd && bash mvnw test` (Windows: `mvnw.cmd test`), using JDK 17+ with Java 17 compilation support.
- Frontend: `cd HubFrontend && npm ci && npm run build`.
- `ProjectResubmissionTest` exercises persisted solo/group workflows, reviewer isolation, student ownership, duplicate submission rejection, required feedback, DTO validation, visibility, repeated requests, and deletion with multiple review records against the isolated H2 test database. Outgoing email is mocked.
- Manually check with two reviewers and one student: request changes, inspect both profiles, edit and resubmit, verify the second reviewer cannot act, then approve and verify public visibility. Repeat for a group project and rejection.

### Verified results

- All 15 backend tests passed (including 4 resubmission tests), with zero failures or errors, using JDK 17 and isolated H2 data.
- The frontend production build passed.
- In this restricted execution environment, Mockito's agent was loaded at JVM startup using Maven's `-DargLine=-javaagent:/path/to/byte-buddy-agent.jar`; runtime self-attachment is unavailable here. No application dependency or build configuration was changed for this workaround.
- MySQL migration execution and a browser walkthrough against a deployed environment remain deployment checks.
