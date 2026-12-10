package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import com.example.qlsvien_project.databinding.LayoutOverviewBinding
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private data class OverviewStats(
    val totalStudents: Int = 0,
    val totalRooms: Int = 0,
    val freeBeds: Int = 0,
    val occupiedRooms: Int = 0,
    val vacantRooms: Int = 0,
    val maintenanceRooms: Int = 0
)

private data class OverviewInvoiceItem(
    val id: String = "",
    val studentName: String = "",
    val roomCode: String = "",
    val period: String = "",
    val totalFee: Double = 0.0,
    val remainingAmount: Double = 0.0,
    val status: String = "UNPAID",
    val createdAt: Long = 0L
)

private fun isActiveStudentForOverview(status: String): Boolean {
    val s = status.trim().lowercase()
    return !s.contains("kết thúc") &&
            !s.contains("trả phòng") &&
            !s.contains("rời") &&
            !s.contains("hủy")
}

private fun isMaintenanceRoomForOverview(room: DormRoom): Boolean {
    if (room.isMaintenance) return true
    val combined = "${room.status} ${room.note}".lowercase()
    return combined.contains("bảo trì") || combined.contains("sửa")
}

private fun normalizeOverviewRoomCode(raw: String): String {
    val clean = raw.trim().uppercase()
    if ("-" in clean) return clean
    return if (clean.length >= 2 && clean[0].isLetter()) {
        "${clean[0]}-${clean.substring(1)}"
    } else {
        clean
    }
}

private fun isInvoicePaid(status: String): Boolean {
    val s = status.trim().uppercase()
    return s == "PAID" ||
            s.contains("ĐÃ THANH TOÁN") ||
            s.contains("DA THANH TOAN") ||
            s.contains("ĐÃ THU") ||
            s.contains("DA THU")
}

private fun extractNumberField(doc: DocumentSnapshot, vararg keys: String): Double {
    for (key in keys) {
        val raw = doc.get(key) ?: continue
        when (raw) {
            is Number -> return raw.toDouble()
            is String -> raw.replace(".", "")
                .replace(",", "")
                .replace("đ", "", ignoreCase = true)
                .trim()
                .toDoubleOrNull()
                ?.let { return it }
        }
    }
    return 0.0
}

private fun extractCreatedAtMillis(doc: DocumentSnapshot): Long {
    val raw = doc.get("createdAt") ?: return 0L
    return when (raw) {
        is Number -> raw.toLong()
        is Timestamp -> raw.toDate().time
        is Date -> raw.time
        is String -> raw.toLongOrNull() ?: 0L
        else -> 0L
    }
}

/**
 * Trả về chỉ số tháng 0..11 (0 = T1 .. 9 = T10 .. 11 = T12).
 * Ưu tiên đọc từ chuỗi `period` (VD: "Tháng 10/2026", "10/2026", "T10"), nếu không có thì fallback về `createdAt`.
 */
private fun resolveInvoiceMonthIndex(period: String, createdAt: Long): Int {
    val clean = period.trim().lowercase()

    val slashMatch = Regex("""(?:tháng\s*|t|^|\s)(1[0-2]|0?[1-9])(?:\s*/|\s*-|\s|$)""").find(clean)
    val monthNumber = slashMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (monthNumber != null && monthNumber in 1..12) {
        return monthNumber - 1
    }

    val cal = Calendar.getInstance().apply {
        timeInMillis = if (createdAt > 0L) createdAt else System.currentTimeMillis()
    }
    return cal.get(Calendar.MONTH)
}

private fun formatVndOverview(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("vi", "VN"))
    return "${nf.format(amount.toLong())} đ"
}

private fun formatRevenueCompactOverview(amount: Double): String {
    val millions = amount / 1_000_000.0
    return if (millions >= 1.0) {
        val formatted = String.format(Locale("vi", "VN"), "%.1f", millions).removeSuffix(",0")
        "$formatted triệu đ"
    } else {
        formatVndOverview(amount)
    }
}

private fun computeOverviewStats(rooms: List<DormRoom>, students: List<Student>): OverviewStats {
    val activeStudents = students.filter {
        it.roomCode.isNotBlank() && isActiveStudentForOverview(it.status)
    }
    val studentsByRoom = activeStudents.groupBy { normalizeOverviewRoomCode(it.roomCode) }

    var freeBedsSum = 0
    var occupiedRoomCount = 0
    var vacantRoomCount = 0
    var maintenanceRoomCount = 0

    rooms.forEach { room ->
        val code = normalizeOverviewRoomCode(room.code)
        val cap = if (room.capacity > 0) room.capacity else 4
        val activeInRoom = studentsByRoom[code].orEmpty().size.coerceAtMost(cap)

        when {
            isMaintenanceRoomForOverview(room) -> {
                maintenanceRoomCount++
            }
            activeInRoom > 0 -> {
                occupiedRoomCount++
                freeBedsSum += (cap - activeInRoom).coerceAtLeast(0)
            }
            else -> {
                vacantRoomCount++
                freeBedsSum += cap
            }
        }
    }

    return OverviewStats(
        totalStudents = students.size,
        totalRooms = rooms.size,
        freeBeds = freeBedsSum,
        occupiedRooms = occupiedRoomCount,
        vacantRooms = vacantRoomCount,
        maintenanceRooms = maintenanceRoomCount
    )
}

fun bindOverviewScreen(activity: MainActivity) {
    val binding = LayoutOverviewBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val db = FirebaseFirestore.getInstance()
    var latestRooms: List<DormRoom> = emptyList()
    var latestStudents: List<Student> = emptyList()
    var latestInvoices: List<OverviewInvoiceItem> = emptyList()

    binding.cardAttentionDebt.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    binding.tvViewDebts.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    runCatching {
        val sdf = SimpleDateFormat("EEEE, dd 'tháng' MM, yyyy", Locale("vi", "VN"))
        binding.tvCurrentDate.text = sdf.format(Date()).replaceFirstChar { it.uppercase() }
    }

    fun renderStats(stats: OverviewStats) {
        binding.tvKpiStudents.text = stats.totalStudents.toString()
        binding.tvKpiTotalRooms.text = stats.totalRooms.toString()
        binding.tvKpiFreeBeds.text = stats.freeBeds.toString()
        binding.tvKpiOccupiedRooms.text = stats.occupiedRooms.toString()

        binding.tvRoomCountLink.text = "${stats.totalRooms} phòng"
        binding.tvLegendOccupied.text = stats.occupiedRooms.toString()
        binding.tvLegendVacant.text = stats.vacantRooms.toString()
        binding.tvLegendMaintenance.text = stats.maintenanceRooms.toString()

        binding.donutRoomStatus.setRoomStats(
            occupied = stats.occupiedRooms,
            vacant = stats.vacantRooms,
            maintenance = stats.maintenanceRooms
        )
    }

    fun renderInvoiceSummary(invoices: List<OverviewInvoiceItem>) {
        val paidInvoices = invoices.filter { isInvoicePaid(it.status) }
        val unpaidInvoices = invoices.filter { !isInvoicePaid(it.status) }

        val totalPaidRevenue = paidInvoices.sumOf { inv ->
            if (inv.totalFee > 0.0) inv.totalFee else inv.remainingAmount
        }
        val totalDebt = unpaidInvoices.sumOf { inv ->
            if (inv.remainingAmount > 0.0) inv.remainingAmount else inv.totalFee
        }

        binding.tvMonthlyRevenueValue.text = formatRevenueCompactOverview(totalPaidRevenue)

        // Doanh thu đã thanh toán theo từng tháng 0..11 (T1..T12)
        val revenueByMonth = DoubleArray(12) { 0.0 }
        paidInvoices.forEach { inv ->
            val monthIdx = resolveInvoiceMonthIndex(inv.period, inv.createdAt)
            val amt = if (inv.totalFee > 0.0) inv.totalFee else inv.remainingAmount
            revenueByMonth[monthIdx] += amt
        }

        // 6 cột biểu đồ: T6..T11 -> monthIdx 5..10
        val monthBucketsMillions = (0 until 6).map { idx ->
            (revenueByMonth[idx + 5] / 1_000_000.0).toFloat()
        }
        binding.barChartRevenue.setMonthlyValues(monthBucketsMillions)

        // So sánh T11 (index 10) với T10 (index 9), hoặc tháng mới nhất có dữ liệu với tháng trước đó
        val compareIdx = if (revenueByMonth[10] > 0.0 || revenueByMonth[9] > 0.0) {
            10
        } else {
            revenueByMonth.indices.lastOrNull { revenueByMonth[it] > 0.0 } ?: 10
        }
        val prevIdx = if (compareIdx == 0) 11 else compareIdx - 1
        val currRev = revenueByMonth[compareIdx]
        val prevRev = revenueByMonth[prevIdx]
        val prevLabel = "T${prevIdx + 1}"

        binding.tvRevenueDelta.text = when {
            prevRev > 0.0 -> {
                val pct = ((currRev - prevRev) / prevRev) * 100.0
                val sign = if (pct >= 0) "↗ +" else "↘ "
                val fmt = String.format(Locale("vi", "VN"), "%.1f", abs(pct)).replace(".", ",")
                "$sign$fmt% so với $prevLabel"
            }
            currRev > 0.0 -> "↗ +100,0% so với $prevLabel"
            else -> "0,0% so với $prevLabel"
        }

        binding.tvUnpaidBillsTitle.text = "${unpaidInvoices.size} hóa đơn chưa thanh toán"
        binding.tvTotalDebtAmount.text = "Tổng công nợ: ${formatVndOverview(totalDebt)}"

        val topDebt = unpaidInvoices.firstOrNull()
        binding.tvDebtSampleStudent.text = if (topDebt != null) {
            val amt = if (topDebt.remainingAmount > 0.0) topDebt.remainingAmount else topDebt.totalFee
            val name = topDebt.studentName.ifBlank { "Sinh viên" }
            val room = topDebt.roomCode.ifBlank { "Chưa xếp" }
            "$name · $room · ${formatVndOverview(amt)}"
        } else {
            "Tất cả hóa đơn đã được thanh toán"
        }
    }

    renderStats(OverviewStats())
    renderInvoiceSummary(emptyList())

    val studentReg = activity.repository.listenStudents(
        onResult = { students ->
            latestStudents = students
            renderStats(computeOverviewStats(latestRooms, latestStudents))
        },
        onError = { e ->
            activity.showToast("Lỗi tải số liệu sinh viên: ${e.message}")
        }
    )

    val roomReg = activity.repository.listenRooms(
        onResult = { rooms ->
            latestRooms = rooms
            renderStats(computeOverviewStats(latestRooms, latestStudents))
        },
        onError = { e ->
            activity.showToast("Lỗi tải số liệu phòng: ${e.message}")
        }
    )

    val invoiceReg = db.collection("invoices")
        .addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            latestInvoices = snapshot.documents.map { doc ->
                val fee = extractNumberField(
                    doc,
                    "totalFee",
                    "totalAmount",
                    "amount",
                    "paidAmount",
                    "fee"
                )
                val rem = extractNumberField(
                    doc,
                    "remainingAmount",
                    "debtAmount",
                    "unpaidAmount"
                )
                OverviewInvoiceItem(
                    id = doc.id,
                    studentName = doc.getString("studentName")
                        ?: doc.getString("fullName")
                        ?: "",
                    roomCode = doc.getString("roomCode")
                        ?: doc.getString("room")
                        ?: "",
                    period = doc.getString("period")
                        ?: doc.getString("month")
                        ?: "",
                    totalFee = fee,
                    remainingAmount = rem,
                    status = doc.getString("status").orEmpty().ifBlank { "UNPAID" },
                    createdAt = extractCreatedAtMillis(doc)
                )
            }.sortedByDescending { it.createdAt }
            renderInvoiceSummary(latestInvoices)
        }

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentReg.remove()
            roomReg.remove()
            invoiceReg.remove()
        }
    })
}