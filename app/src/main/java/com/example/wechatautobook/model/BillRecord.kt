package com.example.wechatautobook.model

data class BillRecord(
    val id: Long = 0,
    val amount: Double,
    val merchant: String,
    val category: String,
    val rawText: String,
    val source: String, // "自动识别" 或 "手动记账"
    val timestamp: Long
)
