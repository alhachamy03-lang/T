package com.example.data.local

import androidx.annotation.StringRes
import com.example.R

enum class ProtectorType(
    val key: String,
    @StringRes val labelRes: Int,
) {
    CLEAR_GLASS("CLEAR_GLASS", R.string.type_clear_glass),
    PRIVACY("PRIVACY", R.string.type_privacy),
    MATTE("MATTE", R.string.type_matte),
    HYDROGEL("HYDROGEL", R.string.type_hydrogel),
    UV_CURVED("UV_CURVED", R.string.type_uv_curved),
    CERAMIC("CERAMIC", R.string.type_ceramic);

    companion object {
        fun fromKey(key: String): ProtectorType =
            entries.firstOrNull { it.key == key } ?: CLEAR_GLASS
    }
}

enum class SortOption(@StringRes val labelRes: Int) {
    RECENT(R.string.sort_recent),
    CODE(R.string.sort_code),
    LOW_STOCK(R.string.sort_stock_low),
    MOST_PHONES(R.string.sort_most_phones),
}

val QUICK_BRAND_PREFIXES = listOf(
    "iPhone ",
    "Samsung ",
    "Redmi ",
    "Xiaomi ",
    "Oppo ",
    "Realme ",
    "Honor ",
    "Infinix ",
    "Tecno ",
    "Huawei ",
    "Vivo ",
    "Poco ",
)

/**
 * Normalizes Arabic & Latin phone names for forgiving search and duplicate detection.
 */
fun normalizeSearchText(raw: String): String {
    return raw.trim()
        .lowercase()
        .replace(Regex("[إأآا]"), "ا")
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace(Regex("[\\u064B-\\u065F]"), "") // Arabic diacritics
        .replace(Regex("\\s+"), " ")
}

/**
 * Infers a brand label from a phone model name for visual grouping and quick scanning.
 */
fun inferBrand(modelName: String): String {
    val norm = normalizeSearchText(modelName)
    return when {
        norm.startsWith("iphone") || norm.contains("ايفون") || norm.contains("آيفون") -> "Apple"
        norm.startsWith("samsung") || norm.startsWith("galaxy") || norm.contains("سامسونج") ||
            Regex("^(a|s|m|f|note|z)\\s*\\d").containsMatchIn(norm) -> "Samsung"
        norm.startsWith("redmi") || norm.contains("ريدمي") -> "Redmi"
        norm.startsWith("poco") || norm.contains("بوكو") -> "Poco"
        norm.startsWith("xiaomi") || norm.startsWith("mi ") || norm.contains("شاومي") -> "Xiaomi"
        norm.startsWith("oppo") || norm.contains("اوبو") -> "Oppo"
        norm.startsWith("realme") || norm.contains("ريلمي") -> "Realme"
        norm.startsWith("honor") || norm.contains("هونر") -> "Honor"
        norm.startsWith("huawei") || norm.contains("هواوي") -> "Huawei"
        norm.startsWith("infinix") || norm.contains("انفنكس") -> "Infinix"
        norm.startsWith("tecno") || norm.contains("تكنو") -> "Tecno"
        norm.startsWith("vivo") || norm.contains("فيفو") -> "Vivo"
        norm.startsWith("oneplus") || norm.contains("ون بلس") -> "OnePlus"
        norm.startsWith("pixel") || norm.contains("بيكسل") -> "Google"
        norm.startsWith("nokia") || norm.contains("نوكيا") -> "Nokia"
        else -> "أخرى"
    }
}

/**
 * Splits pasted or typed bulk phone entries on commas (Arabic/Latin), slashes, semicolons, or newlines.
 */
fun parseBulkPhoneModels(raw: String): List<String> {
    return raw
        .split(Regex("[,،;/\\n\\r]+"))
        .map { it.trim().replace(Regex("\\s+"), " ") }
        .filter { it.isNotBlank() }
}
