package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.ItemRoomBinding
import com.example.qlsvien_project.databinding.LayoutRoomManagementBinding

private data class RoomSummary(
    val roomCode: String,
    val capacity: Int,
    val members: List<Student>
)

fun bindRoomManagementScreen(activity: MainActivity) {
    val binding = LayoutRoomManagementBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val defaultRooms = listOf("A101", "A102", "B201", "B202", "C301", "C303")
    val adapter = RoomAdapter()

    binding.rvRooms.layoutManager = LinearLayoutManager(activity)
    binding.rvRooms.adapter = adapter

    binding.btnOpenTransfers.setOnClickListener {
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }

    val reg = activity.repository.listenStudents(
        onResult = { students ->
            val activeStudents = students.filter { it.status == "Đang ở" && it.roomCode.isNotBlank() }
            val allRoomCodes = (defaultRooms + activeStudents.map { it.roomCode }).distinct().sorted()

            val summaries = allRoomCodes.map { code ->
                val members = activeStudents.filter { it.roomCode == code }
                RoomSummary(roomCode = code, capacity = 4, members = members)
            }
            binding.tvRoomHeader.text = "Danh sách phòng (${summaries.size})"
            adapter.submitList(summaries)
        },
        onError = { e ->
            activity.showToast("Lỗi tải phòng: ${e.message}")
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            reg.remove()
        }
    })
}

private class RoomAdapter : RecyclerView.Adapter<RoomAdapter.RoomViewHolder>() {
    private var items: List<RoomSummary> = emptyList()

    fun submitList(newItems: List<RoomSummary>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomViewHolder {
        val itemBinding = ItemRoomBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RoomViewHolder(itemBinding)
    }

    override fun onBindViewHolder(holder: RoomViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class RoomViewHolder(
        private val itemBinding: ItemRoomBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(room: RoomSummary) {
            val status = if (room.members.size >= room.capacity) "Đã đầy" else "Còn chỗ"
            itemBinding.tvRoomName.text = "Phòng ${room.roomCode} • $status"
            itemBinding.tvRoomOccupancy.text = "Sĩ số: ${room.members.size}/${room.capacity} sinh viên"
            itemBinding.tvRoomMembers.text = if (room.members.isEmpty()) {
                "Thành viên: Trống"
            } else {
                "Thành viên: " + room.members.joinToString(", ") { it.fullName }
            }
        }
    }
}