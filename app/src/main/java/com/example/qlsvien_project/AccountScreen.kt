package com.example.qlsvien_project

import android.view.LayoutInflater
import com.example.qlsvien_project.databinding.LayoutAccountBinding

fun bindAccountScreen(activity: MainActivity) {
    val binding = LayoutAccountBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    binding.btnAccountFinance.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    binding.btnAccountTimeline.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STAY_TIMELINE)
    }
}