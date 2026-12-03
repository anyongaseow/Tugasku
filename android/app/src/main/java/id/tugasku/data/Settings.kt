package id.tugasku.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.tugasku.core.Ids
import id.tugasku.domain.followup.FollowUpSession
import id.tugasku.domain.followup.SessionTimes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalTime

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    /** Minutes before a timed task's start; -1 means no default reminder. */
    val defaultReminderOffset: Int = 0,
    val alarmStyle: Boolean = true,
    val onboardingDone: Boolean = false,
    val lastBackupAt: Long = 0,
    val autoBackup: Boolean = true,
    val reviewReminders: Boolean = true,
    /** Minutes after midnight for the morning, noon and evening review sessions. */
    val morningMinute: Int = 8 * 60,
    val noonMinute: Int = 12 * 60,
    val eveningMinute: Int = 16 * 60 + 30,
    val userName: String = "",
    val userTitle: String = "",
    val userPhoto: String? = null,
) {
    val sessionTimes: SessionTimes
        get() = SessionTimes(LocalTime.ofSecondOfDay(morningMinute * 60L), LocalTime.ofSecondOfDay(noonMinute * 60L), LocalTime.ofSecondOfDay(eveningMinute * 60L))
}

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val defaultReminder = intPreferencesKey("default_reminder_offset")
        val alarmStyle = booleanPreferencesKey("alarm_style")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val lastBackup = longPreferencesKey("last_backup_at")
        val autoBackup = booleanPreferencesKey("auto_backup")
        val reviewReminders = booleanPreferencesKey("review_reminders")
        val morning = intPreferencesKey("session_morning")
        val noon = intPreferencesKey("session_noon")
        val evening = intPreferencesKey("session_evening")
        val userName = stringPreferencesKey("user_name")
        val userTitle = stringPreferencesKey("user_title")
        val userPhoto = stringPreferencesKey("user_photo")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    private fun Preferences.toSettings() = AppSettings(
        theme = this[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        dynamicColor = this[Keys.dynamicColor] ?: true,
        defaultReminderOffset = this[Keys.defaultReminder] ?: 0,
        alarmStyle = this[Keys.alarmStyle] ?: true,
        onboardingDone = this[Keys.onboardingDone] ?: false,
        lastBackupAt = this[Keys.lastBackup] ?: 0,
        autoBackup = this[Keys.autoBackup] ?: true,
        reviewReminders = this[Keys.reviewReminders] ?: true,
        morningMinute = this[Keys.morning] ?: AppSettings().morningMinute,
        noonMinute = this[Keys.noon] ?: AppSettings().noonMinute,
        eveningMinute = this[Keys.evening] ?: AppSettings().eveningMinute,
        userName = this[Keys.userName] ?: "",
        userTitle = this[Keys.userTitle] ?: "",
        userPhoto = this[Keys.userPhoto],
    )

    suspend fun setTheme(mode: ThemeMode) = context.dataStore.edit { it[Keys.theme] = mode.name }
    suspend fun setDynamicColor(on: Boolean) = context.dataStore.edit { it[Keys.dynamicColor] = on }
    suspend fun setDefaultReminder(offset: Int) = context.dataStore.edit { it[Keys.defaultReminder] = offset }
    suspend fun setAlarmStyle(on: Boolean) = context.dataStore.edit { it[Keys.alarmStyle] = on }
    suspend fun setOnboardingDone() = context.dataStore.edit { it[Keys.onboardingDone] = true }
    suspend fun setLastBackup(at: Long) = context.dataStore.edit { it[Keys.lastBackup] = at }
    suspend fun setAutoBackup(on: Boolean) = context.dataStore.edit { it[Keys.autoBackup] = on }
    suspend fun setProfile(name: String, title: String) = context.dataStore.edit {
        it[Keys.userName] = name.trim()
        it[Keys.userTitle] = title.trim()
    }
    suspend fun setUserPhoto(path: String?) = context.dataStore.edit { if (path == null) it.remove(Keys.userPhoto) else it[Keys.userPhoto] = path }
    suspend fun setReviewReminders(on: Boolean) = context.dataStore.edit { it[Keys.reviewReminders] = on }
    suspend fun setSessionMinute(session: FollowUpSession, minute: Int) = context.dataStore.edit {
        it[when (session) { FollowUpSession.MORNING -> Keys.morning; FollowUpSession.NOON -> Keys.noon; FollowUpSession.EVENING -> Keys.evening }] = minute
    }
}

/** Stable per-install id stamped on every change; plain prefs so it can be read synchronously. */
object DeviceId {
    @Volatile private var cached: String? = null

    fun get(context: Context): String = cached ?: synchronized(this) {
        cached ?: run {
            val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)
            prefs.getString("id", null) ?: Ids.uuid7().also { prefs.edit().putString("id", it).apply() }
        }.also { cached = it }
    }
}
