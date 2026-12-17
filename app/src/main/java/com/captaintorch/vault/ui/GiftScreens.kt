@file:OptIn(ExperimentalMaterial3Api::class)

package com.captaintorch.vault.ui

import androidx.compose.material.icons.filled.PushPin
import androidx.compose.foundation.layout.IntrinsicSize
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.captaintorch.vault.data.GiftCard
import com.captaintorch.vault.data.GiftStatus
import com.captaintorch.vault.data.status
import com.captaintorch.vault.parse.GiftCardParser
import com.captaintorch.vault.parse.ParseResult
import com.captaintorch.vault.parse.ParsedCard
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.temporal.ChronoUnit


@Composable
private fun StatusText(card: GiftCard) {
    val today = LocalDate.now()
    val (text, color) = when (card.status(today)) {
        GiftStatus.USED -> "Used" to MaterialTheme.colorScheme.onSurfaceVariant
        GiftStatus.EXPIRED -> "Expired ${Fmt.date(card.expiry!!)}" to MaterialTheme.colorScheme.error
        GiftStatus.EXPIRING -> {
            val days = ChronoUnit.DAYS.between(today, card.expiry)
            (if (days == 0L) "Expires today" else "Expires in $days day${if (days == 1L) "" else "s"}") to LocalVaultExtras.current.warn
        }
        GiftStatus.ACTIVE -> (card.expiry?.let { "Valid till ${Fmt.date(it)}" } ?: "No expiry set") to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, color = color, style = MaterialTheme.typography.labelMedium)
}

private enum class GiftFilter(val label: String) { ACTIVE("Active"), EXPIRED("Expired"), USED("Used"), ALL("All") }

@Composable
fun GiftListContent(cards: List<GiftCard>, pad: PaddingValues, onAdd: () -> Unit, onOpen: (String) -> Unit, onTogglePin: (GiftCard) -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(GiftFilter.ACTIVE) }
    val today = LocalDate.now()
    val live = cards.filter { it.status(today).let { s -> s == GiftStatus.ACTIVE || s == GiftStatus.EXPIRING } }
    val total = live.sumOf { it.amount ?: 0.0 }
    val expiring = live.count { it.status(today) == GiftStatus.EXPIRING }

    val q = query.trim()
    val visible = cards
        .filter {
            when (filter) {
                GiftFilter.ACTIVE -> it in live
                GiftFilter.EXPIRED -> it.status(today) == GiftStatus.EXPIRED
                GiftFilter.USED -> it.used
                GiftFilter.ALL -> true
            }
        }
        .filter {
            q.isEmpty() || it.brand.contains(q, true) || it.notes.contains(q, true) ||
                it.cardNumber.contains(q.replace(" ", ""), true)
        }
    val byExpiry = compareBy<GiftCard, LocalDate?>(nullsLast(naturalOrder())) { it.expiry }
    val pinnedCards = visible.filter { it.pinned }.sortedWith(byExpiry)
    // Pinned cards come first as their own group, then one group per brand
    val groups: Map<String, List<GiftCard>> = buildMap {
        if (pinnedCards.isNotEmpty()) put(PINNED, pinnedCards)
        putAll(
            visible.filterNot { it.pinned }.groupBy { it.brand.ifBlank { "Gift card" } }
                .toSortedMap(String.CASE_INSENSITIVE_ORDER)
                .mapValues { (_, l) -> l.sortedWith(byExpiry) },
        )
    }

    val ctx = LocalContext.current
    Box(Modifier.fillMaxSize().padding(pad)) {
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp)) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = LocalVaultExtras.current.heroBg, contentColor = LocalVaultExtras.current.heroText),
                    border = BorderStroke(1.dp, LocalVaultExtras.current.heroBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Active balance", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
                        Text(Fmt.money(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("${live.size} active card${if (live.size == 1) "" else "s"}", color = Color.White.copy(alpha = 0.8f))
                        if (expiring > 0) {
                            Spacer(Modifier.height(6.dp))
                            Text("⚠ $expiring expire within 30 days", color = LocalVaultExtras.current.heroWarn, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Search brand, code or note") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    items(GiftFilter.entries) { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
            }
            if (visible.isEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.CardGiftcard, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(if (cards.isEmpty()) "No gift cards yet" else "Nothing here", style = MaterialTheme.typography.titleLarge)
                        if (cards.isEmpty()) Text(
                            "Paste an email or SMS with codes and PINs, or share it to TorchKeep from any app.",
                            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            groups.forEach { (brand, list) ->
                item(key = "h-$brand") {
                    val sum = list.filter { it in live }.sumOf { it.amount ?: 0.0 }
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (brand == PINNED) Icon(Icons.Filled.PushPin, null, Modifier.size(18.dp).padding(end = 4.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(brand, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (sum > 0) Text(Fmt.money(sum), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        // Every card shown under this brand (respects the current filter and search), one "CARD PIN" per line
                        CopyButton("Copy all ${list.size}", small = true, modifier = Modifier.width(IntrinsicSize.Max)) {
                            SecureClipboard.copy(ctx, list.joinToString("\n") { it.cardPinLine() }, "${list.size} $brand card${if (list.size == 1) "" else "s"}")
                        }
                    }
                }
                items(list, key = { it.id }) { c ->
                    OutlinedCard(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onOpen(c.id) }) {
                        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                if (brand == PINNED && c.brand.isNotBlank()) Text(c.brand, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Text(Fmt.maskedNumber(c.cardNumber), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge)
                                StatusText(c)
                                if (c.notes.isNotBlank()) Text(c.notes, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            }
                            c.amount?.let { Text(Fmt.money(it), style = MaterialTheme.typography.titleMedium) }
                        }
                        FitRow(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), spacing = 6.dp, lastAtEnd = true) {
                            CopyButton("Number", small = true, modifier = Modifier) { SecureClipboard.copy(ctx, c.cardNumber, "Card number") }
                            CopyButton("PIN", small = true, modifier = Modifier, enabled = c.pin.isNotEmpty()) { SecureClipboard.copy(ctx, c.pin, "PIN") }
                            CopyButton("All", small = true, modifier = Modifier) { SecureClipboard.copy(ctx, c.cardPinLine(), "Card and PIN") }
                            PinButton(c.pinned, small = true) { onTogglePin(c) }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
            onClick = onAdd,
            icon = { Icon(Icons.Default.ContentPaste, null) },
            text = { Text("Add gift cards") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

private data class Draft(val selected: Boolean, val pin: String, val amount: String, val expiry: LocalDate?)

@Composable
fun GiftPasteScreen(
    initialText: String,
    existingNumbers: Set<String>,
    onBack: () -> Unit,
    onManual: () -> Unit,
    onSave: (List<GiftCard>) -> Unit,
) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(initialText) }
    val result = remember(text) { if (text.isBlank()) ParseResult(emptyList(), null) else GiftCardParser.parse(text) }
    val drafts = remember { mutableStateMapOf<String, Draft>() }
    var brand by remember { mutableStateOf("") }
    var brandTouched by remember { mutableStateOf(false) }
    var batchAmount by remember { mutableStateOf("") }
    var batchExpiry by remember { mutableStateOf<LocalDate?>(null) }
    var notes by remember { mutableStateOf("") }
    LaunchedEffect(result.brand) { if (!brandTouched) brand = result.brand.orEmpty() }

    fun draftOf(p: ParsedCard) = drafts[p.cardNumber] ?: Draft(
        selected = p.cardNumber.uppercase() !in existingNumbers,
        pin = p.pin.orEmpty(),
        amount = p.amount?.let(Fmt::amountPlain).orEmpty(),
        expiry = p.expiry,
    )

    val selectedCount = result.cards.count { draftOf(it).selected }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add gift cards") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = onManual) { Text("Add manually") } },
            )
        },
        bottomBar = {
            if (result.cards.isNotEmpty()) Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        val cards = result.cards.mapNotNull { p ->
                            val d = draftOf(p)
                            if (!d.selected) null else GiftCard(
                                brand = brand.trim().ifBlank { "Gift card" },
                                cardNumber = p.cardNumber,
                                pin = d.pin.trim(),
                                amount = Fmt.parseAmount(d.amount) ?: Fmt.parseAmount(batchAmount),
                                expiry = d.expiry ?: batchExpiry,
                                notes = notes.trim(),
                            )
                        }
                        onSave(cards)
                    },
                    enabled = selectedCount > 0,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(52.dp),
                ) { Text("Save $selectedCount card${if (selectedCount == 1) "" else "s"}") }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    text, { text = it }, modifier = Modifier.fillMaxWidth(), minLines = 5, maxLines = 10,
                    label = { Text("Paste email, SMS or order page") },
                    placeholder = { Text("Card Number: 5010100012345678  PIN: 123456\nValid till 31 Dec 2027") },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        val cm = ctx.getSystemService(ClipboardManager::class.java)
                        cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.let { text = it }
                    }) {
                        Icon(Icons.Default.ContentPaste, null); Text("  Paste from clipboard")
                    }
                    Spacer(Modifier.weight(1f))
                    if (text.isNotEmpty()) TextButton(onClick = { text = ""; drafts.clear() }) { Text("Clear") }
                }
                Text(
                    "Card numbers, PINs, amounts and expiry are picked up automatically. Nothing leaves your phone.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (text.isNotBlank() && result.cards.isEmpty()) {
                item {
                    Text(
                        "No gift card codes found. Codes need to be 16 characters (or Amazon-style XXXX-XXXXXX-XXXXX). You can still add one manually.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (result.cards.isNotEmpty()) {
                item {
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Applies to all cards", style = MaterialTheme.typography.titleSmall)
                            OutlinedTextField(
                                brand, { brand = it; brandTouched = true }, label = { Text("Brand") },
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                            )
                            OutlinedTextField(
                                batchAmount, { batchAmount = it }, label = { Text("Amount ₹ (fills empty ones)") },
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            )
                            ExpiryPickerField(batchExpiry, { batchExpiry = it }, "Expiry (fills empty ones)")
                            OutlinedTextField(
                                notes, { notes = it }, label = { Text("Note, e.g. bought via SmartBuy") },
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Text(
                        "${result.cards.size} card${if (result.cards.size == 1) "" else "s"} found",
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(result.cards, key = { it.cardNumber }) { p ->
                    val d = draftOf(p)
                    val dup = p.cardNumber.uppercase() in existingNumbers
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(d.selected, { drafts[p.cardNumber] = d.copy(selected = it) })
                                Column(Modifier.weight(1f)) {
                                    Text(Fmt.cardNumber(p.cardNumber), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                                    if (dup) Text("Already in your vault", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    d.pin, { drafts[p.cardNumber] = d.copy(pin = it.trim()) },
                                    label = { Text(if (d.pin.isEmpty()) "PIN (not found)" else "PIN") },
                                    singleLine = true, modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                                )
                                OutlinedTextField(
                                    d.amount, { drafts[p.cardNumber] = d.copy(amount = it) },
                                    label = { Text("Amount ₹") }, singleLine = true, modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                )
                            }
                            ExpiryPickerField(
                                d.expiry, { drafts[p.cardNumber] = d.copy(expiry = it) }, "Expiry",
                                emptyText = batchExpiry?.let { "Uses ${Fmt.date(it)}" } ?: "Not set",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GiftDetailScreen(
    card: GiftCard,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleUsed: () -> Unit,
    onDelete: () -> Unit,
    onSaveNotes: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    LaunchedEffect(showPin) { if (showPin) { delay(20_000); showPin = false } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(card.brand) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = LocalVaultExtras.current.heroBg, contentColor = LocalVaultExtras.current.heroText),
                    border = BorderStroke(1.dp, LocalVaultExtras.current.heroBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(card.brand, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(card.amount?.let(Fmt::money) ?: "Amount not set", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    StatusText(card)
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    FieldRow("Card number / code", Fmt.cardNumber(card.cardNumber), monospace = true) {
                        IconButton(onClick = { SecureClipboard.copy(ctx, card.cardNumber, "Code") }) { Icon(Icons.Default.ContentCopy, "Copy code") }
                    }
                    if (card.pin.isNotEmpty()) {
                        HorizontalDivider()
                        FieldRow("PIN", if (showPin) card.pin else "•".repeat(card.pin.length), monospace = true) {
                            TextButton(onClick = { showPin = !showPin }) { Text(if (showPin) "Hide" else "Show") }
                            IconButton(onClick = { SecureClipboard.copy(ctx, card.pin, "PIN") }) { Icon(Icons.Default.ContentCopy, "Copy PIN") }
                        }
                    }
                    card.expiry?.let { HorizontalDivider(); FieldRow("Expiry", Fmt.date(it)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            NotesSection(card.notes, onSaveNotes)
            Spacer(Modifier.height(16.dp))
            if (card.used) OutlinedButton(onClick = onToggleUsed, modifier = Modifier.fillMaxWidth()) { Text("Mark as not used") }
            else Button(onClick = onToggleUsed, modifier = Modifier.fillMaxWidth()) { Text("Mark as used") }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this gift card?") },
            text = { Text("${card.brand} ${Fmt.maskedNumber(card.cardNumber)} will be removed from this phone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun GiftEditScreen(existing: GiftCard?, onBack: () -> Unit, onSave: (GiftCard) -> Unit) {
    var brand by remember { mutableStateOf(existing?.brand.orEmpty()) }
    var number by remember { mutableStateOf(existing?.cardNumber.orEmpty()) }
    var pin by remember { mutableStateOf(existing?.pin.orEmpty()) }
    var amount by remember { mutableStateOf(existing?.amount?.let(Fmt::amountPlain).orEmpty()) }
    var expiry by remember { mutableStateOf(existing?.expiry) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Add gift card" else "Edit gift card") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                brand, { brand = it }, label = { Text("Brand") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            OutlinedTextField(
                number, { number = it.replace(" ", "").uppercase() }, label = { Text("Card number / code") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = KeyboardCapitalization.Characters),
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    pin, { pin = it.trim() }, label = { Text("PIN") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                )
                OutlinedTextField(
                    amount, { amount = it }, label = { Text("Amount ₹") }, singleLine = true, modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
            ExpiryPickerField(expiry, { expiry = it }, "Expiry")
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    onSave(
                        (existing ?: GiftCard(brand = "", cardNumber = number)).copy(
                            brand = brand.trim().ifBlank { "Gift card" }, cardNumber = number.trim(), pin = pin,
                            amount = Fmt.parseAmount(amount), expiry = expiry, notes = notes.trim(),
                        ),
                    )
                },
                enabled = number.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Save gift card") }
            Spacer(Modifier.width(1.dp))
        }
    }
}

/** "CARD PIN" on one line (just the card when there is no PIN). */
private fun GiftCard.cardPinLine(): String = if (pin.isEmpty()) cardNumber else "$cardNumber $pin"

private const val PINNED = "Pinned"
