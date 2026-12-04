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
