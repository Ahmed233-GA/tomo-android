package com.tomo.habits.core.cloud

/**
 * Google Play flavor cloud defaults (Option A — Local-First + Opt-In BYO-Supabase).
 * Ships with empty defaults so no shared tenant URL or key is bundled in Play builds.
 */
object FlavorCloudDefaults {
    const val defaultSupabaseUrl: String = ""
    const val defaultSupabaseAnonKey: String = ""
    const val isByoOnly: Boolean = true
}
