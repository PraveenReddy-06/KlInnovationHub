# Preventing duplicate project submissions

Both new-project endpoints share the same three-hour cooldown per submitting student.
For a group, only the team lead consumes the cooldown. Team members keep their own
eligibility. Existing authorization, membership, approval and publication rules apply.

## Deployment

1. Back up MySQL and check `SHOW CREATE TABLE project` and `SHOW CREATE TABLE group_project`.
   Confirm the owner columns are `student_id` and `team_lead` respectively.
2. Apply [project-submission.sql](../HubBackEnd/db/project-submission.sql) once before
   starting the updated backend. Skip any columns or indexes already created by Hibernate.
   The script adds four nullable columns and two unique indexes per table. Existing rows,
   including old duplicates, remain intact. A null `submitted_at` means the original
   submission time is unknown.
3. Deploy the backend and then the frontend. Retire all instances of the old backend
   before relying on the new checks. Older clients can still submit without a key.
4. In staging, verify that rapid clicks create one pending project and one student
   notification. Check the reviewer inbox using test recipients. Confirm that a
   separate project is blocked for the next three hours.
5. If rolling the application back, keep the additive columns and indexes. The old
   code cannot enforce the new rules. Reconcile any submissions made during rollback
   before deploying the fix again.

## Requests and retries

- The paths remain `POST /project/submit` and `POST /groupProject/submit/{teamLeadId}`.
  Both accept an optional UUID in `submissionKey`. The response strings remain unchanged.
- Each form keeps its own key for an unchanged payload while the page is open. Both
  buttons are disabled until an error or the successful dashboard redirect.
- The server locks the student's row before checking the key. An exact retry for the
  same owner and endpoint returns the previous success without repeating the insert,
  notification, email or cooldown. Reusing a key for a different payload returns 409.
  The key and request fingerprint live with the project and expire when it is deleted.
- For a new request, the database conditionally updates the cooldown timestamp.
  Competing requests get 429 even when Hibernate loaded an older timestamp in the
  controller. The update, project and in-app notification commit or roll back together.
- A student who has already submitted the same active GitHub URL as solo owner or
  team lead receives 409 after the cooldown. Matching ignores case, www, scheme,
  trailing slashes, .git, query strings and fragments. Distinct paths within a
  repository are kept separate. Rejected projects can be submitted again after
  the cooldown. Historical rows are checked even when their new metadata is null.
- [Revisions](project-resubmission.md) keep the original project, submission time,
  team and reviewer. Only a changed URL is checked for a collision. A revision
  does not consume the cooldown.
- Reviewer invitations are sent after commit, once per matching reviewer. Delivery
  is synchronous and best effort. A delivery failure does not cancel the submission,
  and there is no durable retry queue.

## Verification

Run `bash mvnw test` in HubBackEnd with the isolated test profile, and
`npm ci && npm run build` in HubFrontend. ProjectSubmissionTest synchronizes three
authenticated requests immediately after the controller's student lookup to reproduce
the original race. It uses a mock mail sender. Never point the tests at production:
the test configuration creates and drops its schema.
