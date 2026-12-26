package com.tomo.habits.core.cloud

/**
 * GitHub flavor cloud defaults (Option A — Local-First + Opt-In BYO-Supabase).
 * Users enter their own Supabase project URL and publishable key in Settings -> Cloud Sync.
 */
object FlavorCloudDefaults {
    const val defaultSupabaseUrl: String = ""
    const val defaultSupabaseAnonKey: String = ""
    const val isByoOnly: Boolean = false
}
