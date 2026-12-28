/*
 * Copyright (c) 2026 Proton AG
 *
 * This file is part of ProtonVPN.
 */

package com.protonvpn.android.timezonelocation

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import com.protonvpn.android.logging.LogCategory
import com.protonvpn.android.logging.ProtonLogger
import com.protonvpn.android.utils.CountryTools
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.TimeZone

data class CountryGeoInfo(
    val countryCode: String,
    val timeZoneId: String,
    val latitude: Double,
    val longitude: Double
)

data class TimeZoneLocationState(
    val isEnabled: Boolean = false,
    val isDeveloperOptionsEnabled: Boolean = false,
    val isMockLocationAllowed: Boolean = false,
    val activeCountryCode: String? = null,
    val targetTimeZoneId: String? = null,
    val previousTimeZoneId: String? = null,
    val mockLocationApplied: Boolean = false,
    val timeZoneApplied: Boolean = false,
    val statusMessage: String? = null
)

object TimeZoneLocationManager {

    private val _state = MutableStateFlow(TimeZoneLocationState())
    val state: StateFlow<TimeZoneLocationState> = _state.asStateFlow()

    private val countryMap: Map<String, CountryGeoInfo> = listOf(
        // North & South America
        CountryGeoInfo("US", "America/New_York", 40.7128, -74.0060),
        CountryGeoInfo("CA", "America/Toronto", 43.6532, -79.3832),
        CountryGeoInfo("MX", "America/Mexico_City", 19.4326, -99.1332),
        CountryGeoInfo("BR", "America/Sao_Paulo", -23.5505, -46.6333),
        CountryGeoInfo("AR", "America/Argentina/Buenos_Aires", -34.6037, -58.3816),
        CountryGeoInfo("CL", "America/Santiago", -33.4489, -70.6693),
        CountryGeoInfo("CO", "America/Bogota", 4.7110, -74.0721),
        CountryGeoInfo("PE", "America/Lima", -12.0464, -77.0428),
        // Europe
        CountryGeoInfo("GB", "Europe/London", 51.5074, -0.1278),
        CountryGeoInfo("UK", "Europe/London", 51.5074, -0.1278),
        CountryGeoInfo("IE", "Europe/Dublin", 53.3498, -6.2603),
        CountryGeoInfo("DE", "Europe/Berlin", 52.5200, 13.4050),
        CountryGeoInfo("NL", "Europe/Amsterdam", 52.3676, 4.9041),
        CountryGeoInfo("CH", "Europe/Zurich", 47.3769, 8.5417),
        CountryGeoInfo("FR", "Europe/Paris", 48.8566, 2.3522),
        CountryGeoInfo("SE", "Europe/Stockholm", 59.3293, 18.0686),
        CountryGeoInfo("NO", "Europe/Oslo", 59.9139, 10.7522),
        CountryGeoInfo("FI", "Europe/Helsinki", 60.1699, 24.9384),
        CountryGeoInfo("DK", "Europe/Copenhagen", 55.6761, 12.5683),
        CountryGeoInfo("IS", "Atlantic/Reykjavik", 64.1466, -21.9426),
        CountryGeoInfo("ES", "Europe/Madrid", 40.4168, -3.7038),
        CountryGeoInfo("PT", "Europe/Lisbon", 38.7223, -9.1393),
        CountryGeoInfo("IT", "Europe/Rome", 41.9028, 12.4964),
        CountryGeoInfo("PL", "Europe/Warsaw", 52.2297, 21.0122),
        CountryGeoInfo("AT", "Europe/Vienna", 48.2082, 16.3738),
        CountryGeoInfo("BE", "Europe/Brussels", 50.8503, 4.3517),
        CountryGeoInfo("LU", "Europe/Luxembourg", 49.6116, 6.1319),
        CountryGeoInfo("CZ", "Europe/Prague", 50.0755, 14.4378),
        CountryGeoInfo("SK", "Europe/Bratislava", 48.1486, 17.1077),
        CountryGeoInfo("HU", "Europe/Budapest", 47.4979, 19.0402),
        CountryGeoInfo("RO", "Europe/Bucharest", 44.4268, 26.1025),
        CountryGeoInfo("BG", "Europe/Sofia", 42.6977, 23.3219),
        CountryGeoInfo("GR", "Europe/Athens", 37.9838, 23.7275),
        CountryGeoInfo("SI", "Europe/Ljubljana", 46.0569, 14.5058),
        CountryGeoInfo("HR", "Europe/Zagreb", 45.8150, 15.9819),
        CountryGeoInfo("RS", "Europe/Belgrade", 44.7866, 20.4489),
        CountryGeoInfo("UA", "Europe/Kyiv", 50.4501, 30.5234),
        CountryGeoInfo("MD", "Europe/Chisinau", 47.0105, 28.8638),
        CountryGeoInfo("EE", "Europe/Tallinn", 59.4370, 24.7536),
        CountryGeoInfo("LV", "Europe/Riga", 56.9496, 24.1052),
        CountryGeoInfo("LT", "Europe/Vilnius", 54.6872, 25.2797),
        CountryGeoInfo("AL", "Europe/Tirane", 41.3275, 19.8187),
        CountryGeoInfo("BA", "Europe/Sarajevo", 43.8563, 18.4131),
        CountryGeoInfo("ME", "Europe/Podgorica", 42.4304, 19.2594),
        CountryGeoInfo("MK", "Europe/Skopje", 41.9973, 21.4280),
        CountryGeoInfo("CY", "Asia/Nicosia", 35.1856, 33.3823),
        CountryGeoInfo("MT", "Europe/Malta", 35.8989, 14.5146),
        CountryGeoInfo("BY", "Europe/Minsk", 53.9006, 27.5590),
        CountryGeoInfo("RU", "Europe/Moscow", 55.7558, 37.6173),
        // Middle East & Eurasia
        CountryGeoInfo("TR", "Europe/Istanbul", 41.0082, 28.9784),
        CountryGeoInfo("AE", "Asia/Dubai", 25.2048, 55.2708),
        CountryGeoInfo("SA", "Asia/Riyadh", 24.7136, 46.6753),
        CountryGeoInfo("QA", "Asia/Qatar", 25.2854, 51.5310),
        CountryGeoInfo("KW", "Asia/Kuwait", 29.3759, 47.9774),
        CountryGeoInfo("BH", "Asia/Bahrain", 26.2285, 50.5860),
        CountryGeoInfo("OM", "Asia/Muscat", 23.5880, 58.3829),
        CountryGeoInfo("JO", "Asia/Amman", 31.9454, 35.9284),
        CountryGeoInfo("IQ", "Asia/Baghdad", 33.3152, 44.3661),
        CountryGeoInfo("LB", "Asia/Beirut", 33.8938, 35.5018),
        CountryGeoInfo("IL", "Asia/Jerusalem", 31.7683, 35.2137),
        CountryGeoInfo("GE", "Asia/Tbilisi", 41.7151, 44.8271),
        CountryGeoInfo("AM", "Asia/Yerevan", 40.1792, 44.4991),
        CountryGeoInfo("AZ", "Asia/Baku", 40.4093, 49.8671),
        CountryGeoInfo("KZ", "Asia/Almaty", 43.2389, 76.8897),
        CountryGeoInfo("UZ", "Asia/Tashkent", 41.2995, 69.2401),
        CountryGeoInfo("KG", "Asia/Bishkek", 42.8746, 74.5698),
        CountryGeoInfo("TJ", "Asia/Dushanbe", 38.5598, 68.7870),
        CountryGeoInfo("TM", "Asia/Ashgabat", 37.9601, 58.3261),
        CountryGeoInfo("AF", "Asia/Kabul", 34.5553, 69.2075),
        CountryGeoInfo("IR", "Asia/Tehran", 35.6892, 51.3890),
        // Asia-Pacific
        CountryGeoInfo("CN", "Asia/Shanghai", 31.2304, 121.4737),
        CountryGeoInfo("JP", "Asia/Tokyo", 35.6762, 139.6503),
        CountryGeoInfo("KR", "Asia/Seoul", 37.5665, 126.9780),
        CountryGeoInfo("TW", "Asia/Taipei", 25.0330, 121.5654),
        CountryGeoInfo("HK", "Asia/Hong_Kong", 22.3193, 114.1694),
        CountryGeoInfo("MO", "Asia/Macau", 22.1987, 113.5439),
        CountryGeoInfo("SG", "Asia/Singapore", 1.3521, 103.8198),
        CountryGeoInfo("MY", "Asia/Kuala_Lumpur", 3.1390, 101.6869),
        CountryGeoInfo("ID", "Asia/Jakarta", -6.2088, 106.8456),
        CountryGeoInfo("TH", "Asia/Bangkok", 13.7563, 100.5018),
        CountryGeoInfo("VN", "Asia/Ho_Chi_Minh", 10.8231, 106.6297),
        CountryGeoInfo("KH", "Asia/Phnom_Penh", 11.5564, 104.9282),
        CountryGeoInfo("LA", "Asia/Vientiane", 17.9757, 102.6331),
        CountryGeoInfo("MM", "Asia/Yangon", 16.8409, 96.1735),
        CountryGeoInfo("MN", "Asia/Ulaanbaatar", 47.8864, 106.9057),
        CountryGeoInfo("PH", "Asia/Manila", 14.5995, 120.9842),
        CountryGeoInfo("BN", "Asia/Brunei", 4.9031, 114.9398),
        CountryGeoInfo("IN", "Asia/Kolkata", 28.6139, 77.2090),
        CountryGeoInfo("PK", "Asia/Karachi", 24.8607, 67.0011),
        CountryGeoInfo("BD", "Asia/Dhaka", 23.8103, 90.4125),
        CountryGeoInfo("LK", "Asia/Colombo", 6.9271, 79.8612),
        CountryGeoInfo("NP", "Asia/Kathmandu", 27.7172, 85.3240),
        CountryGeoInfo("AU", "Australia/Sydney", -33.8688, 151.2093),
        CountryGeoInfo("NZ", "Pacific/Auckland", -36.8509, 174.7645),
        // Central & South America extras
        CountryGeoInfo("CR", "America/Costa_Rica", 9.9281, -84.0907),
        CountryGeoInfo("PA", "America/Panama", 8.9824, -79.5199),
        CountryGeoInfo("EC", "America/Guayaquil", -0.1807, -78.4678),
        CountryGeoInfo("VE", "America/Caracas", 10.4806, -66.9036),
        CountryGeoInfo("UY", "America/Montevideo", -34.9011, -56.1645),
        CountryGeoInfo("PY", "America/Asuncion", -25.2637, -57.5759),
        CountryGeoInfo("BO", "America/La_Paz", -16.4897, -68.1193),
        CountryGeoInfo("DO", "America/Santo_Domingo", 18.4861, -69.9312),
        CountryGeoInfo("PR", "America/Puerto_Rico", 18.4655, -66.1057),
        CountryGeoInfo("GT", "America/Guatemala", 14.6349, -90.5069),
        // Africa
        CountryGeoInfo("ZA", "Africa/Johannesburg", -26.2041, 28.0473),
        CountryGeoInfo("NG", "Africa/Lagos", 6.5244, 3.3792),
        CountryGeoInfo("EG", "Africa/Cairo", 30.0444, 31.2357),
        CountryGeoInfo("DZ", "Africa/Algiers", 36.7538, 3.0588),
        CountryGeoInfo("MA", "Africa/Casablanca", 33.5731, -7.5898),
        CountryGeoInfo("TN", "Africa/Tunis", 36.8065, 10.1815),
        CountryGeoInfo("KE", "Africa/Nairobi", -1.2921, 36.8219),
        CountryGeoInfo("GH", "Africa/Accra", 5.6037, -0.1870),
        CountryGeoInfo("SN", "Africa/Dakar", 14.7167, -17.4677),
        CountryGeoInfo("TZ", "Africa/Dar_es_Salaam", -6.7924, 39.2083),
        CountryGeoInfo("ET", "Africa/Addis_Ababa", 9.0320, 38.7469),
        // Remaining Europe & territories
        CountryGeoInfo("AD", "Europe/Andorra", 42.5063, 1.5218),
        CountryGeoInfo("AX", "Europe/Mariehamn", 60.0973, 19.9348),
        CountryGeoInfo("FO", "Atlantic/Faroe", 62.0079, -6.7910),
        CountryGeoInfo("GG", "Europe/Guernsey", 49.4554, -2.5364),
        CountryGeoInfo("GI", "Europe/Gibraltar", 36.1408, -5.3536),
        CountryGeoInfo("IM", "Europe/Isle_of_Man", 54.1500, -4.4833),
        CountryGeoInfo("JE", "Europe/Jersey", 49.1833, -2.1000),
        CountryGeoInfo("LI", "Europe/Vaduz", 47.1410, 9.5209),
        CountryGeoInfo("MC", "Europe/Monaco", 43.7384, 7.4246),
        CountryGeoInfo("SM", "Europe/San_Marino", 43.9424, 12.4578),
        CountryGeoInfo("VA", "Europe/Vatican", 41.9029, 12.4534),
        CountryGeoInfo("XK", "Europe/Belgrade", 42.6629, 21.1655),
        // Remaining Americas & Caribbean
        CountryGeoInfo("AG", "America/Antigua", 17.1274, -61.8468),
        CountryGeoInfo("AI", "America/Anguilla", 18.2206, -63.0686),
        CountryGeoInfo("AW", "America/Aruba", 12.5211, -69.9683),
        CountryGeoInfo("BB", "America/Barbados", 13.1939, -59.5432),
        CountryGeoInfo("BL", "America/St_Barthelemy", 17.9000, -62.8333),
        CountryGeoInfo("BM", "Atlantic/Bermuda", 32.3078, -64.7505),
        CountryGeoInfo("BQ", "America/Kralendijk", 12.1443, -68.2655),
        CountryGeoInfo("BS", "America/Nassau", 25.0443, -77.3504),
        CountryGeoInfo("BZ", "America/Belize", 17.2510, -88.7590),
        CountryGeoInfo("CU", "America/Havana", 23.1136, -82.3666),
        CountryGeoInfo("CW", "America/Curacao", 12.1696, -68.9900),
        CountryGeoInfo("DM", "America/Dominica", 15.3092, -61.3794),
        CountryGeoInfo("FK", "Atlantic/Stanley", -51.6977, -57.8517),
        CountryGeoInfo("GD", "America/Grenada", 12.0561, -61.7488),
        CountryGeoInfo("GF", "America/Cayenne", 4.9224, -52.3135),
        CountryGeoInfo("GL", "America/Nuuk", 64.1814, -51.6941),
        CountryGeoInfo("GP", "America/Guadeloupe", 16.2650, -61.5510),
        CountryGeoInfo("GS", "Atlantic/South_Georgia", -54.2810, -36.5092),
        CountryGeoInfo("GY", "America/Guyana", 6.8013, -58.1551),
        CountryGeoInfo("HN", "America/Tegucigalpa", 14.0723, -87.1921),
        CountryGeoInfo("HT", "America/Port-au-Prince", 18.5944, -72.3074),
        CountryGeoInfo("JM", "America/Jamaica", 18.0179, -76.8099),
        CountryGeoInfo("KN", "America/St_Kitts", 17.3026, -62.7177),
        CountryGeoInfo("KY", "America/Cayman", 19.3133, -81.2546),
        CountryGeoInfo("LC", "America/St_Lucia", 14.0101, -60.9875),
        CountryGeoInfo("MF", "America/Marigot", 18.0675, -63.0825),
        CountryGeoInfo("MQ", "America/Martinique", 14.6161, -61.0588),
        CountryGeoInfo("MS", "America/Montserrat", 16.7425, -62.1874),
        CountryGeoInfo("NI", "America/Managua", 12.1150, -86.2362),
        CountryGeoInfo("PM", "America/Miquelon", 46.7778, -56.1773),
        CountryGeoInfo("SR", "America/Paramaribo", 5.8520, -55.2038),
        CountryGeoInfo("SV", "America/El_Salvador", 13.6929, -89.2182),
        CountryGeoInfo("SX", "America/Lower_Princes", 18.0425, -63.0548),
        CountryGeoInfo("TC", "America/Grand_Turk", 21.4675, -71.1389),
        CountryGeoInfo("TT", "America/Port_of_Spain", 10.6549, -61.5019),
        CountryGeoInfo("VC", "America/St_Vincent", 13.1587, -61.2248),
        CountryGeoInfo("VG", "America/Tortola", 18.4286, -64.6185),
        CountryGeoInfo("VI", "America/St_Thomas", 18.3358, -64.8963),
        // Remaining Middle East & Asia
        CountryGeoInfo("BT", "Asia/Thimphu", 27.4728, 89.6393),
        CountryGeoInfo("IO", "Indian/Chagos", -7.3346, 72.4243),
        CountryGeoInfo("KP", "Asia/Pyongyang", 39.0392, 125.7625),
        CountryGeoInfo("MV", "Indian/Maldives", 4.1755, 73.5093),
        CountryGeoInfo("PS", "Asia/Hebron", 31.5326, 35.0998),
        CountryGeoInfo("SY", "Asia/Damascus", 33.5138, 36.2765),
        CountryGeoInfo("TL", "Asia/Dili", -8.5569, 125.5603),
        CountryGeoInfo("YE", "Asia/Aden", 12.7855, 45.0187),
        // Remaining Africa & Indian Ocean
        CountryGeoInfo("AO", "Africa/Luanda", -8.8390, 13.2894),
        CountryGeoInfo("BF", "Africa/Ouagadougou", 12.3714, -1.5197),
        CountryGeoInfo("BI", "Africa/Bujumbura", -3.3614, 29.3599),
        CountryGeoInfo("BJ", "Africa/Porto-Novo", 6.4969, 2.6289),
        CountryGeoInfo("BW", "Africa/Gaborone", -24.6282, 25.9231),
        CountryGeoInfo("CD", "Africa/Kinshasa", -4.4419, 15.2663),
        CountryGeoInfo("CF", "Africa/Bangui", 4.3947, 18.5582),
        CountryGeoInfo("CG", "Africa/Brazzaville", -4.2634, 15.2429),
        CountryGeoInfo("CI", "Africa/Abidjan", 5.3600, -4.0083),
        CountryGeoInfo("CM", "Africa/Douala", 4.0511, 9.7679),
        CountryGeoInfo("CV", "Atlantic/Cape_Verde", 14.9330, -23.5133),
        CountryGeoInfo("DJ", "Africa/Djibouti", 11.8251, 42.5903),
        CountryGeoInfo("EH", "Africa/El_Aaiun", 27.1253, -13.1625),
        CountryGeoInfo("ER", "Africa/Asmara", 15.3229, 38.9251),
        CountryGeoInfo("GA", "Africa/Libreville", 0.4162, 9.4673),
        CountryGeoInfo("GM", "Africa/Banjul", 13.4549, -16.5790),
        CountryGeoInfo("GN", "Africa/Conakry", 9.6412, -13.5784),
        CountryGeoInfo("GQ", "Africa/Malabo", 3.7504, 8.7371),
        CountryGeoInfo("KM", "Indian/Comoro", -11.7172, 43.2473),
        CountryGeoInfo("LR", "Africa/Monrovia", 6.3156, -10.8074),
        CountryGeoInfo("LS", "Africa/Maseru", -29.3151, 27.4869),
        CountryGeoInfo("LY", "Africa/Tripoli", 32.8872, 13.1913),
        CountryGeoInfo("MG", "Indian/Antananarivo", -18.8792, 47.5079),
        CountryGeoInfo("ML", "Africa/Bamako", 12.6392, -8.0029),
        CountryGeoInfo("MR", "Africa/Nouakchott", 18.0735, -15.9582),
        CountryGeoInfo("MU", "Indian/Mauritius", -20.1609, 57.5012),
        CountryGeoInfo("MW", "Africa/Blantyre", -13.9626, 33.7741),
        CountryGeoInfo("MZ", "Africa/Maputo", -25.9692, 32.5732),
        CountryGeoInfo("NA", "Africa/Windhoek", -22.5609, 17.0658),
        CountryGeoInfo("NE", "Africa/Niamey", 13.5116, 2.1254),
        CountryGeoInfo("RE", "Indian/Reunion", -20.8821, 55.4507),
        CountryGeoInfo("RW", "Africa/Kigali", -1.9441, 30.0619),
        CountryGeoInfo("SC", "Indian/Mahe", -4.6191, 55.4513),
        CountryGeoInfo("SD", "Africa/Khartoum", 15.5007, 32.5599),
        CountryGeoInfo("SH", "Atlantic/St_Helena", -15.9387, -5.7089),
        CountryGeoInfo("SL", "Africa/Freetown", 8.4657, -13.2317),
        CountryGeoInfo("SO", "Africa/Mogadishu", 2.0469, 45.3182),
        CountryGeoInfo("SS", "Africa/Juba", 4.8594, 31.5713),
        CountryGeoInfo("ST", "Africa/Sao_Tome", 0.3302, 6.7333),
        CountryGeoInfo("SZ", "Africa/Mbabane", -26.3054, 31.1367),
        CountryGeoInfo("TD", "Africa/Ndjamena", 12.1348, 15.0557),
        CountryGeoInfo("TG", "Africa/Lome", 6.1375, 1.2123),
        CountryGeoInfo("UG", "Africa/Kampala", 0.3476, 32.5825),
        CountryGeoInfo("YT", "Indian/Mayotte", -12.8275, 45.1662),
        CountryGeoInfo("ZM", "Africa/Lusaka", -15.3875, 28.3228),
        CountryGeoInfo("ZW", "Africa/Harare", -17.8252, 31.0335),
        // Remaining Oceania & Pacific
        CountryGeoInfo("AS", "Pacific/Pago_Pago", -14.2756, -170.7020),
        CountryGeoInfo("CC", "Indian/Cocos", -12.1889, 96.8292),
        CountryGeoInfo("CX", "Indian/Christmas", -10.4475, 105.6904),
        CountryGeoInfo("FJ", "Pacific/Fiji", -18.1416, 178.4419),
        CountryGeoInfo("FM", "Pacific/Pohnpei", 6.9147, 158.1610),
        CountryGeoInfo("GU", "Pacific/Guam", 13.4443, 144.7937),
        CountryGeoInfo("HM", "Indian/Kerguelen", -53.0818, 73.5042),
        CountryGeoInfo("KI", "Pacific/Tarawa", 1.3291, 172.9790),
        CountryGeoInfo("MH", "Pacific/Majuro", 7.1315, 171.1845),
        CountryGeoInfo("MP", "Pacific/Saipan", 15.1850, 145.7467),
        CountryGeoInfo("NC", "Pacific/Noumea", -22.2758, 166.4580),
        CountryGeoInfo("NF", "Pacific/Norfolk", -29.0408, 167.9547),
        CountryGeoInfo("NR", "Pacific/Nauru", -0.5228, 166.9315),
        CountryGeoInfo("NU", "Pacific/Niue", -19.0544, -169.8672),
        CountryGeoInfo("PF", "Pacific/Tahiti", -17.5516, -149.5585),
        CountryGeoInfo("PG", "Pacific/Port_Moresby", -9.4438, 147.1803),
        CountryGeoInfo("PN", "Pacific/Pitcairn", -25.0667, -130.1000),
        CountryGeoInfo("PW", "Pacific/Palau", 7.5150, 134.5825),
        CountryGeoInfo("SB", "Pacific/Guadalcanal", -9.4456, 159.9729),
        CountryGeoInfo("TF", "Indian/Kerguelen", -49.3500, 70.2167),
        CountryGeoInfo("TO", "Pacific/Tongatapu", -21.1393, -175.2049),
        CountryGeoInfo("TV", "Pacific/Funafuti", -8.5211, 179.1962),
        CountryGeoInfo("VU", "Pacific/Efate", -17.7333, 168.3273),
        CountryGeoInfo("WF", "Pacific/Wallis", -13.2825, -176.1736),
        CountryGeoInfo("TK", "Pacific/Fakaofo", -9.2002, -171.8484),
        CountryGeoInfo("UM", "Pacific/Wake", 19.2823, 166.6470),
        CountryGeoInfo("SJ", "Arctic/Longyearbyen", 78.2232, 15.6267),
        CountryGeoInfo("BV", "Atlantic/St_Helena", -54.4208, 3.3464),
        CountryGeoInfo("AQ", "Antarctica/McMurdo", -77.8419, 166.6863),
    ).associateBy { it.countryCode }

    @Volatile
    private var initialized = false

    fun isDeveloperOptionsEnabled(context: Context): Boolean {
        return try {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0
            ) == 1
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    fun isMockLocationAllowed(context: Context): Boolean {
        return try {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
                ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    Process.myUid(),
                    context.packageName
                )
            } else {
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_MOCK_LOCATION,
                    Process.myUid(),
                    context.packageName
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            false
        }
    }

    fun openDeveloperOptions(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {
            }
        }
    }

    fun openDeviceInfoSettings(context: Context) {
        val intent = Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {
            }
        }
    }

    fun openDateSettings(context: Context) {
        val intent = Intent(Settings.ACTION_DATE_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (_: Exception) {
            }
        }
    }

    fun refreshPrerequisites(context: Context) {
        val devEnabled = isDeveloperOptionsEnabled(context)
        val mockAllowed = devEnabled && isMockLocationAllowed(context)
        val prefs = TimeZoneLocationPreferences(context)
        val effectiveEnabled = prefs.isEnabled && devEnabled && mockAllowed
        if (prefs.isEnabled && !effectiveEnabled) {
            prefs.isEnabled = false
            clearMockLocation(context)
        }
        _state.update { current ->
            current.copy(
                isEnabled = effectiveEnabled,
                isDeveloperOptionsEnabled = devEnabled,
                isMockLocationAllowed = mockAllowed,
                mockLocationApplied = if (effectiveEnabled) current.mockLocationApplied else false,
                statusMessage = when {
                    !devEnabled -> "Developer Options غیرفعال است. ابتدا آن را از تنظیمات گوشی فعال کنید."
                    !mockAllowed -> "برنامه به‌عنوان Mock Location App انتخاب نشده است."
                    effectiveEnabled && current.statusMessage != null -> current.statusMessage
                    effectiveEnabled -> "آماده • در انتظار اتصال سرور VPN"
                    else -> "پیش‌نیازها آماده است. می‌توانید این قابلیت را فعال کنید."
                }
            )
        }
    }

    fun initialize(context: Context) {
        if (initialized) {
            refreshPrerequisites(context)
            return
        }
        initialized = true
        val prefs = TimeZoneLocationPreferences(context)
        val devEnabled = isDeveloperOptionsEnabled(context)
        val mockAllowed = devEnabled && isMockLocationAllowed(context)
        val effectiveEnabled = prefs.isEnabled && devEnabled && mockAllowed
        if (prefs.isEnabled && !effectiveEnabled) {
            prefs.isEnabled = false
        }
        _state.update {
            it.copy(
                isEnabled = effectiveEnabled,
                isDeveloperOptionsEnabled = devEnabled,
                isMockLocationAllowed = mockAllowed,
                activeCountryCode = prefs.lastCountryCode,
                targetTimeZoneId = prefs.lastTimeZoneId,
                previousTimeZoneId = prefs.previousTimeZoneId,
                statusMessage = when {
                    !devEnabled -> "Developer Options غیرفعال است. ابتدا آن را فعال کنید."
                    !mockAllowed -> "برنامه به‌عنوان Mock Location App انتخاب نشده است."
                    effectiveEnabled -> "در انتظار اتصال سرور VPN"
                    else -> "پیش‌نیازها آماده است."
                }
            )
        }
    }

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        val prefs = TimeZoneLocationPreferences(context)
        val devEnabled = isDeveloperOptionsEnabled(context)
        val mockAllowed = devEnabled && isMockLocationAllowed(context)

        if (!enabled) {
            prefs.isEnabled = false
            clearMockLocation(context)
            val prevTz = prefs.previousTimeZoneId
            val prevAuto = prefs.previousAutoTimeZone
            if (!prevTz.isNullOrBlank() && (TimeZone.getDefault().id != prevTz || prevAuto == 1)) {
                restorePreviousTimeZoneAsync(context, prevTz, prevAuto)
            }
            _state.update {
                TimeZoneLocationState(
                    isEnabled = false,
                    isDeveloperOptionsEnabled = devEnabled,
                    isMockLocationAllowed = mockAllowed,
                    previousTimeZoneId = prevTz,
                    statusMessage = when {
                        !devEnabled -> "Developer Options غیرفعال است."
                        !mockAllowed -> "Mock Location App انتخاب نشده است."
                        !prevTz.isNullOrBlank() && TimeZone.getDefault().id != prevTz ->
                            "غیرفعال • در حال بازگردانی تایم‌زون به $prevTz"
                        else -> "غیرفعال"
                    }
                )
            }
            return true
        }

        if (!devEnabled || !mockAllowed) {
            prefs.isEnabled = false
            clearMockLocation(context)
            _state.update {
                it.copy(
                    isEnabled = false,
                    isDeveloperOptionsEnabled = devEnabled,
                    isMockLocationAllowed = mockAllowed,
                    mockLocationApplied = false,
                    statusMessage = if (!devEnabled) {
                        "برای فعال‌سازی، ابتدا Developer Options را فعال کنید."
                    } else {
                        "برای فعال‌سازی، این برنامه را در بخش Select mock location app انتخاب کنید."
                    }
                )
            }
            return false
        }

        prefs.isEnabled = true
        _state.update {
            it.copy(
                isEnabled = true,
                isDeveloperOptionsEnabled = true,
                isMockLocationAllowed = true,
                statusMessage = "در انتظار اتصال سرور VPN"
            )
        }
        return true
    }

    fun getGeoInfo(countryCode: String?): CountryGeoInfo? {
        if (countryCode.isNullOrBlank()) return null
        val normalized = countryCode.trim().uppercase()
        countryMap[normalized]?.let { return it }

        // Find the geographically nearest mapped country using map bounds when available
        val nearest = findNearestCountryGeoInfo(normalized)
        if (nearest != null) {
            return nearest.copy(countryCode = normalized)
        }

        // Continent-based fallback if map bounds are unavailable
        val continent = CountryTools.oldMapLocations[normalized]?.continent
        return when (continent) {
            CountryTools.Continent.America -> CountryGeoInfo(normalized, "America/New_York", 40.7128, -74.0060)
            CountryTools.Continent.Asia -> CountryGeoInfo(normalized, "Asia/Singapore", 1.3521, 103.8198)
            CountryTools.Continent.AfricaAndMiddleEast -> CountryGeoInfo(normalized, "Africa/Cairo", 30.0444, 31.2357)
            CountryTools.Continent.Oceania -> CountryGeoInfo(normalized, "Australia/Sydney", -33.8688, 151.2093)
            CountryTools.Continent.Europe, null -> CountryGeoInfo(normalized, "Europe/Zurich", 47.3769, 8.5417)
        }
    }

    private fun findNearestCountryGeoInfo(countryCode: String): CountryGeoInfo? {
        val targetMapName = CountryTools.codeToMapCountryName[countryCode] ?: return null
        val targetBounds = CountryTools.tvMapNameToBounds[targetMapName] ?: return null
        val targetX = targetBounds.centerX().toDouble()
        val targetY = targetBounds.centerY().toDouble()
        val mapWidth = 1540.0

        var bestInfo: CountryGeoInfo? = null
        var bestDistSq = Double.MAX_VALUE
        for ((code, info) in countryMap) {
            val mapName = CountryTools.codeToMapCountryName[code] ?: continue
            val bounds = CountryTools.tvMapNameToBounds[mapName] ?: continue
            // Skip oversized/multi-region bounding boxes (e.g. Russia, Kiribati, US)
            // whose geometric center can be far from the actual country/timezone.
            if (bounds.width() > 250f || bounds.height() > 250f) continue
            var dx = kotlin.math.abs(targetX - bounds.centerX().toDouble())
            if (dx > mapWidth / 2.0) dx = mapWidth - dx
            val dy = targetY - bounds.centerY().toDouble()
            val distSq = dx * dx + dy * dy
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestInfo = info
            }
        }
        return bestInfo
    }

    fun onServerConnected(context: Context, countryCode: String?) {
        val prefs = TimeZoneLocationPreferences(context)
        val devEnabled = isDeveloperOptionsEnabled(context)
        val mockAllowed = devEnabled && isMockLocationAllowed(context)
        if (!prefs.isEnabled) return

        if (!devEnabled || !mockAllowed) {
            prefs.isEnabled = false
            clearMockLocation(context)
            _state.update {
                it.copy(
                    isEnabled = false,
                    isDeveloperOptionsEnabled = devEnabled,
                    isMockLocationAllowed = mockAllowed,
                    mockLocationApplied = false,
                    statusMessage = if (!devEnabled) {
                        "Developer Options غیرفعال است؛ قابلیت متوقف شد."
                    } else {
                        "دسترسی Mock Location برداشته شد؛ قابلیت متوقف شد."
                    }
                )
            }
            return
        }

        val info = getGeoInfo(countryCode) ?: run {
            _state.update {
                it.copy(
                    activeCountryCode = countryCode,
                    targetTimeZoneId = null,
                    mockLocationApplied = false,
                    timeZoneApplied = false,
                    statusMessage = "کشور $countryCode در نقشه تایم‌زون/موقعیت وجود ندارد"
                )
            }
            return
        }

        if (prefs.previousTimeZoneId.isNullOrBlank()) {
            val currentTz = TimeZone.getDefault().id
            val currentAutoTz = try {
                Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 1)
            } catch (_: Exception) {
                1
            }
            prefs.previousTimeZoneId = currentTz
            prefs.previousAutoTimeZone = currentAutoTz
        }

        prefs.lastCountryCode = info.countryCode
        prefs.lastTimeZoneId = info.timeZoneId

        val mockOk = applyMockLocation(context, info.latitude, info.longitude)
        val tzOk = TimeZone.getDefault().id == info.timeZoneId

        _state.update {
            it.copy(
                isDeveloperOptionsEnabled = devEnabled,
                isMockLocationAllowed = mockAllowed,
                activeCountryCode = info.countryCode,
                targetTimeZoneId = info.timeZoneId,
                previousTimeZoneId = prefs.previousTimeZoneId,
                mockLocationApplied = mockOk,
                timeZoneApplied = tzOk,
                statusMessage = buildString {
                    append("سرور: ${info.countryCode} (${info.timeZoneId})")
                    if (mockOk) append(" • GPS جعلی فعال")
                    else append(" • خطا در اعمال Mock GPS")
                    if (!tzOk) append(" • تغییر تایم‌زون سیستم نیازمند تنظیم دستی یا Shizuku/Root")
                }
            )
        }
    }

    fun onServerDisconnected(context: Context) {
        clearMockLocation(context)
        val devEnabled = isDeveloperOptionsEnabled(context)
        val mockAllowed = devEnabled && isMockLocationAllowed(context)
        val prefs = TimeZoneLocationPreferences(context)
        val prevTz = prefs.previousTimeZoneId
        val prevAuto = prefs.previousAutoTimeZone
        val needsRestore = needsTimeZoneRestore(context, prevTz, prevAuto)

        if (!prevTz.isNullOrBlank()) {
            if (needsRestore) {
                restorePreviousTimeZoneAsync(context, prevTz, prevAuto)
            } else {
                prefs.previousTimeZoneId = null
                prefs.previousAutoTimeZone = -1
            }
        }

        _state.update {
            it.copy(
                isDeveloperOptionsEnabled = devEnabled,
                isMockLocationAllowed = mockAllowed,
                previousTimeZoneId = if (needsRestore) prevTz else null,
                mockLocationApplied = false,
                timeZoneApplied = false,
                statusMessage = when {
                    !it.isEnabled -> it.statusMessage
                    !prevTz.isNullOrBlank() && needsRestore ->
                        "قطع شده • Mock GPS پاک شد • در حال بازگردانی تایم‌زون به $prevTz"
                    else -> "قطع شده • Mock GPS پاک شد"
                }
            )
        }
    }

    fun restorePreviousTimeZoneIfNeeded(context: Context) {
        val prefs = TimeZoneLocationPreferences(context)
        val prevTz = prefs.previousTimeZoneId ?: return
        val prevAuto = prefs.previousAutoTimeZone
        if (!needsTimeZoneRestore(context, prevTz, prevAuto)) {
            prefs.previousTimeZoneId = null
            prefs.previousAutoTimeZone = -1
            _state.update { it.copy(previousTimeZoneId = null) }
            return
        }
        restorePreviousTimeZoneAsync(context, prevTz, prevAuto)
    }

    private fun needsTimeZoneRestore(context: Context, prevTz: String?, prevAuto: Int): Boolean {
        if (prevTz.isNullOrBlank()) return false
        val currentTz = TimeZone.getDefault().id
        val currentAuto = getAutoTimeZoneSetting(context)
        val needsAutoRestore = prevAuto in 0..1 && currentAuto != prevAuto
        return currentTz != prevTz || needsAutoRestore
    }

    private fun getAutoTimeZoneSetting(context: Context): Int {
        return try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME_ZONE, 1)
        } catch (_: Exception) {
            1
        }
    }

    fun getRestoreCommand(context: Context): String {
        val prefs = TimeZoneLocationPreferences(context)
        val prevTz = prefs.previousTimeZoneId ?: TimeZone.getDefault().id
        val prevAuto = if (prefs.previousAutoTimeZone in 0..1) prefs.previousAutoTimeZone else 1
        return "su -c \"setprop persist.sys.timezone $prevTz && (service call alarm 3 s16 $prevTz >/dev/null 2>&1 || true) && settings put global auto_time_zone $prevAuto\""
    }

    fun getShizukuRestoreCommand(context: Context): String {
        val prefs = TimeZoneLocationPreferences(context)
        val prevTz = prefs.previousTimeZoneId ?: TimeZone.getDefault().id
        val prevAuto = if (prefs.previousAutoTimeZone in 0..1) prefs.previousAutoTimeZone else 1
        return "settings put global auto_time_zone $prevAuto && service call alarm 3 s16 $prevTz"
    }

    private fun restorePreviousTimeZoneAsync(context: Context, prevTz: String, prevAuto: Int) {
        val appContext = context.applicationContext
        val autoVal = if (prevAuto in 0..1) prevAuto else 1
        Thread {
            var restored = false
            // 1. Try privileged AlarmManager.setTimeZone if granted
            try {
                val am = appContext.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                am?.setTimeZone(prevTz)
                restored = TimeZone.getDefault().id == prevTz
            } catch (_: Exception) {
            }

            // 2. If auto_time_zone was enabled before, try WRITE_SECURE_SETTINGS (e.g. adb/Shizuku grant)
            if (autoVal == 1) {
                try {
                    val putOk = Settings.Global.putInt(
                        appContext.contentResolver,
                        Settings.Global.AUTO_TIME_ZONE,
                        1
                    )
                    if (putOk && TimeZone.getDefault().id == prevTz) {
                        restored = true
                    }
                } catch (_: Exception) {
                }
            }

            // 3. Fallback: try Root (su) command silently (including AlarmManager service call for immediate broadcast)
            if (!restored) {
                try {
                    val cmd = "setprop persist.sys.timezone $prevTz && (service call alarm 3 s16 $prevTz >/dev/null 2>&1 || true) && settings put global auto_time_zone $autoVal"
                    val process = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                    restored = process.waitFor() == 0
                } catch (_: Exception) {
                }
            }

            val prefs = TimeZoneLocationPreferences(appContext)
            if (restored) {
                prefs.previousTimeZoneId = null
                prefs.previousAutoTimeZone = -1
                _state.update {
                    it.copy(
                        previousTimeZoneId = null,
                        statusMessage = "قطع شده • تایم‌زون دستگاه به حالت قبل ($prevTz) بازگردانده شد"
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        previousTimeZoneId = prevTz,
                        statusMessage = "قطع شده • Mock GPS پاک شد • برای بازگردانی زمان قبلی ($prevTz) از دستور Shizuku/Root یا تنظیمات تاریخ و ساعت استفاده کنید"
                    )
                }
            }
        }.start()
    }

    @Suppress("MissingPermission")
    private fun applyMockLocation(context: Context, lat: Double, lng: Double): Boolean {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return false
            val provider = LocationManager.GPS_PROVIDER
            try {
                lm.removeTestProvider(provider)
            } catch (_: Exception) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                lm.addTestProvider(
                    provider,
                    false,
                    false,
                    false,
                    false,
                    true,
                    true,
                    true,
                    android.location.provider.ProviderProperties.POWER_USAGE_LOW,
                    android.location.provider.ProviderProperties.ACCURACY_FINE
                )
            } else {
                @Suppress("DEPRECATION")
                lm.addTestProvider(
                    provider,
                    false,
                    false,
                    false,
                    false,
                    true,
                    true,
                    true,
                    1,
                    1
                )
            }
            lm.setTestProviderEnabled(provider, true)
            val mockLocation = Location(provider).apply {
                latitude = lat
                longitude = lng
                altitude = 10.0
                accuracy = 5f
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            }
            lm.setTestProviderLocation(provider, mockLocation)
            true
        } catch (e: SecurityException) {
            ProtonLogger.logCustom(LogCategory.SETTINGS, "Mock location permission not granted: ${e.message}")
            false
        } catch (e: Exception) {
            ProtonLogger.logCustom(LogCategory.SETTINGS, "Failed to apply mock location: ${e.message}")
            false
        }
    }

    private fun clearMockLocation(context: Context) {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            lm.removeTestProvider(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) {
        }
    }
}
