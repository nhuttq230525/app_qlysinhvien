package com.example.qlsvien_project

import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import com.example.qlsvien_project.databinding.LayoutAccountBinding

private fun adminInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "HN"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

fun bindAccountScreen(activity: MainActivity) {
    val binding = LayoutAccountBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var adminName = "Trần Hoàng Nam"
    var adminEmail = "nam.th@ktx.edu.vn"

    fun refreshAdminHeader() {
        binding.tvAdminName.text = adminName
        binding.tvAdminEmail.text = adminEmail
        binding.tvAdminAvatar.text = adminInitials(adminName)
    }

    refreshAdminHeader()

    // Cập nhật số phòng thực tế từ Firestore nếu có
    val roomListener = activity.repository.listenRooms(
        onResult = { rooms ->
            if (rooms.isNotEmpty()) {
                binding.tvScopeRoomCount.text = "${rooms.size} phòng"
            }
        },
        onError = { /* giữ giá trị mặc định 120 phòng */ }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            roomListener.remove()
        }
    })

    fun openEditAdminDialog() {
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        val etName = EditText(activity).apply {
            hint = "Họ và tên"
            setText(adminName)
        }
        val etEmail = EditText(activity).apply {
            hint = "Email"
            setText(adminEmail)
        }
        container.addView(etName)
        container.addView(etEmail)

        AlertDialog.Builder(activity)
            .setTitle("Chỉnh sửa thông tin Admin")
            .setView(container)
            .setPositiveButton("Lưu") { _, _ ->
                val newName = etName.text.toString().trim()
                val newEmail = etEmail.text.toString().trim()
                if (newName.isNotEmpty()) adminName = newName
                if (newEmail.isNotEmpty()) adminEmail = newEmail
                refreshAdminHeader()
                activity.showToast("Đã cập nhật thông tin tài khoản")
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    binding.btnQuickEditProfile.setOnClickListener { openEditAdminDialog() }
    binding.rowEditInfo.setOnClickListener { openEditAdminDialog() }

    binding.rowChangePassword.setOnClickListener {
        val etNewPass = EditText(activity).apply {
            hint = "Nhập mật khẩu mới"
        }
        AlertDialog.Builder(activity)
            .setTitle("Đổi mật khẩu")
            .setView(etNewPass)
            .setPositiveButton("Xác nhận") { _, _ ->
                if (etNewPass.text.toString().trim().length < 6) {
                    activity.showToast("Mật khẩu mới cần ít nhất 6 ký tự")
                } else {
                    activity.showToast("Đã đổi mật khẩu thành công")
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    binding.switchExpiryAlert.setOnCheckedChangeListener { _, isChecked ->
        activity.showToast(
            if (isChecked) "Đã bật thông báo hết hạn phòng"
            else "Đã tắt thông báo hết hạn phòng"
        )
    }

    binding.switchInvoiceReminder.setOnCheckedChangeListener { _, isChecked ->
        activity.showToast(
            if (isChecked) "Đã bật nhắc nhở hóa đơn"
            else "Đã tắt nhắc nhở hóa đơn"
        )
    }

    binding.btnAccountNotification.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    binding.rowHelpCenter.setOnClickListener {
        AlertDialog.Builder(activity)
            .setTitle("Trung tâm trợ giúp")
            .setMessage(
                "• Quản lý sinh viên: thêm hồ sơ, chuyển phòng, kết thúc lưu trú và đối soát cọc.\n" +
                        "• Quản lý phòng: lọc theo tòa/tầng, thêm phòng mới và theo dõi công suất.\n" +
                        "• Tài chính & chuyển phòng: duyệt yêu cầu và theo dõi hóa đơn."
            )
            .setPositiveButton("Đóng", null)
            .show()
    }

    binding.rowSupportContact.setOnClickListener {
        AlertDialog.Builder(activity)
            .setTitle("Liên hệ hỗ trợ kỹ thuật")
            .setMessage("Hotline ban quản lý KTX: 024 3869 2222\nEmail: support.ktx@edu.vn")
            .setPositiveButton("Đóng", null)
            .show()
    }

    binding.btnLogoutAdmin.setOnClickListener {
        AlertDialog.Builder(activity)
            .setTitle("Đăng xuất")
            .setMessage("Bạn có chắc chắn muốn đăng xuất khỏi tài khoản Admin?")
            .setPositiveButton("Đăng xuất") { _, _ ->
                activity.showToast("Đã đăng xuất khỏi phiên làm việc")
                activity.navigateTo(DormitoryScreen.OVERVIEW)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}