package com.example.expensetracker.utils

/** In-app language choice. [SYSTEM] follows the phone's language. Names are shown in their own script. */
enum class AppLanguage(val code: String, val displayName: String) {
    SYSTEM("", "System default"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
    BENGALI("bn", "বাংলা"),
    MARATHI("mr", "मराठी"),
    TELUGU("te", "తెలుగు"),
    TAMIL("ta", "தமிழ்");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}
