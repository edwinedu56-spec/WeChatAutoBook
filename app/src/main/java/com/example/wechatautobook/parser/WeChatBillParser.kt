package com.example.wechatautobook.parser

import com.example.wechatautobook.model.BillRecord

object WeChatBillParser {

    private val EXPENSE_KEYWORDS = listOf(
        "微信支付", "已支付", "付款成功", "向", "支付", "付款", "消费", "扣款", "转账"
    )

    private val IGNORE_KEYWORDS = listOf(
        "收款到账", "已收款", "向你转账", "提现到账", "退款通知", "退回通知"
    )

    private val AMOUNT_PATTERNS = listOf(
        Regex("[¥￥]\s*([0-9]+(?:\.[0-9]{1,2})?)"),
        Regex("(?:金额|支付|付款|消费|扣款|转账)[:：]?\s*([0-9]+(?:\.[0-9]{1,2})?)"),
        Regex("([0-9]+(?:\.[0-9]{1,2})?)\s*元")
    )

    private val MERCHANT_PATTERNS = listOf(
        Regex("(?:收款方|商户|商家)[:：]\s*([^\s，,。;；]+)"),
        Regex("向\s*([^\s，,。]+?)\s*(?:付款|转账|支付)")
    )

    fun parseNotification(title: String?, text: String?): BillRecord? {
        val safeTitle = title?.trim().orEmpty()
        val safeText = text?.trim().orEmpty()
        val combined = "$safeTitle $safeText".trim()

        if (combined.isBlank()) return null

        // 过滤收入/退款/普通聊天消息
        if (IGNORE_KEYWORDS.any { combined.contains(it) }) return null
        if (EXPENSE_KEYWORDS.none { combined.contains(it) }) return null

        val amount = extractAmount(combined) ?: return null
        if (amount <= 0.0) return null

        val merchant = extractMerchant(combined)
        val category = inferCategory(merchant, combined)

        return BillRecord(
            amount = amount,
            merchant = merchant,
            category = category,
            rawText = combined,
            source = "自动识别",
            timestamp = System.currentTimeMillis()
        )
    }

    private fun extractAmount(text: String): Double? {
        for (pattern in AMOUNT_PATTERNS) {
            val match = pattern.find(text)
            if (match != null) {
                return match.groupValues[1].toDoubleOrNull()
            }
        }
        return null
    }

    private fun extractMerchant(text: String): String {
        for (pattern in MERCHANT_PATTERNS) {
            val match = pattern.find(text)
            if (match != null) {
                val candidate = match.groupValues[1].trim()
                if (candidate.isNotBlank()) return candidate
            }
        }
        return "微信消费"
    }

    fun inferCategory(merchant: String, rawText: String = ""): String {
        val text = "$merchant $rawText"
        return when {
            listOf("美团", "饿了么", "肯德基", "麦当劳", "咖啡", "奶茶", "瑞幸", "星巴克", "餐饮", "饭", "面", "食").any { text.contains(it) } -> "餐饮"
            listOf("滴滴", "打车", "地铁", "公交", "加油", "停车", "高铁", "12306", "出行", "单车").any { text.contains(it) } -> "交通"
            listOf("淘宝", "京东", "拼多多", "超市", "便利店", "全家", "罗森", "711", "商城", "百货").any { text.contains(it) } -> "购物"
            listOf("电费", "水费", "燃气", "话费", "宽带", "物业", "充值").any { text.contains(it) } -> "生活"
            listOf("转账", "红包").any { text.contains(it) } -> "转账"
            listOf("电影", "游戏", "视频", "会员", "KTV", "门票").any { text.contains(it) } -> "娱乐"
            else -> "其他"
        }
    }
}
