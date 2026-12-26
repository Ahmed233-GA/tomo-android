import type { UserTomoStore } from "./supabase";
import {
  computeEwmaStrengthPercent,
  computeRhythmDays,
  dateToEpochDay,
  dayOfWeekMon0,
  epochDayToDate,
  isHabitDueOn,
  normalizeTimeZone,
  parseDaysOfWeekMask,
  resolveEffectiveTimeZone,
  timestampHourInTimeZone,
  timestampToEpochDay,
  todayEpochDay,
  type BackupEntry,
  type BackupFocusSession,
  type BackupHabit,
  type FocusMode,
  type HabitLogType,
  type ScheduleType,
  type TomoBackupSnapshot
} from "./types";

const SUPPORTED_PROTOCOLS = ["2025-06-18", "2025-03-26", "2024-11-05"] as const;
const MAX_JSON_RPC_BATCH_SIZE = 20;

interface JsonRpcRequest {
  jsonrpc?: string;
  id?: string | number | null;
  method?: string;
  params?: Record<string, unknown>;
}

interface JsonRpcResponse {
  jsonrpc: "2.0";
  id: string | number | null;
  result?: unknown;
  error?: { code: number; message: string; data?: unknown };
}

interface ToolDefinition {
  name: string;
  title: string;
  description: string;
  inputSchema: Record<string, unknown>;
  annotations: {
    readOnlyHint: boolean;
    destructiveHint?: boolean;
    idempotentHint: boolean;
    openWorldHint: boolean;
  };
}

export const TOMO_TOOLS: ToolDefinition[] = [
  {
    name: "tomo_get_today",
    title: "Get Today's Habits & Focus Summary",
    description:
      "Returns all due habits for today (or a specific YYYY-MM-DD date) with completion status, EWMA habit strength %, reminders, and focus minutes.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      properties: {
        date: { type: "string", description: "Optional calendar date in YYYY-MM-DD format; defaults to today." },
        timezone: { type: "string", description: "Optional IANA timezone (e.g. 'Africa/Cairo', 'America/New_York'); defaults to snapshot timezone or UTC." }
      }
    },
    annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
  },
  {
    name: "tomo_list_habits",
    title: "List Habits",
    description:
      "Lists Tomo habits with schedule, log type, question prompt, reminders, and EWMA strength %. Supports pagination and archived filtering.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      properties: {
        include_archived: { type: "boolean", default: false, description: "Include archived habits when true." },
        limit: { type: "integer", minimum: 1, maximum: 100, default: 50, description: "Max habits to return (1-100)." },
        offset: { type: "integer", minimum: 0, default: 0, description: "Pagination offset." },
        timezone: { type: "string", description: "Optional IANA timezone for strength calculation." }
      }
    },
    annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
  },
  {
    name: "tomo_create_habit",
    title: "Create Habit",
    description:
      "Creates a new habit in Tomo with optional Habit Question prompt, Check/Counter/Manual Note mode, flexible schedule, and daily reminder time.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["name"],
      properties: {
        name: { type: "string", minLength: 1, maxLength: 80, description: "Habit name (e.g. 'Deep Reading', 'Drink Water')." },
        question: { type: "string", maxLength: 140, description: "Optional reminder question (e.g. 'Did you read 15 pages today?')." },
        log_type: { type: "string", enum: ["CHECK", "COUNTER", "MANUAL_NOTE"], default: "CHECK", description: "How the habit is logged." },
        target_value: { type: "number", exclusiveMinimum: 0, default: 1, description: "Daily target value for COUNTER or MANUAL_NOTE." },
        unit: { type: "string", maxLength: 24, description: "Optional unit label (e.g. 'pages', 'cups', 'min')." },
        schedule_type: {
          type: "string",
          enum: ["DAILY", "SPECIFIC_DAYS", "TIMES_PER_WEEK", "EVERY_N_DAYS"],
          default: "DAILY",
          description: "Habit schedule pattern."
        },
        days_of_week: {
          type: "array",
          items: { type: "string", enum: ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"] },
          description: "Days when schedule_type is SPECIFIC_DAYS."
        },
        times_per_week: { type: "integer", minimum: 1, maximum: 7, default: 3, description: "Weekly goal when schedule_type is TIMES_PER_WEEK." },
        interval_days: { type: "integer", minimum: 2, maximum: 30, default: 2, description: "Interval when schedule_type is EVERY_N_DAYS." },
        reminder_time: { type: "string", description: "Optional 24-hour reminder time in HH:MM (e.g. '08:30')." },
        icon_key: { type: "string", default: "check_circle", description: "Monochrome icon key (e.g. 'book', 'water_drop', 'directions_walk', 'code')." },
        personal_cue: { type: "string", maxLength: 120, description: "Optional 1-line personal cue." },
        timezone: { type: "string", description: "Optional IANA timezone for created date." }
      }
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false }
  },
  {
    name: "tomo_update_habit",
    title: "Update or Archive Habit",
    description:
      "Updates an existing habit's name, question, target, schedule, reminder time, or archives/restores it.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["habit_id"],
      properties: {
        habit_id: { type: "integer", minimum: 1, description: "ID of the habit to update." },
        name: { type: "string", minLength: 1, maxLength: 80, description: "New habit name." },
        question: { type: "string", maxLength: 140, description: "New habit question prompt." },
        target_value: { type: "number", exclusiveMinimum: 0, description: "New daily target value." },
        unit: { type: "string", maxLength: 24, description: "New unit label." },
        is_archived: { type: "boolean", description: "Set true to archive, false to restore to Today." },
        reminder_time: {
          type: ["string", "null"],
          description: "Set HH:MM (24h) to update/add reminder, or null to disable reminders."
        }
      }
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: true, openWorldHint: false }
  },
  {
    name: "tomo_delete_habit",
    title: "Delete Habit",
    description:
      "Permanently deletes a habit along with its check-in history and reminders. Prefer archiving with tomo_update_habit(is_archived=true) to preserve history.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["habit_id"],
      properties: {
        habit_id: { type: "integer", minimum: 1, description: "ID of the habit to delete permanently." }
      }
    },
    annotations: { readOnlyHint: false, destructiveHint: true, idempotentHint: true, openWorldHint: false }
  },
  {
    name: "tomo_log_habit",
    title: "Log Habit Check-In / Counter / Skip",
    description:
      "Logs a habit entry for today or any past YYYY-MM-DD date. Supports marking DONE, forgiving SKIP (Rest Day), incrementing a COUNTER (+delta), or recording a manual value & note.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["habit_id"],
      properties: {
        habit_id: { type: "integer", minimum: 1, description: "ID of the habit to log." },
        date: { type: "string", description: "Optional YYYY-MM-DD date; defaults to today." },
        status: { type: "string", enum: ["DONE", "SKIPPED", "PARTIAL"], description: "Explicit status. Omit with delta for COUNTER auto-completion." },
        delta: { type: "number", description: "Increment/decrement amount for COUNTER habits (e.g. 1)." },
        value: { type: "number", minimum: 0, description: "Absolute numeric value for COUNTER or MANUAL_NOTE habits." },
        note: { type: "string", maxLength: 400, description: "Optional note or reflection." },
        timezone: { type: "string", description: "Optional IANA timezone for default date." }
      }
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false }
  },
  {
    name: "tomo_unlog_habit",
    title: "Clear / Undo Habit Entry",
    description: "Removes a habit's entry for today or a specified YYYY-MM-DD date.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["habit_id"],
      properties: {
        habit_id: { type: "integer", minimum: 1, description: "ID of the habit." },
        date: { type: "string", description: "Optional YYYY-MM-DD date; defaults to today." },
        timezone: { type: "string", description: "Optional IANA timezone for default date." }
      }
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: true, openWorldHint: false }
  },
  {
    name: "tomo_get_habit_stats",
    title: "Get Habit EWMA Strength & Analytics",
    description:
      "Returns Loop-style EWMA habit strength (0-100%), current & best rhythm, 30-day completion rate, day-of-week breakdown, and recent entries.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["habit_id"],
      properties: {
        habit_id: { type: "integer", minimum: 1, description: "ID of the habit to inspect." },
        timezone: { type: "string", description: "Optional IANA timezone for today cutoff." }
      }
    },
    annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
  },
  {
    name: "tomo_log_focus_session",
    title: "Log Focus Session",
    description:
      "Records a Pomodoro or Stopwatch focus session (optionally linked to a habit, with auto-logging to today's habit entries).",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      required: ["duration_minutes"],
      properties: {
        duration_minutes: { type: "integer", minimum: 1, maximum: 360, description: "Duration in minutes (1-360)." },
        mode: { type: "string", enum: ["POMODORO", "STOPWATCH"], default: "POMODORO", description: "Focus timer mode." },
        habit_id: { type: "integer", minimum: 1, description: "Optional linked habit ID." },
        auto_log_habit: { type: "boolean", default: true, description: "When true and habit_id is set, marks the habit DONE today." },
        note: { type: "string", maxLength: 240, description: "Optional session note." },
        timezone: { type: "string", description: "Optional IANA timezone for auto-logged habit date." }
      }
    },
    annotations: { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false }
  },
  {
    name: "tomo_get_focus_stats",
    title: "Get Focus Timeline & Weekly Stats",
    description:
      "Returns today's focus total & session timeline, 7-day focus minutes trend, and peak 2-hour focus window.",
    inputSchema: {
      type: "object",
      additionalProperties: false,
      properties: {
        days: { type: "integer", minimum: 1, maximum: 30, default: 7, description: "Number of recent days for trend summary (default 7)." },
        timezone: { type: "string", description: "Optional IANA timezone for daily buckets & peak focus window." }
      }
    },
    annotations: { readOnlyHint: true, idempotentHint: true, openWorldHint: false }
  }
];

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

function requirePositiveInt(val: unknown, field: string): number {
  if (typeof val !== "number" || !Number.isInteger(val) || val < 1) {
    throw new Error(`"${field}" must be a positive integer.`);
  }
  return val;
}

function optionalString(val: unknown, field: string, maxLen?: number): string | undefined {
  if (val === undefined) return undefined;
  if (typeof val !== "string") throw new Error(`"${field}" must be a string.`);
  if (maxLen !== undefined && val.length > maxLen) {
    throw new Error(`"${field}" must be at most ${maxLen} characters.`);
  }
  return val;
}

function buildTodaySummary(snapshot: TomoBackupSnapshot, targetDay: number, accountEmail: string, timeZone: string) {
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

  const todayFocusSessions = snapshot.focusSessions.filter(
    (s) => timestampToEpochDay(s.startTimeMillis, timeZone) === targetDay
  );
  const todayFocusMinutes = todayFocusSessions.reduce((acc, s) => acc + s.durationMinutes, 0);

  return {
    date: dateStr,
    timezone: timeZone,
    storageMode: "supabase-remote-oauth",
    account: accountEmail,
    doneCount,
    skippedCount,
    dueCount: items.length,
    todayFocusMinutes,
    todayFocusSessionCount: todayFocusSessions.length,
    habits: items
  };
}

function okTool(data: Record<string, unknown>) {
  return {
    content: [{ type: "text", text: JSON.stringify(data, null, 2) }],
    structuredContent: data
  };
}

function errTool(error: unknown) {
  const message = error instanceof Error ? error.message : String(error);
  return {
    isError: true,
    content: [{ type: "text", text: `Error: ${message}` }]
  };
}

async function executeTool(
  name: string,
  args: Record<string, unknown>,
  store: UserTomoStore,
  signal?: AbortSignal
): Promise<Record<string, unknown>> {
  try {
    switch (name) {
      case "tomo_get_today": {
        const snapshot = await store.load(signal);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const day = dateToEpochDay(optionalString(args.date, "date"), tz);
        return okTool(buildTodaySummary(snapshot, day, store.email, tz));
      }

      case "tomo_list_habits": {
        const includeArchived = Boolean(args.include_archived ?? false);
        const limit = typeof args.limit === "number" ? Math.min(100, Math.max(1, Math.trunc(args.limit))) : 50;
        const offset = typeof args.offset === "number" ? Math.max(0, Math.trunc(args.offset)) : 0;
        const snapshot = await store.load(signal);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const today = todayEpochDay(tz);
        const filtered = snapshot.habits
          .filter((h) => includeArchived || !h.isArchived)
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
        return okTool({
          total: filtered.length,
          offset,
          limit,
          nextOffset: offset + page.length < filtered.length ? offset + page.length : null,
          habits: page
        });
      }

      case "tomo_create_habit": {
        const rawName = optionalString(args.name, "name", 80)?.trim();
        if (!rawName) throw new Error('"name" is required and cannot be empty.');
        const logType = (args.log_type ?? "CHECK") as HabitLogType;
        if (!["CHECK", "COUNTER", "MANUAL_NOTE"].includes(logType)) {
          throw new Error('"log_type" must be CHECK, COUNTER, or MANUAL_NOTE.');
        }
        const scheduleType = (args.schedule_type ?? "DAILY") as ScheduleType;
        if (!["DAILY", "SPECIFIC_DAYS", "TIMES_PER_WEEK", "EVERY_N_DAYS"].includes(scheduleType)) {
          throw new Error('"schedule_type" must be DAILY, SPECIFIC_DAYS, TIMES_PER_WEEK, or EVERY_N_DAYS.');
        }
        const targetValue = typeof args.target_value === "number" && args.target_value > 0 ? args.target_value : 1;
        const unit = optionalString(args.unit, "unit", 24)?.trim() ?? "";
        const question = optionalString(args.question, "question", 140)?.trim() ?? "";
        const personalCue = optionalString(args.personal_cue, "personal_cue", 120)?.trim() ?? "";
        const iconKey = optionalString(args.icon_key, "icon_key", 40)?.trim() || "check_circle";
        const reminderTime = optionalString(args.reminder_time, "reminder_time");
        const daysOfWeek = Array.isArray(args.days_of_week) ? args.days_of_week.map(String) : undefined;
        const timesPerWeek = typeof args.times_per_week === "number" ? Math.min(7, Math.max(1, Math.trunc(args.times_per_week))) : 3;
        const intervalDays = typeof args.interval_days === "number" ? Math.min(30, Math.max(2, Math.trunc(args.interval_days))) : 2;

        const snapshot = await store.load(signal);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const id = nextId(snapshot.habits);
        const mask = parseDaysOfWeekMask(daysOfWeek);
        const habit: BackupHabit = {
          id,
          name: rawName,
          iconKey,
          logType,
          targetValue: logType === "CHECK" ? 1 : targetValue,
          unit: logType === "CHECK" ? "" : unit,
          scheduleType,
          daysOfWeekMask: mask,
          timesPerWeek,
          intervalDays,
          question,
          personalCue,
          smartGapDelayEnabled: true,
          syncToHabitsCalendar: false,
          createdDateEpochDay: todayEpochDay(tz),
          sortOrder: snapshot.habits.length,
          isArchived: false
        };
        snapshot.habits.push(habit);

        if (reminderTime) {
          const { hour, minute } = parseHHMM(reminderTime);
          snapshot.reminders.push({
            id: nextId(snapshot.reminders),
            habitId: id,
            hour,
            minute,
            daysOfWeekMask: mask,
            isEnabled: true
          });
        }

        await store.save(snapshot, signal);
        return okTool({ created: true, habit, reminderTime: reminderTime ?? null });
      }

      case "tomo_update_habit": {
        const habitId = requirePositiveInt(args.habit_id, "habit_id");
        const snapshot = await store.load(signal);
        const habit = snapshot.habits.find((h) => h.id === habitId);
        if (!habit) {
          throw new Error(`Habit id=${habitId} not found. Call tomo_list_habits to see valid IDs.`);
        }
        const newName = optionalString(args.name, "name", 80);
        if (newName !== undefined) {
          if (!newName.trim()) throw new Error('"name" cannot be empty.');
          habit.name = newName.trim();
        }
        const newQuestion = optionalString(args.question, "question", 140);
        if (newQuestion !== undefined) habit.question = newQuestion.trim();
        if (args.target_value !== undefined) {
          if (typeof args.target_value !== "number" || args.target_value <= 0) {
            throw new Error('"target_value" must be a positive number.');
          }
          habit.targetValue = args.target_value;
        }
        const newUnit = optionalString(args.unit, "unit", 24);
        if (newUnit !== undefined) habit.unit = newUnit.trim();
        if (typeof args.is_archived === "boolean") habit.isArchived = args.is_archived;

        if (args.reminder_time !== undefined) {
          snapshot.reminders = snapshot.reminders.filter((r) => r.habitId !== habit.id);
          if (args.reminder_time !== null && typeof args.reminder_time === "string" && args.reminder_time.trim().length > 0) {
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

        await store.save(snapshot, signal);
        return okTool({ updated: true, habit });
      }

      case "tomo_delete_habit": {
        const habitId = requirePositiveInt(args.habit_id, "habit_id");
        const snapshot = await store.load(signal);
        const target = snapshot.habits.find((h) => h.id === habitId);
        if (!target) throw new Error(`Habit id=${habitId} not found.`);
        snapshot.habits = snapshot.habits.filter((h) => h.id !== habitId);
        snapshot.entries = snapshot.entries.filter((e) => e.habitId !== habitId);
        snapshot.reminders = snapshot.reminders.filter((r) => r.habitId !== habitId);
        await store.save(snapshot, signal);
        return okTool({ deleted: true, habitId, deletedName: target.name });
      }

      case "tomo_log_habit": {
        const habitId = requirePositiveInt(args.habit_id, "habit_id");
        const snapshot = await store.load(signal);
        const habit = snapshot.habits.find((h) => h.id === habitId);
        if (!habit) throw new Error(`Habit id=${habitId} not found. Call tomo_list_habits first.`);

        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const day = dateToEpochDay(optionalString(args.date, "date"), tz);
        const idx = snapshot.entries.findIndex((e) => e.habitId === habit.id && e.epochDay === day);
        const existing = idx >= 0 ? snapshot.entries[idx] : undefined;

        const statusArg = optionalString(args.status, "status") as "DONE" | "SKIPPED" | "PARTIAL" | undefined;
        if (statusArg && !["DONE", "SKIPPED", "PARTIAL"].includes(statusArg)) {
          throw new Error('"status" must be DONE, SKIPPED, or PARTIAL.');
        }

        let nextValue = existing?.value ?? 0;
        if (typeof args.value === "number") nextValue = Math.max(0, args.value);
        else if (typeof args.delta === "number") nextValue = Math.max(0, nextValue + args.delta);
        else if (statusArg !== "SKIPPED") nextValue = Math.max(1, habit.targetValue);

        let nextStatus = statusArg;
        if (!nextStatus) {
          if (habit.logType === "COUNTER") {
            nextStatus = nextValue >= Math.max(1, habit.targetValue) ? "DONE" : "PARTIAL";
          } else {
            nextStatus = "DONE";
          }
        }

        const noteArg = optionalString(args.note, "note", 400);
        const entry: BackupEntry = {
          habitId: habit.id,
          epochDay: day,
          status: nextStatus,
          value: nextValue,
          note: noteArg !== undefined ? noteArg.trim() : (existing?.note ?? ""),
          updatedAtMillis: Date.now()
        };

        if (idx >= 0) snapshot.entries[idx] = entry;
        else snapshot.entries.push(entry);

        await store.save(snapshot, signal);
        const map = entriesMapForHabit(snapshot, habit.id);
        return okTool({
          logged: true,
          habitName: habit.name,
          date: epochDayToDate(day),
          timezone: tz,
          entry,
          strengthPercent: computeEwmaStrengthPercent(habit, map, todayEpochDay(tz))
        });
      }

      case "tomo_unlog_habit": {
        const habitId = requirePositiveInt(args.habit_id, "habit_id");
        const snapshot = await store.load(signal);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const day = dateToEpochDay(optionalString(args.date, "date"), tz);
        const before = snapshot.entries.length;
        snapshot.entries = snapshot.entries.filter((e) => !(e.habitId === habitId && e.epochDay === day));
        const removed = before - snapshot.entries.length;
        if (removed > 0) await store.save(snapshot, signal);
        return okTool({ cleared: removed > 0, habitId, date: epochDayToDate(day) });
      }

      case "tomo_get_habit_stats": {
        const habitId = requirePositiveInt(args.habit_id, "habit_id");
        const snapshot = await store.load(signal);
        const habit = snapshot.habits.find((h) => h.id === habitId);
        if (!habit) throw new Error(`Habit id=${habitId} not found.`);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const today = todayEpochDay(tz);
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

        return okTool({
          habitId: habit.id,
          name: habit.name,
          question: habit.question || undefined,
          timezone: tz,
          strengthPercent,
          currentRhythmDays,
          bestRhythmDays,
          consistency30dPercent: due30 > 0 ? Math.round((done30 / due30) * 100) : 0,
          totalCompleted: [...map.values()].filter((e) => e.status === "DONE").length,
          restDays: [...map.values()].filter((e) => e.status === "SKIPPED").length,
          dayOfWeekPercent,
          recentEntries
        });
      }

      case "tomo_log_focus_session": {
        const durationMinutes = requirePositiveInt(args.duration_minutes, "duration_minutes");
        if (durationMinutes > 360) throw new Error('"duration_minutes" must be between 1 and 360.');
        const mode = (args.mode ?? "POMODORO") as FocusMode;
        if (mode !== "POMODORO" && mode !== "STOPWATCH") {
          throw new Error('"mode" must be POMODORO or STOPWATCH.');
        }
        const autoLogHabit = args.auto_log_habit === undefined ? true : Boolean(args.auto_log_habit);
        const note = optionalString(args.note, "note", 240)?.trim() || `Focus session (${durationMinutes}m)`;

        const snapshot = await store.load(signal);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const linkedId = args.habit_id !== undefined ? requirePositiveInt(args.habit_id, "habit_id") : undefined;
        const linked = linkedId !== undefined ? snapshot.habits.find((h) => h.id === linkedId) : undefined;
        if (linkedId !== undefined && !linked) {
          throw new Error(`Linked habit id=${linkedId} not found.`);
        }

        const endMs = Date.now();
        const startMs = endMs - durationMinutes * 60_000;
        const session: BackupFocusSession = {
          id: nextId(snapshot.focusSessions),
          habitId: linked?.id ?? null,
          habitName: linked?.name ?? "Deep Focus",
          mode,
          startTimeMillis: startMs,
          endTimeMillis: endMs,
          durationMinutes,
          autoLoggedHabit: Boolean(linked && autoLogHabit),
          note
        };
        snapshot.focusSessions.push(session);

        if (linked && autoLogHabit) {
          const day = todayEpochDay(tz);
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

        await store.save(snapshot, signal);
        return okTool({ recorded: true, timezone: tz, session });
      }

      case "tomo_get_focus_stats": {
        const days = typeof args.days === "number" ? Math.min(30, Math.max(1, Math.trunc(args.days))) : 7;
        const snapshot = await store.load(signal);
        const tz = resolveEffectiveTimeZone(optionalString(args.timezone, "timezone", 64), snapshot.timezone);
        const today = todayEpochDay(tz);
        const sessions = snapshot.focusSessions;

        const dayMinutes = new Map<number, number>();
        const bucketMinutes = new Map<number, number>();
        const todaySessions: BackupFocusSession[] = [];

        for (const s of sessions) {
          const eDay = timestampToEpochDay(s.startTimeMillis, tz);
          dayMinutes.set(eDay, (dayMinutes.get(eDay) ?? 0) + s.durationMinutes);
          const bucket = Math.floor(timestampHourInTimeZone(s.startTimeMillis, tz) / 2) * 2;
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
            label: `${String(bestStart).padStart(2, "0")}:00 - ${String((bestStart + 2) % 24).padStart(2, "0")}:00 ${tz}`,
            minutes: bestMin,
            sharePercent: Math.round((bestMin / totalAll) * 100)
          };
        }

        return okTool({
          timezone: tz,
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
      }

      default:
        return errTool(`Unknown tool "${name}".`);
    }
  } catch (err) {
    return errTool(err);
  }
}

async function handleSingleRpc(
  msg: JsonRpcRequest,
  store: UserTomoStore,
  signal?: AbortSignal
): Promise<JsonRpcResponse | null> {
  const isNotification = msg.id === undefined;
  const id = msg.id ?? null;

  if (msg.jsonrpc !== "2.0" || typeof msg.method !== "string") {
    return isNotification
      ? null
      : { jsonrpc: "2.0", id, error: { code: -32600, message: "Invalid JSON-RPC 2.0 request." } };
  }

  switch (msg.method) {
    case "initialize": {
      const requested = typeof msg.params?.protocolVersion === "string" ? msg.params.protocolVersion : "";
      const negotiated = (SUPPORTED_PROTOCOLS as readonly string[]).includes(requested)
        ? requested
        : SUPPORTED_PROTOCOLS[0];
      return {
        jsonrpc: "2.0",
        id,
        result: {
          protocolVersion: negotiated,
          capabilities: {
            tools: { listChanged: false },
            resources: { subscribe: false, listChanged: false }
          },
          serverInfo: {
            name: "tomo-mcp-server",
            version: "1.2.0"
          }
        }
      };
    }

    case "notifications/initialized":
    case "notifications/cancelled":
      return null;

    case "ping":
      return isNotification ? null : { jsonrpc: "2.0", id, result: {} };

    case "tools/list":
      return {
        jsonrpc: "2.0",
        id,
        result: { tools: TOMO_TOOLS }
      };

    case "tools/call": {
      const name = typeof msg.params?.name === "string" ? msg.params.name : "";
      const toolArgs =
        msg.params?.arguments && typeof msg.params.arguments === "object"
          ? (msg.params.arguments as Record<string, unknown>)
          : {};
      if (!name) {
        return { jsonrpc: "2.0", id, error: { code: -32602, message: 'Missing tool "name".' } };
      }
      const result = await executeTool(name, toolArgs, store, signal);
      return { jsonrpc: "2.0", id, result };
    }

    case "resources/list":
      return {
        jsonrpc: "2.0",
        id,
        result: {
          resources: [
            {
              uri: "tomo://today/summary",
              name: "tomo_today_summary",
              title: "Tomo Today Summary",
              description: "Live JSON snapshot of today's habits, completion states, EWMA strength, and focus total.",
              mimeType: "application/json"
            }
          ]
        }
      };

    case "resources/read": {
      const uri = typeof msg.params?.uri === "string" ? msg.params.uri : "";
      if (uri !== "tomo://today/summary") {
        return { jsonrpc: "2.0", id, error: { code: -32002, message: `Unknown resource URI "${uri}".` } };
      }
      const snapshot = await store.load(signal);
      const tz = normalizeTimeZone(snapshot.timezone);
      const summary = buildTodaySummary(snapshot, todayEpochDay(tz), store.email, tz);
      return {
        jsonrpc: "2.0",
        id,
        result: {
          contents: [
            {
              uri,
              mimeType: "application/json",
              text: JSON.stringify(summary, null, 2)
            }
          ]
        }
      };
    }

    case "prompts/list":
      return { jsonrpc: "2.0", id, result: { prompts: [] } };

    default:
      return isNotification
        ? null
        : { jsonrpc: "2.0", id, error: { code: -32601, message: `Method not found: ${msg.method}` } };
  }
}

export async function handleMcpPost(
  request: Request,
  store: UserTomoStore,
  corsHeaders: Record<string, string>
): Promise<Response> {
  let payload: unknown;
  try {
    payload = await request.json();
  } catch {
    return Response.json(
      { jsonrpc: "2.0", id: null, error: { code: -32700, message: "Parse error: invalid JSON body." } },
      { status: 400, headers: corsHeaders }
    );
  }

  if (Array.isArray(payload)) {
    if (payload.length === 0) {
      return Response.json(
        { jsonrpc: "2.0", id: null, error: { code: -32600, message: "Invalid Request: empty batch." } },
        { status: 400, headers: corsHeaders }
      );
    }
    if (payload.length > MAX_JSON_RPC_BATCH_SIZE) {
      return Response.json(
        {
          jsonrpc: "2.0",
          id: null,
          error: {
            code: -32600,
            message: `Invalid Request: batch size ${payload.length} exceeds maximum of ${MAX_JSON_RPC_BATCH_SIZE}.`
          }
        },
        { status: 400, headers: corsHeaders }
      );
    }

    // Run batch calls sequentially so mutations on the same snapshot never race or overwrite each other.
    const responses: JsonRpcResponse[] = [];
    for (const item of payload) {
      const res = await handleSingleRpc((item ?? {}) as JsonRpcRequest, store, request.signal);
      if (res !== null) responses.push(res);
    }
    if (responses.length === 0) {
      return new Response(null, { status: 202, headers: corsHeaders });
    }
    return Response.json(responses, {
      status: 200,
      headers: { ...corsHeaders, "MCP-Protocol-Version": SUPPORTED_PROTOCOLS[0] }
    });
  }

  const single = await handleSingleRpc((payload ?? {}) as JsonRpcRequest, store, request.signal);
  if (single === null) {
    return new Response(null, { status: 202, headers: corsHeaders });
  }
  return Response.json(single, {
    status: 200,
    headers: { ...corsHeaders, "MCP-Protocol-Version": SUPPORTED_PROTOCOLS[0] }
  });
}
