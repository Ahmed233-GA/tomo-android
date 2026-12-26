export type HabitLogType = "CHECK" | "COUNTER" | "MANUAL_NOTE";
export type ScheduleType = "DAILY" | "SPECIFIC_DAYS" | "TIMES_PER_WEEK" | "EVERY_N_DAYS";
export type EntryStatus = "DONE" | "PARTIAL" | "SKIPPED" | "MISSED";
export type FocusMode = "POMODORO" | "STOPWATCH";

export interface BackupHabit {
  id: number;
  name: string;
  iconKey: string;
  logType: HabitLogType;
  targetValue: number;
  unit: string;
  scheduleType: ScheduleType;
  daysOfWeekMask: number;
  timesPerWeek: number;
  intervalDays: number;
  question: string;
  personalCue: string;
  smartGapDelayEnabled: boolean;
  syncToHabitsCalendar: boolean;
  createdDateEpochDay: number;
  sortOrder: number;
  isArchived: boolean;
}

export interface BackupEntry {
  habitId: number;
  epochDay: number;
  status: EntryStatus;
  value: number;
  note: string;
  updatedAtMillis: number;
}

export interface BackupReminder {
  id: number;
  habitId: number;
  hour: number;
  minute: number;
  daysOfWeekMask: number;
  isEnabled: boolean;
}

export interface BackupFocusSession {
  id: number;
  habitId: number | null;
  habitName: string;
  mode: FocusMode;
  startTimeMillis: number;
  endTimeMillis: number;
  durationMinutes: number;
  autoLoggedHabit: boolean;
  note: string;
}

export interface TomoBackupSnapshot {
  schemaVersion: number;
  exportedAtMillis: number;
  timezone?: string;
  habits: BackupHabit[];
  entries: BackupEntry[];
  reminders: BackupReminder[];
  focusSessions: BackupFocusSession[];
}

export interface OAuthKvNamespace {
  get(key: string): Promise<string | null>;
  put(key: string, value: string, options?: { expirationTtl?: number }): Promise<void>;
  delete(key: string): Promise<void>;
}

export interface WorkerEnv {
  TOMO_SUPABASE_URL: string;
  TOMO_SUPABASE_ANON_KEY: string;
  TOMO_OAUTH_SECRET: string;
  TOMO_OAUTH_KV?: OAuthKvNamespace;
}

export function isValidTimeZone(tz?: string): boolean {
  if (!tz || typeof tz !== "string") return false;
  const trimmed = tz.trim();
  if (!trimmed || trimmed.length > 64) return false;
  try {
    new Intl.DateTimeFormat("en-US", { timeZone: trimmed });
    return true;
  } catch {
    return false;
  }
}

export function normalizeTimeZone(tz?: string): string {
  if (tz && isValidTimeZone(tz)) return tz.trim();
  return "UTC";
}

export function resolveEffectiveTimeZone(argTz?: string, snapshotTz?: string): string {
  if (argTz !== undefined) {
    if (!isValidTimeZone(argTz)) {
      throw new Error(`Invalid IANA timezone "${argTz}". Use e.g. "UTC", "Africa/Cairo", or "America/New_York".`);
    }
    return argTz.trim();
  }
  return normalizeTimeZone(snapshotTz);
}

export function emptySnapshot(): TomoBackupSnapshot {
  return {
    schemaVersion: 2,
    exportedAtMillis: Date.now(),
    habits: [],
    entries: [],
    reminders: [],
    focusSessions: []
  };
}

export function normalizeSnapshot(raw: unknown): TomoBackupSnapshot {
  const obj = (raw && typeof raw === "object" ? raw : {}) as Record<string, unknown>;
  const tz = typeof obj.timezone === "string" && isValidTimeZone(obj.timezone) ? obj.timezone.trim() : undefined;

  const habits = Array.isArray(obj.habits)
    ? obj.habits.map((h) => {
        const x = (h && typeof h === "object" ? h : {}) as Record<string, unknown>;
        return {
          id: Number(x.id ?? 0),
          name: String(x.name ?? ""),
          iconKey: String(x.iconKey ?? "check_circle"),
          logType: (["CHECK", "COUNTER", "MANUAL_NOTE"].includes(String(x.logType))
            ? String(x.logType)
            : "CHECK") as HabitLogType,
          targetValue: Number(x.targetValue ?? 1),
          unit: String(x.unit ?? ""),
          scheduleType: (["DAILY", "SPECIFIC_DAYS", "TIMES_PER_WEEK", "EVERY_N_DAYS"].includes(
            String(x.scheduleType)
          )
            ? String(x.scheduleType)
            : "DAILY") as ScheduleType,
          daysOfWeekMask: Number(x.daysOfWeekMask ?? 127),
          timesPerWeek: Number(x.timesPerWeek ?? 3),
          intervalDays: Number(x.intervalDays ?? 2),
          question: String(x.question ?? ""),
          personalCue: String(x.personalCue ?? ""),
          smartGapDelayEnabled: Boolean(x.smartGapDelayEnabled ?? true),
          syncToHabitsCalendar: Boolean(x.syncToHabitsCalendar ?? false),
          createdDateEpochDay: Number(x.createdDateEpochDay ?? todayEpochDay(tz)),
          sortOrder: Number(x.sortOrder ?? 0),
          isArchived: Boolean(x.isArchived ?? false)
        };
      })
    : [];

  const entries = Array.isArray(obj.entries)
    ? obj.entries.map((e) => {
        const x = (e && typeof e === "object" ? e : {}) as Record<string, unknown>;
        return {
          habitId: Number(x.habitId ?? 0),
          epochDay: Number(x.epochDay ?? 0),
          status: (["DONE", "PARTIAL", "SKIPPED", "MISSED"].includes(String(x.status))
            ? String(x.status)
            : "MISSED") as EntryStatus,
          value: Number(x.value ?? 0),
          note: String(x.note ?? ""),
          updatedAtMillis: Number(x.updatedAtMillis ?? 0)
        };
      })
    : [];

  const reminders = Array.isArray(obj.reminders)
    ? obj.reminders.map((r) => {
        const x = (r && typeof r === "object" ? r : {}) as Record<string, unknown>;
        return {
          id: Number(x.id ?? 0),
          habitId: Number(x.habitId ?? 0),
          hour: Number(x.hour ?? 8),
          minute: Number(x.minute ?? 0),
          daysOfWeekMask: Number(x.daysOfWeekMask ?? 127),
          isEnabled: Boolean(x.isEnabled ?? true)
        };
      })
    : [];

  const focusSessions = Array.isArray(obj.focusSessions)
    ? obj.focusSessions.map((f) => {
        const x = (f && typeof f === "object" ? f : {}) as Record<string, unknown>;
        return {
          id: Number(x.id ?? 0),
          habitId: x.habitId === null || x.habitId === undefined ? null : Number(x.habitId),
          habitName: String(x.habitName ?? "Deep Focus"),
          mode: (String(x.mode) === "STOPWATCH" ? "STOPWATCH" : "POMODORO") as FocusMode,
          startTimeMillis: Number(x.startTimeMillis ?? 0),
          endTimeMillis: Number(x.endTimeMillis ?? 0),
          durationMinutes: Number(x.durationMinutes ?? 0),
          autoLoggedHabit: Boolean(x.autoLoggedHabit ?? false),
          note: String(x.note ?? "")
        };
      })
    : [];

  return {
    schemaVersion: Number(obj.schemaVersion ?? 2),
    exportedAtMillis: Number(obj.exportedAtMillis ?? Date.now()),
    ...(tz ? { timezone: tz } : {}),
    habits,
    entries,
    reminders,
    focusSessions
  };
}

export function dateToEpochDay(dateStr?: string, timeZone?: string): number {
  if (!dateStr) return todayEpochDay(timeZone);
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dateStr.trim());
  if (!m) {
    throw new Error(`Invalid date "${dateStr}". Use YYYY-MM-DD (e.g. 2026-12-18).`);
  }
  const utc = Date.UTC(Number(m[1]), Number(m[2]) - 1, Number(m[3]));
  return Math.floor(utc / 86_400_000);
}

export function timestampToEpochDay(epochMs: number, timeZone?: string): number {
  const tz = normalizeTimeZone(timeZone);
  const date = new Date(epochMs);
  if (tz === "UTC") {
    return Math.floor(Date.UTC(date.getUTCFullYear(), date.getUTCMonth(), date.getUTCDate()) / 86_400_000);
  }
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: tz,
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(date);
  const year = Number(parts.find((p) => p.type === "year")?.value ?? date.getUTCFullYear());
  const month = Number(parts.find((p) => p.type === "month")?.value ?? date.getUTCMonth() + 1);
  const day = Number(parts.find((p) => p.type === "day")?.value ?? date.getUTCDate());
  return Math.floor(Date.UTC(year, month - 1, day) / 86_400_000);
}

export function timestampHourInTimeZone(epochMs: number, timeZone?: string): number {
  const tz = normalizeTimeZone(timeZone);
  const date = new Date(epochMs);
  if (tz === "UTC") return date.getUTCHours();
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone: tz,
    hour: "2-digit",
    hourCycle: "h23"
  }).formatToParts(date);
  const hour = Number(parts.find((p) => p.type === "hour")?.value ?? date.getUTCHours());
  return hour % 24;
}

export function todayEpochDay(timeZone?: string, nowMs: number = Date.now()): number {
  return timestampToEpochDay(nowMs, timeZone);
}

export function epochDayToDate(epochDay: number): string {
  const d = new Date(epochDay * 86_400_000);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

export function dayOfWeekMon0(epochDay: number): number {
  const jsDay = new Date(epochDay * 86_400_000).getUTCDay();
  return (jsDay + 6) % 7;
}

export function isHabitDueOn(habit: BackupHabit, epochDay: number): boolean {
  if (habit.isArchived) return false;
  switch (habit.scheduleType) {
    case "DAILY":
    case "TIMES_PER_WEEK":
      return true;
    case "SPECIFIC_DAYS": {
      const bit = 1 << dayOfWeekMon0(epochDay);
      return (habit.daysOfWeekMask & bit) !== 0;
    }
    case "EVERY_N_DAYS": {
      const step = Math.max(2, habit.intervalDays);
      const diff = epochDay - habit.createdDateEpochDay;
      return diff >= 0 && diff % step === 0;
    }
  }
}

export function dailyTargetFrequency(habit: BackupHabit): number {
  switch (habit.scheduleType) {
    case "DAILY":
      return 1.0;
    case "SPECIFIC_DAYS": {
      let count = 0;
      for (let i = 0; i < 7; i++) if ((habit.daysOfWeekMask & (1 << i)) !== 0) count++;
      return Math.max(1, count) / 7.0;
    }
    case "TIMES_PER_WEEK":
      return Math.min(7, Math.max(1, habit.timesPerWeek)) / 7.0;
    case "EVERY_N_DAYS":
      return 1.0 / Math.max(2, habit.intervalDays);
  }
}

export function computeEwmaStrengthPercent(
  habit: BackupHabit,
  entriesByDay: Map<number, BackupEntry>,
  asOfDay: number
): number {
  const minEntryDay = entriesByDay.size > 0 ? Math.min(...entriesByDay.keys()) : habit.createdDateEpochDay;
  const startDay = Math.min(habit.createdDateEpochDay, minEntryDay);
  if (asOfDay < startDay) return 0;

  const f = Math.min(1.0, Math.max(1.0 / 30.0, dailyTargetFrequency(habit)));
  const m = Math.pow(0.5, Math.sqrt(f) / 13.0);
  let score = 0.0;

  for (let day = startDay; day <= asOfDay; day++) {
    const entry = entriesByDay.get(day);
    if (entry?.status === "SKIPPED") continue;
    const due = isHabitDueOn(habit, day);
    let x: number | null = null;
    if (day < habit.createdDateEpochDay && !entry) {
      x = null;
    } else if (habit.logType === "CHECK") {
      if (entry?.status === "DONE") x = 1.0;
      else if (due) x = 0.0;
    } else {
      const target = Math.max(1.0, habit.targetValue);
      if (entry?.status === "DONE") x = 1.0;
      else if (entry && entry.value > 0) x = Math.min(1.0, entry.value / target);
      else if (entry && entry.note.trim().length > 0) x = 1.0;
      else if (due) x = 0.0;
    }
    if (x !== null) {
      score = score * m + x * (1.0 - m);
    }
  }
  return Math.max(0, Math.min(100, Math.round(score * 100)));
}

export function computeRhythmDays(
  habit: BackupHabit,
  entriesByDay: Map<number, BackupEntry>,
  asOfDay: number
): { currentRhythmDays: number; bestRhythmDays: number } {
  const startDay = Math.min(
    habit.createdDateEpochDay,
    entriesByDay.size > 0 ? Math.min(...entriesByDay.keys()) : habit.createdDateEpochDay
  );
  let best = 0;
  let running = 0;
  for (let day = startDay; day <= asOfDay; day++) {
    const e = entriesByDay.get(day);
    if (e?.status === "SKIPPED") continue;
    if (e?.status === "DONE") {
      running++;
      if (running > best) best = running;
    } else if (isHabitDueOn(habit, day) && day < asOfDay) {
      running = 0;
    }
  }
  return { currentRhythmDays: running, bestRhythmDays: best };
}

export function parseDaysOfWeekMask(days?: string[]): number {
  if (!days || days.length === 0) return 127;
  const map: Record<string, number> = {
    mon: 1 << 0,
    tue: 1 << 1,
    wed: 1 << 2,
    thu: 1 << 3,
    fri: 1 << 4,
    sat: 1 << 5,
    sun: 1 << 6
  };
  let mask = 0;
  for (const d of days) {
    const key = d.trim().toLowerCase().slice(0, 3);
    if (map[key]) mask |= map[key];
  }
  return mask === 0 ? 127 : mask;
}
