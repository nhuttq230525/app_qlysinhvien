package com.example.qlsvien_project

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.DialogCreateInvoiceBinding
import com.example.qlsvien_project.databinding.ItemInvoiceBinding
import com.example.qlsvien_project.databinding.LayoutFinanceBinding
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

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
    val otherFee: Long = 0L,
    val paidAmount: Long,
    val status: FinanceInvoiceStatus
) {
    val totalFee: Long get() = roomFee + electricFee + waterFee + otherFee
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

fun showCreateInvoiceDialog(
    activity: MainActivity,
    studentId: String,
    studentName: String,
    roomCode: String,
    defaultPeriod: String = "Tháng 12/2026"
) {
    val dialogBinding = DialogCreateInvoiceBinding.inflate(LayoutInflater.from(activity))
    val roomText = roomCode.ifBlank { "Chưa xếp phòng" }

    dialogBinding.tvInvoiceDialogTitle.text = "Tạo hóa đơn"
    dialogBinding.tvInvoiceDialogSubtitle.text = "$studentName · Phòng $roomText"
    dialogBinding.etInvoicePeriod.setText(defaultPeriod)
    dialogBinding.etInvoiceRoomFee.setText("0")
    dialogBinding.etInvoiceElectricFee.setText("0")
    dialogBinding.etInvoiceWaterFee.setText("0")
    dialogBinding.etInvoiceOtherFee.setText("0")

    fun currentTotal(): Long {
        val r = dialogBinding.etInvoiceRoomFee.text.toString().trim().toLongOrNull() ?: 0L
        val e = dialogBinding.etInvoiceElectricFee.text.toString().trim().toLongOrNull() ?: 0L
        val w = dialogBinding.etInvoiceWaterFee.text.toString().trim().toLongOrNull() ?: 0L
        val o = dialogBinding.etInvoiceOtherFee.text.toString().trim().toLongOrNull() ?: 0L
        return r + e + w + o
    }

    fun updatePreviewTotal() {
        dialogBinding.tvInvoicePreviewTotal.text = formatInvoiceVnd(currentTotal())
    }

    val watcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            updatePreviewTotal()
        }
        override fun afterTextChanged(s: Editable?) = Unit
    }

    dialogBinding.etInvoiceRoomFee.addTextChangedListener(watcher)
    dialogBinding.etInvoiceElectricFee.addTextChangedListener(watcher)
    dialogBinding.etInvoiceWaterFee.addTextChangedListener(watcher)
    dialogBinding.etInvoiceOtherFee.addTextChangedListener(watcher)
    updatePreviewTotal()

    val dialog = AlertDialog.Builder(activity)
        .setView(dialogBinding.root)
        .create()
    dialog.window?.setBackgroundDrawable(
        ContextCompat.getDrawable(activity, android.R.color.transparent)
            ?: ColorDrawable(Color.TRANSPARENT)
    )

    dialogBinding.btnCancelCreateInvoice.setOnClickListener { dialog.dismiss() }

    dialogBinding.btnConfirmCreateInvoice.setOnClickListener {
        val period = dialogBinding.etInvoicePeriod.text.toString().trim().ifBlank { defaultPeriod }
        val roomFee = dialogBinding.etInvoiceRoomFee.text.toString().trim().toLongOrNull() ?: 0L
        val electricFee = dialogBinding.etInvoiceElectricFee.text.toString().trim().toLongOrNull() ?: 0L
        val waterFee = dialogBinding.etInvoiceWaterFee.text.toString().trim().toLongOrNull() ?: 0L
        val otherFee = dialogBinding.etInvoiceOtherFee.text.toString().trim().toLongOrNull() ?: 0L

        val totalFee = roomFee + electricFee + waterFee + otherFee
        if (totalFee <= 0L) {
            activity.showToast("Vui lòng nhập số tiền hóa đơn lớn hơn 0")
            return@setOnClickListener
        }

        val code = "HD-${System.currentTimeMillis().toString().takeLast(6)}"
        val docRef = FirebaseFirestore.getInstance()
            .collection("invoices")
            .document()

        val invoiceData = mapOf(
            "id" to docRef.id,
            "code" to code,
            "studentId" to studentId,
            "studentName" to studentName,
            "roomCode" to roomCode,
            "period" to period,
            "roomFee" to roomFee,
            "electricFee" to electricFee,
            "waterFee" to waterFee,
            "otherFee" to otherFee,
            "paidAmount" to 0L,
            "status" to "UNPAID",
            "createdAt" to FieldValue.serverTimestamp()
        )

        docRef.set(invoiceData)
            .addOnSuccessListener {
                activity.showToast("Đã tạo hóa đơn $code cho $studentName")
                dialog.dismiss()
            }
            .addOnFailureListener { e ->
                activity.showToast("Lỗi tạo hóa đơn: ${e.message}")
            }
    }

    dialog.show()
}

fun bindFinanceScreen(activity: MainActivity) {
    val binding = LayoutFinanceBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val db = FirebaseFirestore.getInstance()
    var invoices: List<DormInvoice> = emptyList()
    var statusFilter: FinanceInvoiceStatus? = null
    var showAll = true

    lateinit var adapter: FinanceInvoiceAdapter

    fun parseStatus(raw: String?, paid: Long, total: Long): FinanceInvoiceStatus {
        val s = raw.orEmpty().trim().uppercase()
        return when {
            s == "PAID" || s.contains("ĐÃ THANH TOÁN") || (total > 0L && paid >= total) ->
                FinanceInvoiceStatus.PAID
            s == "OVERDUE" || s.contains("QUÁ HẠN") ->
                FinanceInvoiceStatus.OVERDUE
            else ->
                FinanceInvoiceStatus.UNPAID
        }
    }

    fun mapDocToInvoice(doc: DocumentSnapshot): DormInvoice {
        val code = doc.getString("code").orEmpty().ifBlank { doc.id }
        val studentName = doc.getString("studentName").orEmpty().ifBlank { "Sinh viên" }
        val roomCode = doc.getString("roomCode").orEmpty().ifBlank { "-" }
        val period = doc.getString("period").orEmpty().ifBlank { "Kỳ hiện tại" }
        val roomFee = doc.getLong("roomFee") ?: 0L
        val electricFee = doc.getLong("electricFee") ?: 0L
        val waterFee = doc.getLong("waterFee") ?: 0L
        val otherFee = doc.getLong("otherFee") ?: 0L
        val paidAmount = doc.getLong("paidAmount") ?: 0L
        val total = roomFee + electricFee + waterFee + otherFee
        val status = parseStatus(doc.getString("status"), paidAmount, total)

        return DormInvoice(
            id = doc.id,
            code = code,
            studentName = studentName,
            roomCode = roomCode,
            period = period,
            roomFee = roomFee,
            electricFee = electricFee,
            waterFee = waterFee,
            otherFee = otherFee,
            paidAmount = if (status == FinanceInvoiceStatus.PAID && paidAmount < total) total else paidAmount,
            status = status
        )
    }

    fun filteredInvoices(): List<DormInvoice> {
        return when (statusFilter) {
            null -> invoices
            FinanceInvoiceStatus.PAID -> invoices.filter { it.status == FinanceInvoiceStatus.PAID }
            FinanceInvoiceStatus.UNPAID, FinanceInvoiceStatus.OVERDUE ->
                invoices.filter { it.status != FinanceInvoiceStatus.PAID }
            else -> invoices
        }
    }

    fun refreshSummaryAndList() {
        val collectedSum = invoices.sumOf { inv ->
            if (inv.status == FinanceInvoiceStatus.PAID) inv.totalFee else inv.paidAmount
        }
        val unpaidDebtSum = invoices.filter { it.status != FinanceInvoiceStatus.PAID }
            .sumOf { it.remainingAmount }
        val paidCount = invoices.count { it.status == FinanceInvoiceStatus.PAID }
        val pendingCount = invoices.count { it.status != FinanceInvoiceStatus.PAID }

        binding.tvCollectedThisMonth.text = formatInvoiceVnd(collectedSum)
        binding.tvUnpaidDebtTotal.text = formatInvoiceVnd(unpaidDebtSum)
        binding.tvPaidInvoicesCount.text = paidCount.toString()
        binding.tvPendingInvoicesCount.text = pendingCount.toString()

        val matched = filteredInvoices()
        val listToShow = if (showAll) matched else matched.take(2)
        val filterLabel = when (statusFilter) {
            FinanceInvoiceStatus.PAID -> "Đã thu"
            FinanceInvoiceStatus.UNPAID, FinanceInvoiceStatus.OVERDUE -> "Chờ thu"
            else -> "Tất cả"
        }
        binding.btnViewAllInvoices.text = if (showAll) {
            "$filterLabel (${matched.size})"
        } else {
            "Xem tất cả (${matched.size})"
        }
        adapter.submitList(listToShow)
    }

    fun openInvoiceActionDialog(invoice: DormInvoice) {
        val message = buildString {
            append("Sinh viên: ${invoice.studentName} (${invoice.roomCode})\n")
            append("Kỳ thu: ${invoice.period}\n")
            append("Phòng: ${formatInvoiceVnd(invoice.roomFee)}\n")
            append("Điện: ${formatInvoiceVnd(invoice.electricFee)}\n")
            append("Nước: ${formatInvoiceVnd(invoice.waterFee)}\n")
            append("Chi phí khác: ${formatInvoiceVnd(invoice.otherFee)}\n")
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
            val methods = arrayOf("Tiền mặt", "Chuyển khoản")
            var selectedMethodIndex = 0
            builder.setSingleChoiceItems(methods, 0) { _, which ->
                selectedMethodIndex = which
            }
            builder.setPositiveButton("Xác nhận thanh toán") { _, _ ->
                val updates = mapOf(
                    "paidAmount" to invoice.totalFee,
                    "status" to "PAID",
                    "paymentMethod" to methods[selectedMethodIndex],
                    "paidAt" to FieldValue.serverTimestamp()
                )
                db.collection("invoices")
                    .document(invoice.id)
                    .set(updates, SetOptions.merge())
                    .addOnSuccessListener {
                        activity.showToast("Đã thu ${invoice.code} (${methods[selectedMethodIndex]})")
                    }
                    .addOnFailureListener { e ->
                        activity.showToast("Lỗi cập nhật thanh toán: ${e.message}")
                    }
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

    binding.cardPaidCount.setOnClickListener {
        statusFilter = if (statusFilter == FinanceInvoiceStatus.PAID) null else FinanceInvoiceStatus.PAID
        showAll = true
        refreshSummaryAndList()
    }

    binding.cardPendingCount.setOnClickListener {
        statusFilter = if (statusFilter == FinanceInvoiceStatus.UNPAID) null else FinanceInvoiceStatus.UNPAID
        showAll = true
        refreshSummaryAndList()
    }

    binding.btnFinanceMore.setOnClickListener {
        statusFilter = null
        showAll = true
        refreshSummaryAndList()
        activity.showToast("Hiển thị toàn bộ hóa đơn")
    }

    binding.tvBillingMonth.setOnClickListener {
        activity.showToast("Kỳ hóa đơn: Tháng 12/2026")
    }

    binding.btnViewAllInvoices.setOnClickListener {
        showAll = !showAll
        refreshSummaryAndList()
    }

    refreshSummaryAndList()

    val invoiceReg = db.collection("invoices")
        .addSnapshotListener { snap, error ->
            if (error != null) {
                activity.showToast("Lỗi tải hóa đơn: ${error.message}")
                return@addSnapshotListener
            }
            invoices = snap?.documents?.map { mapDocToInvoice(it) }.orEmpty()
            refreshSummaryAndList()
        }

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            invoiceReg.remove()
        }
    })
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