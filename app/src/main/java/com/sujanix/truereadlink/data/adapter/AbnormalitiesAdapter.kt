package com.sujanix.truereadlink.data.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sujanix.truereadlink.data.adapter.AbnormalitiesAdapter.OnItemClickListener
import com.sujanix.truereadlink.data.model.AbnormalitiesData
import com.sujanix.truereadlink.databinding.RowMenusLayoutBinding

/**
 * Adapter class for displaying a list of abnormalities in a RecyclerView.
 *
 * This adapter uses the ListAdapter class to handle efficient updates to the RecyclerView,
 * utilizing a DiffUtil.ItemCallback to compute item differences. It binds `AbnormalitiesData`
 * objects to the view and handles item click events.
 *
 * @property listener An instance of [OnItemClickListener] to handle item click events.
 */
class AbnormalitiesAdapter(
    private val listener: OnItemClickListener,
) : ListAdapter<AbnormalitiesData, AbnormalitiesAdapter.ViewHolder>(DiffCallBack()) {

    /**
     * ViewHolder class for holding and binding the view for each list item.
     *
     * @param binding The layout binding for the row item.
     */
    inner class ViewHolder(private val binding: RowMenusLayoutBinding) :
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.apply {
                root.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        val myAbnormalitiesData = getItem(position)
                        if (myAbnormalitiesData != null) {
                            listener.onItemClickListener(myAbnormalitiesData, position)
                            viewCheck.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }

        /**
         * Binds the data to the view elements.
         *
         * @param myAbnormalitiesData The data to bind to the view.
         */
        fun bind(myAbnormalitiesData: AbnormalitiesData) {
            binding.apply {
                tvHeading.text = myAbnormalitiesData.heading
                tvContent.text = myAbnormalitiesData.content

                when (myAbnormalitiesData.content) {
                    "Inside the Premises", "Theft", "Refused Reading" -> {
                        tvHeading.visibility = View.VISIBLE
                        view.visibility = View.VISIBLE
                    }
                }
                when (myAbnormalitiesData.id) {
                    1, 10, 12, 15 -> view2.visibility = View.INVISIBLE
                    2 -> view.visibility = View.INVISIBLE
                }
                viewCheck.visibility = if (myAbnormalitiesData.isSelected) View.VISIBLE else View.INVISIBLE
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = RowMenusLayoutBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val currentItem = getItem(position)
        holder.bind(currentItem)
    }

    class DiffCallBack : DiffUtil.ItemCallback<AbnormalitiesData>() {
        override fun areItemsTheSame(oldItem: AbnormalitiesData, newItem: AbnormalitiesData): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: AbnormalitiesData, newItem: AbnormalitiesData): Boolean {
            return oldItem == newItem
        }
    }
    override fun getItemId(position: Int): Long {
        return position.toLong()
    }
    override fun getItemViewType(position: Int): Int {
        return position
    }
    /**
     * Interface for handling item click events in the adapter.
     */
    interface OnItemClickListener {
        /**
         * Called when an item in the list is clicked.
         *
         * @param myAbnormalitiesData The data of the clicked item.
         * @param position The position of the clicked item.
         */
        fun onItemClickListener(myAbnormalitiesData: AbnormalitiesData, position: Int)
    }
}