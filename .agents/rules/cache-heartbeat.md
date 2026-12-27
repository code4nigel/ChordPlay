# Rule: Long-Running Command Cache Heartbeat

To avoid prompt cache expiration (~5 min TTL) during long-running terminal commands:

- For commands expected to take longer than ~3 minutes (e.g., clean/cold Gradle builds, full test suites, `gh run watch`), set `NotificationTimeoutSeconds: 180` on `run_command` instead of using shell `sleep` loops.
- On a heartbeat notification where the command is still running normally, do not run extra checks, inspect logs unnecessarily, or kill the process—just wait for it to finish.
