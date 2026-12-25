package com.safeautoclicker.app.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.safeautoclicker.app.databinding.ItemProfileBinding
import com.safeautoclicker.app.model.ClickMode
import com.safeautoclicker.app.model.ClickProfile
import com.safeautoclicker.app.model.StopCondition

class ProfileAdapter(
    private val onLoad: (ClickProfile) -> Unit,
    private val onCopyJson: (ClickProfile) -> Unit,
    private val onDelete: (ClickProfile) -> Unit
) : RecyclerView.Adapter<ProfileAdapter.ProfileVH>() {

    private var items: List<ClickProfile> = emptyList()

    fun submitList(newItems: List<ClickProfile>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProfileVH {
        val binding = ItemProfileBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ProfileVH(binding)
    }

    override fun onBindViewHolder(holder: ProfileVH, position: Int) {
        val profile = items[position]
        holder.binding.txtProfileName.text = profile.name
        val modeLabel = if (profile.mode == ClickMode.SINGLE) "Single" else "Multi"
        val stopLabel = when (profile.stopCondition) {
            StopCondition.INFINITE -> "Infinite"
            StopCondition.REPEAT_COUNT -> "${profile.repeatCount} cycles"
            StopCondition.DURATION_SECONDS -> "${profile.runDurationSeconds}s"
        }
        holder.binding.txtProfileMeta.text =
            "$modeLabel • ${profile.steps.size} step(s) • $stopLabel"
        holder.binding.btnLoadProfile.setOnClickListener { onLoad(profile) }
        holder.binding.btnCopyProfile.setOnClickListener { onCopyJson(profile) }
        holder.binding.btnDeleteProfile.setOnClickListener { onDelete(profile) }
    }

    override fun getItemCount(): Int = items.size

    class ProfileVH(val binding: ItemProfileBinding) : RecyclerView.ViewHolder(binding.root)
}
