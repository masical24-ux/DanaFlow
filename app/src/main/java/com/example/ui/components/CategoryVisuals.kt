package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AddCard
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

import java.util.concurrent.ConcurrentHashMap

object CategoryVisuals {

    val iconOptions: List<Pair<String, ImageVector>> = listOf(
        "storefront" to Icons.Rounded.Storefront,
        "payments" to Icons.Rounded.Payments,
        "business" to Icons.Rounded.BusinessCenter,
        "receipt" to Icons.Rounded.Receipt,
        "add_card" to Icons.Rounded.AddCard,
        "shopping_bag" to Icons.Rounded.ShoppingBag,
        "settings_suggest" to Icons.Rounded.SettingsSuggest,
        "directions_car" to Icons.Rounded.DirectionsCar,
        "restaurant" to Icons.Rounded.Restaurant,
        "receipt_long" to Icons.AutoMirrored.Rounded.ReceiptLong,
        "inventory_2" to Icons.Rounded.Inventory2,
        "groups" to Icons.Rounded.Groups,
        "trending_up" to Icons.AutoMirrored.Rounded.TrendingUp,
        "account_balance" to Icons.Rounded.AccountBalance,
        "account_balance_wallet" to Icons.Rounded.AccountBalanceWallet,
        "smartphone" to Icons.Rounded.Smartphone,
        "swap_horiz" to Icons.Rounded.SwapHoriz,
        "lock" to Icons.Rounded.Lock,
        "smart_toy" to Icons.Rounded.SmartToy,
        "attach_money" to Icons.Rounded.AttachMoney,
        "savings" to Icons.Rounded.Savings,
        "bolt" to Icons.Rounded.Bolt,
        "home" to Icons.Rounded.Home,
        "credit_card" to Icons.Rounded.CreditCard,
        "autorenew" to Icons.Rounded.Autorenew,
        "flag" to Icons.Rounded.Flag,
        "more_horiz" to Icons.Rounded.MoreHoriz,
        "category" to Icons.Rounded.Category
    )

    private val iconMap: Map<String, ImageVector> = iconOptions.toMap()
    private val colorCache = ConcurrentHashMap<String, Color>()

    val colorHexOptions: List<String> = listOf(
        "#059669",
        "#10B981",
        "#0D9488",
        "#0284C7",
        "#2563EB",
        "#0D2448",
        "#DC2626",
        "#EA580C",
        "#D97706",
        "#7C3AED",
        "#DB2777",
        "#64748B"
    )

    fun iconForKey(key: String): ImageVector = iconMap[key] ?: Icons.Rounded.Category

    fun parseColor(hex: String, fallback: Color = Color(0xFF059669)): Color {
        if (hex.isBlank()) return fallback
        colorCache[hex]?.let { return it }
        return try {
            val clean = hex.trim().removePrefix("#")
            val parsed = clean.toLong(16)
            val color = when (clean.length) {
                6 -> Color(0xFF000000L or parsed)
                8 -> Color(parsed)
                else -> fallback
            }
            colorCache[hex] = color
            color
        } catch (_: Exception) {
            fallback
        }
    }
}
