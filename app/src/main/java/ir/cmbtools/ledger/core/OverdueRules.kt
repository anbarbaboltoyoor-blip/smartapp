package ir.cmbtools.ledger.core

/**
 * قاعدهٔ «عدم واریزی» — غیرفعال‌سازی اکانت پنل وقتی فاکتوری پرداخت نشود.
 *
 * چرخه (برای هر فاکتور دارای اکانت پنل):
 *  - ساعت ۲۴: پیامک هشدار («... تا ۲۴ ساعت دیگر غیرفعال خواهد شد»)
 *  - ۲۴ ساعت بعد از هشدار: غیرفعال‌سازی اکانت + پیامک اطلاع
 *  - با ثبت هر پرداخت: چرخه از نو آغاز می‌شود (شمارش از لحظهٔ پرداخت) و
 *    اگر اکانت به‌صورت خودکار غیرفعال شده بود، دوباره فعال + پیامک
 *
 * همهٔ توابع این شیء خالص و بدون وابستگی به پنل/پایگاه‌داده هستند تا تست‌پذیر بمانند.
 */
object OverdueRules {

    /** ساعت اول بدون واریزی → پیامک هشدار */
    const val WARN_AFTER_MILLIS = 24 * 60 * 60 * 1000L

    /** ۲۴ ساعت پس از هشدار (یا ۴۸ ساعت پس از آغاز چرخه) → غیرفعال‌سازی */
    const val DISABLE_AFTER_MILLIS = 24 * 60 * 60 * 1000L

    /** پیامک هشدار عدم واریزی (متن درخواستی) */
    const val WARNING_SMS =
        "مشتری عزیز، طی ۲۴ ساعت گذشته واریزی بابت فاکتور صادر شده نداشتید؛ " +
            "در صورت عدم واریزی، حساب شما تا ۲۴ ساعت دیگر غیرفعال خواهد شد."

    /** پیامک لحظهٔ غیرفعال‌سازی */
    const val DISABLED_SMS =
        "مشتری عزیز، به دلیل عدم واریزی، حساب شما غیرفعال شد."

    /** پیامک پس از ثبت پرداخت و فعال‌سازی مجدد */
    const val ENABLED_SMS =
        "مشتری عزیز، واریزی شما ثبت شد و حساب شما دوباره فعال شد."

    /** آغاز چرخهٔ شمارش: پرداختِ ثبت‌شده آن را جابه‌جا می‌کند، وگرنه زمان صدور فاکتور. */
    fun baseOf(overdueBaseMillis: Long, issuedAtMillis: Long): Long =
        if (overdueBaseMillis > 0L) overdueBaseMillis else issuedAtMillis

    /** ساعت ۲۴ چرخه رسیده و هنوز هشداری داده نشده است؟ */
    fun warningDue(baseMillis: Long, warnedAtMillis: Long, nowMillis: Long): Boolean =
        warnedAtMillis <= 0L && nowMillis - baseMillis >= WARN_AFTER_MILLIS

    /**
     * غیرفعال‌سازی فقط ۲۴ ساعت «پس از خودِ هشدار» — اگر هشداری ارسال نشده باشد
     * (مثلاً اپ مدتی باز نشده)، اول هشدار می‌رود و غیرفعال‌سازی به چرخهٔ بعد می‌افتد
     * تا وعدهٔ «۲۴ ساعت دیگر» در پیامک دروغ نباشد.
     */
    fun disableDue(warnedAtMillis: Long, nowMillis: Long): Boolean =
        warnedAtMillis > 0L && nowMillis - warnedAtMillis >= DISABLE_AFTER_MILLIS

    /**
     * پیامک هشدارِ تکراری: مشتری در پنجرهٔ ۲۴ ساعت اخیر هشداری گرفته است.
     * (هر مشتری در هر موج فقط یک پیامک، هرچند چند فاکتور باز همزمان داشته باشد.)
     */
    fun duplicateWarning(recentWarnedAtMillis: Long, nowMillis: Long): Boolean =
        recentWarnedAtMillis > 0L && nowMillis - recentWarnedAtMillis < WARN_AFTER_MILLIS

    /**
     * وقتی پیامک هشدار برای مشتری خاموش است: غیرفعال‌سازی ۴۸ ساعت پس از آغاز چرخه
     * (۲۴ ساعتِ هشدار + ۲۴ ساعتِ مهلت) تا زمان‌بندیِ قبلیِ قاعده حفظ شود.
     */
    fun disableWithoutWarningDue(baseMillis: Long, nowMillis: Long): Boolean =
        nowMillis - baseMillis >= WARN_AFTER_MILLIS + DISABLE_AFTER_MILLIS

    /**
     * آیا پرداختِ تازه باید چرخه را از نو آغاز کند؟
     * (پرداختِ جدیدتر از آغاز چرخهٔ فعلی → شمارش از لحظهٔ پرداخت، هشدار پاک می‌شود.)
     */
    fun paymentResetsCycle(latestPaymentAtMillis: Long?, baseMillis: Long): Boolean =
        latestPaymentAtMillis != null && latestPaymentAtMillis > baseMillis

    /**
     * مشمولِ هشدار/قطعِ «عدم واریزی» فقط بدهکارِ خالص است: ماندهٔ دفتر (بدهکار − بستانکار)
     * باید مثبت باشد. مشتریِ بستانکار یا بی‌مانده — هرچند فاکتورِ بازِ قدیمی داشته باشد —
     * نباید پیامک هشدار بگیرد. (گزارش باگ: پیامک قطع برای بستانکارها رفته بود.)
     */
    fun eligibleForOverdue(netBalanceRial: Long): Boolean = netBalanceRial > 0L
}
