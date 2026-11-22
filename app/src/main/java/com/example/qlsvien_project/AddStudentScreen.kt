package com.example.qlsvien_project

import android.view.LayoutInflater
import com.example.qlsvien_project.databinding.LayoutAddStudentBinding

fun bindAddStudentScreen(activity: MainActivity) {
    val binding = LayoutAddStudentBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    binding.btnBack.setOnClickListener {
        activity.goBack()
    }

    binding.btnSaveStudent.setOnClickListener {
        val code = binding.etStudentCode.text.toString().trim()
        val name = binding.etFullName.text.toString().trim()
        val room = binding.etRoomCode.text.toString().trim()
        val phone = binding.etPhone.text.toString().trim()

        if (code.isBlank() || name.isBlank()) {
            activity.showToast("Vui lòng nhập mã sinh viên và họ tên")
            return@setOnClickListener
        }

        binding.btnSaveStudent.isEnabled = false
        val newStudent = Student(
            studentCode = code,
            fullName = name,
            roomCode = room,
            phone = phone
        )

        activity.repository.addStudent(
            student = newStudent,
            onSuccess = {
                binding.btnSaveStudent.isEnabled = true
                activity.showToast("Đã lưu sinh viên lên Firestore")
                activity.goBack()
            },
            onError = { e ->
                binding.btnSaveStudent.isEnabled = true
                activity.showToast("Lỗi lưu dữ liệu: ${e.message}")
            }
        )
    }
}