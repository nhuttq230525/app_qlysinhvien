package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import com.example.qlsvien_project.databinding.LayoutStudentDetailBinding

fun bindStudentDetailScreen(activity: MainActivity) {
    val binding = LayoutStudentDetailBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var selectedStudent: Student? = null

    binding.btnBackFromDetail.setOnClickListener {
        activity.goBack()
    }

    binding.btnViewTimeline.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STAY_TIMELINE)
    }

    binding.btnDetailEndStay.setOnClickListener {
        val student = selectedStudent ?: return@setOnClickListener
        showEndStayDialog(activity, student) { reason ->
            activity.repository.endStudentStay(
                studentId = student.id,
                reason = reason,
                onSuccess = {
                    activity.showToast("Đã kết thúc lưu trú")
                },
                onError = { e ->
                    activity.showToast("Lỗi: ${e.message}")
                }
            )
        }
    }

    val reg = activity.repository.listenStudents(
        onResult = { list ->
            val student = list.firstOrNull()
            selectedStudent = student
            if (student == null) {
                binding.tvDetailName.text = "Chưa có dữ liệu sinh viên"
                binding.btnDetailEndStay.isEnabled = false
            } else {
                binding.tvDetailName.text = student.fullName
                binding.tvDetailCode.text = "Mã sinh viên: ${student.studentCode}"
                binding.tvDetailRoom.text = "Phòng hiện tại: ${student.roomCode.ifBlank { "Chưa xếp" }}"
                binding.tvDetailPhone.text = "Số điện thoại: ${student.phone.ifBlank { "Chưa cập nhật" }}"
                binding.tvDetailStatus.text = "Trạng thái: ${student.status}"
                binding.btnDetailEndStay.isEnabled = student.status != "Đã trả phòng"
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