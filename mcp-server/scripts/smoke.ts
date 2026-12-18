import { strict as assert } from "node:assert";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { Client } from "@modelcontextprotocol/client";
import { getDefaultEnvironment, StdioClientTransport } from "@modelcontextprotocol/client/stdio";

const tempDir = mkdtempSync(join(tmpdir(), "tomo-mcp-smoke-"));
const localFile = join(tempDir, "tomo-test.json");

const client = new Client({ name: "tomo-smoke-test", version: "1.0.0" });

try {
  await client.connect(
    new StdioClientTransport({
      command: "node",
      args: ["dist/index.js"],
      env: { ...getDefaultEnvironment(), TOMO_LOCAL_FILE: localFile }
    })
  );

  // 1. Verify all 10 tools registered
  const { tools } = await client.listTools();
  const names = tools.map((t) => t.name).sort();
  assert.deepEqual(names, [
    "tomo_create_habit",
    "tomo_delete_habit",
    "tomo_get_focus_stats",
    "tomo_get_habit_stats",
    "tomo_get_today",
    "tomo_list_habits",
    "tomo_log_focus_session",
    "tomo_log_habit",
    "tomo_unlog_habit",
    "tomo_update_habit"
  ]);

  // 2. Create habit
  const created = await client.callTool({
    name: "tomo_create_habit",
    arguments: {
      name: "Deep Reading",
      question: "Did you read 15 pages today?",
      log_type: "MANUAL_NOTE",
      target_value: 15,
      unit: "pages",
      reminder_time: "09:30",
      icon_key: "book"
    }
  });
  assert.ok(!created.isError, `create failed: ${JSON.stringify(created.content)}`);
  const createdData = created.structuredContent as { habit: { id: number } };
  const habitId = createdData.habit.id;
  assert.equal(habitId, 1);

  // 3. Log habit done
  const logged = await client.callTool({
    name: "tomo_log_habit",
    arguments: { habit_id: habitId, status: "DONE", value: 18, note: "Finished Ch 4" }
  });
  assert.ok(!logged.isError, `log failed: ${JSON.stringify(logged.content)}`);

  // 4. Read today summary + stats
  const today = await client.callTool({ name: "tomo_get_today", arguments: {} });
  assert.ok(!today.isError);
  const todayData = today.structuredContent as { doneCount: number; dueCount: number };
  assert.equal(todayData.doneCount, 1);
  assert.equal(todayData.dueCount, 1);

  const stats = await client.callTool({ name: "tomo_get_habit_stats", arguments: { habit_id: habitId } });
  assert.ok(!stats.isError);
  const statsData = stats.structuredContent as { strengthPercent: number; totalCompleted: number };
  assert.ok(statsData.strengthPercent > 0);
  assert.equal(statsData.totalCompleted, 1);

  // 5. Log Focus Session + verify focus stats
  const focus = await client.callTool({
    name: "tomo_log_focus_session",
    arguments: { duration_minutes: 25, mode: "POMODORO", habit_id: habitId, note: "Deep reading block" }
  });
  assert.ok(!focus.isError);

  const focusStats = await client.callTool({ name: "tomo_get_focus_stats", arguments: { days: 7 } });
  assert.ok(!focusStats.isError);
  const fData = focusStats.structuredContent as { todayMinutes: number; todaySessionCount: number };
  assert.equal(fData.todayMinutes, 25);
  assert.equal(fData.todaySessionCount, 1);

  // 6. Invalid input rejected cleanly
  const bad = await client.callTool({ name: "tomo_get_habit_stats", arguments: { habit_id: 9999 } });
  assert.equal(bad.isError, true);

  // 7. Archive & delete
  const archived = await client.callTool({ name: "tomo_update_habit", arguments: { habit_id: habitId, is_archived: true } });
  assert.ok(!archived.isError);

  const del = await client.callTool({ name: "tomo_delete_habit", arguments: { habit_id: habitId } });
  assert.ok(!del.isError);

  // 8. Resource read
  const res = await client.readResource({ uri: "tomo://today/summary" });
  assert.ok(res.contents.length === 1);

  console.error("ALL 10 TOMO MCP TOOLS + RESOURCE SMOKE TEST PASSED!");
} finally {
  await client.close();
  rmSync(tempDir, { recursive: true, force: true });
}
