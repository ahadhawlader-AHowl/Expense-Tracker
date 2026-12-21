package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DefaultCategories
import com.example.data.model.UserSettings
import com.example.ui.theme.LocalLedgerColors
import kotlinx.coroutines.delay

@Composable
fun CategoryScreen(
  settings: UserSettings,
  onSaveOpeningAndCurrency: (Double, String) -> Unit,
  onAddCategory: (type: String, name: String) -> String?,
  onRenameCategory: (type: String, oldName: String, newName: String) -> String?,
  onDeleteCategory: (type: String, name: String) -> String?,
  modifier: Modifier = Modifier,
) {
  val colors = LocalLedgerColors.current

  var obExpanded by remember { mutableStateOf(true) }
  var catsExpanded by remember { mutableStateOf(true) }

  var obText by remember(settings.openingBalance) {
    mutableStateOf(
      if (settings.openingBalance == 0.0) "" else settings.openingBalance.toBigDecimal().stripTrailingZeros().toPlainString()
    )
  }
  var currencyText by remember(settings.currencySymbol) {
    mutableStateOf(settings.currencySymbol.ifEmpty { "৳" })
  }

  var catType by remember { mutableStateOf("exp") }
  val activeCategories = remember(settings, catType) {
    if (catType == "inc") settings.incomeCategories.ifEmpty { DefaultCategories.income }
    else settings.expenseCategories.ifEmpty { DefaultCategories.expense }
  }
  var newCatName by remember { mutableStateOf("") }
  var catError by remember { mutableStateOf<String?>(null) }

  var pendingDeleteCat by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(pendingDeleteCat) {
    if (pendingDeleteCat != null) {
      delay(3000)
      pendingDeleteCat = null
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
      // 1. Opening Balance & Currency
      item(key = "opening_balance_card") {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { obExpanded = !obExpanded }
                .padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Opening balance & currency",
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
              )
              Icon(
                imageVector = if (obExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (obExpanded) "Collapse" else "Expand",
                tint = colors.mute,
              )
            }

            AnimatedVisibility(visible = obExpanded) {
              Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  OutlinedTextField(
                    value = obText,
                    onValueChange = { input ->
                      if (input.isEmpty() || input == "-" || input.matches(Regex("^-?\\d{0,9}(\\.\\d{0,2})?$"))) {
                        obText = input
                      }
                    },
                    placeholder = { Text("Opening balance", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgerFieldColors(),
                    modifier = Modifier
                      .weight(0.7f)
                      .testTag("opening_balance_input"),
                  )
                  OutlinedTextField(
                    value = currencyText,
                    onValueChange = { if (it.length <= 4) currencyText = it },
                    placeholder = { Text("Currency", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgerFieldColors(),
                    modifier = Modifier
                      .weight(0.3f)
                      .testTag("currency_symbol_input"),
                  )
                }

                Text(
                  text = "The opening balance is the money you had before your first entry here. Main balance = opening balance + all income − all expenses.",
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                  color = colors.mute,
                )

                Button(
                  onClick = {
                    val ob = obText.toDoubleOrNull() ?: 0.0
                    val cur = currencyText.trim().ifEmpty { "৳" }
                    currencyText = cur
                    onSaveOpeningAndCurrency(ob, cur)
                  },
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = colors.acc, contentColor = colors.accInk),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_opening_balance_button"),
                ) {
                  Text("Save", style = MaterialTheme.typography.labelLarge)
                }
              }
            }
          }
        }
      }

      // 2. Edit Categories Card
      item(key = "edit_categories_card") {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { catsExpanded = !catsExpanded }
                .padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "Edit categories",
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
              )
              Icon(
                imageVector = if (catsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (catsExpanded) "Collapse" else "Expand",
                tint = colors.mute,
              )
            }

            AnimatedVisibility(visible = catsExpanded) {
              Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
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
                    val selected = catType == key
                    Box(
                      modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) colors.acc else colors.field)
                        .clickable {
                          catType = key
                          catError = null
                          pendingDeleteCat = null
                        },
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.accInk else colors.mute,
                      )
                    }
                  }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  activeCategories.forEach { catName ->
                    var draftName by remember(catType, catName) { mutableStateOf(catName) }
                    val isDirty = draftName.trim() != catName && draftName.isNotBlank()
                    val confirmKey = "$catType|$catName"
                    val isConfirming = pendingDeleteCat == confirmKey

                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      OutlinedTextField(
                        value = draftName,
                        onValueChange = { if (it.length <= 30) draftName = it },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = ledgerFieldColors(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                          val err = onRenameCategory(catType, catName, draftName)
                          if (err != null) {
                            catError = err
                            draftName = catName
                          } else {
                            catError = null
                            if (draftName.trim().replace(Regex("\\s+"), " ") == catName) {
                              draftName = catName
                            }
                          }
                        }),
                        modifier = Modifier.weight(1f),
                      )

                      if (isDirty) {
                        Surface(
                          shape = RoundedCornerShape(10.dp),
                          color = colors.acc,
                          modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                              val err = onRenameCategory(catType, catName, draftName)
                              if (err != null) {
                                catError = err
                                draftName = catName
                              } else {
                                catError = null
                                if (draftName.trim().replace(Regex("\\s+"), " ") == catName) {
                                  draftName = catName
                                }
                              }
                            },
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = "Save rename", tint = colors.accInk)
                          }
                        }
                      }

                      Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isConfirming) colors.exp.copy(alpha = 0.12f) else colors.field,
                        border = BorderStroke(1.dp, if (isConfirming) colors.exp else colors.line),
                        modifier = Modifier
                          .height(46.dp)
                          .clip(RoundedCornerShape(10.dp))
                          .clickable {
                            if (isConfirming) {
                              pendingDeleteCat = null
                              catError = onDeleteCategory(catType, catName)
                            } else {
                              pendingDeleteCat = confirmKey
                            }
                          },
                      ) {
                        Box(
                          modifier = Modifier.padding(horizontal = 12.dp),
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
                  }
                }

                // Add new category row
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedTextField(
                    value = newCatName,
                    onValueChange = { if (it.length <= 30) newCatName = it },
                    placeholder = { Text("Add a new category") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgerFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                      val err = onAddCategory(catType, newCatName)
                      catError = err
                      if (err == null) newCatName = ""
                    }),
                    modifier = Modifier
                      .weight(1f)
                      .testTag("add_category_input"),
                  )
                  Button(
                    onClick = {
                      val err = onAddCategory(catType, newCatName)
                      catError = err
                      if (err == null) newCatName = ""
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.acc, contentColor = colors.accInk),
                    modifier = Modifier
                      .height(50.dp)
                      .testTag("add_category_button"),
                  ) {
                    Text("Add")
                  }
                }

                Text(
                  text = "Rename a category by editing its name and tapping ✓; past entries with that category are renamed too. Deleting a category keeps your old entries as they are.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.mute,
                )

                if (catError != null) {
                  Text(
                    text = catError!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.exp,
                  )
                }
              }
            }
          }
        }
      }

      // 3. Offline Device Storage Card
      item(key = "offline_storage_card") {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = colors.card,
          border = BorderStroke(1.dp, colors.line),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = colors.acc)
            Column {
              Text(
                text = "Offline device storage",
                style = MaterialTheme.typography.titleMedium,
                color = colors.ink,
              )
              Text(
                text = "All entries, categories, notes, and profile data are saved locally on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mute,
              )
            }
          }
        }
      }
    }
  }
}
