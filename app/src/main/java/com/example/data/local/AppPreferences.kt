package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bbfDataStore by preferencesDataStore(name = "bbf_pos_prefs")

data class PosPreferences(
    val darkTheme: Boolean = true,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val counterName: String = "Main Counter",
    val receiptSize: String = "80MM", // 58MM | 80MM | A4
    val receiptLanguage: String = "EN", // EN | HI
    val printerDarkness: Int = 70,
    val logoSize: Int = 48,
    val autoCutter: Boolean = true,
    val cashDrawerPulse: Boolean = false,
    val ownerPinHash: String = "",
    val pinFailCount: Int = 0,
    val pinLockedUntil: Long = 0L,
    val loyaltyEarnPer100: Int = 2,
    val loyaltyPointValueInr: Double = 1.0,
    val upiId: String = "",
    val openingCashToday: Double = 0.0,
    val permissionsPromptShown: Boolean = false
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val LANGUAGE = stringPreferencesKey("language")
        val COUNTER_NAME = stringPreferencesKey("counter_name")
        val RECEIPT_SIZE = stringPreferencesKey("receipt_size")
        val RECEIPT_LANG = stringPreferencesKey("receipt_lang")
        val PRINTER_DARKNESS = intPreferencesKey("printer_darkness")
        val LOGO_SIZE = intPreferencesKey("logo_size")
        val AUTO_CUTTER = booleanPreferencesKey("auto_cutter")
        val CASH_DRAWER = booleanPreferencesKey("cash_drawer")
        val OWNER_PIN_HASH = stringPreferencesKey("owner_pin_hash")
        val PIN_FAIL_COUNT = intPreferencesKey("pin_fail_count")
        val PIN_LOCKED_UNTIL = longPreferencesKey("pin_locked_until")
        val LOYALTY_EARN = intPreferencesKey("loyalty_earn_per_100")
        val LOYALTY_VAL = doublePreferencesKey("loyalty_point_val")
        val UPI_ID = stringPreferencesKey("upi_id")
        val OPENING_CASH = doublePreferencesKey("opening_cash_today")
        val PERMISSIONS_PROMPT_SHOWN = booleanPreferencesKey("permissions_prompt_shown")
    }

    val prefs: Flow<PosPreferences> = context.bbfDataStore.data.map { p ->
        val lang = AppLanguage.entries.firstOrNull { it.name == p[Keys.LANGUAGE] } ?: AppLanguage.ENGLISH
        PosPreferences(
            darkTheme = p[Keys.DARK_THEME] ?: true,
            language = lang,
            counterName = p[Keys.COUNTER_NAME] ?: "Main Counter",
            receiptSize = p[Keys.RECEIPT_SIZE] ?: "80MM",
            receiptLanguage = p[Keys.RECEIPT_LANG] ?: "EN",
            printerDarkness = p[Keys.PRINTER_DARKNESS] ?: 70,
            logoSize = p[Keys.LOGO_SIZE] ?: 48,
            autoCutter = p[Keys.AUTO_CUTTER] ?: true,
            cashDrawerPulse = p[Keys.CASH_DRAWER] ?: false,
            ownerPinHash = p[Keys.OWNER_PIN_HASH] ?: "",
            pinFailCount = p[Keys.PIN_FAIL_COUNT] ?: 0,
            pinLockedUntil = p[Keys.PIN_LOCKED_UNTIL] ?: 0L,
            loyaltyEarnPer100 = p[Keys.LOYALTY_EARN] ?: 2,
            loyaltyPointValueInr = p[Keys.LOYALTY_VAL] ?: 1.0,
            upiId = p[Keys.UPI_ID] ?: "",
            openingCashToday = p[Keys.OPENING_CASH] ?: 0.0,
            permissionsPromptShown = p[Keys.PERMISSIONS_PROMPT_SHOWN] ?: false
        )
    }

    suspend fun updateDarkTheme(enabled: Boolean) {
        context.bbfDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun updateLanguage(lang: AppLanguage) {
        context.bbfDataStore.edit { it[Keys.LANGUAGE] = lang.name }
    }

    suspend fun updateCounterName(name: String) {
        context.bbfDataStore.edit { it[Keys.COUNTER_NAME] = name.trim().ifEmpty { "Main Counter" } }
    }

    suspend fun updatePrinterConfig(
        receiptSize: String,
        receiptLanguage: String,
        darkness: Int,
        logoSize: Int,
        autoCutter: Boolean,
        cashDrawer: Boolean
    ) {
        context.bbfDataStore.edit {
            it[Keys.RECEIPT_SIZE] = receiptSize
            it[Keys.RECEIPT_LANG] = receiptLanguage
            it[Keys.PRINTER_DARKNESS] = darkness.coerceIn(20, 100)
            it[Keys.LOGO_SIZE] = logoSize.coerceIn(24, 96)
            it[Keys.AUTO_CUTTER] = autoCutter
            it[Keys.CASH_DRAWER] = cashDrawer
        }
    }

    suspend fun setOwnerPinHash(hash: String) {
        context.bbfDataStore.edit {
            it[Keys.OWNER_PIN_HASH] = hash
            it[Keys.PIN_FAIL_COUNT] = 0
            it[Keys.PIN_LOCKED_UNTIL] = 0L
        }
    }

    suspend fun recordPinFailure(newCount: Int, lockedUntil: Long) {
        context.bbfDataStore.edit {
            it[Keys.PIN_FAIL_COUNT] = newCount
            it[Keys.PIN_LOCKED_UNTIL] = lockedUntil
        }
    }

    suspend fun resetPinFailures() {
        context.bbfDataStore.edit {
            it[Keys.PIN_FAIL_COUNT] = 0
            it[Keys.PIN_LOCKED_UNTIL] = 0L
        }
    }

    suspend fun updateLoyaltyRules(earnPer100: Int, pointValueInr: Double) {
        context.bbfDataStore.edit {
            it[Keys.LOYALTY_EARN] = earnPer100.coerceAtLeast(0)
            it[Keys.LOYALTY_VAL] = pointValueInr.coerceAtLeast(0.1)
        }
    }

    suspend fun updateUpiId(upiId: String) {
        context.bbfDataStore.edit { it[Keys.UPI_ID] = upiId.trim() }
    }

    suspend fun updateOpeningCash(amount: Double) {
        context.bbfDataStore.edit { it[Keys.OPENING_CASH] = amount.coerceAtLeast(0.0) }
    }

    suspend fun markPermissionsPromptShown() {
        context.bbfDataStore.edit { it[Keys.PERMISSIONS_PROMPT_SHOWN] = true }
    }
}
