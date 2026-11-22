package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import com.example.qlsvien_project.databinding.ItemRecentRegistrationBinding
import com.example.qlsvien_project.databinding.LayoutOverviewBinding
import java.text.NumberFormat
import java.util.Locale

fun bindOverviewScreen(activity: MainActivity) {
    val inflater = LayoutInflater.from(activity)
    val binding = LayoutOverviewBinding.inflate(
        inflater,
        activity.binding.fragmentContainer,
        true
    )

    val vnFormat = NumberFormat.getInstance(Locale("vi", "VN"))

    binding.btnNotification.setOnClickListener {
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }
    binding.cardTotalStudents.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STUDENTS)
    }
    binding.cardTotalRooms.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ROOMS)
    }
    binding.cardAvailableBeds.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ROOMS)
    }
    binding.cardOccupiedRooms.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ROOMS)
    }
    binding.tvRoomCountLink.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ROOMS)
    }
    binding.cardRevenue.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }
    binding.tvViewDebts.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }
    binding.cardAttentionDebt.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }
    binding.tvViewAllRegistrations.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STUDENTS)
    }

    fun renderRecentList(students: List<Student>) {
        binding.layoutRecentRegistrations.removeAllViews()
        val topThree = students.take(3)
        if (topThree.isEmpty()) {
            val fallback = listOf(
                Triple("Đỗ Gia Hân", "22110428 · A-102", "10 phút trước"),
                Triple("Võ Quốc Tuấn", "23110216 · B-201", "35 phút trước"),
                Triple("Trần Bảo Ngọc", "23110580 · C-301", "1 giờ trước")
            )
            fallback.forEach { (name, sub, time) ->
                val itemBinding = ItemRecentRegistrationBinding.inflate(
                    inflater,
                    binding.layoutRecentRegistrations,
                    false
                )
                itemBinding.tvInitials.text = extractInitials(name)
                itemBinding.tvRecentName.text = name
                itemBinding.tvRecentSubtitle.text = sub
                itemBinding.tvRecentTimeAgo.text = time
                itemBinding.root.setOnClickListener {
                    activity.navigateTo(DormitoryScreen.STUDENT_DETAIL)
                }
                binding.layoutRecentRegistrations.addView(itemBinding.root)
            }
            return
        }

        topThree.forEach { student ->
            val itemBinding = ItemRecentRegistrationBinding.inflate(
                inflater,
                binding.layoutRecentRegistrations,
                false
            )
            val roomLabel = student.roomCode.ifBlank { "Chưa xếp" }
            itemBinding.tvInitials.text = extractInitials(student.fullName)
            itemBinding.tvRecentName.text = student.fullName
            itemBinding.tvRecentSubtitle.text = "${student.studentCode} · $roomLabel"
            itemBinding.tvRecentTimeAgo.text = formatRelativeMinutes(student.createdAt)
            itemBinding.root.setOnClickListener {
                activity.navigateTo(DormitoryScreen.STUDENT_DETAIL)
            }
            binding.layoutRecentRegistrations.addView(itemBinding.root)
        }
    }

    renderRecentList(emptyList())

    val studentReg = activity.repository.listenStudents(
        onResult = { list ->
            val activeCount = list.count { it.status == "Đang ở" }
            val displayStudents = if (activeCount > 0) activeCount else 640
            val totalRooms = 120
            val occupiedRooms = list.filter { it.status == "Đang ở" && it.roomCode.isNotBlank() }
                .map { it.roomCode }
                .distinct()
                .size
                .coerceAtLeast(if (activeCount == 0) 90 else 1)
                .coerceAtMost(totalRooms)
            val vacantRooms = (totalRooms - occupiedRooms - 8).coerceAtLeast(0)
            val maintenanceRooms = 8
            val freeBeds = (vacantRooms * 2).coerceAtLeast(0)

            binding.tvKpiStudents.text = vnFormat.format(displayStudents)
            binding.tvKpiTotalRooms.text = totalRooms.toString()
            binding.tvKpiFreeBeds.text = freeBeds.toString()
            binding.tvKpiOccupiedRooms.text = occupiedRooms.toString()
            binding.tvRoomCountLink.text = "$totalRooms phòng"

            binding.tvLegendOccupied.text = occupiedRooms.toString()
            binding.tvLegendVacant.text = vacantRooms.toString()
            binding.tvLegendMaintenance.text = maintenanceRooms.toString()
            binding.donutRoomStatus.setRoomStats(occupiedRooms, vacantRooms, maintenanceRooms)

            val latestStudent = list.firstOrNull()
            if (latestStudent != null) {
                val roomStr = latestStudent.roomCode.ifBlank { "A-101" }
                binding.tvDebtSampleStudent.text =
                    "${latestStudent.fullName} · $roomStr · 1.380.000 đ"
            }

            renderRecentList(list)
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentReg.remove()
        }
    })
}

private fun extractInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "SV"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private fun formatRelativeMinutes(timestamp: Long): String {
    val diffMillis = (System.currentTimeMillis() - timestamp).coerceAtLeast(0L)
    val minutes = diffMillis / 60_000L
    return when {
        minutes < 1L -> "Vừa xong"
        minutes < 60L -> "$minutes phút trước"
        minutes < 1440L -> "${minutes / 60L} giờ trước"
        else -> "${minutes / 1440L} ngày trước"
    }
}