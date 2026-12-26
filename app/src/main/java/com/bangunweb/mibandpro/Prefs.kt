package com.bangunweb.mibandpro

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("mibandpro", Context.MODE_PRIVATE)

    fun stepGoal(ctx: Context): Int = sp(ctx).getInt("step_goal", 8000)
    fun setStepGoal(ctx: Context, v: Int) = sp(ctx).edit().putInt("step_goal", v).apply()

    fun waterGoal(ctx: Context): Int = sp(ctx).getInt("water_goal", 8)
    fun setWaterGoal(ctx: Context, v: Int) = sp(ctx).edit().putInt("water_goal", v).apply()

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun waterCount(ctx: Context): Int {
        val s = sp(ctx)
        return if (s.getString("water_date", "") == today()) s.getInt("water_count", 0) else 0
    }

    fun addWater(ctx: Context, delta: Int) {
        val s = sp(ctx)
        val cur = waterCount(ctx) + delta
        s.edit().putInt("water_count", maxOf(0, cur)).putString("water_date", today()).apply()
    }

    fun reminderEnabled(ctx: Context): Boolean = sp(ctx).getBoolean("reminder_on", false)
    fun reminderHour(ctx: Context): Int = sp(ctx).getInt("reminder_hour", 9)
    fun reminderMinute(ctx: Context): Int = sp(ctx).getInt("reminder_min", 0)
    fun setReminder(ctx: Context, enabled: Boolean, hour: Int, minute: Int) {
        sp(ctx).edit().putBoolean("reminder_on", enabled)
            .putInt("reminder_hour", hour).putInt("reminder_min", minute).apply()
    }

    fun heightCm(ctx: Context): Float = sp(ctx).getFloat("height_cm", 170f)
    fun weightKg(ctx: Context): Float = sp(ctx).getFloat("weight_kg", 65f)
    fun setBody(ctx: Context, height: Float, weight: Float) {
        sp(ctx).edit().putFloat("height_cm", height).putFloat("weight_kg", weight).apply()
    }

    fun works(ctx: Context): String = sp(ctx).getString("local_works", "[]") ?: "[]"
    fun setWorks(ctx: Context, json: String) = sp(ctx).edit().putString("local_works", json).apply()

    fun lastRoute(ctx: Context): String = sp(ctx).getString("last_route", "") ?: ""
    fun setLastRoute(ctx: Context, v: String) = sp(ctx).edit().putString("last_route", v).apply()

    fun lastSleepNote(ctx: Context): String = sp(ctx).getString("sleep_note", "") ?: ""
    fun setSleepNote(ctx: Context, v: String) = sp(ctx).edit().putString("sleep_note", v).apply()
}
