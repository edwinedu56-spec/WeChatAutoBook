package com.example.wechatautobook

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.wechatautobook.data.BillDatabaseHelper
import com.example.wechatautobook.databinding.ActivityMainBinding
import com.example.wechatautobook.databinding.DialogAddBillBinding
import com.example.wechatautobook.model.BillRecord
import com.example.wechatautobook.parser.WeChatBillParser
import com.example.wechatautobook.service.WeChatNotificationListenerService
import com.example.wechatautobook.ui.BillAdapter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var dbHelper: BillDatabaseHelper
    private lateinit var adapter: BillAdapter

    private val categories = listOf("餐饮", "交通", "购物", "生活", "转账", "娱乐", "其他")

    private val billReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == WeChatNotificationListenerService.ACTION_BILL_ADDED) {
                refreshData()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        dbHelper = BillDatabaseHelper(this)
        adapter = BillAdapter { record -> confirmDelete(record) }

        binding.rvBills.layoutManager = LinearLayoutManager(this)
        binding.rvBills.adapter = adapter

        binding.btnGrantPermission.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        binding.btnTestSimulate.setOnClickListener {
            simulateWeChatPayment()
        }

        binding.btnExportCsv.setOnClickListener {
            exportToCsv()
        }

        binding.btnBatteryKeepAlive.setOnClickListener {
            requestIgnoreBatteryOptimization()
        }

        binding.fabAddManual.setOnClickListener {
            showManualAddDialog()
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onResume() {
        super.onResume()
        updatePermissionBanner()
        refreshData()

        val filter = IntentFilter(WeChatNotificationListenerService.ACTION_BILL_ADDED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(billReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(billReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(billReceiver)
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val cn = ComponentName(this, WeChatNotificationListenerService::class.java)
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return flat != null && flat.contains(cn.flattenToString())
    }

    private fun updatePermissionBanner() {
        val enabled = isNotificationServiceEnabled()
        if (enabled) {
            binding.tvPermissionTitle.text = "自动记账已开启"
            binding.tvPermissionDesc.text = "正在后台监听微信支付通知，请保持微信开启消息通知"
            binding.btnGrantPermission.text = "已开启"
        } else {
            binding.tvPermissionTitle.text = "未开启通知监听权限"
            binding.tvPermissionDesc.text = "开启后，每次微信支付都会自动识别并记账"
            binding.btnGrantPermission.text = "去开启"
        }
    }

    private fun refreshData() {
        val bills = dbHelper.getAllBills()
        adapter.submitList(bills)

        val monthTotal = dbHelper.getMonthTotal()
        val todayTotal = dbHelper.getTodayTotal()

        binding.tvMonthTotal.text = String.format(Locale.CHINA, "¥%.2f", monthTotal)
        binding.tvTodayTotal.text = String.format(Locale.CHINA, "今日支出：¥%.2f", todayTotal)
        binding.tvRecordCount.text = "共 ${bills.size} 笔"
        binding.tvEmptyState.visibility = if (bills.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun simulateWeChatPayment() {
        val samples = listOf(
            "微信支付" to "微信支付凭证：付款金额¥18.50，收款方：瑞幸咖啡",
            "微信支付" to "已向美团外卖付款34.00元",
            "微信" to "微信支付：已支付¥12.00，收款方：成都地铁"
        )
        val (title, text) = samples.random()
        val parsed = WeChatBillParser.parseNotification(title, text)
        if (parsed != null) {
            dbHelper.insertBill(parsed)
            refreshData()
            Toast.makeText(this, "模拟识别成功：${parsed.merchant} ¥${parsed.amount}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showManualAddDialog() {
        val dialogBinding = DialogAddBillBinding.inflate(LayoutInflater.from(this))
        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, categories)
        dialogBinding.spinnerCategory.adapter = spinnerAdapter

        AlertDialog.Builder(this)
            .setTitle("手动记一笔")
            .setView(dialogBinding.root)
            .setPositiveButton("保存") { _, _ ->
                val amount = dialogBinding.etAmount.text?.toString()?.toDoubleOrNull()
                val merchant = dialogBinding.etMerchant.text?.toString()?.trim().orEmpty()
                    .ifBlank { "手动消费" }
                val category = dialogBinding.spinnerCategory.selectedItem.toString()

                if (amount == null || amount <= 0) {
                    Toast.makeText(this, "请输入有效金额", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                dbHelper.insertBill(
                    BillRecord(
                        amount = amount,
                        merchant = merchant,
                        category = category,
                        rawText = "手动录入",
                        source = "手动记账",
                        timestamp = System.currentTimeMillis()
                    )
                )
                refreshData()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun confirmDelete(record: BillRecord) {
        AlertDialog.Builder(this)
            .setTitle("删除账单")
            .setMessage("确定要删除「${record.merchant} ¥${record.amount}」吗？")
            .setPositiveButton("删除") { _, _ ->
                dbHelper.deleteBill(record.id)
                refreshData()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    @SuppressLint("BatteryLife")
    private fun requestIgnoreBatteryOptimization() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } else {
            Toast.makeText(this, "已在电池白名单中，后台运行更稳定", Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportToCsv() {
        val bills = dbHelper.getAllBills()
        if (bills.isEmpty()) {
            Toast.makeText(this, "暂无账单可导出", Toast.LENGTH_SHORT).show()
            return
        }

        val exportDir = File(cacheDir, "exports").apply { mkdirs() }
        val csvFile = File(exportDir, "微信自动记账_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())}.csv")
        val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)

                csvFile.writeText(buildString {
            // UTF-8 BOM 防止 Windows Excel 打开中文乱码
            append('\uFEFF')
            append("时间,分类,商户/用途,金额(元),来源,原始通知内容\n")
            for (b in bills) {
                val safeMerchant = b.merchant.replace(",", " ")
                val safeRaw = b.rawText.replace(",", " ").replace("\n", " ")
                append("${timeFmt.format(Date(b.timestamp))},${b.category},$safeMerchant,${String.format(Locale.CHINA, "%.2f", b.amount)},${b.source},$safeRaw\n")
            }
        }, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", csvFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "导出或分享 CSV 账单"))
    }
}
