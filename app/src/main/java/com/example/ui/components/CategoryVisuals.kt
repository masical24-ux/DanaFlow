package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

import java.util.concurrent.ConcurrentHashMap

object CategoryVisuals {

    val iconOptions: List<Pair<String, ImageVector>> = listOf(
        "storefront" to DanaFlowIcons.Storefront,
        "payments" to DanaFlowIcons.Payments,
        "business" to DanaFlowIcons.BusinessCenter,
        "receipt" to DanaFlowIcons.Receipt,
        "add_card" to DanaFlowIcons.AddCard,
        "shopping_bag" to DanaFlowIcons.ShoppingBag,
        "settings_suggest" to DanaFlowIcons.SettingsSuggest,
        "directions_car" to DanaFlowIcons.DirectionsCar,
        "restaurant" to DanaFlowIcons.Restaurant,
        "receipt_long" to DanaFlowIcons.ReceiptLong,
        "inventory_2" to DanaFlowIcons.Inventory2,
        "groups" to DanaFlowIcons.Groups,
        "trending_up" to DanaFlowIcons.TrendingUp,
        "account_balance" to DanaFlowIcons.AccountBalance,
        "account_balance_wallet" to DanaFlowIcons.AccountBalanceWallet,
        "smartphone" to DanaFlowIcons.Smartphone,
        "swap_horiz" to DanaFlowIcons.SwapHoriz,
        "lock" to Icons.Rounded.Lock,
        "smart_toy" to DanaFlowIcons.SmartToy,
        "attach_money" to DanaFlowIcons.AttachMoney,
        "savings" to DanaFlowIcons.Savings,
        "bolt" to DanaFlowIcons.Bolt,
        "home" to Icons.Rounded.Home,
        "credit_card" to DanaFlowIcons.CreditCard,
        "autorenew" to DanaFlowIcons.Autorenew,
        "flag" to DanaFlowIcons.Flag,
        "more_horiz" to DanaFlowIcons.MoreHoriz,
        "category" to DanaFlowIcons.Category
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

    fun iconForKey(key: String): ImageVector = iconMap[key] ?: DanaFlowIcons.Category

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
