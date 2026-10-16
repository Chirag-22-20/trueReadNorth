package com.sujanix.truereadlink.data.adapter

import android.graphics.Color
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sujanix.truereadlink.data.model.SlideData
import com.sujanix.truereadlink.databinding.RowSlideLayoutBinding

/**
 * Adapter class for displaying a list of slides in a RecyclerView.
 *
 * This adapter extends `ListAdapter` to efficiently manage and update the list of `SlideData` items,
 * utilizing `DiffUtil` for detecting changes. It binds `SlideData` objects to the view and handles
 * click interactions including navigation events.
 *
 * @param listener A listener for handling item click events and navigation actions.
 */
class SlideAdapter(
    private val listener: OnItemClickListener,
) : ListAdapter<SlideData, SlideAdapter.ViewHolder>(DiffCallBack()) {

    /**
     * ViewHolder class for holding and binding the view for each slide item.
     *
     * @param binding The layout binding for the row item.
     */
    inner class ViewHolder(private val binding: RowSlideLayoutBinding) :
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.apply {
                root.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        val mySlideData = getItem(position)
                        if (mySlideData != null) {
                            listener.onItemClickListener(mySlideData, position)
                        }
                    }
                }
                viewNavBack.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        val mySlideData = getItem(position)
                        if (mySlideData != null) {
                            listener.onItemBackwardListener(mySlideData, position)
                        }
                    }
                }
                viewNavFor.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        val mySlideData = getItem(position)
                        if (mySlideData != null) {
                            listener.onItemForwardListener(mySlideData, position)
                        }
                    }
                }
            }
        }

        /**
         * Binds the slide data to the view elements.
         *
         * @param mySlideData The slide data to bind to the view.
         */
        fun bind(mySlideData: SlideData) {
            binding.apply {
                if (mySlideData.pf.isEmpty()) {
                    pfLinear.visibility = View.GONE
                    view4.visibility = View.GONE
                }
                if (mySlideData.ocrStatus == "Failed") {
                    tvOcrStatus.setBackgroundColor(Color.RED)
                }
                image.setImageURI(Uri.parse(mySlideData.image))
                tvReading.text = mySlideData.reading
                tvMdRding.text = mySlideData.md
                tvPfReading.text = mySlideData.pf
                tvOcrStatus.text = mySlideData.ocrStatus
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = RowSlideLayoutBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val currentItem = getItem(position)
        holder.bind(currentItem)
    }

    /**
     * DiffUtil callback for calculating differences between old and new items.
     */
    class DiffCallBack : DiffUtil.ItemCallback<SlideData>() {
        override fun areItemsTheSame(oldItem: SlideData, newItem: SlideData) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: SlideData, newItem: SlideData) =
            oldItem == newItem
    }

    /**
     * Listener interface for handling item click and navigation actions.
     */
    interface OnItemClickListener {
        fun onItemClickListener(mySlideData: SlideData, position: Int)
        fun onItemBackwardListener(mySlideData: SlideData, position: Int)
        fun onItemForwardListener(mySlideData: SlideData, position: Int)
    }
}
