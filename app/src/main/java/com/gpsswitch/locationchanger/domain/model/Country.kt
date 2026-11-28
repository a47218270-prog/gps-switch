package com.gpsswitch.locationchanger.domain.model

/** A city shown as a quick choice under its country. */
data class City(val nameAr: String, val nameEn: String, val latitude: Double, val longitude: Double) {
    fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
    fun toPlace(arabic: Boolean) = Place(name(arabic), latitude, longitude)
}

/** An Arab country: ISO code (used to limit search to that country), names, flag and main cities. */
data class Country(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val flag: String,
    val cities: List<City>
) {
    fun name(arabic: Boolean) = if (arabic) nameAr else nameEn
}

/** The 22 member states of the Arab League. Neighborhoods are never listed here: they come from search. */
val ArabCountries: List<Country> = listOf(
    Country("sa", "السعودية", "Saudi Arabia", "🇸🇦", listOf(
        City("المدينة المنورة", "Madinah", 24.4672, 39.6111),
        City("مكة المكرمة", "Makkah", 21.4225, 39.8262),
        City("الرياض", "Riyadh", 24.7136, 46.6753),
        City("جدة", "Jeddah", 21.5433, 39.1728),
        City("الدمام", "Dammam", 26.4207, 50.0888)
    )),
    Country("ae", "الإمارات", "UAE", "🇦🇪", listOf(
        City("أبوظبي", "Abu Dhabi", 24.4539, 54.3773),
        City("دبي", "Dubai", 25.2048, 55.2708),
        City("الشارقة", "Sharjah", 25.3463, 55.4209)
    )),
    Country("kw", "الكويت", "Kuwait", "🇰🇼", listOf(City("مدينة الكويت", "Kuwait City", 29.3759, 47.9774))),
    Country("qa", "قطر", "Qatar", "🇶🇦", listOf(City("الدوحة", "Doha", 25.2854, 51.5310))),
    Country("bh", "البحرين", "Bahrain", "🇧🇭", listOf(City("المنامة", "Manama", 26.2285, 50.5860))),
    Country("om", "عُمان", "Oman", "🇴🇲", listOf(City("مسقط", "Muscat", 23.5880, 58.3829))),
    Country("ye", "اليمن", "Yemen", "🇾🇪", listOf(
        City("صنعاء", "Sanaa", 15.3694, 44.1910),
        City("عدن", "Aden", 12.7855, 45.0187)
    )),
    Country("iq", "العراق", "Iraq", "🇮🇶", listOf(
        City("بغداد", "Baghdad", 33.3152, 44.3661),
        City("البصرة", "Basra", 30.5085, 47.7804)
    )),
    Country("jo", "الأردن", "Jordan", "🇯🇴", listOf(City("عمّان", "Amman", 31.9454, 35.9284))),
    Country("sy", "سوريا", "Syria", "🇸🇾", listOf(
        City("دمشق", "Damascus", 33.5138, 36.2765),
        City("حلب", "Aleppo", 36.2021, 37.1343)
    )),
    Country("lb", "لبنان", "Lebanon", "🇱🇧", listOf(City("بيروت", "Beirut", 33.8938, 35.5018))),
    Country("ps", "فلسطين", "Palestine", "🇵🇸", listOf(
        City("القدس", "Jerusalem", 31.7683, 35.2137),
        City("غزة", "Gaza", 31.5017, 34.4668)
    )),
    Country("eg", "مصر", "Egypt", "🇪🇬", listOf(
        City("القاهرة", "Cairo", 30.0444, 31.2357),
        City("الإسكندرية", "Alexandria", 31.2001, 29.9187)
    )),
    Country("sd", "السودان", "Sudan", "🇸🇩", listOf(City("الخرطوم", "Khartoum", 15.5007, 32.5599))),
    Country("ly", "ليبيا", "Libya", "🇱🇾", listOf(City("طرابلس", "Tripoli", 32.8872, 13.1913))),
    Country("tn", "تونس", "Tunisia", "🇹🇳", listOf(City("تونس", "Tunis", 36.8065, 10.1815))),
    Country("dz", "الجزائر", "Algeria", "🇩🇿", listOf(City("الجزائر", "Algiers", 36.7538, 3.0588))),
    Country("ma", "المغرب", "Morocco", "🇲🇦", listOf(
        City("الرباط", "Rabat", 34.0209, -6.8416),
        City("الدار البيضاء", "Casablanca", 33.5731, -7.5898)
    )),
    Country("mr", "موريتانيا", "Mauritania", "🇲🇷", listOf(City("نواكشوط", "Nouakchott", 18.0735, -15.9582))),
    Country("so", "الصومال", "Somalia", "🇸🇴", listOf(City("مقديشو", "Mogadishu", 2.0469, 45.3182))),
    Country("dj", "جيبوتي", "Djibouti", "🇩🇯", listOf(City("جيبوتي", "Djibouti", 11.5721, 43.1456))),
    Country("km", "جزر القمر", "Comoros", "🇰🇲", listOf(City("موروني", "Moroni", -11.7172, 43.2473)))
)
