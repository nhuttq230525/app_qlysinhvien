package com.example.qlsvien_project

import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import com.example.qlsvien_project.databinding.DialogEndStayBinding

fun showEndStayDialog(
    context: Context,
    student: Student,
    onConfirm: (reason: String) -> Unit
) {
    val dialog = Dialog(context)
    val binding = DialogEndStayBinding.inflate(LayoutInflater.from(context))
    dialog.setContentView(binding.root)
    dialog.window?.setLayout(
        (context.resources.displayMetrics.widthPixels * 0.9).toInt(),
        android.view.ViewGroup.LayoutParams.WRAP_CONTENT
    )

    binding.tvDialogMessage.text =
        "Xác nhận kết thúc lưu trú cho ${student.fullName} (${student.studentCode})?"

    binding.btnCancelEndStay.setOnClickListener {
        dialog.dismiss()
    }

    binding.btnConfirmEndStay.setOnClickListener {
        val reason = binding.etEndStayReason.text.toString().trim()
        dialog.dismiss()
        onConfirm(reason)
    }

    dialog.show()
}