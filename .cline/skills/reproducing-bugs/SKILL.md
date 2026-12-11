---
name: chrome-bug-reproducer
description: Connects to the user's active Google Chrome browser session via the chrome-devtools MCP server to reproduce UI/runtime bugs, inspect console and network logs, and fix the underlying code. Use when asked to reproduce, debug, or verify a bug in an open browser session.
---

# Chrome Active Session Bug Reproducer

Follow this workflow whenever reproducing or debugging an issue in the user's active Chrome browser:

## 1. Connect to the Existing Browser Session
- Use the `chrome-devtools` MCP server tools (do NOT launch Cline's built-in headless browser unless `chrome-devtools` is unavailable).
- List open tabs/pages first (`list_pages`) and select the active tab matching the target app or URL.
- If connection fails, remind the user to enable remote debugging at `chrome://inspect/#remote-debugging` and approve the Chrome connection prompt.

## 2. Capture Baseline & Reproduce the Bug
- Before interacting, clear or note existing console/network noise, or check `list_console_messages` and `list_network_requests` to see if errors are already present.
- Take a DOM/accessibility snapshot (`take_snapshot`) or screenshot (`take_screenshot`) to locate interactive elements accurately.
- Execute the exact reproduction steps provided by the user (`click`, `fill`, `navigate_page`, etc.).
- Note: Respect the user's existing authenticated session—do not log out or clear cookies/storage unless explicitly instructed.

## 3. Gather Diagnostic Evidence
Once the bug occurs, collect all relevant evidence before editing code:
- **Console Logs:** Run `list_console_messages` (and `get_console_message` for stack traces) to capture uncaught exceptions, React/Vue warnings, or failed assertions.
- **Network Failures:** Run `list_network_requests` and inspect failing (`4xx`/`5xx`) or malformed payloads with `get_network_request`.
- **DOM / State:** Capture a post-reproduction `take_snapshot` or `take_screenshot` to verify visual or state anomalies.

## 4. Locate, Fix, and Verify
- Trace the stack trace, failing API endpoint, or broken selector back to the source files in the workspace.
- Implement the minimal, clean fix.
- Reload or re-run the exact reproduction steps in the connected Chrome tab to confirm the console errors are gone and the expected behavior works.
