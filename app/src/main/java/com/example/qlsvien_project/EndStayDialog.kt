package com.example.qlsvien_project

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import com.example.qlsvien_project.databinding.DialogEndStayBinding
import java.util.Calendar
import java.util.Locale

private fun initialsForEndStay(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "SV"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private fun formatVnd(amount: Long): String {
    val safe = if (amount < 0L) 0L else amount
    val digits = safe.toString().reversed().chunked(3).joinToString(".").reversed()
    return "$digits đ"
}

fun showEndStayDialog(
    context: Context,
    student: Student,
    onConfirm: (reason: String) -> Unit
) {
    val dialog = Dialog(context)
    val binding = DialogEndStayBinding.inflate(LayoutInflater.from(context))
    dialog.setContentView(binding.root)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    dialog.window?.setLayout(
        (context.resources.displayMetrics.widthPixels * 0.92).toInt(),
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    val roomText = student.roomCode.ifBlank { "Chưa xếp phòng" }
    val bedText = student.bedCode.ifBlank { "Giường 01" }
    val majorText = student.majorClass.ifBlank { "Sinh viên KTX" }
    val buildingText = if (student.building.isNotBlank()) "Tòa ${student.building} · " else ""

    binding.tvDialogAvatar.text = initialsForEndStay(student.fullName)
    binding.tvDialogStudentName.text = student.fullName
    binding.tvDialogStudentMeta.text = "MSSV ${student.studentCode} · $majorText"
    binding.tvDialogRoomBed.text = "$buildingText$roomText · $bedText"

    // Chọn ngày trả phòng
    binding.tvCheckOutDate.setOnClickListener {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                binding.tvCheckOutDate.text = String.format(
                    Locale.getDefault(),
                    "%02d/%02d/%04d",
                    dayOfMonth,
                    month + 1,
                    year
                )
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    // Gợi ý nhanh lý do kết thúc khi nhấn giữ hoặc chọn
    val quickReasons = arrayOf(
        "Chuyển nơi ở theo nguyện vọng",
        "Hết hạn hợp đồng lưu trú",
        "Tốt nghiệp / Hoàn thành khóa học",
        "Lý do cá nhân"
    )
    binding.etEndStayReason.setOnLongClickListener {
        AlertDialog.Builder(context)
            .setTitle("Chọn lý do kết thúc")
            .setItems(quickReasons) { _, which ->
                binding.etEndStayReason.setText(quickReasons[which])
            }
            .show()
        true
    }

    // Đối soát tài chính mẫu khớp Figma
    val roomDebt = 1_200_000L
    val utilityDebt = 180_000L
    val totalDebt = roomDebt + utilityDebt
    val collectedDeposit = 1_500_000L
    val refundEstimate = (collectedDeposit - totalDebt).coerceAtLeast(0L)

    binding.tvRoomDebt.text = formatVnd(roomDebt)
    binding.tvUtilityDebt.text = formatVnd(utilityDebt)
    binding.tvCollectedDeposit.text = formatVnd(collectedDeposit)
    binding.tvRefundEstimate.text = formatVnd(refundEstimate)
    binding.tvSettlementNote.text = "Đã trừ ${formatVnd(totalDebt)} công nợ vào tiền cọc."

    binding.tvDialogMessage.text =
        "Chỉ kết thúc lưu trú cho ${student.fullName}. Hồ sơ và lịch sử thanh toán vẫn được giữ nguyên, không bị xóa."

    binding.btnCloseEndStay.setOnClickListener { dialog.dismiss() }
    binding.btnCancelEndStay.setOnClickListener { dialog.dismiss() }

    binding.btnConfirmEndStay.setOnClickListener {
        val reason = binding.etEndStayReason.text.toString().trim()
        val checkOutDate = binding.tvCheckOutDate.text.toString().trim()
        val finalReason = if (reason.isBlank()) {
            "Kết thúc lưu trú ($checkOutDate)"
        } else {
            "$reason ($checkOutDate)"
        }
        dialog.dismiss()
        onConfirm(finalReason)
    }

    dialog.show()
}