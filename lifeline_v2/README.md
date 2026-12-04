# Lifeline — Setup & What's New (Round 4)

This round: a real bug found and fixed in the schema script itself (this
explains the data-loss-on-restart symptom), a diagnostic error page so
the next 500 actually tells us what broke, and the triage redesign —
search by name/phone instead of an ever-growing list, urgency removed
from the patient view since it's a property of a clinical episode, not
a permanent label on the person.

## 1. The schema script had a real bug — found by actually running it
I installed MariaDB (MySQL-compatible) in my own sandbox and ran
`sql/lifeline_full_schema.sql` against it for real, repeatedly, instead
of just re-reading the text. It failed on the second run:
`inventory_items` and `recipient_requests` reference each other (a
specimen can point at the waitlist request it fulfilled, and a waitlist
request can point at the specimen that fulfilled it), and the DROP
statements weren't ordered to handle that circular reference — so
re-running the script after the recipient-waitlist feature was added
would throw a foreign-key error and abort partway through, potentially
leaving you with a half-dropped, half-rebuilt database. **This is
almost certainly connected to your "everything I add disappears or
breaks" experience.** It's fixed now — I verified three consecutive
runs against a live database, all clean.

## 2. Real persistence behavior (this part isn't a bug)
`spring.jpa.hibernate.ddl-auto=none` means the Spring Boot app itself
never creates, drops, or modifies tables — starting and stopping
`./mvnw spring-boot:run` does not touch your data. Only running
`sql/lifeline_full_schema.sql` wipes things back to sample data, since
it starts with DROP TABLE statements by design (that's how you get a
clean slate when you want one). If patients you registered through the
web app vanished, the schema script was re-run at some point — likely
hitting the bug above, which may have left the database in a broken
half-state that looked like "lost data" but was actually a failed
script run.

**Yes, you can and should connect directly to MySQL from VS Code** —
install the "SQLTools" or "MySQL" extension, connect to
`localhost:3306`, database `lifeline_dbs`, user `root`, the password
from `application.properties`. You'll see your data persist exactly as
the web app left it, as long as you don't re-run the schema script.

## 3. Diagnostic error page instead of the generic Whitelabel page
I could not reproduce the surgeon/dispatcher 500 — I checked every
layer I have access to (the live schema, entity-to-column mappings,
every repository query, the controller logic) against a real running
database and found no defect in any of them. Rather than keep
guessing, `application.properties` now turns on full error detail, and
a new `GlobalErrorHandler` catches anything that reaches the top level
(including template-rendering exceptions, which a try/catch inside a
controller method can't catch) and shows a plain page with the actual
exception type, message, and root cause instead of "status=500" with
nothing else. **If you hit an error again, send me exactly what that
page shows** — that will pinpoint it immediately instead of more
back-and-forth guessing.

## 4. Triage: search instead of a growing list, urgency removed
You were right on both counts:
- **Urgency doesn't belong on the patient list.** It's a property of a
  specific clinical episode (an admission, or now a waitlist request)
  — not a permanent label on a person who might just be in for a
  checkup. The "ACTIVE — URGENCY 95" badge and "NO ACTIVE STAY" status
  are gone from the patient view entirely. Urgency still exists where
  it actually means something: on individual admissions (updatable, as
  of last round) and on waitlist requests.
- **The patient list no longer loads everyone.** `/triage` opens with
  an empty search box. Search by name or phone number
  (`/triage/search?query=...`) pulls up matching patients — partial
  name match, exact-or-partial phone match — instead of rendering
  every patient that's ever existed. Phone number is now a required
  field on the admission form and stored on `patients.phone_number`,
  since it's a far more reliable identifier than name (names collide).
- Clicking a search result still goes to the same full-history detail
  page as before — every admission that patient's ever had, expense
  ledgers, the works.

## Setup
1. Run `sql/lifeline_full_schema.sql` — full drop-and-recreate, fixed
   FK ordering, now includes `patients.phone_number`. **This will erase
   any data currently in the database** — back up first if you've
   registered real patients you want to keep, since there's no
   migration path from the old schema to this one other than starting
   fresh.
2. `application.properties` unchanged except for the new error-detail
   settings at the bottom — nothing to configure there.
3. `./mvnw spring-boot:run`.

## Test logins

| Username          | Password        | Role       |
|--------------------|-----------------|------------|
| admin              | admin123        | ADMIN      |
| surgeon_arjun      | surgeon123      | SURGEON    |
| dispatcher_kavya   | dispatch123     | DISPATCHER |
| triage_neha        | triage123       | TRIAGE     |
| courier_dan        | hashed_pass_123 | COURIER    |

## If surgeon/dispatcher still errors after this
1. Confirm you re-ran the **latest** `sql/lifeline_full_schema.sql` —
   the one in this delivery, not an earlier copy.
2. Hit `/surgeon` or `/dispatcher` again. You should now see either the
   normal dashboard, or the new dark diagnostic page with a red heading
   "An exception reached the top level."
3. If you see the diagnostic page, copy the four fields shown
   (exception type, exception message, root cause type, root cause
   message) exactly and send them over — that pinpoints the fix
   immediately rather than more guessing on my end.
4. The full stack trace is also printed in the terminal where
   `./mvnw spring-boot:run` is running, further up than wherever the
   request log line is — worth pasting that too if you can.

## Trying the new search flow
1. Log in as `triage_neha`.
2. Search "Priya" or "+9198" — either should find Priya Nair.
3. Search "Rohan" — finds Rohan Mehta, click through to his 3-visit
   history with per-stay billing.
4. Admit a brand-new patient with a phone number — you land directly
   on their detail page rather than back on an empty search box.
