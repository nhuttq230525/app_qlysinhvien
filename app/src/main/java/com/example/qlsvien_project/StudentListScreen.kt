package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.ItemStudentBinding
import com.example.qlsvien_project.databinding.LayoutStudentListBinding

fun bindStudentListScreen(activity: MainActivity) {
    val binding = LayoutStudentListBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val adapter = StudentAdapter(
        onItemClick = {
            activity.navigateTo(DormitoryScreen.STUDENT_DETAIL)
        },
        onTransferClick = { student ->
            val targetRoom = if (student.roomCode == "B202") "C303" else "B202"
            activity.repository.createTransferRequest(
                request = RoomTransferRequest(
                    studentId = student.id,
                    studentCode = student.studentCode,
                    fullName = student.fullName,
                    fromRoom = student.roomCode.ifBlank { "Chưa xếp" },
                    toRoom = targetRoom,
                    reason = "Yêu cầu chuyển phòng"
                ),
                onSuccess = {
                    activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
                },
                onError = { e ->
                    activity.showToast("Lỗi tạo phiếu chuyển phòng: ${e.message}")
                }
            )
        },
        onEndStayClick = { student ->
            showEndStayDialog(activity, student) { reason ->
                activity.repository.endStudentStay(
                    studentId = student.id,
                    reason = reason,
                    onSuccess = {
                        activity.showToast("Đã kết thúc lưu trú cho ${student.fullName}")
                    },
                    onError = { e ->
                        activity.showToast("Lỗi cập nhật: ${e.message}")
                    }
                )
            }
        }
    )

    binding.rvStudents.layoutManager = LinearLayoutManager(activity)
    binding.rvStudents.adapter = adapter

    binding.btnAddStudent.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ADD_STUDENT)
    }

    val registration = activity.repository.listenStudents(
        onResult = { list ->
            binding.tvTitleStudents.text = "Danh sách sinh viên (${list.size})"
            adapter.submitList(list)
        },
        onError = { e ->
            activity.showToast("Lỗi tải danh sách: ${e.message}")
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            registration.remove()
        }
    })
}

private class StudentAdapter(
    private val onItemClick: (Student) -> Unit,
    private val onTransferClick: (Student) -> Unit,
    private val onEndStayClick: (Student) -> Unit
) : RecyclerView.Adapter<StudentAdapter.StudentViewHolder>() {

    private var items: List<Student> = emptyList()

    fun submitList(newItems: List<Student>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): StudentViewHolder {
        val itemBinding = ItemStudentBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return StudentViewHolder(itemBinding)
    }

    override fun onBindViewHolder(holder: StudentViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class StudentViewHolder(
        private val itemBinding: ItemStudentBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(student: Student) {
            val roomText = student.roomCode.ifBlank { "Chưa xếp" }
            val isEnded = student.status == "Đã trả phòng"

            itemBinding.tvStudentNameCode.text = "${student.fullName} (${student.studentCode})"
            itemBinding.tvStudentRoomPhone.text = "Phòng: $roomText • SĐT: ${student.phone}"
            itemBinding.tvStudentStatus.text = "Trạng thái: ${student.status}"

            itemBinding.root.setOnClickListener { onItemClick(student) }
            itemBinding.btnTransferRoom.setOnClickListener { onTransferClick(student) }
            itemBinding.btnEndStay.isEnabled = !isEnded
            itemBinding.btnEndStay.text = if (isEnded) "Đã kết thúc" else "Kết thúc"
            itemBinding.btnEndStay.setOnClickListener { onEndStayClick(student) }
        }
    }
}