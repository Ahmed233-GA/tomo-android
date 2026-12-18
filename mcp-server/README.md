# Tomo MCP Server (`tomo-mcp-server`)

Control your **Tomo Android Habit Tracker** directly from **Antigravity**, **Claude Desktop**, **Claude Code**, **Cursor**, **Gemini CLI**, or any MCP-compatible AI tool — just like Google Tasks MCP.

## Tools Included (10 Tools + 1 Live Resource)

| Tool | Purpose |
|---|---|
| `tomo_get_today` | Get today's due habits, completion states, EWMA strength %, and focus total |
| `tomo_list_habits` | List active or archived habits with schedules, reminders, and strength |
| `tomo_create_habit` | Create a habit (`CHECK`, `COUNTER`, `MANUAL_NOTE`, question prompt, schedule, reminder) |
| `tomo_update_habit` | Edit name, question, target, reminder, or archive/restore |
| `tomo_delete_habit` | Permanently delete a habit and its history |
| `tomo_log_habit` | Mark `DONE`, forgiving `SKIP` (Rest Day), `+1` counter increment, or note/value (today or past date) |
| `tomo_unlog_habit` | Undo / clear an entry on today or a past date |
| `tomo_get_habit_stats` | Full Loop-style EWMA strength (`0–100%`), rhythm, 30d consistency, and Day-of-Week breakdown |
| `tomo_log_focus_session` | Log a Pomodoro or Stopwatch focus session (with optional habit auto-log) |
| `tomo_get_focus_stats` | Today's focus timeline, 7-day focus trend, and peak 2-hour window |
| `tomo://today/summary` | Live MCP Resource with today's JSON summary |

---

## Quick Setup (2 Minutes)

### 1. Build the Server
```bash
cd mcp-server
npm install
npm run build
```

### 2. Connect to Your AI Tool
Sign in once inside the **Tomo Android app** (`Settings -> Cloud Sync (Supabase)`), then add this entry to your AI tool's MCP config (`mcp_config.json`, `claude_desktop_config.json`, `.mcp.json`, or `settings.json`):

```json
{
  "mcpServers": {
    "tomo": {
      "command": "node",
      "args": [
        "D:/Projects File/Google-Antigravity-Files/01-Projects/tomo-android/mcp-server/dist/index.js"
      ],
      "env": {
        "TOMO_EMAIL": "your-email@example.com",
        "TOMO_PASSWORD": "your-tomo-password"
      }
    }
  }
}
```

### Offline / Local Test Mode (No Account Needed)
To test locally against a JSON file before connecting your cloud account, swap `TOMO_EMAIL` / `TOMO_PASSWORD` with `TOMO_LOCAL_FILE`:

```json
{
  "mcpServers": {
    "tomo": {
      "command": "node",
      "args": [
        "D:/Projects File/Google-Antigravity-Files/01-Projects/tomo-android/mcp-server/dist/index.js"
      ],
      "env": {
        "TOMO_LOCAL_FILE": "D:/tomo-local-test.json"
      }
    }
  }
}
```

## Verify Locally
```bash
npm run build
npm run smoke
```
