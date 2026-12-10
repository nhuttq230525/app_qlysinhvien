package com.example.qlsvien_project

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.DialogStudentQuickActionBinding
import com.example.qlsvien_project.databinding.ItemStudentBinding
import com.example.qlsvien_project.databinding.LayoutStudentListBinding

fun bindStudentListScreen(activity: MainActivity) {
    val binding = LayoutStudentListBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var allStudents: List<Student> = emptyList()
    var searchQuery = ""
    var selectedBuilding = "ALL"
    var selectedRoom = "ALL"
    var selectedStatusFilter = "ALL" // ALL, STAYING, ENDED

    val adapter = StudentAdapter(
        onProfileClick = { student ->
            setSelectedStudentForDetail(student)
            activity.navigateTo(DormitoryScreen.STUDENT_DETAIL)
        },
        onCreateInvoiceClick = { student ->
            val studentId = student.id.ifBlank { student.studentCode.ifBlank { student.fullName } }
            showCreateInvoiceDialog(
                activity = activity,
                studentId = studentId,
                studentName = student.fullName,
                roomCode = student.roomCode
            )
        },
        onTransferClick = { student ->
            setSelectedStudentForDetail(student)
            activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
        },
        onEndStayClick = { student ->
            showEndStayDialog(
                context = activity,
                student = student,
                onConfirm = { reason ->
                    activity.repository.endStudentStay(
                        studentId = student.id,
                        reason = reason,
                        previousRoomCode = student.roomCode,
                        onSuccess = {
                            activity.showToast("Đã kết thúc lưu trú cho ${student.fullName}")
                        },
                        onError = { e ->
                            activity.showToast("Lỗi kết thúc lưu trú: ${e.message}")
                        }
                    )
                }
            )
        }
    )

    binding.rvStudents.layoutManager = LinearLayoutManager(activity)
    binding.rvStudents.adapter = adapter

    fun applyFilters() {
        val filtered = allStudents.filter { s ->
            val matchQuery = searchQuery.isBlank() ||
                    s.fullName.contains(searchQuery, ignoreCase = true) ||
                    s.studentCode.contains(searchQuery, ignoreCase = true) ||
                    s.roomCode.contains(searchQuery, ignoreCase = true)

            val roomUpper = s.roomCode.trim().uppercase()
            val matchBuilding = selectedBuilding == "ALL" || roomUpper.startsWith(selectedBuilding)
            val matchRoom = selectedRoom == "ALL" || roomUpper.equals(selectedRoom, ignoreCase = true)

            val matchStatus = when (selectedStatusFilter) {
                "STAYING" -> s.status == "Đang ở" || s.status == "Đang lưu trú"
                "ENDED" -> s.status == "Đã trả phòng" || s.status == "Đã kết thúc"
                else -> true
            }

            matchQuery && matchBuilding && matchRoom && matchStatus
        }

        binding.tvStudentCount.text = "${filtered.size} sinh viên"
        binding.tvShowingSummary.text =
            "Đang hiển thị ${filtered.size} / ${allStudents.size} sinh viên"
        adapter.submitList(filtered)
    }

    fun updateChipStyle(chip: TextView, active: Boolean) {
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_stat_icon_blue)
            chip.setTextColor(Color.parseColor("#1D63ED"))
            chip.paint.isFakeBoldText = true
        } else {
            chip.setBackgroundResource(R.drawable.bg_search_box)
            chip.setTextColor(Color.parseColor("#475569"))
            chip.paint.isFakeBoldText = false
        }
        chip.invalidate()
    }

    fun refreshStatusChips() {
        updateChipStyle(binding.chipStatusAll, selectedStatusFilter == "ALL")
        updateChipStyle(binding.chipStatusStaying, selectedStatusFilter == "STAYING")
        updateChipStyle(binding.chipStatusExpiring, selectedStatusFilter == "ENDED")
    }

    binding.chipStatusAll.setOnClickListener {
        selectedStatusFilter = "ALL"
        refreshStatusChips()
        applyFilters()
    }
    binding.chipStatusStaying.setOnClickListener {
        selectedStatusFilter = "STAYING"
        refreshStatusChips()
        applyFilters()
    }
    binding.chipStatusExpiring.setOnClickListener {
        selectedStatusFilter = "ENDED"
        refreshStatusChips()
        applyFilters()
    }

    binding.btnFilterBuilding.setOnClickListener {
        val options = arrayOf("Tất cả tòa", "Tòa A", "Tòa B", "Tòa C")
        val codes = arrayOf("ALL", "A", "B", "C")
        AlertDialog.Builder(activity)
            .setTitle("Chọn tòa nhà")
            .setItems(options) { _, which ->
                selectedBuilding = codes[which]
                binding.btnFilterBuilding.text =
                    if (selectedBuilding == "ALL") "Tòa nhà  ⌄" else "Tòa $selectedBuilding  ⌄"
                applyFilters()
            }
            .show()
    }

    binding.btnFilterRoom.setOnClickListener {
        val dynamicRooms = allStudents.map { it.roomCode.trim().uppercase() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val options = (listOf("Tất cả phòng") + dynamicRooms).toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle("Chọn phòng")
            .setItems(options) { _, which ->
                selectedRoom = if (which == 0) "ALL" else options[which]
                binding.btnFilterRoom.text =
                    if (selectedRoom == "ALL") "Phòng  ⌄" else "$selectedRoom  ⌄"
                applyFilters()
            }
            .show()
    }

    binding.btnFilterGender.setOnClickListener {
        val options = arrayOf("Tất cả", "Nam", "Nữ")
        AlertDialog.Builder(activity)
            .setTitle("Chọn giới tính")
            .setItems(options) { _, which ->
                binding.btnFilterGender.text =
                    if (which == 0) "Giới tính  ⌄" else "${options[which]}  ⌄"
                applyFilters()
            }
            .show()
    }

    binding.etSearchStudent.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            searchQuery = s?.toString()?.trim().orEmpty()
            applyFilters()
        }
        override fun afterTextChanged(s: Editable?) = Unit
    })

    binding.btnAddStudent.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ADD_STUDENT)
    }

    binding.btnStudentNotification.setOnClickListener {
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }

    refreshStatusChips()

    val listenerRegistration = activity.repository.listenStudents(
        onResult = { students ->
            allStudents = students
            applyFilters()
        },
        onError = { e ->
            activity.showToast("Lỗi tải sinh viên: ${e.message}")
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            listenerRegistration.remove()
        }
    })
}

private fun makeStudentInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "SV"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private class StudentAdapter(
    private val onProfileClick: (Student) -> Unit,
    private val onCreateInvoiceClick: (Student) -> Unit,
    private val onTransferClick: (Student) -> Unit,
    private val onEndStayClick: (Student) -> Unit
) : RecyclerView.Adapter<StudentAdapter.StudentViewHolder>() {

    private var items: List<Student> = emptyList()

    fun submitList(newItems: List<Student>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StudentViewHolder {
        val binding = ItemStudentBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return StudentViewHolder(binding)
    }

    override fun onBindViewHolder(holder: StudentViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class StudentViewHolder(
        private val itemBinding: ItemStudentBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(student: Student) {
            val roomDisplay = student.roomCode.ifBlank { "Chưa xếp" }
            val bedDisplay = student.bedCode.ifBlank { "Giường 01" }
            val isEnded = student.status == "Đã trả phòng" || student.status == "Đã kết thúc"

            itemBinding.tvStudentAvatar.text = makeStudentInitials(student.fullName)
            itemBinding.tvStudentName.text = student.fullName
            itemBinding.tvStudentCode.text = "MSSV ${student.studentCode}"
            itemBinding.tvStudentInfo.text = "Phòng: $roomDisplay · SĐT: ${student.phone}"
            itemBinding.tvStudentRoomLine.text =
                if (student.roomCode.isBlank()) "Chưa phân phòng" else "$roomDisplay · $bedDisplay"

            if (isEnded) {
                itemBinding.tvStudentStatus.text = "Đã kết thúc"
                itemBinding.tvStudentStatus.setBackgroundColor(Color.parseColor("#F1F5F9"))
                itemBinding.tvStudentStatus.setTextColor(Color.parseColor("#64748B"))
                itemBinding.tvStudentExpiry.text = "Đã trả phòng"
                itemBinding.btnEndStay.text = "Đã kết thúc"
                itemBinding.btnEndStay.setTextColor(Color.parseColor("#94A3B8"))
                itemBinding.btnEndStay.isEnabled = false
            } else {
                itemBinding.tvStudentStatus.text = "Đang lưu trú"
                itemBinding.tvStudentStatus.setBackgroundColor(Color.parseColor("#E8F8EE"))
                itemBinding.tvStudentStatus.setTextColor(Color.parseColor("#16A34A"))
                itemBinding.tvStudentExpiry.text = "Hết hạn 30/11/2026"
                itemBinding.btnEndStay.text = "Kết thúc"
                itemBinding.btnEndStay.setTextColor(Color.parseColor("#EF4444"))
                itemBinding.btnEndStay.isEnabled = true
            }

            itemBinding.btnViewProfile.setOnClickListener { onProfileClick(student) }
            itemBinding.root.setOnClickListener {
                val quickBinding = DialogStudentQuickActionBinding
                    .inflate(LayoutInflater.from(itemBinding.root.context))
                quickBinding.tvQuickStudentName.text = student.fullName
                quickBinding.tvQuickStudentRoom.text = "Phòng $roomDisplay · Chọn thao tác"

                val quickDialog = AlertDialog.Builder(itemBinding.root.context)
                    .setView(quickBinding.root)
                    .create()
                quickDialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

                quickBinding.btnQuickProfile.setOnClickListener {
                    quickDialog.dismiss()
                    onProfileClick(student)
                }
                quickBinding.btnQuickCreateInvoice.setOnClickListener {
                    quickDialog.dismiss()
                    onCreateInvoiceClick(student)
                }

                quickDialog.show()
                quickDialog.window?.setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            itemBinding.btnTransferRoom.setOnClickListener { onTransferClick(student) }
            itemBinding.btnEndStay.setOnClickListener { onEndStayClick(student) }
        }
    }
}