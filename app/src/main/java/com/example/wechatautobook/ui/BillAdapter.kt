package com.example.wechatautobook.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.wechatautobook.databinding.ItemBillBinding
import com.example.wechatautobook.model.BillRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BillAdapter(
    private val onLongClick: (BillRecord) -> Unit
) : RecyclerView.Adapter<BillAdapter.BillViewHolder>() {

    private val items = mutableListOf<BillRecord>()
    private val dateFormat = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

    fun submitList(newItems: List<BillRecord>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BillViewHolder {
        val binding = ItemBillBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return BillViewHolder(binding)
    }

    override fun onBindViewHolder(holder: BillViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class BillViewHolder(private val binding: ItemBillBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BillRecord) {
            binding.tvCategoryBadge.text = item.category
            binding.tvMerchant.text = item.merchant
            binding.tvTimeAndSource.text = "${dateFormat.format(Date(item.timestamp))} · ${item.source}"
            binding.tvAmount.text = String.format(Locale.CHINA, "-¥%.2f", item.amount)

            binding.root.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }
    }
}
