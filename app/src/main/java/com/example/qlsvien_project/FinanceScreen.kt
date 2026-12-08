package com.example.qlsvien_project

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.ItemInvoiceBinding
import com.example.qlsvien_project.databinding.LayoutFinanceBinding

enum class FinanceInvoiceStatus {
    UNPAID,
    PAID,
    OVERDUE
}

data class DormInvoice(
    val id: String,
    val code: String,
    val studentName: String,
    val roomCode: String,
    val period: String,
    val roomFee: Long,
    val electricFee: Long,
    val waterFee: Long,
    val paidAmount: Long,
    val status: FinanceInvoiceStatus
) {
    val totalFee: Long get() = roomFee + electricFee + waterFee
    val remainingAmount: Long get() = (totalFee - paidAmount).coerceAtLeast(0L)
}

private fun formatInvoiceVnd(amount: Long): String {
    val safe = if (amount < 0L) 0L else amount
    val digits = safe.toString().reversed().chunked(3).joinToString(".").reversed()
    return "$digits đ"
}
class FinanceRevenueBarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val labels = listOf("T1", "T2", "T3", "T4", "T5", "T6", "T7", "T8", "T9", "T10", "T11")
    private val values = listOf(0.26f, 0.34f, 0.38f, 0.44f, 0.50f, 0.55f, 0.60f, 0.67f, 0.75f, 0.84f, 0.96f)

    private val inactiveBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E6EEF8")
        style = Paint.Style.FILL
    }

    private val activeBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D63ED")
        style = Paint.Style.FILL
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#64748B")
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }

    private val activeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1D63ED")
        textSize = 24f
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val bottomLabelHeight = 32f
        val chartBottom = h - bottomLabelHeight
        val chartTop = 10f
        val chartHeight = (chartBottom - chartTop).coerceAtLeast(20f)

        val count = labels.size
        val slotWidth = w / count
        val barWidth = (slotWidth * 0.56f).coerceAtMost(38f)

        for (i in 0 until count) {
            val centerX = slotWidth * i + slotWidth / 2f
            val left = centerX - barWidth / 2f
            val right = centerX + barWidth / 2f
            val barTop = chartBottom - chartHeight * values[i]
            val rect = RectF(left, barTop, right, chartBottom)

            val isLast = i == count - 1
            canvas.drawRoundRect(rect, 10f, 10f, if (isLast) activeBarPaint else inactiveBarPaint)

            canvas.drawText(
                labels[i],
                centerX,
                h - 6f,
                if (isLast) activeTextPaint else textPaint
            )
        }
    }
}
class InvoiceQrPatternView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var seedText: String = "HD-2026"
        set(value) {
            field = value
            invalidate()
        }

    private val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size = minOf(width, height).toFloat()
        val grid = 7
        val cell = size / grid
        val hash = seedText.fold(17) { acc, ch -> acc * 31 + ch.code }

        // 3 góc định vị đặc trưng của QR minh họa
        drawFinder(canvas, 0f, 0f, cell)
        drawFinder(canvas, (grid - 3) * cell, 0f, cell)
        drawFinder(canvas, 0f, (grid - 3) * cell, cell)

        for (r in 0 until grid) {
            for (c in 0 until grid) {
                val inTopLeft = r < 3 && c < 3
                val inTopRight = r < 3 && c >= grid - 3
                val inBottomLeft = r >= grid - 3 && c < 3
                if (inTopLeft || inTopRight || inBottomLeft) continue

                val bit = ((hash ushr ((r * grid + c) % 24)) + r * 3 + c) and 1
                if (bit == 1) {
                    canvas.drawRect(
                        c * cell + 1f,
                        r * cell + 1f,
                        (c + 1) * cell - 1f,
                        (r + 1) * cell - 1f,
                        darkPaint
                    )
                }
            }
        }
    }

    private fun drawFinder(canvas: Canvas, x: Float, y: Float, cell: Float) {
        canvas.drawRect(x, y, x + 3 * cell, y + 3 * cell, darkPaint)
    }
}

fun bindFinanceScreen(activity: MainActivity) {
    val binding = LayoutFinanceBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var invoices = mutableListOf(
        DormInvoice(
            id = "1",
            code = "HD-2026-0845",
            studentName = "Nguyễn Minh Anh",
            roomCode = "A-101",
            period = "Tháng 11/2026",
            roomFee = 1_200_000L,
            electricFee = 130_000L,
            waterFee = 50_000L,
            paidAmount = 0L,
            status = FinanceInvoiceStatus.UNPAID
        ),
        DormInvoice(
            id = "2",
            code = "HD-2026-0842",
            studentName = "Trần Ngọc Mai",
            roomCode = "A-101",
            period = "Tháng 11/2026",
            roomFee = 1_200_000L,
            electricFee = 125_000L,
            waterFee = 50_000L,
            paidAmount = 1_375_000L,
            status = FinanceInvoiceStatus.PAID
        ),
        DormInvoice(
            id = "3",
            code = "HD-2026-0838",
            studentName = "Lê Thu Hà",
            roomCode = "A-101",
            period = "Tháng 11/2026",
            roomFee = 1_200_000L,
            electricFee = 70_000L,
            waterFee = 50_000L,
            paidAmount = 1_320_000L,
            status = FinanceInvoiceStatus.PAID
        ),
        DormInvoice(
            id = "4",
            code = "HD-2026-0825",
            studentName = "Phạm Minh Tuấn",
            roomCode = "A-105",
            period = "Tháng 10/2026",
            roomFee = 1_200_000L,
            electricFee = 320_000L,
            waterFee = 120_000L,
            paidAmount = 740_000L,
            status = FinanceInvoiceStatus.OVERDUE
        )
    )

    var showAll = true

    lateinit var adapter: FinanceInvoiceAdapter

    fun refreshSummaryAndList() {
        val listToShow = if (showAll) invoices else invoices.take(2)
        binding.btnViewAllInvoices.text = "Xem tất cả (${invoices.size})"
        adapter.submitList(listToShow)
    }

    fun openInvoiceActionDialog(invoice: DormInvoice) {
        val message = buildString {
            append("Sinh viên: ${invoice.studentName} (${invoice.roomCode})\n")
            append("Kỳ thu: ${invoice.period}\n")
            append("Phòng: ${formatInvoiceVnd(invoice.roomFee)}\n")
            append("Điện: ${formatInvoiceVnd(invoice.electricFee)}\n")
            append("Nước: ${formatInvoiceVnd(invoice.waterFee)}\n")
            append("Tổng hóa đơn: ${formatInvoiceVnd(invoice.totalFee)}\n")
            if (invoice.remainingAmount > 0L) {
                append("Còn lại: ${formatInvoiceVnd(invoice.remainingAmount)}")
            } else {
                append("Đã thanh toán đủ")
            }
        }

        val builder = AlertDialog.Builder(activity)
            .setTitle("Hóa đơn ${invoice.code}")
            .setMessage(message)
            .setNegativeButton("Đóng", null)

        if (invoice.status != FinanceInvoiceStatus.PAID) {
            builder.setPositiveButton("Xác nhận thanh toán") { _, _ ->
                invoices = invoices.map { item ->
                    if (item.id == invoice.id) {
                        item.copy(
                            paidAmount = item.totalFee,
                            status = FinanceInvoiceStatus.PAID
                        )
                    } else {
                        item
                    }
                }.toMutableList()
                refreshSummaryAndList()
                activity.showToast("Đã cập nhật thanh toán ${invoice.code}")
            }
        }
        builder.show()
    }

    adapter = FinanceInvoiceAdapter(
        onInvoiceClick = { openInvoiceActionDialog(it) },
        onQrClick = { openInvoiceActionDialog(it) }
    )

    binding.rvInvoices.layoutManager = LinearLayoutManager(activity)
    binding.rvInvoices.adapter = adapter

    binding.btnBackFinance.setOnClickListener {
        activity.navigateTo(DormitoryScreen.OVERVIEW)
    }

    binding.btnFinanceMore.setOnClickListener {
        activity.showToast("Đang hiển thị dữ liệu thu chi kỳ hiện tại")
    }

    binding.tvBillingMonth.setOnClickListener {
        activity.showToast("Kỳ hóa đơn: Tháng 11/2026")
    }

    binding.btnViewAllInvoices.setOnClickListener {
        showAll = !showAll
        refreshSummaryAndList()
    }

    refreshSummaryAndList()
}

private class FinanceInvoiceAdapter(
    private val onInvoiceClick: (DormInvoice) -> Unit,
    private val onQrClick: (DormInvoice) -> Unit
) : RecyclerView.Adapter<FinanceInvoiceAdapter.InvoiceViewHolder>() {

    private var items: List<DormInvoice> = emptyList()

    fun submitList(newItems: List<DormInvoice>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): InvoiceViewHolder {
        val binding = ItemInvoiceBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return InvoiceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: InvoiceViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class InvoiceViewHolder(
        private val itemBinding: ItemInvoiceBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(invoice: DormInvoice) {
            itemBinding.tvInvoiceCode.text = invoice.code
            itemBinding.tvInvoiceStudentRoom.text = "${invoice.studentName} · ${invoice.roomCode}"
            itemBinding.tvInvoicePeriod.text = invoice.period
            itemBinding.ivInvoiceQr.seedText = invoice.code

            itemBinding.tvRoomFee.text = formatInvoiceVnd(invoice.roomFee)
            itemBinding.tvElectricFee.text = formatInvoiceVnd(invoice.electricFee)
            itemBinding.tvWaterFee.text = formatInvoiceVnd(invoice.waterFee)

            when (invoice.status) {
                FinanceInvoiceStatus.UNPAID -> {
                    itemBinding.tvInvoiceStatus.text = "Chưa thanh toán"
                    itemBinding.tvInvoiceStatus.setBackgroundColor(Color.parseColor("#FEF2F2"))
                    itemBinding.tvInvoiceStatus.setTextColor(Color.parseColor("#EF4444"))
                    itemBinding.tvTotalFee.text = formatInvoiceVnd(invoice.totalFee)
                    itemBinding.tvTotalFee.setTextColor(Color.parseColor("#EF4444"))
                    itemBinding.rowPaidAmount.visibility = View.GONE
                    itemBinding.rowRemainingAmount.visibility = View.GONE
                }

                FinanceInvoiceStatus.PAID -> {
                    itemBinding.tvInvoiceStatus.text = "Đã thanh toán"
                    itemBinding.tvInvoiceStatus.setBackgroundColor(Color.parseColor("#ECFDF5"))
                    itemBinding.tvInvoiceStatus.setTextColor(Color.parseColor("#16A34A"))
                    itemBinding.tvTotalFee.text = formatInvoiceVnd(invoice.totalFee)
                    itemBinding.tvTotalFee.setTextColor(Color.parseColor("#0F172A"))
                    itemBinding.rowPaidAmount.visibility = View.GONE
                    itemBinding.rowRemainingAmount.visibility = View.GONE
                }

                FinanceInvoiceStatus.OVERDUE -> {
                    itemBinding.tvInvoiceStatus.text = "Quá hạn"
                    itemBinding.tvInvoiceStatus.setBackgroundColor(Color.parseColor("#FEF2F2"))
                    itemBinding.tvInvoiceStatus.setTextColor(Color.parseColor("#EF4444"))
                    itemBinding.tvTotalFee.text = formatInvoiceVnd(invoice.totalFee)
                    itemBinding.tvTotalFee.setTextColor(Color.parseColor("#EF4444"))
                    itemBinding.rowPaidAmount.visibility = View.VISIBLE
                    itemBinding.rowRemainingAmount.visibility = View.VISIBLE
                    itemBinding.tvPaidAmount.text = formatInvoiceVnd(invoice.paidAmount)
                    itemBinding.tvRemainingAmount.text = formatInvoiceVnd(invoice.remainingAmount)
                }
            }

            itemBinding.root.setOnClickListener { onInvoiceClick(invoice) }
            itemBinding.btnInvoiceQr.setOnClickListener { onQrClick(invoice) }
        }
    }
}