package com.sujanix.truereadlink.data.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.sujanix.truereadlink.data.model.CategoryData
import com.sujanix.truereadlink.databinding.RowMenusLayoutBinding

/**
 * Adapter class for displaying a list of categories in a RecyclerView.
 *
 * This adapter uses the ListAdapter class to efficiently update the RecyclerView,
 * using a DiffUtil.ItemCallback to determine item differences. It binds `CategoryData`
 * objects to the view and handles item click events.
 *
 * @property listener An instance of [OnItemClickListener] to handle item click events.
 */
class MenusAdapter(
    private val listener: OnItemClickListener,
) : ListAdapter<CategoryData, MenusAdapter.ViewHolder>(DiffCallBack()) {

    /**
     * ViewHolder class for holding and binding the view for each list item.
     *
     * @param binding The layout binding for the row item.
     */
    inner class ViewHolder(private val binding: RowMenusLayoutBinding) :
        RecyclerView.ViewHolder(binding.root) {

        init {
            binding.apply {
                tvContent.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        val myCategoryData = getItem(position)
                        if (myCategoryData != null) {
                            listener.onItemClickListener(myCategoryData, position)
                            viewCheck.visibility = View.VISIBLE
                        }
                    }
                }
            }
        }

        /**
         * Binds the data to the view elements.
         *
         * @param myCategoryData The data to bind to the view.
         */
        fun bind(myCategoryData: CategoryData) {
            binding.apply {
                tvHeading.text = myCategoryData.heading
                tvContent.text = myCategoryData.content

                when (myCategoryData.id) {
                    1 -> tvHeading.visibility = View.VISIBLE
                    3, 7, 11, 13 -> view2.visibility = View.INVISIBLE
                    4, 8, 12 -> {
                        tvHeading.visibility = View.VISIBLE
                        view.visibility = View.VISIBLE
                    }
                }
                viewCheck.visibility = if (myCategoryData.isSelected) View.VISIBLE else View.INVISIBLE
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

    /**
     * DiffUtil callback for calculating differences between old and new items.
     */
    class DiffCallBack : DiffUtil.ItemCallback<CategoryData>() {
        override fun areItemsTheSame(oldItem: CategoryData, newItem: CategoryData): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: CategoryData, newItem: CategoryData): Boolean {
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
         * @param myCategoryData The data of the clicked item.
         * @param position The position of the clicked item.
         */
        fun onItemClickListener(myCategoryData: CategoryData, position: Int)
    }
}


