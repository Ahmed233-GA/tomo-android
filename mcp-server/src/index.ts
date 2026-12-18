#!/usr/bin/env node
import { McpServer } from "@modelcontextprotocol/server";
import { serveStdio } from "@modelcontextprotocol/server/stdio";
import * as z from "zod/v4";
import { createTomoStore, type TomoStore } from "./store.js";
import {
  computeEwmaStrengthPercent,
  computeRhythmDays,
  dateToEpochDay,
  dayOfWeekMon0,
  epochDayToDate,
  isHabitDueOn,
  parseDaysOfWeekMask,
  todayEpochDay,
  type BackupEntry,
  type BackupFocusSession,
  type BackupHabit,
  type TomoBackupSnapshot
} from "./types.js";

const store: TomoStore = createTomoStore();

function entriesMapForHabit(snapshot: TomoBackupSnapshot, habitId: number): Map<number, BackupEntry> {
  const map = new Map<number, BackupEntry>();
  for (const e of snapshot.entries) {
    if (e.habitId === habitId) map.set(e.epochDay, e);
  }
  return map;
}

function nextId(items: Array<{ id: number }>): number {
  return items.reduce((max, item) => (item.id > max ? item.id : max), 0) + 1;
}

function parseHHMM(raw: string): { hour: number; minute: number } {
  const m = /^(\d{1,2}):(\d{2})$/.exec(raw.trim());
  if (!m) throw new Error(`Invalid reminder_time "${raw}". Use 24-hour HH:MM (e.g. "08:30" or "21:00").`);
  const hour = Number(m[1]);
  const minute = Number(m[2]);
  if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
    throw new Error(`Invalid reminder_time "${raw}". Hour must be 00-23 and minute 00-59.`);
  }
  return { hour, minute };
}

function buildTodaySummary(snapshot: TomoBackupSnapshot, targetDay: number) {
  const activeHabits = snapshot.habits
    .filter((h) => !h.isArchived)
    .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id);

  const items = activeHabits
    .filter((h) => isHabitDueOn(h, targetDay))
    .map((h) => {
      const map = entriesMapForHabit(snapshot, h.id);
      const entry = map.get(targetDay);
      const strengthPercent = computeEwmaStrengthPercent(h, map, targetDay);
      const { currentRhythmDays } = computeRhythmDays(h, map, targetDay);
      const reminder = snapshot.reminders.find((r) => r.habitId === h.id && r.isEnabled);
      return {
        habitId: h.id,
        name: h.name,
        question: h.question || undefined,
        logType: h.logType,
        targetValue: h.targetValue,
        unit: h.unit || undefined,
        status: entry?.status ?? "PENDING",
        value: entry?.value ?? 0,
        note: entry?.note || undefined,
        strengthPercent,
        currentRhythmDays,
        reminderTime: reminder
          ? `${String(reminder.hour).padStart(2, "0")}:${String(reminder.minute).padStart(2, "0")}`
          : undefined
      };
    });

  const doneCount = items.filter((i) => i.status === "DONE").length;
  const skippedCount = items.filter((i) => i.status === "SKIPPED").length;
  const dateStr = epochDayToDate(targetDay);

  const todayFocusSessions = snapshot.focusSessions.filter((s) => {
    const d = new Date(s.startTimeMillis);
    const utc = Date.UTC(d.getFullYear(), d.getMonth(), d.getDate());
    return Math.floor(utc / 86_400_000) === targetDay;
  });
  const todayFocusMinutes = todayFocusSessions.reduce((acc, s) => acc + s.durationMinutes, 0);

  return {
    date: dateStr,
    storageMode: store.mode,
    doneCount,
    skippedCount,
    dueCount: items.length,
    todayFocusMinutes,
    todayFocusSessionCount: todayFocusSessions.length,
    habits: items
  };
}

function okResult(data: Record<string, unknown>) {
  return {
    content: [{ type: "text" as const, text: JSON.stringify(data, null, 2) }],
    structuredContent: data
  };
}

function errResult(error: unknown) {
  const message = error instanceof Error ? error.message : String(error);
  return {
    isError: true,
    content: [{ type: "text" as const, text: `Error: ${message}` }]
  };
}

export function createServer(): McpServer {
  const server = new McpServer({
    name: "tomo-mcp-server",
    version: "1.0.0"
  });

  // 1. tomo_get_today
  server.registerTool(
    "tomo_get_today",
    {
      title: "Get Today's Habits & Focus Summary",
      description:
        "Returns all due habits for today (or a specific YYYY-MM-DD date) with completion status, EWMA habit strength %, reminders, and focus minutes.",
      inputSchema: z.strictObject({
        date: z.string().optional().describe("Optional calendar date in YYYY-MM-DD format; defaults to today.")
      }),
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
    },
    async ({ date }, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const day = dateToEpochDay(date);
        return okResult(buildTodaySummary(snapshot, day));
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 2. tomo_list_habits
  server.registerTool(
    "tomo_list_habits",
    {
      title: "List Habits",
      description:
        "Lists Tomo habits with schedule, log type, question prompt, reminders, and EWMA strength %. Supports pagination and archived filtering.",
      inputSchema: z.strictObject({
        include_archived: z.boolean().default(false).describe("Include archived habits when true."),
        limit: z.number().int().min(1).max(100).default(50).describe("Max habits to return (1-100)."),
        offset: z.number().int().min(0).default(0).describe("Pagination offset.")
      }),
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
    },
    async ({ include_archived, limit, offset }, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const today = todayEpochDay();
        const filtered = snapshot.habits
          .filter((h) => include_archived || !h.isArchived)
          .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id);
        const page = filtered.slice(offset, offset + limit).map((h) => {
          const map = entriesMapForHabit(snapshot, h.id);
          const { currentRhythmDays, bestRhythmDays } = computeRhythmDays(h, map, today);
          const reminders = snapshot.reminders
            .filter((r) => r.habitId === h.id && r.isEnabled)
            .map((r) => `${String(r.hour).padStart(2, "0")}:${String(r.minute).padStart(2, "0")}`);
          return {
            id: h.id,
            name: h.name,
            question: h.question || undefined,
            logType: h.logType,
            targetValue: h.targetValue,
            unit: h.unit || undefined,
            scheduleType: h.scheduleType,
            isArchived: h.isArchived,
            strengthPercent: computeEwmaStrengthPercent(h, map, today),
            currentRhythmDays,
            bestRhythmDays,
            reminders
          };
        });
        return okResult({
          total: filtered.length,
          offset,
          limit,
          nextOffset: offset + page.length < filtered.length ? offset + page.length : null,
          habits: page
        });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 3. tomo_create_habit
  server.registerTool(
    "tomo_create_habit",
    {
      title: "Create Habit",
      description:
        "Creates a new habit in Tomo with optional Habit Question prompt, Check/Counter/Manual Note mode, flexible schedule, and daily reminder time.",
      inputSchema: z.strictObject({
        name: z.string().min(1).max(80).describe("Habit name (e.g. 'Deep Reading', 'Drink Water')."),
        question: z
          .string()
          .max(140)
          .optional()
          .describe("Optional reminder question (e.g. 'Did you read 15 pages today?')."),
        log_type: z.enum(["CHECK", "COUNTER", "MANUAL_NOTE"]).default("CHECK").describe("How the habit is logged."),
        target_value: z.number().positive().default(1).describe("Daily target value for COUNTER or MANUAL_NOTE."),
        unit: z.string().max(24).optional().describe("Optional unit label (e.g. 'pages', 'cups', 'min')."),
        schedule_type: z
          .enum(["DAILY", "SPECIFIC_DAYS", "TIMES_PER_WEEK", "EVERY_N_DAYS"])
          .default("DAILY")
          .describe("Habit schedule pattern."),
        days_of_week: z
          .array(z.enum(["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"]))
          .optional()
          .describe("Days when schedule_type is SPECIFIC_DAYS."),
        times_per_week: z.number().int().min(1).max(7).default(3).describe("Weekly goal when schedule_type is TIMES_PER_WEEK."),
        interval_days: z.number().int().min(2).max(30).default(2).describe("Interval when schedule_type is EVERY_N_DAYS."),
        reminder_time: z.string().optional().describe("Optional 24-hour reminder time in HH:MM (e.g. '08:30')."),
        icon_key: z.string().default("check_circle").describe("Monochrome icon key (e.g. 'book', 'water_drop', 'directions_walk', 'code')."),
        personal_cue: z.string().max(120).optional().describe("Optional 1-line personal cue.")
      }),
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false }
    },
    async (args, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const id = nextId(snapshot.habits);
        const mask = parseDaysOfWeekMask(args.days_of_week);
        const habit: BackupHabit = {
          id,
          name: args.name.trim(),
          iconKey: args.icon_key.trim() || "check_circle",
          logType: args.log_type,
          targetValue: args.log_type === "CHECK" ? 1 : args.target_value,
          unit: args.log_type === "CHECK" ? "" : (args.unit?.trim() ?? ""),
          scheduleType: args.schedule_type,
          daysOfWeekMask: mask,
          timesPerWeek: args.times_per_week,
          intervalDays: args.interval_days,
          question: args.question?.trim() ?? "",
          personalCue: args.personal_cue?.trim() ?? "",
          smartGapDelayEnabled: true,
          syncToHabitsCalendar: false,
          createdDateEpochDay: todayEpochDay(),
          sortOrder: snapshot.habits.length,
          isArchived: false
        };
        snapshot.habits.push(habit);

        if (args.reminder_time) {
          const { hour, minute } = parseHHMM(args.reminder_time);
          snapshot.reminders.push({
            id: nextId(snapshot.reminders),
            habitId: id,
            hour,
            minute,
            daysOfWeekMask: mask,
            isEnabled: true
          });
        }

        await store.save(snapshot, ctx.mcpReq.signal);
        return okResult({
          created: true,
          habit,
          reminderTime: args.reminder_time ?? null
        });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 4. tomo_update_habit
  server.registerTool(
    "tomo_update_habit",
    {
      title: "Update or Archive Habit",
      description:
        "Updates an existing habit's name, question, target, schedule, reminder time, or archives/restores it.",
      inputSchema: z.strictObject({
        habit_id: z.number().int().positive().describe("ID of the habit to update."),
        name: z.string().min(1).max(80).optional().describe("New habit name."),
        question: z.string().max(140).optional().describe("New habit question prompt."),
        target_value: z.number().positive().optional().describe("New daily target value."),
        unit: z.string().max(24).optional().describe("New unit label."),
        is_archived: z.boolean().optional().describe("Set true to archive, false to restore to Today."),
        reminder_time: z
          .string()
          .nullable()
          .optional()
          .describe("Set HH:MM (24h) to update/add reminder, or null to disable reminders.")
      }),
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: true, openWorldHint: false }
    },
    async (args, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const habit = snapshot.habits.find((h) => h.id === args.habit_id);
        if (!habit) {
          throw new Error(`Habit id=${args.habit_id} not found. Call tomo_list_habits to see valid IDs.`);
        }
        if (args.name !== undefined) habit.name = args.name.trim();
        if (args.question !== undefined) habit.question = args.question.trim();
        if (args.target_value !== undefined) habit.targetValue = args.target_value;
        if (args.unit !== undefined) habit.unit = args.unit.trim();
        if (args.is_archived !== undefined) habit.isArchived = args.is_archived;

        if (args.reminder_time !== undefined) {
          snapshot.reminders = snapshot.reminders.filter((r) => r.habitId !== habit.id);
          if (args.reminder_time !== null && args.reminder_time.trim().length > 0) {
            const { hour, minute } = parseHHMM(args.reminder_time);
            snapshot.reminders.push({
              id: nextId(snapshot.reminders),
              habitId: habit.id,
              hour,
              minute,
              daysOfWeekMask: habit.daysOfWeekMask,
              isEnabled: true
            });
          }
        }

        await store.save(snapshot, ctx.mcpReq.signal);
        return okResult({ updated: true, habit });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 5. tomo_delete_habit
  server.registerTool(
    "tomo_delete_habit",
    {
      title: "Delete Habit",
      description: "Permanently deletes a habit along with its check-in history and reminders. Prefer archiving with tomo_update_habit(is_archived=true) to preserve history.",
      inputSchema: z.strictObject({
        habit_id: z.number().int().positive().describe("ID of the habit to delete permanently.")
      }),
      annotations: { readOnlyHint: false, destructiveHint: true, idempotentHint: true, openWorldHint: false }
    },
    async ({ habit_id }, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const target = snapshot.habits.find((h) => h.id === habit_id);
        if (!target) {
          throw new Error(`Habit id=${habit_id} not found.`);
        }
        snapshot.habits = snapshot.habits.filter((h) => h.id !== habit_id);
        snapshot.entries = snapshot.entries.filter((e) => e.habitId !== habit_id);
        snapshot.reminders = snapshot.reminders.filter((r) => r.habitId !== habit_id);
        await store.save(snapshot, ctx.mcpReq.signal);
        return okResult({ deleted: true, habitId: habit_id, deletedName: target.name });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 6. tomo_log_habit
  server.registerTool(
    "tomo_log_habit",
    {
      title: "Log Habit Check-In / Counter / Skip",
      description:
        "Logs a habit entry for today or any past YYYY-MM-DD date. Supports marking DONE, forgiving SKIP (Rest Day), incrementing a COUNTER (+delta), or recording a manual value & note.",
      inputSchema: z.strictObject({
        habit_id: z.number().int().positive().describe("ID of the habit to log."),
        date: z.string().optional().describe("Optional YYYY-MM-DD date; defaults to today."),
        status: z.enum(["DONE", "SKIPPED", "PARTIAL"]).optional().describe("Explicit status. Omit with delta for COUNTER auto-completion."),
        delta: z.number().optional().describe("Increment/decrement amount for COUNTER habits (e.g. 1)."),
        value: z.number().min(0).optional().describe("Absolute numeric value for COUNTER or MANUAL_NOTE habits."),
        note: z.string().max(400).optional().describe("Optional note or reflection.")
      }),
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false }
    },
    async (args, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const habit = snapshot.habits.find((h) => h.id === args.habit_id);
        if (!habit) {
          throw new Error(`Habit id=${args.habit_id} not found. Call tomo_list_habits first.`);
        }
        const day = dateToEpochDay(args.date);
        const idx = snapshot.entries.findIndex((e) => e.habitId === habit.id && e.epochDay === day);
        const existing = idx >= 0 ? snapshot.entries[idx] : undefined;

        let nextValue = existing?.value ?? 0;
        if (args.value !== undefined) nextValue = args.value;
        else if (args.delta !== undefined) nextValue = Math.max(0, nextValue + args.delta);
        else if (args.status !== "SKIPPED") nextValue = Math.max(1, habit.targetValue);

        let nextStatus = args.status;
        if (!nextStatus) {
          if (habit.logType === "COUNTER") {
            nextStatus = nextValue >= Math.max(1, habit.targetValue) ? "DONE" : "PARTIAL";
          } else {
            nextStatus = "DONE";
          }
        }

        const entry: BackupEntry = {
          habitId: habit.id,
          epochDay: day,
          status: nextStatus,
          value: nextValue,
          note: args.note !== undefined ? args.note.trim() : (existing?.note ?? ""),
          updatedAtMillis: Date.now()
        };

        if (idx >= 0) snapshot.entries[idx] = entry;
        else snapshot.entries.push(entry);

        await store.save(snapshot, ctx.mcpReq.signal);
        const map = entriesMapForHabit(snapshot, habit.id);
        return okResult({
          logged: true,
          habitName: habit.name,
          date: epochDayToDate(day),
          entry,
          strengthPercent: computeEwmaStrengthPercent(habit, map, todayEpochDay())
        });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 7. tomo_unlog_habit
  server.registerTool(
    "tomo_unlog_habit",
    {
      title: "Clear / Undo Habit Entry",
      description: "Removes a habit's entry for today or a specified YYYY-MM-DD date.",
      inputSchema: z.strictObject({
        habit_id: z.number().int().positive().describe("ID of the habit."),
        date: z.string().optional().describe("Optional YYYY-MM-DD date; defaults to today.")
      }),
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: true, openWorldHint: false }
    },
    async ({ habit_id, date }, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const day = dateToEpochDay(date);
        const before = snapshot.entries.length;
        snapshot.entries = snapshot.entries.filter((e) => !(e.habitId === habit_id && e.epochDay === day));
        const removed = before - snapshot.entries.length;
        if (removed > 0) await store.save(snapshot, ctx.mcpReq.signal);
        return okResult({ cleared: removed > 0, habitId: habit_id, date: epochDayToDate(day) });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 8. tomo_get_habit_stats
  server.registerTool(
    "tomo_get_habit_stats",
    {
      title: "Get Habit EWMA Strength & Analytics",
      description:
        "Returns Loop-style EWMA habit strength (0-100%), current & best rhythm, 30-day completion rate, day-of-week breakdown, and recent entries.",
      inputSchema: z.strictObject({
        habit_id: z.number().int().positive().describe("ID of the habit to inspect.")
      }),
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
    },
    async ({ habit_id }, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const habit = snapshot.habits.find((h) => h.id === habit_id);
        if (!habit) throw new Error(`Habit id=${habit_id} not found.`);
        const today = todayEpochDay();
        const map = entriesMapForHabit(snapshot, habit.id);
        const strengthPercent = computeEwmaStrengthPercent(habit, map, today);
        const { currentRhythmDays, bestRhythmDays } = computeRhythmDays(habit, map, today);

        let due30 = 0;
        let done30 = 0;
        for (let d = today - 29; d <= today; d++) {
          if (d < habit.createdDateEpochDay) continue;
          const e = map.get(d);
          if (e?.status === "SKIPPED") continue;
          if (isHabitDueOn(habit, d)) {
            due30++;
            if (e?.status === "DONE") done30++;
          }
        }

        const dayNames = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
        const dowDone = [0, 0, 0, 0, 0, 0, 0];
        const dowTotal = [0, 0, 0, 0, 0, 0, 0];
        for (let d = Math.max(habit.createdDateEpochDay, today - 111); d <= today; d++) {
          const e = map.get(d);
          if (e?.status === "SKIPPED") continue;
          if (isHabitDueOn(habit, d)) {
            const idx = dayOfWeekMon0(d);
            dowTotal[idx]++;
            if (e?.status === "DONE") dowDone[idx]++;
          }
        }
        const dayOfWeekPercent = dayNames.map((day, idx) => ({
          day,
          percent: dowTotal[idx] > 0 ? Math.round((dowDone[idx] / dowTotal[idx]) * 100) : 0
        }));

        const recentEntries = [...map.values()]
          .sort((a, b) => b.epochDay - a.epochDay)
          .slice(0, 14)
          .map((e) => ({
            date: epochDayToDate(e.epochDay),
            status: e.status,
            value: e.value,
            note: e.note || undefined
          }));

        return okResult({
          habitId: habit.id,
          name: habit.name,
          question: habit.question || undefined,
          strengthPercent,
          currentRhythmDays,
          bestRhythmDays,
          consistency30dPercent: due30 > 0 ? Math.round((done30 / due30) * 100) : 0,
          totalCompleted: [...map.values()].filter((e) => e.status === "DONE").length,
          restDays: [...map.values()].filter((e) => e.status === "SKIPPED").length,
          dayOfWeekPercent,
          recentEntries
        });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 9. tomo_log_focus_session
  server.registerTool(
    "tomo_log_focus_session",
    {
      title: "Log Focus Session",
      description:
        "Records a Pomodoro or Stopwatch focus session (optionally linked to a habit, with auto-logging to today's habit entries).",
      inputSchema: z.strictObject({
        duration_minutes: z.number().int().min(1).max(360).describe("Duration in minutes (1-360)."),
        mode: z.enum(["POMODORO", "STOPWATCH"]).default("POMODORO").describe("Focus timer mode."),
        habit_id: z.number().int().positive().optional().describe("Optional linked habit ID."),
        auto_log_habit: z.boolean().default(true).describe("When true and habit_id is set, marks the habit DONE today."),
        note: z.string().max(240).optional().describe("Optional session note.")
      }),
      annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false }
    },
    async (args, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const linked = args.habit_id ? snapshot.habits.find((h) => h.id === args.habit_id) : undefined;
        if (args.habit_id && !linked) {
          throw new Error(`Linked habit id=${args.habit_id} not found.`);
        }
        const endMs = Date.now();
        const startMs = endMs - args.duration_minutes * 60_000;
        const session: BackupFocusSession = {
          id: nextId(snapshot.focusSessions),
          habitId: linked?.id ?? null,
          habitName: linked?.name ?? "Deep Focus",
          mode: args.mode,
          startTimeMillis: startMs,
          endTimeMillis: endMs,
          durationMinutes: args.duration_minutes,
          autoLoggedHabit: Boolean(linked && args.auto_log_habit),
          note: args.note?.trim() || `Focus session (${args.duration_minutes}m)`
        };
        snapshot.focusSessions.push(session);

        if (linked && args.auto_log_habit) {
          const day = todayEpochDay();
          const idx = snapshot.entries.findIndex((e) => e.habitId === linked.id && e.epochDay === day);
          const entry: BackupEntry = {
            habitId: linked.id,
            epochDay: day,
            status: "DONE",
            value: Math.max(1, linked.targetValue),
            note: session.note,
            updatedAtMillis: endMs
          };
          if (idx >= 0) snapshot.entries[idx] = entry;
          else snapshot.entries.push(entry);
        }

        await store.save(snapshot, ctx.mcpReq.signal);
        return okResult({ recorded: true, session });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // 10. tomo_get_focus_stats
  server.registerTool(
    "tomo_get_focus_stats",
    {
      title: "Get Focus Timeline & Weekly Stats",
      description:
        "Returns today's focus total & session timeline, 7-day focus minutes trend, and peak 2-hour focus window.",
      inputSchema: z.strictObject({
        days: z.number().int().min(1).max(30).default(7).describe("Number of recent days for trend summary (default 7).")
      }),
      annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
    },
    async ({ days }, ctx) => {
      try {
        const snapshot = await store.load(ctx.mcpReq.signal);
        const today = todayEpochDay();
        const sessions = snapshot.focusSessions;

        const dayMinutes = new Map<number, number>();
        const bucketMinutes = new Map<number, number>();
        const todaySessions: BackupFocusSession[] = [];

        for (const s of sessions) {
          const d = new Date(s.startTimeMillis);
          const eDay = Math.floor(Date.UTC(d.getFullYear(), d.getMonth(), d.getDate()) / 86_400_000);
          dayMinutes.set(eDay, (dayMinutes.get(eDay) ?? 0) + s.durationMinutes);
          const bucket = Math.floor(d.getHours() / 2) * 2;
          bucketMinutes.set(bucket, (bucketMinutes.get(bucket) ?? 0) + s.durationMinutes);
          if (eDay === today) todaySessions.push(s);
        }

        const trend = [];
        let windowTotal = 0;
        for (let offset = days - 1; offset >= 0; offset--) {
          const d = today - offset;
          const mins = dayMinutes.get(d) ?? 0;
          windowTotal += mins;
          trend.push({ date: epochDayToDate(d), minutes: mins });
        }

        const totalAll = [...bucketMinutes.values()].reduce((a, b) => a + b, 0);
        let peakWindow: { label: string; minutes: number; sharePercent: number } | null = null;
        if (totalAll > 0) {
          let bestStart = 0;
          let bestMin = -1;
          for (const [h, m] of bucketMinutes.entries()) {
            if (m > bestMin) {
              bestMin = m;
              bestStart = h;
            }
          }
          peakWindow = {
            label: `${String(bestStart).padStart(2, "0")}:00 - ${String((bestStart + 2) % 24).padStart(2, "0")}:00`,
            minutes: bestMin,
            sharePercent: Math.round((bestMin / totalAll) * 100)
          };
        }

        return okResult({
          todayMinutes: dayMinutes.get(today) ?? 0,
          todaySessionCount: todaySessions.length,
          todayTimeline: todaySessions
            .sort((a, b) => a.startTimeMillis - b.startTimeMillis)
            .map((s) => ({
              habitName: s.habitName,
              mode: s.mode,
              durationMinutes: s.durationMinutes,
              note: s.note || undefined
            })),
          periodTotalMinutes: windowTotal,
          dailyTrend: trend,
          mostFocusedWindow: peakWindow
        });
      } catch (err) {
        return errResult(err);
      }
    }
  );

  // Resource: tomo://today/summary
  server.registerResource(
    "tomo_today_summary",
    "tomo://today/summary",
    {
      title: "Tomo Today Summary",
      description: "Live JSON snapshot of today's habits, completion states, EWMA strength, and focus total.",
      mimeType: "application/json"
    },
    async (uri, ctx) => {
      const snapshot = await store.load(ctx.mcpReq.signal);
      const summary = buildTodaySummary(snapshot, todayEpochDay());
      return {
        contents: [{ uri: uri.href, mimeType: "application/json", text: JSON.stringify(summary, null, 2) }]
      };
    }
  );

  return server;
}

serveStdio(createServer);
console.error(`tomo-mcp-server running on stdio (mode=${store.mode})`);
