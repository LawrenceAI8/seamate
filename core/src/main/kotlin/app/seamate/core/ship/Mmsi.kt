package app.seamate.core.ship

import java.util.Locale

enum class MmsiKind { SHIP, CRAFT, HANDHELD, GROUP, COAST, AIRCRAFT, BEACON, MARK, UNKNOWN }

/** The nine-digit radio identity. Three of its digits, the MID, say which country issued it. */
object Mmsi {
    fun kind(mmsi: Int): MmsiKind = when (mmsi) {
        in 201_000_000..775_999_999 -> MmsiKind.SHIP
        in 980_000_000..989_999_999 -> MmsiKind.CRAFT
        in 800_000_000..899_999_999 -> MmsiKind.HANDHELD
        in 2_000_000..9_999_999 -> MmsiKind.COAST
        in 10_000_000..99_999_999 -> MmsiKind.GROUP
        in 111_000_000..111_999_999 -> MmsiKind.AIRCRAFT
        in 970_000_000..979_999_999 -> MmsiKind.BEACON
        in 990_000_000..999_999_999 -> MmsiKind.MARK
        else -> MmsiKind.UNKNOWN
    }

    /** Ships, their boats and handheld radios belong on the map; stations, marks and beacons don't. */
    fun isVessel(mmsi: Int) = kind(mmsi).let { it == MmsiKind.SHIP || it == MmsiKind.CRAFT || it == MmsiKind.HANDHELD }

    fun mid(mmsi: Int): Int? = "%09d".format(Locale.ROOT, mmsi).takeIf { it.length == 9 }?.let { d ->
        when (kind(mmsi)) {
            MmsiKind.SHIP -> d.substring(0, 3)
            MmsiKind.HANDHELD, MmsiKind.GROUP -> d.substring(1, 4)
            MmsiKind.CRAFT, MmsiKind.COAST, MmsiKind.MARK -> d.substring(2, 5)
            MmsiKind.AIRCRAFT -> d.substring(3, 6)
            else -> null
        }?.toInt()
    }

    /** Two-letter country code of the flag, or null when the number doesn't tell. */
    fun flag(mmsi: Int): String? = mid(mmsi)?.let(MIDS::get)

    fun countryName(iso: String): String = Locale.Builder().setRegion(iso).build().getDisplayCountry(Locale.ENGLISH).ifEmpty { iso }
    fun emoji(iso: String): String = iso.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

    /** Maritime identification digits as assigned by the ITU. */
    private val MIDS: Map<Int, String> = """
        AL201 AD202 AT203 PT204 BE205 BY206 BG207 VA208 CY209 CY210 DE211 CY212 GE213 MD214 MT215 AM216 DE218 DK219 DK220 ES224 ES225 FR226 FR227 FR228 MT229 FI230
        FO231 GB232 GB233 GB234 GB235 GI236 GR237 HR238 GR239 GR240 GR241 MA242 HU243 NL244 NL245 NL246 IT247 MT248 MT249 IE250 IS251 LI252 LU253 MC254 PT255 MT256
        NO257 NO258 NO259 PL261 ME262 PT263 RO264 SE265 SE266 SK267 SM268 CH269 CZ270 TR271 UA272 RU273 MK274 LV275 EE276 LT277 SI278 RS279
        AI301 US303 AG304 AG305 NL306 AW307 BS308 BS309 BM310 BS311 BZ312 BB314 CA316 KY319 CR321 CU323 DM325 DO327 GP329 GD330 GL331 GT332 HN334 HT336 US338 JM339
        KN341 LC343 MX345 MQ347 MS348 NI350 PA351 PA352 PA353 PA354 PA355 PA356 PA357 US358 SV359 PM361 TT362 TC364 US366 US367 US368 US369 PA370 PA371 PA372 PA373 PA374
        VC375 VC376 VC377 VG378 VI379
        AF401 SA403 BD405 BH408 BT410 CN412 CN413 CN414 TW416 LK417 IN419 IR422 AZ423 IQ425 IL428 JP431 JP432 TM434 KZ436 UZ437 JO438 KR440 KR441 PS443 KP445 KW447 LB450
        KG451 MO453 MV455 MN457 NP459 OM461 PK463 QA466 SY468 AE470 AE471 TJ472 YE473 YE475 HK477 BA478
        TF501 AU503 MM506 BN508 FM510 PW511 NZ512 KH514 KH515 CX516 CK518 FJ520 CC523 ID525 KI529 LA531 MY533 MP536 MH538 NC540 NU542 NR544 PF546 PH548 TL550 PG553 PN555
        SB557 AS559 WS561 SG563 SG564 SG565 SG566 TH567 TO570 TV572 VN574 VU576 VU577 WF578
        ZA601 AO603 DZ605 TF607 SH608 BI609 BJ610 BW611 CF612 CM613 CG615 KM616 CV617 TF618 CI619 KM620 DJ621 EG622 ET624 ER625 GA626 GH627 GM629 GW630 GQ631 GN632 BF633
        KE634 TF635 LR636 LR637 SS638 LY642 LS644 MU645 MG647 ML649 MZ650 MR654 MW655 NE656 NG657 NA659 RE660 RW661 SD662 SN663 SC664 SH665 SO666 SL667 ST668 SZ669 TD670
        TG671 TN672 TZ674 UG675 CD676 TZ677 ZM678 ZW679
        AR701 BR710 BO720 CL725 CO730 EC735 FK740 GF745 GY750 PY755 PE760 SR765 UY770 VE775
    """.trim().split(Regex("\\s+")).associate { it.substring(2).toInt() to it.substring(0, 2) }
}
