package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import com.example.qlsvien_project.databinding.LayoutFinanceBinding
import java.text.NumberFormat
import java.util.Locale

fun bindFinanceScreen(activity: MainActivity) {
    val binding = LayoutFinanceBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    binding.btnBackFromFinance.setOnClickListener {
        activity.goBack()
    }

    binding.btnConfirmBilling.setOnClickListener {
        activity.showToast("Đã gửi thông báo nhắc đóng phí KTX")
    }

    val vnFormat = NumberFormat.getInstance(Locale("vi", "VN"))

    val reg = activity.repository.listenStudents(
        onResult = { list ->
            val activeCount = list.count { it.status == "Đang ở" }
            val total = activeCount * 450_000L
            binding.tvEstimatedRevenue.text =
                "Dự thu phòng phí tháng ($activeCount SV): ${vnFormat.format(total)} đ"
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            reg.remove()
        }
    })
}