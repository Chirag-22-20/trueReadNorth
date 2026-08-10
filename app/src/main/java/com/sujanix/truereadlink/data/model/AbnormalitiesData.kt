package com.sujanix.truereadlink.data.model

/**
 * Represents data related to abnormalities in the application.
 *
 * This data class is used to hold information about different abnormalities, including
 * a heading, content, and additional properties. It also includes an ID for identifying
 * the specific abnormality and a flag indicating whether the item is selected.
 *
 * @property heading The heading or title of the abnormality.
 * @property content The main content or description of the abnormality.
 * @property postContent Additional content related to the abnormality, used for further details.
 * @property id A unique identifier for the abnormality.
 * @property isSelected A flag indicating whether the abnormality item is selected. Default is `false`.
 */
data class AbnormalitiesData(
    val heading: String,
    val content: String,
    val postContent: String,
    val id: Int,
    var isSelected: Boolean = false
)
