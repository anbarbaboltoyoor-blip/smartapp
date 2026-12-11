package ir.cmbtools.ledger.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.cmbtools.ledger.core.Jalali
import ir.cmbtools.ledger.core.Money
import ir.cmbtools.ledger.ui.theme.AccentAmber
import ir.cmbtools.ledger.ui.theme.AccentGreen
import ir.cmbtools.ledger.ui.theme.AccentRed
import ir.cmbtools.ledger.ui.theme.TextMuted
import java.time.LocalDate

@Composable
fun MoneyText(amountRial: Long, color: Color? = null, bold: Boolean = false, withUnit: Boolean = true) {
    Text(
        text = Money.format(amountRial, withUnit = withUnit),
        color = color ?: MaterialTheme.colorScheme.onSurface,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        style = MaterialTheme.typography.bodyLarge
    )
}

/** افکت فشردن دکمه: مقیاس لحظه‌ای نرم — حس «زنده» بودن رابط */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 130),
        label = "pressScale"
    )
    return graphicsLayer(scaleX = scale, scaleY = scale)
}

/** اندازهٔ استاندارد دکمه‌های اپ — ارتفاع، گردی و فاصلهٔ یکسان */
object AppButtonDefaults {
    val Height = 50.dp
    val HeightCompact = 44.dp
    val Corner = 16.dp
}

enum class AppButtonStyle { PRIMARY, TONAL, OUTLINE, TEXT }

/**
 * دکمهٔ یکپارچهٔ اپ: همهٔ دکمه‌ها ارتفاع/گردی/فونت یکسان دارند و هنگام فشردن
 * مقیاس می‌شوند. `fullWidth` برای دکمه‌های پایین دیالوگ و فرم‌ها.
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: AppButtonStyle = AppButtonStyle.PRIMARY,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    fullWidth: Boolean = false,
    height: Dp = AppButtonDefaults.Height
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(AppButtonDefaults.Corner)
    val sizing = Modifier
        .height(height)
        .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
        .pressScale(interaction)
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    when (style) {
        AppButtonStyle.PRIMARY -> Button(
            onClick = onClick,
            modifier = modifier.then(sizing),
            enabled = enabled,
            shape = shape,
            interactionSource = interaction,
            colors = ButtonDefaults.buttonColors(),
            content = content
        )
        AppButtonStyle.TONAL -> Button(
            onClick = onClick,
            modifier = modifier.then(sizing),
            enabled = enabled,
            shape = shape,
            interactionSource = interaction,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            content = content
        )
        AppButtonStyle.OUTLINE -> OutlinedButton(
            onClick = onClick,
            modifier = modifier.then(sizing),
            enabled = enabled,
            shape = shape,
            interactionSource = interaction,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.primary
            ),
            content = content
        )
        AppButtonStyle.TEXT -> TextButton(
            onClick = onClick,
            modifier = modifier.then(sizing),
            enabled = enabled,
            shape = shape,
            interactionSource = interaction,
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.primary
            ),
            content = content
        )
    }
}

/** نسخهٔ عددی StatCard با شمارش متحرک (از صفر تا مقدار نهایی) */
@Composable
fun StatCard(
    title: String,
    value: Long,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    format: (Long) -> String = { Money.compact(it) }
) {
    val animated = remember { Animatable(0f) }
    LaunchedEffect(value) {
        animated.animateTo(
            targetValue = value.toFloat(),
            animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
        )
    }
    StatCard(
        title = title,
        value = format(animated.value.toLong()),
        modifier = modifier,
        accent = accent,
        subtitle = subtitle,
        onClick = onClick
    )
}

@Composable
fun StatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .heightIn(min = 108.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                title,
                color = TextMuted,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(7.dp))
            Text(
                value,
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = TextMuted,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    /**
     * برای صفحهٔ تنظیمات که هر سربرگ فقط بخش خودش را نشان می‌دهد.
     * وقتی `false` باشد هیچ‌چیز ساخته نمی‌شود (کارِ تَب مخفی هم اجرا نمی‌شود).
     */
    visible: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!visible) return
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun EmptyState(text: String, hint: String? = null, icon: ImageVector? = Icons.Rounded.Inbox) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (icon != null) {
            // آیکون تنفس‌دار: پالس ملایم برای حس «زنده» بودن حالت خالی
            val transition = rememberInfiniteTransition(label = "emptyState")
            val alpha by transition.animateFloat(
                initialValue = 0.38f,
                targetValue = 0.85f,
                animationSpec = infiniteRepeatable(
                    tween(1_700, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "alpha"
            )
            val scale by transition.animateFloat(
                initialValue = 0.94f,
                targetValue = 1.06f,
                animationSpec = infiniteRepeatable(
                    tween(1_700, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse
                ),
                label = "scale"
            )
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        this.alpha = alpha
                        scaleX = scale
                        scaleY = scale
                    },
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            )
            Spacer(Modifier.height(10.dp))
        }
        Text(text, color = TextMuted)
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, color = TextMuted, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun LabeledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    placeholder: String? = null,
    maxLines: Int = if (singleLine) 1 else 5,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it, color = TextMuted) } },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        maxLines = maxLines,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp)
    )
}

/**
 * فیلد مبلغ: ورودی با جداکنندهٔ سه‌رقمی و ارقام فارسی (ذخیره همیشه `Long` ریال).
 *
 * «۱۲٬۵۰۰٬۰۰۰» هم موقع تایپ دیده می‌شود و هم موقع نمایش؛ مقدار عددی خام برای
 * محاسبه استفاده می‌شود.
 */
@Composable
fun AmountField(
    label: String,
    valueRial: Long,
    onValueChangeRial: (Long) -> Unit,
    modifier: Modifier = Modifier,
    hint: String = "ریال"
) {
    fun render(v: Long): String = if (v == 0L) "" else Money.groupDigits(v.toString())
    var text by remember { mutableStateOf(render(valueRial)) }
    LaunchedEffect(valueRial) {
        val typed = Money.toLatinDigits(text).filter { it.isDigit() }.toLongOrNull() ?: 0L
        if (typed != valueRial) text = render(valueRial)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { input ->
            val digits = Money.toLatinDigits(input).filter { it.isDigit() }
            text = Money.groupDigits(digits)
            onValueChangeRial(digits.toLongOrNull() ?: 0L)
        },
        label = { Text(label) },
        suffix = { Text(hint, color = TextMuted, style = MaterialTheme.typography.labelMedium) },
        textStyle = MaterialTheme.typography.bodyLarge,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp)
    )
}

/**
 * کشویی انتخاب (Dropdown) که داخل دیالوگ هم مطمئن باز می‌شود.
 *
 * `ExposedDropdownMenuBox` وقتی داخل `AlertDialog` باشد در بعضی دستگاه‌ها باز نمی‌شد
 * (گرهٔ لمس با دیالوگ تداخل داشت). اینجا یک لایهٔ لمس روی فیلد گذاشته شده و
 * فهرست با `DropdownMenu` (Popup مستقل) نمایش داده می‌شود.
 */
@Composable
fun <T> DropdownField(
    label: String,
    items: List<T>,
    selected: T?,
    itemLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selected?.let(itemLabel) ?: "",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "باز کردن فهرست",
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            textStyle = MaterialTheme.typography.bodyLarge
        )
        // لایهٔ شفاف: هر لمس روی فیلد، فهرست را باز می‌کند
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(enabled = enabled) { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 220.dp, max = 420.dp)
        ) {
            if (items.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("موردی تعریف نشده", color = TextMuted) },
                    onClick = { expanded = false }
                )
            }
            items.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Text(
                            itemLabel(item),
                            fontWeight = if (item == selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (item == selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onSelect(item)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** انتخاب تاریخ شمسی */
@Composable
fun JalaliDateField(
    label: String,
    date: LocalDate,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = Jalali.format(date),
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
        // یک لایهٔ شفاف روی فیلد تا لمس، همیشه تقویم را باز کند
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { showDialog = true }
        )
        if (showDialog) {
            JalaliPickerDialog(
                initial = date,
                onDismiss = { showDialog = false },
                onPick = {
                    onChange(it)
                    showDialog = false
                }
            )
        }
    }
}

@Composable
fun JalaliPickerDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit
) {
    val j = Jalali.fromGregorian(initial)
    var year by remember { mutableStateOf(j.year) }
    var month by remember { mutableStateOf(j.month) }
    var day by remember { mutableStateOf(j.day) }

    val monthNames = (1..12).map { Jalali.monthName(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("انتخاب تاریخ") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { year -= 1 }) { Text("−", fontSize = 20.sp) }
                    Text(Money.toPersian(year.toString()), modifier = Modifier.padding(horizontal = 12.dp))
                    IconButton(onClick = { year += 1 }) { Text("+", fontSize = 18.sp) }
                    Spacer(Modifier.width(16.dp))
                    Text(Jalali.weekdayName(Jalali.JDate(year, month, day)), color = TextMuted)
                }
                Spacer(Modifier.height(8.dp))
                DropdownField(
                    label = "ماه",
                    items = (1..12).toList(),
                    selected = month,
                    itemLabel = { monthNames[it - 1] },
                    onSelect = { month = it }
                )
                Spacer(Modifier.height(8.dp))
                DropdownField(
                    label = "روز",
                    items = (1..31).toList(),
                    selected = day,
                    itemLabel = { Money.toPersian(it.toString()) },
                    onSelect = { day = it }
                )
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = {
                    val t = Jalali.today()
                    year = t.year; month = t.month; day = t.day
                }) { Text("امروز") }
            }
        },
        confirmButton = {
            AppButton(
                text = "تأیید",
                onClick = {
                    val safeDay = day.coerceAtMost(31)
                    onPick(Jalali.toGregorian(Jalali.JDate(year, month, safeDay)))
                },
                height = AppButtonDefaults.HeightCompact
            )
        },
        dismissButton = {
            AppButton(
                text = "انصراف",
                onClick = onDismiss,
                style = AppButtonStyle.TEXT,
                height = AppButtonDefaults.HeightCompact
            )
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String = "تأیید",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            AppButton(
                text = confirmText,
                onClick = onConfirm,
                height = AppButtonDefaults.HeightCompact
            )
        },
        dismissButton = {
            AppButton(
                text = "انصراف",
                onClick = onDismiss,
                style = AppButtonStyle.TEXT,
                height = AppButtonDefaults.HeightCompact
            )
        }
    )
}

@Composable
fun StatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelMedium)
    }
}

fun statusColor(status: String): Color = when (status) {
    "PAID" -> AccentGreen
    "PARTIAL" -> AccentAmber
    "VOID" -> AccentRed
    "ISSUED" -> Color(0xFF1D4ED8)
    else -> TextMuted
}

/** گرادیان زمردیِ متحرک سربرگ — نوار نورِ آرام از چپ به راست */
@Composable
private fun rememberEmeraldGradient(): Brush {
    val transition = rememberInfiniteTransition(label = "headerGradient")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 6_000, easing = LinearEasing)),
        label = "shift"
    )
    val dark = Color(0xFF034D33)
    val mid = Color(0xFF067647)
    val light = Color(0xFF10B981)
    val start = -1_000f + shift * 1_000f
    return Brush.horizontalGradient(
        colors = listOf(dark, mid, light, mid, dark),
        startX = start,
        endX = start + 2_400f
    )
}

@Composable
fun GradientHeader(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(rememberEmeraldGradient())
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        color = Color.White.copy(alpha = 0.82f),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            action?.invoke()
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String = "جست‌وجو") {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = TextMuted) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextMuted) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = TextMuted)
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp)
    )
}

/** انتخاب مشتری با جست‌وجو */
@Composable
fun CustomerPickerDialog(
    customers: List<ir.cmbtools.ledger.data.Customer>,
    title: String = "انتخاب مشتری",
    onDismiss: () -> Unit,
    onPick: (ir.cmbtools.ledger.data.Customer) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, customers) {
        if (query.isBlank()) customers
        else customers.filter {
            it.name.contains(query, ignoreCase = true) || it.phone.contains(query)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                SearchField(value = query, onChange = { query = it })
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    EmptyState("مشتری‌ای پیدا نشد")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(filtered, key = { it.id }) { customer ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(customer) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(customer.name, style = MaterialTheme.typography.bodyLarge)
                                if (customer.phone.isNotBlank()) {
                                    Text(customer.phone, color = TextMuted, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("بستن") } }
    )
}

@Composable
fun IconBadge(text: String, color: Color = MaterialTheme.colorScheme.primary) {
    Box(
        Modifier
            .size(38.dp)
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) { Text(text, color = color, fontWeight = FontWeight.Bold) }
}
