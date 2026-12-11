package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalFinanceColors
import com.example.util.Formatters

@Composable
fun InitialBalanceDialog(
    currentInitialBalance: Long,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val financeColors = LocalFinanceColors.current
    var digits by remember(currentInitialBalance) {
        mutableStateOf(if (currentInitialBalance > 0L) currentInitialBalance.toString() else "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Atur Saldo Awal",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Masukkan saldo awal kas atau rekening Anda. Total saldo akan dihitung otomatis bersama transaksi Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = digits,
                    onValueChange = { input ->
                        digits = input.filter { it.isDigit() }.take(12)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("initial_balance_input"),
                    prefix = {
                        Text(
                            text = "Rp ",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = financeColors.income
                        )
                    },
                    placeholder = { Text("0") },
                    supportingText = {
                        val parsed = digits.toLongOrNull() ?: 0L
                        Text(
                            text = "Terformat: ${Formatters.formatRupiah(parsed)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = financeColors.income
                        )
                    },
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Rp 0" to 0L,
                        "500rb" to 500_000L,
                        "1jt" to 1_000_000L,
                        "5jt" to 5_000_000L,
                        "10jt" to 10_000_000L
                    ).forEach { (label, preset) ->
                        FilterChip(
                            selected = (digits.toLongOrNull() ?: 0L) == preset,
                            onClick = { digits = if (preset == 0L) "" else preset.toString() },
                            label = { Text(label, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val value = digits.toLongOrNull() ?: 0L
                    onSave(value.coerceAtLeast(0L))
                },
                modifier = Modifier.testTag("save_initial_balance_button")
            ) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
