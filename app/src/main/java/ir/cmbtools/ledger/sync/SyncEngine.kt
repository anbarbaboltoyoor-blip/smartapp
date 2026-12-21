package ir.cmbtools.ledger.sync

import ir.cmbtools.ledger.billing.AutoBilling
import ir.cmbtools.ledger.core.AppSettings
import ir.cmbtools.ledger.core.InvoiceStatus
import ir.cmbtools.ledger.core.Money
import ir.cmbtools.ledger.core.OverdueRules
import ir.cmbtools.ledger.core.PanelSyncRules
import ir.cmbtools.ledger.core.PanelCustomerNames
import ir.cmbtools.ledger.core.Prefs
import ir.cmbtools.ledger.data.CustomerDao
import ir.cmbtools.ledger.data.InvoiceDao
import ir.cmbtools.ledger.data.LedgerDao
import ir.cmbtools.ledger.data.PanelAccount
import ir.cmbtools.ledger.data.PanelConfig
import ir.cmbtools.ledger.data.PanelDao
import ir.cmbtools.ledger.data.PaymentDao
import ir.cmbtools.ledger.panel.PanelClient
import ir.cmbtools.ledger.panel.PanelException
import ir.cmbtools.ledger.panel.PanelService
import ir.cmbtools.ledger.panel.PanelUserDto
import ir.cmbtools.ledger.sms.SmsSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** خروجی یک دور همگام‌سازی، برای نمایش خلاصه در UI و لاگ */
data class SyncReport(
    val total: Int = 0,
    val linked: Int = 0,
    val newUsers: Int = 0,
    val renewals: Int = 0,
    val invoicesIssued: Int = 0,
    val discountsCorrected: Int = 0,
    val smsSent: Int = 0,
    val customersCreated: Int = 0,
    val skipped: Int = 0,
    /** پیامک هشدار عدم واریزی (ساعت ۲۴) ارسال شد */
    val overdueWarned: Int = 0,
    /** اکانت به دلیل عدم واریزی غیرفعال شد (ساعت ۴۸) */
    val overdueDisabled: Int = 0,
    /** اکانتِ غیرفعالِ خودکار با ثبت پرداخت دوباره فعال شد */
    val overdueEnabledBack: Int = 0,
    val firstRun: Boolean = false,
    val panelVersion: String = "",
    val atMillis: Long = System.currentTimeMillis(),
    val problems: List<String> = emptyList()
) {
    val message: String
        get() = buildString {
            if (firstRun) {
                append("نخستین همگام‌سازی انجام شد؛ وضعیت ")
                append(Money.toPersian(total.toString()))
                append(" کاربر پنل ثبت شد")
                if (customersCreated > 0) {
                    append(" و ").append(Money.toPersian(customersCreated.toString())).append(" مشتری متصل شد")
                }
                if (invoicesIssued > 0) {
                    append(" • ").append(Money.toPersian(invoicesIssued.toString())).append(" فاکتور برای اکانت‌های دارای پسوند تخفیف")
                }
                if (discountsCorrected > 0) {
                    append(" • تخفیف ").append(Money.toPersian(discountsCorrected.toString())).append(" فاکتور اصلاح شد")
                }
                append(" (برای کاربران قبلیِ بدون پسوند تخفیف فاکتور صادر نمی‌شود).")
                return@buildString
            }
            append(Money.toPersian(total.toString())).append(" کاربر بررسی شد")
            if (newUsers > 0) append(" • ").append(Money.toPersian(newUsers.toString())).append(" جدید")
            if (renewals > 0) append(" • ").append(Money.toPersian(renewals.toString())).append(" تمدید")
            if (invoicesIssued > 0) append(" • ").append(Money.toPersian(invoicesIssued.toString())).append(" فاکتور")
            if (discountsCorrected > 0) append(" • تخفیف ").append(Money.toPersian(discountsCorrected.toString())).append(" فاکتور اصلاح شد")
            if (customersCreated > 0) append(" • ").append(Money.toPersian(customersCreated.toString())).append(" مشتری متصل")
            if (smsSent > 0) append(" • ").append(Money.toPersian(smsSent.toString())).append(" پیامک")
            if (overdueWarned > 0) append(" • ").append(Money.toPersian(overdueWarned.toString())).append(" هشدار عدم واریزی")
            if (overdueDisabled > 0) append(" • ").append(Money.toPersian(overdueDisabled.toString())).append(" اکانت غیرفعال شد")
            if (overdueEnabledBack > 0) append(" • ").append(Money.toPersian(overdueEnabledBack.toString())).append(" اکانت با واریزی فعال شد")
            if (skipped > 0) append(" • ").append(Money.toPersian(skipped.toString())).append(" رد شد")
        }
}

/**
 * همگام‌سازی هوشمند پنل:
 *  ۱) کاربران پنل را می‌خواند و به مشتری محلی وصل می‌کند.
 *  ۲) کاربر تازه را تشخیص می‌دهد و (اگر روشن باشد) برایش فاکتور می‌سازد.
 *  ۳) تمدید را از روی «ریست شدن روز و حجم» تشخیص می‌دهد (پاک شدن start_date،
 *     جلو رفتن تاریخ شروع/انقضا، یا ریست هم‌زمان مصرف و بسته) و فاکتور تمدید می‌سازد.
 *  ۴) فاکتور را بلافاصله با پیامک برای شمارهٔ ثبت‌شده می‌فرستد.
 *
 * ضد تکرار:
 *  - اولین همگام‌سازی کاربران عادی فقط «خط پایه» می‌سازد؛ پسوند تخفیف `/عدد` سیگنال صریح صدور فاکتور اولیه است.
 *  - برای هر اکانت، فاکتور اولیه با UUID کنترل می‌شود تا دوباره صادر نشود.
 *  - هر انقضای مشخص فقط یک بار فاکتور تمدید می‌گیرد (`lastInvoicedExpireEpochDay`).
 */
class SyncEngine(
    private val client: PanelClient,
    private val panelService: PanelService,
    private val panelDao: PanelDao,
    private val customerDao: CustomerDao,
    private val billing: AutoBilling,
    private val prefs: Prefs,
    private val invoiceDao: InvoiceDao,
    private val paymentDao: PaymentDao,
    private val ledgerDao: LedgerDao,
    private val smsSender: SmsSender
) {

    private val syncMutex = Mutex()

    suspend fun sync(allowInvoicing: Boolean = true): SyncReport =
        syncMutex.withLock { syncInternal(allowInvoicing) }

    private suspend fun syncInternal(allowInvoicing: Boolean): SyncReport {
        val config = panelDao.config() ?: PanelConfig()
        if (!config.isConfigured) {
            throw PanelException(
                "اتصال پنل تنظیم نشده است. در تنظیمات، «آدرس پنل» (همان آدرس مرورگر) و «کلید API» را وارد کنید.",
                PanelException.Kind.NOT_CONFIGURED
            )
        }

        val (initialUsers, meta) = client.fetchUsers()
        var users = initialUsers
        // پایهٔ لینک اشتراک، مستقل از مسیر ادمین است:
        // اول مقدار ذخیره‌شده در تنظیمات پنل، بعد مقدار خودِ پنل (link_domains)، بعد مقدار قدیمی.
        val linkBase = ir.cmbtools.ledger.panel.PanelUrl.normalizeLinkBase(
            config.subscriptionBase.ifBlank {
                meta.linkDomains.firstOrNull()?.base ?: prefs.current.fallbackSubscriptionBase
            }
        )
        val settings = prefs.current
        val firstRun = config.baselineAtMillis == 0L
        var known = panelDao.allAccounts().associateBy { it.panelUserUuid }

        var linked = 0
        var newUsers = 0
        var renewals = 0
        var issued = 0
        var sms = 0
        var createdCustomers = 0
        var skipped = 0
        val problems = mutableListOf<String>()

        // هر تمدید خودکاری که همین دور برایش فاکتور صادر شد از صدور دوباره در حلقهٔ sync عادی مستثناست.
        val renewalInvoicedThisSync = mutableSetOf<String>()
        val renewalInvoicedAtThisSync = mutableMapOf<String, Long>()
        val renewalReportedThisSync = mutableSetOf<String>()
        var discountsCorrected = 0

        // Renew only accounts explicitly opted in, and only after a successful panel read.
        // After a successful renewal, refresh users before normal sync so old expiry data cannot
        // trigger a second invoice in this same pass.
        var panelRenewed = false
        if (!firstRun && allowInvoicing) {
            for (u in users) {
                val old = known[u.uuid] ?: continue
                if (!old.autoRenewEnabled || old.customerId <= 0 || !u.enable) continue
                // بازخوانی تازه: اگر فرمان پیامکی/دکمه همین حوالی این اکانت را تمدید کرده
                // باشد، از نشانِ کهنهٔ snapshot استفاده نشود (جلوگیری از فاکتور تکراری)
                val freshOld = panelDao.byPanelUuid(u.uuid) ?: old
                // محدودیت ۲۴ ساعتهٔ تمدید — همان قاعدهٔ فرمان پیامکی و دکمهٔ اپ:
                // بدون این، حلقهٔ «حجم تمام‌شده» در هر همگام‌سازی دوباره تمدید و فاکتور می‌ساخت.
                if (PanelSyncRules.renewalCooldownRemainingMillis(
                        maxOf(freshOld.lastRenewedAtMillis, freshOld.lastInvoicedRenewalAtMillis),
                        System.currentTimeMillis()
                    ) > 0L
                ) continue
                val quotaEnded = u.usageLimitGb > 0.0 && u.currentUsageGb >= u.usageLimitGb
                val daysEnded = u.packageDays > 0 &&
                    (u.remainingDaysOrComputed <= 0 || u.statusOrComputed.equals("expired", ignoreCase = true))
                if (!quotaEnded && !daysEnded) continue

                val gb = u.usageLimitGb.takeIf { it > 0.0 } ?: old.gb
                val days = u.packageDays.takeIf { it > 0 } ?: old.days
                val price = billing.priceFor(gb, days)
                if (gb <= 0.0 || days <= 0 || price == null || old.customerId <= 0) {
                    skipped++
                    problems += "تمدید خودکار ${u.name}: بسته یا قیمت معتبر برای ${gb} گیگ / ${days} روز پیدا نشد"
                    continue
                }

                val previousInvoicedAt = freshOld.lastInvoicedRenewalAtMillis
                val provision = runCatching { panelService.renew(u.uuid, gb, days) }.getOrElse { error ->
                    skipped++
                    problems += "تمدید خودکار ${u.name} انجام نشد: ${error.message ?: "خطای پنل"}"
                    null
                } ?: continue

                panelRenewed = true
                renewals++
                renewalReportedThisSync += u.uuid
                val adminReport = billing.sendRenewalReport(
                    customerId = old.customerId,
                    packageName = price.name,
                    gb = gb,
                    days = days,
                    customerNameFallback = u.name
                )
                if (adminReport != null && !adminReport.ok) {
                    problems += "${u.name}: پیامک گزارش تمدید به مدیر ارسال نشد: ${adminReport.message}"
                }
                val invoice = runCatching {
                    billing.invoiceRenewal(
                        customerId = old.customerId,
                        panelUuid = u.uuid,
                        subscriptionUrl = provision.subscriptionUrl,
                        gb = gb,
                        days = days,
                        packageName = price.name,
                        priceRial = price.priceRial,
                        planId = price.planId
                    )
                }.getOrElse { error ->
                    skipped++
                    problems += "اکانت ${u.name} تمدید شد، اما صدور فاکتور خودکار ناموفق بود: ${error.message ?: "خطای داخلی"}"
                    null
                }
                if (invoice != null && invoice.ok) {
                    issued++
                    val renewalAt = System.currentTimeMillis()
                    renewalInvoicedThisSync += u.uuid
                    renewalInvoicedAtThisSync[u.uuid] = renewalAt
                    if (invoice.smsSent) sms++
                } else if (invoice != null) {
                    // فاکتوری ساخته نشده؛ نشان را باز می‌کنیم تا همگام‌سازی بعدی دوباره تلاش کند
                    runCatching { panelService.rearmRenewalInvoiced(u.uuid, previousInvoicedAt) }
                    skipped++
                    problems += "اکانت ${u.name} تمدید شد، اما فاکتور صادر نشد: ${invoice.message}"
                }
            }
        }
        if (panelRenewed) {
            val refreshed = client.fetchUsers()
            users = refreshed.first
            known = panelDao.allAccounts().associateBy { it.panelUserUuid }
        }

        for (u in users) {
            val snapshotOld = known[u.uuid]
            val localOld = panelDao.byPanelUuid(u.uuid)
            // Prefer the latest local row so concurrent UI/SMS creations or renewals are not
            // mistaken for external events and are not inserted a second time.
            val old = localOld ?: snapshotOld
            val wasCreatedLocallyAfterSnapshot = snapshotOld == null && localOld != null
            val panelName = PanelCustomerNames.discountSuffix(u.name)
            val resolvedCustomerId = resolveCustomerId(u.comment, panelName.customerName)
            val ambiguousName = resolvedCustomerId <= 0 && billing.exactNameMatches(u.name).size > 1
            var customerId = PanelCustomerNames.chooseCustomerId(
                resolvedId = resolvedCustomerId,
                previousId = old?.customerId ?: 0L,
                ambiguousName = ambiguousName
            )
            if (ambiguousName) problems += "${u.name}: چند مشتری با این نام وجود دارد؛ برای جلوگیری از صدور فاکتور اشتباه، اتصال انجام نشد. شمارهٔ مشتری را در یادداشت پنل وارد کنید."

            // کاربر پنل که مشتری محلی ندارد: اگر «ساخت خودکار مشتری» روشن باشد، همین‌جا
            // ساخته می‌شود — حتی وقتی فاکتور خودکار خاموش است. قبلاً فقط داخل مسیر
            // صدور فاکتور ساخته می‌شد و کاربر نتیجه می‌گرفت «همگام‌سازی چیزی نمی‌سازد».
            if (customerId <= 0 && settings.autoCreateCustomerFromPanel) {
                val made = runCatching { billing.resolveOrCreateCustomer(panelName.customerName, u.comment) }.getOrNull()
                if (made != null) {
                    customerId = made.id
                    createdCustomers++
                }
            }

            // در نسخه‌های ۱۱–۱۳ فیلد expire_date وجود ندارد؛ از start_date + package_days حساب می‌شود
            val newExpire = u.expireEpochDay
            val oldExpire = old?.expireEpochDay ?: 0L
            var lastInvoicedExpire = old?.lastInvoicedExpireEpochDay ?: 0L
            val newStart = PanelClient.parseEpochDay(u.startDate)

            val isNewUser = old == null
            // «تمدید» = ریست شدن روز و حجم. همهٔ نشانه‌ها (پاک شدن start_date، جلو رفتن
            // تاریخ شروع/انقضا، و ریست هم‌زمان مصرف و بسته) به PanelSyncRules داده می‌شود.
            val renewed = !isNewUser && PanelSyncRules.isRenewal(
                oldExpireEpochDay = oldExpire,
                newExpireEpochDay = newExpire,
                oldUsageGb = old?.usageGb ?: 0.0,
                newUsageGb = u.currentUsageGb,
                oldStartEpochDay = old?.startEpochDay ?: 0L,
                newStartEpochDay = newStart,
                oldDays = old?.days ?: 0,
                newDays = u.packageDays,
                oldRemainingDays = old?.remainingDays ?: 0,
                newRemainingDays = u.remainingDaysOrComputed,
                oldLimitGb = old?.gb ?: 0.0,
                newLimitGb = u.usageLimitGb,
                oldNotStarted = (old?.startEpochDay ?: 0L) == 0L,
                newNotStarted = u.notStarted
            )
            // بازخوانی تازهٔ نشان‌ها پیش از تصمیم صدور: اگر فرمان پیامکی/دکمهٔ اپ همین حوالی
            // نشان را ثبت کرده باشد، خواندنِ کهنه نباید باعث فاکتور تکراری شود.
            val freshMarkers = panelDao.byPanelUuid(u.uuid) ?: old
            // فقط «فقطِ واقعی»: فاکتورِ ناموفقِ قبلی دوباره امتحان می‌شود — نه نشانِ کاذبِ
            // چنددقیقه‌ای که بدون فاکتور جلو رفته باشد (آن فاکتورِ تکراریِ ۱۲:۴۱ را می‌ساخت)
            val pendingRenewal = freshMarkers != null && PanelSyncRules.pendingRenewalDue(
                freshMarkers.lastRenewedAtMillis,
                freshMarkers.lastInvoicedRenewalAtMillis
            )
            // زمان آخرین تمدید برای نمایش در کارت اکانت و اتصال به فاکتور موفق.
            val renewedAt = renewalInvoicedAtThisSync[u.uuid]
                ?: if (renewed) System.currentTimeMillis() else (old?.lastRenewedAtMillis ?: 0L)
            val renewalReportedByConcurrentLocalAction = renewed && old != null &&
                (panelDao.byPanelUuid(u.uuid)?.lastRenewedAtMillis ?: 0L) > old.lastRenewedAtMillis
            // گزارشِ تمدید فقط وقتی محدودیت تمام شده باشد — پرشِ ناشی از همان تمدیدِ
            // چند دقیقه پیشِ فرمان پیامکی، گزارشِ تکراری برای مدیر نمی‌فرستد
            val reportCooldownOpen = PanelSyncRules.renewalCooldownRemainingMillis(
                maxOf(
                    freshMarkers?.lastRenewedAtMillis ?: 0L,
                    freshMarkers?.lastInvoicedRenewalAtMillis ?: 0L
                ),
                System.currentTimeMillis()
            ) <= 0L
            if (renewed && reportCooldownOpen &&
                u.uuid !in renewalReportedThisSync && !renewalReportedByConcurrentLocalAction) {
                renewalReportedThisSync += u.uuid
                val reportPackage = runCatching {
                    billing.priceFor(u.usageLimitGb, u.packageDays)?.name.orEmpty()
                }.getOrDefault("")
                val adminReport = billing.sendRenewalReport(
                    customerId = customerId,
                    packageName = reportPackage,
                    gb = u.usageLimitGb,
                    days = u.packageDays,
                    customerNameFallback = panelName.customerName
                )
                if (adminReport != null && !adminReport.ok) {
                    problems += "${panelName.customerName}: پیامک گزارش تمدید به مدیر ارسال نشد: ${adminReport.message}"
                }
            }
            var initialInvoice = billing.initialInvoiceForPanelUser(u.uuid)
            val existingInitialInvoice = initialInvoice
            if (allowInvoicing && existingInitialInvoice != null && panelName.hasSuffix && panelName.discountRial != null &&
                panelName.discountRial > existingInitialInvoice.discountRial
            ) {
                val previousDiscountRial = existingInitialInvoice.discountRial
                runCatching {
                    billing.applyPanelInitialDiscount(existingInitialInvoice.id, panelName.discountRial)
                }.onSuccess { corrected ->
                    if (corrected != null && corrected.discountRial > previousDiscountRial) {
                        discountsCorrected++
                        initialInvoice = corrected
                        if (settings.autoSmsOnInvoice) {
                            val smsResult = billing.sendInvoiceSms(corrected.id)
                            if (smsResult.smsSent) sms++
                            else problems += "${u.name}: تخفیف فاکتور اصلاح شد، اما پیامک اصلاح‌شده ارسال نشد: ${smsResult.message}"
                        }
                    }
                }.onFailure { error ->
                    problems += "${u.name}: تخفیف فاکتور قبلی اعمال نشد: ${error.message ?: "فاکتور پرداخت‌شده یا خطای داخلی"}"
                }
            }
            val hasInitialInvoice = initialInvoice != null
            val shouldInvoiceNew = PanelCustomerNames.shouldInvoiceInitialAccount(
                autoInvoiceEnabled = settings.autoInvoiceOnNewAccount,
                firstSync = firstRun,
                wasKnownBefore = !isNewUser,
                alreadyHasInvoice = hasInitialInvoice,
                hasDiscountSuffix = panelName.hasSuffix,
                invoiceSuppressed = old?.initialInvoiceSuppressed ?: false
            )

            if (firstRun && !shouldInvoiceNew) {
                // خط پایه: کاربران عادی فقط ثبت وضعیت می‌شوند؛ پسوند تخفیف سیگنال صریح صدور است.
            } else if (allowInvoicing) {
                if (isNewUser) newUsers++
                if (renewed) renewals++

                val renewalNeedsInvoice = PanelSyncRules.renewalInvoiceDue(
                    renewed = renewed,
                    pendingRenewal = pendingRenewal,
                    lastRenewedAtMillis = freshMarkers?.lastRenewedAtMillis ?: 0L,
                    nowMillis = System.currentTimeMillis(),
                    lastInvoicedAtMillis = freshMarkers?.lastInvoicedRenewalAtMillis ?: 0L
                ) && u.uuid !in renewalInvoicedThisSync
                val shouldInvoiceRenew = renewalNeedsInvoice && !shouldInvoiceNew
                if (shouldInvoiceNew || shouldInvoiceRenew) {
                    // ۱) مشتری: پیش‌تر در همین دور حل/ساخته شده است
                    if (customerId <= 0) {
                        skipped++
                        if (!ambiguousName) problems += "${u.name}: مشتری متناظر پیدا نشد"
                    } else {
                        // ۲) قیمت: بستهٔ تعریف‌شده یا قیمت هر گیگ
                        val priced = runCatching { billing.priceFor(u.usageLimitGb, u.packageDays) }.getOrNull()
                        if (priced == null) {
                            skipped++
                            problems += "${u.name}: بستهٔ ${formatGb(u.usageLimitGb)} گیگ / ${u.packageDays} روز قیمت‌گذاری نشده"
                        } else {
                            val subUrl = client.subscriptionUrl(u.uuid, linkBase)
                            val result = runCatching {
                                if (shouldInvoiceNew && panelName.hasSuffix && panelName.discountRial == null) {
                                    error("پسوند تخفیف پس از / نامعتبر یا بیش از حد بزرگ است؛ فاکتور بدون تخفیف صادر نشد")
                                }
                                if (shouldInvoiceRenew) {
                                    billing.invoiceRenewal(
                                        customerId = customerId,
                                        panelUuid = u.uuid,
                                        subscriptionUrl = subUrl,
                                        gb = u.usageLimitGb,
                                        days = u.packageDays,
                                        packageName = priced.name,
                                        priceRial = priced.priceRial,
                                        planId = priced.planId
                                    )
                                } else {
                                    billing.invoiceNewAccount(
                                        customerId = customerId,
                                        panelUuid = u.uuid,
                                        subscriptionUrl = subUrl,
                                        gb = u.usageLimitGb,
                                        days = u.packageDays,
                                        packageName = priced.name,
                                        priceRial = priced.priceRial,
                                        planId = priced.planId,
                                        discountRial = if (shouldInvoiceNew) panelName.discountRial ?: 0L else 0L
                                    )
                                }
                            }.getOrElse { e ->
                                problems += "${u.name}: ${e.message ?: "خطای صدور فاکتور"}"
                                null
                            }

                            if (result != null && result.ok) {
                                issued++
                                if (result.smsSent) sms++
                                else if (settings.autoSmsOnInvoice) problems += "${u.name}: ${result.message}"
                                // فقط وقتی خودِ فاکتورِ تمدید صادر شده باشد نشان زده می‌شود —
                                // نه وقتی فاکتورِ «اکانت جدید» جایگزین شده باشد
                                if (shouldInvoiceRenew) {
                                    lastInvoicedExpire = newExpire
                                    renewalInvoicedThisSync += u.uuid
                                    renewalInvoicedAtThisSync[u.uuid] = renewedAt
                                }
                            } else if (result != null) {
                                skipped++
                                problems += "${u.name}: ${result.message}"
                            } else {
                                skipped++
                            }
                        }
                    }
                }
            }

            // اگر تلاش فوری پیامک فاکتور شکست خورده باشد، در همگام‌سازی بعدی دوباره امتحان می‌شود؛
            // صف خروجی فاصلهٔ ۳۰ دقیقه‌ای دارد و پیامک‌های موفق را تکرار نمی‌کند.
            val smsRetries = runCatching { billing.retryPendingInvoiceSms(u.uuid) }
                .getOrElse { e ->
                    problems += "${u.name}: تلاش دوبارهٔ پیامک ناموفق بود: ${e.message ?: "خطای نامشخص"}"
                    emptyList()
                }
            smsRetries.forEach { retry ->
                if (retry.smsSent) sms++
                else if (retry.message.isNotBlank()) problems += "${u.name}: ${retry.message}"
            }

            if (customerId > 0) linked++

            // بازخوانی تازه پیش از نوشتن: نشان‌ها با mergeMarker فقط جلو می‌روند تا
            // upsertِ همزمانِ قدیمی، نشانِ فرمانِ پیامکی را به عقب برنگرداند
            val freshAtWrite = panelDao.byPanelUuid(u.uuid)
            panelDao.upsertAccount(
                PanelAccount(
                    id = old?.id ?: 0,
                    panelId = old?.panelId ?: 1,
                    customerId = customerId,
                    panelUserUuid = u.uuid,
                    name = u.name,
                    gb = u.usageLimitGb,
                    days = u.packageDays,
                    remainingDays = u.remainingDaysOrComputed,
                    startEpochDay = newStart,
                    expireEpochDay = newExpire,
                    usageGb = u.currentUsageGb,
                    enabled = u.enable,
                    status = u.statusOrComputed,
                    subscriptionUrl = client.subscriptionUrl(u.uuid, linkBase),
                    prevExpireEpochDay = oldExpire,
                    lastInvoicedExpireEpochDay = lastInvoicedExpire,
                    // فقط وقتی فاکتورِ تمدید در همین sync صادر شده نشان جلو می‌رود؛
                    // وگرنه «پرشِ بدونِ فاکتور» pending کاذب می‌ساخت و sync بعدی تکراری می‌زد
                    lastRenewedAtMillis = PanelSyncRules.mergeMarker(
                        freshAtWrite?.lastRenewedAtMillis ?: 0L,
                        renewalInvoicedAtThisSync[u.uuid]
                            ?: (freshAtWrite?.lastRenewedAtMillis ?: 0L)),
                    lastInvoicedRenewalAtMillis = PanelSyncRules.mergeMarker(
                        freshAtWrite?.lastInvoicedRenewalAtMillis ?: 0L,
                        renewalInvoicedAtThisSync[u.uuid]
                            ?: (old?.lastInvoicedRenewalAtMillis ?: 0L)),
                    autoRenewEnabled = old?.autoRenewEnabled ?: false,
                    initialInvoiceSuppressed = old?.initialInvoiceSuppressed ?: false,
                    overdueDisabledAtMillis = old?.overdueDisabledAtMillis ?: 0L
                )
            )

            // Account creation outside the app is reported once when first observed after baseline.
            // Existing accounts on the very first sync are deliberately not reported as new.
            if (isNewUser && !firstRun && !wasCreatedLocallyAfterSnapshot) {
                val reportPackage = runCatching {
                    billing.priceFor(u.usageLimitGb, u.packageDays)?.name.orEmpty()
                }.getOrDefault("")
                val report = billing.sendNewAccountReport(
                    customerId = customerId,
                    packageName = reportPackage,
                    gb = u.usageLimitGb,
                    days = u.packageDays,
                    customerNameFallback = panelName.customerName
                )
                if (report != null && !report.ok) {
                    problems += "${panelName.customerName}: پیامک گزارش ساخت کاربر به مدیر ارسال نشد: ${report.message}"
                }
            }
        }

        // ── قاعدهٔ عدم واریزی: هشدار ساعت ۲۴، غیرفعال‌سازی ساعت ۴۸، فعال‌سازی با پرداخت ──
        var overdueWarned = 0
        var overdueDisabled = 0
        var overdueEnabledBack = 0
        if (!firstRun && allowInvoicing) {
            try {
                val overdue = enforceOverdue(settings, problems)
                overdueWarned = overdue.first
                overdueDisabled = overdue.second
                overdueEnabledBack = overdue.third
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                problems += "بررسی عدم واریزی انجام نشد: ${e.message ?: "خطای نامشخص"}"
            }
        }

        panelDao.saveConfig(
            config.copy(
                lastSyncAt = System.currentTimeMillis(),
                baselineAtMillis = if (firstRun) System.currentTimeMillis() else config.baselineAtMillis
            )
        )

        return SyncReport(
            total = users.size,
            linked = linked,
            newUsers = newUsers,
            renewals = renewals,
            invoicesIssued = issued,
            discountsCorrected = discountsCorrected,
            smsSent = sms,
            customersCreated = createdCustomers,
            skipped = skipped,
            overdueWarned = overdueWarned,
            overdueDisabled = overdueDisabled,
            overdueEnabledBack = overdueEnabledBack,
            firstRun = firstRun,
            panelVersion = config.panelVersion,
            problems = problems
        )
    }

    /**
     * قاعدهٔ عدم واریزی (پاسخ به «هر فاکتوری که پرداخت نشود»):
     *  ۱) اکانتی که همین قاعده خودکار غیرفعالش کرده و مشتری بعداً پرداخت ثبت کرده → فعال‌سازی + پیامک
     *  ۲) فاکتور بازِ متصل به اکانت پنل → پیامک هشدار ساعت ۲۴؛ ۲۴ ساعت بعد از هشدار → غیرفعال‌سازی + پیامک
     *  ۳) هر پرداختِ تازه روی فاکتور، چرخهٔ شمارش را از لحظهٔ پرداخت آغاز می‌کند
     *
     * خطاها در `problems` ثبت می‌شوند و اجرا در دور بعد تکرار می‌شود؛
     * نشانگرها فقط پس از موفقیت ثبت می‌شوند تا پیامک تکراری یا از‌دست‌رفته پیش نیاید.
     */
    private suspend fun enforceOverdue(
        settings: AppSettings,
        problems: MutableList<String>
    ): Triple<Int, Int, Int> {
        var warned = 0
        var disabled = 0
        var enabledBack = 0
        val now = System.currentTimeMillis()
        // جلوگیری از پیامک تکراریِ فعال‌سازی مجدد برای مشتریِ چنداکانتی
        val reEnabledCustomerIds = mutableSetOf<Long>()

        // ۱) فعال‌سازی مجدد پس از پرداخت
        for (account in panelDao.allAccounts()) {
            if (account.overdueDisabledAtMillis <= 0L || account.enabled) continue
            val paidSince = paymentDao.countSince(account.customerId, account.overdueDisabledAtMillis) > 0
            // یا پرداخت رسیده، یا مشتری اصلاً بدهکارِ خالص نیست (قطعِ اشتباهِ قبلی) → فعال مجدد
            if (!paidSince && OverdueRules.eligibleForOverdue(ledgerDao.balance(account.customerId))) continue
            try {
                panelService.setEnabled(account.panelUserUuid, true)
                panelDao.upsertAccount(
                    (panelDao.byPanelUuid(account.panelUserUuid) ?: account)
                        .copy(enabled = true, overdueDisabledAtMillis = 0L)
                )
                enabledBack++
                val phone = customerDao.byId(account.customerId)?.phone.orEmpty()
                // فقط پس از پرداختِ واقعی پیامک «واریزی ثبت شد» می‌رود (قطعِ اشتباه بی‌پیامک جبران می‌شود)
                // چند اکانت از یک مشتری همزمان فعال شوند → فقط یک پیامک
                if (phone.isNotBlank() && paidSince && reEnabledCustomerIds.add(account.customerId)) {
                    val sent = smsSender.send(settings, phone, OverdueRules.ENABLED_SMS, customerId = account.customerId)
                    if (!sent.ok) {
                        problems += "${account.name}: پیامک فعال‌سازی مجدد ارسال نشد: ${sent.message}"
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                problems += "${account.name}: فعال‌سازی مجدد انجام نشد: ${e.message ?: "خطای پنل"}"
            }
        }

        // ۲) هشدار و غیرفعال‌سازی بر اساس ماندهٔ خالص حسابِ مشتری (سطحِ مشتری، نه هر فاکتور):
        //    «پس از صدور فاکتور، اگر ماندهٔ مشتری مثبت (بدهکار) ماند → هشدار؛
        //     ۲۴ ساعت بعد از هشدار → قطع.» بستانکار/بی‌مانده هرگز پیامک نمی‌گیرد.
        val accountsByCustomer = panelDao.allAccounts().groupBy { it.customerId }
        for ((customerId, customerAccounts) in accountsByCustomer) {
            if (customerId <= 0) continue
            val customerInvoices = invoiceDao.allForCustomer(customerId).filter {
                it.status != InvoiceStatus.VOID
            }
            if (customerInvoices.isEmpty()) continue

            // لنگرِ چرخه: تازه‌ترین فاکتورِ مشتری (زمان صدور) + نشانِ هشدارِ ثبت‌شده
            val carrier = customerInvoices.maxByOrNull { it.issuedAtMillis } ?: continue
            var base = OverdueRules.baseOf(carrier.overdueBaseMillis, carrier.issuedAtMillis)
            var warnedAt = customerInvoices.maxOf { it.overdueWarnedAtMillis }

            // نشان‌های کهنهٔ فاکتورهای دیگر → یک‌جا روی فاکتورِ لنگر نرمال می‌شوند
            if (customerInvoices.any { it.id != carrier.id && (it.overdueBaseMillis > 0L || it.overdueWarnedAtMillis > 0L) }) {
                for (inv in customerInvoices) {
                    if (inv.id == carrier.id) continue
                    if (inv.overdueBaseMillis > 0L || inv.overdueWarnedAtMillis > 0L) {
                        invoiceDao.update(inv.copy(overdueBaseMillis = 0L, overdueWarnedAtMillis = 0L))
                    }
                }
                // نشان‌های خوانده‌شده روی فاکتورِ لنگر منتقل و ثبت می‌شوند
                invoiceDao.update(carrier.copy(overdueBaseMillis = base, overdueWarnedAtMillis = warnedAt))
            }

            // ماندهٔ خالص حساب: مثبت = بدهکار؛ بستانکار/بی‌مانده موضوعِ بدهی نیست
            if (!OverdueRules.eligibleForOverdue(ledgerDao.balance(customerId))) {
                // نشانِ هشدار پاک می‌شود تا با برگشتِ بدهکاری چرخهٔ تازه آغاز شود
                if (warnedAt > 0L) {
                    invoiceDao.update(carrier.copy(overdueWarnedAtMillis = 0L))
                    warnedAt = 0L
                }
                continue
            }

            // پرداختِ تازه → چرخهٔ نو از لحظهٔ پرداخت
            val latestPayment = paymentDao.latestPaymentSince(customerId, base)
            if (OverdueRules.paymentResetsCycle(latestPayment, base)) {
                base = latestPayment ?: base
                warnedAt = 0L
                invoiceDao.update(carrier.copy(overdueBaseMillis = base, overdueWarnedAtMillis = 0L))
            }

            val customer = customerDao.byId(customerId)
            val phone = customer?.phone.orEmpty()
            val warnEnabled = customer?.overdueWarnEnabled ?: true
            val disableEnabled = customer?.overdueDisableEnabled ?: true

            if (warnEnabled && OverdueRules.warningDue(base, warnedAt, now)) {
                if (phone.isBlank()) {
                    // شماره‌ای برای ارسال نیست؛ علامت می‌زنیم تا هر دور دوباره تلاش نشود
                    invoiceDao.update(carrier.copy(overdueWarnedAtMillis = now))
                    continue
                }
                val sent = smsSender.send(
                    settings, phone, OverdueRules.WARNING_SMS,
                    customerId = customerId
                )
                if (sent.ok) {
                    invoiceDao.update(carrier.copy(overdueWarnedAtMillis = now))
                    warnedAt = now
                    warned++
                } else {
                    problems += "مشتری ${customer?.name ?: customerId}: پیامک هشدار عدم واریزی ارسال نشد: ${sent.message}"
                }
                continue
            }

            // هشدار خاموشِ مشتری: غیرفعال‌سازی مستقیماً از ساعت ۴۸ چرخه
            val dueForDisable = disableEnabled && (
                OverdueRules.disableDue(warnedAt, now) ||
                    (!warnEnabled && OverdueRules.disableWithoutWarningDue(base, now))
                )
            if (dueForDisable) {
                // تمام اکانت‌های پنلِ این مشتری قطع می‌شوند؛ فقط یک پیامک اطلاع
                var anyDisabled = false
                for (account in customerAccounts) {
                    // فقط اکانتِ روشنِ بدون نشانِ غیرفعالیِ خودکارِ قبلی (کاربر دستی را دست نمی‌زنیم)
                    if (!account.enabled || account.overdueDisabledAtMillis > 0L) continue
                    try {
                        panelService.setEnabled(account.panelUserUuid, false)
                        panelDao.upsertAccount(
                            (panelDao.byPanelUuid(account.panelUserUuid) ?: account)
                                .copy(enabled = false, overdueDisabledAtMillis = now)
                        )
                        disabled++
                        anyDisabled = true
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (e: Exception) {
                        problems += "${account.name}: غیرفعال‌سازی خودکار انجام نشد: ${e.message ?: "خطای پنل"}"
                    }
                }
                if (anyDisabled && phone.isNotBlank()) {
                    val sent = smsSender.send(
                        settings, phone, OverdueRules.DISABLED_SMS,
                        customerId = customerId
                    )
                    if (!sent.ok) {
                        problems += "مشتری ${customer?.name ?: customerId}: پیامک اطلاع غیرفعال‌سازی ارسال نشد: ${sent.message}"
                    }
                }
            }
        }

        return Triple(warned, disabled, enabledBack)
    }

    /**
     * اتصال امن کاربر پنل: شناسهٔ اپ، شمارهٔ یادداشت، نام کامل دقیق، سپس شمارهٔ داخل نام.
     * تطبیق نام کوچک/پیشوند عمداً انجام نمی‌شود تا «رضا» با «رضا عباسی» یکی نشود.
     */
    suspend fun resolveCustomerId(comment: String?, name: String): Long {
        val idFromComment = billing.customerIdFromComment(comment)
        if (idFromComment > 0 && customerDao.byId(idFromComment) != null) return idFromComment

        val phoneFromComment = billing.phoneFromComment(comment)
        if (phoneFromComment.isNotBlank()) {
            billing.findCustomerByPhone(phoneFromComment)?.let { return it.id }
        }

        val exactIds = billing.exactNameMatches(name)
        if (exactIds.size == 1) return exactIds.single()

        val phoneFromName = billing.extractPhone(name)
        if (phoneFromName.isNotBlank()) billing.findCustomerByPhone(phoneFromName)?.let { return it.id }
        return 0
    }

    private fun formatGb(gb: Double): String =
        if (gb % 1.0 == 0.0) gb.toInt().toString() else gb.toString()

    /** برای تست/دیباگ: خلاصهٔ یک کاربر پنل */
    fun describe(u: PanelUserDto): String = "${u.name} • ${formatGb(u.usageLimitGb)} گیگ • ${u.packageDays} روز"
}
