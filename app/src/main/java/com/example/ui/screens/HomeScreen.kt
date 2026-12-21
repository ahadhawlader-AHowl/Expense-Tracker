package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CycleMath
import com.example.data.model.DefaultCategories
import com.example.data.model.TransactionEntry
import com.example.data.model.UserSettings
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.TabularAmountStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
  settings: UserSettings,
  transactions: List<TransactionEntry>,
  selectedCycleKey: String,
  selectedDayIso: String?,
  onSelectCycle: (String) -> Unit,
  onShiftCycle: (Int) -> Unit,
  onToggleDay: (String) -> Unit,
  onClearDay: () -> Unit,
  onAddTransaction: (type: String, date: String, category: String, amount: Double, note: String, onResult: (String?) -> Unit) -> Unit,
  onDeleteTransaction: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalLedgerColors.current
  val cur = settings.currencySymbol
  val opening = settings.openingBalance
  val cycleStartDay = settings.cycleStartDay.coerceIn(1, 31)

  val totalIncome = remember(transactions) { transactions.filter { it.type == "inc" }.sumOf { it.amount } }
  val totalExpense = remember(transactions) { transactions.filter { it.type == "exp" }.sumOf { it.amount } }
  val mainBalance = opening + totalIncome - totalExpense

  val currentCycle = remember(cycleStartDay) { CycleMath.currentCycleKey(cycleStartDay) }
  val cycleKeys = remember(transactions, selectedCycleKey, currentCycle, cycleStartDay) {
    (setOf(currentCycle, selectedCycleKey) + transactions.map { CycleMath.cycleKeyForDate(it.date, cycleStartDay) })
      .sortedDescending()
  }

  val cycleTx = remember(transactions, selectedCycleKey, cycleStartDay) {
    transactions.filter { CycleMath.cycleKeyForDate(it.date, cycleStartDay) == selectedCycleKey }
  }
  val cycleIncome = remember(cycleTx) { cycleTx.filter { it.type == "inc" }.sumOf { it.amount } }
  val cycleExpense = remember(cycleTx) { cycleTx.filter { it.type == "exp" }.sumOf { it.amount } }
  val cycleNet = cycleIncome - cycleExpense

  val broughtForward = remember(transactions, selectedCycleKey, opening, cycleStartDay) {
    val priorTx = transactions.filter { CycleMath.cycleKeyForDate(it.date, cycleStartDay) < selectedCycleKey }
    opening + priorTx.filter { it.type == "inc" }.sumOf { it.amount } -
      priorTx.filter { it.type == "exp" }.sumOf { it.amount }
  }
  val endOfMonthBalance = broughtForward + cycleNet

  val dayNetMap = remember(cycleTx) {
    val map = mutableMapOf<String, Double>()
    cycleTx.forEach { tx ->
      val delta = if (tx.type == "inc") tx.amount else -tx.amount
      map[tx.date] = (map[tx.date] ?: 0.0) + delta
    }
    map
  }

  val calendarCells = remember(selectedCycleKey, cycleStartDay) {
    CycleMath.buildCycleCalendarCells(selectedCycleKey, cycleStartDay)
  }

  val shownTx = remember(cycleTx, selectedDayIso) {
    if (selectedDayIso != null) cycleTx.filter { it.date == selectedDayIso } else cycleTx
  }
  val groupedByDate = remember(shownTx) {
    shownTx.groupBy { it.date }
      .entries
      .sortedByDescending { it.key }
      .map { entry ->
        entry.key to entry.value.sortedByDescending { it.clientTs }
      }
  }

  // Entry Form State
  var txType by remember { mutableStateOf("exp") }
  var txDate by remember { mutableStateOf(CycleMath.todayIso()) }
  LaunchedEffect(selectedDayIso) {
    txDate = selectedDayIso ?: CycleMath.todayIso()
  }
  val categoriesForType = remember(settings, txType) {
    if (txType == "inc") settings.incomeCategories.ifEmpty { DefaultCategories.income }
    else settings.expenseCategories.ifEmpty { DefaultCategories.expense }
  }
  var selectedCat by remember(txType) {
    mutableStateOf(categoriesForType.firstOrNull() ?: "Other")
  }
  LaunchedEffect(categoriesForType) {
    if (selectedCat !in categoriesForType) {
      selectedCat = categoriesForType.firstOrNull() ?: ""
    }
  }
  var amountText by remember { mutableStateOf("") }
  var noteText by remember { mutableStateOf("") }
  var formMessage by remember { mutableStateOf<String?>(null) }

  var pendingDeleteId by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(pendingDeleteId) {
    if (pendingDeleteId != null) {
      delay(3000)
      pendingDeleteId = null
    }
  }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxSize(),
      contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 1. Hero Main Balance Card
      item(key = "hero_balance") {
        val accentWash = if (mainBalance < 0) colors.exp else colors.inc
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .drawBehind {
                drawRect(
                  brush = Brush.linearGradient(
                    listOf(accentWash.copy(alpha = 0.08f), colors.card.copy(alpha = 0f))
                  )
                )
              }
              .padding(18.dp),
          ) {
            Text(
              text = "MAIN BALANCE",
              style = MaterialTheme.typography.labelMedium,
              color = colors.mute,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = CycleMath.formatSignedMoney(mainBalance, cur),
              style = TabularAmountStyle.copy(fontSize = 36.sp, lineHeight = 42.sp),
              color = if (mainBalance < 0) colors.exp else colors.inc,
              modifier = Modifier.testTag("main_balance_text"),
            )
            Spacer(Modifier.height(6.dp))
            val entryWord = if (transactions.size == 1) "entry" else "entries"
            Text(
              text = "Opening balance ${CycleMath.formatSignedMoney(opening, cur)} · ${transactions.size} $entryWord",
              style = MaterialTheme.typography.bodyMedium,
              color = colors.mute,
            )
          }
        }
      }

      // 2. Pay Cycle & Compact 3-Week Calendar Grid + Summary Tiles
      item(key = "cycle_calendar") {
        val pagerScope = rememberCoroutineScope()
        val weeks = remember(calendarCells) { calendarCells.chunked(7) }
        val weekPages = remember(weeks) { weeks.chunked(3).ifEmpty { listOf(emptyList()) } }
        val targetPage = remember(weekPages, selectedDayIso) {
          val idxBySelected = if (selectedDayIso != null) {
            weekPages.indexOfFirst { page -> page.any { week -> week.any { it.isoDate == selectedDayIso } } }
          } else -1
          if (idxBySelected >= 0) {
            idxBySelected
          } else {
            val idxByToday = weekPages.indexOfFirst { page -> page.any { week -> week.any { it.isToday } } }
            if (idxByToday >= 0) idxByToday else 0
          }
        }
        val pagerState = rememberPagerState(initialPage = targetPage, pageCount = { weekPages.size })
        LaunchedEffect(selectedCycleKey, selectedDayIso, weekPages.size) {
          val clamped = targetPage.coerceIn(0, (weekPages.size - 1).coerceAtLeast(0))
          if (pagerState.currentPage != clamped) {
            pagerState.scrollToPage(clamped)
          }
        }

        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
              text = CycleMath.cycleHeaderTitle(cycleStartDay),
              style = MaterialTheme.typography.labelMedium,
              color = colors.mute,
            )
            Spacer(Modifier.height(6.dp))

            // Cycle selector row
            var cycleMenuOpen by remember { mutableStateOf(false) }
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.field,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .size(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onShiftCycle(-1) }
                  .testTag("prev_cycle_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Previous month", tint = colors.ink)
                }
              }

              Box(modifier = Modifier.weight(1f)) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = colors.field,
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { cycleMenuOpen = true }
                    .testTag("cycle_dropdown"),
                ) {
                  Row(
                    modifier = Modifier
                      .fillMaxSize()
                      .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    val label = CycleMath.cycleRangeLabel(selectedCycleKey, cycleStartDay) +
                      if (selectedCycleKey == currentCycle) " (current)" else ""
                    Text(
                      text = label,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Medium,
                      color = colors.ink,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colors.mute)
                  }
                }
                DropdownMenu(
                  expanded = cycleMenuOpen,
                  onDismissRequest = { cycleMenuOpen = false },
                ) {
                  cycleKeys.forEach { key ->
                    val label = CycleMath.cycleRangeLabel(key, cycleStartDay) + if (key == currentCycle) " (current)" else ""
                    DropdownMenuItem(
                      text = { Text(label) },
                      onClick = {
                        cycleMenuOpen = false
                        onSelectCycle(key)
                      },
                    )
                  }
                }
              }

              Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.field,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .size(48.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { onShiftCycle(1) }
                  .testTag("next_cycle_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Next month", tint = colors.ink)
                }
              }
            }

            Spacer(Modifier.height(10.dp))

            // Weekday Header Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { wd ->
                Text(
                  text = wd,
                  style = MaterialTheme.typography.labelSmall,
                  color = colors.mute,
                  textAlign = TextAlign.Center,
                  modifier = Modifier.weight(1f),
                )
              }
            }
            Spacer(Modifier.height(4.dp))

            // Compact 3-Week Calendar Pager
            HorizontalPager(
              state = pagerState,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("cycle_calendar_pager"),
            ) { pageIndex ->
              val pageWeeks = weekPages[pageIndex]
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (rowIdx in 0 until 3) {
                  val week = pageWeeks.getOrNull(rowIdx)
                  if (week == null) {
                    Spacer(modifier = Modifier.fillMaxWidth().height(48.dp))
                  } else {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      for (colIndex in 0 until 7) {
                        val cell = week.getOrNull(colIndex)
                        if (cell == null || cell.isoDate == null) {
                          Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        } else {
                          val isSelected = cell.isoDate == selectedDayIso
                          val dayNet = dayNetMap[cell.isoDate]
                          val borderColor = when {
                            isSelected -> colors.acc
                            cell.isToday -> colors.acc.copy(alpha = 0.6f)
                            else -> colors.line
                          }
                          val borderWidth = if (isSelected) 2.dp else 1.dp
                          Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) colors.acc.copy(alpha = 0.10f) else colors.field,
                            border = BorderStroke(borderWidth, borderColor),
                            modifier = Modifier
                              .weight(1f)
                              .height(48.dp)
                              .clip(RoundedCornerShape(10.dp))
                              .clickable { onToggleDay(cell.isoDate) },
                          ) {
                            Column(
                              modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp, vertical = 4.dp),
                              horizontalAlignment = Alignment.CenterHorizontally,
                              verticalArrangement = Arrangement.SpaceBetween,
                            ) {
                              Text(
                                text = cell.dayNumber.toString(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.ink,
                                lineHeight = 14.sp,
                              )
                              if (cell.monthTag != null && dayNet == null) {
                                Text(
                                  text = cell.monthTag,
                                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                  color = colors.mute,
                                  maxLines = 1,
                                )
                              } else if (dayNet != null) {
                                val prefix = if (dayNet < 0) "−" else ""
                                Text(
                                  text = "$prefix${CycleMath.formatCompactValue(dayNet)}",
                                  style = TabularAmountStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold),
                                  color = if (dayNet < 0) colors.exp else colors.inc,
                                  maxLines = 1,
                                )
                              } else {
                                Spacer(Modifier.height(10.dp))
                              }
                            }
                          }
                        }
                      }
                    }
                  }
                }
              }
            }

            // Hint + Week Page Indicator Toggle
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Tap a day · Swipe for more weeks",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = colors.mute,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              if (weekPages.size > 1) {
                Box(
                  modifier = Modifier
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                      val next = (pagerState.currentPage + 1) % weekPages.size
                      pagerScope.launch { pagerState.animateScrollToPage(next) }
                    }
                    .padding(horizontal = 6.dp)
                    .testTag("calendar_week_page_toggle"),
                  contentAlignment = Alignment.Center,
                ) {
                  Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = colors.field,
                    border = BorderStroke(1.dp, colors.line),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      for (i in weekPages.indices) {
                        val active = i == pagerState.currentPage
                        Box(
                          modifier = Modifier
                            .size(width = if (active) 14.dp else 6.dp, height = 6.dp)
                            .clip(CircleShape)
                            .background(if (active) colors.acc else colors.line),
                        )
                      }
                      Spacer(Modifier.width(2.dp))
                      Text(
                        text = "${pagerState.currentPage + 1}/${weekPages.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.mute,
                      )
                    }
                  }
                }
              }
            }

            Spacer(Modifier.height(4.dp))

            // 3 KPI Tiles (Income / Expenses / Net)
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              KpiTile(
                label = "INCOME",
                value = CycleMath.formatMoney(cycleIncome, cur),
                valueColor = colors.inc,
                modifier = Modifier.weight(1f),
              )
              KpiTile(
                label = "EXPENSES",
                value = CycleMath.formatMoney(cycleExpense, cur),
                valueColor = colors.exp,
                modifier = Modifier.weight(1f),
              )
              KpiTile(
                label = "NET",
                value = CycleMath.formatSignedMoney(cycleNet, cur),
                valueColor = if (cycleNet < 0) colors.exp else colors.inc,
                modifier = Modifier.weight(1f),
              )
            }

            Spacer(Modifier.height(8.dp))
            Text(
              text = "Brought forward ${CycleMath.formatSignedMoney(broughtForward, cur)} · End of month ${CycleMath.formatSignedMoney(endOfMonthBalance, cur)}",
              style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
              color = colors.mute,
            )
          }
        }
      }

      // 3. Add Entry Card
      item(key = "add_entry_card") {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            // Segmented Expense / Income Switcher
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.field)
                .border(1.dp, colors.line, RoundedCornerShape(12.dp))
                .padding(4.dp),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              listOf("exp" to "Expense", "inc" to "Income").forEach { (key, label) ->
                val selected = txType == key
                val pillColor = when {
                  selected && key == "exp" -> colors.exp
                  selected && key == "inc" -> colors.inc
                  else -> colors.field
                }
                val textColor = if (selected) colors.accInk else colors.mute
                Box(
                  modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(pillColor)
                    .clickable { txType = key }
                    .testTag("type_$key"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = textColor,
                  )
                }
              }
            }

            // Amount & Category Row
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              // Amount Field
              Column(modifier = Modifier.weight(1f)) {
                Text("Amount", style = MaterialTheme.typography.labelMedium, color = colors.mute)
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                  value = amountText,
                  onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d{0,9}(\\.\\d{0,2})?$"))) {
                      amountText = input
                    }
                  },
                  placeholder = { Text("0") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                  ),
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("entry_amount_input"),
                )
              }

              // Category Dropdown
              var catMenuOpen by remember { mutableStateOf(false) }
              Column(modifier = Modifier.weight(1f)) {
                Text("Category", style = MaterialTheme.typography.labelMedium, color = colors.mute)
                Spacer(Modifier.height(4.dp))
                Box {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.field,
                    border = BorderStroke(1.dp, colors.line),
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(56.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable { catMenuOpen = true }
                      .testTag("entry_category_dropdown"),
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = selectedCat.ifBlank { "Select" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colors.mute)
                    }
                  }
                  DropdownMenu(
                    expanded = catMenuOpen,
                    onDismissRequest = { catMenuOpen = false },
                  ) {
                    categoriesForType.forEach { cat ->
                      DropdownMenuItem(
                        text = { Text(cat) },
                        onClick = {
                          catMenuOpen = false
                          selectedCat = cat
                        },
                      )
                    }
                  }
                }
              }
            }

            // Note Field (Full Width)
            Column(modifier = Modifier.fillMaxWidth()) {
              Text("Note (optional)", style = MaterialTheme.typography.labelMedium, color = colors.mute)
              Spacer(Modifier.height(4.dp))
              OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 120) noteText = it },
                placeholder = { Text("e.g. groceries") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                  val amt = amountText.toDoubleOrNull() ?: 0.0
                  onAddTransaction(txType, txDate, selectedCat, amt, noteText) { err ->
                    formMessage = err
                    if (err == null) {
                      amountText = ""
                      noteText = ""
                    }
                  }
                }),
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(56.dp)
                  .testTag("entry_note_input"),
              )
            }

            Button(
              onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                onAddTransaction(txType, txDate, selectedCat, amt, noteText) { err ->
                  formMessage = err
                  if (err == null) {
                    amountText = ""
                    noteText = ""
                  }
                }
              },
              shape = RoundedCornerShape(14.dp),
              colors = ButtonDefaults.buttonColors(containerColor = colors.acc, contentColor = colors.accInk),
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("add_entry_button"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text("Add entry", style = MaterialTheme.typography.labelLarge)
            }

            if (formMessage != null) {
              Text(
                text = formMessage!!,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.exp,
              )
            }
          }
        }
      }

      // 4. Entries List Card
      item(key = "entries_list_card") {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            if (selectedDayIso != null) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "SHOWING ${CycleMath.formatDayHeader(selectedDayIso).uppercase()}",
                  style = MaterialTheme.typography.labelMedium,
                  color = colors.acc,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                  onClick = onClearDay,
                  shape = RoundedCornerShape(10.dp),
                  border = BorderStroke(1.dp, colors.line),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                  Text("Show whole month", style = MaterialTheme.typography.labelMedium, color = colors.ink)
                }
              }
              HorizontalDivider(color = colors.line)
            }

            if (groupedByDate.isEmpty()) {
              Text(
                text = if (selectedDayIso != null) "No entries on this day." else "No entries in this month yet. Add one above.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mute,
                textAlign = TextAlign.Center,
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 22.dp),
              )
            } else {
              groupedByDate.forEachIndexed { groupIdx, (dateIso, dayList) ->
                val dayNet = dayList.sumOf { if (it.type == "inc") it.amount else -it.amount }
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (groupIdx == 0) 2.dp else 14.dp, bottom = 6.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = CycleMath.formatDayHeader(dateIso).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.mute,
                  )
                  Text(
                    text = CycleMath.formatSignedMoney(dayNet, cur),
                    style = TabularAmountStyle.copy(fontSize = 12.5.sp),
                    color = if (dayNet < 0) colors.exp else colors.inc,
                  )
                }
                HorizontalDivider(color = colors.line)

                dayList.forEachIndexed { rowIdx, item ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = item.category,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                      )
                      if (item.note.isNotBlank()) {
                        Text(
                          text = item.note,
                          style = MaterialTheme.typography.bodyMedium,
                          color = colors.mute,
                        )
                      }
                    }

                    val sign = if (item.type == "inc") "+" else "−"
                    Text(
                      text = "$sign${CycleMath.formatMoney(item.amount, cur)}",
                      style = TabularAmountStyle.copy(fontSize = 15.sp),
                      color = if (item.type == "inc") colors.inc else colors.exp,
                    )

                    val isConfirming = pendingDeleteId == item.id
                    Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = if (isConfirming) colors.exp.copy(alpha = 0.12f) else colors.field,
                      border = BorderStroke(1.dp, if (isConfirming) colors.exp else colors.line),
                      modifier = Modifier
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                          if (isConfirming) {
                            pendingDeleteId = null
                            onDeleteTransaction(item.id)
                          } else {
                            pendingDeleteId = item.id
                          }
                        },
                    ) {
                      Box(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                      ) {
                        Text(
                          text = if (isConfirming) "Delete?" else "✕",
                          style = MaterialTheme.typography.labelMedium,
                          color = if (isConfirming) colors.exp else colors.mute,
                        )
                      }
                    }
                  }
                  if (rowIdx < dayList.lastIndex) {
                    HorizontalDivider(color = colors.line.copy(alpha = 0.75f))
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun KpiTile(
  label: String,
  value: String,
  valueColor: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  val colors = LocalLedgerColors.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.field,
    border = BorderStroke(1.dp, colors.line),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = colors.mute,
      )
      Spacer(Modifier.height(3.dp))
      Text(
        text = value,
        style = TabularAmountStyle.copy(fontSize = 15.sp),
        color = valueColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun ledgerFieldColors() = OutlinedTextFieldDefaults.colors(
  focusedContainerColor = LocalLedgerColors.current.field,
  unfocusedContainerColor = LocalLedgerColors.current.field,
  focusedBorderColor = LocalLedgerColors.current.acc,
  unfocusedBorderColor = LocalLedgerColors.current.line,
  focusedTextColor = LocalLedgerColors.current.ink,
  unfocusedTextColor = LocalLedgerColors.current.ink,
  focusedLabelColor = LocalLedgerColors.current.acc,
  unfocusedLabelColor = LocalLedgerColors.current.mute,
  focusedPlaceholderColor = LocalLedgerColors.current.mute,
  unfocusedPlaceholderColor = LocalLedgerColors.current.mute,
)
