package com.yapealert.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.yapealert.app.engine.DefaultConfig
import com.yapealert.app.model.CapturedPayment
import com.yapealert.app.model.MatchTarget
import com.yapealert.app.model.MonitoredApp
import com.yapealert.app.model.RawNotificationEntry
import com.yapealert.app.model.RegexRule

class YapeDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE captured_payments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                package_name TEXT NOT NULL,
                app_label TEXT NOT NULL,
                sender_name TEXT NOT NULL,
                amount REAL NOT NULL,
                amount_raw TEXT NOT NULL,
                matched_rule_name TEXT NOT NULL,
                raw_title TEXT NOT NULL,
                raw_text TEXT NOT NULL,
                is_simulated INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_payments_timestamp ON captured_payments(timestamp DESC)")

        db.execSQL(
            """
            CREATE TABLE regex_rules (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                pattern TEXT NOT NULL,
                target_field TEXT NOT NULL,
                package_filter TEXT NOT NULL,
                enabled INTEGER NOT NULL,
                priority INTEGER NOT NULL,
                is_default INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE monitored_apps (
                package_name TEXT PRIMARY KEY,
                label TEXT NOT NULL,
                enabled INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE raw_notifications (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                package_name TEXT NOT NULL,
                app_label TEXT NOT NULL,
                title TEXT NOT NULL,
                text TEXT NOT NULL,
                matched INTEGER NOT NULL,
                matched_summary TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_raw_timestamp ON raw_notifications(timestamp DESC)")

        seedDefaults(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial version 1
    }

    private fun seedDefaults(db: SQLiteDatabase) {
        DefaultConfig.defaultRegexRules().forEach { rule ->
            db.insertWithOnConflict("regex_rules", null, rule.toContentValues(), SQLiteDatabase.CONFLICT_IGNORE)
        }
        DefaultConfig.defaultMonitoredApps().forEach { app ->
            db.insertWithOnConflict("monitored_apps", null, app.toContentValues(), SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun getAllPayments(limit: Int = 500): List<CapturedPayment> {
        val list = mutableListOf<CapturedPayment>()
        readableDatabase.query(
            "captured_payments",
            null,
            null,
            null,
            null,
            null,
            "timestamp DESC, id DESC",
            limit.toString()
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    CapturedPayment(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
                        packageName = c.getString(c.getColumnIndexOrThrow("package_name")),
                        appLabel = c.getString(c.getColumnIndexOrThrow("app_label")),
                        senderName = c.getString(c.getColumnIndexOrThrow("sender_name")),
                        amount = c.getDouble(c.getColumnIndexOrThrow("amount")),
                        amountRaw = c.getString(c.getColumnIndexOrThrow("amount_raw")),
                        matchedRuleName = c.getString(c.getColumnIndexOrThrow("matched_rule_name")),
                        rawTitle = c.getString(c.getColumnIndexOrThrow("raw_title")),
                        rawText = c.getString(c.getColumnIndexOrThrow("raw_text")),
                        isSimulated = c.getInt(c.getColumnIndexOrThrow("is_simulated")) == 1
                    )
                )
            }
        }
        return list
    }

    fun insertPayment(payment: CapturedPayment): Long {
        val cv = ContentValues().apply {
            put("timestamp", payment.timestamp)
            put("package_name", payment.packageName)
            put("app_label", payment.appLabel)
            put("sender_name", payment.senderName)
            put("amount", payment.amount)
            put("amount_raw", payment.amountRaw)
            put("matched_rule_name", payment.matchedRuleName)
            put("raw_title", payment.rawTitle)
            put("raw_text", payment.rawText)
            put("is_simulated", if (payment.isSimulated) 1 else 0)
        }
        return writableDatabase.insert("captured_payments", null, cv)
    }

    fun deletePayment(id: Long) {
        writableDatabase.delete("captured_payments", "id = ?", arrayOf(id.toString()))
    }

    fun clearPayments() {
        writableDatabase.delete("captured_payments", null, null)
    }

    fun getAllRegexRules(): List<RegexRule> {
        val list = mutableListOf<RegexRule>()
        readableDatabase.query(
            "regex_rules",
            null,
            null,
            null,
            null,
            null,
            "priority ASC, name ASC"
        ).use { c ->
            while (c.moveToNext()) {
                val targetName = c.getString(c.getColumnIndexOrThrow("target_field"))
                val target = runCatching { MatchTarget.valueOf(targetName) }
                    .getOrDefault(MatchTarget.BODY_THEN_COMBINED)
                list.add(
                    RegexRule(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        pattern = c.getString(c.getColumnIndexOrThrow("pattern")),
                        targetField = target,
                        packageFilter = c.getString(c.getColumnIndexOrThrow("package_filter")),
                        enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) == 1,
                        priority = c.getInt(c.getColumnIndexOrThrow("priority")),
                        isDefault = c.getInt(c.getColumnIndexOrThrow("is_default")) == 1
                    )
                )
            }
        }
        return list
    }

    fun upsertRegexRule(rule: RegexRule) {
        writableDatabase.insertWithOnConflict(
            "regex_rules",
            null,
            rule.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteRegexRule(id: String) {
        writableDatabase.delete("regex_rules", "id = ?", arrayOf(id))
    }

    fun replaceAllRegexRules(rules: List<RegexRule>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("regex_rules", null, null)
            rules.forEachIndexed { idx, rule ->
                db.insert(
                    "regex_rules",
                    null,
                    rule.copy(priority = idx + 1).toContentValues()
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getAllMonitoredApps(): List<MonitoredApp> {
        val list = mutableListOf<MonitoredApp>()
        readableDatabase.query(
            "monitored_apps",
            null,
            null,
            null,
            null,
            null,
            "enabled DESC, label COLLATE NOCASE ASC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    MonitoredApp(
                        packageName = c.getString(c.getColumnIndexOrThrow("package_name")),
                        label = c.getString(c.getColumnIndexOrThrow("label")),
                        enabled = c.getInt(c.getColumnIndexOrThrow("enabled")) == 1
                    )
                )
            }
        }
        return list
    }

    fun upsertMonitoredApp(app: MonitoredApp) {
        writableDatabase.insertWithOnConflict(
            "monitored_apps",
            null,
            app.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteMonitoredApp(packageName: String) {
        writableDatabase.delete("monitored_apps", "package_name = ?", arrayOf(packageName))
    }

    fun applyRemoteConfigAtomic(
        apps: List<MonitoredApp>,
        rules: List<RegexRule>,
        replaceExisting: Boolean
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (replaceExisting) {
                if (apps.isNotEmpty()) {
                    db.delete("monitored_apps", null, null)
                }
                if (rules.isNotEmpty()) {
                    db.delete("regex_rules", null, null)
                }
            }
            apps.forEach { app ->
                db.insertWithOnConflict(
                    "monitored_apps",
                    null,
                    app.toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            rules.forEachIndexed { idx, rule ->
                db.insertWithOnConflict(
                    "regex_rules",
                    null,
                    rule.copy(priority = if (replaceExisting) idx + 1 else rule.priority).toContentValues(),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getRecentRawNotifications(limit: Int = 30): List<RawNotificationEntry> {
        val list = mutableListOf<RawNotificationEntry>()
        readableDatabase.query(
            "raw_notifications",
            null,
            null,
            null,
            null,
            null,
            "timestamp DESC, id DESC",
            limit.toString()
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    RawNotificationEntry(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        timestamp = c.getLong(c.getColumnIndexOrThrow("timestamp")),
                        packageName = c.getString(c.getColumnIndexOrThrow("package_name")),
                        appLabel = c.getString(c.getColumnIndexOrThrow("app_label")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        text = c.getString(c.getColumnIndexOrThrow("text")),
                        matched = c.getInt(c.getColumnIndexOrThrow("matched")) == 1,
                        matchedSummary = c.getString(c.getColumnIndexOrThrow("matched_summary"))
                    )
                )
            }
        }
        return list
    }

    fun insertRawNotification(entry: RawNotificationEntry) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("timestamp", entry.timestamp)
            put("package_name", entry.packageName)
            put("app_label", entry.appLabel)
            put("title", entry.title)
            put("text", entry.text)
            put("matched", if (entry.matched) 1 else 0)
            put("matched_summary", entry.matchedSummary)
        }
        db.insert("raw_notifications", null, cv)
        // Keep table small (last 30 entries)
        db.execSQL(
            """
            DELETE FROM raw_notifications
            WHERE id NOT IN (
                SELECT id FROM raw_notifications ORDER BY timestamp DESC, id DESC LIMIT 30
            )
            """.trimIndent()
        )
    }

    fun clearRawNotifications() {
        writableDatabase.delete("raw_notifications", null, null)
    }

    private fun RegexRule.toContentValues() = ContentValues().apply {
        put("id", id)
        put("name", name)
        put("pattern", pattern)
        put("target_field", targetField.name)
        put("package_filter", packageFilter)
        put("enabled", if (enabled) 1 else 0)
        put("priority", priority)
        put("is_default", if (isDefault) 1 else 0)
    }

    private fun MonitoredApp.toContentValues() = ContentValues().apply {
        put("package_name", packageName)
        put("label", label)
        put("enabled", if (enabled) 1 else 0)
    }

    companion object {
        private const val DB_NAME = "yape_alert.db"
        private const val DB_VERSION = 1
    }
}
