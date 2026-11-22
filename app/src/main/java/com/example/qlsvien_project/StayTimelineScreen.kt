package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import com.example.qlsvien_project.databinding.LayoutStayTimelineBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun bindStayTimelineScreen(activity: MainActivity) {
    val binding = LayoutStayTimelineBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    binding.btnBackFromTimeline.setOnClickListener {
        activity.goBack()
    }

    val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    val reg = activity.repository.listenStudents(
        onResult = { list ->
            if (list.isEmpty()) {
                binding.tvTimelineContent.text = "Chưa có lịch sử lưu trú nào."
            } else {
                val lines = list.joinToString("\n\n") { s ->
                    val startStr = formatter.format(Date(s.createdAt))
                    val endStr = s.endStayDate?.let {
                        "\n• Trả phòng: ${formatter.format(Date(it))} (${s.endStayReason.ifBlank { "Không lý do" }})"
                    }.orEmpty()
                    "• ${s.fullName} (${s.studentCode}) - ${s.status}\n  Đăng ký: $startStr$endStr"
                }
                binding.tvTimelineContent.text = lines
            }
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            reg.remove()
        }
    })
}