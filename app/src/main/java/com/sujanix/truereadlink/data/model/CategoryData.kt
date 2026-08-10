package com.sujanix.truereadlink.data.model

/**
 * Represents data for a category item.
 *
 * This data class holds details about a category, including its heading, content,
 * and selection status. It is used for managing and displaying category-related information
 * in the application.
 *
 * @property heading The heading or title of the category.
 * @property content The main content or description of the category.
 * @property postContent Additional content associated with the category, if any.
 * @property id A unique identifier for the category.
 * @property isSelected Indicates whether the category is selected. Defaults to `false`.
 */
data class CategoryData(
    val heading: String,
    val content: String,
    val postContent: String,
    val id: Int,
    var isSelected: Boolean = false
)