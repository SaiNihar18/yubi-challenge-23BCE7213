# AI Assistance Audit Log

Tools used: Claude Code.

Only real problems found in AI-written code are recorded here.

## Entry template

```
### Entry N
Phase:
Tool: Claude Code (model ...)
What the AI produced:
What was wrong:
How it was found:
Root cause:
Fix:
Lesson:
```

## Entries

### Entry 1
Phase: 0 (project setup)
Tool: Claude Code (model Claude Sonnet 5.5)
What the AI produced: A `pom.xml` with the Enforcer rule `requirePluginVersions`, assuming the Spring
Boot parent pinned every default plugin.
What was wrong: `maven-site-plugin` was not pinned. Maven was taking its version from built-in defaults.
How it was found: The first `./mvnw -B verify` failed in the Enforcer rule.
Root cause: Wrong assumption about what the parent POM manages.
Fix: Pinned `maven-site-plugin` 3.12.1 in `pluginManagement`.
Lesson: Do not assume pinning is complete. Let the build prove it.

### Entry 2
Phase: 1 (day counts)
Tool: Claude Code (model Claude Opus 5.5)
What the AI produced: A test asserting that under 30E/360 the half-year from 31 Aug 2026 to
28 Feb 2027 is exactly 0.5 years. This repeats the build plan's claim that a regular 30/360 coupon
is always exactly `face x rate / f`.
What was wrong: Under 30E/360 the start day 31 becomes 30, but the end day 28 stays 28, so the
period is `180 - 2 = 178` days, not 180. The claim only holds when no February month end is
involved.
How it was found: Checked the expected values by hand before the first test run. The test was fixed
before it ran.
Root cause: Treating "30/360 months are all 30 days" as true for February. Without the special
February rule, the last day of February counts as day 28 or 29.
Fix: Used a period without a February month end for the 0.5 check. Added the test
`februaryEndPeriodIsShort`, which pins 178 and 183 days. Recorded the effect in DECISIONS D7.
Lesson: Check day count claims on month-end dates, especially February, before relying on them.
